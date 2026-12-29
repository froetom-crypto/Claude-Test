// Computergegner mit verschiedener Spielstärke. Alle sehen nur, was auch ein Mensch am Tisch sieht:
// offene Karten und was schon abgelegt wurde. Verdeckte Werte und die Reihenfolge im Stapel bleiben unbekannt.
//   patzer: Anteil unüberlegter Züge   paar: wie viel ein begonnener Dreier zählt   dreier: erkennt fertige Dreier
//   nimm: ab welchem Vorteil die offene Karte genommen wird   ende: achtet darauf, wann die Runde endet
//   zaehlt: merkt sich abgelegte Karten   rechnet: so viele Partien spielt er im Kopf je Möglichkeit durch
const Gegner = (() => {
  // wert: gemessen in über 2500 Partien gegeneinander (test/turnier.cjs), gerechnet wie die Elo-Zahl im Schach
  const liste = [
    { id: 'mika', name: 'Mika', wert: 450, stufe: 'Anfänger', art: 'Tauscht meistens nach Gefühl.', patzer: .6, paar: 0, dreier: 0, nimm: 5 },
    { id: 'trude', name: 'Trude', wert: 720, stufe: 'Anfänger', art: 'Deckt am liebsten einfach alles auf.', patzer: .3, paar: 0, dreier: 0, nimm: 6, neugier: 4 },
    { id: 'kalle', name: 'Kalle', wert: 950, stufe: 'Hobbyspieler', art: 'Nimmt am liebsten kleine Karten.', patzer: .1, paar: 0, dreier: 0, nimm: 4 },
    { id: 'nele', name: 'Nele', wert: 1000, stufe: 'Hobbyspieler', art: 'Ordentlich, aber oft abgelenkt.', patzer: .1, paar: .25, dreier: 1, nimm: 3 },
    { id: 'bruno', name: 'Bruno', wert: 1110, stufe: 'Könner', art: 'Sammelt mit Geduld drei Gleiche.', patzer: 0, paar: .35, dreier: 1, nimm: 3 },
    { id: 'yara', name: 'Yara', wert: 1190, stufe: 'Könner', art: 'Weiß genau, wann eine Runde enden muss.', patzer: 0, paar: .35, dreier: 1, nimm: 2.5, ende: 1, zaehlt: 1 },
    { id: 'viktor', name: 'Viktor', wert: 1250, stufe: 'Meister', art: 'Zählt alle Karten mit und denkt voraus.', patzer: 0, paar: .35, dreier: 1, nimm: 2.5, ende: 1, zaehlt: 1, rechnet: 60, mut: 1.5 },
    { id: 'ada', name: 'Ada', wert: 1300, stufe: 'Meister', art: 'Spielt jeden Zug im Kopf durch.', patzer: 0, paar: .35, dreier: 1, nimm: 2.5, ende: 1, zaehlt: 1, rechnet: 250, zeit: 250 },
  ];
  // Trainer mit eingestellter Stärke: 'nele:5' heißt Nele, spielt aber wie Stufe 5 (Yara). Ohne Zahl gilt die eigene.
  const wer = t => liste.find(g => g.id === String(t).split(':')[0]);
  const grad = t => { const n = String(t).split(':')[1]; return liste[n] ? +n : liste.indexOf(wer(t)); };
  const finde = t => wer(t) && liste[grad(t)];
  const KLUG = finde('yara'), ZU = 99, WEG = 98; // Feld: Wert, ZU = verdeckt, WEG = abgeräumt
  const wuerfel = n => Math.floor(Math.random() * n);

  // Alle Karten, die noch niemand gesehen hat (Stapel und verdeckte Felder), gemischt
  function ungesehen(s) {
    const z = new Array(15).fill(10); z[0] = 5; z[2] = 15;
    const ab = v => { z[v + 2]--; };
    s.ablage.forEach(ab); if (s.hand) ab(s.hand.v); s.spieler.forEach(p => p.karten.forEach(c => { if (c && c.auf) ab(c.v); }));
    const r = []; z.forEach((n, i) => { while (n-- > 0) r.push(i - 2); }); return r;
  }
  const schnitt = a => a.length ? a.reduce((x, y) => x + y, 0) / a.length : 5;
  const felder = p => p.karten.map(c => c ? (c.auf ? c.v : ZU) : WEG);
  const stand = (k, m) => { let r = 0; for (let i = 0; i < 12; i++) if (k[i] === ZU) r += m; else if (k[i] !== WEG) r += k[i]; return r; };
  const verdeckt = k => { let n = 0; for (let i = 0; i < 12; i++) if (k[i] === ZU) n++; return n; };

  // Vorteil, wenn Karte v auf Feld i kommt
  function nutzen(k, i, v, g, m) {
    const a = k[(i + 4) % 12], b = k[(i + 8) % 12], alt = k[i]; let n = (alt === ZU ? m : alt) - v;
    if (a === v && b === v) return n + (g.dreier ? 3 * v : 0);
    if (g.paar) { if (a === v || b === v) n += v * g.paar; if (alt !== ZU && (a === alt || b === alt)) n -= alt * g.paar; }
    return n;
  }
  // Wie viel kostet es, jetzt die Runde zu beenden? Verlierer zählen doppelt.
  // Zieht sich die Runde endlos, weil keiner beenden will, wächst die Ungeduld.
  let ungeduld = 0;
  function schluss(k, i, v, alle, ich, m) {
    const a = k[(i + 4) % 12], b = k[(i + 8) % 12], mein = stand(k, m) - (k[i] === ZU ? m : k[i]) + (a === v && b === v ? -2 * v : v); let best = 999;
    for (let p = 0; p < alle.length; p++) if (p !== ich) best = Math.min(best, stand(alle[p], m) - 1.5);
    return (mein < best ? 3 : -Math.max(4, mein)) + ungeduld;
  }
  function bestes(alle, ich, v, g, m, runter) {
    const k = alle[ich], letzte = g.ende && !runter && verdeckt(k) === 1; let f = -1, w = -999;
    for (let i = 0; i < 12; i++) {
      if (k[i] === WEG) continue;
      let n = nutzen(k, i, v, g, m); if (letzte && k[i] === ZU) n += schluss(k, i, v, alle, ich, m);
      if (n > w) { w = n; f = i; }
    }
    return { f, w };
  }
  // Feld zum Umdrehen: gern dort, wo schon ein Paar liegt
  function umdrehen(k, g) {
    let f = -1, w = -1;
    for (let i = 0; i < 12; i++) if (k[i] === ZU) { const a = k[(i + 4) % 12], b = k[(i + 8) % 12], n = (g.paar && a === b && a > 0 && a < 13 ? 2 : 0) + Math.random(); if (n > w) { w = n; f = i; } }
    return f;
  }
  // Lohnt sich Ablegen und Umdrehen mehr als der beste Tausch?
  const ablegen = (alle, ich, b, g, m, runter) => {
    const k = alle[ich]; let w = g.neugier || .4;
    if (g.ende && !runter && verdeckt(k) === 1) w += schluss(k, k.indexOf(ZU), m, alle, ich, m);
    return b.w < w;
  };

  // Eine Runde im Kopf zu Ende spielen. Ergebnis: Vorsprung vor den anderen
  function zuEnde(alle, ich, dran, ende, stapel, oben, blind) {
    const N = alle.length, m = 5; let q = 0;
    const lege = (p, i, v) => { const k = alle[p], alt = k[i] === ZU ? blind[p][i] : k[i], a = (i + 4) % 12, b = (i + 8) % 12; k[i] = v; oben = alt; if (k[a] === v && k[b] === v) { k[i] = k[a] = k[b] = WEG; oben = v; } };
    for (let zug = 0; zug < 40 * N && q < stapel.length; zug++) {
      if (dran === ende) break;
      const k = alle[dran], runter = ende >= 0, o = bestes(alle, dran, oben, KLUG, m, runter);
      if (o.w >= KLUG.nimm) lege(dran, o.f, oben);
      else { const v = stapel[q++], b = bestes(alle, dran, v, KLUG, m, runter); if (verdeckt(k) && ablegen(alle, dran, b, KLUG, m, runter)) { const i = umdrehen(k, KLUG); lege(dran, i, blind[dran][i]); oben = v; } else lege(dran, b.f, v); }
      if (ende < 0 && !verdeckt(k)) ende = dran;
      dran = (dran + 1) % N;
    }
    const pkt = alle.map((k, p) => {
      const w = k.map((v, i) => v === ZU ? blind[p][i] : v); let r = 0;
      for (let c = 0; c < 4; c++) if (w[c] !== WEG && !(w[c] === w[c + 4] && w[c] === w[c + 8])) r += w[c] + w[c + 4] + w[c + 8];
      return r;
    });
    if (ende >= 0 && pkt[ende] > 0 && pkt.some((x, i) => i !== ende && x <= pkt[ende])) pkt[ende] *= 2;
    let rest = 0; pkt.forEach((x, i) => { if (i !== ich) rest += x; });
    return rest / (N - 1) - pkt[ich];
  }
  // Alle sinnvollen Möglichkeiten mit denselben ausgedachten Karten vergleichen. Vorn steht der Zug nach Gespür:
  // Davon weicht er nur ab, wenn die Rechnung deutlich genug dagegen spricht.
  function rechne(s, ich, g, kand) {
    if (kand.length < 2) return kand[0];
    const pool = ungesehen(s), start = s.spieler.map(felder), summe = kand.map(() => 0), quadrat = kand.map(() => 0), bis = Date.now() + (g.zeit || 160); let n = 0;
    for (; n < g.rechnet && (n < 8 || Date.now() < bis); n++) {
      const d = pool.slice(); for (let i = d.length - 1; i > 0; i--) { const j = wuerfel(i + 1), t = d[i]; d[i] = d[j]; d[j] = t; }
      const blind = start.map(k => k.map(v => v === ZU ? d.pop() : 0));
      let erste = 0;
      kand.forEach((a, x) => {
        const alle = start.map(k => k.slice()), k = alle[ich], st = d.slice(); let oben = s.ablage[s.ablage.length - 1] ?? 0, runter = s.schluss >= 0, v = a.v;
        if (a.art === 'stapel') { v = st.shift() ?? 5; const b = bestes(alle, ich, v, KLUG, 5, runter); a = verdeckt(k) && ablegen(alle, ich, b, KLUG, 5, runter) ? { feld: umdrehen(k, KLUG), v, auf: 1 } : { feld: b.f, v }; }
        const i = a.feld, neu = a.auf ? blind[ich][i] : v, alt = k[i] === ZU ? blind[ich][i] : k[i], p = (i + 4) % 12, q = (i + 8) % 12;
        k[i] = neu; oben = a.auf ? v : alt; if (k[p] === neu && k[q] === neu) { k[i] = k[p] = k[q] = WEG; oben = neu; }
        const e = zuEnde(alle, ich, (ich + 1) % alle.length, runter ? s.schluss : verdeckt(k) ? -1 : ich, st, oben, blind);
        if (x) { summe[x] += e - erste; quadrat[x] += (e - erste) ** 2; } else erste = e;
      });
    }
    let b = 0, w = 0; summe.forEach((x, i) => { const d = x / n, f = Math.sqrt(Math.max(.01, quadrat[i] / n - d * d) / n); if (i && d > (g.mut ?? 1) * f && d > w) { b = i; w = d; } }); return kand[b];
  }
  // Je Spalte und Inhalt nur ein Feld, dann die besten n
  function auswahl(k, v, g, m, n) {
    const da = new Set(), r = [];
    for (let i = 0; i < 12; i++) if (k[i] !== WEG) { const x = i % 4 + ':' + k[i]; if (!da.has(x)) { da.add(x); r.push({ art: 'feld', feld: i, v, w: nutzen(k, i, v, g, m) }); } }
    return r.sort((a, b) => b.w - a.w).slice(0, n);
  }

  // Stellt den Zug nach Gespür nach vorn: Feld f oder, bei -1, den ersten Eintrag
  function vorn(kand, f, k, v) {
    if (f < 0) return kand;
    return [{ art: 'feld', feld: f, v }, ...kand.filter(a => a.art !== 'feld' || a.feld % 4 !== f % 4 || k[a.feld] !== k[f])];
  }

  // Der nächste Schritt für Spieler ich. Ohne bekannten Namen spielt ein ordentlicher Durchschnitt.
  function zug(s, ich, id) {
    let g = finde(id) || finde('bruno'); ungeduld = Math.max(0, (s.n - (s.seit ?? s.n)) / s.spieler.length / 2 - 25) * 2;
    if (ungeduld && g.rechnet) g = { ...g, rechnet: 0 };
    const alle = s.spieler.map(felder), k = alle[ich], zu = []; k.forEach((v, i) => { if (v === ZU) zu.push(i); });
    if (s.phase === 'aufdecken') { // zwei in verschiedenen Spalten
      const offen = k.findIndex(v => v !== ZU), w = zu.filter(i => offen < 0 || i % 4 !== offen % 4); return { art: 'feld', feld: w[wuerfel(w.length)] };
    }
    const pool = g.zaehlt ? ungesehen(s) : [], m = g.zaehlt ? schnitt(pool) : 5, runter = s.schluss >= 0, da = k.map((v, i) => i).filter(i => k[i] !== WEG), patzt = Math.random() < g.patzer;
    if (s.phase === 'ziehen') {
      const v = s.ablage[s.ablage.length - 1]; if (patzt) return { art: v <= 4 && Math.random() < .5 ? 'ablage' : 'stapel' };
      const b = bestes(alle, ich, v, g, m, runter), nimmt = b.w >= g.nimm;
      if (!g.rechnet) return { art: nimmt ? 'ablage' : 'stapel' };
      return { art: rechne(s, ich, g, vorn([{ art: 'stapel' }, ...auswahl(k, v, g, m, 3)], nimmt ? b.f : -1, k, v)).art === 'stapel' ? 'stapel' : 'ablage' };
    }
    if (s.phase === 'umdrehen') {
      if (g.rechnet) { const da2 = new Set(), c = [umdrehen(k, g), ...zu].filter(i => !da2.has(i % 4) && da2.add(i % 4)); if (c.length > 1) return { art: 'feld', feld: rechne(s, ich, g, c.map(i => ({ feld: i, auf: 1, v: s.ablage[s.ablage.length - 1] }))).feld }; }
      return { art: 'feld', feld: umdrehen(k, g) };
    }
    const v = s.hand.v, weg = s.hand.von === 'stapel' && zu.length > 0;
    if (patzt) return weg && Math.random() < .5 ? { art: 'weg' } : { art: 'feld', feld: (v <= 5 && zu.length ? zu : da)[wuerfel(v <= 5 && zu.length ? zu.length : da.length)] };
    const b = bestes(alle, ich, v, g, m, runter), wirft = weg && ablegen(alle, ich, b, g, m, runter);
    if (g.rechnet) { const a = rechne(s, ich, g, vorn([...(weg ? [{ art: 'weg', feld: umdrehen(k, g), auf: 1, v }] : []), ...auswahl(k, v, g, m, 4)], wirft ? -1 : b.f, k, v)); return a.art === 'weg' ? { art: 'weg' } : { art: 'feld', feld: a.feld }; }
    return wirft ? { art: 'weg' } : { art: 'feld', feld: b.f };
  }
  return { liste, wer, grad, finde, zug };
})();
if (typeof module !== 'undefined') module.exports = Gegner;
