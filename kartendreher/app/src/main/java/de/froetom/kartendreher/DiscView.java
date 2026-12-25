package de.froetom.kartendreher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Schallplatte mit Fragezeichen: Sie dreht sich, solange der geheime Song läuft. */
final class DiscView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean spinning;
    private float angle;
    private long last;

    DiscView(Context c) {
        super(c);
        setContentDescription("Verdeckter Song");
    }

    void spin(boolean on) {
        if (on == spinning) return;
        spinning = on;
        last = 0;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) * 0.94f;
        if (spinning) {
            long now = getDrawingTime();
            if (last != 0) angle = (angle + (now - last) * 0.09f) % 360;
            last = now;
        }
        c.save();
        c.rotate(angle, x, y);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(0x07, 0x0D, 0x0C));
        c.drawCircle(x, y, r, paint);
        paint.setColor(Color.argb(36, 255, 255, 255));
        c.drawArc(x - r, y - r, x + r, y + r, -130, 28, true, paint);
        c.drawArc(x - r, y - r, x + r, y + r, 50, 28, true, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.008f);
        paint.setColor(Color.rgb(0x3A, 0x4B, 0x47));
        for (float f = 0.5f; f < 0.95f; f += 0.09f) c.drawCircle(x, y, r * f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(0xE8, 0xB0, 0x4A));
        c.drawCircle(x, y, r * 0.38f, paint);
        paint.setColor(Color.rgb(0x14, 0x21, 0x1F));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize(r * 0.48f);
        c.drawText("?", x, y + r * 0.17f, paint);
        c.restore();
        if (spinning) postInvalidateOnAnimation();
    }
}
