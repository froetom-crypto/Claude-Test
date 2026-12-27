"""Musikrichtung je Karte aus Apples Angebot (Feld primaryGenreName) nach app/src/main/assets/genres.json.
Aufruf: python3 genres-holen.py, nach jeder Änderung an lieder.json. Buchstaben: siehe Genre.java.
KARNEVAL: Karten aus echten Ausgaben, die zusammen mit den eigenen Karten "karneval/…" die Karnevalsausgabe bilden."""
import json, os, re, time, urllib.request

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'app/src/main/assets/')
RULES = [('W', 'weihnacht|christmas|musik zum fest'), ('F', 'soundtrack|musical|filmmusik|videospiel|musik für kinder|hörspiel'),
         ('M', 'metal|hard rock'), ('H', 'hip-hop|rap$'), ('D', 'dance|electronic|disco|house|fitness'),
         ('S', 'r&b|soul|funk|blues'), ('V', 'schlager|volksmusik'), ('L', 'latin|spanisch|reggae|salsa|sertanejo|calypso'),
         ('R', 'rock|alternative|punk|britpop'), ('P', 'pop|vocal|singer|liedermacher|adult contemporary|easy listening|oldies')]
KARNEVAL = ['de-aaaa0007/%d' % n for n in (15, 104, 184, 239, 271)] # nur Kölner Bands

def letters(edition, key, genre):
    if edition == 'de-aaaa0042': return 'W'
    found = next((l for l, words in RULES if re.search(words, genre.lower())), 'X')
    if edition == 'de-aaaa0026' and found != 'F': found += 'F'
    if edition == 'karneval': return 'K'
    return found + ('K' if key in KARNEVAL else '')

if __name__ == '__main__':
    with open(ASSETS + 'lieder.json', encoding='utf-8') as h:
        songs = json.load(h)
    ids, genre = sorted({s[2] for s in songs}), {}
    for i in range(0, len(ids), 180):
        with urllib.request.urlopen('https://itunes.apple.com/lookup?country=de&id=' + ','.join(map(str, ids[i:i + 180])), timeout=30) as r:
            for x in json.load(r)['results']:
                genre[x.get('trackId')] = x.get('primaryGenreName', '')
        time.sleep(1)
    out = {f'{e}/{n}': letters(e, f'{e}/{n}', genre.get(t, '')) for e, n, t, _ in songs}
    with open(ASSETS + 'genres.json', 'w', encoding='utf-8') as h:
        h.write('{\n' + ',\n'.join(f'"{k}":"{v}"' for k, v in out.items()) + '\n}\n')
    print(len(out), 'Karten,', len(ids) - len([t for t in ids if t in genre]), 'ohne Angabe')
    for l in 'PRMHDSVLFWKX': print(l, sum(l in v for v in out.values()))
