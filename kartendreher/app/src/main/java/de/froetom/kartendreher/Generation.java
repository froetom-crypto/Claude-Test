package de.froetom.kartendreher;

/** Welche Lieder jemand bekommt: Kinder nur neuere, die Ältesten keine ganz neuen, alle dazwischen das volle Programm. Die Geburtsjahre sind üblich, aber nicht einheitlich festgelegt. */
enum Generation {
    BOOMER("Babyboomer", "Boomer", 1946, 1964, 0, 2010),
    X("Generation X", "X", 1965, 1980, 0, 9999),
    Y("Generation Y", "Y", 1981, 1996, 0, 9999),
    Z("Generation Z", "Z", 1997, 2012, 0, 9999),
    ALPHA("Generation Alpha", "Alpha", 2013, 9999, 2010, 9999);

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

    boolean allows(int year) {
        return year >= from && year <= to;
    }

    String born() {
        return bornTo == 9999 ? "ab " + bornFrom : bornFrom + "–" + bornTo;
    }

    String music() {
        return from > 0 ? "Lieder ab " + from : to < 9999 ? "Lieder bis " + to : "Alle Lieder";
    }

    /** null = keine Angabe, alle Lieder. */
    static Generation of(String name) {
        for (Generation g : values()) if (g.name().equals(name)) return g;
        return null;
    }

    static String brief(Generation g) {
        return g == null ? "Alter?" : g == BOOMER ? g.brief : "Gen " + g.brief;
    }
}
