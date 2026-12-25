// Ordnet jeder Karte einmalig das richtige Lied bei iTunes zu und schreibt app/src/main/assets/lieder.json.
// Aufruf: node lieder-suchen.cjs [Ordner für Zwischenstände]. Dauert etwa eine Stunde: Apple erlaubt rund 20 Anfragen je Minute.
// Abgebrochene Läufe machen dort weiter, wo sie aufgehört haben. Nicht gefundene Karten stehen am Ende in der Ausgabe.
const fs = require('fs'), path = require('path'), crypto = require('crypto');
const { execFile } = require('child_process');
const ASSETS = path.join(__dirname, 'app/src/main/assets/');
global.window = {};
eval(fs.readFileSync(ASSETS + 'match.js', 'utf8'));
const M = window.__kdMatch;
const CACHE = process.argv[2] || path.join(require('os').tmpdir(), 'kartendreher-lieder');
fs.mkdirSync(CACHE, { recursive: true });
const PACE = 3000;
// Unter GOOD ist ein Treffer nur eine ähnliche Fassung (Titelmelodie, Live): erlaubt ab FAIR, sonst bleibt die Karte ohne Lied.
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let last = 0, asked = 0, refused = 0;
// Musikvideos zählen nicht als Lied
const get = async (url) => (await load(url)).filter((h) => !/^https:\/\/video/.test(h.previewUrl || ''));
async function load(url) {
  const file = path.join(CACHE, crypto.createHash('sha1').update(url).digest('hex') + '.json');
  if (fs.existsSync(file)) return JSON.parse(fs.readFileSync(file, 'utf8'));
  for (let n = 0; n < 25; n++) {
    await sleep(Math.max(0, last + PACE - Date.now()));
    last = Date.now(); asked++;
    const body = await new Promise((ok) => execFile('curl', ['-sSf', '-m', '60', 'https://itunes.apple.com/' + url], { maxBuffer: 1 << 26 }, (e, out) => ok(e ? null : out)));
    try {
      const hits = JSON.parse(body).results.map(({ artistId, artistName, collectionId, collectionArtistName, trackId, trackName, collectionName, releaseDate, previewUrl }) => ({ artistId, artistName, collectionId, collectionArtistName, trackId, trackName, collectionName, releaseDate, previewUrl }));
      fs.writeFileSync(file, JSON.stringify(hits));
      return hits;
    } catch { refused++; } // Apple lehnt Suchen zufällig ab, die nächste klappt oft
  }
  throw new Error('Apple antwortet nicht: ' + url);
}
const song = (term) => get('search?country=de&media=music&entity=song&limit=50&term=' + encodeURIComponent(term));
const GOOD = 0.95, FAIR = 0.8;

(async () => {
  const cards = JSON.parse(fs.readFileSync(ASSETS + 'karten.json', 'utf8'));
  const jobs = new Map();
  const other = JSON.parse(fs.readFileSync(path.join(__dirname, 'lieder-anders.json'), 'utf8')); // andere Schreibweise bei Apple; null = nur falsche Treffer
  for (const [e, n, cardArtist, cardTitle, year] of cards) {
    const o = other[e + '/' + n];
    if (o === null) continue;
    const [artist, title] = o || [cardArtist, cardTitle];
    const k = artist + '\n' + title;
    if (!jobs.has(k)) jobs.set(k, { artist, title, year, cards: [], top: { score: 0, hit: null } });
    jobs.get(k).cards.push([e, n]);
  }
  const take = (j, hits) => { const b = M.best(hits, j); if (b.score > j.top.score) j.top = b; };
  const groups = new Map(); // Interpret → Lieder
  for (const j of jobs.values()) { const a = M.norm(M.first(j.artist)); if (!groups.has(a)) groups.set(a, []); groups.get(a).push(j); }
  // Interpreten-Nummern: Name → Nummer → Häufigkeit
  const known = new Map(), albums = new Set(), seen = new Set();
  const learn = (hits) => {
    for (const h of hits) {
      if (h.artistId && h.trackName) {
        for (const name of new Set([M.norm(h.artistName), M.norm(M.first(h.artistName))])) {
          if (!known.has(name)) known.set(name, {});
          known.get(name)[h.artistId] = (known.get(name)[h.artistId] || 0) + (name === M.norm(h.artistName) ? 10 : 1);
        }
      }
      // Sammlungen verschiedener Interpreten verraten viele Nummern auf einmal
      if (h.collectionId && /various|verschiedene|diverse/i.test(h.collectionArtistName || (h.trackName ? '' : h.artistName))) albums.add(h.collectionId);
    }
    const by = new Map();
    for (const h of hits) if (h.trackName) { const a = M.norm(M.first(h.artistName)); if (groups.has(a)) by.set(a, (by.get(a) || []).concat(h)); }
    for (const [a, some] of by) groups.get(a).forEach((j) => take(j, some));
  };
  const missing = () => [...groups.keys()].filter((a) => !known.has(a));
  async function harvest(min) {
    let fresh = [...albums].filter((x) => !seen.has(x));
    while (fresh.length >= min && fresh.length) {
      const part = fresh.splice(0, 20);
      part.forEach((x) => seen.add(x));
      learn(await get('lookup?country=de&entity=song&limit=200&id=' + part.join(',')));
    }
  }
  const log = (...t) => console.log(new Date().toISOString().slice(11, 19), ...t, '| Anfragen', asked, 'abgelehnt', refused, '| Interpreten offen', missing().length);
  // 1. Sammlungen
  for (const q of ['Bravo Hits', 'Die ultimative Chartshow', '60s Hits', '70s Hits', '80s Hits', '90s Hits', '2000s Hits', '2010s Hits', 'NDW Neue Deutsche Welle', 'Schlager Hits', 'Kultschlager', 'Deutschpop', 'Rock Classics', 'Summer Hits', 'Christmas Hits', 'Weihnachten Hits', 'Kuschelrock', 'Party Hits', 'Oldies', 'Soul Classics', 'Disco Hits', 'Hip Hop Hits', 'Filmmusik Hits', 'Movie Soundtrack Hits', 'Alternative Rock', 'Dance Hits']) {
    const found = await get('search?country=de&media=music&entity=album&limit=100&term=' + encodeURIComponent(q));
    found.filter((h) => /various|verschiedene|diverse/i.test(h.artistName)).slice(0, 60).forEach((h) => albums.add(h.collectionId));
    await harvest(1);
    log(q);
  }
  // 2. Interpreten, die dort fehlen
  let done = 0;
  for (const [a, list] of groups) {
    if (known.has(a)) continue;
    learn(await song(M.query(list[0].artist, list[0].title)));
    if (!known.has(a)) known.set(a, {});
    await harvest(20);
    if (++done % 25 === 0) log('Suche', done);
  }
  // 3. Alle Lieder der Interpreten, auch die mit „Explicit“, die Apples Suche verschweigt
  const todo = [];
  for (const [a, list] of groups) if (list.some((j) => j.top.score < 1.05)) for (const id of Object.entries(known.get(a)).sort((x, y) => y[1] - x[1]).slice(0, 2)) todo.push([id[0], list]);
  for (let i = 0; i < todo.length; i += 20) {
    const part = todo.slice(i, i + 20);
    const hits = await get('lookup?country=de&entity=song&limit=200&id=' + part.map((x) => x[0]).join(','));
    part.forEach(([, list]) => list.forEach((j) => take(j, hits)));
    if (i % 100 === 0) log('Lieder der Interpreten', i + '/' + todo.length);
  }
  const open = () => [...jobs.values()].filter((j) => j.top.score < GOOD);
  console.log(new Date().toISOString().slice(11, 19), 'einzeln zu suchen:', open().length);
  // 4. Rest einzeln
  done = 0;
  for (const j of open()) {
    for (const q of new Set([M.query(j.artist, j.title), M.simple(j.artist, j.title)])) if (j.top.score < GOOD) take(j, await song(q));
    if (j.top.score < GOOD) {
      const who = M.artistId(await get('search?country=de&media=music&entity=musicArtist&limit=10&term=' + encodeURIComponent(M.first(j.artist).trim())), M.first(j.artist));
      if (who) take(j, await get('lookup?country=de&entity=song&limit=200&id=' + who));
    }
    if (++done % 50 === 0) console.log(new Date().toISOString().slice(11, 19), 'einzeln', done);
  }
  const rows = [], weak = [];
  for (const j of jobs.values()) {
    const h = j.top.hit;
    if (!h || j.top.score < GOOD) weak.push(j.cards.map((c) => c.join('/')).join(' ') + ' | ' + j.artist + ' - ' + j.title + ' (' + j.year + ') => ' + (h ? j.top.score.toFixed(2) + ' ' + h.artistName + ' - ' + h.trackName + ' [' + h.collectionName + ', ' + h.releaseDate.slice(0, 4) + ']' : 'NICHTS'));
    if (h && j.top.score >= FAIR) for (const [e, n] of j.cards) rows.push([e, n, h.trackId, h.previewUrl]);
  }
  rows.sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : a[1] - b[1]));
  fs.writeFileSync(path.join(CACHE, 'zuordnung.json'), JSON.stringify([...jobs.values()].map((j) => ({ artist: j.artist, title: j.title, year: j.year, score: j.top.score, hit: j.top.hit })), null, 1));
  fs.writeFileSync(ASSETS + 'lieder.json', '[\n' + rows.map((r) => JSON.stringify(r)).join(',\n') + '\n]\n');
  console.log(weak.join('\n'));
  console.log(rows.length + ' von ' + cards.length + ' Karten zugeordnet, ' + weak.length + ' Lieder zum Nachsehen');
})().catch((e) => { console.error(e); process.exit(1); });
