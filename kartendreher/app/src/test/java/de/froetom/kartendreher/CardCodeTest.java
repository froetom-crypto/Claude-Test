package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CardCodeTest {
    private static void check(String text, String edition, int number) {
        CardCode c = CardCode.parse(text);
        assertEquals(edition, c.edition);
        assertEquals(number, c.number);
    }

    @Test public void originalAusgabe() {
        check("https://www.hitstergame.com/de/00123", "de", 123);
        check("http://hitstergame.com/DE/7/", "de", 7);
        check("www.hitstergame.com/de/00308?x=1", "de", 308);
    }

    @Test public void andereAusgabenWerdenUnterschieden() {
        check("https://www.hitstergame.com/de/aaaa0012/00237", "de-aaaa0012", 237);
        check("https://www.hitstergame.com/de-aaaa0012/237", "de-aaaa0012", 237);
    }

    @Test public void fremdeCodes() {
        assertNull(CardCode.parse(null));
        assertNull(CardCode.parse("https://example.com/de/00123"));
        assertNull(CardCode.parse("https://www.hitstergame.com/de-de/faq"));
        assertNull(CardCode.parse("https://evil.com/?u=www.hitstergame.com/de/1"));
    }

    @Test public void wackenCodesFuehrenZurKarte() throws Exception {
        codesLeadToCards("0080", 320);
    }

    @Test public void refreshCodesFuehrenZurKarte() throws Exception {
        codesLeadToCards("0075", 308);
    }

    /** Jeder QR-Code der Ausgabe: malen, lesen, Karte finden. */
    private static void codesLeadToCards(String edition, int count) throws Exception {
        java.util.Set<Integer> known = new java.util.HashSet<>();
        for (String line : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("src/main/assets/karten.json")))
            if (line.startsWith("[\"de-aaaa" + edition + "\", ")) known.add(Integer.parseInt(line.split(", ")[1]));
        assertEquals(count, known.size());
        for (int n = 1; n <= count; n++) {
            String url = String.format("https://www.hitstergame.com/de/aaaa%s/%05d", edition, n);
            com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter().encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 400, 400);
            // Wie die Kamera mehrere leicht verschiedene Bilder: an einem einzelnen scheitert zxing bei wenigen Nummern
            String read = null;
            for (int tilt : new int[] {0, 3, 8}) if (read == null) read = read(m, tilt);
            assertEquals(url, read);
            CardCode c = CardCode.parse(read);
            assertEquals("de-aaaa" + edition, c.edition);
            assertTrue(known.contains(c.number) && c.number == n);
        }
        assertEquals("de-aaaa0026", CardCode.parse("https://www.hitstergame.com/de/aaaa0027/00001").edition);
    }

    /** Liest den um einige Grad gedrehten Code; null, wenn das nicht gelingt. */
    private static String read(com.google.zxing.common.BitMatrix m, int degrees) {
        double cos = Math.cos(Math.toRadians(degrees)), sin = Math.sin(Math.toRadians(degrees));
        int[] pixels = new int[400 * 400];
        for (int i = 0; i < pixels.length; i++) {
            int x = i % 400 - 200, y = i / 400 - 200, u = (int) Math.round(x * cos - y * sin) + 200, v = (int) Math.round(x * sin + y * cos) + 200;
            pixels[i] = u >= 0 && v >= 0 && u < 400 && v < 400 && m.get(u, v) ? 0xff000000 : 0xffffffff;
        }
        try {
            return new com.google.zxing.qrcode.QRCodeReader().decode(new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(new com.google.zxing.RGBLuminanceSource(400, 400, pixels)))).getText();
        } catch (com.google.zxing.ReaderException e) {
            return null;
        }
    }
}
