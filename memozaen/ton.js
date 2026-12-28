// O-Ton-Leiste am unteren Rand. Sie liegt außerhalb von #app, damit der Player das Neuzeichnen überlebt.
// Das Videobild bleibt zu, bis aufgedeckt ist: Titel und Vorschaubild verraten oft das Jahr.
const Ton = (() => {
  const LAENGE = 25;
  const el = document.getElementById('ton');
  el.innerHTML = `<div class="film"><div id="yt"></div><span class="blende"></span></div>
    <div class="regler"><button id="tonplay" class="haupt">O-Ton abspielen</button><button id="tonvor">15 s weiter</button><p id="tontext" role="status"></p></div>`;
  const $ = (id) => document.getElementById(id);
  const text = (t) => { $('tontext').textContent = t; };
  let api, player, ton = null, offen = false, start = 0, laeuft = false, uhr, warte;

  const zustand = (film) => { el.dataset.film = film; };
  const knopf = () => { $('tonplay').textContent = laeuft ? 'Stopp' : 'O-Ton abspielen'; };
  const stopp = () => { clearTimeout(uhr); clearTimeout(warte); laeuft = false; knopf(); if (player && player.pauseVideo) player.pauseVideo(); };

  function fehler(t) {
    stopp();
    text(`${t} Öffnet die Beschreibung oder nehmt eine andere Karte.`);
    if (!ton) return;
    const a = document.createElement('a');
    a.href = `https://www.youtube.com/watch?v=${ton[0]}`; a.target = '_blank'; a.rel = 'noopener';
    a.textContent = 'Auf YouTube öffnen (kann das Jahr verraten)';
    $('tontext').append(' ', a);
  }

  function laden() {
    api ||= new Promise((ok, nein) => {
      window.onYouTubeIframeAPIReady = ok;
      const sc = document.createElement('script');
      sc.src = 'https://www.youtube.com/iframe_api';
      sc.onerror = () => { api = null; sc.remove(); nein(new Error('YouTube nicht erreichbar')); };
      document.head.append(sc);
    }).then(() => new Promise((ok) => {
      player = new YT.Player('yt', { width: 240, height: 200, playerVars: { playsinline: 1, controls: 0, rel: 0, disablekb: 1 },
        events: { onReady: ok, onStateChange: wechsel, onError: () => fehler('Dieser O-Ton lässt sich nicht abspielen.') } });
    }));
    return api;
  }

  function wechsel(e) {
    if (e.data === 1) { // läuft
      clearTimeout(warte); clearTimeout(uhr);
      laeuft = true; knopf(); text('');
      if (!offen) { zustand('zu'); uhr = setTimeout(stopp, LAENGE * 1000); }
      if (ton && ton[2]) uhr = setTimeout(stopp, (ton[2] - start) * 1000); // geschnittener Clip: nie in den nächsten laufen
    } else if (e.data === 0 || e.data === 2) { clearTimeout(uhr); laeuft = false; knopf(); }
  }

  async function spielen() {
    const t = ton;
    clearTimeout(warte);
    text('O-Ton wird geladen …');
    try { await laden(); } catch { if (t === ton) fehler('YouTube ist nicht erreichbar.'); return; }
    if (t !== ton || !t) return;
    player.loadVideoById({ videoId: t[0], startSeconds: start });
    // iPhones erlauben den Start manchmal nur per Tipp auf das Video selbst
    warte = setTimeout(() => { if (!laeuft && !offen) zustand('tippen'); text('Falls nichts läuft: Tippt auf das Video.'); }, 4000);
  }

  $('tonplay').onclick = () => (laeuft ? stopp() : spielen());
  $('tonvor').onclick = () => { start += 15; spielen(); };

  return {
    karte(neu, aufgedeckt) {
      const anders = String(neu) !== String(ton);
      if (anders) { stopp(); ton = neu; start = neu ? neu[1] : 0; text(''); }
      if (aufgedeckt && !offen && !(ton && ton[2])) clearTimeout(uhr);
      offen = !!aufgedeckt;
      $('tonvor').hidden = !!(ton && ton[2]);
      el.hidden = !ton;
      document.body.classList.toggle('mitton', !!ton);
      if (!ton || anders || offen) zustand(offen && player ? 'offen' : 'zu');
    }
  };
})();
