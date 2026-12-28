// Online-Tisch: verbindet Browser in beliebigen Netzen, ohne eigenen Server.
// Alles läuft verschlüsselt (Schlüssel aus dem Tisch-Code) über freie MQTT-Vermittler. Jede Nachricht geht über
// alle zugleich, Doppelte werden verworfen. Fällt ein Vermittler aus, merkt man davon nichts.
const FUNK = window.FUNK_SERVER || ['wss://broker.hivemq.com:8884/mqtt', 'wss://broker.emqx.io:8084/mqtt', 'wss://mqtt.eclipseprojects.io:443/mqtt', 'wss://test.mosquitto.org:8081/'];

// Das Nötigste von MQTT 3.1.1: anmelden, ein Thema abonnieren, senden, Lebenszeichen
class Vermittler {
  constructor(url, thema, bereit, daten) { Object.assign(this, { url, thema, bereit, daten, aus: false, an: false, warte: 1000 }); this.los(); }
  paket(art, ...teile) {
    const t = teile.map(x => typeof x === 'string' ? (b => [b.length >> 8, b.length & 255, ...b])(new TextEncoder().encode(x)) : x), n = t.reduce((s, x) => s + x.length, 0);
    const kopf = [art]; let r = n; do { const b = r % 128; r = Math.floor(r / 128); kopf.push(r ? b | 128 : b); } while (r);
    const p = new Uint8Array(kopf.length + n); p.set(kopf); let o = kopf.length; for (const x of t) { p.set(x, o); o += x.length; }
    if (this.ws.readyState === 1) this.ws.send(p);
  }
  los() {
    const w = this.ws = new WebSocket(this.url, 'mqtt'); let rest = new Uint8Array(0);
    w.binaryType = 'arraybuffer';
    const frist = setTimeout(() => { if (!this.an) w.close(); }, 9000);
    w.onopen = () => this.paket(0x10, 'MQTT', [4, 2, 0, 40], 'zw' + zufall(9));
    w.onmessage = e => {
      const neu = new Uint8Array(e.data), b = new Uint8Array(rest.length + neu.length); b.set(rest); b.set(neu, rest.length);
      let i = 0;
      while (i + 2 <= b.length) {
        let n = 0, m = 1, j = i + 1, c;
        do { if (j >= b.length) { rest = b.slice(i); return; } c = b[j++]; n += (c & 127) * m; m *= 128; } while (c & 128);
        if (j + n > b.length) break;
        this.lies(b[i] >> 4, b[i], b.subarray(j, j + n)); i = j + n;
      }
      rest = b.slice(i);
    };
    w.onclose = () => { clearTimeout(frist); clearInterval(this.puls); this.an = false; if (!this.aus) { setTimeout(() => { if (!this.aus) this.los(); }, this.warte); this.warte = Math.min(this.warte * 2, 15000); } };
  }
  lies(art, kopf, b) {
    if (art === 2) { if (b[1]) return this.ws.close(); this.paket(0x82, [0, 1], this.thema, [0]); this.puls = setInterval(() => this.paket(0xc0), 20000); }
    if (art === 9) { this.an = true; this.warte = 1000; this.bereit(); }
    if (art === 3) this.daten(b.slice(2 + (b[0] << 8 | b[1]) + (kopf & 6 ? 2 : 0)));
  }
  sende(thema, d) { if (this.an) this.paket(0x30, thema, d); }
  ende() { this.aus = true; this.ws.close(); }
}
const zufall = n => [...crypto.getRandomValues(new Uint8Array(n))].map(b => b.toString(16).padStart(2, '0')).join('');

class Raum {
  static geht = /^https?:$/.test(location.protocol) && !!(window.crypto && crypto.subtle);
  // ohne leicht verwechselbare Zeichen
  static code() { return [...crypto.getRandomValues(new Uint8Array(6))].map(b => 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'[b & 31]).join(''); }
  static saeubere(t) { const c = String(t).toUpperCase().replace(/[^A-Z0-9]/g, ''); return /^[A-HJ-NP-Z2-9]{6}$/.test(c) ? c : ''; }

  // rolle: 'h' Gastgeber, 'g' Mitspieler. hoere(nachricht, absender)
  constructor(code, rolle, hoere, bereit = () => {}) {
    this.ich = zufall(6); this.n = 0; this.gesehen = new Map(); this.v = []; this.rolle = rolle; this.aus = false;
    let offen = false;
    this.fertig = (async () => {
      const h = new Uint8Array(await crypto.subtle.digest('SHA-512', new TextEncoder().encode('zwoelferlei/1/' + code)));
      this.schluessel = await crypto.subtle.importKey('raw', h.slice(0, 32), 'AES-GCM', false, ['encrypt', 'decrypt']);
      this.thema = 'zwoelferlei/' + [...h.slice(32, 48)].map(b => b.toString(16).padStart(2, '0')).join('') + '/';
      if (this.aus) return;
      const mein = this.thema + (rolle === 'h' ? 'h' : 'g');
      this.v = FUNK.map(u => new Vermittler(u, mein, () => { if (!offen) { offen = true; bereit(); } }, d => { this.kette = (this.kette || Promise.resolve()).then(() => this.lies(d, hoere)); }));
    })();
    this.raus = this.fertig;
  }
  async lies(d, hoere) {
    let p;
    try { p = JSON.parse(new TextDecoder().decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: d.slice(0, 12) }, this.schluessel, d.slice(12)))); } catch { return; }
    if (this.aus || !(p.n > (this.gesehen.get(p.von) || 0))) return;
    this.gesehen.set(p.von, p.n);
    if (this.rolle === 'g' && p.an !== this.ich) return;
    try { hoere(p.m, p.von); } catch (e) { setTimeout(() => { throw e; }); }
  }
  sende(m, an) {
    const t = new TextEncoder().encode(JSON.stringify({ von: this.ich, an, n: ++this.n, m }));
    this.raus = this.raus.then(async () => {
      const iv = crypto.getRandomValues(new Uint8Array(12)), c = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, this.schluessel, t)), d = new Uint8Array(12 + c.length);
      d.set(iv); d.set(c, 12);
      for (const v of this.v) v.sende(this.thema + (this.rolle === 'h' ? 'g' : 'h'), d);
    });
  }
  ende() { this.raus = this.raus.then(() => { this.aus = true; this.v.forEach(v => v.ende()); }); }
}

// Sieht für den Mitspieler aus wie ein WebSocket zum Gastgeber.
class RaumLeitung {
  constructor(code) {
    this.readyState = 0;
    this.raum = new Raum(code, 'g', m => { if (this.readyState === 1) this.onmessage({ data: JSON.stringify(m) }); }, () => { if (this.readyState === 0) { this.readyState = 1; this.onopen(); } });
  }
  send(t) { this.raum.sende(JSON.parse(t)); }
  close() { if (this.readyState < 3) { this.readyState = 3; this.raum.ende(); } }
}
