package de.froetom.kartendreher;

import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** Kurze Signaltöne; ohne freien Tonkanal bleibt es still. */
final class Sound {
    private Sound() { }

    static void play(int tone, int millis) {
        try {
            ToneGenerator t = new ToneGenerator(AudioManager.STREAM_MUSIC, 85);
            t.startTone(tone, millis);
            new Handler(Looper.getMainLooper()).postDelayed(t::release, millis + 200);
        } catch (RuntimeException e) {
            Log.w("Kartendreher", "Signalton", e);
        }
    }
}
