"""Erzeugt app/src/main/assets/karten.json aus songseeker-hitster-playlists.
Aufruf: python3 karten-holen.py <Ordner mit den hitster-de*.csv>
Dazu kommen die von Hand geprüften Ausgaben aus ausgaben/ (dort sind falsche Jahre berichtigt); sie haben Vorrang.
Die Datenbank nennt oft nur den ersten Interpreten: Bandnamen und Duettpartner stehen in interpreten.json.
Je Zeile: [Ausgabe, Nummer, Interpret, Titel, Jahr]"""
import csv, glob, json, os, sys
rows = []
files = {os.path.basename(f): f for d in (sys.argv[1], os.path.join(os.path.dirname(os.path.abspath(__file__)), 'ausgaben')) for f in glob.glob(os.path.join(d, 'hitster-de*.csv'))}
for f in sorted(files.values(), key=os.path.basename):
    edition = os.path.basename(f)[len('hitster-'):-len('.csv')]
    with open(f, encoding='utf-8-sig') as h:
        for x in csv.DictReader(h):
            r = [edition, int(x['Card#']), *(' '.join(x[k].split()) for k in ('Artist', 'Title', 'Year'))]
            assert all(r), r
            rows.append(r)
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'interpreten.json'), encoding='utf-8') as h:
    names = json.load(h)
for r in rows:
    name = names.pop(f'{r[0]}/{r[1]}', r[2])
    if isinstance(name, list): name, r[3] = name # auch der Titel war falsch
    r[2] = name
assert not names, names
rows.sort(key=lambda r: (r[0], r[1]))
assert len({(r[0], r[1]) for r in rows}) == len(rows)
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'app/src/main/assets/karten.json'), 'w', encoding='utf-8') as h:
    h.write('[\n' + ',\n'.join(json.dumps(r, ensure_ascii=False) for r in rows) + '\n]\n')
print(len(rows), 'Karten')
