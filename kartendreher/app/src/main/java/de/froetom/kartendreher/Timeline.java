package de.froetom.kartendreher;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Zeitreihe als Streifen über die ganze Breite. Die Kärtchen werden so groß, wie Höhe und Breite es zulassen;
 * erst wenn sie sonst zu klein würden, lässt sich die Reihe schieben. Zahlen brechen nie um, egal welche Schriftgröße eingestellt ist.
 */
final class Timeline extends HorizontalScrollView {
    static final int SMALLEST = 58, SMALLEST_SEEN = 48, LARGEST = 120;
    private static final float SLOT = 0.62f, GAP = 0.05f;
    private final LinearLayout row;

    Timeline(Context c) {
        super(c);
        row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        setFillViewport(true);
        setHorizontalScrollBarEnabled(false);
        addView(row, new LayoutParams(-2, -2));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x40000000);
        g.setCornerRadius(dp(20));
        setBackground(g);
        setClipToOutline(true);
        int p = dp(8);
        setPadding(p, p, p, p);
        setClipToPadding(false);
    }

    void clear() {
        row.removeAllViews();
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
        row.addView(t, new LinearLayout.LayoutParams(0, 0));
    }

    void reveal(View v) {
        smoothScrollTo(Math.max(0, v.getLeft() - (getWidth() - v.getWidth()) / 2), 0);
    }

    /** Die Höhe in hs ist die Wunschhöhe eines Kärtchens. */
    @Override protected void onMeasure(int ws, int hs) {
        float units = 0;
        boolean tap = false; // zum Antippen größer als nur zum Ansehen
        for (int i = 0; i < row.getChildCount(); i++) {
            boolean slot = (boolean) row.getChildAt(i).getTag();
            units += (slot ? SLOT : 1) + 2 * GAP;
            tap |= slot;
        }
        int room = MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
        int tile = Math.max(dp(tap ? SMALLEST : SMALLEST_SEEN), Math.min(Math.min(dp(LARGEST), MeasureSpec.getSize(hs)), (int) (room / Math.max(1, units)) - 1));
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView t = (TextView) row.getChildAt(i);
            boolean slot = (boolean) t.getTag();
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) t.getLayoutParams();
            p.width = Math.round(slot ? tile * SLOT : tile);
            p.height = tile;
            p.leftMargin = p.rightMargin = (int) (tile * GAP);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, tile * (slot ? 0.4f : 0.34f));
            t.forceLayout();
        }
        row.forceLayout();
        super.onMeasure(ws, MeasureSpec.makeMeasureSpec(tile + getPaddingTop() + getPaddingBottom(), MeasureSpec.EXACTLY));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
