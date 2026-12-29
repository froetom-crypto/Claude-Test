// Misst die Spielstärke: node test/turnier.cjs [Spiele je Paar] [Teil/Teile]. Ausgabe je Paar: a b Siege-von-a Spiele
const R = require('../regeln.js'), G = require('../gegner.js'), [je = 200, teil = '0/1'] = process.argv.slice(2), [t, T] = teil.split('/').map(Number);
G.liste.forEach(g => { g.zeit = 1e6; }); let nr = 0; // feste Zahl an Rechnungen, unabhängig vom Tempo des Geräts
const partie = wer => {
  const s = R.neu(); s.spieler = wer.map(w => ({ name: w, bot: w })); R.neuesSpiel(s);
  for (let n = 0; s.phase !== 'spielende'; n++) {
    if (n > 20000) throw Error('endlos'); if (s.phase === 'rundenende') { R.neueRunde(s); continue; }
    const w = s.phase === 'aufdecken' ? s.spieler.findIndex(p => p.karten.filter(c => c.auf).length < 2) : s.dran;
    if (!R.zug(s, w, G.zug(s, w, wer[w]))) throw Error('ungültiger Zug von ' + wer[w]);
  }
  return s.spieler.map(p => p.summe);
};
const L = G.liste.map(g => g.id);
for (let a = 0; a < L.length; a++) for (let b = a + 1; b < L.length; b++) { if (nr++ % T !== t) continue; let x = 0; const n = Math.ceil(je / (G.finde(L[b]).rechnet > 50 ? 2 : 1)); for (let i = 0; i < n; i++) { const [p, q] = partie([L[a], L[b]]); x += p < q ? 1 : p === q ? .5 : 0; } console.log(L[a], L[b], x, n); }
