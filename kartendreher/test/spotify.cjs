// Prüft die Spotify-Anbindung der Webseite gegen nachgebaute Spotify-Antworten (nicht das echte Spotify).
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path'), assert = require('assert');
const file = (f) => fs.readFileSync(path.join(__dirname, '..', f));
const URL0 = 'https://seite.test/kartendreher/';
const SDK = `window.Spotify={Player:class{constructor(o){window.opts=o;this.l={}}addListener(e,f){this.l[e]=f}connect(){setTimeout(()=>this.l[window.sdkOk===false?'initialization_error':'ready']({device_id:'browser'}),50)}activateElement(){window.unlocked=true}disconnect(){}}};onSpotifyWebPlaybackSDKReady();`;
const track = (name, artist, uri) => ({ name, uri, artists: [{ name: artist }] });
(async () => {
  const browser = await chromium.launch();
  async function scenario(opt) {
    const ctx = await browser.newContext(); const page = await ctx.newPage(); const calls = [], errors = [];
    page.on('pageerror', (e) => errors.push(e.message));
    if (opt.sdk === false) await page.addInitScript(() => { window.sdkOk = false; });
    await ctx.route('**/*', async (r) => {
      const q = r.request(), u = new URL(q.url()), cors = { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*', 'access-control-allow-methods': '*' };
      const json = (d, status = 200) => r.fulfill({ status, headers: cors, contentType: 'application/json', body: JSON.stringify(d) });
      if (q.method() === 'OPTIONS') return r.fulfill({ status: 204, headers: cors });
      if (u.host === 'seite.test') {
        const f = u.pathname.split('/').pop();
        if (f === 'karten.json') return r.fulfill({ contentType: 'application/json', body: file('app/src/main/assets/karten.json') });
        if (f === 'spotify.js') return r.fulfill({ contentType: 'text/javascript', body: file('web/spotify.js') });
        return r.fulfill({ contentType: 'text/html', body: file('web/index.html') });
      }
      if (u.host === 'sdk.scdn.co') return r.fulfill({ contentType: 'text/javascript', body: SDK });
      if (u.host === 'accounts.spotify.com' && u.pathname === '/authorize') {
        assert.equal(u.searchParams.get('redirect_uri'), URL0); assert.equal(u.searchParams.get('code_challenge_method'), 'S256');
        return r.fulfill({ contentType: 'text/html', body: '<script>location.replace(' + JSON.stringify(URL0 + '?code=abc&state=' + (opt.badState ? 'falsch' : u.searchParams.get('state'))) + ')</script>' });
      }
      if (u.pathname === '/api/token') { const b = new URLSearchParams(q.postData()); calls.push('token ' + b.get('grant_type')); return json({ access_token: 'T' + calls.length, refresh_token: 'R', expires_in: opt.short ? 30 : 3600 }); }
      if (u.host === 'api.spotify.com') {
        calls.push(q.method() + ' ' + u.pathname + ' ' + (q.postData() || '') + ' ' + (u.searchParams.get('device_id') || ''));
        if (u.pathname.endsWith('/search')) { assert(Number(u.searchParams.get('limit')) <= 10); return json({ tracks: { items: [track('Jolene (Karaoke)', 'Dolly Parton Tribute', 'k'), track('Jolene - Live', 'Dolly Parton', 'l'), track('Jolene', 'Dolly Parton', 'richtig')] } }); }
        if (u.pathname.endsWith('/devices')) return json({ devices: opt.devices || [] });
        if (opt.noPremium) return json({ error: { status: 403, reason: 'PREMIUM_REQUIRED' } }, 403);
        return r.fulfill({ status: 204, headers: cors });
      }
      return r.abort();
    });
    await page.goto(URL0);
    await page.selectOption('#service', 'spotify');
    await page.click('#auto summary'); await page.fill('#client', 'a'.repeat(32)); await page.click('#connect button');
    await page.waitForURL(/code=abc/, { timeout: 9000 }).catch(() => {});
    await page.waitForFunction(() => window.Spotify_ && !location.search && /verbunden|nicht abgeschlossen/.test(document.getElementById('status').textContent), null, { timeout: 9000 });
    return { page, calls, errors, card: async () => { await page.fill('#number', '276'); await page.click('#form button'); await page.waitForFunction(() => !/wird gestartet/.test(document.getElementById('status').textContent), null, { timeout: 12000 }); await page.waitForTimeout(100); return page.textContent('#status'); } };
  }
  await Promise.all([
    (async () => {
      const s = await scenario({});
      assert.match(await s.card(), /Song läuft/);
      assert(s.calls.includes('PUT /v1/me/player/play {"uris":["richtig"],"position_ms":0} browser'), s.calls.join('\n'));
      assert.equal(await s.page.evaluate(() => window.opts.enableMediaSession), false);
      assert.equal(await s.page.evaluate(() => window.unlocked), true);
      assert(!/Jolene|Dolly/.test(await s.page.innerText('body')) && !/Jolene/.test(await s.page.title()));
      assert.equal(await s.page.isVisible('#open'), false);
      await s.page.click('#pause'); await s.page.waitForTimeout(100); assert.equal(await s.page.textContent('#pause'), 'Weiter');
      await s.page.click('#pause'); await s.page.waitForTimeout(100); assert.equal(await s.page.textContent('#pause'), 'Pause');
      await s.page.click('#reveal'); assert(/Jolene/.test(await s.page.innerText('#answer')));
      await s.page.reload(); await s.page.waitForTimeout(400); assert.match(await s.page.textContent('#status'), /verbunden/);
      assert.deepEqual(s.errors, []); console.log('ok  Scan startet den richtigen Song verdeckt, Pause, Weiter, Auflösen, bleibt verbunden');
    })(),
    (async () => { const s = await scenario({ sdk: false, devices: [{ id: 'pc', type: 'Computer' }, { id: 'handy', type: 'Smartphone' }] }); assert.match(await s.card(), /Song läuft/); assert(s.calls.some((c) => c.includes('/play') && c.endsWith(' handy'))); console.log('ok  Ersatz: Spotify-App auf dem Handy'); })(),
    (async () => { const s = await scenario({ sdk: false }); assert.match(await s.card(), /Kein Abspielgerät/); console.log('ok  Meldung ohne Abspielgerät'); })(),
    (async () => { const s = await scenario({ noPremium: true }); assert.match(await s.card(), /Premium/); console.log('ok  Meldung ohne Premium'); })(),
    (async () => { const s = await scenario({ short: true }); assert.match(await s.card(), /Song läuft/); assert(s.calls.includes('token refresh_token')); console.log('ok  Anmeldung wird erneuert'); })(),
    (async () => { const s = await scenario({ badState: true }); assert.match(await s.page.textContent('#status'), /nicht abgeschlossen/); assert(!s.calls.length); console.log('ok  Fremde Anmeldung wird abgewiesen'); })(),
  ]);
  await browser.close();
})().catch((e) => { console.error(e); process.exit(1); });
