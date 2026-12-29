// node test/regeln.cjs: Einzelfälle und 800 Partien Computer gegen Computer
const R = require('../regeln.js'), A = require('assert');
const d = R.deck(); A.equal(d.length, 150); A.equal(d.filter(v => v === -2).length, 5); A.equal(d.filter(v => v === 0).length, 15); A.equal(d.filter(v => v === 12).length, 10);
const tisch = (karten, rest) => ({ ...R.neu(), runde: 1, schluss: -1, dran: 0, phase: 'ziehen', stapel: [1, 1, 1], ablage: [5], hand: null, spieler: karten.map((k, i) => ({ name: 'P' + i, summe: 0, runden: [], karten: k.map(v => typeof v === 'string' ? { v: +v, auf: false } : { v, auf: true }) })), ...rest });
const voll = v => Array.from({ length: 12 }, (_, i) => v + (i % 2));
{ // Drei gleiche: erst die getauschte Karte, darüber die Reihe
  const s = tisch([[5, 1, 1, 1, 5, 2, 2, 2, 9, '3', 3, 3], voll(1)]);
  A(R.zug(s, 0, { art: 'ablage' })); A(!R.zug(s, 0, { art: 'weg' })); A(R.zug(s, 0, { art: 'feld', feld: 8 }));
  A.deepEqual(s.ablage, [9, 5, 5, 5]); A.equal(s.spieler[0].karten[0], null); A.equal(s.dran, 1); A(!R.zug(s, 0, { art: 'stapel' }));
}
{ // Beenden ohne allein die wenigsten Punkte zählt doppelt, auch bei Gleichstand
  const k = [1, 2, 3, 4, 2, 3, 4, 5, 3, 4, 5, '6'], s = tisch([k, [...k.slice(0, 11), 12]], { stapel: [6, 12] });
  R.zug(s, 0, { art: 'stapel' }); R.zug(s, 0, { art: 'weg' }); A(!R.zug(s, 0, { art: 'feld', feld: 0 })); R.zug(s, 0, { art: 'feld', feld: 11 });
  A.equal(s.schluss, 0); A.equal(s.phase, 'ziehen'); R.zug(s, 1, { art: 'stapel' }); R.zug(s, 1, { art: 'feld', feld: 11 });
  A.equal(s.phase, 'rundenende'); A.equal(s.doppelt, true); A.equal(s.spieler[0].summe, 84); A.equal(s.spieler[1].summe, 42);
}
{ // Minuspunkte werden nicht verdoppelt
  const s = tisch([[-2, -1, 0, 0, -1, 0, -1, -1, -1, -1, 0, '0'], [-2, -2, -2, -2, -1, -1, -1, -1, 0, 0, 0, 0]], { stapel: [12] });
  R.zug(s, 0, { art: 'stapel' }); R.zug(s, 0, { art: 'weg' }); R.zug(s, 0, { art: 'feld', feld: 11 }); R.zug(s, 1, { art: 'stapel' }); R.zug(s, 1, { art: 'feld', feld: 11 });
  A.equal(s.doppelt, s.spieler[0].summe > 0);
}
{ // leerer Stapel wird aus der Ablage neu gemischt
  const s = tisch([voll(1), voll(3)], { stapel: [], ablage: [7, 8, 9] }); R.zug(s, 0, { art: 'stapel' }); A([7, 8].includes(s.hand.v)); A.deepEqual(s.ablage, [9]);
}
{ // Verdecktes verrät die Sicht nicht
  const s = R.neu(); s.spieler = [{ id: 'geheim', name: 'A' }, { id: 'x', name: 'B' }]; R.neuesSpiel(s);
  const t = R.sicht(s, 0); A(!JSON.stringify(t).includes('geheim')); A(t.spieler.every(p => p.karten.every(c => c === '?'))); A.equal(typeof t.stapel, 'number');
}
let runden = 0, doppelt = 0, zuege = 0;
for (let g = 0; g < 800; g++) {
  const s = R.neu(); s.spieler = Array.from({ length: 2 + g % 7 }, (_, i) => ({ name: 'P' + i })); R.neuesSpiel(s);
  for (let n = 0; s.phase !== 'spielende'; n++) {
    A(n < 20000, 'endlos');
    if (s.phase === 'rundenende') { runden++; if (s.doppelt) doppelt++; const e = s.schluss; R.neueRunde(s); A.equal(s.beginnt, e); continue; }
    const w = s.phase === 'aufdecken' ? s.spieler.findIndex(p => p.karten.filter(c => c.auf).length < 2) : s.dran;
    A(R.zug(s, w, R.computer(s, w)), 'Computer macht ungültigen Zug'); zuege++;
    const alle = [...s.stapel, ...s.ablage, ...(s.hand ? [s.hand.v] : []), ...s.spieler.flatMap(p => p.karten.filter(Boolean).map(c => c.v))];
    A.equal(alle.length, 150); if (n % 50 === 0) A.deepEqual(alle.sort((a, b) => a - b), R.deck());
  }
  A(s.spieler.some(p => p.summe >= 100));
}
// Trainer: jeder Zug gültig, jede Partie endet, auch wenn zwei Starke gleichauf liegen und keiner beenden will
const G = require('../gegner.js'); G.liste.forEach(g => { if (g.rechnet) g.rechnet = 4; }); let trainer = 0, laengste = 0;
for (let g = 0; g < 140; g++) {
  const s = R.neu(), L = G.liste; s.spieler = Array.from({ length: 2 + g % 7 }, (_, i) => ({ bot: g % 2 ? L[(g + i * 3) % 8].id : ['yara', 'ada', 'viktor'][(g + i) % 3] })); R.neuesSpiel(s);
  for (let n = 0; s.phase !== 'spielende'; n++) {
    if (s.phase === 'rundenende') { R.neueRunde(s); continue; }
    A(s.n - s.seit < 200 * s.spieler.length, 'Runde endet nicht'); laengste = Math.max(laengste, (s.n - s.seit) / s.spieler.length);
    const w = s.phase === 'aufdecken' ? s.spieler.findIndex(p => p.karten.filter(c => c.auf).length < 2) : s.dran;
    A(R.zug(s, w, G.zug(s, w, s.spieler[w].bot)), 'ungültiger Zug'); trainer++;
  }
}
{ const s = tisch([[1, 1, 2, 2, 3, 3, 4, 4, 0, 0, 1, '1'], [1, 1, 2, 2, 3, 3, 4, 4, 0, 0, 1, '1']], { stapel: Array(60).fill(12), n: 0, seit: 0 }); // Patt
  while (['ziehen', 'legen', 'umdrehen'].includes(s.phase)) { A(s.n < 1000, 'Patt endet nicht'); A(R.zug(s, s.dran, G.zug(s, s.dran, 'yara'))); } }
A.equal(G.finde('nele:5').id, 'yara'); A.equal(G.finde('nele').id, 'nele'); A.equal(G.wer('nele:5').id, 'nele'); A.equal(G.finde(true), undefined);
console.log(`ok: 140 Partien der Trainer, ${trainer} Züge, längste Runde ${Math.round(laengste)} Schritte je Spieler`);
console.log(`ok: 800 Partien, ${runden} Runden, ${doppelt} doppelt gezählt, ${zuege} Züge`);
