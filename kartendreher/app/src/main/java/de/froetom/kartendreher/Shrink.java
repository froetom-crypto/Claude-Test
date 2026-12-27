package de.froetom.kartendreher;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Nutzt die Höhe aus: Ist Platz frei, wachsen die Knöpfe, damit man sie auch quer über den Tisch trifft. Ist es eng,
 * schrumpft der ganze Inhalt gleichmäßig. Erst was auch ganz klein nicht passt, muss man schieben.
 */
final class Shrink extends ViewGroup {
    static final float LEAST = 0.5f;
    private static final int MOST = 36, STEP = 4;
    private final View content;
    private final Map<Button, Integer> usual = new WeakHashMap<>(); // Mindesthöhe ohne Wachsen
    private int room = Integer.MAX_VALUE;
    private boolean trying;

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

    /** So hoch ist der Inhalt, wenn er ganz geschrumpft ist. */
    int least(int w) {
        trying = true;
        List<Button> buttons = new ArrayList<>();
        collect(content, buttons);
        grow(buttons, 0);
        fit(w, LEAST);
        trying = false;
        forceLayout();
        return (int) Math.ceil(content.getMeasuredHeight() * LEAST);
    }

    /** Beim Ausprobieren der Größen nicht nach oben melden, sonst ordnet Android endlos neu an und der Akku leidet. */
    @Override public void requestLayout() {
        if (!trying) super.requestLayout();
    }

    @Override protected void onMeasure(int ws, int hs) {
        trying = true;
        int w = MeasureSpec.getSize(ws);
        List<Button> buttons = new ArrayList<>();
        collect(content, buttons);
        float scale = 1;
        for (int more = MOST; more >= 0; more -= STEP) {
            grow(buttons, more);
            fit(w, 1);
            if (content.getMeasuredHeight() <= room) break;
        }
        while (content.getMeasuredHeight() * scale > room && scale > LEAST) { // breiter heißt auch: weniger Zeilenumbrüche, deshalb schrittweise
            scale = Math.max(LEAST, scale - 0.03f);
            fit(w, scale);
        }
        content.setScaleX(scale);
        content.setScaleY(scale);
        trying = false;
        setMeasuredDimension(w, (int) Math.ceil(content.getMeasuredHeight() * scale));
    }

    private void fit(int w, float scale) {
        renew(content); // sonst merken sich Texte den Umbruch einer anderen Breite
        content.measure(MeasureSpec.makeMeasureSpec((int) (w / scale), MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
    }

    private static void renew(View v) {
        v.forceLayout();
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) renew(((ViewGroup) v).getChildAt(i));
    }

    private static void collect(View v, List<Button> into) {
        if (v.getVisibility() == GONE) return;
        if (v instanceof Button) into.add((Button) v);
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), into);
    }

    private void grow(List<Button> buttons, int more) {
        float d = getResources().getDisplayMetrics().density;
        for (Button b : buttons) {
            Integer base = usual.get(b);
            if (base == null) usual.put(b, base = b.getMinHeight());
            Object weight = b.getTag(R.id.grow);
            int high = base + Math.round(more * d * (weight == null ? 1 : (int) weight));
            if (b.getMinHeight() != high) b.setMinHeight(high);
        }
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        content.layout(0, 0, content.getMeasuredWidth(), content.getMeasuredHeight());
    }
}
