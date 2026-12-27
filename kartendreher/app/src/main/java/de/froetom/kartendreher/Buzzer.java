package de.froetom.kartendreher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Handy in der Tischmitte: Der ganze Bildschirm sind Farbfelder, das erste getroffene zählt. */
final class Buzzer extends Dialog {
    static final int SECONDS = 10;
    /** Der Finger vom Knopf davor soll nicht gleich zählen. */
    static final int ARM = 700;
    private static final int SHOW_WINNER = 1300;
    private static final int[] COLORS = {SongCard.YELLOW, SongCard.CYAN, SongCard.PINK, 0xFF8CFF6B, SongCard.ORANGE, 0xFFC79BFF};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Field> fields = new ArrayList<>();
    private final LinearLayout board;
    private final Clock clock;
    private final Button skip;
    private final IntConsumer done;
    private final long opened = SystemClock.uptimeMillis();
    private boolean hit;

    /** done bekommt die Stelle in names, oder -1, wenn niemand gedrückt hat. */
    Buzzer(Context c, List<String> names, IntConsumer done) {
        super(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        this.done = done;
        setCancelable(false); // eine flache Hand löst leicht die Zurück-Geste aus; dafür gibt es den Knopf unten
        FrameLayout root = new FrameLayout(c);
        board = new LinearLayout(c);
        board.setOrientation(LinearLayout.VERTICAL);
        board.setMotionEventSplittingEnabled(true);
        int n = names.size();
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        boolean wide = GameLayout.wide(m.widthPixels, m.heightPixels);
        if (wide) board.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; wide && i < n; ) { // quer: Spalten, die Felder zeigen nach oben und unten
            boolean pair = n > 2 && i + 1 < n;
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(field(i, names.get(i), pair ? 180 : n == 1 ? 0 : i == 0 ? 90 : -90), new LinearLayout.LayoutParams(-1, 0, 1));
            if (pair) col.addView(field(i + 1, names.get(i + 1), 0), new LinearLayout.LayoutParams(-1, 0, 1));
            board.addView(col, new LinearLayout.LayoutParams(0, -1, 1));
            i += pair ? 2 : 1;
        }
        for (int i = 0; !wide && i < n; ) {
            // Zu zweit liegen sich die Felder gegenüber, ab drei Personen zeigen sie nach links und rechts
            boolean pair = n > 2 && i + 1 < n;
            LinearLayout row = new LinearLayout(c);
            row.addView(field(i, names.get(i), pair ? 90 : n == 2 && i == 0 ? 180 : 0), new LinearLayout.LayoutParams(0, -1, 1));
            if (pair) row.addView(field(i + 1, names.get(i + 1), -90), new LinearLayout.LayoutParams(0, -1, 1));
            board.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            i += pair ? 2 : 1;
        }
        // Eigener Streifen unter den Feldern, damit beim Hauen niemand aus Versehen abbricht
        int bar = Math.round(88 * c.getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams above = new FrameLayout.LayoutParams(-1, -1);
        above.bottomMargin = bar;
        root.addView(board, above);
        skip = new Button(c);
        skip.setText("Kein Veto, weiter");
        skip.setAllCaps(false);
        MainActivity.style(skip, 0, SongCard.VIOLET, Color.WHITE);
        skip.setOnClickListener(v -> {
            if (!hit && SystemClock.uptimeMillis() - opened >= ARM) finish(-1);
        });
        root.addView(skip, new FrameLayout.LayoutParams(-1, bar, Gravity.BOTTOM));
        clock = new Clock(c);
        int size = Math.round((wide ? 84 : 104) * c.getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams middle = new FrameLayout.LayoutParams(size, size, n == 1 ? Gravity.TOP | Gravity.CENTER_HORIZONTAL : Gravity.CENTER);
        if (n > 1) middle.bottomMargin = bar;
        root.addView(clock, middle);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN);
        setContentView(root);
        getWindow().setLayout(-1, -1);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        tick(SECONDS);
        // Beim Hauen kippt das Handy leicht: Die Felder dürfen sich dabei nicht drehen
        Activity a = (Activity) c;
        int before = a.getRequestedOrientation();
        a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
        setOnDismissListener(x -> a.setRequestedOrientation(before));
    }

    @SuppressLint("ClickableViewAccessibility") // Klick für Vorlesehilfen ist ebenfalls gesetzt
    private Field field(int i, String name, int angle) {
        Field f = new Field(getContext(), name, COLORS[i % COLORS.length], angle);
        f.setOnClickListener(v -> slam(i));
        f.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) slam(i); // schon die Berührung zählt, nicht erst das Loslassen
            return true;
        });
        fields.add(f);
        return f;
    }

    private void tick(int left) {
        if (left == 0) {
            finish(-1);
            return;
        }
        clock.show(left);
        handler.postDelayed(() -> tick(left - 1), 1000);
    }

    private void slam(int i) {
        if (hit || SystemClock.uptimeMillis() - opened < ARM) return;
        hit = true;
        handler.removeCallbacksAndMessages(null);
        Field f = fields.get(i);
        f.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        Sound.play(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 400);
        clock.setVisibility(View.GONE);
        skip.setVisibility(View.GONE);
        for (int r = 0; r < board.getChildCount(); r++) if (board.getChildAt(r) != f.getParent()) board.getChildAt(r).setVisibility(View.GONE);
        for (Field o : fields) if (o != f) o.setVisibility(View.GONE);
        f.win();
        handler.postDelayed(() -> finish(i), SHOW_WINNER);
    }

    private void finish(int i) {
        if (!isShowing()) return;
        dismiss();
        done.accept(i);
    }

    @Override protected void onStop() {
        handler.removeCallbacksAndMessages(null);
        super.onStop();
    }

    private static final class Field extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String name;
        private final Vinyl record;
        private final int angle;
        private boolean won;

        Field(Context c, String name, int color, int angle) {
            super(c);
            this.name = name;
            record = new Vinyl(color, color, c.getResources().getDisplayMetrics().density, true);
            this.angle = angle;
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            setContentDescription("Veto: " + name);
        }

        void win() {
            won = true;
            invalidate();
        }

        @Override protected void onDraw(Canvas g) {
            float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
            g.drawColor(Color.BLACK);
            int edge = Math.round(4 * d);
            record.setBounds(edge, edge, (int) w - edge, (int) h - edge);
            record.draw(g);
            paint.setColor(SongCard.NIGHT);
            g.rotate(angle, w / 2, h / 2);
            float room = (angle % 180 == 0 ? w : h) - 48 * d;
            d *= Math.min(1, (angle % 180 == 0 ? h : w) / (190 * d)); // flache Felder: alles kleiner
            if (!won) g.translate(0, 22 * d); // näher an die Person, weg vom Countdown
            String top = won ? "STOPP!" : name, bottom = won ? name : "Veto? Hau drauf!";
            line(g, top, w / 2, h / 2 + 4 * d, 64 * d, room);
            line(g, bottom, w / 2, h / 2 + 44 * d, won ? 44 * d : 20 * d, room);
        }

        private void line(Canvas g, String s, float x, float y, float size, float room) {
            paint.setTextSize(size);
            float width = paint.measureText(s);
            if (width > room) paint.setTextSize(size * room / width);
            g.drawText(s, x, y, paint);
        }
    }

    /** Countdown in der Mitte; lässt Schläge zu den Feldern durch. */
    private static final class Clock extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int left;

        Clock(Context c) {
            super(c);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void show(int left) {
            this.left = left;
            invalidate();
        }

        @Override protected void onDraw(Canvas g) {
            float r = getWidth() / 2f;
            paint.setColor(SongCard.NIGHT);
            g.drawCircle(r, r, r - r / 12, paint);
            paint.setColor(left <= 3 ? SongCard.PINK : Color.WHITE);
            paint.setTextSize(r);
            g.drawText(String.valueOf(left), r, r * 1.36f, paint);
        }
    }
}
