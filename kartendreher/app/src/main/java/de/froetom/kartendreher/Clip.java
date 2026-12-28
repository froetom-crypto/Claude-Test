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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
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
    private final Map<Long, Slot> waiting = new HashMap<>();
    private Map<Long, String> wanted = new LinkedHashMap<>();

    /** Ein Lied, das lädt oder startbereit wartet. Nur im Arbeitsspeicher, es wird nichts auf dem Gerät gespeichert. */
    private static final class Slot {
        final MediaPlayer player = new MediaPlayer();
        boolean prepared, broken;
        Runnable onReady = () -> { }, onError = () -> { };

        Slot(String url) {
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setOnPreparedListener(x -> {
                prepared = true;
                onReady.run();
            });
            player.setOnErrorListener((x, what, extra) -> {
                broken = true;
                onError.run();
                return true;
            });
            try {
                player.setDataSource(url);
                player.prepareAsync();
            } catch (IOException e) {
                broken = true;
            }
        }
    }

    /** Diese Lieder (Nummer → Adresse) der Reihe nach bereithalten, alle anderen loslassen. */
    void preload(Map<Long, String> next) {
        wanted = next;
        waiting.entrySet().removeIf(e -> {
            boolean drop = !next.containsKey(e.getKey()) || e.getValue().broken;
            if (drop) e.getValue().player.release();
            return drop;
        });
        pump();
    }

    /** Immer nur eins laden, damit das laufende Lied nicht stockt. */
    private void pump() {
        for (Map.Entry<Long, String> e : wanted.entrySet()) {
            Slot s = waiting.get(e.getKey());
            if (s == null) {
                s = new Slot(e.getValue());
                waiting.put(e.getKey(), s);
                s.onReady = s.onError = this::pump;
            }
            if (!s.prepared && !s.broken) return;
        }
    }

    boolean loaded(long trackId) {
        Slot s = waiting.get(trackId);
        return s != null && s.prepared && !s.broken;
    }

    void play(long trackId, String url, Listener l) {
        stop();
        wanted.remove(trackId);
        Slot s = waiting.remove(trackId);
        start(s == null ? new Slot(url) : s, l, () -> refresh(trackId, l));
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
                else start(new Slot(url), l, giveUp);
            });
        });
    }

    private void start(Slot s, Listener l, Runnable onError) {
        MediaPlayer p = s.player;
        player = p;
        Runnable tooSlow = () -> {
            if (player == p && !ready) onError.run();
        };
        s.onReady = () -> {
            if (player != p) return;
            main.removeCallbacks(tooSlow);
            ready = true;
            p.start();
            l.started();
        };
        s.onError = () -> {
            main.removeCallbacks(tooSlow);
            if (player == p) onError.run();
        };
        if (s.broken) onError.run();
        else if (s.prepared) s.onReady.run(); // schon vorgeladen: sofort los
        else main.postDelayed(tooSlow, PATIENCE);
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

    /** Leiser, solange ein O-Ton läuft. */
    void quiet(boolean quiet) {
        float v = quiet ? 0.15f : 1;
        if (ready) player.setVolume(v, v);
    }

    void stop() {
        run++;
        ready = false;
        if (player != null) player.release();
        player = null;
    }

    static String download(String url) throws IOException {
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
