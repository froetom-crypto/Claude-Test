package de.froetom.kartendreher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Nachtblauer Hintergrund mit zwei Scheinwerfern. */
final class NeonBackground extends Drawable {
    private final Paint pink = new Paint(), cyan = new Paint();

    @Override protected void onBoundsChange(Rect b) {
        float r = Math.max(1, b.height() * 0.62f);
        pink.setShader(new RadialGradient(b.left, b.top, r, 0x80E0157F, 0x00E0157F, Shader.TileMode.CLAMP));
        cyan.setShader(new RadialGradient(b.right, b.bottom, r, 0x800A6BFF, 0x000A6BFF, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas c) {
        c.drawColor(SongCard.NIGHT);
        c.drawRect(getBounds(), pink);
        c.drawRect(getBounds(), cyan);
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
