package de.froetom.kartendreher;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;

/** Die Spielkarte: Rückseite mit Neonringen, die zur Musik tanzen; beim Auflösen dreht sie sich um und zeigt das Jahr. */
final class SongCard extends FrameLayout {
    static final int NIGHT = 0xFF12071F, PINK = 0xFFFF4FA3, CYAN = 0xFF2BE4FF, YELLOW = 0xFFFFE14A, VIOLET = 0xFFA974FF, LIME = 0xFF8CFF6B, ORANGE = 0xFFFF9A3D;
    private static final int[] NEON = {PINK, CYAN, YELLOW, VIOLET, LIME, ORANGE};
    private static final int[][] FRONTS = {{YELLOW, PINK}, {CYAN, VIOLET}, {ORANGE, YELLOW}, {LIME, CYAN}, {PINK, ORANGE}, {VIOLET, PINK}};
    private static final long PARTY = 1600;

    private final Back back;
    private final LinearLayout front;
    private final TextView head, artist, year, title, known;
    private final Button other;
    private String[] card, original; // Interpret, Jahr, Titel, Überschrift, bekannt durch, Knopf zur anderen Seite
    private String[] shown;
    private ObjectAnimator shake;
    private int number;
    private final Paint confetti = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long party;
    /** Urteil in der Partie: erst groß über der Karte, dann als Siegel in der Ecke. */
    static final int NONE = 0, RIGHT = 1, WRONG = 2, VETO = 3;
    private static final int FLIP = 450, STAMP = 300, HOLD = 1100, SHRINK = 350;
    private final Paint stamp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mark = new Path(), drawn = new Path();
    private final PathMeasure measure = new PathMeasure();
    private int verdict;
    private int limit = Integer.MAX_VALUE;
    private long judged;

    SongCard(Context c) {
        super(c);
        back = new Back(c);
        addView(back);
        front = new LinearLayout(c);
        front.setOrientation(LinearLayout.VERTICAL);
        artist = text("sans-serif-medium", 6, 30);
        year = text("sans-serif-black", 10, 120);
        title = text("sans-serif-medium", 6, 30);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.ITALIC));
        head = small();
        known = small();
        other = new Button(c);
        other.setAllCaps(false);
        other.setOnClickListener(v -> {
            show(shown == original ? card : original);
            turn(front, true);
        });
        MainActivity.style(other, NIGHT, NIGHT, Color.WHITE);
        other.setTextSize(15);
        other.setMinHeight(dp(48));
        front.setGravity(Gravity.CENTER_HORIZONTAL);
        front.addView(head);
        front.addView(artist, new LinearLayout.LayoutParams(-1, 0, 3));
        front.addView(year, new LinearLayout.LayoutParams(-1, 0, 4));
        front.addView(title, new LinearLayout.LayoutParams(-1, 0, 3));
        front.addView(known);
        front.addView(other, new LinearLayout.LayoutParams(-2, -2));
        front.setVisibility(GONE);
        addView(front);
    }

    private TextView text(String font, int min, int max) {
        TextView t = new TextView(getContext());
        t.setGravity(Gravity.CENTER);
        t.setTextColor(NIGHT);
        t.setTypeface(Typeface.create(font, Typeface.NORMAL));
        t.setAutoSizeTextTypeUniformWithConfiguration(min, max, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return t;
    }

    private TextView small() {
        TextView t = new TextView(getContext());
        t.setGravity(Gravity.CENTER);
        t.setTextColor(NIGHT);
        t.setTextSize(15);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Neue Karte, verdeckt. older: [Interpret, Titel, Jahr, Art, bekannt durch] des älteren Lieds oder null. */
    void set(String artistName, String titleName, String yearText, int number, JSONArray older) {
        flip(false);
        this.number = number;
        original = null;
        String there = "";
        if (older != null) {
            String kind = older.optString(3), fame = older.optString(4);
            there = ("s".equals(kind) ? "Vorlage: " : "Original: ") + older.optString(2) + "  ›";
            original = new String[] {older.optString(0), older.optString(2), older.optString(1),
                    "s".equals(kind) ? "Darauf baut das Lied auf" : "r".equals(kind) ? "Die erste Fassung" : "Das Original",
                    fame.isEmpty() ? "" : "Bekannt durch " + fame, "‹  Zurück zur Karte"};
        }
        card = new String[] {artistName, yearText, titleName, "", "", there};
        show(card);
    }

    private void show(String[] side) {
        shown = side;
        artist.setText(side[0]);
        year.setText(side[1]);
        title.setText(side[2]);
        label(head, side[3]);
        label(known, side[4]);
        label(other, side[5]);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, front(side == card ? number : number + 1));
        g.setCornerRadius(radius());
        front.setBackground(g);
    }

    private static void label(TextView t, String s) {
        t.setText(s);
        t.setVisibility(s.isEmpty() ? GONE : VISIBLE);
    }

    static int[] front(int number) {
        return FRONTS[number % FRONTS.length];
    }

    boolean open() {
        return front.getVisibility() == VISIBLE;
    }

    void flip(boolean open) {
        if (open == open()) return;
        front.setVisibility(open ? VISIBLE : GONE);
        back.setVisibility(open ? GONE : VISIBLE);
        party = 0;
        judge(NONE, false);
        if (open) show(card); // immer zuerst die Karte, das Original erst auf Wunsch
        if (!turn(open ? front : back, open) || !open) return;
        party = SystemClock.uptimeMillis();
        invalidate();
    }

    /** Größte Kantenlänge in Pixeln. */
    void limit(int px) {
        limit = px;
        requestLayout();
    }

    int verdict() {
        return verdict;
    }

    /** Nach flip(true): richtig gelegt, falsch gelegt, oder falsch und jemand holt die Karte per Veto. */
    void judge(int verdict, boolean show) {
        this.verdict = verdict;
        if (shake != null) shake.cancel();
        front.setTranslationX(0);
        show &= verdict != NONE;
        boolean move = show && ValueAnimator.areAnimatorsEnabled();
        judged = move ? SystemClock.uptimeMillis() + FLIP : 0;
        if (verdict == WRONG) party = 0; // kein Konfetti
        else if (move) party = judged;
        if (show) {
            if (!BuildConfig.MEMES) Sound.play(verdict == RIGHT ? ToneGenerator.TONE_PROP_ACK : verdict == WRONG ? ToneGenerator.TONE_PROP_NACK : ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 400);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        if (move && verdict != RIGHT) {
            float d = dp(14);
            shake = ObjectAnimator.ofFloat(front, View.TRANSLATION_X, 0, -d, d, -d, d, -d / 2, d / 2, 0);
            shake.setStartDelay(FLIP);
            shake.setDuration(500);
            shake.start();
        }
        invalidate();
    }

    private void drawVerdict(Canvas c) {
        long t = judged == 0 ? Long.MAX_VALUE : SystemClock.uptimeMillis() - judged;
        if (t < 0) {
            postInvalidateOnAnimation();
            return;
        }
        float d = getResources().getDisplayMetrics().density, half = front.getWidth() / 2f;
        float in = Math.min(1, t / (float) STAMP), out = t < HOLD ? 0 : Math.min(1, (t - HOLD) / (float) SHRINK);
        out = out * out * (3 - 2 * out);
        int color = verdict == RIGHT ? LIME : verdict == WRONG ? PINK : ORANGE;
        float midX = getWidth() / 2f, midY = getHeight() / 2f;
        c.save();
        c.translate(front.getTranslationX(), 0);
        // Rand in der Farbe des Urteils bleibt stehen
        stamp.setStyle(Paint.Style.STROKE);
        stamp.setColor(color);
        stamp.setStrokeWidth(5 * d);
        c.drawRoundRect(midX - half, midY - half, midX + half, midY + half, radius(), radius(), stamp);
        stamp.setStyle(Paint.Style.FILL);
        stamp.setColor(NIGHT);
        stamp.setAlpha((int) (205 * in * (1 - out)));
        c.drawRoundRect(midX - half, midY - half, midX + half, midY + half, radius(), radius(), stamp);

        float big = half * 0.52f * (1.5f - 0.5f * in), seal = Math.min(19 * d, half * 0.19f), r = big + (seal - big) * out;
        float edge = half - seal * 0.5f, x = midX + edge * out, y = midY - half * 0.12f * (1 - out) - edge * out;
        stamp.setColor(NIGHT);
        c.drawCircle(x, y, r, stamp);
        stamp.setStyle(Paint.Style.STROKE);
        stamp.setStrokeCap(Paint.Cap.ROUND);
        stamp.setStrokeJoin(Paint.Join.ROUND);
        stamp.setColor(color);
        stamp.setStrokeWidth(r * 0.12f);
        c.drawCircle(x, y, r, stamp);
        mark.rewind();
        if (verdict == RIGHT) {
            mark.moveTo(x - r * 0.45f, y + r * 0.05f);
            mark.lineTo(x - r * 0.12f, y + r * 0.38f);
            mark.lineTo(x + r * 0.48f, y - r * 0.32f);
        } else {
            mark.moveTo(x - r * 0.38f, y - r * 0.38f);
            mark.lineTo(x + r * 0.38f, y + r * 0.38f);
            mark.moveTo(x + r * 0.38f, y - r * 0.38f);
            mark.lineTo(x - r * 0.38f, y + r * 0.38f);
        }
        stamp.setStrokeWidth(r * 0.2f);
        // Haken oder Kreuz schreibt sich Strich für Strich
        measure.setPath(mark, false);
        int lines = verdict == RIGHT ? 1 : 2, i = 0;
        float pen = Math.min(1, t / (STAMP * 1.6f)) * lines;
        do {
            drawn.rewind();
            measure.getSegment(0, measure.getLength() * Math.max(0, Math.min(1, pen - i)), drawn, true);
            c.drawPath(drawn, stamp);
            i++;
        } while (measure.nextContour());
        if (out < 1) {
            stamp.setStyle(Paint.Style.FILL);
            stamp.setTextAlign(Paint.Align.CENTER);
            stamp.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            stamp.setTextSize(half * 0.24f);
            stamp.setAlpha((int) (255 * in * (1 - out)));
            c.drawText(verdict == RIGHT ? "Richtig!" : verdict == WRONG ? "Falsch!" : "Veto gewinnt!", midX, midY + half * 0.76f, stamp);
        }
        c.restore();
        if (out < 1) postInvalidateOnAnimation();
    }

    private static boolean turn(View side, boolean open) {
        side.animate().cancel();
        if (!ValueAnimator.areAnimatorsEnabled()) return false;
        side.setCameraDistance(8000 * side.getResources().getDisplayMetrics().density);
        side.setRotationY(open ? -90 : 90);
        side.animate().rotationY(0).setDuration(450).setInterpolator(new OvershootInterpolator(1.4f));
        return true;
    }

    void play(boolean on) {
        back.play(on);
    }

    private float radius() {
        return 24 * getResources().getDisplayMetrics().density;
    }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(w, h);
        int side = Math.min(limit, Math.min(getMeasuredWidth(), getMeasuredHeight()) * 94 / 100);
        int exact = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY);
        int pad = side / 14;
        front.setPadding(pad, pad, pad, pad);
        front.measure(exact, exact);
        back.measure(exact, exact);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int side = front.getMeasuredWidth(), x = (r - l - side) / 2, y = (b - t - side) / 2;
        front.layout(x, y, x + side, y + side);
        back.layout(x, y, x + side, y + side);
    }

    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (verdict != NONE && open()) drawVerdict(c);
        float t = (SystemClock.uptimeMillis() - party) / (float) PARTY;
        if (party == 0 || t > 1) return;
        if (t < 0) { // erst dreht sich die Karte
            postInvalidateOnAnimation();
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < 48; i++) {
            double way = i * 2.399963; // goldener Winkel: gleichmäßig verteilt
            float far = getWidth() * (0.35f + 0.35f * ((i * 7) % 10) / 10f) * (float) Math.sqrt(t);
            float x = getWidth() / 2f + (float) Math.cos(way) * far;
            float y = getHeight() / 2f + (float) Math.sin(way) * far + t * t * 120 * d;
            confetti.setColor(NEON[i % NEON.length]);
            confetti.setAlpha((int) (255 * Math.min(1, 2 * (1 - t))));
            c.save();
            c.rotate(i * 40 + t * 500, x, y);
            c.drawRoundRect(x - 6 * d, y - 3 * d, x + 6 * d, y + 3 * d, 2 * d, 2 * d, confetti);
            c.restore();
        }
        postInvalidateOnAnimation();
    }

    /** Rückseite: Neonringe drehen sich gegeneinander, in der Mitte hüpfen Klangbalken. */
    private static final class Back extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean playing;
        private float beat; // Sekunden Musik bisher
        private long last;

        Back(Context c) {
            super(c);
            setContentDescription("Verdeckter Song");
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        void play(boolean on) {
            if (on == playing) return;
            playing = on;
            last = 0;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            boolean moving = playing && ValueAnimator.areAnimatorsEnabled();
            if (moving) {
                long now = getDrawingTime();
                if (last != 0) beat += (now - last) / 1000f;
                last = now;
            }
            float s = getWidth(), m = s / 2, corner = 24 * getResources().getDisplayMetrics().density;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF07020F);
            c.drawRoundRect(0, 0, s, s, corner, corner, paint);
            paint.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 7; i++) {
                float r = s * (0.225f + 0.037f * i);
                // Leinwand drehen statt neuer Bogen: So kann Android den gezeichneten Bogen wiederverwenden
                c.save();
                c.rotate(i * 67 + beat * (i % 2 == 0 ? 34 : -26) * (1 + i * 0.08f), m, m);
                neon(c, m, r, 210 + (i * 53) % 90, NEON[i % NEON.length], s);
                c.restore();
            }
            float w = s * 0.034f;
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 5; i++) {
                float h = s * (0.05f + 0.035f * (2 - Math.abs(i - 2)));
                if (playing) h = s * (0.045f + 0.085f * (float) Math.abs(Math.sin(beat * (3.1 + i * 0.7) + i * 1.3)));
                float x = m + (i - 2) * w * 1.7f;
                paint.setColor(NEON[i]);
                c.drawRoundRect(x - w / 2, m - h, x + w / 2, m + h, w / 2, w / 2, paint);
            }
            if (moving) postInvalidateDelayed(33); // 30 Bilder je Sekunde reichen und schonen den Akku
        }

        private void neon(Canvas c, float m, float r, float sweep, int color, float s) {
            float[] widths = {0.03f, 0.017f, 0.008f};
            int[] alphas = {38, 80, 255};
            for (int k = 0; k < 3; k++) {
                paint.setColor(Color.argb(alphas[k], Color.red(color), Color.green(color), Color.blue(color)));
                paint.setStrokeWidth(s * widths[k]);
                c.drawArc(m - r, m - r, m + r, m + r, 0, sweep, false, paint);
            }
        }
    }
}
