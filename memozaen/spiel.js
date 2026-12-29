{
const app = document.getElementById('app');
const esc = (t) => String(t).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const laden = (k, d) => { try { return JSON.parse(localStorage.getItem('memozaen-' + k)) ?? d; } catch { return d; } };
const merken = (k, v) => { try { localStorage.setItem('memozaen-' + k, JSON.stringify(v)); } catch { /* ohne Speicher spielbar */ } };
const FARBEN = ['#6a4c93', '#3f5fb5', '#16869c', '#168a6b', '#8a9a1f', '#e0a100', '#ee7d1a', '#e4513f', '#d13b7a'];
const farbe = (j) => FARBEN[[2000, 2005, 2008, 2011, 2014, 2017, 2020, 2023].filter((g) => j >= g).length];
const TEAMS = ['Team Doge', 'Team Dachs', 'Team Krake', 'Team Motte', 'Team Salat', 'Team Ei'];

let s = laden('spiel', null);
let wahl = laden('wahl', { n: 2, ziel: 7, ab: 0, art: 1, namen: TEAMS });
let rekord = laden('rekord', 0);
let neuerRekord = false;

const knopf = (a, text, kl = '', x = '') => `<button data-a="${a}" class="${kl}" ${x}>${text}</button>`;
const zahl = (ton, ab) => KARTEN.filter((k) => k.jahr >= ab && (!ton || k.ton)).length;
const gruppe = (key, titel, opt) => `<fieldset><legend>${titel}</legend><div class="wahl">${opt.map(([v, t]) =>
  `<button data-a="opt" data-k="${key}" data-v="${v}" aria-pressed="${wahl[key] === v}">${t}</button>`).join('')}</div></fieldset>`;

function start() {
  const deko = [['🥚', 2019], ['🦡', 2003], ['🐙', 2010], ['🧻', 2020], ['🥬', 2022], ['👶', 1996]].sort((a, b) => b[1] - a[1]);
  return `<header class="himmel"><h1>Memozän</h1><p>Grabt Internet-Memes aus und legt sie in die richtige Erdschicht. Wer kennt die Zeitalter des Netzes?</p></header>
  <div class="deko" aria-hidden="true">${deko.map(([e, j], i) => `<div class="schicht" style="--f:${farbe(j)}"><i style="margin-left:${[62, 14, 40, 74, 22, 52][i]}%">${e}</i></div>`).join('')}</div>
  <section class="menue">
    ${s && s.phase !== 'ende' ? knopf('fortsetzen', 'Letztes Spiel fortsetzen', 'haupt') : ''}
    ${gruppe('n', 'Wer spielt?', [[1, 'Allein'], ...[2, 3, 4, 5, 6].map((n) => [n, n + ' Teams'])])}
    ${wahl.n > 1 ? `<div class="namen">${wahl.namen.slice(0, wahl.n).map((n, i) => `<input id="name${i}" data-i="${i}" maxlength="18" aria-label="Name von Team ${i + 1}" value="${esc(n)}">`).join('')}</div>
    ${gruppe('ziel', 'Gewonnen hat, wer zuerst so viele Schichten hat', [[5, '5 (kurz)'], [7, '7'], [10, '10 (lang)']])}` : `<p>Drei Leben, eine Zeitleiste. Dein Rekord: <b>${rekord}</b> ${rekord === 1 ? 'Schicht' : 'Schichten'}.</p>`}
    ${gruppe('art', 'Womit spielt ihr?', [[1, `Nur O-Töne (${zahl(true, 0)})`], [0, `O-Töne und Beschreibungen (${zahl(false, 0)})`]])}
    ${gruppe('ab', 'Welche Memes?', [[0, `Alle (${zahl(wahl.art, 0)})`], [2010, `Ab 2010 (${zahl(wahl.art, 2010)})`]])}
    ${knopf('los', 'Neues Spiel starten', 'haupt')}
    <a class="knopf" href="schnitt.html">Eigene Clips schneiden</a>
    <h2>So geht’s</h2>
    <ol><li>Hör dir den O-Ton an und tippe die Lücke an, in die es zeitlich gehört. Oben liegt das Neueste, unten das Älteste. Es zählt das Jahr, in dem das Meme bekannt wurde.</li>
    <li>Stimmt die Lücke, bleibt die Karte als Schicht liegen. Bei gleichem Jahr sind beide Seiten richtig.</li>
    <li>Jedes Team startet mit zwei Pinseln. Ein Pinsel tauscht die Karte aus. Wer das Jahr genau trifft, bekommt einen dazu.</li>
    <li>Mit Teams dürft ihr zweifeln: Setzt einen Pinsel auf eine andere Lücke. Lagen die anderen falsch und ihr richtig, gehört die Karte euch.</li></ol>
  </section>`;
}

function karte() {
  const k = s.karte, t = s.teams[s.dran], e = s.ergebnis;
  let unten = '';
  if (s.phase === 'legen') unten = `<p class="tun">Wohin damit? Tippe eine Lücke an.</p>${knopf('skip', `Andere Karte (1 Pinsel)`, '', t.pinsel ? '' : 'disabled')}`;
  if (s.phase === 'pruefen') {
    const andere = s.teams.map((x, i) => [x, i]).filter(([x, i]) => i !== s.dran && x.pinsel > 0);
    unten = `<label class="tipp">Genaues Jahr? Bringt einen Pinsel <input id="tipp" inputmode="numeric" maxlength="4" placeholder="z. B. 2012" value="${esc(s.tipp)}"></label>
    ${s.zweifler === null ? andere.map(([x, i]) => knopf('zweifel', `${esc(x.name)} zweifelt`, '', `data-i="${i}"`)).join('') : `<p class="tun">${esc(s.teams[s.zweifler].name)} hält dagegen.</p>`}
    ${knopf('auf', 'Aufdecken', 'haupt')}`;
  }
  if (s.phase === 'zweifel') unten = `<p class="tun">${esc(s.teams[s.zweifler].name)}: Tippt eure Lücke an.</p>${knopf('zurueck', 'Doch nicht')}`;
  if (s.phase === 'offen') unten = `<p class="urteil ${e.richtig ? 'ja' : 'nein'}" role="status"><b>${k.jahr}</b> ${e.richtig ? 'Richtig einsortiert!' : e.geklaut ? `Falsch. Die Karte geht an ${esc(s.teams[s.zweifler].name)}.` : 'Leider falsch.'}${e.bonus ? ' Jahr genau getroffen: plus ein Pinsel.' : ''}</p>
    <p>${k.info} <a target="_blank" rel="noopener" href="${k.ton ? `https://www.youtube.com/watch?v=${k.ton[0]}&t=${Math.floor(k.ton[1])}` : `https://www.google.com/search?q=${encodeURIComponent(k.suche)}`}">Original ansehen</a></p>${knopf('weiter', 'Weiter', 'haupt')}`;
  const zu = !s.hinweis && s.phase !== 'offen';
  return `<article class="karte"><div class="bild" aria-hidden="true">${zu ? '🔊' : k.bild}</div><div>${zu ? `<h2>Aus welchem Jahr ist das?</h2><p>Spielt unten den O-Ton ab.</p>${knopf('hinweis', 'Beschreibung zeigen')}` : `<h2>${k.titel}</h2><p>${k.text}</p>`}</div><div class="unten">${unten}</div></article>`;
}

function leiste(t, spielbar) {
  // Index i = Lücke vor der i-ältesten Karte; gezeichnet wird von neu nach alt
  const luecke = (i) => {
    if (!spielbar || s.phase === 'offen') return '';
    const w = s.wahl === i, z = s.zweifelWahl === i;
    const text = w ? esc(t.name) + ' sagt: hier' : z ? esc(s.teams[s.zweifler].name) + ' sagt: hier'
      : !t.leiste[i] ? `Neuer als ${t.leiste[i - 1].jahr}` : i === 0 ? `Älter als ${t.leiste[0].jahr}` : `${t.leiste[i - 1].jahr} bis ${t.leiste[i].jahr}`;
    const zu = s.phase === 'zweifel' && w;
    return `<button class="luecke ${w ? 'w' : ''} ${z ? 'z' : ''}" data-a="luecke" data-i="${i}" ${zu ? 'disabled' : ''}>${text}</button>`;
  };
  let h = luecke(t.leiste.length);
  for (let i = t.leiste.length - 1; i >= 0; i--) {
    const k = t.leiste[i], neu = spielbar && s.phase === 'offen' && k.id === s.karte.id;
    h += `<div class="schicht ${neu ? 'neu' : ''}" style="--f:${farbe(k.jahr)}"><b>${k.jahr}</b><span>${k.titel}</span><i aria-hidden="true">${k.bild}</i></div>` + luecke(i);
  }
  return `<div class="erde">${h}</div>`;
}

function spiel() {
  const t = s.teams[s.dran];
  const stand = s.solo ? `<span class="an">${s.teams[0].leiste.length} Schichten</span><span>Leben: ${s.leben}</span><span>Pinsel: ${t.pinsel}</span>`
    : s.teams.map((x, i) => `<span class="${i === s.dran ? 'an' : ''}">${esc(x.name)}: ${x.leiste.length}/${s.ziel}, ${x.pinsel} Pinsel</span>`).join('');
  return `<nav>${knopf('menue', 'Menü')}<div class="stand">${stand}</div></nav>
  <div class="tisch">${karte()}<section aria-label="Zeitleiste"><h2 class="wer">${s.solo ? 'Deine Schichten' : esc(t.name) + ' ist dran'}</h2>${leiste(t, true)}</section></div>`;
}

function ende() {
  const max = Math.max(...s.teams.map((t) => t.leiste.length)), g = gewinner(s);
  const beste = g ? [g] : s.teams.filter((t) => t.leiste.length === max);
  const titel = s.solo ? `${max} ${max === 1 ? 'Schicht' : 'Schichten'} freigelegt` : beste.length > 1 ? 'Unentschieden!' : esc(beste[0].name) + ' gewinnt!';
  const text = s.solo ? (neuerRekord ? 'Neuer Rekord!' : `Dein Rekord liegt bei ${rekord}.`) : g ? `Zuerst ${s.ziel} Schichten zusammen.` : 'Alle Karten sind ausgegraben.';
  return `<header class="himmel"><h1>${titel}</h1><p>${text}</p>${knopf('los', 'Nochmal', 'haupt')} ${knopf('menue', 'Zum Menü')}</header>
  ${[...s.teams].sort((a, b) => (b === g) - (a === g) || b.leiste.length - a.leiste.length).map((t) => `<h2 class="wer rand">${s.solo ? 'Deine Schichten' : `${esc(t.name)}: ${t.leiste.length}`}</h2>${leiste(t, false)}`).join('')}`;
}

let ansicht = s && s.phase !== 'ende' ? 'spiel' : 'start';
function zeichnen(hoch) {
  app.innerHTML = ansicht === 'start' ? start() : s.phase === 'ende' ? ende() : spiel();
  const k = ansicht === 'spiel' && s.phase !== 'ende' ? s.karte : null;
  Ton.karte(k && k.ton, k && s.phase === 'offen');
  if (hoch) scrollTo(0, 0);
}
const fertig = () => {
  if (s.phase !== 'ende' || !s.solo) return;
  const n = s.teams[0].leiste.length;
  neuerRekord = n > rekord;
  if (neuerRekord) { rekord = n; merken('rekord', n); }
};

const AKTION = {
  opt: (d) => { wahl[d.k] = Number(d.v); },
  los: () => {
    s = neuesSpiel({ namen: wahl.n === 1 ? ['Du'] : wahl.namen.slice(0, wahl.n).map((n, i) => n.trim() || TEAMS[i]), ziel: wahl.ziel, ab: wahl.ab, nurTon: !!wahl.art });
    ansicht = 'spiel'; return true;
  },
  fortsetzen: () => { ansicht = 'spiel'; return true; },
  menue: () => { ansicht = 'start'; return true; },
  skip: () => ueberspringen(s),
  hinweis: () => { s.hinweis = true; },
  luecke: (d) => {
    const i = Number(d.i);
    if (s.phase === 'zweifel') { s.zweifelWahl = i; s.phase = 'pruefen'; }
    else if (s.zweifler === null) { s.wahl = i; s.phase = 'pruefen'; }
  },
  zweifel: (d) => { s.zweifler = Number(d.i); s.phase = 'zweifel'; },
  zurueck: () => { s.zweifler = null; s.phase = 'pruefen'; },
  auf: () => { aufdecken(s); return true; },
  weiter: () => { weiter(s); fertig(); return true; },
};
app.addEventListener('click', (e) => {
  const b = e.target.closest('[data-a]');
  if (!b || b.disabled) return;
  const hoch = AKTION[b.dataset.a](b.dataset);
  merken('spiel', s); merken('wahl', wahl);
  zeichnen(hoch === true);
});
app.addEventListener('input', (e) => {
  if (e.target.id === 'tipp') { s.tipp = e.target.value; merken('spiel', s); }
  else if (e.target.dataset.i) { wahl.namen[e.target.dataset.i] = e.target.value; merken('wahl', wahl); }
});
zeichnen();
}
