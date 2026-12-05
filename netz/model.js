// Netzabdeckung entlang einer Zugstrecke schätzen.
// Läuft im Browser (window.NetzModel) und in Node (require) – ohne Abhängigkeiten.
(function (root) {
  'use strict';

  // ---------- Anbieter ----------
  // floor  = Grundversorgung auf freier Strecke fernab von Orten (0..1)
  // tunnel = Versorgung in langen Tunneln außerhalb von Städten
  // Werte grob nach den Bahn-Ergebnissen der großen Netztests 2024/25 (connect, CHIP)
  // und dem Mobilfunk-Monitoring der Bundesnetzagentur. Es sind Schätzwerte.
  const PROVIDERS = {
    telekom:  { name: 'Telekom', short: 'Telekom',  floor: 0.62, tunnel: 0.18, color: '#e20074', brands: ['congstar', 'ja!mobil', 'Penny Mobil', 'fraenk', 'MagentaMobil'] },
    vodafone: { name: 'Vodafone', short: 'Vodafone', floor: 0.53, tunnel: 0.14, color: '#e60000', brands: ['otelo', 'Lidl Connect', 'freenet (Vodafone)', 'CallYa'] },
    o2:       { name: 'O2 (Telefónica)', short: 'O2', floor: 0.45, tunnel: 0.10, color: '#0050ff', brands: ['Aldi Talk', 'Blau', 'Fonic', 'Tchibo Mobil', 'WinSIM', 'simply', 'NettoKom'] },
    '1und1':  { name: '1&1', short: '1&1', floor: 0.47, tunnel: 0.12, color: '#004b93', brands: ['1&1 (eigenes Netz + Vodafone-Roaming)'] },
  };

  const LEVELS = [
    { min: 0.80, key: 'top',  label: 'Sehr gut',  hint: 'Videos, Videocalls, Hotspot',      color: '#0ca30c' },
    { min: 0.62, key: 'good', label: 'Gut',       hint: 'Surfen, Musik, Video in SD',        color: '#7cc243' },
    { min: 0.44, key: 'ok',   label: 'Mäßig',     hint: 'Surfen geht, Video ruckelt',        color: '#fab219' },
    { min: 0.24, key: 'weak', label: 'Schlecht',  hint: 'Nur Messenger und Mails',           color: '#ec835a' },
    { min: -1,   key: 'none', label: 'Funkloch',  hint: 'Kein oder fast kein Netz',          color: '#d03b3b' },
  ];
  const levelOf = (q) => LEVELS.find((l) => q >= l.min);

  // ---------- Geometrie ----------
  const R = 6371000;
  const rad = (d) => (d * Math.PI) / 180;
  function dist(a, b) { // Meter, a/b = [lat, lon]
    const dLat = rad(b[0] - a[0]), dLon = rad(b[1] - a[1]);
    const s = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a[0])) * Math.cos(rad(b[0])) * Math.sin(dLon / 2) ** 2;
    return 2 * R * Math.asin(Math.min(1, Math.sqrt(s)));
  }
  // Abstand Punkt–Strecke in Metern (lokal eben gerechnet, reicht für < 50 km)
  function distToSeg(p, a, b) {
    const kx = 111320 * Math.cos(rad(p[0])), ky = 110540;
    const ax = (a[1] - p[1]) * kx, ay = (a[0] - p[0]) * ky, bx = (b[1] - p[1]) * kx, by = (b[0] - p[0]) * ky;
    const dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
    let t = l2 ? -(ax * dx + ay * dy) / l2 : 0;
    t = Math.max(0, Math.min(1, t));
    return Math.hypot(ax + t * dx, ay + t * dy);
  }

  function decodePolyline(str, precision = 6) {
    const f = 10 ** precision, out = [];
    let i = 0, lat = 0, lon = 0;
    while (i < str.length) {
      for (const which of [0, 1]) {
        let shift = 0, res = 0, b;
        do { b = str.charCodeAt(i++) - 63; res |= (b & 0x1f) << shift; shift += 5; } while (b >= 0x20);
        const d = res & 1 ? ~(res >> 1) : res >> 1;
        if (which === 0) lat += d; else lon += d;
      }
      out.push([lat / f, lon / f]);
    }
    return out;
  }

  // Punkte in festem Abstand (Meter) entlang der Linie
  function resample(line, step) {
    if (line.length < 2) return line.map((p) => ({ p, s: 0 }));
    const out = [{ p: line[0], s: 0 }];
    let s = 0, next = step;
    for (let i = 1; i < line.length; i++) {
      const a = line[i - 1], b = line[i], d = dist(a, b);
      while (d > 0 && next <= s + d) {
        const t = (next - s) / d;
        out.push({ p: [a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])], s: next });
        next += step;
      }
      s += d;
    }
    const last = line[line.length - 1];
    if (s - out[out.length - 1].s > step * 0.3) out.push({ p: last, s });
    return out;
  }

  // Für die Overpass-Abfrage: grobe Linie mit Punkt alle ~step Meter
  function simplify(line, step) {
    return resample(line, step).map((x) => [+x.p[0].toFixed(5), +x.p[1].toFixed(5)]);
  }

  // ---------- Zeiten: Halte auf die Linie legen und dazwischen interpolieren ----------
  // stops: [{lat, lon, t (ms), name}] in Fahrtrichtung; samples: [{p, s}]
  function attachTimes(samples, line, stops) {
    // kumulierte Distanz der Linienpunkte
    const cum = [0];
    for (let i = 1; i < line.length; i++) cum.push(cum[i - 1] + dist(line[i - 1], line[i]));
    let from = 0;
    const anchors = [];
    for (const st of stops) {
      if (!Number.isFinite(st.t)) continue;
      let best = from, bd = Infinity;
      // monoton nach vorne suchen, damit Schleifen nicht zurückspringen
      for (let i = from; i < line.length; i++) {
        const d = dist(line[i], [st.lat, st.lon]);
        if (d < bd) { bd = d; best = i; }
        if (bd < 200 && d > bd + 5000) break;
      }
      from = best;
      anchors.push({ s: cum[best], t: st.t, name: st.name, lat: st.lat, lon: st.lon });
    }
    if (anchors.length < 2) return;
    anchors[0].s = 0; anchors[anchors.length - 1].s = cum[cum.length - 1];
    let k = 0;
    for (const x of samples) {
      while (k < anchors.length - 2 && x.s > anchors[k + 1].s) k++;
      const a = anchors[k], b = anchors[k + 1];
      const span = b.s - a.s;
      const t = span > 0 ? Math.max(0, Math.min(1, (x.s - a.s) / span)) : 0;
      x.t = a.t + t * (b.t - a.t);
      const dt = (b.t - a.t) / 3600e3;
      x.kmh = dt > 0 ? span / 1000 / dt : 0;
      x.prev = a.name; x.next = b.name;
      const da = dist(x.p, [a.lat, a.lon]), db = dist(x.p, [b.lat, b.lon]);
      x.atStop = da < 1500 ? a.name : db < 1500 ? b.name : null;
    }
  }

  // ---------- Umgebung: Orte und Tunnel (aus OpenStreetMap / Overpass) ----------
  const PLACE = { city: { w: 1.0, r: 7000 }, town: { w: 0.85, r: 3000 }, suburb: { w: 0.8, r: 1500 }, village: { w: 0.55, r: 1100 } };

  function prepareEnv(osm) {
    const places = [], tunnels = [];
    for (const el of (osm && osm.elements) || []) {
      const tg = el.tags || {};
      if (el.type === 'node' && PLACE[tg.place]) {
        const pop = +String(tg.population || '').replace(/\D/g, '') || 0;
        places.push({ p: [el.lat, el.lon], kind: tg.place, name: tg.name || '', pop });
      } else if (el.type === 'way' && el.geometry && tg.tunnel) {
        const g = el.geometry.map((n) => [n.lat, n.lon]);
        let len = 0; for (let i = 1; i < g.length; i++) len += dist(g[i - 1], g[i]);
        tunnels.push({ g, len, name: tg['tunnel:name'] || (/tunnel/i.test(tg.name || '') ? tg.name : '') });
      }
    }
    // zusammenhängende Tunnelteile (mehrere Gleise / Abschnitte) zu einer Länge zusammenfassen
    for (const t of tunnels) t.total = t.len;
    for (let i = 0; i < tunnels.length; i++) for (let j = i + 1; j < tunnels.length; j++) {
      const a = tunnels[i], b = tunnels[j];
      if (a.name && a.name === b.name) { const m = Math.max(a.total, b.total); a.total = b.total = m; }
    }
    return { places, tunnels };
  }

  function settlement(p, env) {
    let s = 0, near = null, nd = Infinity;
    for (const pl of env.places) {
      const d = dist(p, pl.p);
      const cfg = PLACE[pl.kind];
      let w = cfg.w, r = cfg.r;
      if (pl.kind === 'city' && pl.pop > 400000) r *= 1.6;
      if (d < 4 * r) s = Math.max(s, w * Math.exp(-d / r));
      const rank = d / (pl.kind === 'city' ? 3 : pl.kind === 'town' ? 1.6 : 1);
      if (rank < nd && pl.name) { nd = rank; near = { name: pl.name, d }; }
    }
    return { s, near };
  }

  function tunnelAt(p, env) {
    for (const t of env.tunnels) {
      for (let i = 1; i < t.g.length; i++) if (distToSeg(p, t.g[i - 1], t.g[i]) < 25) return t;
    }
    return null;
  }

  // ---------- Eigene Messungen ----------
  // meas: [{lat, lon, q, provider}] → gewichteter Mittelwert in 400 m Umkreis
  function measuredAt(p, meas, provider) {
    let w = 0, sum = 0;
    for (const m of meas || []) {
      if (m.provider !== provider) continue;
      const d = dist(p, [m.lat, m.lon]);
      if (d > 400) continue;
      const k = 1 - d / 400;
      w += k; sum += k * m.q;
    }
    return w > 0.3 ? { q: sum / w, w } : null;
  }

  // ---------- Kern: Qualität je Punkt ----------
  // ctx: { provider, train: 'fast'|'regional'|'local', meas }
  function quality(x, env, ctx) {
    const P = PROVIDERS[ctx.provider];
    const { s, near } = settlement(x.p, env);
    let q = P.floor + (1 - P.floor) * s;
    const why = [];
    if (s > 0.5) why.push('Ortsnähe');
    else if (s < 0.1) why.push('freie Strecke');

    // Zugtyp: ICE/IC haben Repeater bzw. funkdurchlässige Scheiben,
    // viele Regionalzüge noch metallbedampfte Scheiben
    if (ctx.train === 'regional') { q -= 0.06; }
    // sehr hohe Geschwindigkeit: Neubaustrecken laufen oft durch Einschnitte, viele Zellwechsel
    if (x.kmh > 200) { q -= 0.08; why.push('Schnellfahrstrecke'); }
    else if (x.kmh > 160) { q -= 0.03; }

    // Netzlast im Berufsverkehr in Städten
    if (Number.isFinite(x.t) && s > 0.6) {
      const d = new Date(x.t), h = d.getHours() + d.getMinutes() / 60, wd = d.getDay();
      if (wd >= 1 && wd <= 5 && ((h >= 7 && h < 9) || (h >= 16 && h < 18.5))) { q -= 0.05; why.push('Berufsverkehr'); }
    }

    const tun = tunnelAt(x.p, env);
    x.tunnel = null;
    if (tun) {
      const urban = s > 0.55;
      const long = tun.total > 600;
      x.tunnel = { name: tun.name, len: Math.round(tun.total) };
      if (urban) { q = Math.min(q, 0.7); why.push('Stadttunnel (meist versorgt)'); }
      else if (long) { q = P.tunnel; why.push('Tunnel'); }
      else { q = Math.min(q, 0.3); why.push('kurzer Tunnel'); }
    }

    q = Math.max(0, Math.min(1, q));
    const m = measuredAt(x.p, ctx.meas, ctx.provider);
    let source = 'Schätzung';
    if (m) { const k = Math.min(0.85, 0.5 + m.w * 0.15); q = k * m.q + (1 - k) * q; source = 'eigene Messung'; }
    return { q, why, near, source };
  }

  // ---------- Fahrt auswerten ----------
  // legs: [{ line:[[lat,lon]...], stops:[{lat,lon,t,name}], train, label }]
  function analyze(legs, env, ctx, step = 400) {
    const pts = [];
    legs.forEach((leg, li) => {
      if (!leg.line || leg.line.length < 2) return;
      const smp = resample(leg.line, step);
      attachTimes(smp, leg.line, leg.stops || []);
      for (const x of smp) {
        const r = quality(x, env, { ...ctx, train: leg.train });
        pts.push({ ...x, leg: li, label: leg.label, q: r.q, why: r.why, near: r.near, source: r.source, level: levelOf(r.q) });
      }
    });
    const segments = segmentsOf(pts);
    const summary = summarize(pts);
    if (summary) summary.worst = worstOf(segments);
    return { pts, segments, summary };
  }

  // aufeinanderfolgende Punkte gleicher Stufe zusammenfassen; kurze Stücke (< 90 s) in den Nachbarn schlucken
  function segmentsOf(pts) {
    let segs = [];
    for (const x of pts) {
      const last = segs[segs.length - 1];
      if (last && last.level.key === x.level.key && last.leg === x.leg) last.pts.push(x);
      else segs.push({ level: x.level, leg: x.leg, label: x.label, pts: [x] });
    }
    const dur = (g) => g.pts[g.pts.length - 1].t - g.pts[0].t + 30e3;
    for (;;) {
      let iMin = -1;
      segs.forEach((g, i) => {
        if (dur(g) >= 90e3) return;
        if (g.level.key === 'none' && dur(g) >= 40e3) return; // echte Funklöcher bleiben sichtbar
        const nb = [segs[i - 1], segs[i + 1]].filter((n) => n && n.leg === g.leg);
        if (nb.length && (iMin < 0 || dur(g) < dur(segs[iMin]))) iMin = i;
      });
      if (iMin < 0) break;
      const g = segs[iMin], a = segs[iMin - 1], b = segs[iMin + 1];
      const okA = a && a.leg === g.leg, okB = b && b.leg === g.leg;
      const into = okA && okB ? (dur(a) >= dur(b) ? a : b) : okA ? a : b;
      if (into === a) a.pts.push(...g.pts); else b.pts.unshift(...g.pts);
      segs.splice(iMin, 1);
      // gleiche Nachbarn verbinden
      segs = segs.reduce((acc, x) => { const l = acc[acc.length - 1]; if (l && l.leg === x.leg && l.level.key === x.level.key) l.pts.push(...x.pts); else acc.push(x); return acc; }, []);
    }
    return segs.map((g) => {
      const tunnels = new Set(g.pts.filter((x) => x.tunnel).map((x) => x.tunnel.name || 'Tunnel'));
      const q = g.pts.reduce((a, x) => a + x.q, 0) / g.pts.length;
      const from = g.pts[0], to = g.pts[g.pts.length - 1];
      return { level: g.level, leg: g.leg, label: g.label, from, to, n: g.pts.length, q, tunnels, km: (to.s - from.s) / 1000, measured: g.pts.filter((x) => x.source !== 'Schätzung').length };
    });
  }

  // längstes Stück aus aufeinanderfolgenden Abschnitten „Schlecht“/„Funkloch“;
  // dazwischen liegende „Mäßig“-Stücke unter 1 Minute zählen mit
  function worstOf(segs) {
    const bad = (g) => g.level.key === 'weak' || g.level.key === 'none';
    let best = null, cur = null;
    const close = () => { if (cur && (!best || cur.to.t - cur.from.t > best.to.t - best.from.t)) best = cur; cur = null; };
    segs.forEach((g, i) => {
      const shortOk = g.level.key === 'ok' && g.to.t - g.from.t < 60e3 && cur && segs[i + 1] && bad(segs[i + 1]) && segs[i + 1].leg === g.leg;
      if ((bad(g) || shortOk) && (!cur || cur.leg === g.leg)) { if (!cur) cur = { from: g.from, to: g.to, leg: g.leg }; else cur.to = g.to; }
      else { close(); if (bad(g)) cur = { from: g.from, to: g.to, leg: g.leg }; }
    });
    close();
    return best;
  }

  function summarize(pts) {
    if (!pts.length) return null;
    const share = {};
    for (const l of LEVELS) share[l.key] = 0;
    for (const x of pts) share[x.level.key]++;
    for (const k in share) share[k] /= pts.length;
    // längstes zusammenhängendes Stück mit schlecht/Funkloch
    let best = null, cur = null;
    for (const x of pts) {
      if (x.q < 0.44) { if (!cur) cur = { from: x, to: x }; else cur.to = x; }
      else { if (cur && (!best || cur.to.t - cur.from.t > best.to.t - best.from.t)) best = cur; cur = null; }
    }
    if (cur && (!best || cur.to.t - cur.from.t > best.to.t - best.from.t)) best = cur;
    const avg = pts.reduce((a, x) => a + x.q, 0) / pts.length;
    return { share, avg, usable: share.top + share.good, worst: best, score: Math.round(avg * 100) };
  }

  const api = { worstOf, PROVIDERS, LEVELS, levelOf, dist, decodePolyline, resample, simplify, attachTimes, prepareEnv, analyze, quality, segmentsOf, summarize };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.NetzModel = api;
})(typeof window !== 'undefined' ? window : globalThis);
