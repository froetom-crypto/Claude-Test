package de.froetom.kartendreher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Partie ohne echte Karten: Zeitreihen, Münzen und Veto. Nur Regeln und Spielstand, keine Oberfläche. */
final class Party {
    static final int GOAL = 10, LEAST_GOAL = 3, MOST_GOAL = 15, START_COINS = 2, MAX_COINS = 5, CARD_PRICE = 3, MORE = 5;

    enum Phase {
        /** Wer dran ist, kann ein Lied ziehen. */ TURN,
        /** Lied läuft, Stelle wählen. */ PLACE,
        /** Andere dürfen mit einer Münze widersprechen. */ VETO,
        /** Jahr aufgedeckt. */ RESULT,
        /** Jemand hat genug Karten und die Runde ist zu Ende. */ OVER
    }

    static final class Player {
        final String name;
        final List<Integer> years = new ArrayList<>(); // Zeitreihe, aufsteigend
        int coins = START_COINS;
        Filter filter = Filter.ALL;
        int goal = GOAL; // so viele Karten braucht diese Person zum Sieg

        Player(String name) {
            this.name = name;
        }

        /** Passt das Jahr an diese Stelle? 0 = ganz vorn. Gleiche Jahre sind in beide Richtungen richtig. */
        boolean fits(int slot, int year) {
            return (slot == 0 || years.get(slot - 1) <= year) && (slot == years.size() || year <= years.get(slot));
        }

        boolean done() {
            return years.size() >= goal;
        }

        /** z. B. „3/10 Karten“ */
        String score() {
            return years.size() + "/" + goal + " Karten";
        }

        void add(int year) {
            int i = 0;
            while (i < years.size() && years.get(i) <= year) i++;
            years.add(i, year);
        }
    }

    final List<Player> players = new ArrayList<>();
    final Map<Integer, Integer> vetoes = new LinkedHashMap<>(); // Stelle → wer widerspricht, zuerst gerufen zuerst
    Phase phase = Phase.TURN;
    int turn;
    int slot = -1;
    int year;
    String card = ""; // laufende Karte, z. B. "de/276"
    int winner = -1; // wer die Karte zuletzt bekommen hat
    boolean named; // Münze für Titel und Interpret schon vergeben

    /** startYears: je Person das Jahr der Startkarte. */
    static Party start(List<String> names, List<Integer> startYears) {
        Party p = new Party();
        for (int i = 0; i < names.size(); i++) {
            Player x = new Player(names.get(i));
            x.add(startYears.get(i));
            p.players.add(x);
        }
        return p;
    }

    Player current() {
        return players.get(turn);
    }

    void song(String key, int year) {
        card = key;
        this.year = year;
        slot = -1;
        vetoes.clear();
        named = false;
        winner = -1;
        phase = Phase.PLACE;
    }

    /** Beim Fortsetzen: Wer noch nicht gelegt hat, bekommt ein neues Lied statt immer wieder desselben. */
    void restartRound() {
        if (phase != Phase.PLACE) return;
        phase = Phase.TURN;
        card = "";
        slot = -1;
    }

    boolean canSkip() {
        return phase == Phase.PLACE && current().coins > 0;
    }

    void paySkip() {
        current().coins--;
    }

    void place(int slot) {
        if (phase == Phase.PLACE) this.slot = slot;
    }

    void confirm() {
        if (phase == Phase.PLACE && slot >= 0) phase = Phase.VETO;
    }

    boolean canVeto(int player) {
        return phase == Phase.VETO && player != turn && players.get(player).coins > 0 && !vetoes.containsValue(player)
                && vetoes.size() < current().years.size(); // sonst ist keine Stelle mehr frei
    }

    boolean veto(int player, int slot) {
        if (!canVeto(player) || slot == this.slot || vetoes.containsKey(slot)) return false;
        players.get(player).coins--;
        vetoes.put(slot, player);
        return true;
    }

    boolean anyVeto() {
        for (int i = 0; i < players.size(); i++) if (canVeto(i)) return true;
        return false;
    }

    /** Letztes Veto zurück (samt Münze), sonst zurück zum Legen. */
    void undo() {
        if (phase != Phase.VETO) return;
        Integer last = null;
        for (Integer s : vetoes.keySet()) last = s;
        if (last == null) phase = Phase.PLACE;
        else players.get(vetoes.remove(last)).coins++;
    }

    void reveal() {
        if (phase != Phase.VETO) return;
        if (current().fits(slot, year)) winner = turn;
        else for (Map.Entry<Integer, Integer> v : vetoes.entrySet()) if (current().fits(v.getKey(), year) && winner < 0) winner = v.getValue();
        if (winner >= 0) players.get(winner).add(year);
        phase = Phase.RESULT;
    }

    /** Wer dran war, wusste Titel und Interpret. */
    boolean canName() {
        return phase == Phase.RESULT && !named && current().coins < MAX_COINS;
    }

    void name() {
        if (!canName()) return;
        current().coins++;
        named = true;
    }

    boolean canBuy() {
        return phase == Phase.TURN && current().coins >= CARD_PRICE;
    }

    /** Drei Münzen gegen eine Karte, ohne zu raten. */
    void buy(int year) {
        if (!canBuy()) return;
        current().coins -= CARD_PRICE;
        current().add(year);
        winner = turn;
        // Wer die Runde beendet und nicht vorn liegt, darf danach noch das eigene Lied spielen.
        if (roundEnds() && anyDone() && leader() == turn) finish();
    }

    /** Alle waren in dieser Runde gleich oft dran, wenn die letzte Person fertig ist. */
    private boolean roundEnds() {
        return turn == players.size() - 1;
    }

    boolean anyDone() {
        for (Player p : players) if (p.done()) return true;
        return false;
    }

    /** Geht es nach dieser Karte zur Siegerehrung? */
    boolean ends() {
        return roundEnds() && anyDone();
    }

    /** Wem am wenigsten Karten fehlen, bei Gleichstand nach Münzen. */
    int compare(int a, int b) {
        Player x = players.get(a), y = players.get(b);
        int missing = (x.goal - x.years.size()) - (y.goal - y.years.size());
        return missing != 0 ? missing : y.coins - x.coins;
    }

    private int leader() {
        int best = 0;
        for (int i = 1; i < players.size(); i++) if (compare(i, best) < 0) best = i;
        return best;
    }

    /** Alle, die gewonnen haben: mehrere bei gleich vielen Karten und Münzen. */
    String winners() {
        StringBuilder s = new StringBuilder();
        int best = leader(), n = 0;
        for (int i = 0; i < players.size(); i++) if (compare(i, best) == 0) n++;
        for (int i = 0, k = 0; i < players.size(); i++) if (compare(i, best) == 0) s.append(k++ == 0 ? "" : k == n ? " & " : ", ").append(players.get(i).name);
        return s.toString();
    }

    private void finish() {
        winner = leader();
        phase = Phase.OVER;
    }

    /** Nach der Siegerehrung mit denselben Karten weiter: Alle brauchen fünf mehr. */
    void goOn() {
        if (phase != Phase.OVER) return;
        do for (Player p : players) p.goal += MORE; while (anyDone());
        winner = -1;
        turn = 0;
        phase = Phase.TURN;
    }

    void next() {
        if (phase != Phase.RESULT) return;
        card = "";
        slot = -1;
        vetoes.clear();
        if (ends()) {
            finish();
            return;
        }
        turn = (turn + 1) % players.size();
        phase = Phase.TURN;
    }

    // ---------- Spielstand ----------

    String save() {
        try {
            JSONArray all = new JSONArray();
            for (Player p : players) all.put(new JSONObject().put("name", p.name).put("coins", p.coins).put("generation", p.filter.toString()).put("goal", p.goal).put("years", new JSONArray(p.years)));
            JSONArray v = new JSONArray();
            for (Map.Entry<Integer, Integer> e : vetoes.entrySet()) v.put(new JSONArray().put(e.getKey()).put(e.getValue()));
            return new JSONObject().put("players", all).put("vetoes", v).put("phase", phase.name()).put("turn", turn).put("slot", slot)
                    .put("year", year).put("card", card).put("winner", winner).put("named", named).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** null, wenn kein brauchbarer Spielstand da ist. */
    static Party load(String json) {
        try {
            JSONObject o = new JSONObject(json);
            Party p = new Party();
            JSONArray all = o.getJSONArray("players");
            for (int i = 0; i < all.length(); i++) {
                JSONObject x = all.getJSONObject(i);
                Player q = new Player(x.getString("name"));
                q.coins = x.getInt("coins");
                q.filter = Filter.of(x.optString("generation"));
                q.goal = x.optInt("goal", GOAL);
                JSONArray y = x.getJSONArray("years");
                for (int k = 0; k < y.length(); k++) q.years.add(y.getInt(k));
                p.players.add(q);
            }
            JSONArray v = o.getJSONArray("vetoes");
            for (int i = 0; i < v.length(); i++) p.vetoes.put(v.getJSONArray(i).getInt(0), v.getJSONArray(i).getInt(1));
            p.phase = Phase.valueOf(o.getString("phase"));
            p.turn = o.getInt("turn");
            p.slot = o.getInt("slot");
            p.year = o.getInt("year");
            p.card = o.getString("card");
            p.winner = o.getInt("winner");
            p.named = o.getBoolean("named");
            return p.players.size() < 2 ? null : p;
        } catch (JSONException | IllegalArgumentException e) {
            return null;
        }
    }
}
