// Song automatisch über Spotify abspielen, ohne dass die Spotify-Oberfläche erscheint.
// Läuft nur auf einer eigenen Webseite, nicht im Claude-Artefakt (dort sind fremde Server gesperrt).
// Braucht Spotify Premium und eine eigene Client-ID (kein Geheimnis: Anmeldung per PKCE).
window.Spotify_ = (() => {
  const REDIRECT = location.origin + location.pathname;
  const SCOPES = 'streaming user-read-email user-read-private user-read-playback-state user-modify-playback-state';
  const store = {
    get: (k) => { try { return localStorage.getItem('kd-spotify-' + k); } catch { return null; } },
    set: (k, v) => { try { if (v == null) localStorage.removeItem('kd-spotify-' + k); else localStorage.setItem('kd-spotify-' + k, v); } catch {} },
  };
  let player = null, sdkDevice = null, sdkReady = null, usedDevice = null, playing = false, onChange = () => {}, run = 0;
  const setPlaying = (p) => { if (p !== playing) { playing = p; onChange(p); } };

  // ---------- Anmeldung ----------
  const b64 = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  const random = () => b64(crypto.getRandomValues(new Uint8Array(48)));

  async function login(clientId) {
    const verifier = random(), state = random();
    store.set('id', clientId); store.set('verifier', verifier); store.set('state', state);
    const challenge = b64(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))));
    location.assign('https://accounts.spotify.com/authorize?' + new URLSearchParams({
      client_id: clientId, response_type: 'code', redirect_uri: REDIRECT, scope: SCOPES,
      code_challenge_method: 'S256', code_challenge: challenge, state,
    }));
  }
  async function tokenRequest(params) {
    const r = await fetch('https://accounts.spotify.com/api/token', {
      method: 'POST', body: new URLSearchParams({ client_id: store.get('id'), ...params }),
    });
    if (!r.ok) { if (r.status === 400) store.set('refresh', null); throw new Error('Die Spotify-Anmeldung ist abgelaufen. Bitte neu verbinden.'); }
    const t = await r.json();
    store.set('access', t.access_token);
    store.set('until', String(Date.now() + (t.expires_in - 60) * 1000));
    if (t.refresh_token) store.set('refresh', t.refresh_token);
    return t.access_token;
  }
  let refreshing = null; // nie zwei Erneuerungen zugleich, das Erneuerungstoken gilt nur einmal
  function token(force) {
    if (!force && store.get('access') && Date.now() < Number(store.get('until'))) return Promise.resolve(store.get('access'));
    refreshing = refreshing || tokenRequest({ grant_type: 'refresh_token', refresh_token: store.get('refresh') || '' }).finally(() => { refreshing = null; });
    return refreshing;
  }
  /** Rückkehr von der Spotify-Anmeldung auswerten. */
  async function init() {
    const p = new URLSearchParams(location.search);
    if (p.has('code') || p.has('error')) {
      history.replaceState(null, '', REDIRECT);
      const ok = p.get('state') && p.get('state') === store.get('state');
      const verifier = store.get('verifier');
      store.set('state', null); store.set('verifier', null);
      if (!ok || p.has('error')) throw new Error('Die Spotify-Anmeldung wurde nicht abgeschlossen.');
      await tokenRequest({ grant_type: 'authorization_code', code: p.get('code'), redirect_uri: REDIRECT, code_verifier: verifier });
    }
    if (connected()) startSdk();
  }
  const connected = () => !!store.get('refresh');
  function logout() { pause().catch(() => {}); if (player) player.disconnect(); player = null; sdkDevice = null; sdkReady = null; for (const k of ['access', 'refresh', 'until']) store.set(k, null); }

  // ---------- Schnittstelle ----------
  async function api(method, path, body, retry = true) {
    const r = await fetch('https://api.spotify.com/v1' + path, {
      method, headers: { Authorization: 'Bearer ' + await token(), ...(body ? { 'Content-Type': 'application/json' } : {}) },
      body: body ? JSON.stringify(body) : undefined,
    });
    if (r.status === 401 && retry) { await token(true); return api(method, path, body, false); }
    const text = await r.text();
    let data = null; try { data = JSON.parse(text); } catch {}
    if (r.ok) return data;
    const reason = (data && data.error && (data.error.reason || data.error.message)) || '';
    const e = new Error(/PREMIUM/i.test(reason) ? 'Automatisch abspielen geht nur mit Spotify Premium.'
      : r.status === 403 ? 'Spotify lehnt das ab (' + (reason || '403') + '). Ist dein Konto in der Spotify-App-Einrichtung eingetragen und Premium aktiv?'
      : r.status === 404 ? 'Kein Abspielgerät gefunden. Öffne kurz die Spotify-App und scanne noch einmal.'
      : r.status === 429 ? 'Zu viele Anfragen an Spotify. Warte kurz und scanne noch einmal.'
      : 'Spotify meldet einen Fehler (' + r.status + ').');
    e.status = r.status; throw e;
  }

  // ---------- Abspielen in dieser Seite ----------
  function startSdk() {
    sdkReady = sdkReady || new Promise((resolve) => {
      window.onSpotifyWebPlaybackSDKReady = () => {
        player = new window.Spotify.Player({
          name: 'Kartendreher', volume: 0.9, enableMediaSession: false, // sonst zeigt das System den Titel an
          getOAuthToken: (cb) => token().then(cb, () => {}),
        });
        player.addListener('ready', (d) => { sdkDevice = d.device_id; resolve(sdkDevice); });
        player.addListener('not_ready', () => { sdkDevice = null; });
        for (const ev of ['initialization_error', 'authentication_error', 'account_error']) player.addListener(ev, () => resolve(null));
        player.addListener('player_state_changed', (s) => { if (usedDevice && usedDevice === sdkDevice) setPlaying(!!s && !s.paused); });
        player.connect();
      };
      const s = document.createElement('script');
      s.src = 'https://sdk.scdn.co/spotify-player.js'; s.onerror = () => resolve(null);
      document.head.append(s);
      setTimeout(() => resolve(sdkDevice), 8000);
    });
    return sdkReady;
  }
  /** Bei einem Tippen aufrufen: Handy-Browser erlauben Ton nur danach. */
  const unlock = () => { if (player && player.activateElement) player.activateElement(); };

  async function device() {
    await startSdk();
    if (sdkDevice) return sdkDevice;
    // Browser kann nicht selbst abspielen: Spotify-App auf diesem oder einem anderen Gerät nehmen
    const list = ((await api('GET', '/me/player/devices')) || {}).devices || [];
    const d = list.find((x) => x.is_active) || list.find((x) => /smartphone/i.test(x.type)) || list[0];
    if (!d) { const e = new Error('Kein Abspielgerät gefunden. Öffne kurz die Spotify-App und scanne noch einmal.'); e.status = 404; throw e; }
    return d.id;
  }

  const norm = (s) => s.toLowerCase().replace(/ß/g, 'ss').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/['’`´.]/g, '').replace(/&/g, ' and ').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
  const words = (s) => norm(s).split(' ').filter((w) => w && !['and', 'und', 'the', 'feat', 'ft'].includes(w));
  const core = (s) => s.replace(/\([^)]*\)|\[[^\]]*\]/g, ' ').replace(/\s+-\s+.*$/, '').trim() || s;
  const share = (need, have) => (need.length ? need.filter((w) => have.has(w)).length / need.length : 1);
  const VERSIONS = ['karaoke', 'tribute', 'cover', 'instrumental', 'live', 'remix', 'originally', 'acoustic'];
  function pick(tracks, artist, title) {
    let best = null, top = 0.6;
    const wanted = new Set(words(artist + ' ' + title));
    for (const t of tracks) {
      const name = new Set(words(t.name)), by = new Set(words(t.artists.map((a) => a.name).join(' ')));
      const ti = share(words(core(title)), name);
      const ar = Math.max(share(words(artist), by), share(words(artist.split(/,|&|\bfeat\.?|\bft\.?/i)[0]), by));
      if (ti < 0.7 || ar < 0.5) continue;
      const all = new Set([...name, ...by]);
      const s = ti * 0.6 + ar * 0.4 - 0.25 * VERSIONS.filter((w) => all.has(w) && !wanted.has(w)).length;
      if (s > top + 1e-9) { top = s; best = t; }
    }
    return best;
  }

  /** Spielt den Song der Karte. Liefert false, wenn inzwischen eine andere Karte dran ist. */
  async function play(artist, title, query) {
    const mine = ++run;
    const found = await api('GET', '/search?' + new URLSearchParams({ type: 'track', limit: '10', q: query }));
    const t = pick((found.tracks.items || []).filter(Boolean), artist, title);
    if (!t) throw new Error('Diesen Song habe ich bei Spotify nicht gefunden. Nimm eine andere Karte.');
    const id = await device();
    if (mine !== run) return false;
    await api('PUT', '/me/player/play?device_id=' + encodeURIComponent(id), { uris: [t.uri], position_ms: 0 });
    usedDevice = id;
    if (mine !== run) { await pause(true); return false; }
    setPlaying(true);
    return true;
  }
  async function pause(force) {
    if (!playing && !force) return;
    setPlaying(false);
    await api('PUT', '/me/player/pause?device_id=' + encodeURIComponent(usedDevice));
  }
  async function resume() {
    if (!usedDevice) return;
    await api('PUT', '/me/player/play?device_id=' + encodeURIComponent(usedDevice));
    setPlaying(true);
  }
  /** Vor dem nächsten Scan: laufende Suche verwerfen und Musik anhalten. */
  const stop = () => { run++; return pause().catch(() => {}); };

  return { init, login, logout, connected, play, pause, resume, stop, unlock, pick, redirect: REDIRECT,
    clientId: () => store.get('id') || '', isPlaying: () => playing, set onchange(f) { onChange = f; } };
})();
