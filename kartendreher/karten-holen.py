"""Erzeugt app/src/main/assets/karten.json aus songseeker-hitster-playlists.
Aufruf: python3 karten-holen.py <Ordner mit den hitster-de*.csv>
Je Zeile: [Ausgabe, Nummer, Interpret, Titel, Jahr]"""
import csv, glob, json, os, sys
rows = []
for f in sorted(glob.glob(os.path.join(sys.argv[1], 'hitster-de*.csv'))):
    edition = os.path.basename(f)[len('hitster-'):-len('.csv')]
    with open(f, encoding='utf-8-sig') as h:
        for x in csv.DictReader(h):
            r = [edition, int(x['Card#']), *(' '.join(x[k].split()) for k in ('Artist', 'Title', 'Year'))]
            assert all(r), r
            rows.append(r)
rows.sort(key=lambda r: (r[0], r[1]))
assert len({(r[0], r[1]) for r in rows}) == len(rows)
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'app/src/main/assets/karten.json'), 'w', encoding='utf-8') as h:
    h.write('[\n' + ',\n'.join(json.dumps(r, ensure_ascii=False) for r in rows) + '\n]\n')
print(len(rows), 'Karten')
