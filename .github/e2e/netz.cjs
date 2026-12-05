// Netz im Zug: echter Browser, echte Daten (Transitous + OpenStreetMap)
const { chromium } = require('playwright-core');
(async () => {
  const b = await chromium.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox'] });
  const ctx = await b.newContext({ viewport: { width: 390, height: 844 }, locale: 'de-DE', timezoneId: 'Europe/Berlin' });
  const page = await ctx.newPage();
  page.on('pageerror', (e) => console.log('PAGEERROR', e.message));
  page.on('response', (r) => /transitous|overpass/.test(r.url()) && console.log('API', r.status(), r.url().slice(0, 110)));
  await page.goto('http://localhost:8080/netz/');
  const txt = async (sel) => (await page.textContent(sel)).replace(/\s+/g, ' ').trim();
  let fail = false;
  for (const [from, to, prov] of [['Köln Hbf', 'Frankfurt(Main)Hbf', 'O2 (Telefónica)'], ['München Hbf', 'Garmisch-Partenkirchen', 'Telekom']]) {
    await page.fill('#from', from); await page.waitForSelector('#from-suggest li[data-i]', { timeout: 20000 }); await page.click('#from-suggest li[data-i]');
    await page.fill('#to', to); await page.waitForSelector('#to-suggest li[data-i]', { timeout: 20000 }); await page.click('#to-suggest li[data-i]');
    await page.selectOption('#provider', { label: prov });
    await page.click('#go');
    try {
      await page.waitForSelector('#out .hero', { timeout: 240000 });
      console.log(`\n=== ${from} → ${to} (${prov}) ===`);
      console.log('STATUS:', await txt('#status'));
      console.log('VERBINDUNGEN:', (await txt('#journeys')).slice(0, 400));
      console.log('ERGEBNIS:', (await txt('#out')).slice(0, 3500));
    } catch (e) { fail = true; console.log('FEHLT', from, to, await txt('#status')); }
    await page.screenshot({ path: `netz-${from.split(' ')[0]}.png`, fullPage: true });
  }
  await b.close();
  if (fail) process.exit(1);
})().catch((e) => { console.log('FEHLER', e); process.exit(1); });
