"""Erzeugt app/src/main/assets/links.json: direkte Lied-Links je Karte.
Aufruf: python3 links-holen.py <Ordner mit den hitster-de*.csv> <Zwischenspeicher.json>
Je Zeile: [Ausgabe, Nummer, YouTube-Nummer oder "", Deezer-Nummer oder 0]
YouTube kommt aus songseeker-hitster-playlists (MIT), Deezer aus api.deezer.com. Was nicht zum Titel passt, bleibt leer."""
import concurrent.futures, csv, glob, json, os, re, sys, time, unicodedata, urllib.parse, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
# Von Hand geprüft: YouTube-Titel nennt ein anderes Lied, die Wortprüfung merkt es aber nicht
WRONG = {'tt41XWNua2Q', 'YcSP1ZUf1eQ', 'xvqeSJlgaNk', 'Eu3RwqAI9z8', 'nphK5Ke3-Xc', 'jD2ox8PkfG8', 'IRXNVdiqMuU'}
# Titel stimmt, aber nur für diesen Interpreten
ONLY = {'1EORbL8N-R8': 'Billy Preston', '28MMYPoG8ag': 'Karat', '8YbUyjt_MQQ': 'Celtic Woman', 'aNNp5GyzlKc': 'Dakota Fanning',
        'U9TEcO5O91o': 'Breyn', 'KD_1Z8iUDho': 'Madonna'}
# Von Hand geprüft: richtiges Lied trotz abweichender Schreibweise
RIGHT = {'gdZLi9oWNZg', 'vCEvCXuglqo', 'NFyk4D7a0cY', 'CMX2lPum_pg', 'RMkIK0qZnjw', 'cpGMVgiiUMk', 'UalYNiT5Tvo', 'WPz7efM0Es4',
         'ZNaXb3uuekk', 'roy_fqf-Dk4', 'BaWrchi_x6k', 'J4QU0XsWMX8', 'EESHIpo4Lgk', 'Ir5czCiOpsk', '1nCqRmx3Dnw', 'gqdjG9cprag',
         'K5StTXQofqs', 'dtnNO5_Ao6U', 'BePfzCOMRZQ', '_U519RdznMA', 'oys5hqSO5qM', '4hGQ97tCTOs', 'iy1UWQid6JE', '54hoKbTWon4',
         'HpLdd4QvOKc', 'Kuo_x9hD2y0', 'qdGvQweTghA', 'TeNjhglXm6w', 'S-4xzk26EcM', 'ighSddnnaPE', 'THt5u-i2d9k', 'o8VZX4sHn-4',
         'GWgisTPKCdk', 'jPxLahuIEx8', 'dfe8tCcHnKY', '_uQNkFmgyzI', '-DvVAsGdnBQ', 'Y1IgAEejvqM', 'HrxX9TBj2zY', 'Y-9Y4CCIWnM',
         'hNK-uT2vhqo', 'aQew8z8HYq8', 'mNEUkkoUoIA', '8poMI_fCp6s', 'hXI8RQYC36Q', 'P5wgMedHTGk', 'HLicBKsDg3M', '_hXxX7ymRJc',
         'TK0Vdb1RUCk', '2AVddl3Y7o0', '0lPQZni7I18', 'BzGHhaMUqSQ', 'SVMyUUTfk80', '0wzbDx30JEo', 'ktbxYNGjqbY'}

def words(s):
    s = unicodedata.normalize('NFKD', s.lower().replace('ß', 'ss')).encode('ascii', 'ignore').decode()
    return re.sub(r"[^a-z0-9]+", ' ', s.replace("'", '')).split()

def same(title, other):
    """Kommt der Titel (oder sein Teil in Klammern) fast ganz im anderen Text vor?"""
    title = re.sub(r'\s+-\s+(\d{4}|remaster|single|radio|live|mono|stereo|original).*$', '', title, flags=re.I)
    have = words(other)
    glued = ''.join(have)
    parts = [re.sub(r'\(.*', '', title)] + re.findall(r'\((.*)\)', title) + re.split(r'\s+-\s+', title)
    for p in parts:
        w = words(re.sub(r'^\s*(feat|from)\b.*', '', p, flags=re.I))
        if w and (sum(x in have for x in w) / len(w) >= .75 or len(''.join(w)) > 5 and ''.join(w) in glued):
            return True
    return False

def get(url):
    for i in range(6):
        try:
            with urllib.request.urlopen(url, timeout=20) as r:
                d = json.load(r)
            if d.get('error', {}).get('code') != 4:  # 4 = zu viele Anfragen
                return d
        except OSError:
            pass
        time.sleep(2 + i)
    return {}

def deezer(row):
    title, artist = row['Title'], row['Artist']
    def fits(t):
        return t.get('id') and t.get('title') and t.get('readable', True) and same(title, t['title']) and set(words(artist)) & set(words(t['artist']['name']))
    if row.get('ISRC'):
        t = get('https://api.deezer.com/track/isrc:' + row['ISRC'].strip())
        if fits(t):
            return t['id']
    first = re.split(r',|&| feat', artist)[0]
    q = first + ' ' + re.sub(r'\s+-\s.*|\(.*?\)', '', title)
    for t in get('https://api.deezer.com/search?limit=8&q=' + urllib.parse.quote(q)).get('data', []):
        if fits(t) and not re.search(r'karaoke|tribute|cover|made famous|live|remix', t['title'] + t['artist']['name'], re.I):
            return t['id']
    return 0

if __name__ == '__main__':
    rows, cache_file = [], sys.argv[2]
    cache = json.load(open(cache_file)) if os.path.exists(cache_file) else {}
    files = {os.path.basename(f): f for d in (sys.argv[1], os.path.join(HERE, 'ausgaben')) for f in glob.glob(os.path.join(d, 'hitster-de*.csv'))}
    for f in sorted(files.values(), key=os.path.basename):
        with open(f, encoding='utf-8-sig') as h:
            rows += [dict(r, edition=os.path.basename(f)[8:-4]) for r in csv.DictReader(h)]
    song = lambda r: '|'.join((r['Artist'], r['Title']))
    good, dropped = {}, []
    for r in rows:
        m = re.search(r'(?:v=|youtu\.be/)([\w-]{11})(?![\w-])', r['URL'] or '')
        r['yt'] = m[1] if m else ''
        if m and m[1] not in RIGHT and (ONLY.get(m[1], '') not in r['Artist'] or m[1] in WRONG or not same(r['Title'], r['Youtube-Title'] or '')):
            dropped.append((r['edition'], r['Card#'], r['Artist'], r['Title'], r['Youtube-Title'], m[1]))
            r['yt'] = ''
        if r['yt']:
            good.setdefault(song(r).lower(), r['yt'])
    todo = {song(r): r for r in rows if song(r) not in cache}
    end = time.time() + float(os.environ.get('SEKUNDEN', 1e9))
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        for k, v in zip(todo, pool.map(lambda r: deezer(r) if time.time() < end else None, todo.values())):
            if v is not None:
                cache[k] = v
    json.dump(cache, open(cache_file, 'w'))
    out = sorted([r['edition'], int(r['Card#']), r['yt'] or good.get(song(r).lower(), ''), cache.get(song(r), 0)] for r in rows)
    with open(os.path.join(HERE, 'app/src/main/assets/links.json'), 'w') as h:
        h.write('[\n' + ',\n'.join(json.dumps(r, separators=(',', ':')) for r in out) + '\n]\n')
    for d in dropped:
        print('verworfen', d)
    print(len(out), 'Karten, YouTube', sum(bool(r[2]) for r in out), 'Deezer', sum(bool(r[3]) for r in out), 'offen', sum(song(r) not in cache for r in rows))
