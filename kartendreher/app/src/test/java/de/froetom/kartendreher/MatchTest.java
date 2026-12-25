package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MatchTest {
    @Test public void nimmtDenSongUndNichtsDaneben() {
        List<String> screen = Arrays.asList(
                "Dolly Parton Jolene",                      // Suchfeld
                "Dolly Parton\nKünstler*in",
                "Jolene\nAlbum • Dolly Parton",
                "Mehr Optionen für Jolene von Dolly Parton",
                "Jolene (Live)\nSong • Dolly Parton",
                "Jolene\nSong • Dolly Parton",
                "Jolene\nSong • Jemand Anderes");
        assertEquals(5, Match.best(screen, "Dolly Parton", "Jolene"));
        assertEquals(0, Match.best(Arrays.asList("Jolene - Radio Edit\nDolly Parton"), "Dolly Parton", "Jolene"));
        assertEquals(-1, Match.best(screen.subList(0, 4), "Dolly Parton", "Jolene"));
    }

    @Test public void playKnopf() {
        assertTrue(Match.isPlayButton("Abspielen"));
        assertTrue(Match.isPlayButton("Play"));
        assertFalse(Match.isPlayButton("Playlist"));
        assertFalse(Match.isPlayButton("Pause"));
    }

    @Test public void jedeKarteErkenntIhreZeile() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/karten.json")), StandardCharsets.UTF_8);
        String str = "\"((?:[^\"\\\\]|\\\\.)*)\"";
        Matcher m = Pattern.compile("\\[" + str + ", (\\d+), " + str + ", " + str + ", " + str + "\\]").matcher(json);
        List<String> bad = new ArrayList<>();
        int n = 0;
        while (m.find()) {
            n++;
            String artist = m.group(3).replace("\\", ""), title = m.group(4).replace("\\", "");
            if (Match.best(Arrays.asList(title + "\nSong • " + artist), artist, title) != 0) bad.add(artist + " | " + title);
        }
        assertEquals(3036, n);
        assertEquals(new ArrayList<>(), bad);
    }
}
