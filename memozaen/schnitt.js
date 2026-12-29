{
// Ein Clip ist nur ein Verweis: {v: Video, a: Anfang, e: Ende, titel, jahr}. Es wird nichts heruntergeladen.
const $ = (id) => document.getElementById(id);
const KEY = 'memozaen-clips';
let clips = []; try { clips = JSON.parse(localStorage.getItem(KEY)) || []; } catch { /* leer */ }
let video = '9NyJTkuc4zg', player, bereit = false, stoppBei = null;
const zeit = (s) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, '0')}`;
const runden = (s) => Math.round(s * 10) / 10;
const fertig = (c) => c.titel.trim() && /^(19|20)\d\d$/.test(c.jahr) && c.e > c.a;

function sichern() {
  try { localStorage.setItem(KEY, JSON.stringify(clips)); } catch { $('meldung').textContent = 'Der Browser speichert nichts. Kopiere die Liste, bevor du gehst.'; }
  $('anzahl').textContent = `${clips.length} Clips, ${clips.filter(fertig).length} spielbereit`;
}
function zeichnen() {
  $('clips').replaceChildren(...clips.map((c, i) => {
    const d = document.createElement('div'); d.className = 'clip';
    d.innerHTML = `<button data-a="hoeren"></button><input data-f="titel" placeholder="Welches Meme?" maxlength="60" aria-label="Titel"><input data-f="jahr" placeholder="Jahr" inputmode="numeric" maxlength="4" aria-label="Jahr">
      <div class="fein"><button data-a="a-">Anfang früher</button><button data-a="a+">Anfang später</button><button data-a="e-">Ende früher</button><button data-a="e+">Ende später</button><button data-a="weg">Löschen</button></div>`;
    d.dataset.i = i;
    d.querySelector('[data-a=hoeren]').textContent = `${zeit(c.a)} bis ${c.e ? zeit(c.e) : '…'}`;
    d.querySelectorAll('input').forEach((x) => { x.value = c[x.dataset.f]; });
    return d;
  }));
  sichern();
}
const offener = () => clips.find((c) => !c.e && c.v === video);
const jetzt = () => (bereit ? runden(player.getCurrentTime()) : null);
const beenden = (t) => { const o = offener(); if (o) { if (t - o.a >= 0.5) o.e = t; else clips.splice(clips.indexOf(o), 1); } };

$('schnitt').onclick = () => {
  const t = jetzt(); if (t === null) return;
  stoppBei = null; beenden(t);
  clips.push({ v: video, a: t, e: 0, titel: '', jahr: '' });
  clips.sort((x, y) => (x.v === y.v ? x.a - y.a : x.v < y.v ? -1 : 1));
  zeichnen();
};
$('ende').onclick = () => { const t = jetzt(); if (t !== null) { beenden(t); zeichnen(); } };
$('rueck').onclick = () => { if (bereit) { stoppBei = null; player.seekTo(Math.max(0, jetzt() - 5), true); } };
$('clips').onclick = (ev) => {
  const a = ev.target.dataset.a; if (!a) return;
  const i = +ev.target.closest('.clip').dataset.i, c = clips[i];
  if (a === 'hoeren') {
    if (!bereit) return;
    if (c.v !== video) { video = c.v; $('link').value = 'https://youtu.be/' + video; player.loadVideoById({ videoId: c.v, startSeconds: c.a }); }
    else { player.seekTo(c.a, true); player.playVideo(); }
    stoppBei = c.e || null; return;
  }
  if (a === 'weg') clips.splice(i, 1);
  else {
    const f = a[0]; if (f === 'e' && !c.e) return;
    const n = runden(Math.max(0, c[f] + (a[1] === '+' ? 0.5 : -0.5)));
    if (f === 'a' ? (!c.e || n < c.e) : n > c.a) c[f] = n;
  }
  zeichnen();
};
$('clips').oninput = (ev) => { clips[+ev.target.closest('.clip').dataset.i][ev.target.dataset.f] = ev.target.value; sichern(); };
$('kopieren').onclick = async () => {
  const t = clips.map((c) => [c.v, c.a, c.e, c.titel, c.jahr].join(' | ')).join('\n');
  try { await navigator.clipboard.writeText(t); $('meldung').textContent = 'Liste kopiert.'; }
  catch { $('liste').value = t; $('liste').hidden = false; $('liste').select(); $('meldung').textContent = 'Markiere die Liste und kopiere sie von Hand.'; }
};
$('laden').onsubmit = (ev) => {
  ev.preventDefault();
  const m = $('link').value.match(/(?:youtu\.be\/|v=|shorts\/|embed\/|^)([\w-]{11})(?![\w-])/);
  if (!m) { $('meldung').textContent = 'Das ist kein YouTube-Link.'; return; }
  if (bereit) { beenden(jetzt()); zeichnen(); player.cueVideoById(m[1]); }
  video = m[1]; stoppBei = null; $('meldung').textContent = '';
};
$('link').value = 'https://youtu.be/' + video;
window.onYouTubeIframeAPIReady = () => {
  player = new YT.Player('yt', { videoId: video, playerVars: { playsinline: 1, rel: 0 }, events: {
    onReady: () => { bereit = true; },
    onError: () => { $('meldung').textContent = 'Dieses Video lässt sich hier nicht abspielen. Versuche einen anderen Upload.'; } } });
};
const sc = document.createElement('script'); sc.src = 'https://www.youtube.com/iframe_api';
sc.onerror = () => { $('meldung').textContent = 'YouTube ist nicht erreichbar.'; };
document.head.append(sc);
setInterval(() => {
  if (!bereit) return;
  const t = player.getCurrentTime(); $('zeit').textContent = zeit(t);
  if (stoppBei && t >= stoppBei) { stoppBei = null; player.pauseVideo(); }
}, 100);
zeichnen();
}
