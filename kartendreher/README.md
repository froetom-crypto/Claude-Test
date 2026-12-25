# Kartendreher

Hitster-Karten (deutsche Originalausgabe, 308 Karten) mit Qobuz statt Spotify spielen. Inoffizielles Fanprojekt.

## Web-Fassung (`web/`)

QR-Code fotografieren oder live scannen, Song in Qobuz öffnen, Karte aufdecken. Die Person, die Qobuz bedient, sieht den Titel.
`vorlage.html` bearbeiten, dann `node web/bauen.cjs` erzeugt `index.html`.

## Android-App (`app/`, experimentell)

Öffnet den Qobuz-Webplayer in der App und deckt ihn ab, sodass alle mitraten können. `assets/driver.js` sucht den Song und startet ihn.
**Noch nicht mit dem echten Qobuz und nicht auf einem Gerät getestet**, nur gegen eine nachgebaute Seite (`node test/driver.cjs`).
Klappt das Starten nicht: „Qobuz öffnen“ → „Diagnose kopieren“ (enthält Klassennamen der Seite und den aktuellen Song, keine Zugangsdaten).

Bauen (JDK 17+, Android-SDK 35, Gradle 8.9+): `gradle testDebugUnitTest assembleDebug`

Kartenliste: [songseeker-hitster-playlists](https://github.com/andygruber/songseeker-hitster-playlists), MIT-Lizenz (`app/src/main/assets/karten-LIZENZ.txt`).
