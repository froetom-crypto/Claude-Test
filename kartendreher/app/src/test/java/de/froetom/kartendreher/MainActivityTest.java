package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Startet die echte Oberfläche, aber ohne echte Webseite. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {
    private static <T extends View> T find(View v, Class<T> type, String text) {
        if (type.isInstance(v) && (text == null || ((TextView) v).getText().toString().contains(text))) return type.cast(v);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                T r = find(((ViewGroup) v).getChildAt(i), type, text);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static MainActivity open(String url) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        return Robolectric.buildActivity(MainActivity.class, i).setup().get();
    }

    @Test public void normalerStart() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "Karte scannen").isEnabled());
    }

    @Test public void karteAlsLinkWartetAufDenWebplayerUndBleibtVerdeckt() {
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        View root = a.getWindow().getDecorView();
        assertEquals(View.INVISIBLE, find(root, TextView.class, "Jolene").getVisibility());
        WebView web = find(root, WebView.class, null);
        String before = shadowOf(web).getLastEvaluatedJavascript();
        assertFalse(before != null && before.contains("Jolene"));
        shadowOf(web).getWebViewClient().onPageFinished(web, "https://play.qobuz.com/discover");
        assertTrue(shadowOf(web).getLastEvaluatedJavascript().endsWith("__kd.play(\"Dolly Parton\",\"Jolene\")"));
        find(root, TextView.class, "Auflösen").performClick();
        assertEquals(View.VISIBLE, find(root, TextView.class, "Jolene").getVisibility());
    }

    @Test public void unbekannteAusgabe() {
        View root = open("https://www.hitstergame.com/de/zzzz0099/00003").getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "nicht in der Liste") != null);
    }
}
