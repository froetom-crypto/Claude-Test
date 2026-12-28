# Kartendreher

Hitster-Karten (13 deutsche Ausgaben, 3664 Karten) mit Qobuz statt Spotify spielen. Inoffizielles Fanprojekt.

## Dienste

- **Hörprobe** (voreingestellt): etwa 30 Sekunden aus Apples iTunes-Suche, ohne App und Konto. Startet von selbst, der Titel bleibt verdeckt. Springt auch ein, wenn ein anderer Dienst den Song nicht startet.
- **Qobuz-Webplayer** (nur Android-App): ganze Songs mit Abo. `assets/driver.js` sucht den Song und startet ihn hinter der Spielfläche. Anmeldung nur mit E-Mail und Passwort, Google sperrt eingebaute Browser.
- **Installierte Musik-Apps** (nur Android-App, `Service.java`): YouTube Music und Deezer bekommen den direkten Link zum Lied (`assets/links.json`), die anderen Androids `MEDIA_PLAY_FROM_SEARCH`. YouTube Music öffnet bei diesem Befehl nur die Suche. Startet eine App nichts, übernimmt YouTube Music (falls installiert), sonst die Hörprobe. Fehlende Apps stehen mit „nicht installiert“ in der Liste und führen zum Play Store. Bewusst ohne Bedienungshilfe: Damit blockiert Play Protect die Installation.

Welches Lied zu welcher Karte gehört, steht fest in `assets/lieder.json`, erzeugt von `lieder-suchen.cjs` mit den Regeln aus `assets/match.js`. Beim Spielen wird nicht gesucht: Apples Suche lehnt Anfragen zufällig ab und verschweigt als „Explicit“ markierte Lieder.

## Web-Fassung (`web/`)

Hörprobe direkt auf der Seite; andere Dienste öffnen die Suche, dort sieht den Titel, wer den Song startet (`SERVICES` in `web/index.html`).
`karten.json`, `lieder.json` und `match.js` aus `app/src/main/assets/` müssen danebenliegen, das erledigt `.github/workflows/pages.yml`.

## Android-App (`app/`, experimentell)

Hörproben sind im Android-11-Emulator mit echtem Netz getestet. Mit angemeldetem Qobuz-Konto und fremden Musik-Apps nicht; die Qobuz-Steuerung läuft nur gegen eine nachgebaute Seite (`node test/driver.cjs`). Die Apps von Qobuz und Spotify nehmen Androids Abspielbefehl an, starten aber nichts, und fehlen deshalb. Spotifys Entwicklerregeln verbieten außerdem Spiele und Musikquiz über die Schnittstelle; das erklärt die App unter „Warum kein Spotify?“ am Ende der Dienste-Liste.
Karten lassen sich auch mit der normalen Kamera öffnen, wenn in den App-Einstellungen unter „Standardmäßig öffnen“ die Adresse `www.hitstergame.com` erlaubt ist.
Klappt das Starten nicht: „Qobuz öffnen“ → „Diagnose kopieren“ (enthält Klassennamen der Seite und den aktuellen Song, keine Zugangsdaten).

Bauen (JDK 17+, Android-SDK 35, Gradle 8.9+): `gradle testDebugUnitTest assembleDebug`

Kartenliste: [songseeker-hitster-playlists](https://github.com/andygruber/songseeker-hitster-playlists), MIT-Lizenz (`app/src/main/assets/karten-LIZENZ.txt`).
Neu erzeugen: `python3 karten-holen.py <Ordner mit den CSV-Dateien>`, die Links dazu mit `python3 links-holen.py <Ordner> <Zwischenspeicher.json>`. Links, deren YouTube-Titel nicht zur Karte passt, fallen dabei weg. Von Hand geprüfte Ausgaben liegen in `ausgaben/` und haben Vorrang (Wacken: Reihenfolge mit zwei fremden Playlists verglichen, Jahre von Neuauflagen auf das Original berichtigt; Original Refresh: 279 Lieder mit den Jahren der schon geprüften Ausgaben, 29 neue mit Apple verglichen. Die Nummern stammen dort nur aus einer Quelle).

Vollständige Interpreten (Bands, Duette, Gäste) stehen in `interpreten.json`, abgeglichen mit Apple und Deezer; `karten-holen.py` trägt sie ein.
Cover, Remixe und ihre Vorlagen stehen in `originale.txt`. Danach `python3 originale-holen.py` ausführen, auch nach jedem `karten-holen.py`. Die Liste ist von Hand erstellt und nicht vollständig.

### Neue deutsche Ausgaben

Bei **jeder** neuen Version zuerst `python3 neue-ausgaben.py` laufen lassen. Es nennt deutsche Ausgaben, die in der Datenbank stehen und der App noch fehlen. Aufnehmen, wenn sie im Handel sind:

1. CSV nach `ausgaben/` legen. Nummern mit einer zweiten Quelle vergleichen, Jahre prüfen (die Datenbank nennt oft das Jahr der Neuauflage; das macht die Auflösung falsch).
2. `karten-holen.py`, `links-holen.py`, `lieder-suchen.cjs`, `originale-holen.py` ausführen (neue Cover vorher in `originale.txt` eintragen). Karten ohne passendes Lied bleiben ohne Hörprobe und werden nie als Zufallskarte gezogen.
3. In `Deck.java` und `EDITIONS` (`web/index.html`) benennen, die Zahl der Ausgaben im Test anpassen.

Eine geplante Aufgabe sucht jeden Mittwoch danach; die App sagt das im Hinweis bei unbekannten Karten (`Trouble.unknownCard`). Endet die Aufgabe, muss der Satz dort weg.

Gefunden, aber Jahre noch ungeprüft: Hip-Hop, Battle of the Generations, Flying Mic, Amazon.

## Zufallskarte

Ohne Karten spielen: „Zufallskarte“ zieht aus der gewählten Mischung (alles gemischt oder ein Spiel, dazu beliebige Erweiterungen; `Deck.java`), ohne Wiederholung, bis alle Karten dran waren. Bei Hörproben stehen die nächsten vier Lieder startbereit im Arbeitsspeicher (`Clip.preload`); auf dem Gerät gespeichert wird nichts. Fremde Apps und Qobuz bieten kein Vorladen.

## Sanduhr

`HourGlass.java`: startet mit dem ersten Ton eines Lieds, einmal je Karte, und hält beim Auflösen. Am Ende gibt es Ton und Vibration, gesperrt wird nichts. Antippen ändert die Zeit (30, 60, 90 Sekunden oder aus). Das Originalspiel hat kein Zeitlimit; 30 Sekunden entsprechen einer Hörprobe.

Mit Ablauf der Zeit stoppt die Musik (`MainActivity.timeUp`), auch wenn schon geraten wurde; „Weiter“ spielt sie fort. Fremde Musik-Apps bekommen die Pause-Taste und, falls sie nicht reagieren, wird ihnen der Ton entzogen.

## Musikrichtungen und Karneval

`genres-holen.py` schreibt zu jeder Karte Apples Musikrichtung nach `assets/genres.json` (Buchstaben: `Genre.java`). Im Spielprofil sind mehrere wählbar; die Lieder kommen dann aus allen Ausgaben. Die Ausgabe „Kölner Karneval“ gibt es nicht zu kaufen: 62 eigene Karten (`karneval/…` in `karten.json`, von Hand zusammengestellt, Jahre aus Apples Angebot und bekannten Diskografien) und 5 aus der Schlagerparty, alle von Kölner Bands. Für die eigenen fehlen YouTube-Links, dort läuft die Hörprobe.

## Partie mit Punkten

Spielen ohne Karten und Münzen, auf Wunsch mit eigenen: Wer dran ist, zieht ein Zufallslied oder scannt eine Karte (`Party.java` Regeln und Spielstand, `PartyView.java` Oberfläche). Alle bekommen eine Startkarte und zwei Münzen; Stelle in der Zeitreihe antippen, danach ist der ganze Bildschirm zehn Sekunden lang ein Buzzer mit einem Farbfeld je Person (`Buzzer.java`). Der erste Schlag zählt, alles andere ist gesperrt; bezahlt wird erst mit der gewählten Stelle. „Auflösen“ braucht langes Drücken. Hat jemand zehn Karten, wird die Runde noch zu Ende gespielt, dann gewinnt, wer die meisten hat (Gleichstand: Münzen, sonst gemeinsam). „Weiterspielen“ hebt das Ziel für alle um fünf Karten. Der Spielstand übersteht einen Neustart. „Partie löschen“ verwirft ihn nach einer Rückfrage, in der Partie oder über „Partie fortsetzen“. Woraus gezogen wird, lässt sich beim Anlegen und vor jedem Lied ändern. „Kein Veto, weiter“ beendet die Buzzer-Zeit sofort.

Beim Auflösen zeigt `SongCard.judge` das Urteil: grüner Haken mit Konfetti, pinkes Kreuz mit Wackeln oder orange, wenn ein Veto die Karte holt; danach bleibt es als Siegel in der Ecke. `Ceremony.java` ist die Siegerehrung: eine von vier Shows (Vorhang, Plattenrennen, Rampenlicht, Umschlag, nie zweimal dieselbe hintereinander), dann Treppchen, zu jeder Person ein Spruch (`Ceremony.jokes`, oft passend zum Spielstand) und eins von drei Finalen.

### Generationen

`Filter.java`: Welche Lieder jemand bekommt. Voreinstellungen: Babyboomer nur bis 2010, X nur bis 2015, Y und Z alle. Alpha (ab 2013 geboren) bekommt eine kleine Auswahl sehr bekannter Lieder aus allen Jahrzehnten (`assets/kinder.json`, von Hand zusammengestellt, unabhängig von der gewählten Ausgabe), möglichst mit zehn Jahren Abstand zu allen Karten, die das Kind schon hat (`Deck.pick`), notfalls weniger. Im Spielprofil (`askProfile`) steht beides zusammen: Generation wählen oder Regler für ältestes und neuestes Jahr, Abstand und bekannte Hits schieben. Dazu je Person die Karten bis zum Sieg (3 bis 15, sonst 10). Die Siegerehrung ordnet danach, wem am wenigsten Karten fehlen.

Gewählt wird neben dem Namen oder in der Partie über den violetten Knopf bzw. das Namensfeld; gilt ab dem nächsten Lied, auch für gekaufte Karten. Sind die erlaubten Lieder durch, beginnen sie von vorn; passt in der Ausgabe gar keins, gelten alle. Vorgeladen wird passend zu denen, die als Nächste dran sind.

## Störungen

Klappt etwas nicht, nennt die App immer Grund und Lösung. Alle Störungen beim Spielen stehen in `Trouble.java`; der Knopf „Was tun?“ öffnet die Erklärung, dort lässt sich auch ein Bericht zum Weiterschicken kopieren (ohne Songtitel). Neue Fehlermeldungen gehören dorthin.

## Bildschirm drehen und Tablets

Die App dreht sich mit, wenn das automatische Drehen am Gerät an ist. `GameLayout.java` ordnet Karte und Bedienung nach der Form der Fläche: hochkant untereinander, quer nebeneinander; wird es eng, schrumpft die Bedienung (`Shrink.java`), und Zeitreihe und Punktestände brechen in eine neue Zeile um (`Flow.java`). `Screen.java` vergrößert auf Tablets die ganze Oberfläche bis zum 1,6-Fachen. In der Partie liegt die Zeitreihe (`Timeline.java`) als eigener Streifen über der ganzen Breite; die Kärtchen richten sich nach dem Platz, nicht nach der eingestellten Schriftgröße. Beim Drehen wird nichts neu gestartet, Lied und Partie laufen weiter. Nur während des Buzzers ist das Drehen gesperrt, damit die Farbfelder nicht springen.

**Große Knöpfe:** Das Gerät liegt in der Tischmitte, alle sollen treffen. `Shrink.java` lässt Knöpfe in freien Platz wachsen (`R.id.grow`: 0 gar nicht, 2 die wichtigste Aktion). In der Zeitreihe zählt ein Tipp für die nächstgelegene Stelle (`Timeline.nearest`).

**Vergrößerte Schrift oder Anzeige:** Nichts darf abgeschnitten sein, weder hochkant noch quer. `Screen.java` sorgt für mindestens 360 dp Breite und begrenzt die Schriftvergrößerung im Spiel auf 1,15, in der Anleitung auf 2. Die Tests `…SchneidetNichtsAb` prüfen das in jeder Phase einer Partie.

Auf Tablets vergrößert `Screen.java` die Dichte. `MainActivity.getResources()` rechnet dabei die Bildschirmgröße mit um, sonst werden Dialoge breiter als der Bildschirm. Nur im Emulator oder auf dem Gerät zu sehen, nicht in den Testbildern.

## Ideen-Pinnwand

`Ideas.java`: gemeinsame Wand für alle mit der App. Die Zettel liegen in einem kleinen Speicher unter `kartendreher-ideen.higgsfield.app` (Higgsfield-Website „kartendreher-ideen“, Cloudflare Worker mit D1-Datenbank; Kopie des Quelltexts in `pinnwand/`). Jede App hat eine zufällige Kennung, gespeichert wird nur deren Hash; abnehmen kann nur das Handy, das den Zettel angepinnt hat. Grenzen: 300 Zeichen, 20 Zettel je Handy und Stunde, 200 am Tag, 500 insgesamt. Lesen kann jeder, der die Adresse kennt.

## Neue Versionen

Beim Start, bei jedem Zurückkommen (höchstens einmal je Minute) und alle fünf Minuten, solange sie offen ist, fragt die App GitHub nach dem neuesten Stand des Arbeitszweigs (sonst nimmt sie den bis zu fünf Minuten alten Zweig) und liest `download/version.json` (erst auf `main`, dann auf dem Arbeitszweig) und bietet „Jetzt aktualisieren“ an (`Update.java`). In der Partie geschieht das nur zwischen zwei Liedern. Nach dem Update erinnert `Update.remindLock` auf Samsung-Geräten mit „Automatischer Sperre“ daran, sie wieder einzuschalten. Danach bleibt der Knopf „Update laden“; „Anleitung“ → „Nach Update suchen“ antwortet immer, auch ohne Verbindung. Neue Version: erst nach neuen deutschen Ausgaben sehen (`neue-ausgaben.py`, siehe oben), dann `versionCode` erhöhen, bauen, `download/kartendreher-<versionCode>.apk` ablegen (die vorige behalten, ältere löschen: GitHub liefert `version.json` einige Minuten verzögert) und `version.json` anpassen (`notes` steht im Dialog). Alle APKs müssen mit demselben Schlüssel unterschrieben sein, sonst lehnt Android das Update ab. Ab Android 12 installiert sich das Update ohne weitere Nachfrage, solange `targetSdk` für das Handy neu genug ist. Der Schlüssel gehört nicht ins Projekt.

## Anleitung

Sechs Kapitel als PDF und Video in `anleitung/`. In der App stehen dieselben Kapitel hinter dem Knopf „Anleitung“ (`HelpActivity`, `assets/anleitung/`, `res/raw/kapitel*.mp4`). Installation: Android 14; Samsung-Menüs, Download und Spieltisch sind nachgezeichnet. Sprecherstimme: Supertonic 3 (Stimme 1).
