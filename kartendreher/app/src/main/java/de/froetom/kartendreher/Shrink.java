package de.froetom.kartendreher;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Verkleinert seinen Inhalt gleichmäßig, bis er in die Höhe passt. Erst was auch ganz klein nicht passt, muss man schieben. */
final class Shrink extends ViewGroup {
    static final float LEAST = 0.62f;
    private final View content;
    private int room = Integer.MAX_VALUE;

    Shrink(Context c, View content) {
        super(c);
        this.content = content;
        content.setPivotX(0);
        content.setPivotY(0);
        addView(content);
    }

    /** So viel Höhe ist da, in Pixeln. */
    void room(int px) {
        if (px == room) return;
        room = px;
        forceLayout();
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        float scale = 1;
        while (true) { // schmaler heißt auch: weniger Zeilenumbrüche, deshalb schrittweise probieren
            content.measure(MeasureSpec.makeMeasureSpec((int) (w / scale), MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
            if (content.getMeasuredHeight() * scale <= room || scale <= LEAST) break;
            scale = Math.max(LEAST, scale - 0.03f);
        }
        content.setScaleX(scale);
        content.setScaleY(scale);
        setMeasuredDimension(w, (int) Math.ceil(content.getMeasuredHeight() * scale));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        content.layout(0, 0, content.getMeasuredWidth(), content.getMeasuredHeight());
    }
}
