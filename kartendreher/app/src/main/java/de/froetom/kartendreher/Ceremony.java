package de.froetom.kartendreher;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Siegerehrung: jedes Mal eine andere Show, danach Treppchen, Sonderpreis und Finale. */
final class Ceremony extends Dialog {
    static final int SHOWS = 4, FINALES = 3;
    private static final int CURTAIN = 0, RACE = 1, SPOT = 2, ENVELOPE = 3;
    /** Show, dann steigen die Plätze 3, 2, 1 nacheinander auf, dann das Finale. */
    static final int SHOW = 4200, STEP = 900, FINALE = 9000;
    private static final int[] COLORS = {SongCard.YELLOW, SongCard.CYAN, SongCard.PINK, SongCard.LIME, SongCard.ORANGE, SongCard.VIOLET};

    /** Nächste Show: zufällig, aber nie zweimal hintereinander dieselbe. */
    static int next(int last, Random r) {
        return last < 0 ? r.nextInt(SHOWS) : (last + 1 + r.nextInt(SHOWS - 1)) % SHOWS;
    }

    /** Reihenfolge: wem am wenigsten Karten zum Ziel fehlen (oder wer am weitesten drüber ist), bei Gleichstand nach Münzen. */
    static List<Integer> ranking(Party p) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < p.players.size(); i++) order.add(i);
        order.sort(p::compare);
        return order;
    }

    /** Platz je Stelle in ranking; Gleichstand teilt sich den Platz. */
    static int[] places(Party p, List<Integer> order) {
        int[] place = new int[order.size()];
        for (int i = 0; i < place.length; i++) place[i] = i > 0 && p.compare(order.get(i - 1), order.get(i)) == 0 ? place[i - 1] : i + 1;
        return place;
    }

    private static final String[] JOKES = {
            "singt unter der Dusche zweistimmig", "tanzt wie eine Waschmaschine", "hat Musik im kleinen Zeh",
            "summt noch bis Dienstag weiter", "kennt jeden Refrain, nur falsch", "klatscht immer auf die Eins",
            "spielt Luftgitarre in Dur und Moll", "hatte die Antwort auf der Zunge", "wollte eigentlich nur Chips holen",
            "verlangt eine Revanche mit Snacks", "hat heimlich mitgewippt", "ist reif für die Showtreppe",
            "gibt gleich Autogramme", "hört das Gras in Stereo wachsen", "pfeift auf dem vorletzten Loch",
            "war früher mal ein Ohrwurm", "tippt mit dem Bauchgefühl", "hat den Dreh raus, nur welchen?",
            "sucht noch den Lautstärkeregler", "bekommt den Applaus auf Raten"};

    /** Zu jeder Person ein Spruch: gern einer, der zum Spielstand passt, und keiner doppelt. */
    static List<String> jokes(Party p, List<Integer> order, Random r) {
        List<String> pool = new ArrayList<>(java.util.Arrays.asList(BuildConfig.MEMES ? Meme.JOKES : JOKES)), out = new ArrayList<>();
        java.util.Collections.shuffle(pool, r);
        for (int rank = 0; rank < order.size(); rank++) {
            Party.Player x = p.players.get(order.get(rank));
            List<Integer> y = x.years;
            int wide = y.get(y.size() - 1) - y.get(0), middle = y.get(y.size() / 2) / 10 * 10;
            List<String> fits = new ArrayList<>();
            if (BuildConfig.MEMES) {
                if (x.coins == 0) fits.add("ist pleite, aber sigma");
                if (y.size() == 1) fits.add("hat nicht mal den Tutorial-Level geschafft");
                if (rank == 0) fits.add("hat gecooked. Komplett.");
                fits.removeAll(out);
                out.add(!fits.isEmpty() ? fits.get(r.nextInt(fits.size())) : pool.remove(0));
                continue;
            }
            if (wide >= 40) fits.add("reist " + wide + " Jahre ohne Zeitmaschine");
            if (y.size() > 3 && wide <= 20) fits.add("wohnt noch in den " + (middle < 2000 ? middle % 100 : middle) + "ern");
            if (y.size() > 3 && middle == 1960) fits.add("war bestimmt mal ein Hippie");
            if (y.size() > 3 && middle == 1970) fits.add("tanzt heimlich in Schlaghosen");
            if (y.size() > 3 && middle == 1980) fits.add("riecht noch nach Haarspray");
            if (y.size() > 3 && middle == 1990) fits.add("spult Kassetten mit dem Bleistift");
            if (y.size() > 3 && middle >= 2000) fits.add("vermisst den alten Klingelton");
            if (x.coins == 0) fits.add("ist pleite, aber glücklich");
            if (x.coins >= 4) fits.add("hortet Münzen wie ein Drache");
            if (y.size() == 1) fits.add("hat die Startkarte gut gehütet");
            if (rank == 0) fits.add("kommt jetzt nicht mehr durch die Tür");
            if (rank > 1 && rank == order.size() - 1) fits.add("hat allen höflich den Vortritt gelassen");
            fits.removeAll(out);
            out.add(!fits.isEmpty() && r.nextInt(3) > 0 ? fits.get(r.nextInt(fits.size())) : pool.remove(0));
        }
        return out;
    }

    final int show;

    Ceremony(Context c, Party party, SharedPreferences prefs, Runnable again, Runnable goOn) {
        super(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        Random random = new Random();
        int next = next(prefs.getInt("ceremony", -1), random);
        // Rampenlicht zeigt nur auf eine Person
        while (next == SPOT && party.winners().contains(" & ")) next = next(prefs.getInt("ceremony", -1), random);
        show = next;
        prefs.edit().putInt("ceremony", show).apply();
        FrameLayout root = new FrameLayout(c);
        Stage stage = new Stage(c, party, show, random.nextInt(FINALES), random);
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout row = new LinearLayout(c);
        int pad = Math.round(12 * c.getResources().getDisplayMetrics().density);
        row.setPadding(pad, 0, pad, pad);
        row.addView(button("Weiterspielen", 0, SongCard.LIME, Color.WHITE, goOn), new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, -2, 1);
        gap.setMarginStart(pad);
        row.addView(button("Neue Partie", SongCard.YELLOW, SongCard.PINK, SongCard.NIGHT, again), gap);
        root.addView(row, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        Button close = button("✕", 0, SongCard.CYAN, Color.WHITE, () -> { });
        close.setContentDescription("Siegerehrung schließen");
        close.setPadding(0, 0, 0, 0);
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(pad * 14 / 3, pad * 14 / 3, Gravity.TOP | Gravity.END);
        close.setMinHeight(0);
        close.setMinWidth(0);
        corner.setMargins(0, pad * 2 / 3, pad * 2 / 3, 0);
        root.addView(close, corner);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN);
        setContentView(root);
        getWindow().setLayout(-1, -1);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private Button button(String label, int fill, int line, int ink, Runnable r) {
        Button b = new Button(getContext());
        b.setText(label);
        b.setAllCaps(false);
        MainActivity.style(b, fill, line, ink);
        b.setMinHeight(Math.round(72 * getContext().getResources().getDisplayMetrics().density));
        b.setOnClickListener(v -> {
            dismiss();
            r.run();
        });
        return b;
    }

    private static final class Stage extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Party party;
        private final List<Integer> order;
        private final int[] places;
        private final int show, finale;
        private final List<String> jokes;
        private final String won; // eine Person oder mehrere
        private final float d = getResources().getDisplayMetrics().density;
        private long start = SystemClock.uptimeMillis();
        private int cue = -1; // letzter gespielter Ton, damit jeder nur einmal kommt
        private Shader night;

        Stage(Context c, Party party, int show, int finale, Random random) {
            super(c);
            this.party = party;
            this.show = show;
            this.finale = finale;
            order = ranking(party);
            jokes = jokes(party, order, random);
            won = party.winners();
            places = places(party, order);
            paint.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            StringBuilder s = new StringBuilder("Siegerehrung.");
            for (int i = 0; i < places.length; i++) s.append(" Platz ").append(places[i]).append(": ").append(name(i)).append(", ").append(cards(i)).append('.');
            for (int i = 0; i < places.length; i++) s.append(' ').append(name(i)).append(' ').append(jokes.get(i)).append('.');
            setContentDescription(s);
            if (!ValueAnimator.areAnimatorsEnabled()) start -= SHOW + 3 * STEP + FINALE;
            setOnClickListener(v -> { // Antippen überspringt die Show
                if (SystemClock.uptimeMillis() - start < SHOW) start = SystemClock.uptimeMillis() - SHOW;
            });
        }

        private String name(int rank) {
            return party.players.get(order.get(rank)).name;
        }

        private String cards(int rank) {
            for (Party.Player p : party.players) if (p.goal != Party.GOAL) return party.players.get(order.get(rank)).score();
            int n = party.players.get(order.get(rank)).years.size();
            return n + (n == 1 ? " Karte" : " Karten");
        }

        private int color(int rank) {
            return COLORS[order.get(rank) % COLORS.length];
        }

        private void sound(int id, int tone, int millis) {
            if (id <= cue) return;
            cue = id;
            Sound.play(tone, millis);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            night = new LinearGradient(0, 0, 0, h, new int[] {0xFF2B0B52, 0xFF7A1C7D, SongCard.NIGHT}, new float[] {0, 0.62f, 1}, Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas g) {
            long t = SystemClock.uptimeMillis() - start;
            float w = getWidth(), h = getHeight();
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(night);
            g.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            beams(g, w, h, t);
            if (t < SHOW) {
                float u = t / (float) SHOW;
                float above = h - 72 * d; // über den Knöpfen
                if (show == RACE) race(g, w, above, u);
                else if (show == SPOT) spot(g, w, above, u);
                else if (show == ENVELOPE) envelope(g, w, above, u);
                else curtain(g, w, h, Math.max(0, (u - 0.85f) / 0.15f), t);
            } else {
                podium(g, w, h, t - SHOW);
                if (show == CURTAIN && t < SHOW + 700) curtain(g, w, h, 1 + (t - SHOW) / 700f, t);
            }
            if (t < SHOW + 3 * STEP + FINALE) postInvalidateOnAnimation();
        }

        private void beams(Canvas g, float w, float h, long t) {
            for (int i = 0; i < 4; i++) {
                float x = w * (i + 0.5f) / 4, aim = x + (float) Math.sin(t / 900.0 + i * 1.7) * w * 0.35f;
                paint.setColor(COLORS[i]);
                paint.setAlpha(34);
                path.rewind();
                path.moveTo(x - 6 * d, 0);
                path.lineTo(x + 6 * d, 0);
                path.lineTo(aim + w * 0.16f, h * 0.8f);
                path.lineTo(aim - w * 0.16f, h * 0.8f);
                path.close();
                g.drawPath(path, paint);
            }
        }

        // ---------- Die Shows ----------

        /** open: 0 bis 1 kurzes Zucken vor dem Öffnen, 1 bis 2 geht der Vorhang auf. */
        private void curtain(Canvas g, float w, float h, float open, long t) {
            float gone = open <= 1 ? 0 : (open - 1) * (open - 1), wide = w / 2 * (1 - gone);
            for (int side = 0; side < 2; side++) {
                int folds = 7;
                for (int i = 0; i < folds; i++) {
                    float a = wide * i / folds, b = wide * (i + 1) / folds;
                    paint.setColor(i % 2 == 0 ? 0xFFC2185B : 0xFF8E1149);
                    if (side == 0) g.drawRect(a, 0, b + 1, h, paint);
                    else g.drawRect(w - b - 1, 0, w - a, h, paint);
                }
            }
            paint.setColor(SongCard.YELLOW);
            g.drawRect(0, 0, w, 14 * d, paint);
            if (open > 1) return;
            float x = w / 2 + (float) Math.sin(t / 420.0) * w * 0.25f, y = h * 0.42f + (float) Math.cos(t / 610.0) * h * 0.12f;
            paint.setColor(0x44FFFFFF);
            g.drawCircle(x, y, Math.min(w, h) * 0.34f, paint);
            int left = 3 - (int) (t * 3 / SHOW);
            sound(3 - left, ToneGenerator.TONE_PROP_BEEP, 200);
            float beat = 1 - (t * 3 % SHOW) / (float) SHOW;
            text(g, "Vorhang auf in", w / 2, h * 0.27f, 30 * d, w, Color.WHITE);
            text(g, String.valueOf(left), w / 2, h * 0.52f, Math.min(170 * d, h * 0.36f) * (0.65f + 0.35f * beat), w, SongCard.YELLOW);
        }

        private void race(Canvas g, float w, float h, float u) {
            text(g, "Das große Plattenrennen", w / 2, h * 0.12f, 30 * d, w, Color.WHITE);
            int n = order.size();
            float top = h * 0.17f, lane = Math.min(h * 0.68f / n, 130 * d), r = Math.min(lane * 0.3f, 30 * d);
            float from = 20 * d + r, to = w - 28 * d - r, end = to + r;
            for (int i = 0; i < 2 * n * 4; i++) { // Ziellinie
                paint.setColor(i % 2 == 0 ? Color.WHITE : SongCard.NIGHT);
                g.drawRect(end, top + lane * i / 8, end + 8 * d, top + lane * (i + 1) / 8, paint);
            }
            sound((int) (u * 10), ToneGenerator.TONE_PROP_BEEP, 60);
            for (int rank = 0; rank < n; rank++) {
                int who = order.get(rank); // Bahnen in Sitzreihenfolge, sonst verrät die Bahn den Platz
                float y = top + lane * (who + 0.62f), run = Math.min(1, u / 0.92f);
                float goal = places[rank] == 1 ? 1 : 0.92f - 0.07f * places[rank];
                float wobble = (float) (Math.sin(Math.PI * run) * Math.sin(run * 8 + who * 2.1) * 0.16);
                float x = from + (to - from) * Math.max(0, Math.min(1, goal * run + wobble));
                paint.setColor(0x33FFFFFF);
                g.drawRect(from - r, y + r, end, y + r + 2 * d, paint);
                text(g, name(rank), from - r + 60 * d, y - r - 3 * d, Math.min(18 * d, lane * 0.34f), 150 * d, color(rank));
                disc(g, x, y, r, rank, x / r * 57);
            }
        }

        private void spot(Canvas g, float w, float h, float u) {
            text(g, "Wer steht im Rampenlicht?", w / 2, h * 0.12f, 28 * d, w, Color.WHITE);
            int n = order.size();
            float run = Math.min(1, u / 0.8f);
            int steps = n * 5 + order.get(0), at = (int) (steps * (1 - (1 - run) * (1 - run)));
            sound(at, run < 1 ? ToneGenerator.TONE_PROP_BEEP : ToneGenerator.TONE_PROP_ACK, run < 1 ? 50 : 300);
            int cols = GameLayout.wide((int) w, (int) h) ? (n < 5 ? n : (n + 1) / 2) : n < 3 ? 1 : 2, rows = (n + cols - 1) / cols;
            float cell = Math.min(h * 0.68f / rows, w / cols), r = cell * 0.27f;
            for (int rank = 0; rank < n; rank++) {
                int who = order.get(rank);
                int inRow = who / cols < rows - 1 || n % cols == 0 ? cols : n % cols; // letzte Reihe mittig
                float x = w / 2 + w / cols * (who % cols - (inRow - 1) / 2f), y = h * 0.17f + h * 0.68f * (who / cols + 0.45f) / rows;
                boolean lit = at % n == who;
                if (lit) {
                    paint.setColor(SongCard.YELLOW);
                    paint.setAlpha(90);
                    path.rewind();
                    path.moveTo(w / 2, 0);
                    path.lineTo(x + r * 1.5f, y);
                    path.lineTo(x - r * 1.5f, y);
                    path.close();
                    g.drawPath(path, paint);
                    paint.setAlpha(255);
                    g.drawCircle(x, y, r * 1.45f, paint);
                }
                disc(g, x, y, r, rank, 0);
                float size = Math.min(22 * d, cell * 0.2f);
                text(g, name(rank), x, y + r * 1.45f + size * 1.1f, size, w / cols - 16 * d, lit ? SongCard.YELLOW : 0xAAFFFFFF);
            }
        }

        private void envelope(Canvas g, float w, float h, float u) {
            text(g, "Und gewonnen hat …", w / 2, h * 0.14f, 30 * d, w, Color.WHITE);
            float shake = u < 0.5f ? (float) Math.sin(u * 90) * 10 * d * u * 2 : 0;
            float flap = clamp((u - 0.5f) / 0.12f), out = clamp((u - 0.6f) / 0.2f);
            out = out * out * (3 - 2 * out);
            float half = Math.min(Math.min(w * 0.4f, 170 * d), h * 0.26f), tall = half * 0.62f, x = w / 2 + shake, y = h * 0.6f;
            if (u < 0.5f) sound((int) (u * 16), ToneGenerator.TONE_PROP_BEEP, 60);
            else if (out > 0) sound(100, ToneGenerator.TONE_PROP_ACK, 300);
            paint.setColor(0xFFC98A12); // Innenseite und offene Lasche
            g.drawRect(x - half, y - tall, x + half, y + tall, paint);
            if (flap > 0) triangle(g, x, y - tall, half, -tall * flap);
            float card = y - tall * 0.8f - out * tall * 1.5f; // Karte rutscht nach oben heraus
            paint.setColor(Color.WHITE);
            g.drawRoundRect(x - half * 0.88f, card, x + half * 0.88f, card + tall * 1.6f, 10 * d, 10 * d, paint);
            if (out > 0) {
                text(g, "Platz 1", x, card + tall * 0.4f, Math.min(20 * d, tall * 0.2f), half * 1.6f, 0xFFC2185B);
                text(g, won, x, card + tall * 0.95f, Math.min(44 * d, tall * 0.45f), half * 1.6f, SongCard.NIGHT);
            }
            paint.setColor(SongCard.YELLOW); // Vorderseite verdeckt den Rest der Karte
            path.rewind();
            path.moveTo(x - half, y - tall);
            path.lineTo(x, y + tall * 0.15f);
            path.lineTo(x + half, y - tall);
            path.lineTo(x + half, y + tall);
            path.lineTo(x - half, y + tall);
            path.close();
            g.drawPath(path, paint);
            if (flap < 1) {
                paint.setColor(SongCard.ORANGE);
                triangle(g, x, y - tall, half, tall * 1.2f * (1 - flap));
                if (flap == 0) {
                    paint.setColor(SongCard.PINK);
                    g.drawCircle(x, y + tall * 0.15f, 20 * d, paint);
                }
            }
        }

        private void triangle(Canvas g, float x, float y, float half, float tall) {
            path.rewind();
            path.moveTo(x - half, y);
            path.lineTo(x + half, y);
            path.lineTo(x, y + tall);
            path.close();
            g.drawPath(path, paint);
        }

        // ---------- Treppchen ----------

        private void podium(Canvas g, float w, float h, long t) {
            int n = Math.min(3, order.size());
            // Quer steht das Treppchen rechts und der Text links daneben
            boolean wide = GameLayout.wide((int) w, (int) h);
            float mid = wide ? w * 0.7f : w / 2, room = wide ? w * 0.42f : w, words = wide ? w * 0.22f : w / 2;
            // Zu jeder Person ein Spruch: mit Platz in zwei Zeilen, sonst in einer
            float area = wide ? h * 0.7f - 76 * d - 30 * d : h * 0.27f;
            boolean two = area >= order.size() * 50 * d;
            float line = two ? 50 * d : Math.min(28 * d, area / order.size());
            float base = wide ? h - 76 * d : h - 96 * d - 12 * d - order.size() * line;
            float block = Math.min(Math.min(w * (wide ? 0.17f : 0.3f), 150 * d), h * 0.27f), unit = Math.min(h * 0.11f, 110 * d), r = block * 0.3f;
            if (!wide) unit = Math.min(unit, (base - h * 0.12f - 3 * r - 66 * d) / 3); // Platz für die Überschrift
            for (int rank = n - 1; rank >= 0; rank--) {
                float up = clamp((t - (n - 1 - rank) * STEP) / 600f);
                if (up == 0) continue;
                boolean first = places[rank] == 1;
                sound(200 + n - rank, first ? ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD : ToneGenerator.TONE_PROP_BEEP2, first ? 700 : 250);
                up = 1 + 2.7f * (float) Math.pow(up - 1, 3) + 1.7f * (float) Math.pow(up - 1, 2); // leichtes Überschwingen
                float x = mid + (rank == 0 ? 0 : rank == 1 ? -1 : 1) * (block + 4 * d);
                float tall = unit * (places[rank] == 1 ? 3 : places[rank] == 2 ? 2.1f : 1.4f) * up, top = base - tall;
                paint.setColor(color(rank));
                g.drawRoundRect(x - block / 2, top, x + block / 2, base + 12 * d, 10 * d, 10 * d, paint);
                paint.setColor(0x33000000); // Schattenseite
                g.drawRect(x + block * 0.36f, top + 10 * d, x + block / 2, base, paint);
                text(g, String.valueOf(places[rank]), x, top + Math.min(tall, unit * 0.95f), unit * 0.8f, block, SongCard.NIGHT);
                float jump = first && t > n * STEP && t < 3 * STEP + FINALE ? Math.abs((float) Math.sin(t / 220.0)) * 12 * d : 0;
                float y = top - r - 4 * d - jump;
                text(g, cards(rank), x, y - r - (first ? r * 0.8f : 8 * d), 15 * d, block, Color.WHITE);
                text(g, name(rank), x, y - r - (first ? r * 0.8f : 8 * d) - 20 * d, first ? 26 * d : 20 * d, block, color(rank));
                disc(g, x, y, r, rank, 0);
                if (first) crown(g, x, y - r * 0.85f, r);
            }
            paint.setColor(SongCard.NIGHT);
            g.drawRect(0, base, w, h, paint);
            if (t < n * STEP) return;
            text(g, won + (won.contains(" & ") ? " gewinnen!" : " gewinnt!"), words, h * (wide ? 0.24f : 0.12f), 42 * d, wide ? room : room - 72 * d, SongCard.YELLOW);
            float y = (wide ? h * 0.24f + 14 * d : base + 6 * d) + (two ? 22 * d : line * 0.75f);
            for (int i = 0; i < order.size(); i++, y += line) {
                String who = i < 3 ? name(i) : places[i] + ". " + name(i) + " (" + cards(i) + ")";
                if (two) {
                    text(g, who, words, y, 19 * d, room, color(i));
                    text(g, jokes.get(i), words, y + 20 * d, 16 * d, room, Color.WHITE);
                } else pair(g, i < 3 ? who : places[i] + ". " + name(i), " " + jokes.get(i), words, y, Math.min(17 * d, line * 0.7f), room, color(i));
            }
            finale(g, w, h, t - n * STEP);
        }

        private void finale(Canvas g, float w, float h, long t) {
            float fade = 1 - clamp((t - FINALE + 2500) / 1500f);
            if (fade == 0) return;
            int alpha = (int) (255 * fade);
            if (finale == 1) { // Feuerwerk
                for (int b = 0; b < 4; b++) {
                    long own = t + b * 420, round = own / 1700;
                    float u = own % 1700 / 1700f, x = w * (0.15f + 0.7f * noise(round * 7 + b)), y = h * (0.12f + 0.3f * noise(round * 13 + b * 3));
                    paint.setColor(COLORS[(int) ((round + b) % COLORS.length)]);
                    paint.setAlpha((int) (alpha * (1 - u)));
                    for (int i = 0; i < 20; i++) {
                        double way = i * Math.PI / 10;
                        float far = w * 0.24f * (float) Math.sqrt(u);
                        g.drawCircle(x + (float) Math.cos(way) * far, y + (float) Math.sin(way) * far + u * u * 40 * d, (5 - 3 * u) * d, paint);
                    }
                }
                return;
            }
            for (int i = 0; i < 60; i++) { // Konfetti oder Notenregen
                float speed = 0.16f + 0.14f * noise(i * 5), way = t / 1000f * speed - noise(i * 3) * 0.9f;
                if (way < 0) continue;
                float x = w * noise(i) + (float) Math.sin(t / 500.0 + i) * 14 * d, y = way % 1 * h;
                paint.setColor(COLORS[i % COLORS.length]);
                paint.setAlpha(alpha);
                g.save();
                g.translate(x, y);
                if (finale == 2) {
                    g.rotate((float) Math.sin(t / 400.0 + i) * 20);
                    g.drawOval(-7 * d, -5 * d, 5 * d, 4 * d, paint);
                    g.drawRect(3 * d, -26 * d, 5 * d, 0, paint);
                    g.drawRect(3 * d, -26 * d, 13 * d, -21 * d, paint);
                } else {
                    g.rotate(t / 4f + i * 40);
                    g.drawRect(-5 * d, -3 * d, 5 * d, 3 * d, paint);
                }
                g.restore();
            }
        }

        // ---------- Bausteine ----------

        /** Schallplatte in der Farbe der Person, Anfangsbuchstabe auf dem Etikett. */
        private void disc(Canvas g, float x, float y, float r, int rank, float angle) {
            paint.setColor(SongCard.NIGHT);
            g.drawCircle(x, y, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(r * 0.06f);
            paint.setColor(color(rank));
            g.drawCircle(x, y, r * 0.97f, paint);
            paint.setColor(0x55FFFFFF);
            g.drawCircle(x, y, r * 0.8f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color(rank));
            g.drawCircle(x, y, r * 0.62f, paint);
            g.save();
            g.rotate(angle, x, y);
            String s = name(rank);
            text(g, s.substring(0, s.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.GERMAN), x, y + r * 0.3f, r * 0.85f, r * 2, SongCard.NIGHT);
            g.restore();
        }

        private void crown(Canvas g, float x, float y, float r) {
            float a = r * 0.62f, t = r * 0.7f;
            path.rewind();
            path.moveTo(x - a, y);
            path.lineTo(x - a * 1.15f, y - t);
            path.lineTo(x - a * 0.5f, y - t * 0.5f);
            path.lineTo(x, y - t * 1.15f);
            path.lineTo(x + a * 0.5f, y - t * 0.5f);
            path.lineTo(x + a * 1.15f, y - t);
            path.lineTo(x + a, y);
            path.close();
            paint.setColor(0xFFFFC928);
            g.drawPath(path, paint);
            paint.setColor(SongCard.PINK);
            g.drawCircle(x, y - t * 0.3f, r * 0.1f, paint);
        }

        private void text(Canvas g, String s, float x, float y, float size, float room, int color) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(size);
            float width = paint.measureText(s), max = room - (room == getWidth() ? 32 * d : 4 * d);
            if (width > max) paint.setTextSize(size * max / width);
            paint.setColor(color);
            g.drawText(s, x, y, paint);
        }

        /** Name in der eigenen Farbe, dahinter der Spruch. */
        private void pair(Canvas g, String name, String joke, float x, float y, float size, float room, int color) {
            paint.setTextSize(size);
            float max = room - 24 * d, width = paint.measureText(name + joke);
            if (width > max) paint.setTextSize(size * max / width);
            float left = x - paint.measureText(name + joke) / 2;
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(color);
            g.drawText(name, left, y, paint);
            paint.setColor(Color.WHITE);
            g.drawText(joke, left + paint.measureText(name), y, paint);
        }

        private static float clamp(float v) {
            return Math.max(0, Math.min(1, v));
        }

        /** Gleichbleibende Zufallszahl zwischen 0 und 1. */
        private static float noise(long i) {
            double v = Math.sin(i * 12.9898 + 4.1) * 43758.5453;
            return (float) (v - Math.floor(v));
        }
    }
}
