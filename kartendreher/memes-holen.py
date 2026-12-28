"""Holt Bilder und O-Töne für die private Meme-Ausgabe nach memes/ (steht in .gitignore, kommt nicht ins Repo).

Danach: gradle assembleDebug -Pmemes. Die normale App enthält davon nichts.
"""
import io, json, pathlib, re, shutil, subprocess, tarfile, tempfile, urllib.request
from concurrent.futures import ThreadPoolExecutor
from PIL import Image

ZIEL = pathlib.Path(__file__).parent / 'memes' / 'meme'
D, G, B = 'discord-image-generation', 'grootie.soundboard', 'soundbind'
BILDER = {n.lower().replace('-', '_'): (D, f'src/assets/{n}.png') for n in
          'stonk doubleStonk confusedStonk notStonk facepalm wanted jail trash clown batslap beautiful thomas heartbreaking delete lisa-presentation'.split()}
BILDER |= {'cereal': ('memegen', 'lib/cereal_guy.jpg'), 'drake': ('memegen', 'lib/drake_meme_template.jpg'),
           'doge': ('hubot-memegen', 'examples/dog.jpg'), 'spiderman': ('@erickwendel/meme-maker', 'examples/spiderman.jpeg'),
           'sorry': ('@erickwendel/meme-maker', 'examples/docker-compose-example/img/sorry.jpg')}
M, S, E = 'src/memes/', 'src/spongebob/', 'src/effects/'
TOENE = {  # Name: (Paket, Datei, Beginn, Länge in Sekunden)
    'cena': (G, M + 'and-his-name-is-john-cena-1.mp3', 0, 7), 'letsgo': (G, M + 'lesgo.mp3', 0, 4.3),
    'noice': (G, M + 'noice.mp3', 0, 2), 'nice': (G, M + 'nice.mp3', 0, 2), 'sogood': (G, M + 'imsogood.mp3', 0, 2),
    'rickroll': (G, M + 'rickroll.mp3', 43, 7), 'airhorn': ('mlg-horn', 'mlg-airhorn.mp3', 0, 3),
    'bruh': (G, M + 'bruh.mp3', 0, 2), 'faaah': ('faaah-error-sound', 'assets/faaah.mp3', 0, 3),
    'directed': (G, M + 'directed-by-robert-b_voI2Z4T.mp3', 0, 7), 'ohno': (G, M + 'oh-no-no-no-tik-tok-song-sound-effect.mp3', 0, 7),
    'coffin': (G, M + 'coffin-dance.mp3', 0, 7), 'nonono': (G, M + 'nonono.mp3', 0, 3), 'hereWeGo': (G, M + 'herewegoagain.mp3', 0, 4),
    'spotted': (G, M + 'enemy-spotted.mp3', 0, 2), 'nani': (B, 'assets/sounds/omaewa.mp3', 0, 5.1),
    'oof': (G, E + 'roblox-death.mp3', 0, 2), 'error': (G, E + 'error.mp3', 0, 2), 'shutdown': (G, E + 'shutdown.mp3', 0, 4),
    'violin': (B, 'assets/sounds/sad-violin.mp3', 0, 4.6), 'catlaugh': (B, 'assets/sounds/cat-laugh.mp3', 0, 3.7),
    'dogdoin': (B, 'assets/sounds/what-da-dog-doin.mp3', 0, 2), 'sus': (B, 'assets/sounds/among-us.mp3', 0, 4.7),
    'punch': (G, S + 'strongpunch.mp3', 0, 2), 'spongefail': (G, S + 'spongebob-fail.mp3', 0, 3.5), 'youwhat': (G, S + 'you-what-spongebob.mp3', 0, 2),
    'moments': (G, S + 'a-few-moments-later-hd.mp3', 0, 3), 'hour': (G, S + 'one-hour-later-spongebob-time-card-96.mp3', 0, 2),
    'years': (G, S + 'spongebob-2000-years-later.mp3', 0, 4)}


# Kurze deutsche Klassiker von myinstants.com
KLASSIKER = {'neindoch': 'nein-doch-ohh', 'fertig': 'ich-habe-fertig', 'flasche': 'flasche-leer', 'eier': 'wir-brauchen-eier',
             'mist': 'bernd-das-brot-mist_2JFHlnw', 'ochnee': 'och-nee-0s-13', 'emotional': 'emotional-damage-meme', 'boom': 'vine-boom',
             'falsch': 'das-war-falsch', 'loriot': 'loriot-lottogewinn', 'polizei': 'ich-ruf-die-polizei', 'rizz': 'rizz-sound-effect',
             'post': 'sie-haben-post', 'womusik': 'wo-ist-die-musik', 'schnitzel': 'ich-bin-ein-schnitzel', 'raufaser': 'raufasertapete'}
# Einzelne Töne der 1LIVE O-Ton-Charts (Stand Ende Dezember 2026); ganze Folgen spielt die App direkt vom WDR
CHARTS = {'wdr_angekommen': 'voll-angekommen-100', 'wdr_tea': 'tea-party-100', 'wdr_verspielte': 'die-verspielte-100',
          'wdr_ekstase': 'ekstase-in-hannover-100', 'wdr_geburt': 'eine-schwere-geburt-102', 'wdr_piepen': 'von-piepen-keine-ahnung-100',
          'wdr_haare': 'menschen-haare-emotionen-100', 'wdr_duett': 'das-harmonische-weihnachts-duett-100',
          'wdr_busch': 'da-ist-was-im-busch-102', 'wdr_franko': 'frankophone-schwaeche-100'}


def lade(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'}), timeout=30).read()


def chart(datei):
    text = lade(f'https://www1.wdr.de/mediathek/audio/1live/1live-o-ton-charts/audio-{datei}.assetjsonp').decode()
    return lade('https:' + re.search(r'"audioURL" : "([^"]+)"', text)[1])


def paket(name):
    url = json.load(urllib.request.urlopen(f'https://registry.npmjs.org/{name}/latest', timeout=20))['dist']['tarball']
    return tarfile.open(fileobj=io.BytesIO(urllib.request.urlopen(url, timeout=60).read()))


def ton(name, data, start, dauer, ordner):
    quelle = pathlib.Path(ordner, name + '.mp3')
    quelle.write_bytes(data)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-ss', str(start), '-t', str(dauer), '-i', str(quelle), '-map', '0:a:0', '-ac', '1', '-ar', '44100',
                    '-af', f'loudnorm=I=-13:TP=-1.5:LRA=9,aresample=44100' + (f',afade=t=out:st={dauer - 0.5}:d=0.5' if dauer == 7 else ''),
                    '-c:a', 'libmp3lame', '-b:a', '112k', '-map_metadata', '-1', str(ZIEL / (name + '.mp3'))], check=True)


if __name__ == '__main__':
    shutil.rmtree(ZIEL, ignore_errors=True)
    ZIEL.mkdir(parents=True)
    namen = sorted({v[0] for v in [*BILDER.values(), *TOENE.values()]})
    with ThreadPoolExecutor(6) as pool, tempfile.TemporaryDirectory() as ordner:
        pakete = dict(zip(namen, pool.map(paket, namen)))
        lies = lambda p, datei: pakete[p].extractfile('package/' + datei).read()
        for name, (p, datei) in BILDER.items():
            bild = Image.open(io.BytesIO(lies(p, datei)))
            bild = bild.convert('RGBA' if 'A' in bild.getbands() or bild.mode == 'P' else 'RGB')
            bild.thumbnail((900, 900))
            bild.save(ZIEL / (name + '.webp'), quality=85)
        arbeit = [(n, lies(p, d), s, l, ordner) for n, (p, d, s, l) in TOENE.items()]
        arbeit += [(n, d, 0, 60, ordner) for n, d in zip(KLASSIKER, pool.map(lambda f: lade(f'https://www.myinstants.com/media/sounds/{f}.mp3'), KLASSIKER.values()))]
        arbeit += [(n, d, 0, 60, ordner) for n, d in zip(CHARTS, pool.map(chart, CHARTS.values()))]
        list(pool.map(lambda t: ton(*t), arbeit))
    print(len(BILDER), 'Bilder,', len(TOENE) + len(KLASSIKER) + len(CHARTS), 'Töne,', sum(f.stat().st_size for f in ZIEL.iterdir()) // 1024, 'KB')
