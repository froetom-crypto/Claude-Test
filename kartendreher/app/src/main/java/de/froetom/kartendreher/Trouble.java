package de.froetom.kartendreher;

/** Eine Störung in einfachen Worten: was los ist, warum, und wie man sie behebt. */
final class Trouble {
    final String brief, why, fix;
    String label; // Knopf, der bei der Lösung hilft, oder null
    Runnable go;

    Trouble(String brief, String why, String... steps) {
        this.brief = brief;
        this.why = why;
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < steps.length; i++) s.append(i == 0 ? "" : "\n").append(steps.length == 1 ? "" : (i + 1) + ". ").append(steps[i]);
        fix = s.toString();
    }

    Trouble with(String label, Runnable go) {
        this.label = label;
        this.go = go;
        return this;
    }

    String text() {
        return "Grund\n" + why + "\n\nSo behebst du es\n" + fix;
    }

    static Trouble offline() {
        return new Trouble("Kein Internet.", "Das Gerät ist gerade nicht mit dem Internet verbunden. Lieder kommen aus dem Netz.",
                "Schalte WLAN oder mobile Daten ein.", "Prüfe, ob der Flugmodus aus ist.", "Versuch es noch einmal.");
    }

    static Trouble noCode() {
        return new Trouble("Das ist kein Karten-Code.", "Der gescannte Code gehört nicht zu einer Hitster-Karte.",
                "Dreh die Karte auf die Seite mit dem QR-Code.", "Halte nur diesen einen Code ins Bild.", "Scanne noch einmal.");
    }

    static Trouble unknownCard(int number, String edition) {
        return new Trouble("Karte " + number + " der Ausgabe „" + edition + "“ ist nicht in der Liste.",
                "Die App kennt nur bestimmte deutsche Ausgaben. Diese hier fehlt noch, zum Beispiel weil sie neu oder aus einem anderen Land ist. Jede Woche wird nach neuen deutschen Ausgaben gesucht. Geprüfte kommen mit einem Update dazu.",
                "Prüfe, ob es eine neue Version der App gibt: App ganz schließen und wieder öffnen.",
                "Nimm solange eine andere Karte oder „Zufallskarte“.",
                "Wünsch dir die Ausgabe über „Ideen“ auf der Startseite.");
    }

    static Trouble noClip() {
        return new Trouble("Dieses Lied gibt es nicht als Hörprobe.", "Für einzelne Lieder stellt Apple keine Hörprobe bereit.",
                "Lege die Karte zur Seite und nimm eine andere.", "Oder wähle unten einen Dienst mit ganzen Songs, zum Beispiel YouTube Music.");
    }

    static Trouble clipFailed() {
        return new Trouble("Das Lied lädt gerade nicht.", "Die Hörprobe kam nicht rechtzeitig an. Meist ist das Internet zu langsam, selten ist der Dienst gestört.",
                "Tippe auf „Noch einmal versuchen“.", "Geh näher an den WLAN-Router oder wechsle zu mobilen Daten.", "Klappt es weiter nicht, nimm ein anderes Lied.");
    }

    static Trouble noCamera() {
        return new Trouble("Die Kamera ist nicht erlaubt.", "Zum Scannen braucht der Kartendreher die Kamera. Diese Erlaubnis fehlt.",
                "Tippe unten auf „Einstellungen“.", "Öffne „Berechtigungen“, dann „Kamera“, und wähle „Zugriff nur während der Nutzung der App zulassen“.",
                "Komm zurück und scanne noch einmal.");
    }

    static Trouble noReturn() {
        return new Trouble("Es fehlt noch eine Erlaubnis.", "Beim Starten öffnet sich kurz die Musik-App. Ohne die Erlaubnis „Über anderen Apps einblenden“ stünde dort der Titel und der Kartendreher käme nicht von selbst zurück.",
                "Tippe unten auf „Erlauben“.", "Schalte den Schalter für den Kartendreher ein.", "Komm zurück und scanne die Karte neu.");
    }

    static Trouble noLink(Service s) {
        return new Trouble("Für dieses Lied fehlt der Link zu " + s.label + ".", "Zu einzelnen Karten ist dort kein passendes Lied bekannt. Deshalb läuft die Hörprobe.",
                "Du musst nichts tun. Beim nächsten Lied läuft wieder der ganze Song.");
    }

    static Trouble notStarted(Service s) {
        return new Trouble(s.label + " hat den Song nicht gestartet.",
                "Die App wurde geöffnet, aber es kam kein Ton. Meist fehlt dort die Anmeldung, oder ein Hinweis der App wartet auf eine Antwort. Deshalb läuft die Hörprobe.",
                "Öffne die App und melde dich an.",
                "Schließe dort alle offenen Hinweise und Angebote.",
                "Spiel dort selbst ein Lied ab. " + (s == Service.YTMUSIC ? "Kommt Werbung, warte sie ab." : "Geht das nicht, fehlt meist ein Abo."),
                "Komm zurück und nimm die nächste Karte.");
    }

    static Trouble silent(Service s) {
        return new Trouble(s.label + " spielt im Hintergrund nicht weiter.",
                (s == Service.YTMUSIC ? "Ohne YouTube Music Premium stoppt die Musik auf manchen Geräten, sobald eine andere App vorne ist."
                        : "Ohne Abo stoppt die App oft, sobald eine andere App vorne ist.") + " Deshalb läuft die Hörprobe.",
                "Mit Abo: Prüfe, ob du in der App mit dem richtigen Konto angemeldet bist.",
                "Stelle den Akku-Verbrauch der App auf „Nicht eingeschränkt“: Einstellungen, Apps, " + s.label.replace("-App", "").replace('-', ' ') + ", Akku.",
                "Ohne Abo: Wähle unten „Hörprobe“. Sie geht immer und kostet nichts.");
    }

    static Trouble qobuzLogin() {
        return new Trouble("Für ganze Songs bei Qobuz anmelden.", "Du bist im Kartendreher noch nicht bei Qobuz angemeldet, oder die Anmeldung ist abgelaufen. Deshalb läuft die Hörprobe.",
                "Tippe unten auf „Qobuz öffnen“.", "Melde dich mit E-Mail und Passwort an. Google und Facebook gehen hier nicht.",
                "Geh zurück zum Spiel und nimm die nächste Karte.");
    }

    static Trouble qobuzMissing() {
        return new Trouble("Bei Qobuz nicht gefunden.", "Qobuz hat dieses Lied nicht im Angebot oder führt es unter einem anderen Namen. Deshalb läuft die Hörprobe.",
                "Du musst nichts tun. Beim nächsten Lied sucht die App wieder bei Qobuz.");
    }

    static Trouble qobuzFailed() {
        return new Trouble("Bei Qobuz nicht gestartet.", "Das Lied wurde gefunden, aber es kam kein Ton. Meist fehlt ein gültiges Abo, oder Qobuz läuft schon auf einem anderen Gerät. Deshalb läuft die Hörprobe.",
                "Stoppe Qobuz auf anderen Geräten.", "Tippe unten auf „Qobuz öffnen“ und spiel dort selbst ein Lied ab. Kommt ein Hinweis zum Abo, ist das der Grund.",
                "Geh zurück zum Spiel und nimm die nächste Karte.");
    }

    static Trouble qobuzSilent() {
        return new Trouble("Qobuz antwortet nicht.", "Die Seite von Qobuz lädt nicht. Das Internet ist zu langsam, oder Qobuz ist gestört. Deshalb läuft die Hörprobe.",
                "Prüfe das WLAN.", "Schließe die App ganz und öffne sie neu.", "Hilft das nicht, wähle solange „Hörprobe“.");
    }

    static Trouble mute() {
        return new Trouble("Die Medienlautstärke ist auf 0.", "Das Lied läuft, aber das Gerät ist stumm.",
                "Drücke die Lauter-Taste, während das Lied läuft.", "Ist weiter nichts zu hören, prüfe, ob Kopfhörer oder ein Lautsprecher verbunden sind.");
    }

    static Trouble noStore(String name) {
        return new Trouble("Der Play Store ließ sich nicht öffnen.", "Auf diesem Gerät fehlt der Play Store, oder er ist abgeschaltet.",
                "Öffne den App-Store deines Geräts selbst.", "Suche dort nach „" + name.replace("-App", "").replace('-', ' ') + "“ und installiere die App.", "Oder wähle „Hörprobe“. Sie geht ohne weitere App.");
    }
}
