// Oberfläche. Dieselbe Seite läuft in drei Rollen:
//   in der App (Gastgeber oder Suche), als Mitspieler vom Handy des Gastgebers geladen (GAST),
//   oder auf der Webseite (WEB): online mit Tisch-Code oder solo.
const $ = s => document.querySelector(s), app = $('#app'), blatt = $('#blatt'), flug = $('#flug'), funk = $('#funk');
// Öffnet die App einen Online-Tisch, lädt sie die Webseite. Dort zählt sie als normaler Browser.
const G = location.hostname === 'froetom-crypto.github.io' ? undefined : window.Geraet, GAST = document.documentElement.hasAttribute('data-gast');
const WEB = !G && !GAST && Raum.geht;
const esc = t => String(t).replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
const lager = { hol(k) { try { return localStorage.getItem(k); } catch { return null; } }, leg(k, v) { try { v === null ? localStorage.removeItem(k) : localStorage.setItem(k, v); } catch { /* privater Modus */ } } };
const ruhig = matchMedia('(prefers-reduced-motion:reduce)').matches;
const SMILES = ['😂', '😱', '😭', '😎', '👏', '🔥', '😡', '⏰'];
const zahl = v => String(v).replace('-', '−');

if (GAST && location.hash.length > 1) {
  const h = new URLSearchParams(location.hash.slice(1));
  if (h.get('id')) { lager.leg('ich', h.get('id')); lager.leg('name', h.get('name') || ''); }
  history.replaceState(null, '', '/');
}
let ich = lager.hol('ich');
if (!ich) { ich = [...crypto.getRandomValues(new Uint8Array(12))].map(b => b.toString(16).padStart(2, '0')).join(''); lager.leg('ich', ich); }
let name = lager.hol('name') || '', seite = 'start', S = null, tisch = null, solo = false, port = 0, voll = null, hinweis = '';
let meinId = ich, ws = null, will = false, gehoert = 0, uhr = 0, adr = '', offenNach = 0;
const nahe = new Map();
let raum = null, code = '', herz = 0, kopie = null, still = 0, echo = 0, vertreter = null, gestoert = false; const zuletztDa = new Map();
const link = () => `${location.origin}${location.pathname}#${code}`;

// ---------- Töne ----------
const ton = (() => {
  let ac, an = lager.hol('ton') !== 'aus';
  const los = () => { if (!ac) try { ac = new (window.AudioContext || window.webkitAudioContext)(); } catch { return; } if (ac.state !== 'running') ac.resume(); };
  addEventListener('pointerdown', los, { capture: true });
  const note = (f, t, d, l, typ = 'triangle') => {
    const o = ac.createOscillator(), g = ac.createGain(), z = ac.currentTime + t;
    o.type = typ; o.frequency.value = f; g.gain.setValueAtTime(0, z); g.gain.linearRampToValueAtTime(l, z + 0.012); g.gain.exponentialRampToValueAtTime(0.0001, z + d);
    o.connect(g).connect(ac.destination); o.start(z); o.stop(z + d);
  };
  const wisch = (t, f, l) => {
    const n = ac.sampleRate * 0.09, b = ac.createBuffer(1, n, ac.sampleRate), d = b.getChannelData(0);
    for (let i = 0; i < n; i++) d[i] = (Math.random() * 2 - 1) * (1 - i / n) ** 3;
    const q = ac.createBufferSource(), bp = ac.createBiquadFilter(), g = ac.createGain();
    q.buffer = b; bp.type = 'bandpass'; bp.frequency.value = f; bp.Q.value = 0.8; g.gain.value = l;
    q.connect(bp).connect(g).connect(ac.destination); q.start(ac.currentTime + t);
  };
  const art = {
    karte: () => wisch(0, 1900, 0.5), legen: () => { wisch(0, 1300, 0.4); wisch(0.22, 700, 0.8); }, geben: () => { for (let i = 0; i < 12; i++) wisch(i * 0.045, 1500 + i * 60, 0.3); },
    dran: () => { note(523, 0, 0.25, 0.12); note(784, 0.11, 0.4, 0.12); }, reihe: () => [523, 659, 784, 1047].forEach((f, i) => note(f, 0.3 + i * 0.08, 0.45, 0.13)),
    schluss: () => { note(392, 0, 0.3, 0.14); note(311, 0.18, 0.6, 0.14); }, sieg: () => [523, 523, 659, 784, 659, 784, 1047].forEach((f, i) => note(f, i * 0.13, 0.5, 0.14)),
  };
  return { spiel(k) { if (an && ac && ac.state === 'running') art[k](); }, get an() { return an; }, um() { an = !an; lager.leg('ton', an ? 'an' : 'aus'); } };
})();
const brumm = m => { if (ton.an && navigator.vibrate) navigator.vibrate(m); };

// ---------- Verbindung ----------
let standNr = 0, kopieNr = 0;
function empfang(m) {
  if (m.t === 'smile') return smile(m.wer, m.e);
  if (m.t === 'kopie') { kopie = m.s; kopieNr = m.nr; return; }
  if (m.t === 'jetzt') return uebernimm();
  if (m.t === 'wer') sende({ t: 'hallo', id: meinId, name });
  else if (m.t === 'stand') { voll = null; seite = 'spiel'; standNr = m.nr; neuerStand(m.s); }
  else if (m.t === 'voll') { voll = m; seite = 'voll'; S = null; will = false; ws && ws.close(); zeig(); }
  else if (m.t === 'raus') { will = false; ws && ws.close(); hinweis = 'Du bist nicht mehr in der Runde.'; seite = 'start'; S = null; blatt.close(); zeig(); }
}
const sende = m => { if (tisch) tisch.empfange('lokal', m); else if (ws && ws.readyState === 1) ws.send(JSON.stringify(m)); };

function verbinde(platz) {
  // Ist dieser Browser selbst der Gastgeber dieses Tischs, braucht der zweite Tab einen eigenen Platz.
  let id = ich;
  if (WEB) try { if (JSON.parse(lager.hol('tisch'))?.code === code || sessionStorage.getItem('ich')) { id = sessionStorage.getItem('ich') || zufall(12); sessionStorage.setItem('ich', id); } } catch { /* privater Modus */ }
  meinId = id;
  will = true; clearTimeout(uhr);
  if (ws) { ws.onclose = null; ws.close(); }
  const w = ws = WEB ? new RaumLeitung(code) : new WebSocket(`ws://${location.host}/ws`);
  gehoert = Date.now();
  w.onopen = () => { w.send(JSON.stringify({ t: 'hallo', id: meinId, name, platz })); };
  w.onmessage = e => {
    const m = JSON.parse(e.data);
    if (m.t === 'echo') { echo = Date.now(); return; }
    // jede Nachricht vom Gastgeber ist ein Lebenszeichen
    gehoert = Date.now(); still = 0; if (gestoert) { gestoert = false; funk.hidden = true; }
    if (m.t !== 'p') empfang(m);
  };
  w.onclose = () => { if (ws !== w || !will) return; if (!S && WEB) { uhr = setTimeout(verbinde, 300); return; } gestoert = true; funk.textContent = 'Verbindung zum Gastgeber unterbrochen. Ich versuche es weiter …'; funk.hidden = false; uhr = setTimeout(verbinde, 1500); };
}
if (GAST || WEB) {
  setInterval(() => {
    if (!will || !ws) return;
    if (WEB && kopie && S && S.phase !== 'warten') return wache();
    if (Date.now() - gehoert > 11000) { const w = ws; w.onclose(); w.onclose = null; w.close(); gehoert = Date.now(); } else sende({ t: 'p', nr: standNr, kopie: kopieNr });
  }, 4000);
  addEventListener('visibilitychange', () => { if (!document.hidden && will && (WEB ? Date.now() - gehoert > 6000 : ws.readyState > 1)) verbinde(); });
}

// Der Gastgeber gibt einem Mitspieler laufend eine Sicherung des Tischs. Meldet er sich nicht mehr,
// führt dessen Handy das Spiel weiter. Gezählt wird nur, solange dieses Handy wach und selbst verbunden ist.
function wache() {
  if (++still === 1) { sende({ t: 'p', nr: standNr, kopie: kopieNr }); return; }
  ws.echo(); sende({ t: 'p', nr: standNr, kopie: kopieNr });
  if (still === 3) { gestoert = true; funk.textContent = 'Der Gastgeber ist gerade weg. Einen Moment …'; funk.hidden = false; }
  if (still >= 5 && Date.now() - echo < 6000) uebernimm();
}
function uebernimm() {
  if (!kopie || tisch) return;
  const k = kopie, alt = S && S.spieler.find((p, i) => k.spieler[i] && k.spieler[i].id !== meinId && i === k.chef);
  kopie = null; still = 0; will = false; ws.onclose = null; ws.close(); ws = null; Raum.amt++;
  oeffne(k, false, code, meinId);
  meldung(`${alt ? alt.name : 'Der Gastgeber'} ist weg. Dein Handy führt den Tisch jetzt weiter.`);
}
function tritZurueck() {
  clearInterval(herz); tisch.ende(); tisch = null; raum.ende(); raum = null; vertreter = null; lager.leg('tisch', null);
  try { sessionStorage.setItem('ich', meinId); } catch { /* privater Modus */ }
  verbinde(); meldung('Während du weg warst, hat ein anderes Handy den Tisch übernommen. Du spielst einfach weiter mit.');
}
let meldeUhr = 0;
function meldung(t) { funk.textContent = t; funk.hidden = false; clearTimeout(meldeUhr); meldeUhr = setTimeout(() => { funk.hidden = true; }, 4500); }

function sichere(s) {
  const neu = [...tisch.wer.keys()].find(v => v !== 'lokal' && tisch.platz(v) >= 0) || null;
  if (vertreter && vertreter !== neu) raum.sende({ t: 'kopie', s: null }, vertreter);
  vertreter = neu;
  if (neu) raum.sende({ t: 'kopie', nr: tisch.nr, s: { ...s, chef: tisch.platz('lokal') } }, neu);
}

function oeffne(alt, allein, altCode, id = ich) {
  solo = allein; if (!alt || !S) S = null; blatt.close(); meinId = id;
  if (!solo && WEB) {
    code = altCode || Raum.code(); zuletztDa.clear();
    raum = new Raum(code, 'h', (m, v) => {
      if (m.t === 'amt') { if (m.n > Raum.amt || m.n === Raum.amt && v > raum.ich) tritZurueck(); else if (m.n < Raum.amt) raum.sende({ t: 'amt', n: Raum.amt }, null, 'h'); return; }
      zuletztDa.set(v, Date.now()); if (tisch) tisch.empfange(v, m);
      if (tisch && m.t === 'p' && v === vertreter && m.kopie !== tisch.nr) sichere(tisch.s); // Sicherung ging verloren
    }, melde);
    // Im Netz gibt es kein „aufgelegt“: Wer sich 13 Sekunden nicht meldet, gilt als weg.
    herz = setInterval(() => { for (const [v, z] of zuletztDa) if (Date.now() - z > 13000) { zuletztDa.delete(v); tisch.getrennt(v); } }, 2000);
  } else if (!solo) {
    port = G ? G.oeffnen() : 0;
    if (!port) { hinweis = 'Der Tisch ließ sich nicht öffnen. Bitte die App neu starten.'; return zeig(); }
  }
  tisch = new Tisch((v, m) => { if (v === 'lokal') empfang(JSON.parse(JSON.stringify(m))); else if (raum) raum.sende(m, v); else G.senden(v, JSON.stringify(m)); }, s => {
    lager.leg('tisch', s.phase === 'warten' ? null : JSON.stringify({ s, solo, code: solo ? '' : code, id: meinId, amt: Raum.amt }));
    if (raum) sichere(s);
    if (!solo && G) G.info(JSON.stringify({ id: ich, name, n: s.spieler.length, offen: s.phase === 'warten' }));
  }, alt);
  tisch.empfange('lokal', { t: 'hallo', id: meinId, name });
  if (solo && !alt) (lager.hol('gegner') || 'kalle,bruno').split(',').forEach(g => tisch.computerDazu(g));
}
// Ruft alle am Tisch auf, sich (wieder) vorzustellen, und fragt, ob inzwischen ein anderer Gastgeber ist.
function melde() { if (raum) { raum.sende({ t: 'amt', n: Raum.amt }, null, 'h'); raum.sende({ t: 'wer' }, '*'); } }
// Aufruf aus der App
window.vomGeraet = (art, id, text) => {
  if (art === 'gefunden') { try { const d = JSON.parse(text); if (d.id === ich) return; const neu = !nahe.has(d.id); nahe.set(d.id, { ...d, adr: id, z: Date.now() }); if (seite === 'start') zeigNahe(); if (neu) brumm(20); } catch { /* fremder Rundruf */ } return; }
  if (!tisch) return;
  if (art === 'text') { try { tisch.empfange(id, JSON.parse(text)); } catch (e) { if (!(e instanceof SyntaxError)) throw e; } }
  if (art === 'zu') tisch.getrennt(id);
};
function suche() { if (G && !GAST && seite === 'start' && !tisch) { G.suchen(); for (const [k, d] of nahe) if (Date.now() - d.z > 4500) nahe.delete(k); zeigNahe(); } }
setInterval(suche, 1500);

function heim() {
  blatt.close(); will = false; funk.hidden = true;
  clearInterval(herz);
  if (raum && vertreter && S && S.phase !== 'warten') raum.sende({ t: 'jetzt' }, vertreter);
  vertreter = null; kopie = null; still = 0; Raum.amt = 0;
  if (tisch) { tisch.ende(); tisch = null; if (raum) { raum.ende(); raum = null; } } else if (ws) { sende({ t: 'tschuess' }); ws.close(); }
  S = null; seite = 'start'; code = '';
  if (WEB) history.replaceState(null, '', location.pathname);
  if (GAST && G) { location.href = 'https://appassets.androidplatform.net/index.html'; return; }
  zeig(); suche();
}
// Zurück-Taste der App: true heißt, hier erledigt
window.zurueck = () => {
  if (blatt.open) { blatt.close(); return true; }
  if (seite === 'spiel') { frage(); return true; }
  if (GAST) { heim(); return true; }
  return false;
};
function frage() {
  const h = tisch && !solo;
  zeigBlatt(`<h2>Spiel verlassen?</h2><p>${tisch ? (h ? (vertreter ? 'Die anderen spielen weiter, ein anderes Handy übernimmt den Tisch. ' : 'Du bist Gastgeber: Für alle anderen hält das Spiel an. ') : '') + 'Auf dem Startbild kannst du es fortsetzen.' : 'Dein Platz bleibt frei. Du kannst jederzeit zurückkommen.'}</p>
  <div class="reihe"><button class="knopf" data-a="blattzu">Weiterspielen</button><button class="knopf gross" data-a="heim">Verlassen</button></div>`);
}

// ---------- Bausteine ----------
const farbe = v => v < 0 ? 'neg' : v === 0 ? 'null' : v < 5 ? 'gut' : v < 9 ? 'mittel' : 'hoch';
const innen = v => v === '?' ? '<i></i>' : `<i><s>${zahl(v)}</s><s>${zahl(v)}</s><b>${zahl(v)}</b></i>`;
const klasse = v => v === '?' ? 'k zu' : 'k f-' + farbe(v);
const karte = (v, extra = '', kl = '') => `<div class="${klasse(v)} ${kl}" ${extra}>${innen(v)}</div>`;
const taste = (v, geht, extra, sag) => `<button class="${klasse(v)} ${geht ? 'geht' : ''}" ${extra} ${geht ? '' : 'disabled'} aria-label="${sag}">${innen(v)}</button>`;
const summe = k => k.reduce((s, v) => s + (typeof v === 'number' ? v : 0), 0);

const REGELN = `<h2>So wird gespielt</h2><ol class="regeln">
<li><b>Ziel:</b> möglichst wenige Punkte. Jeder hat 12 verdeckte Karten mit Werten von −2 bis 12.</li>
<li>Jeder deckt zwei Karten auf. Wer zusammen am meisten hat, beginnt. In späteren Runden beginnt, wer die letzte beendet hat.</li>
<li>Bist du dran, nimmst du die <b>offene Karte</b> und tauschst sie gegen eine von deinen, egal ob offen oder verdeckt.</li>
<li>Oder du ziehst <b>vom Stapel</b>: Tausche die Karte ein, oder lege sie ab und decke dafür eine eigene auf.</li>
<li><b>Drei gleiche übereinander</b> kommen weg und zählen nichts.</li>
<li>Hat jemand alle Karten offen, ist jeder andere noch einmal dran. Dann wird gezählt.</li>
<li>Wer die Runde beendet, muss <b>allein die wenigsten Punkte</b> haben. Sonst zählen seine Pluspunkte doppelt.</li>
<li>Erreicht jemand <b>100 Punkte</b>, ist das Spiel aus. Es gewinnt, wer am wenigsten hat.</li></ol>
<button class="knopf gross" data-a="blattzu">Alles klar</button>`;

let blattArt = '';
function zeigBlatt(h, art = '') { blattArt = art; blatt.innerHTML = `<div>${h}</div>`; if (!blatt.open) blatt.showModal(); blatt.scrollTop = 0; }
blatt.addEventListener('click', e => { if (e.target === blatt) blatt.close(); });
blatt.addEventListener('close', () => { if (blattArt === 'scan') Scanner.stopp(); blattArt = ''; });
const SCAN = Scanner.geht ? '<button class="knopf scan" data-a="scan"><svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><path d="M3 8V5a2 2 0 0 1 2-2h3M16 3h3a2 2 0 0 1 2 2v3M21 16v3a2 2 0 0 1-2 2h-3M8 21H5a2 2 0 0 1-2-2v-3M4 12h16"/></svg>QR-Code scannen</button>' : '';

// ---------- Startbild und Aufstellung ----------
function zeigStart() {
  let alt = null; try { alt = JSON.parse(lager.hol('tisch')); } catch { /* unlesbar */ }
  const kopf = `<div class="faecher" aria-hidden="true">${[-2, 0, 3, 7, 5, 10, 12].map((v, i) => karte(v, `style="--n:${i}"`)).join('')}</div>
  <div class="titel"><h1>Zwölferlei</h1><p>Das Kartenspiel von −2 bis 12.<br>Jeder spielt auf seinem eigenen Handy.</p></div>
  ${hinweis ? `<p class="feld" role="alert">${esc(hinweis)}</p>` : ''}
  <label for="name">Dein Name<input id="name" maxlength="14" autocomplete="nickname" enterkeyhint="done" placeholder="z. B. Alex" value="${esc(name)}"></label>`;
  hinweis = '';
  if (WEB && code) app.innerHTML = `<main class="start">${kopf.replace('<p>Das Kartenspiel von −2 bis 12.<br>Jeder spielt auf seinem eigenen Handy.</p>', '<p class="einladung">Du bist eingeladen!</p>')}<button class="knopf gross" data-a="beitreten">Mitspielen an Tisch ${code}</button><div class="reihe"><button class="knopf" data-a="regeln">Spielregeln</button><button class="knopf" data-a="heim">Anderer Tisch</button></div></main>`;
  else if (WEB) app.innerHTML = `<main class="start">${kopf}
    <button class="knopf gross" data-a="neu">Neuen Tisch öffnen</button>
    <section class="feld"><label for="code">Bei Freunden mitspielen<span class="codefeld"><input id="code" maxlength="9" autocomplete="off" autocapitalize="characters" spellcheck="false" enterkeyhint="go" placeholder="Tisch-Code"><button class="klein" data-a="mitcode">Los</button></span></label>${SCAN}</section>
    ${alt ? '<button class="knopf" data-a="fort">Letztes Spiel fortsetzen</button>' : ''}
    <div class="reihe"><button class="knopf" data-a="regeln">Spielregeln</button><button class="knopf" data-a="solo">Mit Trainer üben</button></div></main>`;
  else if (GAST) app.innerHTML = `<main class="start">${kopf}<button class="knopf gross" data-a="beitreten">Mitspielen</button><button class="knopf" data-a="regeln">Spielregeln</button></main>`;
  else app.innerHTML = `<main class="start">${kopf}
    ${G ? `<section class="feld"><h2>In deiner Nähe</h2><div id="nahe"></div>${SCAN}</section><button class="knopf gross" data-a="neu">Neuen Tisch öffnen</button>`
      : '<p class="feld">Hier im Browser spielst du gegen den Computer. Zusammen mit anderen Handys geht es mit der Android-App.</p>'}
    ${alt ? '<button class="knopf" data-a="fort">Letztes Spiel fortsetzen</button>' : ''}
    <div class="reihe"><button class="knopf ${G ? '' : 'gross'}" data-a="solo">Gegen den Computer</button><button class="knopf" data-a="regeln">Spielregeln</button></div></main>`;
  zeigNahe();
}
// Zwischen „Mitspielen“ und der ersten Antwort des Gastgebers
function warte() {
  app.innerHTML = `<main class="start"><h2>Tisch ${code}</h2><p class="puls">Verbinde mit dem Gastgeber …</p><p class="leise">Dauert es länger? Dann prüfe den Code. Der Gastgeber muss das Spiel offen auf dem Bildschirm haben.</p><button class="knopf" data-a="heim">Abbrechen</button></main>`;
}
let naheHtml = '';
function zeigNahe() {
  const z = $('#nahe'); if (!z) return;
  const h = [...nahe.values()].map(d => `<button class="nah" data-a="zu" data-adr="${esc(d.adr)}"><span><b>Tisch von ${esc(d.name)}</b><small>${d.offen ? `${Number(d.n)} ${d.n === 1 ? 'Spieler wartet' : 'Spieler warten'}` : 'Spiel läuft schon'}</small></span><em>${d.offen ? 'Mitspielen' : 'Zurück'}</em></button>`).join('')
    || '<p class="puls">Suche offene Tische …</p><p class="leise">Alle müssen im selben WLAN sein. Kein WLAN da? Einer schaltet am Handy den Hotspot ein, die anderen verbinden sich damit.</p>';
  if (h !== naheHtml || !z.firstChild) z.innerHTML = naheHtml = h;
}
function zeigVoll() {
  app.innerHTML = `<main class="start"><h2>${voll.grund === 'voll' ? 'Der Tisch ist voll' : 'Das Spiel läuft schon'}</h2>
  <p>${voll.grund === 'voll' ? 'Mehr als acht können nicht mitspielen.' : voll.frei.length ? 'Warst du schon dabei? Dann nimm deinen Platz wieder ein.' : 'Beim nächsten Spiel kannst du einsteigen.'}</p>
  ${voll.frei.map(f => `<button class="knopf" data-a="platz" data-i="${Number(f.i)}">Ich bin ${esc(f.name)}</button>`).join('')}
  <button class="knopf gross" data-a="beitreten">Noch einmal versuchen</button><button class="knopf" data-a="heim">Zurück</button></main>`;
}
function einladung() {
  if (WEB) {
    const q = qrcode(0, 'M'); q.addData(link()); q.make();
    return `<div class="qr">${q.createSvgTag({ scalable: true, margin: 8 })}<div><h2>Freunde einladen</h2><p>Code scannen oder den Link schicken. Jeder spielt auf seinem Handy.</p><p class="leise">Tisch-Code</p><p class="code">${code}</p></div></div>
    <button class="klein" data-a="teilen">Link schicken</button>`;
  }
  let a = []; try { a = JSON.parse(G.adressen()); } catch { /* keine */ }
  if (!a.length) return '<p><b>Kein WLAN gefunden.</b> Schalte WLAN oder deinen Hotspot ein, dann erscheint hier der Code zum Mitspielen.</p>';
  const url = `http://${a[0]}:${port}`, q = qrcode(0, 'M'); q.addData(url); q.make();
  return `<div class="qr">${q.createSvgTag({ scalable: true, margin: 8 })}<div><h2>Mitspielen</h2><p>Mit der App: Dein Tisch erscheint von selbst.</p><p>iPhone oder ohne App: Code scannen.</p></div></div>
  <p class="leise">Oder im Browser öffnen: <b>${esc(a.slice(0, 2).map(x => `http://${x}:${port}`).join(' oder '))}</b></p>`;
}
// Trainer zum Antippen, vom Anfänger bis zum Meister, jeder in der Stärke verstellbar.
// Welche Stufe man allein schon geschlagen hat, steht als Krone dabei.
const siege = () => (lager.hol('siege') || '').split(',').filter(Boolean);
function gegnerListe() {
  const sp = S.spieler, k = siege();
  return Gegner.liste.map((g, n) => {
    const i = sp.findIndex(p => p.bot && Gegner.wer(p.bot) === g), da = i >= 0, t = da ? Gegner.grad(sp[i].bot) : n, w = Gegner.liste[t];
    return `<div class="gg g${n >> 1} ${da ? 'da' : ''}"><button class="ggw" data-a="${da ? 'entferne' : 'bot'}" data-i="${da ? i : g.id}" aria-pressed="${da}" ${!da && sp.length >= 8 ? 'disabled' : ''}><i>${g.name[0]}</i><span><b>${g.name}${k.includes(w.id) ? ' <u role="img" aria-label="Stufe schon geschlagen">👑</u>' : ''}</b><small>${w.art}</small></span><em>${w.wert}<small>${w.stufe}</small></em></button>
    ${da ? `<div class="regler"><button data-a="staerke" data-i="${i}" data-n="${t - 1}" ${t ? '' : 'disabled'} aria-label="${g.name} schwächer">−</button><div role="img" aria-label="Schwierigkeit ${t + 1} von 8">${Gegner.liste.map((x, j) => `<s class="g${j >> 1} ${j <= t ? 'an' : ''}"></s>`).join('')}</div><button data-a="staerke" data-i="${i}" data-n="${t + 1}" ${t < 7 ? '' : 'disabled'} aria-label="${g.name} stärker">+</button></div>` : ''}</div>`;
  }).join('');
}
function zeigLobby() {
  if (blattArt === 'gegner') $('#ggs').innerHTML = gegnerListe();
  if (solo) {
    const n = S.spieler.length - 1;
    app.innerHTML = `<main class="start"><div class="kopf"><h2>Wähle deine Trainer</h2><button class="klein" data-a="heimfrage">Zurück</button></div>
    <p class="leise">Tippe an, gegen wen du spielst: einen bis sieben. Mit − und + stellst du ein, wie gut sie sind.</p><section class="feld ggs">${gegnerListe()}</section>
    <button class="knopf gross unten" data-a="start" ${n ? '' : 'disabled'}>${n ? `Gegen ${n === 1 ? esc(S.spieler.find((p, i) => i !== S.ich).name) : n + ' Trainer'} spielen` : 'Wähle einen Trainer'}</button></main>`;
    return;
  }
  const sp = S.spieler;
  app.innerHTML = `<main class="start"><div class="kopf"><h2>${tisch ? 'Dein Tisch' : 'Du bist dabei'}</h2><button class="klein" data-a="heimfrage">Verlassen</button></div>
  ${tisch ? `<section class="feld" id="einladung">${einladung()}</section>` : ''}
  <section class="feld"><h2>${sp.length} von 8 Spielern</h2><ul class="liste">${sp.map((p, i) => `<li><span>${esc(p.name)}<small>${i === S.ich ? 'Das bist du' : p.bot ? (g => g ? `Trainer, ${g.stufe}, Stärke ${g.wert}` : 'Computer')(Gegner.finde(p.bot)) : p.da ? 'Bereit' : 'Handy gerade weg'}</small></span>${tisch && i !== S.ich ? `<button class="klein" style="background:var(--tief)" data-a="entferne" data-i="${i}" aria-label="${esc(p.name)} entfernen">Entfernen</button>` : ''}</li>`).join('')}</ul>
  ${tisch && sp.length < 8 ? '<button class="klein" data-a="gegner">Trainer dazu (Computer)</button>' : ''}</section>
  ${tisch ? `<button class="knopf gross" data-a="start" ${sp.length < 2 ? 'disabled' : ''}>${sp.length < 2 ? 'Warte auf Mitspieler' : 'Karten geben'}</button>` : '<p class="puls">Gleich geht es los. Der Gastgeber gibt die Karten.</p>'}
  <button class="knopf" data-a="regeln">Spielregeln</button></main>`;
}
setInterval(() => { const z = $('#einladung'); if (z) { const h = einladung(); if (z.dataset.h !== h) { z.innerHTML = h; z.dataset.h = h; } } }, 2500);

// ---------- Spieltisch ----------
const amZug = () => S.dran === S.ich;
function darf(art, i) {
  const k = S.spieler[S.ich].karten, p = S.phase;
  if (art === 'feld') {
    if (k[i] === null) return false;
    if (p === 'aufdecken') return k[i] === '?' && k.filter(v => v !== '?').length < 2;
    return amZug() && (p === 'legen' || p === 'umdrehen' && k[i] === '?');
  }
  if (!amZug()) return false;
  if (p === 'ziehen') return true;
  return p === 'legen' && art === 'ablage';
}
function ansage() {
  const p = S.phase, wer = S.spieler[S.dran], k = S.spieler[S.ich].karten;
  if (p === 'aufdecken') { const f = 2 - k.filter(v => v !== '?').length; return f > 0 ? [`Decke ${f === 2 ? 'zwei Karten' : 'noch eine Karte'} auf`, 1] : ['Die anderen decken noch auf', 0]; }
  if (p === 'rundenende' || p === 'spielende') return [p === 'spielende' ? 'Das Spiel ist aus' : 'Runde vorbei', 0];
  if (!amZug()) return [wer.da ? `${wer.name} ist dran` : `${wer.name} ist gerade nicht verbunden`, 0];
  if (p === 'ziehen') return ['Du bist dran: Stapel oder offene Karte?', 1];
  if (p === 'umdrehen') return ['Decke eine deiner Karten auf', 1];
  return [S.hand.von === 'stapel' ? 'Gegen eine Karte tauschen oder ablegen' : 'Welche Karte tauschst du dagegen?', 1];
}
const wie = v => v === '?' ? 'verdeckt' : zahl(v);

// Live-Stand: bisherige Runden plus das, was in dieser Runde offen liegt
const vorbei = () => S.phase === 'rundenende' || S.phase === 'spielende';
const live = p => p.summe + (vorbei() ? 0 : summe(p.karten));
const stufe = n => n >= 75 ? '#e8443a' : n >= 45 ? '#ffd23f' : '#33b56c';
const proz = n => Math.max(0, Math.min(100, n));
const strich = p => `<span class="strich"><i style="width:${proz(live(p))}%;background:${stufe(live(p))}55"></i><i style="width:${proz(Math.min(p.summe, live(p)))}%;background:${stufe(live(p))}"></i></span>`;
function meinStand(m) {
  const l = live(m), rang = 1 + S.spieler.filter(p => live(p) < l).length, gleich = S.spieler.filter(p => live(p) === l).length > 1;
  return `<button class="stand" data-a="punkte" aria-label="Deine Punkte in dieser Runde: ${zahl(summe(m.karten))}. Gesamt ${zahl(l)} von 100. Punktetafel öffnen"><span class="jetztpkt"><b data-s="${S.ich}">${zahl(summe(m.karten))}</b><small>Diese Runde</small></span>
  <span class="weg100"><span><em>${rang === 1 && !gleich ? 'Du führst!' : rang === 1 ? '1. Platz' : `${rang}. Platz`}</em><small>Gesamt <b>${zahl(l)}</b> / 100</small></span>${strich(m)}</span></button>`;
}
// Punkte hüpfen, und die Veränderung steigt daneben auf
function punkteSprung(v) {
  if (ruhig || !v.spieler || v.runde !== S.runde || v.phase === 'warten') return;
  S.spieler.forEach((p, i) => {
    const a = v.spieler[i] && v.spieler[i].karten; if (!a || !p.karten) return;
    const d = summe(p.karten) - summe(a), e = $(`[data-s="${i}"]`); if (!d || !e) return;
    const ich = i === S.ich, r = e.getBoundingClientRect(), f = document.createElement('div');
    e.animate([{ transform: 'scale(1)' }, { transform: 'scale(1.45)' }, { transform: 'scale(1)' }], { duration: 420, delay: 250, easing: 'cubic-bezier(.2,1.6,.4,1)' });
    f.className = 'plus ' + (d > 0 ? 'mehr' : 'weniger'); f.textContent = (d > 0 ? '+' : '') + zahl(d); f.style.fontSize = ich ? '26px' : '17px';
    f.style.left = r.right + (ich ? 6 : 2) + 'px'; f.style.top = r.top - (ich ? 26 : 0) + 'px'; flug.append(f);
    f.animate([{ transform: 'translateY(8px) scale(.6)', opacity: 0 }, { transform: 'none', opacity: 1, offset: .2 }, { transform: 'translateY(-8px)', opacity: 1, offset: .7 }, { transform: 'translateY(-26px)', opacity: 0 }], { duration: 1500, delay: 250, fill: 'backwards' }).finished.then(() => f.remove(), () => f.remove());
  });
}
const schnell = i => `<button class="wurf" data-a="smile" data-i="${i}" aria-label="${SMILES[i]} schicken">${SMILES[i]}</button>`;

// Der stärkste Trainer schlägt einen Zug vor. Er kennt dabei nur, was offen liegt.
function tipp() {
  if (!tisch || !amZug()) return;
  const a = Gegner.zug(tisch.s, S.ich, 'ada'), k = S.spieler[S.ich].karten, ab = S.ablage, h = S.hand && S.hand.v;
  const e = $(a.art === 'stapel' ? '#stapel' : a.art === 'feld' ? `[data-f="${S.ich}-${a.feld}"]` : '#ablage .k');
  const drei = v => [4, 8].every(d => k[(a.feld + d) % 12] === v), alt = k[a.feld];
  const t = a.art === 'stapel' ? `Zieh lieber vom Stapel, die ${zahl(ab)} hilft dir wenig.` : a.art === 'ablage' ? `Nimm die offene ${zahl(ab)}.` : a.art === 'weg' ? `Leg die ${zahl(h)} ab und deck eine Karte auf.`
    : S.phase === 'umdrehen' ? 'Deck diese Karte auf.' : drei(h) ? `Hierhin: Das sind drei Gleiche, die Reihe verschwindet!` : alt === '?' ? `Tausch die ${zahl(h)} gegen diese verdeckte Karte.` : `Tausch die ${zahl(h)} gegen deine ${zahl(alt)}.`;
  $('.sag').textContent = '💡 ' + t; document.querySelectorAll('.rat').forEach(x => x.classList.remove('rat')); if (e) e.classList.add('rat');
}

function zeigTisch(gibt) {
  const g = S.spieler.map((p, i) => ({ ...p, i })), n = g.length;
  const andere = Array.from({ length: n - 1 }, (_, d) => g[(S.ich + 1 + d) % n]), m = g[S.ich], [text, jetzt] = ansage();
  const sp = n <= 4 ? n - 1 : n <= 5 ? 4 : n <= 7 ? 3 : 4;
  const ende = S.phase === 'rundenende' || S.phase === 'spielende', h = S.hand, ab = S.phase === 'legen' && amZug();
  // Fehlende Mitspieler: auch beim Aufdecken kann der Gastgeber den Computer einspringen lassen
  const fehlt = tisch && g.find(p => !p.da && (S.dran === p.i && !ende || S.phase === 'aufdecken' && p.karten.filter(v => v !== '?').length < 2));
  app.innerHTML = `<main class="tisch ${h ? 'hat' : ''} ${ab ? 'meinzug' : ''}"><div class="kopf"><h2>Runde ${S.runde}</h2>${S.schluss >= 0 && !ende ? `<span class="schluss">Letzter Zug</span>` : ''}<button class="klein" data-a="menue">Menü</button></div>
  <section class="andere ${n > 5 ? 'viele' : ''}" style="--sp:${sp};--mb:min(${n <= 3 ? '122px,14.5dvh' : '104px,13dvh'})">${andere.map(p => `<div data-p="${p.i}" class="gegner ${S.dran === p.i || S.phase === 'aufdecken' && p.karten.filter(v => v !== '?').length < 2 ? 'dran' : ''} ${p.da ? '' : 'fort'}"><p><span>${esc(p.name)}</span><b data-s="${p.i}">${zahl(summe(p.karten))}</b></p><div class="ges">${strich(p)}<small>${zahl(live(p))}</small></div><div class="brett" role="img" aria-label="Karten von ${esc(p.name)}: ${p.karten.map(v => v === null ? 'leer' : wie(v)).join(', ')}">${p.karten.map((v, i) => v === null ? `<div class="k leer" data-f="${p.i}-${i}"></div>` : karte(v, `data-f="${p.i}-${i}" style="--n:${i}"`, gibt ? 'gibt' : '')).join('')}</div></div>`).join('')}</section>
  <section class="mitte"><div class="reihe3">${solo ? '<div class="wuerfe"></div>' : `<div class="wuerfe">${schnell(0)}${schnell(1)}</div>`}<div class="stapel">
    <div class="st"><div class="platz">${taste('?', darf('stapel'), 'id="stapel" data-a="stapel"', 'Vom Stapel ziehen')}</div>Stapel</div>
    <div class="handteil"><div class="platz leer" id="hand">${h ? karte(h.v) : ''}</div>${h ? 'Gezogen' : '&nbsp;'}</div>
    <div><div class="platz leer" id="ablage">${S.ablage !== null ? taste(S.ablage, darf('ablage'), 'data-a="ablage"', ab && h.von === 'stapel' ? 'Gezogene Karte ablegen' : `Offene Karte ${zahl(S.ablage)}`) : ab ? '<button class="k geht" data-a="ablage" aria-label="Karte zurücklegen"></button>' : ''}</div>${ab ? (h.von === 'stapel' ? 'Ablegen' : 'Zurücklegen') : 'Offen'}</div>
  </div>${solo ? `<div class="wuerfe"><button class="wurf" data-a="tipp" ${jetzt && S.phase !== 'aufdecken' ? '' : 'disabled'} aria-label="Tipp vom Trainer">💡</button><small>Tipp</small></div>` : `<div class="wuerfe">${schnell(5)}<button class="wurf mehrw" data-a="smiles" aria-label="Mehr Reaktionen">•••</button></div>`}</div><p class="sag ${jetzt ? 'jetzt' : ''}" role="status">${esc(text)}</p>
  ${ende ? '<button class="knopf gross" data-a="punkte">Punkte ansehen</button>' : fehlt ? `<button class="klein" data-a="vertrete" data-i="${fehlt.i}">Computer für ${esc(fehlt.name)} ziehen lassen</button>` : ''}</section>
  ${meinStand(m)}
  <section class="meins"><div class="brett">${m.karten.map((v, i) => v === null ? `<div class="k leer" data-f="${m.i}-${i}"></div>` : taste(v, darf('feld', i), `data-a="feld" data-i="${i}" data-f="${m.i}-${i}" style="--n:${i}"`, `Reihe ${(i >> 2) + 1}, Spalte ${i % 4 + 1}: ${wie(v)}`).replace('class="k ', `class="k ${gibt ? 'gibt ' : ''}`)).join('')}</div></section></main>`;
  // Zuletzt getauschte oder aufgedeckte Karte bleibt markiert, bis der nächste zieht
  const l = S.zuletzt; if (l && S.phase !== 'aufdecken' && Number.isInteger(l.feld)) { const e = $(`[data-f="${l.wer}-${l.feld}"]:not(.leer)`); if (e) e.classList.add('frisch'); }
  // Viele Gegner auf kleinem Bildschirm stehen in einer Reihe: Wer dran ist, rückt in die Mitte.
  const z = $('.viele'), d = z && $(`[data-p="${S.dran}"]`);
  if (z) { if (d) rollt = d.offsetLeft - z.offsetLeft - (z.clientWidth - d.offsetWidth) / 2; z.scrollLeft = rollt; }
}
let rollt = 0;

// ---------- Bewegung ----------
// Eine Kopie fliegt von A nach B, das Ziel bleibt so lange unsichtbar.
function fliege(v, von, nach, o = {}) {
  if (ruhig || !von || !nach) return;
  const a = von.getBoundingClientRect(), b = nach.getBoundingClientRect(), z = o.offen ? null : nach.matches('.platz') ? nach.lastElementChild : nach;
  const e = document.createElement('div'); e.className = klasse(o.dreh ? '?' : v); e.innerHTML = innen(o.dreh ? '?' : v);
  Object.assign(e.style, { left: b.left + 'px', top: b.top + 'px', width: b.width + 'px' });
  flug.append(e); if (z) z.classList.add('weg');
  const dx = a.left - b.left, dy = a.top - b.top, s = a.width / b.width, d = o.dauer || 380, w = o.warte || 0;
  if (o.dreh) setTimeout(() => { e.className = klasse(v); e.innerHTML = innen(v); }, w + d / 2);
  const bei = (t, y, sk = 1) => `translate(${dx * (1 - t)}px,${dy * (1 - t) - 14 * Math.sin(Math.PI * t)}px) scale(${(s * (1 - t) + t) * 1}) scaleX(${sk}) rotate(${y}deg)`;
  e.style.transformOrigin = '0 0';
  const f = o.dreh ? [{ transform: bei(0, 0) }, { transform: bei(.5, 0, .04) }, { transform: bei(1, 0) }] : [{ transform: bei(0, 0) }, { transform: bei(.5, 5) }, { transform: bei(1, 0) }];
  const fertig = () => { e.remove(); if (z) z.classList.remove('weg'); };
  e.animate(f, { duration: d, delay: w, easing: 'cubic-bezier(.3,.1,.2,1)', fill: 'both' }).finished.then(fertig, fertig);
}
function drehe(v, el) {
  if (ruhig || !el) return;
  const i = el.querySelector('i'); if (!i) return;
  const neu = [el.className, el.innerHTML]; el.className = el.className.replace(/f-\w+/, 'zu'); el.innerHTML = innen('?');
  el.animate([{ transform: 'scaleX(1)' }, { transform: 'scale(.03,1.08)' }], { duration: 130, easing: 'ease-in' }).finished.then(() => {
    [el.className, el.innerHTML] = neu; el.animate([{ transform: 'scale(.03,1.08)' }, { transform: 'scaleX(1)' }], { duration: 170, easing: 'ease-out' });
  }, () => {});
}
function bewege(z) {
  const f = i => $(`[data-f="${z.wer}-${i}"]`), hand = $('#hand'), abl = $('#ablage');
  if (z.art === 'nimmt') { fliege(S.hand.v, z.von === 'stapel' ? $('#stapel') : abl, hand, { dreh: z.von === 'stapel' }); ton.spiel('karte'); }
  if (z.art === 'weg' || z.art === 'zurueck') { fliege(S.ablage, hand, abl); ton.spiel('karte'); }
  if (z.art === 'auf') { if (!z.reihe) drehe(z.v, f(z.feld)); ton.spiel('karte'); }
  if (z.art === 'tausch') { fliege(z.v, hand, f(z.feld), { offen: !!z.reihe }); fliege(z.alt, f(z.feld), abl, { offen: !!z.reihe }); ton.spiel('legen'); }
  if (z.reihe) { z.reihe.felder.forEach((x, n) => fliege(z.reihe.v, f(x), abl, { warte: 420 + n * 110, dauer: 480, offen: n > 0 })); ton.spiel('reihe'); if (z.wer === S.ich) brumm([30, 40, 30]); }
}
function smile(wer, e) {
  if (!SMILES[e] || !S || S.phase === 'warten') return;
  const z = wer === S.ich ? $('.meins') : $(`[data-p="${wer}"]`); if (!z) return;
  // Vom Absender groß in die Bildmitte, mit Namen; mehrere zugleich liegen leicht versetzt
  const r = z.getBoundingClientRect(), d = document.createElement('div'), n = flug.querySelectorAll('.smile').length;
  d.className = 'smile'; d.innerHTML = `<span>${SMILES[e]}</span><b>${wer === S.ich ? 'Du' : esc(S.spieler[wer].name)}</b>`;
  const x = innerWidth / 2 + [0, -90, 90, -45, 45][n % 5], y = innerHeight * .42 + [0, 40, 40, -80, -80][n % 5];
  d.style.left = x + 'px'; d.style.top = y + 'px'; flug.append(d);
  const von = `translate(-50%,-50%) translate(${r.left + r.width / 2 - x}px,${r.top + r.height / 2 - y}px) scale(.25)`, mitte = 'translate(-50%,-50%)';
  d.animate([{ transform: von, opacity: .3 }, { transform: mitte + ' scale(1.2) rotate(-8deg)', opacity: 1, offset: .16 }, { transform: mitte + ' rotate(6deg)', opacity: 1, offset: .26 }, { transform: mitte, opacity: 1, offset: .8 }, { transform: 'translate(-50%,-90%) scale(.8)', opacity: 0 }], { duration: ruhig ? 1800 : 2300, easing: 'ease-out' }).finished.then(() => d.remove(), () => d.remove());
  if (wer !== S.ich) brumm(25);
  ton.spiel('karte');
}
function konfetti() {
  if (ruhig) return;
  const c = ['#ffd23f', '#e8443a', '#2f9be0', '#1f9d57', '#fff'], b = innerWidth, h = innerHeight;
  for (let i = 0; i < 70; i++) {
    const e = document.createElement('div'); e.style.cssText = `position:absolute;left:${Math.random() * b}px;top:-20px;width:9px;height:14px;border-radius:2px;background:${c[i % 5]}`;
    // im offenen Dialog, weil der über allem anderen liegt
    e.style.position = 'fixed'; e.style.pointerEvents = 'none'; blatt.append(e);
    e.animate([{ transform: 'none' }, { transform: `translate(${(Math.random() - .5) * 180}px,${h + 60}px) rotate(${Math.random() * 1400 - 700}deg)` }], { duration: 1800 + Math.random() * 1900, delay: Math.random() * 700, easing: 'cubic-bezier(.3,.2,.7,1)' }).finished.then(() => e.remove(), () => {});
  }
}

// ---------- Punkte ----------
function zeigPunkte() {
  const ende = S.phase === 'spielende', runde = ende || S.phase === 'rundenende', sp = S.spieler.map((p, i) => ({ ...p, i })).sort((a, b) => a.summe - b.summe);
  const siegt = sp.filter(p => p.summe === sp[0].summe), n = sp[0].runden.length, e = S.spieler[S.schluss];
  const kopf = ende ? `<div class="sieg">${karte(sp[0].summe).replace(/f-(neg|null|gut|mittel|hoch)/, 'f-neg')}<h2>${siegt.some(p => p.i === S.ich) ? (siegt.length > 1 ? 'Du gewinnst mit!' : 'Du hast gewonnen!') : esc(siegt.map(p => p.name).join(' und ')) + (siegt.length > 1 ? ' gewinnen' : ' gewinnt')}</h2></div>` : `<h2>${runde ? `Punkte nach Runde ${S.runde}` : 'Punktestand'}</h2>`;
  // Allein gegen Computer gewonnen: Kronen merken
  let krone = '';
  if (ende && solo && siegt.length === 1 && siegt[0].i === S.ich) {
    const alt = siege(), b = S.spieler.filter(p => Gegner.finde(p.bot)).map(p => ({ id: Gegner.finde(p.bot).id, name: p.name, wert: Gegner.finde(p.bot).wert })); lager.leg('siege', [...new Set([...alt, ...b.map(g => g.id)])].join(','));
    if (b.length) krone = `<p class="krone">👑 Geschlagen: ${b.map(g => `${esc(g.name)} (${g.wert})`).join(', ')}</p>`;
  }
  const chef = tisch ? (ende ? '<div class="reihe"><button class="knopf gross" data-a="nochmal">Noch ein Spiel</button><button class="knopf" data-a="lobby">' + (solo ? 'Andere Trainer' : 'Mitspieler ändern') + '</button></div>' : '<button class="knopf gross" data-a="weiter">Nächste Runde</button>') : `<p class="puls">Der Gastgeber startet ${ende ? 'das nächste Spiel' : 'die nächste Runde'}.</p>`;
  zeigBlatt(`${kopf}${krone}${runde && S.doppelt ? `<p><b>${S.schluss === S.ich ? 'Du hast' : esc(e.name) + ' hat'}</b> die Runde beendet, aber nicht allein die wenigsten Punkte. Die Runde zählt doppelt.</p>` : ''}
  <ol class="punkte">${sp.map(p => `<li><span>${esc(p.name)}${p.i === S.ich ? ' (du)' : ''}</span><small>${runde ? `${p.runden[n - 1] < 0 ? '' : '+'}${zahl(p.runden[n - 1])}` : ''}</small><b>${zahl(p.summe)}</b><div class="balken"><i style="--p:${Math.max(0, Math.min(100, p.summe))}%;--b:${p.summe >= 75 ? '#e8443a' : p.summe >= 45 ? '#ffd23f' : '#33b56c'}"></i></div></li>`).join('')}</ol>
  ${ende ? '' : '<p class="leise">Bei 100 Punkten ist das Spiel aus.</p>'}
  ${n > 1 ? `<div class="runden"><table><thead><tr><th>Runde</th>${Array.from({ length: n }, (_, i) => `<th>${i + 1}</th>`).join('')}</tr></thead><tbody>${sp.map(p => `<tr><th>${esc(p.name)}</th>${p.runden.map(r => `<td>${zahl(r)}</td>`).join('')}</tr>`).join('')}</tbody></table></div>` : ''}
  ${runde ? chef + '<button class="knopf" data-a="blattzu">Karten ansehen</button>' : '<button class="knopf gross" data-a="blattzu">Weiterspielen</button>'}`, 'punkte');
}

// ---------- Ablauf ----------
function neuerStand(s) {
  const v = S; S = s;
  const endet = p => p === 'rundenende' || p === 'spielende';
  if (s.phase === 'warten') { if (blattArt === 'punkte') blatt.close(); return zeig(); }
  const gibt = !!v && (v.phase === 'warten' || v.runde !== s.runde || endet(v.phase) && !endet(s.phase));
  if (gibt) { blatt.close(); clearTimeout(offenNach); ton.spiel('geben'); }
  zeigTisch(gibt);
  if (blatt.open && blattArt === 'punkte') zeigPunkte();
  if (v && s.zuletzt && s.zuletzt.n !== (v.zuletzt && v.zuletzt.n)) bewege(s.zuletzt);
  if (v) punkteSprung(v);
  if (v && v.dran !== s.dran && amZug()) { ton.spiel('dran'); brumm(60); }
  if (v && v.schluss !== s.schluss && s.schluss >= 0 && !endet(s.phase)) {
    ton.spiel('schluss');
    funk.textContent = s.schluss === s.ich ? 'Alle deine Karten sind offen. Jeder andere ist noch einmal dran.' : `${s.spieler[s.schluss].name} hat alle Karten offen. Jeder andere ist noch einmal dran.`;
    funk.hidden = false; setTimeout(() => { funk.hidden = true; }, 3500);
  }
  if (endet(s.phase) && !(v && endet(v.phase))) {
    clearTimeout(offenNach);
    offenNach = setTimeout(() => { if (!S || !endet(S.phase)) return; zeigPunkte(); if (S.phase === 'spielende') { ton.spiel('sieg'); konfetti(); } }, v ? 2200 : 0);
  }
}
function zeig() {
  if (seite === 'voll') zeigVoll();
  else if (seite === 'spiel' && S) S.phase === 'warten' ? zeigLobby() : zeigTisch();
  else zeigStart();
}
function brauchtName() {
  const n = $('#name'); if (n) name = n.value.replace(/\s+/g, ' ').trim();
  if (!name) { n.focus(); n.placeholder = 'Bitte erst deinen Namen'; return false; }
  lager.leg('name', name); return true;
}
const tu = {
  scan() {
    // Der getippte Name soll das Scannen überstehen
    const n = $('#name'); if (n && n.value.trim()) { name = n.value.trim(); lager.leg('name', name); }
    zeigBlatt(`<h2>QR-Code scannen</h2><div class="sucher"><video playsinline muted autoplay></video><span></span></div><p id="scansag" role="status">Halte die Kamera auf den Code beim Gastgeber.</p><button class="knopf" data-a="blattzu">Abbrechen</button>`, 'scan');
    Scanner.start($('.sucher video'), (t, aus) => { const p = $('#scansag'); if (p) p.textContent = t; if (aus && $('.sucher')) $('.sucher').hidden = true; }, f => {
      brumm(60); ton.spiel('dran'); blatt.close();
      if (f.adresse) { location.href = `http://${f.adresse}/#${new URLSearchParams({ id: ich, name })}`; return; }
      if (!WEB) { location.href = SEITE + '#' + f.code; return; }
      code = f.code; history.replaceState(null, '', '#' + code);
      if (name) { warte(); verbinde(); } else { zeig(); $('#name').focus(); }
    });
  },
  mitcode() { const f = $('#code'), c = Raum.saeubere(f.value); if (!c) { f.value = ''; f.placeholder = '6 Zeichen, z. B. K7MPX2'; f.focus(); return; } if (!brauchtName()) return; code = c; history.replaceState(null, '', '#' + c); tu.beitreten(); },
  async teilen(b) {
    if (navigator.share) { try { await navigator.share({ title: 'Zwölferlei', text: `Spiel mit an Tisch ${code}`, url: link() }); return; } catch (e) { if (e.name === 'AbortError') return; } }
    try { await navigator.clipboard.writeText(link()); b.textContent = 'Link kopiert'; } catch { b.textContent = link(); }
  },
  neu() { if (brauchtName()) oeffne(null, false); },
  solo() { if (!name && $('#name') && !$('#name').value.trim()) $('#name').value = 'Du'; if (brauchtName()) { oeffne(null, true); scrollTo(0, 0); } },
  fort() { if (!brauchtName()) return; let d; try { d = JSON.parse(lager.hol('tisch')); } catch { return; } Raum.amt = d.amt || 0; oeffne(d.s, d.solo, d.code, d.id); },
  zu(b) { if (brauchtName()) location.href = `http://${b.dataset.adr}/#${new URLSearchParams({ id: ich, name })}`; },
  beitreten() { if (seite !== 'voll' && !brauchtName()) return; if (WEB) warte(); verbinde(); },
  platz(b) { if (WEB) warte(); verbinde(+b.dataset.i); },
  smiles() { zeigBlatt(`<h2>Reaktion schicken</h2><div class="smiles">${SMILES.map((s, i) => `<button data-a="smile" data-i="${i}">${s}</button>`).join('')}</div>`); },
  smile(b) { blatt.close(); sende({ t: 'smile', e: +b.dataset.i }); },
  regeln() { zeigBlatt(REGELN); }, blattzu() { blatt.close(); }, punkte() { zeigPunkte(); }, heim,
  heimfrage() { S.phase === 'warten' ? heim() : frage(); },
  menue() { zeigBlatt(`<h2>Menü</h2><button class="knopf" data-a="ton">Töne und Vibration: ${ton.an ? 'an' : 'aus'}</button>${tisch && !solo ? `<div class="feld">${einladung()}</div>` : ''}<button class="knopf" data-a="regeln">Spielregeln</button><button class="knopf" data-a="heimfrage">Spiel verlassen</button><button class="knopf gross" data-a="blattzu">Weiterspielen</button>`); },
  ton() { ton.um(); tu.menue(); },
  gegner() { zeigBlatt(`<h2>Trainer dazu</h2><p class="leise">Tippe an, wer mitspielt. Mit − und + stellst du ein, wie gut sie sind.</p><div class="ggs" id="ggs">${gegnerListe()}</div><button class="knopf gross unten" data-a="blattzu">Fertig</button>`, 'gegner'); },
  bot(b) { tisch.computerDazu(b.dataset.i); tu.merkeGegner(); }, entferne(b) { tisch.entferne(+b.dataset.i); tu.merkeGegner(); },
  staerke(b) { tisch.staerke(+b.dataset.i, +b.dataset.n); tu.merkeGegner(); },
  tipp,
  merkeGegner() { if (solo) lager.leg('gegner', tisch.s.spieler.map(p => p.bot).filter(Boolean).join(',') || null); }, start() { tisch.start(); }, nochmal() { tisch.start(); }, weiter() { tisch.weiter(); }, lobby() { blatt.close(); tisch.lobby(); }, vertrete(b) { tisch.vertrete(+b.dataset.i); },
  stapel() { sende({ t: 'zug', a: { art: 'stapel' } }); },
  ablage() { sende({ t: 'zug', a: { art: S.phase === 'ziehen' ? 'ablage' : S.hand.von === 'stapel' ? 'weg' : 'zurueck' } }); },
  feld(b) { sende({ t: 'zug', a: { art: 'feld', feld: +b.dataset.i } }); },
};
document.addEventListener('click', e => { const b = e.target.closest('[data-a]'); if (b && !b.disabled) tu[b.dataset.a](b); });
document.addEventListener('keydown', e => { if (e.key === 'Enter' && e.target.id === 'name') e.target.blur(); if (e.key === 'Enter' && e.target.id === 'code') tu.mitcode(); });
document.addEventListener('change', e => { if (e.target.id === 'name') { name = e.target.value.trim(); lager.leg('name', name); } });

if (location.hash === '#weg') { hinweis = 'Der Tisch ist gerade nicht erreichbar. Seid ihr im selben WLAN?'; history.replaceState(null, '', location.pathname); }
// Bildschirm bleibt an, solange man am Tisch sitzt (die App regelt das selbst).
let wach = null;
async function bleibWach() { if (G || !navigator.wakeLock || document.hidden || seite !== 'spiel' || wach && !wach.released) return; try { wach = await navigator.wakeLock.request('screen'); } catch { /* z. B. Stromsparmodus */ } }
document.addEventListener('click', bleibWach); setInterval(bleibWach, 5000);
let versteckt = 0;
document.addEventListener('visibilitychange', () => {
  if (document.hidden) { versteckt = Date.now(); return; }
  bleibWach(); still = 0;
  if (raum && Date.now() - versteckt > 4000) { const j = Date.now(); for (const v of zuletztDa.keys()) zuletztDa.set(v, j); raum.wecke(); [700, 2500, 6000].forEach(t => setTimeout(melde, t)); }
});

if (WEB) {
  const lies = () => { const c = Raum.saeubere(location.hash.slice(1)); if (!c || c === code || tisch) return; if (ws) { will = false; ws.close(); S = null; seite = 'start'; } code = c; if (name) { warte(); verbinde(); } else zeig(); };
  addEventListener('hashchange', lies); zeig(); lies();
} else { zeig(); suche(); if (GAST && name) verbinde(); }
