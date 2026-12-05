// Rohdaten prüfen: Geometrie, Zwischenhalte, Tunnel
import M from '../../netz/model.js';
const UA = { 'user-agent': 'netz-im-zug-test/1.0 (github actions)' };
const g = async (u) => (await fetch(u, { headers: UA })).json();
const geo = async (t) => (await g(`https://api.transitous.org/api/v1/geocode?text=${encodeURIComponent(t)}&language=de`)).find((x) => x.type === 'STOP');
const a = await geo('Köln Hbf'), b = await geo('Frankfurt(Main)Hbf');
const p = await g(`https://api.transitous.org/api/v1/plan?fromPlace=${encodeURIComponent(a.id)}&toPlace=${encodeURIComponent(b.id)}&time=2026-12-08T09:00:00Z&numItineraries=3`);
for (const it of p.itineraries) for (const l of it.legs) {
  if (!l.legGeometry) { console.log(l.mode, 'keine Geometrie'); continue; }
  const line = M.decodePolyline(l.legGeometry.points, l.legGeometry.precision ?? 6);
  let len = 0; for (let i = 1; i < line.length; i++) len += M.dist(line[i - 1], line[i]);
  console.log(l.mode, l.displayName, 'prec', l.legGeometry.precision, 'Punkte', line.length, 'km', (len / 1000).toFixed(1), 'Zwischenhalte', (l.intermediateStops || []).length, (l.intermediateStops || []).map((s) => s.name).join(', '));
  console.log('  erste Punkte', JSON.stringify(line.slice(0, 3)), 'Mitte', JSON.stringify(line[Math.floor(line.length / 2)]));
  if (l.mode === 'HIGHSPEED_RAIL' && len > 100000) {
    const c = M.simplify(line, 1500).map((x) => x.join(',')).join(',');
    const coarse = M.simplify(line, 1500).map((x) => x.join(',')).join(',');
    for (const [nm, qq] of [['orte', `[out:json][timeout:25];node[place~"^(city|town)$"](around:15000,${coarse});out body;node[place~"^(village|suburb)$"](around:3500,${coarse});out body;`]]) {
      for (const url of ['https://overpass.kumi.systems/api/interpreter', 'https://overpass.private.coffee/api/interpreter', 'https://overpass-api.de/api/interpreter']) {
        const t0 = Date.now();
        const r = await fetch(url, { method: 'POST', body: 'data=' + encodeURIComponent(qq), headers: { ...UA, 'content-type': 'application/x-www-form-urlencoded' } });
        const tx = await r.text();
        console.log('  ', nm, url, r.status, Date.now() - t0, 'ms', tx.length, 'Bytes', tx.slice(0, 160).replace(/\s+/g, ' '), '...', tx.slice(-200).replace(/\s+/g, ' '));
      }
    }
    const q = `[out:json][timeout:25];way[railway~"^(rail|light_rail|subway|narrow_gauge)$"][tunnel~"^(yes|building_passage|culvert)$"](around:40,${c});out tags geom;`;
    for (const url of ['https://overpass.kumi.systems/api/interpreter', 'https://overpass.private.coffee/api/interpreter']) {
      try {
        const r = await fetch(url, { method: 'POST', body: 'data=' + encodeURIComponent(q), headers: { ...UA, 'content-type': 'application/x-www-form-urlencoded' } });
        const j = await r.json();
        const env = M.prepareEnv(j);
        console.log('  Tunnel-Wege', env.tunnels.length, [...new Set(env.tunnels.map((t) => t.name))].slice(0, 15).join(', '));
        const smp = M.resample(line, 400); let hit = 0;
        const res = M.analyze([{ line, stops: [], train: 'fast' }], env, { provider: 'o2' });
        console.log('  Punkte im Tunnel', res.pts.filter((x) => x.tunnel).length, 'von', res.pts.length);
        break;
      } catch (e) { console.log('  overpass fehler', url, e.message); }
    }
    break;
  }
}
