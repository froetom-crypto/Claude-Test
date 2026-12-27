package de.froetom.kartendreher;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Oberfläche der Partie: Punktestand, Zeitreihe zum Antippen und der nächste Schritt. */
final class PartyView extends LinearLayout {
    interface Host {
        /** Zieht eine Karte, startet das Lied und meldet sie mit Party.song an. */
        boolean drawSong();
        /** Eigene Karte scannen statt ein Zufallslied zu ziehen. */
        void scan();
        /** Das letzte Lied kam von einer gescannten Karte. */
        boolean scanned();
        int drawYear();
        /** Lied ließ sich nicht abspielen: Tauschen kostet dann nichts. */
        boolean songBroken();
        void flipCard(boolean open);
        void changed();
        void newParty();
        /** Woraus gezogen wird, z. B. „Rock +1“ */
        String hits();
        void chooseHits();
        void chooseProfile(Party.Player p);
        void leave();
        /** Fragt nach und löscht dann die laufende Partie. */
        void askDelete();
    }

    static final int HOLD = 700;
    private static final int PILL = 15, SPACE = 3;

    private final Host host;
    private final Flow scores;
    private final LinearLayout actions;
    final Timeline line; // liegt außerhalb, über die ganze Breite (GameLayout)
    private final TextView prompt;
    private Party party;
    private Buzzer buzzer;
    private Ceremony ceremony;

    PartyView(Context c, Host host) {
        super(c);
        this.host = host;
        setOrientation(VERTICAL);
        scores = new Flow(c);
        addView(scores, new LayoutParams(-1, -2));
        prompt = new TextView(c);
        prompt.setTextSize(19);
        prompt.setTextColor(Color.WHITE);
        prompt.setGravity(Gravity.CENTER);
        prompt.setPadding(0, dp(8), 0, dp(8));
        prompt.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(prompt);
        line = new Timeline(c);
        actions = new LinearLayout(c);
        actions.setOrientation(VERTICAL);
        addView(actions);
    }

    /** Alle Punktestände sollen nebeneinander passen: notfalls kleinere Schrift, dann eine zweite Zeile. */
    @Override protected void onMeasure(int ws, int hs) {
        size(1);
        int width = 0;
        for (int i = 0; i < scores.getChildCount(); i++) {
            View v = scores.getChildAt(i);
            v.measure(0, 0);
            width += v.getMeasuredWidth() + dp(2 * SPACE);
        }
        if (width > MeasureSpec.getSize(ws)) size(Math.max(0.7f, (float) MeasureSpec.getSize(ws) / width - 0.02f));
        super.onMeasure(ws, hs);
    }

    private void size(float scale) {
        for (int i = 0; i < scores.getChildCount(); i++) {
            TextView t = (TextView) scores.getChildAt(i);
            t.setTextSize(PILL * scale);
            int x = Math.round(dp(12) * scale), y = Math.round(dp(6) * scale);
            t.setPadding(x, y, x, y);
            t.forceLayout();
        }
        scores.forceLayout();
    }

    void show(Party p) {
        party = p;
        refresh();
    }

    void refresh() {
        if (party == null) return;
        scores.removeAllViews();
        for (int i = 0; i < party.players.size(); i++) {
            Party.Player p = party.players.get(i);
            TextView t = pill(p.name + (p.filter == Filter.ALL ? "" : " · " + p.filter.brief()) + "\n" + p.score() + "  ●" + p.coins, i == party.turn ? SongCard.YELLOW : 0x55FFFFFF, i == party.turn);
            t.setContentDescription(p.name + (p.filter == Filter.ALL ? "" : ", " + p.filter.label) + ": " + p.years.size() + " von " + p.goal + " Karten, " + coins(p.coins) + (i == party.turn ? ", ist dran" : ""));
            t.setOnClickListener(v -> host.chooseProfile(p));
            scores.addView(t);
        }
        line.clear();
        actions.removeAllViews();
        Party.Player now = party.current();
        boolean choosing = party.phase == Party.Phase.PLACE || party.phase == Party.Phase.VETO;
        for (int i = 0; i <= now.years.size(); i++) {
            if (choosing) {
                TextView s = slot(i);
                line.add(s, true);
            }
            if (i < now.years.size()) line.add(yearCard(now.years.get(i)), false);
        }
        switch (party.phase) {
            case TURN:
                prompt.setText(party.anyDone() ? "Letzte Runde! " + now.name + " darf noch nachziehen." : now.name + " ist dran");
                action("Lied abspielen", SongCard.YELLOW, SongCard.PINK, host::drawSong);
                action("Karte scannen", 0, SongCard.PINK, host::scan);
                if (party.canBuy()) action("Karte kaufen (3 Münzen)", 0, SongCard.CYAN, () -> party.buy(host.drawYear()));
                LinearLayout filter = new LinearLayout(getContext());
                filter.setBaselineAligned(false);
                filter.addView(button("♫ Lieder: " + host.hits(), 0, SongCard.LIME, host::chooseHits), new LayoutParams(0, -2, 1));
                Button age = button(now.filter.button(), 0, SongCard.VIOLET, () -> host.chooseProfile(now));
                age.setContentDescription("Spielprofil von " + now.name + " ändern");
                LayoutParams gap = new LayoutParams(-2, -2);
                gap.setMarginStart(dp(8));
                filter.addView(age, gap);
                actions.addView(filter, new LayoutParams(-1, -2));
                break;
            case PLACE:
                prompt.setText(party.slot < 0 ? now.name + ": Wo gehört das Lied hin? Tippe auf ein Plus." : now.name + ": Bleibst du dabei?");
                if (party.slot >= 0) action("Fertig, hier liegt es", SongCard.YELLOW, SongCard.PINK, () -> {
                    party.confirm();
                    openBuzzer();
                });
                if (host.scanned() && (host.songBroken() || party.canSkip()))
                    action("Andere Karte scannen (" + (host.songBroken() ? "kostenlos)" : "1 Münze)"), 0, SongCard.CYAN, host::scan);
                else if (host.songBroken()) action("Anderes Lied (kostenlos)", 0, SongCard.CYAN, host::drawSong);
                else if (party.canSkip()) action("Anderes Lied (1 Münze)", 0, SongCard.CYAN, () -> {
                    if (host.drawSong()) party.paySkip();
                });
                break;
            case VETO:
                prompt.setText(party.vetoes.isEmpty() ? "Kein Veto. Bereit zum Auflösen?"
                        : "Veto von " + vetoNames() + ". Noch jemand?");
                actions.addView(holdToReveal(), new LayoutParams(-1, -2));
                if (party.anyVeto()) action("✋ Noch einmal buzzern", 0, SongCard.ORANGE, this::openBuzzer);
                action("Rückgängig", 0, Color.TRANSPARENT, party::undo);
                break;
            case RESULT:
                prompt.setText(result());
                if (party.canName()) action(now.name + " kannte das Lied: +1 Münze", 0, SongCard.CYAN, party::name);
                action(party.ends() ? "Zur Siegerehrung"
                        : "Weiter: " + party.players.get((party.turn + 1) % party.players.size()).name, SongCard.YELLOW, SongCard.PINK, party::next);
                break;
            default:
                String won = party.winners();
                prompt.setText("🏆 " + won + (won.contains(" & ") ? " gewinnen mit " : " gewinnt mit ") + party.players.get(party.winner).years.size() + " Karten!");
                action("Weiterspielen (" + Party.MORE + " Karten mehr)", 0, SongCard.LIME, party::goOn);
                action("Neue Partie", SongCard.YELLOW, SongCard.PINK, host::newParty);
                action("Siegerehrung noch einmal", 0, SongCard.CYAN, this::celebrate);
        }
        if (party.phase != Party.Phase.VETO) { // beim Veto nur, was man dann braucht
            LinearLayout row = new LinearLayout(getContext());
            row.setBaselineAligned(false);
            Button leave = button("Zum Start", 0, Color.TRANSPARENT, host::leave);
            leave.setContentDescription("Zum Start, die Partie wird gespeichert");
            leave.setMinHeight(dp(46));
            leave.setTag(R.id.grow, 0); // selten gebraucht: kleiner, dann tippt auch niemand aus Versehen darauf
            row.addView(leave, new LayoutParams(0, -2, 1));
            if (party.phase != Party.Phase.OVER) {
                Button delete = button("Partie löschen", 0, Color.TRANSPARENT, host::askDelete);
                delete.setMinHeight(dp(46));
                delete.setTag(R.id.grow, 0);
                row.addView(delete, new LayoutParams(0, -2, 1));
            }
            actions.addView(row, new LayoutParams(-1, -2));
        }
    }

    private void celebrate() {
        ceremony = new Ceremony(getContext(), party, getContext().getSharedPreferences("app", Context.MODE_PRIVATE), host::newParty, () -> {
            party.goOn();
            host.changed();
            refresh();
        });
        ceremony.show();
    }

    private String vetoNames() {
        List<String> names = new ArrayList<>();
        for (int i : party.vetoes.values()) names.add(party.players.get(i).name);
        return TextUtils.join(" und ", names);
    }

    /** Lange drücken, damit im Trubel niemand aus Versehen auflöst. */
    @SuppressLint("ClickableViewAccessibility") // Vorlesehilfen lösen weiter mit einem normalen Klick aus
    private Button holdToReveal() {
        Button b = button("Auflösen (gedrückt halten)", SongCard.YELLOW, SongCard.PINK, () -> {
            party.reveal();
            host.flipCard(true);
        });
        b.setMinHeight(dp(72));
        b.setTextSize(20);
        b.setTag(R.id.grow, 2);
        Runnable go = b::performClick;
        b.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                b.getParent().requestDisallowInterceptTouchEvent(true); // leichtes Wackeln soll nicht schieben
                b.setPressed(true);
                b.setText("Weiter halten …");
                b.postDelayed(go, HOLD);
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                b.removeCallbacks(go);
                b.setPressed(false);
                b.setText("Auflösen (gedrückt halten)");
            }
            return true;
        });
        return b;
    }

    /** Erst buzzern, dann die Stelle. Bezahlt wird ganz am Ende, ein falscher Schlag kostet also nichts. */
    private void openBuzzer() {
        List<Integer> who = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < party.players.size(); i++) {
            if (!party.canVeto(i)) continue;
            who.add(i);
            names.add(party.players.get(i).name);
        }
        if (who.isEmpty()) return; // niemand hat noch eine Münze
        buzzer = new Buzzer(getContext(), names, i -> {
            if (i >= 0) askWhere(who.get(i));
        });
        buzzer.show();
    }

    @Override protected void onDetachedFromWindow() {
        if (buzzer != null) buzzer.dismiss();
        if (ceremony != null) ceremony.dismiss();
        super.onDetachedFromWindow();
    }

    private void askWhere(int player) {
        List<Integer> free = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i <= party.current().years.size(); i++) {
            if (i == party.slot || party.vetoes.containsKey(i)) continue;
            free.add(i);
            names.add(where(i));
        }
        choose(party.players.get(player).name + ": Wo gehört das Lied hin?", names, i -> {
            party.veto(player, free.get(i));
            host.changed();
            refresh();
        });
    }

    private void choose(String title, List<String> items, IntConsumer done) {
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(VERTICAL);
        list.setPadding(dp(20), dp(8), dp(20), 0);
        ScrollView scroll = new ScrollView(getContext());
        scroll.addView(list);
        AlertDialog d = new AlertDialog.Builder(getContext()).setTitle(title).setView(scroll)
                .setNegativeButton("Doch kein Veto", null).create();
        for (int i = 0; i < items.size(); i++) {
            int index = i;
            Button b = new Button(getContext());
            b.setText(items.get(i));
            b.setAllCaps(false);
            MainActivity.style(b, 0, SongCard.CYAN, Color.WHITE);
            b.setTextSize(21);
            b.setMinHeight(dp(80));
            b.setOnClickListener(v -> {
                d.dismiss();
                done.accept(index);
            });
            list.addView(b, new LayoutParams(-1, -2));
        }
        d.setCanceledOnTouchOutside(false);
        d.show();
    }

    private String where(int i) {
        List<Integer> y = party.current().years;
        return i == 0 ? "Vor " + y.get(0) : i == y.size() ? "Nach " + y.get(i - 1) : "Zwischen " + y.get(i - 1) + " und " + y.get(i);
    }

    private String result() {
        String who = party.current().name;
        if (party.winner == party.turn) return "✓ " + party.year + " stimmt! " + who + " bekommt die Karte.";
        if (party.winner >= 0) return "✗ " + party.year + ". Veto erfolgreich: " + party.players.get(party.winner).name + " bekommt die Karte!";
        return "✗ " + party.year + ". Leider falsch, niemand bekommt die Karte.";
    }

    /** Stelle zwischen zwei Karten. */
    private TextView slot(int i) {
        Integer by = party.vetoes.get(i);
        boolean mine = i == party.slot;
        Button b = button(mine ? "?" : by != null ? "●" : "+", mine ? SongCard.YELLOW : by != null ? SongCard.ORANGE : 0, mine ? SongCard.PINK : by != null ? SongCard.ORANGE : SongCard.CYAN, () -> party.place(i));
        b.setContentDescription(where(i) + (mine ? ", gewählt" : by != null ? ", Veto von " + party.players.get(by).name : ""));
        b.setEnabled(party.phase == Party.Phase.PLACE);
        return b;
    }

    private TextView yearCard(int year) {
        TextView t = new TextView(getContext());
        t.setText(String.valueOf(year));
        t.setTypeface(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL));
        t.setTextColor(SongCard.NIGHT);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, SongCard.front(year));
        g.setCornerRadius(dp(12));
        t.setBackground(g);
        return t;
    }

    private TextView pill(String s, int border, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(PILL);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x33000000);
        g.setStroke(dp(2), border);
        g.setCornerRadius(dp(16));
        t.setBackground(g);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        LayoutParams lp = new LayoutParams(-2, -2);
        lp.setMargins(dp(SPACE), dp(SPACE), dp(SPACE), dp(SPACE));
        t.setLayoutParams(lp);
        return t;
    }

    private void action(String label, int fill, int color, Runnable r) {
        Button b = button(label, fill, color, r);
        if (fill != 0) { // die wichtigste Aktion ist die größte
            b.setTag(R.id.grow, 2);
            b.setTextSize(20);
        }
        actions.addView(b, new LayoutParams(-1, -2));
    }

    private Button button(String label, int fill, int color, Runnable r) {
        Button b = new Button(getContext());
        b.setText(label);
        b.setAllCaps(false);
        MainActivity.style(b, fill, color, fill == 0 ? Color.WHITE : SongCard.NIGHT);
        b.setOnClickListener(v -> {
            Party.Phase before = party.phase;
            r.run();
            host.changed();
            refresh();
            if (before != Party.Phase.OVER && party.phase == Party.Phase.OVER) celebrate(); // auch nach einer gekauften zehnten Karte
        });
        return b;
    }

    static String coins(int n) {
        return n + (n == 1 ? " Münze" : " Münzen");
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
