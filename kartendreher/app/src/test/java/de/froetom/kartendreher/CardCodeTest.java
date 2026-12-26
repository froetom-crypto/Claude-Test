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

    /** Jeder QR-Code der Wacken-Ausgabe: malen, lesen, Karte finden. */
    @Test public void wackenCodesFuehrenZurKarte() throws Exception {
        java.util.Set<Integer> known = new java.util.HashSet<>();
        for (String line : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("src/main/assets/karten.json")))
            if (line.startsWith("[\"de-aaaa0080\", ")) known.add(Integer.parseInt(line.split(", ")[1]));
        assertEquals(320, known.size());
        for (int n = 1; n <= 320; n++) {
            String url = String.format("https://www.hitstergame.com/de/aaaa0080/%05d", n);
            com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter().encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 120, 120);
            int[] pixels = new int[120 * 120];
            for (int i = 0; i < pixels.length; i++) pixels[i] = m.get(i % 120, i / 120) ? 0xff000000 : 0xffffffff;
            String read = new com.google.zxing.qrcode.QRCodeReader().decode(new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(new com.google.zxing.RGBLuminanceSource(120, 120, pixels)))).getText();
            CardCode c = CardCode.parse(read);
            assertEquals("de-aaaa0080", c.edition);
            assertTrue(known.contains(c.number) && c.number == n);
        }
        assertEquals("de-aaaa0026", CardCode.parse("https://www.hitstergame.com/de/aaaa0027/00001").edition);
    }
}
