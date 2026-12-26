#!/usr/bin/env python3
"""Macht aus originale.txt die Datei app/src/main/assets/originale.json und gibt gleiche Lieder anderer Ausgaben weiter."""
import json, os, re
here = os.path.dirname(os.path.abspath(__file__))
assets = os.path.join(here, 'app/src/main/assets')
cards = json.load(open(os.path.join(assets, 'karten.json'), encoding='utf-8'))
norm = lambda s: re.sub(r'\W', '', re.sub(r'\(.*|\s-\s.*', '', s.lower()))
same = lambda c: (norm(c[2])[:9], norm(c[3])[:14])
edition = lambda e: 'de' if e == 'o' else 'de-aaaa00' + e
by_id = {f'{c[0]}/{c[1]}': c for c in cards}
songs = {}
for line in open(os.path.join(here, 'originale.txt'), encoding='utf-8'):
    if line.startswith('#') or not line.strip(): continue
    key, kind, artist, title, year, *known = line.rstrip('\n').split('|')
    e, n = key.split('/')
    card = by_id[f'{edition(e)}/{int(n)}']
    assert kind in 'crs' and int(year) <= int(card[4]), line
    songs[same(card)] = [artist, title, year, kind, known[0] if known else '']
out = {k: songs[same(c)] for k, c in by_id.items() if same(c) in songs}
# Auf manchen Karten steht schon das Jahr des Originals oder ein früheres: dort hilft der Hinweis nicht
out = {k: v for k, v in out.items() if int(v[2]) <= int(by_id[k][4])}
with open(os.path.join(assets, 'originale.json'), 'w', encoding='utf-8') as h:
    h.write('{\n' + ',\n'.join(json.dumps(k) + ': ' + json.dumps(v, ensure_ascii=False) for k, v in out.items()) + '\n}\n')
print(len(songs), 'Lieder,', len(out), 'Karten')
