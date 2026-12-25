// Steuert den Qobuz-Webplayer (play.qobuz.com) so, wie es ein Mensch täte: suchen, passende Zeile finden, Play drücken.
// Der Auftrag liegt in sessionStorage, damit er ein Neuladen der Seite übersteht.
(() => {
  if (window.__kd) return;
  const KEY = 'kd-auftrag';
  const SEARCH = '/search/tracks/';
  const T = Object.assign({ tick: 300, url: 7000, simple: 14000, giveUp: 24000, click: 3500 }, window.__kdZeiten);
  const media = new Set();
  let timer = 0;
  let ownTitle = null;

  // Audio-Elemente merken, auch wenn sie nicht im Dokument hängen
  const origPlay = HTMLMediaElement.prototype.play;
  HTMLMediaElement.prototype.play = function (...a) { media.add(this); return origPlay.apply(this, a); };

  const load = () => { try { return JSON.parse(sessionStorage.getItem(KEY)); } catch { return null; } };
  const save = (j) => sessionStorage.setItem(KEY, JSON.stringify(j));
  const all = (sel, root = document) => [...root.querySelectorAll(sel)];
  const visible = (e) => !!e && e.getClientRects().length > 0;
  const inPlayer = (e) => !!e.closest('.player, [class^="player__"], [class*=" player__"]');

  // ---------- Textvergleich ----------
  const norm = (s) => s.toLowerCase().replace(/ß/g, 'ss').normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .replace(/['’`´.]/g, '').replace(/&/g, ' and ').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
  const words = (s) => norm(s).split(' ').filter((w) => w && !['and', 'und', 'the', 'feat', 'ft'].includes(w));
  const core = (s) => s.replace(/\([^)]*\)|\[[^\]]*\]/g, ' ').replace(/\s+-\s+.*$/, '').trim() || s;
  const share = (need, have) => (need.length ? need.filter((w) => have.has(w)).length / need.length : 1);
  const BAD = ['karaoke', 'tribute', 'cover', 'covers', 'instrumental', 'live', 'remix', 'originally', 'style', 'acoustic'];

  function score(text, job) {
    const have = new Set(words(text));
    const title = share(words(core(job.title)), have);
    // Bei mehreren Interpreten genügt der erste
    const artist = Math.max(...[job.artist, job.artist.split(/,|&|\bfeat\.?|\bft\.?/i)[0]].map((a) => share(words(a), have)));
    if (title < 0.7 || artist < 0.5) return 0;
    const wanted = new Set(words(job.artist + ' ' + job.title));
    const bad = BAD.filter((w) => have.has(w) && !wanted.has(w)).length;
    return title * 0.6 + artist * 0.4 - bad * 0.25;
  }

  // ---------- Seite ----------
  const playControl = (row) => row.querySelector('.ListItem__play')
    || all('button, [role="button"], [class*="play" i]', row).find((e) =>
      /(^|[^a-z])(play|abspielen|lire)([^a-z]|$)/i.test([e.getAttribute('class'), e.getAttribute('aria-label'), e.title].join(' ')));

  function bestRow(job) {
    let best = null;
    const rows = all('.ListItem, [role="row"], tr, li, [class*="track" i]');
    for (const row of rows) {
      if (inPlayer(row) || !visible(row)) continue;
      const text = row.innerText || '';
      if (text.length > 400) continue; // ganze Liste statt einer Zeile
      const s = score(text, job);
      if (s <= 0.35) continue;
      const control = !!playControl(row);
      // Reihenfolge der Qobuz-Treffer zählt bei Gleichstand; Zeilen mit Play-Knopf zuerst
      const total = s + (control ? 0.2 : 0);
      if (!best || total > best.total + 1e-9) best = { row, total };
    }
    return best && best.row;
  }

  const playerTitle = () => { const e = document.querySelector('.player__track-title, .player__track-name'); return e ? norm(e.innerText) : ''; };
  const button = (kind) => all(`.pct-player-${kind}, .player [class*="${kind}" i], [class^="player__"][class*="${kind}" i]`).find(visible);
  const isPlaying = () => [...media].some((m) => !m.paused && !m.ended) || (!media.size && !!button('pause'));

  function pause() {
    if (!isPlaying()) return;
    const b = button('pause');
    if (b) b.click();
    // Greift der Knopf nicht sofort, das Audio direkt anhalten
    setTimeout(() => media.forEach((m) => { if (!m.paused) m.pause(); }), 250);
  }
  function resume() {
    if (isPlaying()) return;
    const b = button('play');
    if (b) b.click();
    setTimeout(() => { if (!isPlaying() && media.size) [...media].pop().play().catch(() => {}); }, 600);
  }

  function hover(e) {
    for (const t of ['pointerover', 'mouseover', 'mousemove']) e.dispatchEvent(new MouseEvent(t, { bubbles: true }));
    e.dispatchEvent(new MouseEvent('mouseenter'));
  }

  function typeSearch(q) {
    const input = all('.SearchBar__input, input[type="search"], input[class*="search" i], input[placeholder*="such" i], input[placeholder*="search" i]').find(visible);
    if (!input) return false;
    input.focus();
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(input, q); // am React-Setter vorbei
    input.dispatchEvent(new Event('input', { bubbles: true }));
    for (const t of ['keydown', 'keypress', 'keyup']) {
      input.dispatchEvent(new KeyboardEvent(t, { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
    }
    if (input.form) input.form.requestSubmit();
    return true;
  }
  const query = (job, simple) => (simple
    ? `${job.artist.split(/,|&|\bfeat\.?|\bft\.?/i)[0]} ${core(job.title)}`
    : `${job.artist} ${job.title.replace(/\s+-\s+.*$/, '').replace(/[([](feat|ft)\.?[^)\]]*[)\]]/gi, '')}`).replace(/[()"]/g, ' ').replace(/\s+/g, ' ').trim();

  const needsLogin = () => /\/login/.test(location.pathname) || visible(document.querySelector('input[type="password"]'));

  // ---------- Ablauf ----------
  function finish(job, state) { job.state = state; save(job); }

  function step() {
    // Handy-Sperre des Webplayers ausblenden und Desktop-Breite erzwingen
    all('#mobileOverlay, .mobileOverlay, [class*="mobileOverlay" i]').forEach((e) => { e.style.display = 'none'; });
    const vp = document.querySelector('meta[name="viewport"]');
    if (vp && vp.content !== 'width=1100') vp.content = 'width=1100';

    const job = load();
    if (!job) return;
    if (job.state === 'done') {
      // Springt Qobuz zum nächsten Titel, anhalten: Es soll nur der Song der Karte laufen
      const t = playerTitle();
      if (!ownTitle) ownTitle = t;
      else if (t && t !== ownTitle && !job.over) { job.over = true; save(job); pause(); }
      return;
    }
    if (job.state !== 'search' && job.state !== 'start') return;
    if (needsLogin()) return finish(job, 'login');
    const age = Date.now() - job.since;

    if (job.state === 'start') {
      if (isPlaying()) { ownTitle = null; return finish(job, 'done'); }
      if (Date.now() - job.clicked < T.click) return;
      const row = bestRow(job);
      if (!row || job.tries >= 3) return finish(job, 'failed');
      job.tries++; job.clicked = Date.now(); save(job);
      hover(row);
      const c = playControl(row);
      if (c && job.tries !== 2) c.click();
      else row.dispatchEvent(new MouseEvent('dblclick', { bubbles: true, detail: 2 }));
      return;
    }

    const row = bestRow(job);
    if (row) {
      job.state = 'start'; job.tries = 1; job.clicked = Date.now(); save(job);
      row.scrollIntoView({ block: 'center' });
      hover(row);
      setTimeout(() => {
        const c = playControl(row);
        if (c) c.click(); else row.dispatchEvent(new MouseEvent('dblclick', { bubbles: true, detail: 2 }));
      }, 150);
      return;
    }
    if (!job.typed) { if (typeSearch(query(job))) { job.typed = true; save(job); } }
    if (job.typed && !job.tab) {
      const tab = all('a, button, [role="tab"]').find((e) => visible(e) && !inPlayer(e) && /^(titel|tracks|songs)( \(?\d+\)?)?$/i.test(e.innerText.trim()));
      if (tab) { job.tab = true; save(job); tab.click(); return; }
    }
    if (age > T.giveUp) return finish(job, 'notfound');
    if (age > T.simple && !job.simple) { job.simple = true; save(job); location.assign(SEARCH + encodeURIComponent(query(job, true))); return; }
    if (age > T.url && !job.url) { job.url = true; save(job); location.assign(SEARCH + encodeURIComponent(query(job))); }
  }

  const start = () => { clearInterval(timer); timer = setInterval(step, T.tick); step(); };

  window.__kd = {
    play(artist, title) {
      pause();
      ownTitle = null;
      // Kurz warten, bis der alte Song wirklich steht, sonst gilt er als der neue
      sessionStorage.removeItem(KEY);
      save({ artist, title, state: 'wait' });
      setTimeout(() => { save({ artist, title, state: 'search', since: Date.now() }); step(); }, 400);
    },
    pause,
    resume,
    stop() { sessionStorage.removeItem(KEY); pause(); },
    status() { const j = load(); return JSON.stringify({ state: j ? j.state : 'idle', playing: isPlaying(), login: needsLogin() }); },
    // Nur Aufbau der Seite, keine Kontodaten: Klassennamen und Zustand
    diagnose() {
      const cls = {};
      all('[class]').forEach((e) => (e.getAttribute('class') || '').split(/\s+/).forEach((c) => {
        if (/play|pause|track|search|list|row|overlay|login/i.test(c)) cls[c] = (cls[c] || 0) + 1;
      }));
      return JSON.stringify({ pfad: location.pathname.split('/').slice(0, 3).join('/'), auftrag: load(), audio: media.size, laeuft: isPlaying(), klassen: cls }, null, 1);
    },
    _score: score,
  };
  start();
})();
