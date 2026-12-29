// Online-Partie mit drei getrennten Browsern. node test/online.cjs [Bilder-Ordner]
// FUNK=ws://localhost:1884 nimmt einen eigenen Vermittler, sonst laufen die echten.
const { chromium, devices } = require('playwright'), A = require('assert'), fs = require('fs'), os = require('os'), path = require('path'), http = require('http');
const W = path.join(__dirname, '..'), out = process.argv[2] || fs.mkdtempSync(os.tmpdir() + '/zo-'), pause = ms => new Promise(r => setTimeout(r, ms));
fs.mkdirSync(out, { recursive: true });
(async () => {
  http.createServer((q, r) => fs.readFile(path.join(W, q.url === '/' ? 'index.html' : q.url.split(/[?#]/)[0]), (e, d) => { r.writeHead(e ? 404 : 200, { 'content-type': { '.css': 'text/css', '.js': 'text/javascript', '.woff2': 'font/woff2' }[path.extname(q.url)] || 'text/html' }); r.end(d); })).listen(8498);
  const br = await chromium.launch(), fehler = [], U = 'http://localhost:8498/';
  const handy = async n => { const p = await (await br.newContext(devices['Pixel 7'])).newPage(); p.setDefaultTimeout(30000); p.on('pageerror', e => fehler.push(n + ': ' + e.stack)); if (process.env.FUNK) await p.addInitScript(f => { window.FUNK_SERVER = f.split(','); }, process.env.FUNK); return p; };
  const [host, mia, jonas] = [await handy('host'), await handy('mia'), await handy('jonas')];
  await host.goto(U); await pause(800); await host.screenshot({ path: out + '/o1-start.png' });
  await host.fill('#name', 'Tom'); await host.click('[data-a=neu]'); const code = await host.textContent('.code');
  if (!process.env.FUNK) { await pause(9000); const an = await host.evaluate(() => raum.v.map(v => v.url + (v.an ? ' da' : ' FEHLT'))); console.log(an.join('\n')); A(an.filter(x => x.endsWith('da')).length >= 2, 'zu wenige Vermittler'); }
  // Mia kommt über den Link, Jonas tippt den Code klein geschrieben ein
  await mia.goto(U + '#' + code); await mia.fill('#name', 'Mia'); await mia.click('[data-a=beitreten]');
  await jonas.goto(U); await jonas.fill('#name', 'Jonas'); await jonas.fill('#code', code.toLowerCase()); await jonas.click('[data-a=mitcode]');
  await host.waitForFunction(() => S.spieler.length === 3, null, { timeout: 30000 }); await pause(500);
  await host.screenshot({ path: out + '/o2-tisch.png' }); await mia.screenshot({ path: out + '/o3-mia.png' });
  await host.click('[data-a=start]'); const alle = [host, mia, jonas]; let zuege = 0, weg = false; const t0 = Date.now(); let summe = 0;
  for (const p of alle) await p.waitForSelector('.meins');
  while (true) {
    if (['rundenende', 'spielende'].includes(await host.evaluate(() => S.phase))) break;
    A(Date.now() - t0 < 240000, 'zu langsam'); let tat = false;
    for (const p of alle) {
      const n = await p.evaluate(() => { const g = [...document.querySelectorAll('.geht')]; if (!g.length) return -1; const f = g.filter(b => b.dataset.a === 'feld'); const n = S.zuletzt ? S.zuletzt.n : 0; (f.find(b => b.classList.contains('zu')) || f[0] || g[0]).click(); return n; });
      if (n < 0) continue; tat = true; zuege++; const t = Date.now();
      await p.waitForFunction(v => S.zuletzt && S.zuletzt.n > v, n, { timeout: 15000 }); summe += Date.now() - t;
      if (zuege === 14 && !weg) { weg = true; await mia.goto('about:blank'); await host.waitForFunction(() => !S.spieler.find(q => q.name === 'Mia').da, null, { timeout: 25000 }); await mia.goto(U + '#' + code); await host.waitForFunction(() => S.spieler.find(q => q.name === 'Mia').da, null, { timeout: 25000 }); await mia.waitForSelector('.meins');
        await host.reload(); await host.click('[data-a=fort]'); await host.waitForFunction(() => S && S.spieler.every(q => q.da), null, { timeout: 30000 }); console.log('Mia und Gastgeber waren weg und sind zurück'); await pause(500);
        // Ab jetzt gehen einzelne Spielstände unterwegs verloren. Das Spiel darf trotzdem nie hängen bleiben.
        await host.evaluate(() => { const alt = raum.sende; let n = 0; window.verloren = 0; raum.sende = function (m, ...r) { if (m.t === 'stand' && [9, 10, 31, 52, 53].includes(++n)) { verloren++; return; } return alt.call(this, m, ...r); }; }); }
    }
    if (!tat) await pause(40);
  }
  console.log('Verlorene Spielstände, nachgeliefert:', await host.evaluate(() => verloren)); A.equal(await host.evaluate(() => verloren), 5);
  await pause(5000); const bild = p => p.evaluate(() => JSON.stringify([S.spieler, S.runde, S.phase])); const a = await bild(host);
  A.equal(await bild(mia), a); A.equal(await bild(jonas), a); await jonas.screenshot({ path: out + '/o4-punkte.png' });
  // Neues Spiel, dann schläft das Handy des Gastgebers ein: Ein Mitspieler führt weiter, der Gastgeber kommt als Mitspieler zurück
  // Auch zwei Sicherungskopien gehen verloren, sonst spränge das Spiel bei der Übernahme auf den alten Stand zurück
  await host.evaluate(() => { const alt = raum.sende; let n = 2; raum.sende = function (m, ...r) { if (m.t === 'kopie' && n-- > 0) return; return alt.call(this, m, ...r); }; });
  await host.evaluate(() => { blatt.close(); S.phase === 'spielende' ? tisch.start() : tisch.weiter(); });
  for (const p of [mia, jonas]) await p.waitForFunction(() => S.phase === 'aufdecken');
  await jonas.click('.wurf'); await mia.waitForSelector('.smile'); await pause(500); await mia.screenshot({ path: out + '/o5-smile.png' });
  await pause(process.env.FUNK ? 22000 : 26000); A.equal(await mia.evaluate(() => !!tisch), false, 'Übernahme trotz lebendem Gastgeber');
  const vorher = await bild(mia), t1 = Date.now(); await host.goto('about:blank');
  const neu = await Promise.race([mia, jonas].map(p => p.waitForFunction(() => !!tisch, null, { timeout: 60000 }).then(() => p))), rest = neu === mia ? jonas : mia;
  console.log(`Übernahme nach ${Math.round((Date.now() - t1) / 1000)} s`); await neu.screenshot({ path: out + '/o6-uebernahme.png' });
  await rest.waitForFunction(() => S.spieler.filter(q => q.da).length === 2); A.deepEqual(JSON.parse(await bild(rest))[0].map(p => p.karten), JSON.parse(vorher)[0].map(p => p.karten));
  await rest.click('.meins .geht'); await neu.waitForFunction(() => S.spieler.some(p => p.karten.some(k => k !== '?')));
  await host.goto(U); await host.click('[data-a=fort]'); await host.waitForFunction(() => !tisch && S && S.spieler.every(q => q.da)); console.log('Alter Gastgeber spielt als Mitspieler weiter');
  // Der neue Gastgeber verlässt das Spiel absichtlich: sofortige Übergabe
  await neu.evaluate(() => heim()); const t2 = Date.now(); await Promise.race([host, rest].map(p => p.waitForFunction(() => !!tisch))); console.log(`Übergabe beim Verlassen nach ${Date.now() - t2} ms`);
  console.log(`ok: eine Runde, ${zuege} Züge, im Schnitt ${Math.round(summe / zuege)} ms je Zug, alle drei zeigen denselben Stand`); console.log('Fehler:', fehler); A.equal(fehler.length, 0);
  process.exit(0);
})().catch(e => { console.error(e); process.exit(1); });
