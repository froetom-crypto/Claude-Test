package de.froetom.kartendreher;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.util.DisplayMetrics;

/** Auf Tablets wächst die ganze Oberfläche mit, statt winzige Knöpfe auf viel Fläche zu zeigen. */
final class Screen {
    private static final float PHONE = 480, MOST = 1.6f;

    private Screen() { }

    /** In attachBaseContext aufrufen, bevor etwas die Ressourcen liest. Sagt, ob vergrößert wird. */
    static boolean fit(Activity a, Context base) {
        Configuration now = base.getResources().getConfiguration();
        float scale = scale(now.smallestScreenWidthDp);
        if (scale == 1) return false;
        Configuration c = new Configuration();
        // Alles ist schon größer: Große Schrift nicht noch einmal obendrauf, nur bis zur eingestellten Größe
        c.fontScale = Math.min(now.fontScale, Math.max(1, now.fontScale / scale));
        c.densityDpi = Math.round(now.densityDpi * scale);
        a.applyOverrideConfiguration(c);
        return true;
    }

    /** Rechnet die Bildschirmgröße in die vergrößerte Dichte um. Android misst Dialoge damit; sonst werden sie breiter als der Bildschirm. */
    @SuppressWarnings("deprecation") // updateConfiguration: Dialoge lesen dieselben Ressourcen, ein eigener Context käme dort nicht an
    static void measure(Resources r) {
        DisplayMetrics m = r.getDisplayMetrics();
        int width = (int) (m.widthPixels / m.density), height = (int) (m.heightPixels / m.density);
        if (r.getConfiguration().screenWidthDp == width && r.getConfiguration().screenHeightDp == height) return;
        Configuration c = new Configuration(r.getConfiguration());
        c.screenWidthDp = width;
        c.screenHeightDp = height;
        r.updateConfiguration(c, m);
    }

    static float scale(int smallestWidth) {
        return Math.max(1, Math.min(MOST, smallestWidth / PHONE));
    }
}
