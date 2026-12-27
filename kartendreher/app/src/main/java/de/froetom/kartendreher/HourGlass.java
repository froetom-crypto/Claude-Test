package de.froetom.kartendreher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Sanduhr zum Raten: läuft einmal je Lied, sobald die Musik zu hören ist. Danach endet die Musik, gesperrt ist nichts. */
final class HourGlass extends View {
    static final int[] CHOICES = {30, 60, 90, 0}; // Sekunden, 0 = aus
    private static final int READY = 0, RUNNING = 1, OVER = 2, STOPPED = 3;
    private static final long TURN = 450; // so lange dauert das Umdrehen am Anfang

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path glass = new Path();
    private final Runnable tick = this::tick;
    Runnable onEnd = () -> { }; // Zeit ist um, auch wenn schon früher geraten wurde
    private final Runnable end = () -> onEnd.run();
    private int seconds, state;
    private long begin; // erster Ton des Liedes, 0 = noch keiner
    private boolean guessed;

    HourGlass(Context c, int seconds) {
        super(c);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        choose(seconds);
    }

    /** Andere Zeit. Läuft schon ein Lied, zählt die Zeit seit seinem ersten Ton mit. */
    void choose(int seconds) {
        if (seconds == this.seconds && begin != 0) return;
        this.seconds = seconds;
        if (begin == 0) ready();
        else count();
    }

    int seconds() {
        return seconds;
    }

    /** Neue Karte: Sand wieder oben. */
    void ready() {
        removeCallbacks(end);
        begin = 0;
        guessed = false;
        set(READY);
    }

    /** Musik läuft. Zählt nur beim ersten Mal je Karte, Pause und Wiederholen starten nicht neu. */
    void begin() {
        if (begin != 0) return;
        begin = SystemClock.uptimeMillis();
        count();
    }

    private void count() {
        removeCallbacks(end);
        long rest = begin + seconds * 1000L - SystemClock.uptimeMillis();
        if (seconds > 0) postDelayed(end, Math.max(0, rest));
        set(guessed || seconds == 0 ? STOPPED : rest > 0 ? RUNNING : OVER);
        tick();
    }

    /** Geraten oder aufgelöst. Die Musik endet trotzdem erst mit der Zeit. */
    void stop() {
        guessed = true;
        if (state == READY || state == RUNNING) set(STOPPED);
    }

    boolean running() {
        return state == RUNNING;
    }

    boolean over() {
        return state == OVER;
    }

    private void set(int next) {
        state = next;
        removeCallbacks(tick);
        setContentDescription(seconds == 0 ? "Sanduhr aus. Ändern" : state == OVER ? "Zeit ist um. Sanduhr ändern" : "Sanduhr, " + seconds + " Sekunden. Ändern");
        invalidate();
    }

    private float left() {
        return state == RUNNING ? Math.max(0, seconds - (SystemClock.uptimeMillis() - begin) / 1000f) : state == OVER ? 0 : seconds;
    }

    private void tick() {
        if (state != RUNNING) return;
        if (left() > 0) {
            invalidate();
            postDelayed(tick, 50);
            return;
        }
        set(OVER);
        if (getWindowVisibility() != VISIBLE) return;
        announceForAccessibility("Zeit ist um");
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        Sound.play(ToneGenerator.TONE_PROP_BEEP2, 400);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        removeCallbacks(end);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density, h = getHeight(), top = h * 0.12f, bottom = h * 0.88f, mid = h / 2;
        float half = h * 0.24f, neck = 1.6f * d, x = half + 5 * d;
        float left = left(), part = seconds == 0 ? 0 : left / seconds;
        boolean hurry = state == OVER || state == RUNNING && left <= 5;
        int frame = seconds == 0 ? 0x66FFFFFF : hurry ? SongCard.PINK : SongCard.CYAN;

        c.save();
        long age = SystemClock.uptimeMillis() - begin;
        if (state == RUNNING && age < TURN) c.rotate(180f * age / TURN - 180, x, mid);
        glass.rewind();
        glass.moveTo(x - half, top);
        glass.lineTo(x + half, top);
        glass.cubicTo(x + half, mid - half * 0.5f, x + neck, mid - half * 0.4f, x + neck, mid);
        glass.cubicTo(x + neck, mid + half * 0.4f, x + half, mid + half * 0.5f, x + half, bottom);
        glass.lineTo(x - half, bottom);
        glass.cubicTo(x - half, mid + half * 0.5f, x - neck, mid + half * 0.4f, x - neck, mid);
        glass.cubicTo(x - neck, mid - half * 0.4f, x - half, mid - half * 0.5f, x - half, top);
        glass.close();
        if (seconds > 0) {
            float room = (mid - top) * 0.86f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, top, 0, bottom, SongCard.YELLOW, SongCard.PINK, Shader.TileMode.CLAMP));
            c.save();
            c.clipPath(glass);
            // Unten ist das Glas breiter: Wurzel lässt den Sand oben erst langsam sinken
            c.drawRect(x - half, mid - room * (float) Math.sqrt(part), x + half, mid, paint);
            c.drawRect(x - half, bottom - room * (1 - (float) Math.sqrt(part)), x + half, bottom, paint);
            if (state == RUNNING) c.drawRect(x - 0.8f * d, mid, x + 0.8f * d, bottom, paint);
            c.restore();
            paint.setShader(null);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(frame);
        paint.setAlpha(60);
        paint.setStrokeWidth(6 * d);
        c.drawPath(glass, paint);
        paint.setColor(frame);
        paint.setStrokeWidth(2.2f * d);
        c.drawPath(glass, paint);
        paint.setStrokeWidth(4 * d);
        c.drawLine(x - half - 2 * d, top, x + half + 2 * d, top, paint);
        c.drawLine(x - half - 2 * d, bottom, x + half + 2 * d, bottom, paint);
        c.restore();

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(seconds == 0 ? 0x99FFFFFF : hurry ? SongCard.PINK : Color.WHITE);
        float beat = state == RUNNING && hurry ? 1 + 0.25f * (left - (float) Math.floor(left)) : 1; // die letzten Sekunden pochen
        String text = seconds == 0 ? "aus" : state == OVER ? "Zeit!" : String.valueOf((int) Math.ceil(left));
        paint.setTextSize((state == OVER || seconds == 0 ? 17 : 22 * beat) * d);
        c.drawText(text, x + half + 9 * d, mid - (paint.ascent() + paint.descent()) / 2, paint);
    }
}
