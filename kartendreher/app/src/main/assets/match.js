// Passt ein Treffer (Text einer Zeile oder „Titel + Interpret“) zum Song der Karte? 0 = nein, um 1 = ja.
window.__kdMatch = (() => {
  const norm = (s) => s.toLowerCase().replace(/ß/g, 'ss').normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .replace(/['’`´.]/g, '').replace(/&/g, ' and ').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
  const words = (s) => norm(s).split(' ').filter((w) => w && !['and', 'und', 'the', 'feat', 'ft'].includes(w));
  const core = (s) => s.replace(/\([^)]*\)|\[[^\]]*\]/g, ' ').replace(/\s+-\s+.*$/, '').trim() || s;
  const share = (need, have) => (need.length ? need.filter((w) => have.has(w)).length / need.length : 0);
  const joined = (s) => norm(s).replace(/ /g, '');
  // „Oli. P“ und „Oli.P“ sind derselbe Interpret
  const sameJoined = (a, text) => joined(a).length > 3 && joined(text).includes(joined(a)) ? 1 : 0;
  const first = (a) => a.split(/,|&|\bfeat\.?|\bft\.?/i)[0];
  const VERSIONS = ['karaoke', 'tribute', 'cover', 'covers', 'instrumental', 'live', 'remix', 'originally', 'style', 'acoustic'];
  // Filmkarten heißen „Film (Songtitel)“: Der Teil in Klammern zählt auch, außer es ist nur ein Zusatz
  const inner = (s) => { const m = /\(([^)]+)\)/.exec(s); return m && !/radio|edit|version|remix|live|remaster|mix|feat|ft\b/i.test(m[1]) ? m[1] : ''; };
  function score(text, job) {
    const have = new Set(words(text));
    const title = Math.max(share(words(core(job.title)), have), share(words(inner(job.title)), have));
    const artist = Math.max(share(words(job.artist), have), share(words(first(job.artist)), have), sameJoined(job.artist, text));
    if (title < 0.7 || artist < 0.5) return 0;
    const wanted = new Set(words(job.artist + ' ' + job.title));
    return title * 0.6 + artist * 0.4 - 0.25 * VERSIONS.filter((w) => have.has(w) && !wanted.has(w)).length;
  }
  // Treffer der iTunes-Suche: Titel und Interpret getrennt prüfen, sonst gewinnt „Green day American idiot“ von irgendwem
  const OTHER = [...VERSIONS, 'demo', 'cast', 'lullaby', 'piano', 'sped', 'slowed', 'medley', 'rerecorded', 'recorded', 'neuaufnahme', 'orchestral', 'parodie', 'parody'];
  function artistFit(name, artist) {
    const have = new Set(words(name));
    return Math.max(share(words(artist), have), share(words(first(artist)), have), sameJoined(artist, name), sameJoined(first(artist), name));
  }
  function titleFit(track, title) {
    const have = new Set(words(track));
    const wanted = new Set(words(title));
    const one = (t) => (t && joined(t) === joined(core(track)) ? 1 : share(words(t), have));
    const extra = words(core(track)).filter((w) => !wanted.has(w)).length;
    return Math.max(one(core(title)), one(inner(title))) - 0.12 * Math.min(extra, 4);
  }
  function fit(hit, job) {
    const title = titleFit(hit.trackName, job.title);
    const artist = artistFit(hit.artistName, job.artist);
    if (!/^https:/.test(hit.previewUrl) || title < 0.7 || artist < 0.67) return 0;
    const wanted = new Set(words(job.artist + ' ' + job.title));
    const have = new Set(words(hit.trackName + ' ' + hit.artistName + ' ' + (hit.collectionName || '')));
    const other = OTHER.filter((w) => have.has(w) && !wanted.has(w)).length + (/version (19|20)\d\d|(19|20)\d\d version/i.test(hit.trackName) ? 1 : 0);
    const years = Math.abs(parseInt(hit.releaseDate, 10) - parseInt(job.year, 10));
    return title * 0.6 + artist * 0.4 - 0.25 * other + (years <= 1 ? 0.1 : years <= 3 ? 0.05 : 0);
  }
  /** Bester Treffer mit seiner Punktzahl; bei Gleichstand gewinnt der obere. */
  function best(hits, job) {
    let top = { score: 0.6, hit: null };
    for (const hit of hits) if (hit.trackName) { const s = fit(hit, job); if (s > top.score + 1e-9) top = { score: s, hit }; }
    return top;
  }
  /** Interpret-Nummer aus Treffern, der häufigste passende. */
  function artistId(hits, artist) {
    const n = {};
    for (const h of hits) if (h.artistId && artistFit(h.artistName, artist) >= 0.99) n[h.artistId] = (n[h.artistId] || 0) + 1;
    return Object.keys(n).sort((a, b) => n[b] - n[a])[0] || null;
  }
  // Zusätze wie „- 2019 Remaster“ und „(feat. X)“ stören die Suche
  const clean = (s) => s.replace(/[()[\]"/]/g, ' ').replace(/\s+/g, ' ').trim();
  const query = (artist, title) => clean(artist + ' ' + title.replace(/\s+-\s+.*$/, '').replace(/[([](feat|ft)\.?[^)\]]*[)\]]/gi, ''));
  const simple = (artist, title) => clean(first(artist) + ' ' + (inner(title) || core(title)));
  return { norm, words, core, inner, first, score, titleFit, fit, best, artistId, query, simple };
})();
