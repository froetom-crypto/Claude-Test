package de.froetom.kartendreher;

/** Mit welcher Musik jemand aufgewachsen ist: grob vom Schulkind bis etwa Mitte dreißig. Die Grenzen sind üblich, aber nicht einheitlich festgelegt. */
enum Generation {
    BOOMER("Babyboomer", "Boomer", 1946, 1964, 1955, 1984),
    X("Generation X", "X", 1965, 1980, 1975, 1999),
    Y("Generation Y", "Y", 1981, 1996, 1990, 2014),
    Z("Generation Z", "Z", 1997, 2012, 2006, 9999),
    ALPHA("Generation Alpha", "Alpha", 2013, 9999, 2015, 9999);

    final String label, brief;
    private final int bornFrom, bornTo, from, to;

    Generation(String label, String brief, int bornFrom, int bornTo, int from, int to) {
        this.label = label;
        this.brief = brief;
        this.bornFrom = bornFrom;
        this.bornTo = bornTo;
        this.from = from;
        this.to = to;
    }

    boolean knows(int year) {
        return year >= from && year <= to;
    }

    String born() {
        return bornTo == 9999 ? "ab " + bornFrom : bornFrom + "–" + bornTo;
    }

    String music() {
        return to == 9999 ? "ab " + from : from + "–" + to;
    }

    /** null = egal, alles gemischt. */
    static Generation of(String name) {
        for (Generation g : values()) if (g.name().equals(name)) return g;
        return null;
    }

    static String brief(Generation g) {
        return g == null ? "Alter?" : g == BOOMER ? g.brief : "Gen " + g.brief;
    }
}
