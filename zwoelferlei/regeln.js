// Spielregeln, ohne Oberfläche und ohne Netz. Läuft im Browser und in Node (Test).
// 3 Reihen zu 4 Karten; Feld i liegt in Spalte i % 4. Karte: {v, auf}, abgeräumt: null.
const Regeln = (() => {
  const mische = a => { for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
  // 150 Karten: 5 × −2, 10 × −1, 15 × 0, je 10 × 1 bis 12
  const deck = () => { const d = []; for (let v = -2; v <= 12; v++) for (let n = v === -2 ? 5 : v === 0 ? 15 : 10; n--;) d.push(v); return d; };
  const spalte = i => [i % 4, i % 4 + 4, i % 4 + 8];
  const alleOffen = k => k.every(c => !c || c.auf);
  const offeneSumme = k => k.reduce((s, c) => s + (c && c.auf ? c.v : 0), 0);

  const neu = () => ({ phase: 'warten', spieler: [], runde: 0, n: 0, zuletzt: null });

  function neueRunde(s) {
    const d = mische(deck());
    s.runde++;
    s.spieler.forEach(p => { p.karten = d.splice(0, 12).map(v => ({ v, auf: false })); });
    Object.assign(s, { stapel: d, ablage: [d.pop()], hand: null, phase: 'aufdecken', dran: -1, beginnt: s.runde === 1 ? -1 : s.schluss, schluss: -1, zuletzt: null, seit: s.n });
  }
  function neuesSpiel(s) {
    s.spieler.forEach(p => { p.summe = 0; p.runden = []; });
    s.runde = 0; s.schluss = -1; neueRunde(s);
  }

  // Drei gleiche offene Karten übereinander kommen auf die Ablage.
  function raeumeAb(s, wer, i) {
    const k = s.spieler[wer].karten, f = spalte(i);
    if (!f.every(x => k[x] && k[x].auf && k[x].v === k[f[0]].v)) return null;
    const v = k[f[0]].v;
    f.forEach(x => { k[x] = null; s.ablage.push(v); });
    return { felder: f, v };
  }

  function abrechnen(s) {
    s.spieler.forEach((p, w) => { p.karten.forEach(c => { if (c) c.auf = true; }); for (let c = 0; c < 4; c++) raeumeAb(s, w, c); });
    const pkt = s.spieler.map(p => offeneSumme(p.karten));
    const e = s.schluss;
    // Wer beendet hat und nicht allein die wenigsten Punkte hat, zählt doppelt (nur Pluspunkte).
    s.doppelt = pkt[e] > 0 && pkt.some((x, i) => i !== e && x <= pkt[e]);
    if (s.doppelt) pkt[e] *= 2;
    s.spieler.forEach((p, i) => { p.runden.push(pkt[i]); p.summe += pkt[i]; });
    s.phase = s.spieler.some(p => p.summe >= 100) ? 'spielende' : 'rundenende';
    s.dran = -1;
  }

  function zugEnde(s, wer) {
    if (s.schluss < 0 && alleOffen(s.spieler[wer].karten)) s.schluss = wer;
    s.hand = null;
    s.dran = (wer + 1) % s.spieler.length;
    if (s.dran === s.schluss) abrechnen(s); else s.phase = 'ziehen';
  }

  // a: {art: 'stapel' | 'ablage' | 'zurueck' | 'weg' | 'feld', feld}. Gibt false zurück, wenn der Zug nicht erlaubt ist.
  function zug(s, wer, a) {
    const p = s.spieler[wer];
    if (!p || !a || !p.karten) return false;
    const i = a.feld, c = Number.isInteger(i) && i >= 0 && i < 12 ? p.karten[i] : null;
    const merke = z => { s.zuletzt = { n: ++s.n, wer, ...z }; };

    if (s.phase === 'aufdecken') {
      if (a.art !== 'feld' || !c || c.auf || p.karten.filter(x => x.auf).length >= 2) return false;
      c.auf = true; merke({ art: 'auf', feld: i });
      if (s.spieler.every(q => q.karten.filter(x => x.auf).length === 2)) {
        const su = s.spieler.map(q => offeneSumme(q.karten));
        s.dran = s.beginnt >= 0 ? s.beginnt : su.indexOf(Math.max(...su));
        s.phase = 'ziehen';
      }
      return true;
    }
    if (wer !== s.dran) return false;
    if (s.phase === 'ziehen') {
      if (a.art === 'stapel') {
        if (!s.stapel.length) { const oben = s.ablage.pop(); s.stapel = mische(s.ablage); s.ablage = [oben]; }
        s.hand = { v: s.stapel.pop(), von: 'stapel' };
      } else if (a.art === 'ablage') s.hand = { v: s.ablage.pop(), von: 'ablage' };
      else return false;
      s.phase = 'legen'; merke({ art: 'nimmt', von: a.art });
      return true;
    }
    if (s.phase === 'legen') {
      if (a.art === 'zurueck' && s.hand.von === 'ablage') { s.ablage.push(s.hand.v); s.hand = null; s.phase = 'ziehen'; merke({ art: 'zurueck' }); return true; }
      if (a.art === 'weg' && s.hand.von === 'stapel') { s.ablage.push(s.hand.v); s.hand = null; s.phase = 'umdrehen'; merke({ art: 'weg' }); return true; }
      if (a.art !== 'feld' || !c) return false;
      const neuV = s.hand.v;
      s.ablage.push(c.v); p.karten[i] = { v: neuV, auf: true };
      merke({ art: 'tausch', feld: i, v: neuV, alt: c.v, reihe: raeumeAb(s, wer, i) });
      zugEnde(s, wer);
      return true;
    }
    if (s.phase === 'umdrehen') {
      if (a.art !== 'feld' || !c || c.auf) return false;
      c.auf = true;
      merke({ art: 'auf', feld: i, v: c.v, reihe: raeumeAb(s, wer, i) });
      zugEnde(s, wer);
      return true;
    }
    return false;
  }

  // Was Spieler `ich` sehen darf. Verdeckte Werte und Geräte-Kennungen verlassen den Gastgeber nie.
  const sicht = (s, ich) => ({
    phase: s.phase, runde: s.runde, dran: s.dran, schluss: s.schluss, doppelt: s.doppelt, hand: s.hand, zuletzt: s.zuletzt, ich,
    stapel: s.stapel ? s.stapel.length : 0, ablage: s.ablage ? s.ablage.slice(-1)[0] ?? null : null,
    spieler: s.spieler.map(p => ({ name: p.name, bot: p.bot || false, da: !!p.da, summe: p.summe, runden: p.runden,
      karten: p.karten && p.karten.map(c => c ? (c.auf ? c.v : '?') : null) }))
  });

  // Computergegner: entscheidet nur mit dem, was auf dem Tisch offen liegt.
  function computer(s, wer) {
    const k = s.spieler[wer].karten, zu = k.map((c, i) => c && !c.auf ? i : -1).filter(i => i >= 0);
    const irgend = () => zu[Math.floor(Math.random() * zu.length)];
    const wert = c => c ? (c.auf ? c.v : 5) : 0, schaetz = q => q.karten.reduce((x, c) => x + wert(c), 0);
    const hinten = s.schluss < 0 && zu.length === 1 && s.spieler.some((q, i) => i !== wer && schaetz(q) <= schaetz(s.spieler[wer]));
    const beste = v => {
      let b = { g: -99 };
      k.forEach((c, i) => {
        if (!c) return;
        const nb = spalte(i).filter(x => x !== i).map(x => k[x]), gleich = nb.filter(x => x && x.auf && x.v === v).length;
        let g = wert(c) - v;
        if (gleich === 2) g += 3 * v; else if (gleich === 1) g += v * 0.35;
        if (c.auf && nb.some(x => x && x.auf && x.v === c.v)) g -= c.v * 0.35;
        if (hinten && !c.auf) g -= 6;
        if (g > b.g) b = { g, i };
      });
      return b;
    };
    if (s.phase === 'aufdecken' || s.phase === 'umdrehen') return { art: 'feld', feld: irgend() };
    if (s.phase === 'ziehen') return { art: beste(s.ablage[s.ablage.length - 1]).g >= 3 ? 'ablage' : 'stapel' };
    const b = beste(s.hand.v);
    if (s.hand.von === 'ablage' || b.g > (hinten ? -4 : 0.4)) return { art: 'feld', feld: b.i };
    return { art: 'weg' };
  }

  return { deck, neu, neuesSpiel, neueRunde, zug, sicht, computer, offeneSumme };
})();
if (typeof module !== 'undefined') module.exports = Regeln;
