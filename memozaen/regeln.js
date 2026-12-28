// Spielregeln ohne Oberfläche, damit sie sich einzeln testen lassen
const passt = (leiste, i, jahr) =>
  (i === 0 || leiste[i - 1].jahr <= jahr) && (i === leiste.length || jahr <= leiste[i].jahr);

const mischen = (a) => {
  a = [...a];
  for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; }
  return a;
};

const einsortieren = (leiste, karte) => { leiste.push(karte); leiste.sort((a, b) => a.jahr - b.jahr); };

function neuesSpiel({ namen, ziel, ab, nurTon }) {
  const solo = namen.length === 1;
  const stapel = mischen(KARTEN.filter((k) => k.jahr >= ab && (!nurTon || k.ton)));
  const s = { solo, ziel, ab, nurTon, stapel, ablage: [], dran: 0, phase: 'legen', leben: 3,
    teams: namen.map((name) => ({ name, pinsel: 2, leiste: [stapel.pop()] })) };
  ziehen(s);
  return s;
}

function ziehen(s) {
  if (!s.stapel.length && !s.solo) { s.stapel = mischen(s.ablage); s.ablage = []; }
  s.karte = s.stapel.pop() || null;
  s.wahl = s.zweifler = s.zweifelWahl = s.ergebnis = null;
  s.tipp = '';
  s.hinweis = !s.nurTon; // im O-Ton-Spiel sind Titel und Text zuerst verdeckt
  s.phase = s.karte ? 'legen' : 'ende';
}

function ueberspringen(s) {
  const t = s.teams[s.dran];
  if (s.phase !== 'legen' || t.pinsel < 1) return;
  t.pinsel--; s.ablage.push(s.karte); ziehen(s);
}

function aufdecken(s) {
  const t = s.teams[s.dran], k = s.karte;
  const richtig = passt(t.leiste, s.wahl, k.jahr);
  const z = s.zweifler === null ? null : s.teams[s.zweifler];
  const geklaut = !!z && !richtig && passt(t.leiste, s.zweifelWahl, k.jahr);
  const bonus = Number(s.tipp) === k.jahr;
  if (z) z.pinsel--;
  if (bonus) t.pinsel = Math.min(5, t.pinsel + 1);
  if (richtig) einsortieren(t.leiste, k);
  else if (geklaut) einsortieren(z.leiste, k);
  else s.ablage.push(k);
  if (s.solo && !richtig) s.leben--;
  s.ergebnis = { richtig, geklaut, bonus };
  s.phase = 'offen';
}

const gewinner = (s) => s.solo ? null : s.teams.find((t) => t.leiste.length >= s.ziel) || null;

function weiter(s) {
  if (gewinner(s) || (s.solo && s.leben < 1)) { s.phase = 'ende'; return; }
  s.dran = (s.dran + 1) % s.teams.length;
  ziehen(s);
}
if (typeof module !== 'undefined') module.exports = { passt, neuesSpiel, ueberspringen, aufdecken, weiter, gewinner };
