package de.froetom.kartendreher;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Inhalt eines Karten-QR-Codes, z. B. https://www.hitstergame.com/de/00123 oder .../de/aaaa0012/00123. */
final class CardCode {
    private static final Pattern URL = Pattern.compile(
            "^(?:https?://)?(?:www\\.)?hitstergame\\.com/([a-z]{2}(?:[-/][a-z0-9]+)*)/(\\d{1,6})/?(?:[?#].*)?$",
            Pattern.CASE_INSENSITIVE);

    final String edition;
    final int number;

    private CardCode(String edition, int number) {
        this.edition = edition;
        this.number = number;
    }

    /** null, wenn der Text kein Karten-Code ist. */
    static CardCode parse(String text) {
        if (text == null) return null;
        Matcher m = URL.matcher(text.trim());
        if (!m.matches()) return null;
        String edition = m.group(1).toLowerCase(Locale.ROOT).replace('/', '-');
        // Dieselbe Filmmusik-Erweiterung gibt es mit zwei Kennungen
        return new CardCode("de-aaaa0027".equals(edition) ? "de-aaaa0026" : edition, Integer.parseInt(m.group(2)));
    }
}
