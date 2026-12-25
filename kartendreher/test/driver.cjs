// Prüft driver.js gegen eine nachgebaute Testseite (nicht gegen das echte Qobuz).
// Aufruf: node test/driver.cjs
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const assert = require('assert');
const driver = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/driver.js'), 'utf8');
const cards = JSON.parse(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/karten.json'), 'utf8'));

const page0 = (opt) => `<!doctype html><meta name="viewport" content="width=device-width">
<div id="mobileOverlay">gesperrt</div>
${opt.login ? '<input type="password">' : ''}
${opt.noInput ? '' : '<input class="SearchBar__input">'}
<div id="list"></div>
<div class="player"><span class="player__track-title"></span><button class="pct-player-play">x</button></div>
<script>
const opt = ${JSON.stringify(opt)};
class Fake extends EventTarget {}
window.log = [];
const a = new Audio();
let paused = true;
Object.defineProperty(a, 'paused', { get: () => paused });
Object.defineProperty(HTMLMediaElement.prototype, 'play', { configurable: true, writable: true, value() { paused = false; ui(); return Promise.resolve(); } });
a.pause = () => { paused = true; ui(); };
const btn = document.querySelector('.player button');
const ui = () => { btn.className = paused ? 'pct-player-play' : 'pct-player-pause'; };
btn.onclick = () => (paused ? a.play() : a.pause());
window.next = (t) => { document.querySelector('.player__track-title').textContent = t; a.play(); };
function show(q) {
  log.push(q);
  setTimeout(() => {
    list.innerHTML = '';
    for (const [title, artist] of opt.rows) {
      const r = document.createElement('div'); r.className = 'ListItem';
      r.innerHTML = '<div class="ListItem__play">▶</div><div>' + title + '</div><div>' + artist + '</div>';
      const go = () => { window.played = title + '|' + artist; next(title); };
      if (opt.dbl) r.ondblclick = go; else r.firstChild.onclick = go;
      list.append(r);
    }
  }, 100);
}
const inp = document.querySelector('.SearchBar__input');
if (inp) inp.onkeydown = (e) => { if (e.key === 'Enter') show(inp.value); };
if (location.pathname.startsWith('/search/tracks/')) show(decodeURIComponent(location.pathname.split('/').pop()));
</script>`;

(async () => {
  const browser = await chromium.launch();
  const run = async (name, opt, card, expect) => {
    const page = await browser.newPage();
    await page.route('**/*', (r) => r.fulfill({ contentType: 'text/html; charset=utf-8', body: page0(opt) }));
    page.on('load', () => page.evaluate(driver).catch(() => {})); // wie onPageFinished
    await page.addInitScript(() => { window.__kdZeiten = { tick: 50, url: 700, simple: 1400, giveUp: 2500, click: 400 }; });
    await page.goto('https://play.qobuz.com/');
    await page.waitForFunction(() => window.__kd);
    await page.evaluate(([a, t]) => __kd.play(a, t), card);
    let s;
    for (let i = 0; i < 100; i++) {
      s = JSON.parse(await page.evaluate(() => (window.__kd ? __kd.status() : '{}')).catch(() => '{}'));
      if (['done', 'notfound', 'failed', 'login'].includes(s.state)) break;
      await page.waitForTimeout(60);
    }
    assert.equal(s.state, expect.state, name);
    if (expect.played) assert.equal(await page.evaluate(() => window.played), expect.played, name);
    if (expect.after) await expect.after(page);
    console.log('ok  ' + name);
    await page.close();
  };
  const playing = (p) => p.evaluate(() => JSON.parse(__kd.status()).playing);
  const abba = [['Dancing Queen (Karaoke Version)', 'ABBA Tribute'], ['Waterloo', 'ABBA'], ['Dancing Queen', 'ABBA'], ['Dancing Queen (Live)', 'ABBA']];

  await run('Original statt Karaoke und Live; Pause, Weiter, Folgetitel', { rows: abba }, ['ABBA', 'Dancing Queen'], {
    state: 'done', played: 'Dancing Queen|ABBA', after: async (p) => {
      assert.equal(await playing(p), true);
      await p.evaluate(() => __kd.pause()); await p.waitForTimeout(400); assert.equal(await playing(p), false);
      await p.evaluate(() => __kd.resume()); await p.waitForTimeout(800); assert.equal(await playing(p), true);
      await p.evaluate(() => next('Anderer Song')); await p.waitForTimeout(500); assert.equal(await playing(p), false);
      assert.equal(await p.evaluate(() => getComputedStyle(mobileOverlay).display), 'none');
      // zweite Karte direkt danach
      await p.evaluate(() => __kd.play('ABBA', 'Waterloo')); await p.waitForTimeout(1200);
      assert.equal(await p.evaluate(() => window.played), 'Waterloo|ABBA'); assert.equal(await playing(p), true);
      await p.evaluate(() => __kd.stop()); await p.waitForTimeout(400); assert.equal(await playing(p), false);
    } });
  await run('Ohne Suchfeld: Suche über die Adresse, Auftrag übersteht Neuladen', { rows: abba, noInput: true }, ['ABBA', 'Waterloo'], { state: 'done', played: 'Waterloo|ABBA' });
  await run('Start per Doppelklick', { rows: abba, dbl: true }, ['ABBA', 'Waterloo'], { state: 'done', played: 'Waterloo|ABBA' });
  await run('Falscher Interpret wird nicht gespielt', { rows: [['Jolene', 'Unbekannte Band']] }, ['Dolly Parton', 'Jolene'], { state: 'notfound' });
  await run('Nicht angemeldet', { rows: [], login: true }, ['ABBA', 'Waterloo'], { state: 'login', after: async (p) => assert.equal(JSON.parse(await p.evaluate(() => __kd.status())).login, true) });

  // Jede Karte muss ihre eigene Zeile erkennen
  const page = await browser.newPage();
  await page.evaluate(driver).catch(() => {});
  await page.route('**/*', (r) => r.fulfill({ contentType: 'text/html', body: '<p>' }));
  await page.goto('https://play.qobuz.com/');
  await page.evaluate(driver);
  const weak = await page.evaluate((c) => c.filter(([, , artist, title]) => __kd._score(title + '\n' + artist, { artist, title }) < 0.99).map((r) => r.join(' | ')), cards);
  assert.deepEqual(weak, []);
  console.log('ok  alle ' + cards.length + ' Karten erkennen ihre Zeile');
  await browser.close();
})().catch((e) => { console.error(e); process.exit(1); });
