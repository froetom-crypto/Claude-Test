(() => {
  'use strict';
  const M = window.NetzModel;
  const $ = (s) => document.querySelector(s);
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const hhmm = (t) => new Date(t).toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  const mins = (ms) => { const m = Math.round(ms / 60e3); return m < 60 ? `${m} Min.` : `${Math.floor(m / 60)} Std. ${String(m % 60).padStart(2, '0')} Min.`; };
  const pct = (x) => `${Math.round(x * 100)} %`;
  const store = {
    get: (k, d) => { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch { return d; } },
    set: (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch {} },
  };
  const API = 'https://api.transitous.org';
  const OVERPASS = ['https://overpass-api.de/api/interpreter', 'https://overpass.kumi.systems/api/interpreter', 'https://overpass.private.coffee/api/interpreter', 'https://maps.mail.ru/osm/tools/overpass/api/interpreter'];
  const status = (t, err) => { const el = $('#status'); el.textContent = t || ''; el.classList.toggle('err', !!err); };

  // ---------- Transitous ----------
  async function api(path, params, timeout = 20000) {
    const u = new URL(API + path);
    for (const [k, v] of Object.entries(params)) if (v != null && v !== '') u.searchParams.set(k, v);
    const ctl = new AbortController(); const to = setTimeout(() => ctl.abort(), timeout);
    try {
      const r = await fetch(u, { signal: ctl.signal, headers: { accept: 'application/json' } });
      if (r.status === 429) throw new Error('Zu viele Anfragen, bitte kurz warten.');
      if (!r.ok) throw new Error(`Fahrplanauskunft antwortet mit Fehler ${r.status}`);
      return await r.json();
    } catch (e) {
      if (e.name === 'AbortError') throw new Error('Die Fahrplanauskunft antwortet nicht (Zeitüberschreitung).');
      if (e instanceof TypeError) throw new Error('Keine Verbindung zur Fahrplanauskunft.');
      throw e;
    } finally { clearTimeout(to); }
  }

  // ---------- Eingabe mit Vorschlägen ----------
  const chosen = { from: null, to: null };
  function setupSuggest(key) {
    const inp = $('#' + key), ul = $(`#${key}-suggest`);
    let timer, items = [];
    inp.addEventListener('input', () => {
      chosen[key] = null;
      clearTimeout(timer);
      const q = inp.value.trim();
      if (q.length < 2) { ul.innerHTML = ''; return; }
      timer = setTimeout(async () => {
        try {
          const res = await api('/api/v1/geocode', { text: q, language: 'de' });
          items = (Array.isArray(res) ? res : []).filter((x) => Number.isFinite(x.lat)).sort((a, b) => (b.type === 'STOP') - (a.type === 'STOP')).slice(0, 7);
          ul.innerHTML = items.map((x, i) => {
            const city = (x.areas || []).find((a) => a.default)?.name || '';
            return `<li role="option" data-i="${i}">${x.type === 'STOP' ? '🚉' : '📍'} ${esc(x.name)}${city && !x.name.includes(city) ? ` <span class="muted">${esc(city)}</span>` : ''}</li>`;
          }).join('');
        } catch (e) { ul.innerHTML = `<li class="muted">${esc(e.message)}</li>`; }
      }, 250);
    });
    ul.addEventListener('mousedown', (e) => {
      const li = e.target.closest('li[data-i]'); if (!li) return;
      e.preventDefault();
      const x = items[+li.dataset.i];
      chosen[key] = x; inp.value = x.name; ul.innerHTML = '';
      store.set('netz.' + key, { id: x.id, name: x.name, lat: x.lat, lon: x.lon, type: x.type });
    });
    inp.addEventListener('blur', () => setTimeout(() => { ul.innerHTML = ''; }, 150));
    const saved = store.get('netz.' + key, null);
    if (saved) { chosen[key] = saved; inp.value = saved.name; }
  }
  setupSuggest('from'); setupSuggest('to');
  $('#swap').addEventListener('click', () => {
    [chosen.from, chosen.to] = [chosen.to, chosen.from];
    [$('#from').value, $('#to').value] = [$('#to').value, $('#from').value];
  });
  const place = (x) => (x.type === 'STOP' && x.id ? x.id : `${x.lat},${x.lon}`);
  async function resolve(key) {
    if (chosen[key]) return chosen[key];
    const q = $('#' + key).value.trim();
    const res = await api('/api/v1/geocode', { text: q, language: 'de' });
    const x = (Array.isArray(res) ? res : []).filter((r) => Number.isFinite(r.lat)).sort((a, b) => (b.type === 'STOP') - (a.type === 'STOP'))[0];
    if (!x) throw new Error(`„${q}“ wurde nicht gefunden.`);
    chosen[key] = x; return x;
  }

  // Datum/Zeit vorbelegen
  const now = new Date();
  $('#time').value = now.toTimeString().slice(0, 5);
  $('#date').value = new Date(now - now.getTimezoneOffset() * 60e3).toISOString().slice(0, 10);
  const prov = $('#provider');
  const savedProv = store.get('netz.provider', null);
  if (savedProv != null && prov.options[savedProv]) prov.selectedIndex = savedProv;
  prov.addEventListener('change', () => { store.set('netz.provider', prov.selectedIndex); if (current) render(); });
  const providerKey = () => prov.value;
  const providerLabel = () => { const o = prov.selectedOptions[0]; return o.dataset.brand ? `${o.dataset.brand} (${M.PROVIDERS[o.value].short}-Netz)` : M.PROVIDERS[o.value].name; };

  // ---------- Verbindungen ----------
  const FAST = new Set(['HIGHSPEED_RAIL', 'LONG_DISTANCE', 'NIGHT_RAIL']);
  const RAILISH = new Set(['REGIONAL_RAIL', 'REGIONAL_FAST_RAIL', 'RAIL', 'SUBURBAN', 'METRO', 'SUBWAY']);
  const TRANSIT = (m) => m && !['WALK', 'BIKE', 'CAR', 'RENTAL', 'FLEX', 'CAR_PARKING', 'CAR_DROPOFF', 'ODM'].includes(m);
  const lineName = (l) => l.displayName || l.routeShortName || l.tripShortName || l.mode;

  let journeys = [], current = null;

  $('#form').addEventListener('submit', async (e) => {
    e.preventDefault();
    $('#journeys').innerHTML = ''; $('#out').innerHTML = '';
    $('#from-suggest').innerHTML = ''; $('#to-suggest').innerHTML = '';
    $('#go').disabled = true;
    try {
      status('Suche Verbindungen …');
      const [from, to] = await Promise.all([resolve('from'), resolve('to')]);
      const t = new Date(`${$('#date').value}T${$('#time').value}`);
      const res = await api('/api/v1/plan', { fromPlace: place(from), toPlace: place(to), time: t.toISOString(), arriveBy: 'false', numItineraries: 5 }, 40000);
      journeys = (res.itineraries || []).filter((it) => (it.legs || []).some((l) => TRANSIT(l.mode)));
      if (!journeys.length) throw new Error('Keine Verbindung gefunden.');
      renderJourneys(0);
      await pick(0);
    } catch (err) { status(err.message, true); }
    finally { $('#go').disabled = false; }
  });

  function renderJourneys(sel) {
    $('#journeys').innerHTML = `<div class="jlist">${journeys.map((it, i) => {
      const legs = it.legs.filter((l) => TRANSIT(l.mode));
      const dep = Date.parse(it.startTime), arr = Date.parse(it.endTime);
      return `<button type="button" class="jopt${i === sel ? ' on' : ''}" data-i="${i}">
        <b>${hhmm(dep)} → ${hhmm(arr)}</b> <span class="muted">${mins(arr - dep)}, ${legs.length - 1}× umsteigen</span><br>
        <span class="small">${legs.map((l) => esc(lineName(l))).join(' · ')}</span></button>`;
    }).join('')}</div>`;
    $('#journeys').querySelectorAll('.jopt').forEach((b) => b.addEventListener('click', () => { renderJourneys(+b.dataset.i); pick(+b.dataset.i); }));
  }

  function legsOf(it) {
    return it.legs.filter((l) => TRANSIT(l.mode) && l.legGeometry && l.legGeometry.points).map((l) => {
      const line = M.decodePolyline(l.legGeometry.points, l.legGeometry.precision ?? 6);
      const st = (s, kind) => ({ name: s.name, lat: s.lat, lon: s.lon, t: Date.parse(kind === 'dep' ? (s.departure || s.arrival) : (s.arrival || s.departure)) });
      const stops = [st(l.from, 'dep'), ...(l.intermediateStops || []).map((s) => st(s, 'dep')), st(l.to, 'arr')];
      if (!Number.isFinite(stops[0].t)) stops[0].t = Date.parse(l.startTime);
      if (!Number.isFinite(stops[stops.length - 1].t)) stops[stops.length - 1].t = Date.parse(l.endTime);
      return { line, stops, train: FAST.has(l.mode) ? 'fast' : RAILISH.has(l.mode) ? 'regional' : 'local', label: lineName(l), mode: l.mode, from: l.from.name, to: l.to.name, headsign: l.headsign };
    });
  }

  // ---------- OpenStreetMap: Orte und Tunnel entlang der Strecke ----------
  // Server, die gerade antworten, nach vorne; hängende oder überlastete nach hinten
  const ovScore = Object.fromEntries(OVERPASS.map((u, i) => [u, -i * 0.1]));
  async function overpass(query, offset = 0) {
    let lastErr;
    for (let round = 0; round < 3; round++) {
      const order = OVERPASS.slice().sort((a, b) => ovScore[b] - ovScore[a]);
      if (offset && round === 0) order.push(order.shift()); // zweite Abfrage parallel an einen anderen Server
      for (const url of order) {
        const ctl = new AbortController(); const to = setTimeout(() => ctl.abort(), 30000);
        try {
          const r = await fetch(url, { method: 'POST', body: 'data=' + encodeURIComponent(query), headers: { 'content-type': 'application/x-www-form-urlencoded' }, signal: ctl.signal });
          if (!r.ok) throw new Error('Overpass ' + r.status);
          const j = await r.json();
          ovScore[url] += 1;
          return j;
        } catch (e) { lastErr = e; ovScore[url] -= 2; } finally { clearTimeout(to); }
      }
      await new Promise((res) => setTimeout(res, 2000 * (round + 1)));
    }
    throw lastErr;
  }
  // Vorbereitete Kacheln (aus dem Deutschland-Auszug von OpenStreetMap, siehe .github/netz-data)
  const KINDS = ['city', 'town', 'suburb', 'village'];
  let tileIndex;
  const tileCache = new Map();
  async function loadTileIndex() {
    if (tileIndex === undefined) {
      try { const r = await fetch('data/index.json'); tileIndex = r.ok ? new Set((await r.json()).tiles) : null; } catch { tileIndex = null; }
    }
    return tileIndex;
  }
  async function tilesFor(coarse) {
    const idx = await loadTileIndex();
    if (!idx) return null;
    // Kacheln der Strecke plus Rand von 0,25°, damit Orte knapp hinter der Kachelgrenze mitzählen
    const need = new Set();
    for (const [lat, lon] of coarse) for (const dl of [-0.25, 0, 0.25]) for (const dn of [-0.3, 0, 0.3]) need.add(`${Math.floor(lat + dl)}_${Math.floor(lon + dn)}`);
    const have = [...need].filter((k) => idx.has(k));
    // Punkte, deren eigene Kachel fehlt (Ausland) → dafür braucht es Overpass
    const uncovered = coarse.filter(([lat, lon]) => !idx.has(`${Math.floor(lat)}_${Math.floor(lon)}`));
    const elements = [], seenT = new Set();
    await Promise.all(have.map(async (k) => {
      if (!tileCache.has(k)) tileCache.set(k, fetch(`data/${k}.json`).then((r) => (r.ok ? r.json() : { p: [], t: [] })).catch(() => { tileCache.delete(k); return { p: [], t: [] }; }));
      const t = await tileCache.get(k);
      t.p.forEach((x, i) => elements.push({ type: 'node', id: `${k}/${i}`, lat: x[0], lon: x[1], tags: { place: KINDS[x[2]], name: x[3], population: x[4] || '' } }));
      for (const tu of t.t) if (!seenT.has(tu.i)) { seenT.add(tu.i); elements.push({ type: 'way', id: 't' + tu.i, tags: { tunnel: 'yes', 'tunnel:name': tu.n }, geometry: tu.g.map(([lat, lon]) => ({ lat, lon })) }); }
    }));
    return { elements, uncovered };
  }

  const envCache = new Map();
  async function envFor(legs) {
    let coarse = [];
    for (const l of legs) coarse.push(...M.simplify(l.line, 1500));
    const key = coarse.filter((_, i) => i % 5 === 0).map((p) => p.join(',')).join(';');
    if (envCache.has(key)) return envCache.get(key);
    const pre = await tilesFor(coarse);
    if (pre) {
      if (!pre.uncovered.length) { const env = M.prepareEnv({ elements: pre.elements }); env.missing = 0; envCache.set(key, env); return env; }
      coarse = pre.uncovered; // nur den Teil im Ausland bei Overpass abfragen
    }
    const chunks = [];
    for (let i = 0; i < coarse.length; i += 180) chunks.push(coarse.slice(Math.max(0, i - 1), i + 180));
    const elements = pre ? pre.elements : [];
    let done = 0, failed = 0;
    // höchstens 2 Abfragen gleichzeitig, damit Overpass nicht drosselt
    const queue = chunks.slice();
    await Promise.all([0, 1].map(async (worker) => {
      while (queue.length) {
        const c = queue.shift();
        const ll = c.map((p) => p.join(',')).join(',');
        const q = `[out:json][timeout:25];
way[railway~"^(rail|light_rail|subway|narrow_gauge)$"][tunnel~"^(yes|building_passage|culvert)$"](around:40,${ll});out tags geom;
node[place~"^(city|town)$"](around:15000,${ll});out body;
node[place~"^(village|suburb)$"](around:3500,${ll});out body;`;
        try { const res = await overpass(q, worker); elements.push(...(res.elements || [])); }
        catch { failed++; }
        status(`Lade Orte und Tunnel entlang der Strecke … ${++done}/${chunks.length}`);
      }
    }));
    const seen = new Set();
    const env = M.prepareEnv({ elements: elements.filter((e) => { const k = e.type + e.id; if (seen.has(k)) return false; seen.add(k); return true; }) });
    env.missing = failed / chunks.length;
    if (!failed) envCache.set(key, env);
    return env;
  }

  async function pick(i) {
    const it = journeys[i];
    const legs = legsOf(it);
    if (!legs.length) { status('Für diese Verbindung liefert die Auskunft keinen Streckenverlauf.', true); return; }
    $('#out').innerHTML = '';
    status('Lade Orte und Tunnel entlang der Strecke …');
    let env, envErr = null;
    try { env = await envFor(legs); }
    catch (e) { env = { places: [], tunnels: [], missing: 1 }; }
    if (env.missing > 0) envErr = env.missing >= 1 ? 'ganz' : 'teilweise';
    // Bahnhöfe liegen in Orten: als Ersatz/Ergänzung zu den OpenStreetMap-Orten
    env = { ...env, places: env.places.concat(stopPlaces(legs, env.missing > 0)) };
    current = { it, legs, env, envErr };
    render();
  }

  function stopPlaces(legs, strong) {
    const out = [];
    for (const l of legs) for (const st of l.stops) {
      if (!Number.isFinite(st.lat)) continue;
      const big = /hbf|hauptbahnhof|flughafen/i.test(st.name || '');
      out.push({ p: [st.lat, st.lon], kind: strong ? (big ? 'city' : 'town') : 'village', name: '', pop: 0 });
    }
    return out;
  }

  // ---------- Darstellung ----------
  let map;
  function render() {
    const { legs, env, envErr } = current;
    const meas = store.get('netz.meas', []);
    const pk = providerKey();
    const res = M.analyze(legs, env, { provider: pk, meas });
    const all = Object.keys(M.PROVIDERS).map((k) => ({ k, s: M.analyze(legs, env, { provider: k, meas }).summary }));
    status(envErr ? `Hinweis: Orte und Tunnel konnten ${envErr === 'ganz' ? 'nicht' : 'nur teilweise'} geladen werden, OpenStreetMap ist gerade überlastet. Ersatzweise zählen die Bahnhöfe als Ortschaften, Tunnel fehlen dort. Später nochmal versuchen ergibt eine genauere Schätzung.` : '', !!envErr);
    const S = res.summary;
    if (!S) { $('#out').innerHTML = '<p class="card">Keine Streckendaten.</p>'; return; }
    const lvl = M.levelOf(S.avg);
    const t0 = res.pts[0].t, t1 = res.pts[res.pts.length - 1].t;

    const worst = S.worst && S.worst.to.t - S.worst.from.t >= 2 * 60e3 ? S.worst : null;
    const whereOf = (x) => x.atStop ? x.atStop : x.near && x.near.d < 4000 ? x.near.name : null;
    const stem = (n) => String(n || '').toLowerCase().split(/[\s/(,-]+/)[0];
    const between = (a, b) => {
      const wa = whereOf(a), wb = whereOf(b);
      if (wa && wb && stem(wa) !== stem(wb)) return `${wa} → ${wb}`;
      if (wa) return `bei ${wa}`;
      return `zwischen ${a.prev || '?'} und ${a.next || '?'}`;
    };

    const tunnelsTotal = new Map();
    for (const x of res.pts) if (x.tunnel) tunnelsTotal.set(x.tunnel.name || `Tunnel ${x.tunnel.len} m`, x.tunnel.len);

    const bestOther = all.filter((a) => a.k !== pk).sort((a, b) => b.s.avg - a.s.avg)[0];

    let html = `
    <section class="card hero">
      <div class="score" style="--c:${lvl.color}"><b>${S.score}</b><span>von 100</span></div>
      <div>
        <h2>${esc(providerLabel())}: ${lvl.label}</h2>
        <p>Auf <b>${pct(S.usable)}</b> der Fahrt hast du gutes Netz zum Surfen und Streamen, auf <b>${pct(S.share.weak + S.share.none)}</b> wird es eng.</p>
        ${worst ? `<p>Längstes schlechtes Stück: <b>${hhmm(worst.from.t)}–${hhmm(worst.to.t)}</b> (${mins(worst.to.t - worst.from.t)}), ${esc(between(worst.from, worst.to))}.</p>` : '<p>Kein längeres Funkloch zu erwarten.</p>'}
      </div>
    </section>

    <section class="card">
      <h3>Wann ist das Netz wie gut?</h3>
      <div class="timeline">${res.segments.map((g) => `<span style="flex:${Math.max(1, (g.to.t - g.from.t) / 60e3 + 0.4)};background:${g.level.color}" title="${hhmm(g.from.t)}–${hhmm(g.to.t)}: ${g.level.label}"></span>`).join('')}</div>
      <div class="tl-axis"><span>${hhmm(t0)}</span><span>${hhmm(t0 + (t1 - t0) / 2)}</span><span>${hhmm(t1)}</span></div>
      <div class="legend">${M.LEVELS.map((l) => `<span><i style="background:${l.color}"></i>${l.label}<small> · ${l.hint}</small></span>`).join('')}</div>
    </section>

    <section class="card"><h3>Karte</h3><div id="map"></div></section>

    <section class="card">
      <h3>Abschnitt für Abschnitt</h3>
      <table class="segs"><thead><tr><th>Wann</th><th>Wo</th><th>Netz</th></tr></thead><tbody>
      ${res.segments.map((g, i) => {
        const legChange = i === 0 || res.segments[i - 1].leg !== g.leg;
        const leg = legs[g.leg];
        return `${legChange ? `<tr class="legrow"><td colspan="3">🚆 <b>${esc(leg.label)}</b>${leg.headsign ? ` Richtung ${esc(leg.headsign)}` : ''} <span class="muted">${esc(leg.from)} → ${esc(leg.to)}</span></td></tr>` : ''}
        <tr><td class="nowrap">${hhmm(g.from.t)}–${hhmm(g.to.t)}</td>
        <td>${esc(between(g.from, g.to))}<br><span class="muted small">${g.km.toFixed(1)} km${g.tunnels.size ? ' · 🚇 ' + esc([...g.tunnels].join(', ')) : ''}${g.measured ? ' · gemessen' : ''}</span></td>
        <td><span class="pill" style="background:${g.level.color}">${g.level.label}</span><br><span class="muted small hint">${g.level.hint}</span></td></tr>`;
      }).join('')}
      </tbody></table>
    </section>

    <section class="card">
      <h3>Vergleich der Netze auf dieser Fahrt</h3>
      ${all.sort((a, b) => b.s.avg - a.s.avg).map((a) => `
        <div class="cmp${a.k === pk ? ' me' : ''}"><span class="cmp-name">${esc(M.PROVIDERS[a.k].name)}</span>
        <span class="cmp-bar">${M.LEVELS.map((l) => `<i style="width:${a.s.share[l.key] * 100}%;background:${l.color}"></i>`).join('')}</span>
        <b>${a.s.score}</b></div>`).join('')}
      ${bestOther && bestOther.s.score - S.score >= 8 ? `<p class="small">Auf dieser Strecke wäre <b>${esc(M.PROVIDERS[bestOther.k].name)}</b> deutlich besser (${bestOther.s.score} statt ${S.score} Punkte).</p>` : ''}
    </section>

    <section class="card tips"><h3>Tipps für diese Fahrt</h3><ul>${tips(res, legs, tunnelsTotal, worst, between).map((t) => `<li>${t}</li>`).join('')}</ul></section>`;
    $('#out').innerHTML = html;
    drawMap(res);
  }

  function tips(res, legs, tunnels, worst, between) {
    const out = [];
    const firstBad = res.segments.find((g) => g.level.key === 'none' || (g.level.key === 'weak' && g.to.t - g.from.t > 3 * 60e3));
    if (firstBad) out.push(`Lade Podcasts, Serien und Karten <b>vor ${hhmm(firstBad.from.t)}</b> herunter. Danach kommt das erste schlechte Stück (${esc(between(firstBad.from, firstBad.to))}).`);
    if (worst) out.push(`Plane Telefonate und Videocalls nicht für <b>${hhmm(worst.from.t)}–${hhmm(worst.to.t)}</b>.`);
    const good = res.segments.filter((g) => g.level.key === 'top' && g.to.t - g.from.t >= 5 * 60e3);
    if (good.length) out.push(`Gute Zeitfenster für große Downloads oder Calls: ${good.slice(0, 4).map((g) => `<b>${hhmm(g.from.t)}–${hhmm(g.to.t)}</b>`).join(', ')}.`);
    const longT = [...tunnels].filter(([, len]) => len > 1000).sort((a, b) => b[1] - a[1]).slice(0, 3);
    if (longT.length) out.push(`Lange Tunnel: ${longT.map(([n, len]) => `${esc(n)} (${(len / 1000).toFixed(1)} km)`).join(', ')}.`);
    if (legs.some((l) => l.train === 'fast')) out.push('Im ICE gibt es kostenloses WLAN (WIFIonICE). Es nutzt aber dieselben Mobilfunknetze und hat in Funklöchern ebenfalls Aussetzer.');
    if (legs.some((l) => l.train === 'regional')) out.push('In älteren Regionalzügen dämpfen metallbedampfte Scheiben das Signal. Am offenen Übergang zwischen zwei Wagen oder an der Tür ist der Empfang oft besser.');
    out.push('Mit WLAN-Calling (WLAN-Call / Wi-Fi Calling) kannst du im Zug-WLAN telefonieren, auch wenn das Handynetz schwach ist.');
    return out;
  }

  function drawMap(res) {
    if (!window.L) { $('#map').innerHTML = '<p class="muted small">Karte nicht verfügbar (offline).</p>'; return; }
    if (map) { map.remove(); map = null; }
    map = L.map('map', { scrollWheelZoom: false });
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 18, attribution: '© OpenStreetMap' }).addTo(map);
    const all = [];
    for (let i = 1; i < res.pts.length; i++) {
      const a = res.pts[i - 1], b = res.pts[i];
      if (a.leg !== b.leg) continue;
      all.push(a.p);
      L.polyline([a.p, b.p], { color: b.level.color, weight: 6, opacity: 0.95 })
        .bindPopup(`<b>${hhmm(b.t)}</b> ${esc(b.label)}<br>${b.level.label}: ${b.level.hint}${b.tunnel ? `<br>🚇 ${esc(b.tunnel.name || 'Tunnel')} (${b.tunnel.len} m)` : ''}<br><small>${esc(b.why.join(', '))} · ${b.source}</small>`)
        .addTo(map);
    }
    all.push(res.pts[res.pts.length - 1].p);
    for (const l of current.legs) for (const s of [l.stops[0], l.stops[l.stops.length - 1]]) L.circleMarker([s.lat, s.lon], { radius: 5, color: '#111', fillColor: '#fff', fillOpacity: 1, weight: 2 }).bindTooltip(`${s.name} ${hhmm(s.t)}`).addTo(map);
    map.fitBounds(L.latLngBounds(all), { padding: [20, 20] });
  }

  // ---------- Selbst messen ----------
  let watchId = null, lastPos = null, timer = null, count = 0;
  const mStatus = (t) => { $('#measure-status').textContent = t; };
  const measCount = () => store.get('netz.meas', []).length;
  mStatus(`${measCount()} Messpunkte gespeichert.`);

  async function probe() {
    if (!lastPos) { mStatus('Warte auf Standort …'); return; }
    const t0 = performance.now();
    let ok = false;
    if (navigator.onLine) {
      const ctl = new AbortController(); const to = setTimeout(() => ctl.abort(), 8000);
      try { const r = await fetch(`ping.txt?${Date.now()}`, { cache: 'no-store', signal: ctl.signal }); ok = r.ok; await r.text(); } catch {} finally { clearTimeout(to); }
    }
    const ms = performance.now() - t0;
    let q = !ok ? 0.03 : ms < 150 ? 0.92 : ms < 300 ? 0.78 : ms < 600 ? 0.58 : ms < 1500 ? 0.36 : 0.2;
    const c = navigator.connection;
    if (ok && c && c.effectiveType) { if (c.effectiveType === 'slow-2g') q = Math.min(q, 0.12); else if (c.effectiveType === '2g') q = Math.min(q, 0.26); else if (c.effectiveType === '3g') q = Math.min(q, 0.55); }
    if (ok && c && Number.isFinite(c.downlink) && c.downlink > 0) { if (c.downlink < 1) q = Math.min(q, 0.4); else if (c.downlink >= 10) q = Math.max(q, 0.82); }
    const m = { lat: +lastPos.latitude.toFixed(5), lon: +lastPos.longitude.toFixed(5), q: +q.toFixed(2), provider: providerKey(), t: Date.now(), ms: ok ? Math.round(ms) : null };
    const all = store.get('netz.meas', []); all.push(m);
    if (all.length > 20000) all.splice(0, all.length - 20000);
    store.set('netz.meas', all);
    count++;
    mStatus(`Messung läuft (${providerLabel()}): ${count} neue Punkte. Zuletzt ${ok ? Math.round(ms) + ' ms' : 'keine Antwort'} → ${M.levelOf(q).label}. Lass die Seite offen.`);
  }

  $('#measure-btn').addEventListener('click', () => {
    if (watchId != null) {
      navigator.geolocation.clearWatch(watchId); clearInterval(timer); watchId = null;
      $('#measure-btn').textContent = 'Messung starten';
      mStatus(`Gestoppt. ${measCount()} Messpunkte gespeichert.`);
      if (current) render();
      return;
    }
    if (!navigator.geolocation) { mStatus('Dieses Gerät kann keinen Standort liefern.'); return; }
    count = 0;
    watchId = navigator.geolocation.watchPosition((p) => { lastPos = p.coords; }, (e) => mStatus('Kein Standort: ' + e.message), { enableHighAccuracy: true, maximumAge: 10000 });
    timer = setInterval(probe, 20000);
    setTimeout(probe, 4000);
    $('#measure-btn').textContent = 'Messung stoppen';
    mStatus('Messung läuft, warte auf Standort …');
  });
  $('#export-btn').addEventListener('click', () => {
    const blob = new Blob([JSON.stringify(store.get('netz.meas', []))], { type: 'application/json' });
    const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = `netz-messungen-${new Date().toISOString().slice(0, 10)}.json`; a.click();
  });
  $('#import-file').addEventListener('change', async (e) => {
    const f = e.target.files[0]; if (!f) return;
    try {
      const add = JSON.parse(await f.text()).filter((m) => Number.isFinite(m.lat) && Number.isFinite(m.lon) && Number.isFinite(m.q) && M.PROVIDERS[m.provider]);
      const all = store.get('netz.meas', []).concat(add);
      store.set('netz.meas', all.slice(-20000));
      mStatus(`${add.length} Messpunkte importiert, ${measCount()} insgesamt.`);
      if (current) render();
    } catch { mStatus('Die Datei konnte nicht gelesen werden.'); }
  });
  $('#clear-btn').addEventListener('click', () => {
    if (!confirm('Alle eigenen Messungen löschen?')) return;
    store.set('netz.meas', []); mStatus('Alle Messungen gelöscht.'); if (current) render();
  });
})();
