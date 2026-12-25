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
  // Zusätze wie „- 2019 Remaster“ und „(feat. X)“ stören die Suche
  const clean = (s) => s.replace(/[()[\]"/]/g, ' ').replace(/\s+/g, ' ').trim();
  const query = (artist, title) => clean(artist + ' ' + title.replace(/\s+-\s+.*$/, '').replace(/[([](feat|ft)\.?[^)\]]*[)\]]/gi, ''));
  const simple = (artist, title) => clean(first(artist) + ' ' + (inner(title) || core(title)));
  return { norm, words, core, inner, score, query, simple };
})();
