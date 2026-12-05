// Baut aus einem OpenStreetMap-Auszug (osmium export, GeoJSON-Sequenz) kleine Kacheln für „Netz im Zug“:
// je 1°×1° eine Datei mit Orten (Stadt, Kleinstadt, Ortsteil, Dorf) und Eisenbahntunneln.
// Aufruf: node build.mjs <eingabe.geojsonseq> <zielordner>
import fs from 'node:fs';
import readline from 'node:readline';
import path from 'node:path';

const [, , input, outDir] = process.argv;
const KIND = { city: 0, town: 1, suburb: 2, village: 3 };
const RAIL = new Set(['rail', 'light_rail', 'subway', 'narrow_gauge']);
const TUN = new Set(['yes']);
const tiles = new Map();
const tile = (k) => { if (!tiles.has(k)) tiles.set(k, { p: [], t: [] }); return tiles.get(k); };
const key = (lat, lon) => `${Math.floor(lat)}_${Math.floor(lon)}`;
const r5 = (x) => Math.round(x * 1e5) / 1e5;

// Douglas-Peucker in Metern (lokal eben)
function simplify(pts, tol) {
  if (pts.length < 3) return pts;
  const kx = 111320 * Math.cos((pts[0][0] * Math.PI) / 180), ky = 110540;
  const keep = new Uint8Array(pts.length); keep[0] = keep[pts.length - 1] = 1;
  const st = [[0, pts.length - 1]];
  while (st.length) {
    const [a, b] = st.pop();
    let md = 0, mi = -1;
    const ax = pts[a][1] * kx, ay = pts[a][0] * ky, bx = pts[b][1] * kx, by = pts[b][0] * ky;
    const dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
    for (let i = a + 1; i < b; i++) {
      const px = pts[i][1] * kx, py = pts[i][0] * ky;
      let t = l2 ? ((px - ax) * dx + (py - ay) * dy) / l2 : 0; t = Math.max(0, Math.min(1, t));
      const d = Math.hypot(px - ax - t * dx, py - ay - t * dy);
      if (d > md) { md = d; mi = i; }
    }
    if (md > tol) { keep[mi] = 1; st.push([a, mi], [mi, b]); }
  }
  return pts.filter((_, i) => keep[i]);
}

let nP = 0, nT = 0, tid = 0;
const rl = readline.createInterface({ input: fs.createReadStream(input), crlfDelay: Infinity });
for await (let line of rl) {
  line = line.replace(/^\x1e/, '').trim();
  if (!line) continue;
  let f; try { f = JSON.parse(line); } catch { continue; }
  const pr = f.properties || {}, g = f.geometry;
  if (!g) continue;
  if (g.type === 'Point' && pr.place in KIND) {
    const [lon, lat] = g.coordinates;
    const pop = +String(pr.population || '').replace(/\D/g, '') || 0;
    const row = [r5(lat), r5(lon), KIND[pr.place], pr.name || ''];
    if (pop && pr.place !== 'village') row.push(pop);
    tile(key(lat, lon)).p.push(row); nP++;
  } else if (g.type === 'LineString' && RAIL.has(pr.railway) && TUN.has(pr.tunnel)) {
    const pts = simplify(g.coordinates.map(([lon, lat]) => [lat, lon]), 8).map(([a, b]) => [r5(a), r5(b)]);
    // „name“ ist an Gleisen oft der Streckenname – nur nehmen, wenn er nach Tunnel klingt
    const nm = pr['tunnel:name'] || (/tunnel/i.test(pr.name || '') ? pr.name : '');
    const t = { i: ++tid, n: nm, g: pts };
    const ks = new Set(pts.map(([a, b]) => key(a, b)));
    for (const k of ks) tile(k).t.push(t);
    nT++;
  }
}
fs.mkdirSync(outDir, { recursive: true });
for (const f of fs.readdirSync(outDir)) if (f.endsWith('.json')) fs.unlinkSync(path.join(outDir, f));
let bytes = 0;
for (const [k, v] of tiles) { const s = JSON.stringify(v); bytes += s.length; fs.writeFileSync(path.join(outDir, k + '.json'), s); }
fs.writeFileSync(path.join(outDir, 'index.json'), JSON.stringify({ built: new Date().toISOString(), source: 'OpenStreetMap (ODbL), Geofabrik-Auszug', tiles: [...tiles.keys()].sort() }));
console.log(`Orte: ${nP}, Tunnelabschnitte: ${nT}, Kacheln: ${tiles.size}, ${(bytes / 1e6).toFixed(2)} MB`);
