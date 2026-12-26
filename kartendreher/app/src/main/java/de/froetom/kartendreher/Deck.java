package de.froetom.kartendreher;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/** Zufallskarten: alles gemischt oder ein Spiel mit beliebigen Erweiterungen. Gezogene Karten kommen erst wieder, wenn alle dran waren. */
final class Deck {
    static final String ALL = "alle", NONE = "keins";
    static final Map<String, String> GAMES = new LinkedHashMap<>(); // Kürzel im QR-Code → Name
    static final Map<String, String> EXTRAS = new LinkedHashMap<>();
    static {
        GAMES.put("de", "Original");
        GAMES.put("de-aaaa0054", "Platinum Edition");
        GAMES.put("de-aaaa0039", "Rock");
        GAMES.put("de-aaaa0080", "Wacken");
        GAMES.put("de-aaaa0040", "Celebration");
        GAMES.put("de-aaaa0007", "Schlagerparty");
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
    private final List<String> queue = new ArrayList<>();
    String game;
    Set<String> extras;

    Deck(SharedPreferences prefs) {
        this.prefs = prefs;
        drawn = new HashSet<>(prefs.getStringSet("drawn", new HashSet<>()));
        game = prefs.getString("game", "de");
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
        return edition.equals(game) || extras.contains(edition) || ALL.equals(game);
    }

    /** Die nächsten Karten, schon ausgelost, damit ihre Lieder im Voraus laden können. */
    List<String> upcoming(Set<String> withSong, int count) {
        while (queue.size() < count) {
            String key = pick(withSong);
            if (key == null) break;
            queue.add(key);
        }
        return new ArrayList<>(queue);
    }

    /** Zieht aus den Karten, zu denen es ein Lied gibt; am liebsten eine, deren Lied schon bereitsteht. */
    String draw(Set<String> withSong, Predicate<String> loaded) {
        upcoming(withSong, 1);
        String key = queue.get(0);
        for (String k : queue) {
            if (!loaded.test(k)) continue;
            key = k;
            break;
        }
        queue.remove(key);
        return used(key);
    }

    /** Karte, von der nur das Jahr gebraucht wird: nimmt der Warteschlange nichts weg. */
    String drawSilent(Set<String> withSong) {
        String key = pick(withSong);
        return key == null ? draw(withSong, k -> false) : used(key);
    }

    private String used(String key) {
        drawn.add(key);
        prefs.edit().putStringSet("drawn", new HashSet<>(drawn)).apply();
        return key;
    }

    private String pick(Set<String> withSong) {
        List<String> all = new ArrayList<>(), left = new ArrayList<>();
        for (String key : withSong) {
            if (!contains(key) || queue.contains(key)) continue;
            all.add(key);
            if (!drawn.contains(key)) left.add(key);
        }
        if (left.isEmpty()) {
            all.forEach(drawn::remove);
            left = all;
        }
        return left.isEmpty() ? null : left.get(random.nextInt(left.size()));
    }
}
