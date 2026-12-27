package de.froetom.kartendreher;

import android.animation.ValueAnimator;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

/**
 * Schaltfläche als Schallplatte: schwarzer Rand mit Rillen und Lichtreflex, in der Mitte das farbige Etikett mit dem Text.
 * Beim Antippen dreht sich der Lichtreflex einmal herum; sonst steht alles still und kostet keinen Akku.
 */
public final class Vinyl extends Drawable {
    private static final int BLACK = 0xFF0A0610;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), light = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF disc = new RectF(), r = new RectF();
    private final Matrix turn = new Matrix();
    private final float d; // Pixel je dp, passend zur Größe der App
    private final int fill, line;
    private final boolean area;
    private TextView text;
    private ValueAnimator spin;
    private boolean pressed, still;
    private float corner, rim, angle;

    /** Für die Knöpfe in Fenstern, siehe drawable/vinyl.xml. */
    public Vinyl() {
        this(Color.TRANSPARENT, SongCard.PINK, Resources.getSystem().getDisplayMetrics().density, false);
    }

    /** Etikett mit Farbverlauf von fill nach line, oder dunkel mit Neonrand in line. area: große Fläche mit Ecken statt rund. */
    Vinyl(int fill, int line, float d, boolean area) {
        this.d = d;
        this.area = area;
        this.fill = fill;
        this.line = fill == Color.TRANSPARENT && line == Color.TRANSPARENT ? 0xFF5A4B78 : line; // Nebensachen bleiben blass
    }

    /** Nur als Schablone für den Tippeffekt, dreht sich nie. */
    Vinyl still() {
        still = true;
        return this;
    }

    /** Der Rand wird so schmal, dass dieser Text ganz auf dem Etikett steht. */
    Vinyl around(TextView t) {
        text = t;
        return this;
    }

    private float rim() {
        Layout l = text == null ? null : text.getLayout();
        if (l == null) return rim;
        float wide = 0;
        for (int i = 0; i < l.getLineCount(); i++) wide = Math.max(wide, l.getLineWidth(i));
        float room = Math.min(disc.height() - l.getHeight(), disc.width() - wide - 6 * d) / 2;
        return Math.max(3 * d, Math.min(rim, room));
    }

    /** Mischt b zum Anteil part in a. */
    private static int mix(int a, int b, float part) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * part),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * part),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * part));
    }

    @Override protected void onBoundsChange(Rect b) {
        disc.set(b);
        if (!area && b.width() < b.height()) disc.inset(0, (b.height() - b.width()) / 2f); // schmale Flächen, etwa das Plus, werden ganz rund
        float least = Math.min(disc.width(), disc.height());
        corner = area ? Math.min(least / 2, 40 * d) : least / 2;
        rim = Math.max(4 * d, Math.min(18 * d, least * 0.19f));
        shine();
        int from = fill == Color.TRANSPARENT ? mix(SongCard.NIGHT, line, 0.28f) : fill;
        int to = fill == Color.TRANSPARENT ? mix(SongCard.NIGHT, line, 0.14f) : line;
        label.setShader(new LinearGradient(disc.left, 0, disc.right, 0, from, to, Shader.TileMode.CLAMP));
    }

    /** Jedes Mal ein neuer Verlauf: Android 8 übernimmt eine nachträglich gedrehte Matrix beim Zeichnen nicht. */
    private void shine() {
        int glow = 0x8CFFFFFF, none = 0x00FFFFFF;
        Shader s = new SweepGradient(disc.centerX(), disc.centerY(),
                new int[] {none, glow, none, none, glow, none, none}, new float[] {0.04f, 0.1f, 0.18f, 0.54f, 0.6f, 0.68f, 1});
        turn.setRotate(angle, disc.centerX(), disc.centerY());
        s.setLocalMatrix(turn);
        light.setShader(s);
    }

    private void ring(Canvas g, float in, Paint p) {
        r.set(disc);
        r.inset(in, in);
        float c = Math.max(0, corner - in);
        g.drawRoundRect(r, c, c, p);
    }

    @Override public void draw(Canvas g) {
        if (disc.isEmpty()) return;
        float rim = rim();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(BLACK);
        ring(g, 0, paint);
        ring(g, 0, light);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, 0.7f * d));
        paint.setColor(0xFF4A4352);
        for (float in = 3.2f * d; in < rim - 1.2f * d; in += 2.4f * d) ring(g, in, paint); // Rillen
        ring(g, rim, label);
        paint.setStrokeWidth(1.5f * d);
        paint.setColor(line);
        if (fill == Color.TRANSPARENT) ring(g, rim, paint);
        paint.setAlpha(fill == Color.TRANSPARENT ? 255 : 150);
        ring(g, 0.75f * d, paint);
    }

    @Override public boolean isStateful() {
        return !still;
    }

    @Override protected boolean onStateChange(int[] state) {
        boolean now = false;
        for (int s : state) now |= s == android.R.attr.state_pressed;
        if (now && !pressed) {
            if (spin != null) spin.cancel();
            spin = ValueAnimator.ofFloat(0, 360);
            spin.setDuration(900);
            spin.setInterpolator(new DecelerateInterpolator());
            spin.addUpdateListener(a -> {
                angle = (float) a.getAnimatedValue();
                shine();
                invalidateSelf();
            });
            spin.start();
        }
        pressed = now;
        return false;
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
