package de.froetom.kartendreher;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Wie gut passt ein Suchtreffer zum Song der Karte? Gleiche Regeln wie assets/match.js. */
final class Match {
    private static final Set<String> FILLER = new HashSet<>(Arrays.asList("and", "und", "the", "feat", "ft"));
    private static final List<String> VERSIONS = Arrays.asList("karaoke", "tribute", "cover", "covers", "instrumental",
            "live", "remix", "originally", "style", "acoustic");
    private static final Pattern BRACKETS = Pattern.compile("\\(([^)]+)\\)");
    private static final Pattern ADDITION = Pattern.compile("(?i)radio|edit|version|remix|live|remaster|mix|feat|ft\\b");

    private Match() { }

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
        int n = 0;
        for (String w : need) if (have.contains(w)) n++;
        return need.isEmpty() ? 0 : (double) n / need.size();
    }

    static String core(String title) {
        String c = title.replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " ").replaceAll("\\s+-\\s+.*$", "").trim();
        return c.isEmpty() ? title : c;
    }

    /** Filmkarten heißen „Film (Songtitel)“: Der Teil in Klammern zählt auch, außer es ist nur ein Zusatz. */
    static String inner(String title) {
        Matcher m = BRACKETS.matcher(title);
        return m.find() && !ADDITION.matcher(m.group(1)).find() ? m.group(1) : "";
    }

    static String first(String artist) {
        String[] p = artist.split("(?i),|&|\\bfeat\\.?|\\bft\\.?");
        return p.length == 0 ? artist : p[0];
    }

    /** „Oli. P“ und „Oli.P“ sind derselbe Interpret. */
    private static boolean sameJoined(String artist, String text) {
        String a = norm(artist).replace(" ", "");
        return a.length() > 3 && norm(text).replace(" ", "").contains(a);
    }

    /** 0 = passt nicht, um 1 = passt. */
    static double score(String text, String artist, String title) {
        Set<String> have = words(text);
        double t = Math.max(share(words(core(title)), have), share(words(inner(title)), have));
        double a = Math.max(share(words(artist), have), share(words(first(artist)), have));
        if (sameJoined(artist, text)) a = 1;
        if (t < 0.7 || a < 0.5) return 0;
        Set<String> wanted = words(artist + " " + title);
        double s = t * 0.6 + a * 0.4;
        for (String v : VERSIONS) if (have.contains(v) && !wanted.contains(v)) s -= 0.25;
        return s;
    }

    /** Index des besten Treffers oder -1. Bei Gleichstand gewinnt der obere. */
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

    private static String clean(String s) {
        return s.replaceAll("[()\\[\\]\"/]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Suchtext ohne Zusätze wie „- 2019 Remaster“ und „(feat. X)“. */
    static String query(String artist, String title) {
        return clean(artist + " " + title.replaceAll("\\s+-\\s+.*$", "").replaceAll("(?i)[(\\[](feat|ft)\\.?[^)\\]]*[)\\]]", ""));
    }

    static String simpleQuery(String artist, String title) {
        String i = inner(title);
        return clean(first(artist) + " " + (i.isEmpty() ? core(title) : i));
    }
}
