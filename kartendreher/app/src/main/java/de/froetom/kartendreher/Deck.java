package de.froetom.kartendreher;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Zufallskarten: alles gemischt oder ein Spiel mit beliebigen Erweiterungen. Gezogene Karten kommen erst wieder, wenn alle dran waren. */
final class Deck {
    static final String ALL = "alle", NONE = "keins", CARNIVAL = "karneval", MEMES = "memes"; // Karneval: eigene Karten und passende aus anderen Ausgaben
    static final Map<String, String> GAMES = new LinkedHashMap<>(); // Kürzel im QR-Code → Name
    static final Map<String, String> EXTRAS = new LinkedHashMap<>();
    static {
        if (BuildConfig.MEMES) GAMES.put(MEMES, "Meme-Hits");
        GAMES.put("de", "Original");
        GAMES.put("de-aaaa0054", "Platinum Edition");
        GAMES.put("de-aaaa0039", "Rock");
        GAMES.put("de-aaaa0080", "Wacken");
        GAMES.put("de-aaaa0040", "Celebration");
        GAMES.put("de-aaaa0007", "Schlagerparty");
        GAMES.put(CARNIVAL, "Kölner Karneval");
        GAMES.put("de-aaaa0012", "Summer Party");
        GAMES.put("de-aaaa0015", "Guilty Pleasures");
        GAMES.put("de-aaaa0019", "Bingo");
        EXTRAS.put("de-aaaa0042", "Christmas");
        EXTRAS.put("de-aaaa0026", "Movies & TV");
        EXTRAS.put("de-aaaa0025", "Bayern 1");
    }

    private final SharedPreferences prefs;
    private final Random random = new Random();
    private final Set<String> drawn; // auch nach einem Neustart kommt erst einmal nichts doppelt
    private final List<Next> queue = new ArrayList<>();
    ToIntFunction<String> year = key -> 0;
    /** Sehr bekannte Lieder, bei denen man die Zeit gut heraushört. */
    Set<String> easy = new HashSet<>();
    Set<String> memes = new HashSet<>(); // nur in der Meme-Ausgabe
    Map<String, String> genres = new HashMap<>(); // Karte → Buchstaben, siehe Genre

    private static Filter filter(Party.Player p) {
        return p == null ? Filter.ALL : p.filter;
    }

    /** Jahre bis zur nächsten Karte in der Zeitreihe, höchstens so viele wie gewünscht. */
    private int gap(String key, Party.Player p) {
        int gap = filter(p).gap;
        if (gap > 0) for (int y : p.years) gap = Math.min(gap, Math.abs(y - year.applyAsInt(key)));
        return gap;
    }

    /** Unter diesem Abstand kommt lieber ein bekanntes Lied noch einmal. */
    private static int near(Filter f) {
        return (f.gap * 3 + 4) / 5;
    }

    private final class Next {
        final String key;
        final Filter filter;
        final int gap; // mehr Abstand war beim Auslosen nicht zu haben

        Next(String key, Party.Player p) {
            this.key = key;
            filter = filter(p);
            gap = Math.min(near(filter), gap(key, p));
        }

        boolean fits(Party.Player p) {
            return filter.equals(filter(p)) && gap(key, p) >= gap;
        }
    }

    String game;
    Set<String> extras;

    Deck(SharedPreferences prefs) {
        this.prefs = prefs;
        drawn = new HashSet<>(prefs.getStringSet("drawn", new HashSet<>()));
        game = prefs.getString("game", BuildConfig.MEMES ? MEMES : "de");
        extras = new HashSet<>(prefs.getStringSet("extras", new HashSet<>()));
    }

    void choose(String game, Set<String> extras) {
        this.game = game;
        this.extras = new HashSet<>(extras);
        queue.clear();
        prefs.edit().putString("game", game).putStringSet("extras", this.extras).apply();
    }

    /** z. B. „Rock + Christmas“ */
    String label() {
        List<String> names = new ArrayList<>();
        if (ALL.equals(game)) return "Alles gemischt";
        if (GAMES.containsKey(game)) names.add(GAMES.get(game));
        for (Map.Entry<String, String> e : EXTRAS.entrySet()) if (extras.contains(e.getKey())) names.add(e.getValue());
        return String.join(" + ", names);
    }

    /** Passt auf den Knopf, z. B. „Rock +2“ */
    String shortLabel() {
        String[] names = label().split(" \\+ ");
        return names.length == 1 ? names[0] : names[0] + " +" + (names.length - 1);
    }

    private boolean contains(String key) {
        String edition = key.substring(0, key.indexOf('/'));
        if (CARNIVAL.equals(game) && Genre.match(genre(key), Genre.CARNIVAL)) return true;
        if (MEMES.equals(game) && memes.contains(key)) return true;
        return edition.equals(game) || extras.contains(edition) || ALL.equals(game);
    }

    /** Die nächsten Karten, schon ausgelost, damit ihre Lieder im Voraus laden können. turns: wer der Reihe nach dran ist, null = ohne Partie. */
    List<String> upcoming(Set<String> withSong, List<Party.Player> turns) {
        List<Party.Player> open = new ArrayList<>(turns);
        queue.removeIf(n -> { // passt zu niemandem mehr, der bald dran ist
            for (int i = 0; i < open.size(); i++) if (n.fits(open.get(i))) {
                open.remove(i);
                return false;
            }
            return true;
        });
        for (Party.Player p : open) {
            String key = pick(withSong, p);
            if (key != null) queue.add(new Next(key, p));
        }
        List<String> keys = new ArrayList<>();
        for (Next n : queue) keys.add(n.key);
        return keys;
    }

    /** Zieht aus den Karten, zu denen es ein Lied gibt; am liebsten eine, deren Lied schon bereitsteht. */
    String draw(Set<String> withSong, Predicate<String> loaded, Party.Player p) {
        Next best = null;
        for (Next n : queue) {
            if (!n.fits(p)) continue;
            if (best == null || !loaded.test(best.key) && loaded.test(n.key)) best = n;
        }
        if (best == null) {
            String key = pick(withSong, p);
            best = key == null ? queue.get(0) : new Next(key, p); // alles andere steckt schon in der Warteschlange
        }
        queue.remove(best);
        return used(best.key);
    }

    String draw(Set<String> withSong, Predicate<String> loaded) {
        return draw(withSong, loaded, null);
    }

    /** Karte, von der nur das Jahr gebraucht wird: nimmt der Warteschlange nichts weg. */
    String drawSilent(Set<String> withSong, Party.Player p) {
        String key = pick(withSong, p);
        return key == null ? draw(withSong, k -> false, p) : used(key);
    }

    /** Selbst gescannt: kommt vorerst nicht noch einmal als Zufallslied. */
    void seen(String key) {
        queue.removeIf(n -> n.key.equals(key));
        used(key);
    }

    private String used(String key) {
        drawn.add(key);
        prefs.edit().putStringSet("drawn", new HashSet<>(drawn)).apply();
        return key;
    }

    private boolean allowed(String key, Filter f) {
        // Bekannte Hits und eigene Musikrichtungen kommen aus allen Ausgaben, sonst wären es zu wenige.
        return (f.easy ? easy.contains(key) : !f.genres.isEmpty() || contains(key))
                && (f.genres.isEmpty() || Genre.match(genre(key), f.genres)) && f.allows(year.applyAsInt(key));
    }

    private String genre(String key) {
        return genres.getOrDefault(key, "");
    }

    /** So viele Lieder lässt der Filter übrig. */
    int count(Set<String> withSong, Filter f) {
        int n = 0;
        for (String key : withSong) if (allowed(key, f)) n++;
        return n;
    }

    private String pick(Set<String> withSong, Party.Player p) {
        Set<String> waiting = new HashSet<>();
        for (Next n : queue) waiting.add(n.key);
        // In einer anderen Ausgabe kann der Filter nichts übrig lassen: dann lieber alles als gar kein Lied.
        Filter f = count(withSong, filter(p)) == 0 ? Filter.ALL : filter(p);
        List<String> all = new ArrayList<>(), left = new ArrayList<>();
        for (String key : withSong) {
            if (!allowed(key, f) || waiting.contains(key)) continue;
            all.add(key);
            if (!drawn.contains(key)) left.add(key);
        }
        if (left.isEmpty()) {
            all.forEach(drawn::remove);
            left = all;
        }
        if (f.gap > 0) left = spread(left, all, p, f);
        return left.isEmpty() ? null : left.get(random.nextInt(left.size()));
    }

    /** Die Lieder mit dem größten Abstand; neue zuerst, bei den wenigen bekannten Hits notfalls schon gehörte. */
    private List<String> spread(List<String> left, List<String> all, Party.Player p, Filter f) {
        for (int far = f.gap; far > 0; far--) {
            List<String> found = apart(left, p, far);
            if (found.isEmpty() && f.easy && far <= near(f)) found = apart(all, p, far);
            if (!found.isEmpty()) return found;
        }
        return left;
    }

    private List<String> apart(List<String> keys, Party.Player p, int least) {
        List<String> found = new ArrayList<>();
        for (String key : keys) if (gap(key, p) >= least) found.add(key);
        return found;
    }
}
