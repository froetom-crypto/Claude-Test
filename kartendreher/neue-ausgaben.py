"""Vor jeder neuen Version: Gibt es deutsche Hitster-Ausgaben, die der App noch fehlen?
Aufruf: python3 neue-ausgaben.py
Meldet je Ausgabe, wie viele Lieder die App schon kennt und bei wie vielen davon das Jahr abweicht: Die Datenbank nennt oft
das Jahr einer Neuauflage. Aufgenommen wird eine Ausgabe erst, wenn Lieder, Nummern und Jahre geprüft sind (siehe README)."""
import csv, io, json, os, re, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
SOURCES = ('https://raw.githubusercontent.com/andygruber/songseeker-hitster-playlists/main/',
           'https://raw.githubusercontent.com/Rudi-Regentonne/hitster-playlists/main/')
# Hintere Quelle legt die Karten in einen Unterordner
FOLDERS = ('', 'playlists/')

def table(url):
    with urllib.request.urlopen(url, timeout=30) as r:
        return list(csv.DictReader(io.StringIO(r.read().decode('utf-8-sig'))))

def song(artist, title):
    title = re.sub(r'\(.*|\s-\s.*', '', title)
    return re.sub(r'\W', '', re.split(r',|&| - | feat', artist)[0].lower()), re.sub(r'\W', '', title.lower())

if __name__ == '__main__':
    # 0027 ist dieselbe Filmmusik-Erweiterung wie 0026 (CardCode.java)
    with open(os.path.join(HERE, 'app/src/main/assets/karten.json'), encoding='utf-8') as h:
        cards = json.load(h)
    have, years = {c[0] for c in cards} | {'de-aaaa0027'}, {song(c[2], c[3]): c[4] for c in cards}
    found = {}
    for base, folder in zip(SOURCES, FOLDERS):
        for x in table(base + 'playlists.csv'):
            m = re.fullmatch(r'hitster-(de(?:-aaaa\d{4})?)\.csv', x['File'])
            if m and m[1] not in have:
                found.setdefault(m[1], (x['Game'].strip(), base + folder + x['File']))
    for edition, (name, url) in sorted(found.items()):
        rows = table(url)
        known = [(r, years[song(r['Artist'], r['Title'])]) for r in rows if song(r['Artist'], r['Title']) in years]
        wrong = [r for r, y in known if abs(int(r['Year']) - int(y)) > 1]
        print(f"FEHLT {edition} {name}: {len(rows)} Karten, {len(known)} Lieder schon bekannt, davon {len(wrong)} mit anderem Jahr\n      {url}")
    print(len(found), 'neue Ausgaben,', len(have) - 1, 'in der App')
