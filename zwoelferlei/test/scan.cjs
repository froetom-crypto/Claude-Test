// QR-Scanner mit nachgestellter Kamera: ein Video, das den Code zeigt. node test/scan.cjs [Bilder-Ordner]
const { chromium, devices } = require('playwright'), A = require('assert'), fs = require('fs'), os = require('os'), path = require('path'), http = require('http');
const W = path.join(__dirname, '..'), out = process.argv[2] || fs.mkdtempSync(os.tmpdir() + '/zs-'); fs.mkdirSync(out, { recursive: true });
// Kamera, die den Code leicht schräg vor hellem Tisch zeigt
const kamera = t => {
  navigator.mediaDevices.getUserMedia = async () => {
    const c = document.createElement('canvas'), x = c.getContext('2d'), q = qrcode(0, 'M'); c.width = 1280; c.height = 720; q.addData(t); q.make(); const n = q.getModuleCount(), m = 9;
    const mal = () => { x.setTransform(1, 0, 0, 1, 0, 0); x.fillStyle = '#c9b79a'; x.fillRect(0, 0, 1280, 720); x.translate(640, 360); x.rotate(.12); x.fillStyle = '#fff'; x.fillRect(-n * m / 2 - 36, -n * m / 2 - 36, n * m + 72, n * m + 72); x.fillStyle = '#222'; for (let r = 0; r < n; r++) for (let k = 0; k < n; k++) if (q.isDark(r, k)) x.fillRect(k * m - n * m / 2, r * m - n * m / 2, m + .5, m + .5); };
    mal(); setInterval(mal, 100); return c.captureStream(10);
  };
};
(async () => {
  http.createServer((q, r) => fs.readFile(path.join(W, q.url === '/' ? 'index.html' : q.url.split(/[?#]/)[0]), (e, d) => { r.writeHead(e ? 404 : 200, { 'content-type': { '.css': 'text/css', '.js': 'text/javascript', '.woff2': 'font/woff2' }[path.extname(q.url)] || 'text/html' }); r.end(d); })).listen(8497);
  const fall = async (text, tu, extra = () => {}) => {
    const b = await chromium.launch(), c = await b.newContext(devices['Pixel 7']), p = await c.newPage(), fehler = [];
    p.setDefaultTimeout(12000); p.on('pageerror', e => fehler.push(e.stack)); await p.addInitScript(() => { window.FUNK_SERVER = []; }); await p.addInitScript(kamera, text); await p.addInitScript(extra);
    await p.goto('http://localhost:8497/'); await tu(p); A.deepEqual(fehler, []); await b.close();
  };
  const L = 'http://localhost:8497/#K7MPX2', S = 'https://froetom-crypto.github.io/Claude-Test/zwoelferlei/#K7MPX2';
  await Promise.all([
    fall(L, async p => { await p.fill('#name', 'Mia'); await p.click('[data-a=scan]'); await p.waitForSelector('text=Verbinde mit dem Gastgeber'); A.equal(await p.evaluate(() => code + will + Scanner.strom), 'K7MPX2truenull'); }),
    fall(S, async p => { await p.click('[data-a=scan]'); await p.waitForSelector('text=Mitspielen an Tisch K7MPX2'); }),
    fall('https://example.com/', async p => { await p.click('[data-a=scan]'); await p.waitForSelector('text=kein Tisch von Zwölferlei'); await p.screenshot({ path: out + '/s1-scanner.png' }); await p.click('[data-a=blattzu]'); await p.waitForFunction(() => !Scanner.strom); }),
    fall(L, async p => { await p.click('[data-a=scan]'); await p.waitForSelector('text=nicht freigegeben'); }, () => { navigator.mediaDevices.getUserMedia = () => Promise.reject(new DOMException('', 'NotAllowedError')); }),
    // Browser mit eingebautem Leser (Android), hier nachgestellt
    fall(L, async p => { await p.click('[data-a=scan]'); await p.waitForSelector('text=an Tisch K7MPX2'); A.equal(await p.evaluate(() => !!window.jsQR), false); }, () => { window.BarcodeDetector = class { static async getSupportedFormats() { return ['qr_code']; } async detect() { return [{ rawValue: 'http://localhost:8497/#K7MPX2' }]; } }; }),
    fall(L, async p => { const r = await p.evaluate(() => ['http://192.168.1.5:8412', 'http://172.20.10.1:8412/', 'http://8.8.8.8:80', 'javascript:alert(1)', 'https://böse.de/#K7MPX2', 'k7m px2', 'http://192.168.1.5.evil.com:80/'].map(t => Scanner.lies(t))); A.deepEqual(r, [{ adresse: '192.168.1.5:8412' }, { adresse: '172.20.10.1:8412' }, null, null, null, { code: 'K7MPX2' }, null]); }),
  ]);
  console.log('ok: Scanner (Link, Webseite, fremder Code, keine Freigabe, eingebauter Leser, Prüfung)'); process.exit(0);
})().catch(e => { console.error(e); process.exit(1); });
