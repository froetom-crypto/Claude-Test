package de.froetom.kartendreher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Neue Versionen von der öffentlichen GitHub-Seite holen. Android installiert sie nur,
 * wenn sie mit demselben Schlüssel unterschrieben sind, und fragt vorher immer nach.
 */
final class Update {
    /** Veröffentlichungen heißen „kartendreher-<versionCode>“; im selben Projekt liegen auch andere Dinge. */
    static final String TAG = "kartendreher-";
    private static final String RELEASES = "https://api.github.com/repos/froetom-crypto/Claude-Test/releases?per_page=30";
    private static final String TRUSTED = "https://github.com/froetom-crypto/Claude-Test/releases/download/";

    static Clip.Http http = Clip::download; // im Test ersetzt
    static Executor worker = Executors.newSingleThreadExecutor();

    final int code;
    final String name, notes, url;

    private Update(int code, String name, String notes, String url) {
        this.code = code;
        this.name = name;
        this.notes = notes;
        this.url = url;
    }

    /** Neueste Veröffentlichung, die neuer als installed ist, sonst null. */
    static Update newest(String json, int installed) throws JSONException {
        JSONArray all = new JSONArray(json);
        Update best = null;
        for (int i = 0; i < all.length(); i++) {
            JSONObject r = all.getJSONObject(i);
            String tag = r.getString("tag_name");
            if (!tag.matches(TAG + "\\d{1,6}") || r.optBoolean("draft") || r.optBoolean("prerelease")) continue;
            int code = Integer.parseInt(tag.substring(TAG.length()));
            if (code <= installed || best != null && code <= best.code) continue;
            JSONArray files = r.getJSONArray("assets");
            for (int k = 0; k < files.length(); k++) {
                String url = files.getJSONObject(k).getString("browser_download_url");
                if (url.startsWith(TRUSTED) && url.endsWith(".apk")) best = new Update(code, r.optString("name", tag), r.optString("body"), url);
            }
        }
        return best;
    }

    /** Still nachsehen; ohne Netz oder ohne neue Version passiert nichts. */
    static void check(Context c, Consumer<Update> found) {
        Handler main = new Handler(Looper.getMainLooper());
        Context app = c.getApplicationContext();
        worker.execute(() -> {
            try {
                int installed = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionCode;
                Update u = newest(http.get(RELEASES), installed);
                if (u != null) main.post(() -> found.accept(u));
            } catch (IOException | JSONException | PackageManager.NameNotFoundException e) {
                Log.w("Kartendreher", "Update", e);
            }
        });
    }

    void offer(Activity a) {
        new AlertDialog.Builder(a)
                .setTitle(name + " ist da")
                .setMessage(notes)
                .setPositiveButton("Jetzt aktualisieren", (d, w) -> start(a))
                .setNegativeButton("Später", null)
                .show();
    }

    private void start(Activity a) {
        if (a.getPackageManager().canRequestPackageInstalls()) {
            load(a);
            return;
        }
        new AlertDialog.Builder(a)
                .setTitle("Einmal erlauben")
                .setMessage("Damit der Kartendreher sich selbst aktualisieren kann, schalte auf der nächsten Seite "
                        + "„Dieser Quelle vertrauen“ ein. Geh dann zurück und tippe noch einmal auf „Jetzt aktualisieren“.")
                .setPositiveButton("Weiter", (d, w) -> {
                    a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
                    offer(a); // wartet, wenn man zurückkommt
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void load(Activity a) {
        AtomicBoolean cancelled = new AtomicBoolean();
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("Wird geladen …")
                .setMessage("0 %")
                .setCancelable(false)
                .setNegativeButton("Abbrechen", (d, w) -> cancelled.set(true))
                .show();
        Handler main = new Handler(Looper.getMainLooper());
        Context app = a.getApplicationContext();
        worker.execute(() -> {
            String problem = null;
            try {
                install(app, percent -> main.post(() -> dialog.setMessage(percent + " %")), cancelled);
            } catch (IOException | RuntimeException e) {
                Log.w("Kartendreher", "Update", e);
                problem = "Das Update ließ sich nicht laden. Prüfe das Internet und versuche es später noch einmal.";
            }
            String text = problem;
            main.post(() -> {
                if (!a.isDestroyed()) dialog.dismiss();
                if (text != null && !cancelled.get()) Toast.makeText(app, text, Toast.LENGTH_LONG).show();
            });
        });
    }

    private void install(Context app, Consumer<Integer> progress, AtomicBoolean cancelled) throws IOException {
        PackageInstaller installer = app.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.getPackageName());
        int id = installer.createSession(params);
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        boolean done = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            long size = c.getContentLengthLong(), got = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = session.openWrite("app", 0, size)) {
                byte[] b = new byte[65536];
                int shown = 0;
                for (int n; (n = in.read(b)) > 0; ) {
                    if (cancelled.get()) return;
                    out.write(b, 0, n);
                    got += n;
                    int percent = size > 0 ? (int) (got * 100 / size) : 0;
                    if (percent != shown) progress.accept(shown = percent);
                }
                session.fsync(out);
            }
            if (size > 0 && got != size) throw new IOException("unvollständig");
            int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0; // Android trägt das Ergebnis ein
            session.commit(PendingIntent.getBroadcast(app, 0, new Intent(app, Result.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | mutable).getIntentSender());
            done = true;
        } finally {
            c.disconnect();
            if (!done) installer.abandonSession(id);
        }
    }

    /** Antwort von Android: nachfragen oder Fehler zeigen. Nicht exportiert, nur das System erreicht ihn. */
    public static final class Result extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (ask != null) c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                Log.w("Kartendreher", "Update: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                Toast.makeText(c, "Das Update ließ sich nicht installieren.", Toast.LENGTH_LONG).show();
            }
        }
    }
}
