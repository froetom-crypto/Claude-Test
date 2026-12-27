package de.froetom.kartendreher;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * Zeitreihe über die ganze Breite. Die Kärtchen werden so groß, wie Höhe und Breite es zulassen; würden sie in einer
 * Zeile zu klein, geht es in der nächsten weiter. Zahlen brechen nie um, egal welche Schriftgröße eingestellt ist.
 */
final class Timeline extends Flow {
    private View aimed; // Stelle, die der Finger gerade meint
    static final int SMALLEST = 48, NICE = 64, LARGEST = 120, LEAST = 24;
    private static final float SLOT = 0.75f, GAP = 0.05f;
    private int most = Integer.MAX_VALUE;

    Timeline(Context c) {
        super(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x40000000);
        g.setCornerRadius(dp(20));
        setBackground(g);
        int p = dp(8);
        setPadding(p, p, p, p);
    }

    void clear() {
        removeAllViews();
    }

    /** Höchstens so hoch darf die Reihe mit allen Zeilen werden, in Pixeln. */
    void most(int px) {
        if (px == most) return;
        most = px;
        forceLayout();
    }

    /** Kärtchen sind quadratisch, die Stellen dazwischen schmaler. */
    void add(TextView t, boolean slot) {
        t.setTag(slot);
        t.setMaxLines(1);
        t.setMinWidth(0);
        t.setMinimumWidth(0);
        t.setMinHeight(0);
        t.setMinimumHeight(0);
        t.setPadding(0, 0, 0, 0);
        t.setGravity(Gravity.CENTER);
        addView(t, new ViewGroup.MarginLayoutParams(0, 0));
    }

    /** Man muss das Plus nicht genau treffen: Ein Tipp irgendwo in die Reihe meint die nächstgelegene Stelle. */
    private View nearest(float x, float y) {
        View best = null;
        float least = Float.MAX_VALUE;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (!slot(i) || !v.isEnabled()) continue;
            float up = Math.max(0, Math.max(v.getTop() - y, y - v.getBottom()));
            float far = Math.abs(x - (v.getLeft() + v.getRight()) / 2f) + up * 1000; // erst die Zeile, dann die Stelle darin
            if (far < least) {
                least = far;
                best = v;
            }
        }
        return best;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        return nearest(e.getX(), e.getY()) != null;
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // die Stellen selbst bleiben für Vorlesehilfen anklickbar
    @Override public boolean onTouchEvent(MotionEvent e) {
        int what = e.getActionMasked();
        if (what == MotionEvent.ACTION_DOWN || what == MotionEvent.ACTION_MOVE) {
            View now = nearest(e.getX(), e.getY());
            if (now != aimed && aimed != null) aimed.setPressed(false);
            aimed = now;
            if (now != null) now.setPressed(true);
        } else if (what == MotionEvent.ACTION_UP || what == MotionEvent.ACTION_CANCEL) {
            View hit = aimed;
            aimed = null;
            if (hit == null) return false;
            hit.setPressed(false);
            if (what == MotionEvent.ACTION_UP && hit.isAttachedToWindow()) hit.performClick();
        }
        return aimed != null || what == MotionEvent.ACTION_UP;
    }

    private boolean slot(int i) {
        return (boolean) getChildAt(i).getTag();
    }

    private int wide(int i, int tile) {
        return Math.round(slot(i) ? tile * SLOT : tile) + 2 * (int) (tile * GAP);
    }

    private int lines(int room, int tile) {
        int lines = 1, used = 0;
        for (int i = 0; i < getChildCount(); i++) {
            int w = wide(i, tile);
            if (used > 0 && used + w > room) {
                lines++;
                used = 0;
            }
            used += w;
        }
        return lines;
    }

    private int size(int room, int wish) {
        int tile = Math.min(dp(LARGEST), wish);
        while (tile > dp(SMALLEST) && lines(room, tile) > 1) tile--;
        if (lines(room, tile) == 1) return tile;
        int space = most - getPaddingTop() - getPaddingBottom();
        tile = Math.min(dp(NICE), wish);
        while (tile > dp(LEAST) && lines(room, tile) * (tile + 2 * (int) (tile * GAP)) > space) tile--;
        return tile;
    }

    /** Die Höhe in hs ist die Wunschhöhe eines Kärtchens. */
    @Override protected void onMeasure(int ws, int hs) {
        int room = MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
        int tile = size(room, MeasureSpec.getSize(hs));
        boolean several = lines(room, tile) > 1;
        for (int i = 0; i < getChildCount(); i++) {
            TextView t = (TextView) getChildAt(i);
            ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) t.getLayoutParams();
            p.width = Math.round(slot(i) ? tile * SLOT : tile);
            p.height = tile;
            p.leftMargin = p.rightMargin = (int) (tile * GAP);
            p.topMargin = p.bottomMargin = several ? p.leftMargin : 0;
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, tile * (slot(i) ? 0.4f : 0.34f));
            t.forceLayout();
        }
        super.onMeasure(ws, hs);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
