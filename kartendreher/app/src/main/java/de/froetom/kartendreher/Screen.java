package de.froetom.kartendreher;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/** Auf Tablets wächst die ganze Oberfläche mit, statt winzige Knöpfe auf viel Fläche zu zeigen. */
final class Screen {
    private static final float PHONE = 480, MOST = 1.6f;

    private Screen() { }

    /** In attachBaseContext aufrufen, bevor etwas die Ressourcen liest. */
    static void fit(Activity a, Context base) {
        Configuration now = base.getResources().getConfiguration();
        float scale = scale(now.smallestScreenWidthDp);
        if (scale == 1) return;
        Configuration c = new Configuration();
        // Alles ist schon größer: Große Schrift nicht noch einmal obendrauf, nur bis zur eingestellten Größe
        c.fontScale = Math.min(now.fontScale, Math.max(1, now.fontScale / scale));
        c.densityDpi = Math.round(now.densityDpi * scale);
        a.applyOverrideConfiguration(c);
    }

    static float scale(int smallestWidth) {
        return Math.max(1, Math.min(MOST, smallestWidth / PHONE));
    }
}
