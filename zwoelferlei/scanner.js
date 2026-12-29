// QR-Code-Scanner im Spiel. Nimmt den eingebauten Leser des Browsers, sonst (z. B. iPhone) jsQR, das erst dann geladen wird.
const SEITE = 'https://froetom-crypto.github.io/Claude-Test/zwoelferlei/';
const Scanner = {
  geht: !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia), lauf: 0, strom: null,

  // Was steckt im Code? {code} für einen Online-Tisch, {adresse} für einen Tisch im WLAN, sonst null
  lies(t) {
    let u; try { u = new URL(t); } catch { const c = Raum.saeubere(t); return c ? { code: c } : null; }
    if (u.protocol === 'http:' && /^(10|172\.(1[6-9]|2\d|3[01])|192\.168)\.[\d.]+$/.test(u.hostname) && u.port) return { adresse: u.host };
    if (u.href.startsWith(SEITE) || u.origin + u.pathname === location.origin + location.pathname) { const c = Raum.saeubere(u.hash.slice(1)); if (c) return { code: c }; }
    return null;
  },
  async leser() {
    try { if (window.BarcodeDetector && (await Promise.race([BarcodeDetector.getSupportedFormats(), new Promise(r => setTimeout(r, 1500, []))])).includes('qr_code')) { const d = new BarcodeDetector({ formats: ['qr_code'] }); return async v => (await d.detect(v)).map(x => x.rawValue)[0]; } } catch { /* dann eben jsQR */ }
    if (!window.jsQR) await new Promise((ja, nein) => { const s = document.createElement('script'); s.src = 'jsqr.js'; s.onload = ja; s.onerror = nein; document.head.append(s); });
    const c = document.createElement('canvas'), x = c.getContext('2d', { willReadFrequently: true });
    return async v => {
      // nur die Bildmitte, verkleinert: schnell genug auch auf älteren Handys
      const q = Math.min(v.videoWidth, v.videoHeight), n = Math.min(q, 520); c.width = c.height = n;
      x.drawImage(v, (v.videoWidth - q) / 2, (v.videoHeight - q) / 2, q, q, 0, 0, n, n);
      const r = jsQR(x.getImageData(0, 0, n, n).data, n, n, { inversionAttempts: 'dontInvert' }); return r && r.data;
    };
  },
  async start(video, sag, fund) {
    const ich = ++this.lauf, noch = () => ich === this.lauf;
    let strom;
    try { strom = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment', width: { ideal: 1280 }, height: { ideal: 720 } }, audio: false }); }
    catch (e) {
      if (noch()) sag(e.name === 'NotAllowedError' ? 'Die Kamera ist nicht freigegeben. Erlaube sie in den Einstellungen für diese Seite oder App, oder gib den Tisch-Code von Hand ein.' : e.name === 'NotFoundError' ? 'Dieses Gerät hat keine Kamera.' : 'Die Kamera lässt sich gerade nicht öffnen. Vielleicht nutzt sie eine andere App.', true);
      return;
    }
    if (!noch()) return strom.getTracks().forEach(t => t.stop());
    this.strom = strom; video.srcObject = strom;
    try { await video.play(); const lies = await this.leser(); let letzter = '';
      while (noch()) {
        let t = ''; if (video.readyState >= 2) try { t = await lies(video); } catch { /* nächstes Bild */ }
        if (!noch()) return;
        if (t) { const f = this.lies(t); if (f) { this.stopp(); return fund(f); } if (t !== letzter) { letzter = t; sag('Das ist kein Tisch von Zwölferlei. Halte die Kamera auf den Code beim Gastgeber.'); } }
        await new Promise(r => setTimeout(r, 120));
      }
    } catch { if (noch()) { this.stopp(); sag('Der Scanner ließ sich nicht starten. Gib den Tisch-Code von Hand ein.', true); } }
  },
  stopp() { this.lauf++; if (this.strom) this.strom.getTracks().forEach(t => t.stop()); this.strom = null; },
};
