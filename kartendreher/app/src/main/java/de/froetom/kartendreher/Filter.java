package de.froetom.kartendreher;

/**
 * Welche Lieder jemand in der Partie bekommt: eine Generation als Voreinstellung oder selbst eingestellt.
 * Die Geburtsjahre sind üblich, aber nicht einheitlich festgelegt.
 */
final class Filter {
    /** Ganz links bzw. rechts am Regler heißt: ohne Grenze. */
    static final int FIRST = 1950, LAST = 2025, STEP = 5, MOST_GAP = 15;

    static final Filter ALL = new Filter("", "Keine Angabe", "", FIRST, LAST, 0, false);
    static final Filter BOOMER = new Filter("BOOMER", "Babyboomer", "1946–1964", FIRST, 2010, 0, false);
    static final Filter X = new Filter("X", "Generation X", "1965–1980", FIRST, 2015, 0, false);
    static final Filter Y = new Filter("Y", "Generation Y", "1981–1996", FIRST, LAST, 0, false);
    static final Filter Z = new Filter("Z", "Generation Z", "1997–2012", FIRST, LAST, 0, false);
    static final Filter ALPHA = new Filter("ALPHA", "Generation Alpha", "ab 2013", FIRST, LAST, 10, true);
    static final Filter[] PRESETS = {ALL, BOOMER, X, Y, Z, ALPHA};

    private final String id;
    final String label, born;
    final int from, to;
    /** So viele Jahre Abstand sollen neue Lieder zu allen Karten in der Zeitreihe haben, soweit möglich. */
    final int gap;
    /** Nur sehr bekannte Lieder, bei denen man die Zeit gut heraushört (assets/kinder.json). */
    final boolean easy;
    /** Buchstaben der gewünschten Musikrichtungen (Genre), leer = alle. */
    final String genres;

    private Filter(String id, String label, String born, int from, int to, int gap, boolean easy) {
        this(id, label, born, from, to, gap, easy, "");
    }

    private Filter(String id, String label, String born, int from, int to, int gap, boolean easy, String genres) {
        this.genres = genres;
        this.id = id;
        this.label = label;
        this.born = born;
        this.from = from;
        this.to = to;
        this.gap = gap;
        this.easy = easy;
    }

    static Filter own(int from, int to, int gap, boolean easy) {
        return own(from, to, gap, easy, "");
    }

    static Filter own(int from, int to, int gap, boolean easy, String genres) {
        if (from <= FIRST && to >= LAST && gap == 0 && !easy && genres.isEmpty()) return ALL;
        return new Filter(from + "," + to + "," + gap + "," + (easy ? 1 : 0) + (genres.isEmpty() ? "" : "," + genres), "Eigener Filter", "", from, to, gap, easy, genres);
    }

    /** Dieselbe Auswahl mit anderen Musikrichtungen. */
    Filter with(String wanted) {
        if (wanted.equals(genres)) return this;
        return own(from, to, gap, easy, wanted);
    }

    /** Gegenstück zu toString(); Unbekanntes heißt alle Lieder. */
    static Filter of(String id) {
        for (Filter f : PRESETS) if (f.id.equals(id)) return f;
        String[] n = id.split(",");
        try {
            if (n.length == 4 || n.length == 5) {
                StringBuilder genres = new StringBuilder(); // nur Bekanntes, in fester Reihenfolge
                for (String g : Genre.NAMES.keySet()) if (n.length == 5 && n[4].contains(g)) genres.append(g);
                return own(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]), n[3].equals("1"), genres.toString());
            }
        } catch (NumberFormatException e) {
            // unten
        }
        return ALL;
    }

    boolean allows(int year) {
        return (from <= FIRST || year >= from) && (to >= LAST || year <= to);
    }

    boolean isOwn() {
        return id.contains(",");
    }

    String songs() {
        String years = from <= FIRST && to >= LAST ? "" : from <= FIRST ? "bis " + to : to >= LAST ? "ab " + from : from + "–" + to;
        return (easy ? "Bekannte Hits" : years.isEmpty() ? "Alle Lieder" : "Lieder") + (years.isEmpty() ? "" : " " + years) + (gap > 0 ? ", weit auseinander" : "");
    }

    /** Fürs Namensfeld, leer ohne Angabe. */
    String brief() {
        return !genres.isEmpty() ? Genre.brief(genres) : isOwn() ? from + "–" + to : this == BOOMER ? "Boomer" : this == ALL ? "" : label.replace("Generation ", "");
    }

    /** Für den Knopf. */
    String button() {
        return isOwn() ? brief() : this == ALL ? "Profil" : this == BOOMER ? brief() : "Gen " + brief();
    }

    @Override public String toString() {
        return id;
    }

    @Override public boolean equals(Object o) {
        return o instanceof Filter && ((Filter) o).id.equals(id);
    }

    @Override public int hashCode() {
        return id.hashCode();
    }
}
