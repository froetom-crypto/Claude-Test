# Kartendreher

Hitster-Karten (elf deutsche Ausgaben, 3036 Karten) mit Qobuz statt Spotify spielen. Inoffizielles Fanprojekt.

## Web-Fassung (`web/`)

QR-Code fotografieren oder live scannen, Song im gewählten Musikdienst öffnen (Qobuz, Spotify, Apple Music, YouTube Music, YouTube, Amazon Music, Deezer, Tidal, SoundCloud), Karte aufdecken. Wer den Song startet, sieht den Titel. Dienste stehen in `SERVICES` in `web/index.html`.
`web/index.html` lädt die Kartenliste `karten.json` von derselben Adresse; beim Veröffentlichen `app/src/main/assets/karten.json` danebenlegen.

### Automatisch über Spotify (`web/spotify.js`, noch nicht veröffentlicht)

Auf einer eigenen Webseite (nicht im Claude-Artefakt) kann die Seite Songs mit Spotifys Web API und Web Playback SDK selbst und verdeckt abspielen. Nötig: Spotify Premium und eine eigene Client-ID.
**Achtung:** Spotifys Developer Policy untersagt Spiele und Musikquizze mit dieser Schnittstelle. Test mit nachgebauten Antworten: `node test/spotify.cjs`.

## Android-App (`app/`, experimentell)

Öffnet den Qobuz-Webplayer in der App und deckt ihn ab, sodass alle mitraten können.
Alternativ startet sie den Song in einer installierten Musik-App (Spotify, Apple Music, YouTube Music, Amazon Music, Deezer, Tidal, SoundCloud, Qobuz) verdeckt sie währenddessen und kehrt danach zurück. Installierte Apps werden erkannt. Mit eingeschalteter Bedienungshilfe (`Tapper.java`) öffnet sie die Suche der Musik-App und tippt den passenden Treffer an (`Match.java`), sonst oder ersatzweise nutzt sie Androids `MEDIA_PLAY_FROM_SEARCH` (`Service.java`).
Für den Qobuz-Webplayer gilt: `assets/driver.js` sucht den Song und startet ihn.
**Noch nicht mit echten Musikdiensten und nicht auf einem Gerät getestet**, nur gegen eine nachgebaute Seite (`node test/driver.cjs`).
Karten lassen sich auch mit der normalen Kamera öffnen, wenn in den App-Einstellungen unter „Standardmäßig öffnen“ die Adresse `www.hitstergame.com` erlaubt ist.
Klappt das Starten nicht: „Qobuz öffnen“ → „Diagnose kopieren“ (enthält Klassennamen der Seite und den aktuellen Song, keine Zugangsdaten).

Bauen (JDK 17+, Android-SDK 35, Gradle 8.9+): `gradle testDebugUnitTest assembleDebug`

Kartenliste: [songseeker-hitster-playlists](https://github.com/andygruber/songseeker-hitster-playlists), MIT-Lizenz (`app/src/main/assets/karten-LIZENZ.txt`).
Neu erzeugen: `python3 karten-holen.py <Ordner mit den CSV-Dateien>`. Neue Ausgaben zusätzlich in `EDITIONS` (`web/index.html`) benennen.
Bekannt, aber ohne Kartenliste: Battle of the Generations, Urban & Hip-Hop.
