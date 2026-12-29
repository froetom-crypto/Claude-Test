// Der Tisch läuft nur auf dem Gerät, das das Spiel geöffnet hat. Er kennt alle Karten,
// prüft jeden Zug und schickt jedem Mitspieler nur dessen Sicht.
class Tisch {
  // sende(verbindung, nachricht) stellt zu; geaendert() meldet jede Änderung am Spiel
  constructor(sende, geaendert, alt) {
    this.sende = sende; this.geaendert = geaendert; this.wer = new Map(); this.uhr = 0; this.pause = 850;
    this.nr = Date.now(); // Nummer des Spielstands: Wem beim Lebenszeichen eine andere bekannt ist, dem ging etwas verloren
    this.s = alt || Regeln.neu();
    this.s.spieler.forEach(p => { p.da = !!p.bot; });
  }
  empfange(v, m) {
    if (!m || typeof m !== 'object') return;
    if (m.t === 'p') { const j = this.platz(v); return j < 0 ? this.sende(v, { t: 'wer' }) : m.nr === this.nr ? this.sende(v, { t: 'p' }) : this.stand(v, j); }
    if (m.t === 'hallo') return this.hallo(v, m);
    const i = this.platz(v);
    if (i < 0) return this.sende(v, { t: 'wer' }); // Gastgeber war kurz weg: neu vorstellen
    if (m.t === 'smile') { if (Number.isInteger(m.e) && m.e >= 0 && m.e < 8) for (const w of this.wer.keys()) this.sende(w, { t: 'smile', wer: i, e: m.e }); return; }
    if (m.t === 'zug' && Regeln.zug(this.s, i, m.a)) this.alle();
    else this.stand(v, i);
    if (m.t === 'tschuess') { if (this.s.phase === 'warten') this.entferne(i); else this.getrennt(v); }
  }
  stand(v, i) { this.sende(v, { t: 'stand', nr: this.nr, s: Regeln.sicht(this.s, i) }); }
  platz(v) { return this.s.spieler.findIndex(p => !p.bot && p.id === this.wer.get(v)); }
  hallo(v, m) {
    const sp = this.s.spieler, id = String(m.id || '').slice(0, 40);
    if (!id) return;
    let p = sp.find(q => !q.bot && q.id === id);
    const frei = sp[m.platz];
    // Wer mit anderem Browser zurückkommt, darf einen verlassenen Platz übernehmen.
    if (!p && frei && !frei.bot && !frei.da) { p = frei; p.id = id; }
    if (!p) {
      if (this.s.phase !== 'warten' || sp.length >= 8)
        return this.sende(v, { t: 'voll', grund: this.s.phase === 'warten' ? 'voll' : 'laeuft', frei: sp.map((q, i) => ({ i, name: q.name, da: q.da })).filter(q => !q.da) });
      let name = String(m.name || '').replace(/\s+/g, ' ').trim().slice(0, 14) || 'Gast', n = 2;
      const roh = name; while (sp.some(q => q.name === name)) name = roh + ' ' + n++;
      p = { id, name }; sp.push(p);
    }
    this.wer.set(v, p.id); p.da = true;
    this.alle();
  }
  getrennt(v) {
    const id = this.wer.get(v); this.wer.delete(v);
    if ([...this.wer.values()].includes(id)) return;
    const p = this.s.spieler.find(q => q.id === id);
    if (p) { p.da = false; this.alle(); }
  }
  entferne(i) {
    if (this.s.phase !== 'warten') return;
    const [p] = this.s.spieler.splice(i, 1);
    for (const [v, id] of [...this.wer]) if (p && id === p.id) { this.wer.delete(v); this.sende(v, { t: 'raus' }); }
    this.alle();
  }
  computerDazu(t) {
    const sp = this.s.spieler, da = x => sp.some(p => p.bot && Gegner.wer(p.bot) === x), g = Gegner.wer(t) || Gegner.liste.find(x => !da(x));
    if (this.s.phase !== 'warten' || sp.length >= 8 || !g || da(g)) return;
    sp.push({ id: 'bot-' + g.id, name: sp.some(p => p.name === g.name) ? g.name + ' (PC)' : g.name, bot: `${g.id}:${Gegner.grad(Gegner.wer(t) ? t : g.id)}`, da: true }); this.alle();
  }
  staerke(i, n) { const p = this.s.spieler[i]; if (this.s.phase === 'warten' && p && p.bot && Gegner.liste[n]) { p.bot = `${Gegner.wer(p.bot).id}:${n}`; this.alle(); } }
  start() { if (['warten', 'spielende'].includes(this.s.phase) && this.s.spieler.length > 1) { Regeln.neuesSpiel(this.s); this.alle(); } }
  weiter() { if (this.s.phase === 'rundenende') { Regeln.neueRunde(this.s); this.alle(); } }
  lobby() { if (this.s.phase === 'spielende') { this.s.phase = 'warten'; this.s.spieler = this.s.spieler.filter(p => p.da); this.alle(); } }
  // Der Computer macht einen Schritt für jemanden, dessen Handy weg ist.
  vertrete(i) {
    const p = this.s.spieler[i];
    if (p && !p.da && this.muss(i) && Regeln.zug(this.s, i, Gegner.zug(this.s, i))) {
      this.alle();
      if (this.muss(i)) setTimeout(() => this.vertrete(i), this.pause);
    }
  }
  muss(i) {
    const s = this.s;
    return s.phase === 'aufdecken' ? s.spieler[i].karten.filter(c => c.auf).length < 2 : s.dran === i && ['ziehen', 'legen', 'umdrehen'].includes(s.phase);
  }
  alle() {
    this.nr++;
    for (const v of this.wer.keys()) { const i = this.platz(v); if (i >= 0) this.stand(v, i); }
    this.geaendert(this.s);
    clearTimeout(this.uhr);
    const b = this.s.spieler.findIndex((p, i) => p.bot && this.muss(i));
    if (b >= 0) this.uhr = setTimeout(() => { if (Regeln.zug(this.s, b, Gegner.zug(this.s, b, this.s.spieler[b].bot))) this.alle(); }, this.s.phase === 'aufdecken' ? 250 : this.pause);
  }
  ende() { clearTimeout(this.uhr); }
}
if (typeof module !== 'undefined') module.exports = Tisch;
