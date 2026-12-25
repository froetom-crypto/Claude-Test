package de.froetom.kartendreher;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Wie gut passt ein Listeneintrag einer Musik-App zum gesuchten Song? Gleiche Idee wie score() in driver.js. */
final class Match {
    private static final Set<String> FILLER = set("and", "und", "the", "feat", "ft");
    private static final Set<String> VERSIONS = set("karaoke", "tribute", "cover", "covers", "instrumental", "live",
            "remix", "originally", "style", "acoustic");
    private static final Set<String> OTHER_KIND = set("album", "albums", "playlist", "ep", "podcast",
            "station", "sender", "video", "kunstler", "profil");
    private static final Set<String> SONG = set("song", "songs", "titel", "track", "lied");
    /** Knöpfe neben dem Song, z. B. „Mehr Optionen für …“. */
    private static final Set<String> SIDE_BUTTON = set("optionen", "options", "option", "menu", "teilen", "share",
            "hinzufugen", "add", "speichern", "save", "download", "herunterladen", "entfernen", "remove", "favoriten");

    private Match() { }

    private static Set<String> set(String... w) {
        return new HashSet<>(Arrays.asList(w));
    }

    static String norm(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace("ß", "ss"), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replaceAll("['’`´.]", "").replace("&", " and ")
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static Set<String> words(String s) {
        Set<String> w = new LinkedHashSet<>(Arrays.asList(norm(s).split(" ")));
        w.removeAll(FILLER);
        w.remove("");
        return w;
    }

    private static double share(Set<String> need, Set<String> have) {
        if (need.isEmpty()) return 1;
        int n = 0;
        for (String w : need) if (have.contains(w)) n++;
        return (double) n / need.size();
    }

    private static int extra(Set<String> words, Set<String> have, Set<String> wanted) {
        int n = 0;
        for (String w : words) if (have.contains(w) && !wanted.contains(w)) n++;
        return n;
    }

    /** 0 = passt nicht, um 1 = passt. */
    static double score(String text, String artist, String title) {
        Set<String> have = words(text);
        String core = title.replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " ").replaceAll("\\s+-\\s+.*$", "").trim();
        double t = share(words(core.isEmpty() ? title : core), have);
        String first = artist.split("(?i),|&|\\bfeat\\.?|\\bft\\.?")[0];
        double a = Math.max(share(words(artist), have), share(words(first), have));
        if (t < 0.7 || a < 0.5) return 0;
        Set<String> wanted = words(artist + " " + title);
        if (extra(SIDE_BUTTON, have, wanted) > 0) return 0;
        if (norm(text).equals(norm(Service.query(artist, title)))) return 0; // das Suchfeld selbst
        double s = t * 0.6 + a * 0.4 - 0.25 * extra(VERSIONS, have, wanted) - 0.45 * extra(OTHER_KIND, have, wanted);
        return extra(SONG, have, wanted) > 0 ? s + 0.1 : s;
    }

    /** Index des besten Eintrags oder -1. Bei Gleichstand gewinnt der obere. */
    static int best(List<String> texts, String artist, String title) {
        int best = -1;
        double top = 0.6;
        for (int i = 0; i < texts.size(); i++) {
            double s = score(texts.get(i), artist, title);
            if (s > top + 1e-9) {
                top = s;
                best = i;
            }
        }
        return best;
    }

    static boolean isPlayButton(String text) {
        return norm(text).matches("(play|abspielen|wiedergeben|wiedergabe|wiedergabe starten|titel abspielen|play song)");
    }
}
