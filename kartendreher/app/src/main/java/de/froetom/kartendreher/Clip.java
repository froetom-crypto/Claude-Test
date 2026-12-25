package de.froetom.kartendreher;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Hörprobe (etwa 30 Sekunden) aus Apples öffentlicher iTunes-Suche: ohne App, ohne Konto. */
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

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private boolean ready;
    private int run;

    void play(String artist, String title, Listener l) {
        stop();
        int mine = run;
        worker.execute(() -> {
            String url = null;
            String error = "Zu diesem Song gibt es keine Hörprobe. Lege die Karte zur Seite und nimm eine andere.";
            try {
                url = find(artist, title);
            } catch (IOException | JSONException e) {
                Log.w("Kartendreher", "Musiksuche", e);
                error = "Keine Verbindung zur Musiksuche. Prüfe das Internet.";
            }
            String found = url;
            String message = error;
            main.post(() -> {
                if (mine != run) return; // inzwischen ist eine andere Karte dran
                if (found == null) l.failed(message);
                else start(found, l);
            });
        });
    }

    private void start(String url, Listener l) {
        MediaPlayer p = new MediaPlayer();
        player = p;
        p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        p.setOnPreparedListener(x -> {
            if (player != p) return;
            ready = true;
            p.start();
            l.started();
        });
        p.setOnErrorListener((x, what, extra) -> {
            if (player == p) {
                stop();
                l.failed("Die Hörprobe ließ sich nicht abspielen.");
            }
            return true;
        });
        try {
            p.setDataSource(url);
            p.prepareAsync();
        } catch (IOException e) {
            stop();
            l.failed("Die Hörprobe ließ sich nicht laden.");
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

    static String find(String artist, String title) throws IOException, JSONException {
        String full = Match.query(artist, title);
        String simple = Match.simpleQuery(artist, title);
        String url = search(full, artist, title);
        return url != null || simple.equals(full) ? url : search(simple, artist, title);
    }

    private static String search(String query, String artist, String title) throws IOException, JSONException {
        JSONArray hits = new JSONObject(http.get("https://itunes.apple.com/search?country=de&media=music&entity=song&limit=50&term="
                + Uri.encode(query))).getJSONArray("results");
        List<String> texts = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < hits.length(); i++) {
            JSONObject h = hits.getJSONObject(i);
            String url = h.optString("previewUrl");
            if (!url.startsWith("https://")) continue;
            texts.add(h.optString("trackName") + "\n" + h.optString("artistName"));
            urls.add(url);
        }
        int best = Match.best(texts, artist, title);
        return best < 0 ? null : urls.get(best);
    }

    private static String download(String url) throws IOException {
        // Apple weist einzelne Anfragen kurz mit 403 ab; kurz warten hilft
        for (int attempt = 1; ; attempt++) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            try {
                int code = c.getResponseCode();
                if (code == 200) {
                    try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                        byte[] b = new byte[8192];
                        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                        return new String(out.toByteArray(), StandardCharsets.UTF_8);
                    }
                }
                if (attempt == 5) throw new IOException("HTTP " + code);
            } finally {
                c.disconnect();
            }
            try {
                Thread.sleep(500L * attempt);
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
        }
    }
}
