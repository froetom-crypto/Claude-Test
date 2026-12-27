package de.froetom.kartendreher;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

/**
 * Karte und Bedienung: hochkant untereinander, quer nebeneinander; dazu die Zeitreihe über die ganze Breite. Entscheidend ist nur die Form der Fläche,
 * so passt es auch auf Tablets, Faltgeräten und im geteilten Bildschirm. Wird es eng, schrumpft die Bedienung (Shrink).
 */
final class GameLayout extends ViewGroup {
    private static final int PHONE_PADDING = 24, WIDE_PADDING = 12, WIDEST = 560, BAR = 8, GAP = 10;
    private final ViewGroup stage;
    private final Timeline line;
    private final ScrollView scroll;
    private final Shrink controls;

    GameLayout(Context c, ViewGroup stage, Timeline line, View controls) {
        super(c);
        this.line = line;
        this.stage = stage;
        scroll = new ScrollView(c);
        scroll.setScrollbarFadingEnabled(false); // zeigt, dass es weitergeht
        scroll.setScrollBarStyle(SCROLLBARS_OUTSIDE_OVERLAY);
        scroll.setPadding(0, 0, dp(BAR), 0); // der Balken liegt neben den Knöpfen, im Rand
        setClipChildren(false);
        this.controls = new Shrink(c, controls);
        scroll.addView(this.controls, new LayoutParams(-1, -2));
        addView(stage);
        addView(line);
        addView(scroll);
    }

    static boolean wide(int w, int h) {
        return w > h * 1.1f;
    }

    void toTop() {
        scroll.scrollTo(0, 0);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        int pad = dp(wide(w, h) ? WIDE_PADDING : PHONE_PADDING), inW = Math.max(0, w - 2 * pad), inH = Math.max(0, h - 2 * pad);
        if (line.getVisibility() != GONE) {
            line.most((int) (h * 0.32f));
            line.measure(MeasureSpec.makeMeasureSpec(inW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((int) (h * (wide(w, h) ? 0.19f : 0.13f)), MeasureSpec.AT_MOST));
            inH = Math.max(0, inH - line.getMeasuredHeight() - dp(GAP));
        }
        if (wide(w, h)) {
            int right = Math.min(dp(WIDEST), (inW - pad) / 2);
            controls.room(inH);
            measure(scroll, right + dp(BAR), inH, MeasureSpec.AT_MOST);
            measure(stage, Math.max(0, inW - pad - right), inH, MeasureSpec.EXACTLY);
        } else {
            int both = Math.min(dp(WIDEST), inW);
            int most = Math.max(inH * 9 / 20, Math.min(inH * 7 / 10, inH - need(both)));
            controls.room(most);
            measure(scroll, both + dp(BAR), most, MeasureSpec.AT_MOST);
            measure(stage, both, Math.max(0, inH - scroll.getMeasuredHeight()), MeasureSpec.EXACTLY);
        }
    }

    /** So viel Höhe braucht die Karte mit allem, was darunter steht; aufgedeckt mehr, dann schauen alle hin. */
    private int need(int width) {
        int need = 0;
        for (int i = 0; i < stage.getChildCount(); i++) {
            View v = stage.getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            if (v instanceof SongCard) {
                need += dp(line.getVisibility() == GONE ? 220 : ((SongCard) v).open() ? 170 : 110);
                continue;
            }
            v.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
            need += v.getMeasuredHeight();
        }
        return need;
    }

    private static void measure(View v, int w, int h, int mode) {
        v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, mode));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t, sw = stage.getMeasuredWidth(), sh = stage.getMeasuredHeight(), cw = scroll.getMeasuredWidth(), ch = scroll.getMeasuredHeight();
        int lh = line.getVisibility() == GONE ? 0 : line.getMeasuredHeight(), strip = lh == 0 ? 0 : lh + dp(GAP);
        if (wide(w, h)) {
            int pad = dp(WIDE_PADDING), y = pad + (sh - ch) / 2;
            stage.layout(pad, pad, pad + sw, pad + sh);
            scroll.layout(w - pad + dp(BAR) - cw, y, w - pad + dp(BAR), y + ch);
            if (lh > 0) line.layout(pad, h - pad - lh, w - pad, h - pad); // unten, nah an den Händen
        } else {
            int pad = dp(PHONE_PADDING), x = (w - sw) / 2;
            stage.layout(x, pad, x + sw, pad + sh);
            if (lh > 0) line.layout(pad, pad + sh + dp(GAP) / 2, w - pad, pad + sh + dp(GAP) / 2 + lh);
            scroll.layout(x, pad + sh + strip, x + cw, pad + sh + strip + ch);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
