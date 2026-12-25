# Kartendreher

Hitster-Karten (elf deutsche Ausgaben, 3036 Karten) mit Qobuz statt Spotify spielen. Inoffizielles Fanprojekt.

## Dienste

- **Hörprobe** (voreingestellt): etwa 30 Sekunden aus Apples iTunes-Suche, ohne App und Konto. Startet von selbst, der Titel bleibt verdeckt. Springt auch ein, wenn ein anderer Dienst den Song nicht startet.
- **Qobuz-Webplayer** (nur Android-App): ganze Songs mit Abo. `assets/driver.js` sucht den Song und startet ihn hinter der Spielfläche. Anmeldung nur mit E-Mail und Passwort, Google sperrt eingebaute Browser.
- **Installierte Musik-Apps** (nur Android-App): über Androids `MEDIA_PLAY_FROM_SEARCH`, sofern die App den Befehl annimmt (`Service.java`). Bewusst ohne Bedienungshilfe: Damit blockiert Play Protect die Installation.

Welcher Treffer zur Karte passt, entscheiden `assets/match.js` (Web, Qobuz) und `Match.java` (Hörprobe in der App) nach denselben Regeln.

## Web-Fassung (`web/`)

Hörprobe direkt auf der Seite; andere Dienste öffnen die Suche, dort sieht den Titel, wer den Song startet (`SERVICES` in `web/index.html`).
`karten.json` und `match.js` aus `app/src/main/assets/` müssen danebenliegen, das erledigt `.github/workflows/pages.yml`.

## Android-App (`app/`, experimentell)

Hörproben sind im Android-11-Emulator mit echtem Netz getestet. Mit angemeldetem Qobuz-Konto und fremden Musik-Apps nicht; die Qobuz-Steuerung läuft nur gegen eine nachgebaute Seite (`node test/driver.cjs`). Die Qobuz-App nimmt Androids Abspielbefehl an, startet aber nichts, und fehlt deshalb.
Karten lassen sich auch mit der normalen Kamera öffnen, wenn in den App-Einstellungen unter „Standardmäßig öffnen“ die Adresse `www.hitstergame.com` erlaubt ist.
Klappt das Starten nicht: „Qobuz öffnen“ → „Diagnose kopieren“ (enthält Klassennamen der Seite und den aktuellen Song, keine Zugangsdaten).

Bauen (JDK 17+, Android-SDK 35, Gradle 8.9+): `gradle testDebugUnitTest assembleDebug`

Kartenliste: [songseeker-hitster-playlists](https://github.com/andygruber/songseeker-hitster-playlists), MIT-Lizenz (`app/src/main/assets/karten-LIZENZ.txt`).
Neu erzeugen: `python3 karten-holen.py <Ordner mit den CSV-Dateien>`. Neue Ausgaben zusätzlich in `EDITIONS` (`web/index.html`) benennen.
Bekannt, aber ohne Kartenliste: Battle of the Generations, Urban & Hip-Hop.
