package de.froetom.kartendreher;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Hörprobe (etwa 30 Sekunden) aus dem iTunes-Angebot von Apple: ohne App, ohne Konto.
 * Welches Lied zu welcher Karte gehört, steht fest in assets/lieder.json. Gesucht wird beim Spielen nicht.
 */
final class Clip {
    interface Listener {
        void started();
        void failed(String message);
    }

    interface Http {
        String get(String url) throws IOException;
    }

    static Http http = Clip::download; // im Test ersetzt
    static Executor worker = Executors.newSingleThreadExecutor();
    private static final long PATIENCE = 15000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private boolean ready;
    private int run;

    void play(long trackId, String url, Listener l) {
        stop();
        start(url, l, () -> refresh(trackId, l));
    }

    /** Die gespeicherte Adresse geht nicht (mehr): die aktuelle zum selben Lied holen. */
    private void refresh(long trackId, Listener l) {
        stop();
        int mine = run;
        worker.execute(() -> {
            String fresh = null;
            for (int attempt = 1; fresh == null && attempt <= 3; attempt++) {
                try {
                    if (attempt > 1) Thread.sleep(1000);
                    fresh = new JSONObject(http.get("https://itunes.apple.com/lookup?country=de&id=" + trackId))
                            .getJSONArray("results").getJSONObject(0).getString("previewUrl");
                } catch (IOException | JSONException | InterruptedException e) {
                    Log.w("Kartendreher", "Hörprobe", e);
                }
            }
            String url = fresh;
            main.post(() -> {
                if (mine != run) return; // inzwischen ist eine andere Karte dran
                Runnable giveUp = () -> {
                    stop();
                    l.failed("Das Lied lädt gerade nicht.");
                };
                if (url == null) giveUp.run();
                else start(url, l, giveUp);
            });
        });
    }

    private void start(String url, Listener l, Runnable onError) {
        MediaPlayer p = new MediaPlayer();
        player = p;
        p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        Runnable tooSlow = () -> {
            if (player == p && !ready) onError.run();
        };
        p.setOnPreparedListener(x -> {
            if (player != p) return;
            main.removeCallbacks(tooSlow);
            ready = true;
            p.start();
            l.started();
        });
        p.setOnErrorListener((x, what, extra) -> {
            main.removeCallbacks(tooSlow);
            if (player == p) onError.run();
            return true;
        });
        try {
            p.setDataSource(url);
            p.prepareAsync();
            main.postDelayed(tooSlow, PATIENCE);
        } catch (IOException e) {
            onError.run();
        }
    }

    boolean active() {
        return ready;
    }

    boolean playing() {
        return ready && player.isPlaying();
    }

    /** Pause, weiter oder (am Ende) noch einmal von vorn. */
    void toggle() {
        if (!ready) return;
        if (player.isPlaying()) player.pause();
        else player.start();
    }

    void stop() {
        run++;
        ready = false;
        if (player != null) player.release();
        player = null;
    }

    private static String download(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }
}
