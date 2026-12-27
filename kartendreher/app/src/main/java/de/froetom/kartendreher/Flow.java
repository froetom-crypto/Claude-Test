package de.froetom.kartendreher;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Legt Kinder nebeneinander, mittig, und beginnt eine neue Zeile, sobald die Breite voll ist. So ragt nie etwas hinaus. */
class Flow extends ViewGroup {
    Flow(Context c) {
        super(c);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), room = Math.max(0, w - getPaddingLeft() - getPaddingRight());
        int used = 0, high = 0, total = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            MarginLayoutParams p = (MarginLayoutParams) v.getLayoutParams();
            int sides = p.leftMargin + p.rightMargin;
            v.measure(p.width >= 0 ? MeasureSpec.makeMeasureSpec(p.width, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(Math.max(0, room - sides), MeasureSpec.AT_MOST),
                    p.height >= 0 ? MeasureSpec.makeMeasureSpec(p.height, MeasureSpec.EXACTLY) : MeasureSpec.UNSPECIFIED);
            int cw = v.getMeasuredWidth() + sides, ch = v.getMeasuredHeight() + p.topMargin + p.bottomMargin;
            if (used > 0 && used + cw > room) {
                total += high;
                used = high = 0;
            }
            used += cw;
            high = Math.max(high, ch);
        }
        setMeasuredDimension(w, total + high + getPaddingTop() + getPaddingBottom());
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int room = r - l - getPaddingLeft() - getPaddingRight(), y = getPaddingTop();
        for (int from = 0, to; from < getChildCount(); from = to) {
            int used = 0, high = 0;
            for (to = from; to < getChildCount(); to++) {
                View v = getChildAt(to);
                MarginLayoutParams p = (MarginLayoutParams) v.getLayoutParams();
                int cw = v.getMeasuredWidth() + p.leftMargin + p.rightMargin;
                if (to > from && used + cw > room) break;
                used += cw;
                high = Math.max(high, v.getMeasuredHeight() + p.topMargin + p.bottomMargin);
            }
            int x = getPaddingLeft() + Math.max(0, (room - used) / 2);
            for (int i = from; i < to; i++) {
                View v = getChildAt(i);
                MarginLayoutParams p = (MarginLayoutParams) v.getLayoutParams();
                x += p.leftMargin;
                v.layout(x, y + p.topMargin, x + v.getMeasuredWidth(), y + p.topMargin + v.getMeasuredHeight());
                x += v.getMeasuredWidth() + p.rightMargin;
            }
            y += high;
        }
    }
}
