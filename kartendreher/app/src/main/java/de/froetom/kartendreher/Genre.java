package de.froetom.kartendreher;

import java.util.LinkedHashMap;
import java.util.Map;

/** Musikrichtungen zum Auswählen. Welche Karte wozu gehört, steht in assets/genres.json (genres-holen.py). */
final class Genre {
    static final String CARNIVAL = "K";
    static final Map<String, String> NAMES = new LinkedHashMap<>();
    static {
        NAMES.put("P", "Pop");
        NAMES.put("R", "Rock");
        NAMES.put("M", "Hard Rock & Metal");
        NAMES.put("H", "Hip-Hop & Rap");
        NAMES.put("D", "Dance & Disco");
        NAMES.put("S", "Soul & R&B");
        NAMES.put("V", "Schlager");
        NAMES.put("K", "Karneval");
        NAMES.put("L", "Latin & Reggae");
        NAMES.put("F", "Film & Musical");
        NAMES.put("W", "Weihnachten");
        NAMES.put("X", "Country, Jazz & mehr");
    }

    private Genre() { }

    /** Hat die Karte mindestens eine der gewünschten Richtungen? */
    static boolean match(String card, String wanted) {
        for (int i = 0; i < wanted.length(); i++) if (card.indexOf(wanted.charAt(i)) >= 0) return true;
        return false;
    }

    /** z. B. „Rock +1“ */
    static String brief(String letters) {
        return NAMES.get(letters.substring(0, 1)) + (letters.length() > 1 ? " +" + (letters.length() - 1) : "");
    }

    static String all(String letters) {
        StringBuilder s = new StringBuilder();
        // Nicht split(""): Android 8 liefert dabei vorn einen leeren Eintrag
        for (int i = 0; i < letters.length(); i++) s.append(i == 0 ? "" : ", ").append(NAMES.get(letters.substring(i, i + 1)));
        return s.toString();
    }
}
