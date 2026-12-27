package de.froetom.kartendreher;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.util.DisplayMetrics;

/**
 * Passt die Oberfläche an das Gerät an: Auf Tablets wächst alles mit, statt winzige Knöpfe auf viel Fläche zu zeigen.
 * Ist der Bildschirm klein oder die Anzeige stark vergrößert, wird alles so weit verkleinert, dass nichts abgeschnitten ist.
 */
final class Screen {
    private static final float PHONE = 480, MOST = 1.6f, NARROW = 360, LEAST = 0.6f;
    /** Größte Schriftvergrößerung: im Spiel, wo alles auf eine Seite muss, und zum Lesen, wo man schieben kann. */
    static final float PLAY = 1.15f, READ = 2;

    private Screen() { }

    /** In attachBaseContext aufrufen, bevor etwas die Ressourcen liest. Sagt, ob vergrößert wird. */
    static boolean fit(Activity a, Context base, float mostFont) {
        Configuration now = base.getResources().getConfiguration();
        float scale = scale(now.smallestScreenWidthDp);
        // Alles ist schon größer: Große Schrift nicht noch einmal obendrauf, nur bis zur eingestellten Größe
        float font = Math.min(mostFont, Math.min(now.fontScale, Math.max(1, now.fontScale / Math.max(1, scale))));
        if (scale == 1 && font == now.fontScale) return false;
        Configuration c = new Configuration();
        c.fontScale = font;
        c.densityDpi = Math.round(now.densityDpi * scale);
        a.applyOverrideConfiguration(c);
        return scale != 1;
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
        if (smallestWidth <= 0) return 1; // unbekannt
        if (smallestWidth < NARROW) return Math.max(LEAST, smallestWidth / NARROW);
        return Math.max(1, Math.min(MOST, smallestWidth / PHONE));
    }
}
