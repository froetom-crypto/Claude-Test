package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MatchTest {
    @Test public void originalVorKaraokeUndLive() {
        assertEquals(2, Match.best(Arrays.asList("Dancing Queen (Karaoke)\nABBA Tribute", "Waterloo\nABBA",
                "Dancing Queen\nABBA", "Dancing Queen (Live)\nABBA"), "ABBA", "Dancing Queen"));
        assertEquals(-1, Match.best(Arrays.asList("Jolene\nUnbekannte Band"), "Dolly Parton", "Jolene"));
    }

    @Test public void andereSchreibweiseDesInterpreten() {
        assertEquals(0, Match.best(Arrays.asList("Flugzeuge im Bauch (Radio Mix)\nOli.P"), "Oli. P", "Flugzeuge im Bauch - Radio Mix"));
    }

    @Test public void filmkarteFindetDenSongInKlammern() {
        assertEquals(0, Match.best(Arrays.asList("City of Stars\nRyan Gosling & Emma Stone"), "Ryan Gosling, Emma Stone", "La La Land (City Of Stars)"));
        assertEquals("Ryan Gosling City Of Stars", Match.simpleQuery("Ryan Gosling, Emma Stone", "La La Land (City Of Stars)"));
    }

    @Test public void jedeKarteErkenntSichSelbst() throws Exception {
        JSONArray all = new JSONArray(new String(Files.readAllBytes(Paths.get("src/main/assets/karten.json")), "UTF-8"));
        for (int i = 0; i < all.length(); i++) {
            JSONArray c = all.getJSONArray(i);
            assertTrue(c.toString(), Match.score(c.getString(3) + "\n" + c.getString(2), c.getString(2), c.getString(3)) > 0.99);
        }
    }
}
