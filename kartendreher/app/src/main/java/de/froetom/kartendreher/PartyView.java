package de.froetom.kartendreher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Oberfläche der Partie: Punktestand, Zeitreihe zum Antippen und der nächste Schritt. */
final class PartyView extends LinearLayout {
    interface Host {
        /** Zieht eine Karte, startet das Lied und meldet sie mit Party.song an. */
        boolean drawSong();
        int drawYear();
        /** Lied ließ sich nicht abspielen: Tauschen kostet dann nichts. */
        boolean songBroken();
        void flipCard(boolean open);
        void changed();
        void newParty();
        void leave();
    }

    private final Host host;
    private final LinearLayout scores, line, actions;
    private final HorizontalScrollView scoreScroll, lineScroll;
    private final TextView prompt;
    private Party party;
    private int vetoBy = -1; // wer gerade eine Stelle für das Veto sucht

    PartyView(Context c, Host host) {
        super(c);
        this.host = host;
        setOrientation(VERTICAL);
        scores = new LinearLayout(c);
        scoreScroll = scroll(scores);
        prompt = new TextView(c);
        prompt.setTextSize(19);
        prompt.setTextColor(Color.WHITE);
        prompt.setGravity(Gravity.CENTER);
        prompt.setPadding(0, dp(8), 0, dp(8));
        prompt.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(prompt);
        line = new LinearLayout(c);
        line.setGravity(Gravity.CENTER_VERTICAL);
        lineScroll = scroll(line);
        actions = new LinearLayout(c);
        actions.setOrientation(VERTICAL);
        addView(actions);
    }

    private HorizontalScrollView scroll(View inside) {
        HorizontalScrollView s = new HorizontalScrollView(getContext());
        s.setFillViewport(true);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(inside, new HorizontalScrollView.LayoutParams(-2, -2));
        addView(s, new LayoutParams(-1, -2));
        return s;
    }

    void show(Party p) {
        party = p;
        vetoBy = -1;
        refresh();
    }

    void refresh() {
        if (party == null) return;
        scores.removeAllViews();
        View active = null;
        for (int i = 0; i < party.players.size(); i++) {
            Party.Player p = party.players.get(i);
            TextView t = pill(p.name + "\n" + p.years.size() + (p.years.size() == 1 ? " Karte  ●" : " Karten  ●") + p.coins, i == party.turn ? SongCard.YELLOW : 0x55FFFFFF, i == party.turn);
            t.setContentDescription(p.name + ": " + p.years.size() + (p.years.size() == 1 ? " Karte, " : " Karten, ") + coins(p.coins) + (i == party.turn ? ", ist dran" : ""));
            scores.addView(t);
            if (i == party.turn) active = t;
        }
        line.removeAllViews();
        actions.removeAllViews();
        Party.Player now = party.current();
        boolean choosing = party.phase == Party.Phase.PLACE || party.phase == Party.Phase.VETO;
        for (int i = 0; i <= now.years.size(); i++) {
            if (choosing) line.addView(slot(i));
            if (i < now.years.size()) line.addView(yearCard(now.years.get(i)));
        }
        switch (party.phase) {
            case TURN:
                prompt.setText(now.name + " ist dran");
                action("Lied abspielen", SongCard.YELLOW, SongCard.PINK, host::drawSong);
                if (party.canBuy()) action("Karte kaufen (3 Münzen)", 0, SongCard.CYAN, () -> party.buy(host.drawYear()));
                break;
            case PLACE:
                prompt.setText(party.slot < 0 ? now.name + ": Wo gehört das Lied hin? Tippe auf ein Plus." : now.name + ": Bleibst du dabei?");
                if (party.slot >= 0) action("Fertig, hier liegt es", SongCard.YELLOW, SongCard.PINK, party::confirm);
                if (host.songBroken()) action("Anderes Lied (kostenlos)", 0, SongCard.CYAN, host::drawSong);
                else if (party.canSkip()) action("Anderes Lied (1 Münze)", 0, SongCard.CYAN, () -> {
                    if (host.drawSong()) party.paySkip();
                });
                break;
            case VETO:
                if (vetoBy >= 0) {
                    prompt.setText("Veto von " + party.players.get(vetoBy).name + ": Wo gehört es wirklich hin?");
                    action("Doch kein Veto", 0, SongCard.CYAN, () -> vetoBy = -1);
                    break;
                }
                prompt.setText("Halt, stopp! Legt jemand Veto ein? Das kostet eine Münze.");
                LinearLayout names = new LinearLayout(getContext());
                for (int i = 0; i < party.players.size(); i++) {
                    if (!party.canVeto(i)) continue;
                    int player = i;
                    Button b = button("Veto: " + party.players.get(i).name, 0, SongCard.ORANGE, () -> vetoBy = player);
                    LayoutParams lp = new LayoutParams(-2, -2);
                    lp.setMarginEnd(dp(8));
                    names.addView(b, lp);
                }
                if (names.getChildCount() > 0) {
                    HorizontalScrollView s = new HorizontalScrollView(getContext());
                    s.setHorizontalScrollBarEnabled(false);
                    s.addView(names);
                    actions.addView(s);
                }
                action("Auflösen", SongCard.YELLOW, SongCard.PINK, () -> {
                    party.reveal();
                    host.flipCard(true);
                });
                break;
            case RESULT:
                prompt.setText(result());
                if (party.canName()) action(now.name + " kannte das Lied: +1 Münze", 0, SongCard.CYAN, party::name);
                action(party.winner >= 0 && party.players.get(party.winner).years.size() >= Party.GOAL ? "Zur Siegerehrung"
                        : "Weiter: " + party.players.get((party.turn + 1) % party.players.size()).name, SongCard.YELLOW, SongCard.PINK, party::next);
                break;
            default:
                prompt.setText("🏆 " + party.players.get(party.winner).name + " gewinnt mit " + party.players.get(party.winner).years.size() + " Karten!");
                action("Neue Partie", SongCard.YELLOW, SongCard.PINK, host::newParty);
        }
        Button leave = button("Zum Start (Partie wird gespeichert)", 0, Color.TRANSPARENT, host::leave);
        actions.addView(leave, new LayoutParams(-1, -2));
        View goal = active;
        post(() -> {
            if (goal != null) scoreScroll.smoothScrollTo(Math.max(0, goal.getLeft() - dp(24)), 0);
        });
    }

    private String result() {
        String who = party.current().name;
        if (party.winner == party.turn) return "✓ " + party.year + " stimmt! " + who + " bekommt die Karte.";
        if (party.winner >= 0) return "✗ " + party.year + ". Veto erfolgreich: " + party.players.get(party.winner).name + " bekommt die Karte!";
        return "✗ " + party.year + ". Leider falsch, niemand bekommt die Karte.";
    }

    /** Stelle zwischen zwei Karten. */
    private View slot(int i) {
        Integer by = party.vetoes.get(i);
        boolean mine = i == party.slot;
        Button b = button(mine ? "?" : by != null ? "●" : "+", mine ? SongCard.YELLOW : by != null ? SongCard.ORANGE : 0, mine ? SongCard.PINK : by != null ? SongCard.ORANGE : SongCard.CYAN, () -> {
            if (vetoBy >= 0) {
                if (party.veto(vetoBy, i)) vetoBy = -1;
            } else party.place(i);
        });
        Party.Player p = party.current();
        String where = i == 0 ? "Vor " + p.years.get(0) : i == p.years.size() ? "Nach " + p.years.get(i - 1) : "Zwischen " + p.years.get(i - 1) + " und " + p.years.get(i);
        b.setContentDescription(where + (mine ? ", gewählt" : by != null ? ", Veto von " + party.players.get(by).name : ""));
        b.setEnabled(party.phase == Party.Phase.PLACE || vetoBy >= 0 && !mine && by == null);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setTextSize(24);
        LayoutParams lp = new LayoutParams(dp(48), dp(72));
        b.setLayoutParams(lp);
        return b;
    }

    private View yearCard(int year) {
        TextView t = new TextView(getContext());
        t.setText(String.valueOf(year));
        t.setTextSize(20);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL));
        t.setTextColor(SongCard.NIGHT);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, SongCard.front(year));
        g.setCornerRadius(dp(12));
        t.setBackground(g);
        LayoutParams lp = new LayoutParams(dp(68), dp(68));
        lp.setMargins(dp(4), 0, dp(4), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView pill(String s, int border, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(15);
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
        lp.setMarginEnd(dp(8));
        t.setLayoutParams(lp);
        return t;
    }

    private void action(String label, int fill, int color, Runnable r) {
        actions.addView(button(label, fill, color, r), new LayoutParams(-1, -2));
    }

    private Button button(String label, int fill, int color, Runnable r) {
        Button b = new Button(getContext());
        b.setText(label);
        b.setAllCaps(false);
        MainActivity.style(b, fill, color, fill == 0 ? Color.WHITE : SongCard.NIGHT);
        b.setOnClickListener(v -> {
            r.run();
            host.changed();
            refresh();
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
