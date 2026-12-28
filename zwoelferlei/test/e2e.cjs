// Ganze Partie: eine Gastgeber-Seite und zwei Mitspieler in echten Browsern am echten Server der App.
// node test/e2e.cjs [Ordner für Bildschirmfotos]   (braucht JDK 17+ und Playwright)
const { chromium, devices } = require('playwright'), { spawn, execFileSync } = require('child_process'), A = require('assert'), fs = require('fs'), os = require('os'), path = require('path'), http = require('http');
const W = path.join(__dirname, '..'), out = process.argv[2] || fs.mkdtempSync(os.tmpdir() + '/zw-'), kl = fs.mkdtempSync(os.tmpdir() + '/kl-');
const pause = ms => new Promise(r => setTimeout(r, ms));
(async () => {
  execFileSync('javac', ['-d', kl, path.join(__dirname, 'Probe.java'), path.join(W, 'android/src/de/zwoelferlei/Netz.java')], { stdio: 'pipe' });
  const java = (art, cb) => { const p = spawn('java', ['-cp', kl, 'de.zwoelferlei.Probe', art, W], { stdio: ['pipe', 'pipe', 'ignore'] }); let b = ''; p.stdout.setEncoding('utf8'); p.stdout.on('data', d => { b += d; const z = b.split('\n'); b = z.pop(); z.forEach(x => cb(...x.split('\t'))); }); return p; };
  const datei = http.createServer((q, r) => { const f = path.join(W, q.url === '/' ? 'index.html' : q.url.split(/[?#]/)[0]); fs.readFile(f, (e, d) => { r.writeHead(e ? 404 : 200, { 'content-type': { '.css': 'text/css', '.js': 'text/javascript', '.woff2': 'font/woff2' }[path.extname(f)] || 'text/html' }); r.end(d); }); }).listen(8499);
  const br = await chromium.launch(), fehler = [];
  const handy = async (n, opt = {}) => { const c = await br.newContext({ ...devices['Pixel 7'], ...opt }); const p = await c.newPage(); p.on('pageerror', e => fehler.push(n + ': ' + e.stack)); p.on('console', m => { if (m.type() === 'error' && !/favicon|WebSocket/.test(m.text())) fehler.push(n + ': ' + m.text()); }); return p; };
  const gast = await handy('gast'); let host, adressen = '[]', gefunden;
  const sucher = java('suchen', (art, id, t) => { if (art === 'gefunden') { gefunden = [id, t]; } });
  let kette = Promise.resolve(); let bereit; const da = new Promise(r => bereit = r);
  const srv = java('oeffnen', (art, id, t) => { if (art === 'port') { adressen = JSON.stringify(id.replace(/[[\]]/g, '').split(', ').filter(Boolean)); return bereit(); } kette = kette.then(() => host.evaluate(([a, i, x]) => vomGeraet(a, i, x), [art, id, t])).catch(() => {}); });
  await da; console.log('Adressen', adressen);
  host = await handy('host');
  await host.exposeFunction('_s', (i, t) => srv.stdin.write(`senden\t${i}\t${t}\n`)); await host.exposeFunction('_i', t => srv.stdin.write(`info\t\t${t}\n`));
  await host.addInitScript(a => { window.Geraet = { suchen() {}, oeffnen: () => 8412, info: t => _i(t), senden: (i, t) => _s(i, t), adressen: () => a }; }, adressen);
  await host.goto('http://localhost:8499/'); await pause(900); await host.screenshot({ path: out + '/1-start.png' });
  await host.fill('#name', 'Tom'); await host.click('[data-a=neu]');
  await gast.goto('http://127.0.0.1:8412/'); await gast.fill('#name', 'Mia <b>'); await gast.click('[data-a=beitreten]');
  const g2 = await handy('g2', { viewport: { width: 360, height: 640 } }); await g2.goto('http://127.0.0.1:8412/#id=abc&name=Jonas'); 
  await host.waitForFunction(() => S && S.spieler.length === 3); await pause(1500);
  console.log('Rundruf empfangen:', gefunden); if (JSON.parse(adressen).length) A(gefunden && JSON.parse(gefunden[1]).name === 'Tom');
  await host.screenshot({ path: out + '/2-aufstellung.png' }); await gast.screenshot({ path: out + '/2b-gast.png' });
  await host.evaluate(() => { tisch.pause = 30; }); await host.click('[data-a=start]');
  await gast.waitForSelector('.meins'); await pause(1200); await gast.screenshot({ path: out + '/3-gegeben.png' });
  const alle = [host, gast, g2]; let fotos = 0, unterbrochen = false, zuege = 0;
  // Jede Seite spielt über echte Klicks, der Reihe nach mit dem, was sie sieht
  for (let n = 0; n < 6000; n++) {
    const ph = await host.evaluate(() => S.phase);
    if (ph === 'spielende') break;
    if (ph === 'rundenende') { await host.waitForSelector('dialog[open] [data-a=weiter]'); if (fotos++ === 0) { await pause(1000); await host.screenshot({ path: out + '/5-punkte.png' }); await gast.screenshot({ path: out + '/5b-punkte-gast.png' }); } await host.click('dialog [data-a=weiter]'); await gast.waitForFunction(() => S.phase === 'aufdecken'); await g2.waitForFunction(() => S.phase === 'aufdecken'); continue; }
    let tat = false;
    for (const p of alle) {
      const w = await p.evaluate(() => { const g = [...document.querySelectorAll('.geht')]; if (!g.length) return null; const f = g.filter(b => b.dataset.a === 'feld'); const zu = f.filter(b => b.classList.contains('zu')); let b;
        if (S.phase === 'ziehen') b = g.find(x => x.dataset.a === (S.ablage <= 3 ? 'ablage' : 'stapel')); else if (S.phase === 'legen' && S.hand.v > 6 && S.hand.von === 'stapel') b = g.find(x => x.dataset.a === 'ablage'); else b = zu[0] || f.sort((x, y) => S.spieler[S.ich].karten[y.dataset.i] - S.spieler[S.ich].karten[x.dataset.i])[0];
        const vor = JSON.stringify(S); b.click(); return vor; });
      if (!w) continue; tat = true; zuege++;
      await p.waitForFunction(v => JSON.stringify(S) !== v, w, { timeout: 5000 });
      if (zuege === 12 || zuege === 25) { await pause(150); await p.screenshot({ path: `${out}/4-zug${zuege}-fliegt.png` }); await pause(1200); for (const [i, q] of alle.entries()) await q.screenshot({ path: `${out}/4-zug${zuege}-${i}.png` }); }
      if (zuege === 30 && !unterbrochen) { unterbrochen = true; await gast.goto('about:blank'); await host.waitForFunction(() => !S.spieler[1].da); await pause(300); await host.screenshot({ path: out + '/6-weg.png' }); await gast.goto('http://127.0.0.1:8412/'); await host.waitForFunction(() => S.spieler[1].da); await gast.waitForSelector('.meins'); }
    }
    if (!tat) await pause(20);
  }
  A.equal(await host.evaluate(() => S.phase), 'spielende'); await pause(3300);
  for (const [i, p] of alle.entries()) { A.equal(await p.evaluate(() => S.phase), 'spielende'); await p.screenshot({ path: `${out}/7-ende-${i}.png` }); }
  // Ein Neuer kommt mitten im Spiel nicht hinein, wird aber freundlich empfangen
  await host.click('[data-a=nochmal]'); const g3 = await handy('g3'); await g3.goto('http://127.0.0.1:8412/#id=neu&name=Lea'); await g3.waitForSelector('text=läuft schon');
  // Gastgeber lädt neu und setzt fort: alle sind von allein wieder da
  await host.reload(); await host.click('[data-a=fort]'); await host.waitForFunction(() => S && S.phase === 'aufdecken');
  await host.waitForFunction(() => S.spieler.every(p => p.da), null, { timeout: 15000 });
  // Acht Spieler, kleines Handy, und quer
  const solo = await handy('solo', { viewport: { width: 360, height: 640 } }); await solo.goto('http://localhost:8499/'); await solo.fill('#name', 'Tom'); await solo.click('[data-a=solo]'); for (let i = 0; i < 5; i++) await solo.click('[data-a=bot]');
  await solo.click('[data-a=start]'); await pause(1200); for (let i = 0; i < 2; i++) await solo.click('.meins .geht'); await pause(6000); await solo.screenshot({ path: out + '/8-acht.png' });
  await solo.setViewportSize({ width: 844, height: 390 }); await pause(300); await solo.screenshot({ path: out + '/9-quer.png' });
  for (const p of [host, gast, g2, solo]) A(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth), 'seitlicher Überlauf');
  console.log(`ok: ${zuege} Züge, Bilder in ${out}`); console.log('Fehler:', fehler); A.equal(fehler.length, 0);
  await br.close(); srv.kill(); sucher.kill(); datei.close(); process.exit(0);
})().catch(e => { console.error(e); process.exit(1); });
