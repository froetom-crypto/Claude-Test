package de.froetom.kartendreher;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Schaltfläche in ihrer Farbe, fein gerillt wie eine Schallplatte. Bewusst schlicht: kein schwarzer Rand, kein Glanz. */
public final class Vinyl extends Drawable {
    private static final float STEP = 4;
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG), groove = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF all = new RectF(), r = new RectF();
    private final int fill, line;
    private final float d, most; // Pixel je dp, passend zur Größe der App; größte Eckenrundung

    /** Für die Knöpfe in Fenstern, siehe drawable/vinyl.xml. */
    public Vinyl() {
        this(Color.TRANSPARENT, SongCard.PINK, Resources.getSystem().getDisplayMetrics().density, 40);
    }

    /** Farbverlauf von fill nach line, oder durchsichtig mit Neonrand in line. */
    Vinyl(int fill, int line, float d, int corner) {
        this.fill = fill;
        this.line = line;
        this.d = d;
        most = corner * d;
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(2 * d);
        edge.setColor(line);
        groove.setStyle(Paint.Style.STROKE);
        groove.setStrokeWidth(d);
        // Rillen im Ton der Schaltfläche: auf Farbe etwas dunkler, sonst ein Hauch der Randfarbe
        groove.setColor(fill != Color.TRANSPARENT ? 0x24000000 : line != Color.TRANSPARENT ? line & 0xFFFFFF | 0x40000000 : 0x1AFFFFFF);
    }

    @Override protected void onBoundsChange(Rect b) {
        all.set(b);
        if (fill == Color.TRANSPARENT) base.setColor(0x33000000);
        else base.setShader(new LinearGradient(all.left, 0, all.right, 0, fill, line, Shader.TileMode.CLAMP));
    }

    private void ring(Canvas g, float in, Paint p) {
        r.set(all);
        r.inset(in, in);
        float c = Math.max(0, Math.min(Math.min(all.width(), all.height()) / 2, most) - in);
        g.drawRoundRect(r, c, c, p);
    }

    @Override public void draw(Canvas g) {
        if (all.isEmpty()) return;
        ring(g, 0, base);
        float half = Math.min(all.width(), all.height()) / 2;
        for (float in = (STEP + 1) * d; in < half - d; in += STEP * d) ring(g, in, groove);
        if (fill == Color.TRANSPARENT && line != Color.TRANSPARENT) ring(g, d, edge);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
