package de.froetom.kartendreher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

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
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Neue Versionen aus dem öffentlichen GitHub-Projekt holen. Android installiert sie nur,
 * wenn sie mit demselben Schlüssel unterschrieben sind, und fragt vorher immer nach.
 */
final class Update {
    private static final String FILES = "https://raw.githubusercontent.com/froetom-crypto/Claude-Test/", PROJECT = FILES + "refs/heads/";
    /** Nennt den neuesten Stand sofort. Die Adressen in PLACES liefern bis zu fünf Minuten lang noch den alten. */
    private static final String NEWEST = "https://api.github.com/repos/froetom-crypto/Claude-Test/git/ref/heads/claude/sleepy-carson-mgwwvg";
    /** Hier liegen version.json und die APK; wird der Zweig einmal übernommen, geht es auf main weiter. */
    static final String[] PLACES = {PROJECT + "main/kartendreher/download/", PROJECT + "claude/sleepy-carson-mgwwvg/kartendreher/download/"};

    static Clip.Http http = Clip::download; // im Test ersetzt
    private static volatile boolean reached; // zuletzt mindestens eine gültige version.json gelesen
    static Executor worker = Executors.newSingleThreadExecutor();

    private static final String LOCK_OFF = "lockOff", LOCK_DUE = "lockDue"; // Samsungs Sperre: wann abgeschaltet, Erinnerung fällig
    private static final String UPDATING = "updating"; // wann zuletzt eine Installation begann
    /** Zeigt ein Problem der laufenden Installation; null, wenn gerade keine läuft. */
    private static Consumer<String> onProblem;

    final int code;
    final String name, notes, url;

    private Update(int code, String name, String notes, String url) {
        this.code = code;
        this.name = name;
        this.notes = notes;
        this.url = url;
    }

    /** Neueste Version, die neuer als installed ist, sonst null. Ein Ort ohne Datei zählt nicht. */
    static Update newest(int installed) {
        Update best = null;
        reached = false;
        for (String place : new String[] {PLACES[0], fresh()}) {
            try {
                JSONObject o = new JSONObject(http.get(place + "version.json"));
                int code = o.getInt("code");
                reached = true;
                if (code > (best == null ? installed : best.code)) best = new Update(code, o.getString("name"), o.getString("notes"), place + "kartendreher-" + code + ".apk");
            } catch (IOException | JSONException e) {
                Log.i("Kartendreher", "Kein Update unter " + place + ": " + e.getMessage());
            }
        }
        return best;
    }

    /** Ordner genau des neuesten Standes. Antwortet GitHub nicht (60 Fragen je Stunde und Anschluss), geht es über den Zweig. */
    private static String fresh() {
        try {
            String sha = new JSONObject(http.get(NEWEST)).getJSONObject("object").getString("sha");
            if (sha.matches("[0-9a-f]{40}")) return FILES + sha + "/kartendreher/download/";
        } catch (IOException | JSONException e) {
            Log.i("Kartendreher", "Neuester Stand unbekannt: " + e.getMessage());
        }
        return PLACES[1];
    }

    static PackageInfo installed(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Beim ersten Öffnen einer neuen Version sagen, dass sie da ist. */
    static void announce(Context c) {
        SharedPreferences p = c.getSharedPreferences("app", Context.MODE_PRIVATE);
        PackageInfo me = installed(c);
        int before = p.getInt("version", 0);
        if (before == me.versionCode) return;
        p.edit().putInt("version", me.versionCode).apply();
        if (before != 0 && (lockPage(c, false) != null || p.contains(LOCK_OFF))) p.edit().putBoolean(LOCK_DUE, true).apply();
        Toast.makeText(c, "Version " + me.versionName + " ist installiert ✓", Toast.LENGTH_LONG).show();
    }

    /**
     * Wer Samsungs „Automatische Sperre“ für das Update ausgeschaltet hat, soll sie wieder einschalten. Ob sie an ist,
     * verrät Android nicht. Fragt bei jedem Öffnen, bis man „Ist an“ tippt; ohne Update erst nach einer Stunde.
     */
    static void remindLock(Activity a) {
        SharedPreferences p = a.getSharedPreferences("app", Context.MODE_PRIVATE);
        long off = p.getLong(LOCK_OFF, 0);
        if (a.isDestroyed() || !p.getBoolean(LOCK_DUE, false) && (off == 0 || System.currentTimeMillis() - off < 3600000)) return;
        new AlertDialog.Builder(a)
                .setTitle("Automatische Sperre wieder an?")
                .setMessage("Hast du Samsungs „Automatische Sperre“ für das Update ausgeschaltet? Dann schalte sie jetzt wieder ein, sie schützt dein Gerät. "
                        + "Der Kartendreher läuft trotzdem weiter.\n\nTippe auf „Zur Sperre“. Landest du bei „Sicherheit und Datenschutz“, öffne dort „Automatische Sperre“.")
                .setPositiveButton("Zur Sperre", (d, w) -> {
                    remindLock(a); // wartet, wenn man zurückkommt
                    openLock(a);
                })
                .setNegativeButton("Ist an", (d, w) -> p.edit().remove(LOCK_DUE).remove(LOCK_OFF).apply())
                .setNeutralButton("Später", null)
                .show();
    }

    /** Seite der Sperre, falls das Gerät sie hat. Samsung nennt keine feste Adresse, deshalb wird sie gesucht. */
    private static Intent lockPage(Context c, boolean exact) {
        try {
            PackageInfo lock = c.getPackageManager().getPackageInfo("com.samsung.android.rampart", PackageManager.GET_ACTIVITIES);
            if (lock.activities != null) for (ActivityInfo i : lock.activities) {
                if (i.exported && i.enabled && i.permission == null && i.name.matches(".*\\.(Main|Settings?|Rampart|RampartMain|RampartSettings?)Activity"))
                    return new Intent().setClassName(i.packageName, i.name);
            }
            return exact ? null : new Intent(Settings.ACTION_SECURITY_SETTINGS);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    private static void openLock(Activity a) {
        Intent page = lockPage(a, true);
        try {
            if (page != null) {
                a.startActivity(page);
                return;
            }
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.i("Kartendreher", "Sperre nicht direkt erreichbar: " + e.getMessage());
        }
        try {
            a.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "Die Einstellungen ließen sich nicht öffnen. Öffne sie selbst und suche dort nach „Automatische Sperre“.", Toast.LENGTH_LONG).show();
        }
    }

    /** Nachsehen. Antwort: die neuere Version oder null, und ob die Update-Seite überhaupt erreichbar war. */
    static void check(Context c, BiConsumer<Update, Boolean> found) {
        Handler main = new Handler(Looper.getMainLooper());
        Context app = c.getApplicationContext();
        worker.execute(() -> {
            Update u = newest(installed(app).versionCode);
            boolean reached = Update.reached;
            main.post(() -> found.accept(u, reached));
        });
    }

    void offer(Activity a) {
        // Der Vermerk verschwindet nur, wenn die Installation wirklich ankam (Replaced)
        boolean stuck = a.getSharedPreferences("app", Context.MODE_PRIVATE).contains(UPDATING);
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(name + " ist da")
                .setMessage(stuck ? notes + "\n\nBeim letzten Versuch kam das Update nicht an." : notes)
                .setPositiveButton("Jetzt aktualisieren", (d, w) -> start(a))
                .setNegativeButton("Später", null);
        if (stuck && samsung()) b.setNeutralButton("Woran liegt das?", (d, w) -> explainSamsung(a));
        b.show();
    }

    private static boolean samsung() {
        return "samsung".equalsIgnoreCase(Build.MANUFACTURER);
    }

    /** Die „Automatische Sperre“ stoppt jede Installation außerhalb der Stores. Abschalten kann sie nur, wem das Handy gehört. */
    private void explainSamsung(Activity a) {
        if (a.isDestroyed()) return;
        new AlertDialog.Builder(a)
                .setTitle("Samsung blockiert das Update")
                .setMessage("Wahrscheinlich ist die „Automatische Sperre“ an. Sie stoppt alle Apps, die nicht aus einem Store kommen.\n\n"
                        + "1. Tippe unten auf „Einstellungen“.\n"
                        + "2. Öffne „Automatische Sperre“ und schalte sie aus. Du findest sie unter „Sicherheit und Datenschutz“.\n"
                        + "3. Komm zurück und tippe auf „Jetzt aktualisieren“.\n"
                        + "4. Schalte die Sperre danach wieder ein. Der Kartendreher erinnert dich daran und läuft trotzdem weiter.")
                .setPositiveButton("Einstellungen", (d, w) -> {
                    offer(a); // wartet, wenn man zurückkommt
                    a.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putLong(LOCK_OFF, System.currentTimeMillis()).apply();
                    openLock(a);
                })
                .setNegativeButton("Schließen", null)
                .show();
    }

    private void start(Activity a) {
        if (a.getPackageManager().canRequestPackageInstalls()) {
            load(a);
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("Einmal erlauben")
                .setMessage("Damit der Kartendreher sich selbst aktualisieren kann, schalte auf der nächsten Seite "
                        + "den Schalter für den Kartendreher ein. Geh dann zurück und tippe noch einmal auf „Jetzt aktualisieren“."
                        + (samsung() ? "\n\nLässt sich der Schalter nicht antippen, ist Samsungs „Automatische Sperre“ an." : ""))
                .setPositiveButton("Weiter", (d, w) -> {
                    try {
                        a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
                        offer(a); // wartet, wenn man zurückkommt
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(a, "Die Einstellung ließ sich nicht öffnen. Suche in den Einstellungen selbst nach „Unbekannte Apps installieren“.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Abbrechen", null);
        if (samsung()) b.setNeutralButton("Hilfe zur Sperre", (d, w) -> explainSamsung(a));
        b.show();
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
                problem = "Die neue Version ließ sich nicht laden. Meist ist das Internet zu langsam oder weg.\n\nSo behebst du es: Prüfe WLAN oder mobile Daten, dann tippe auf „Noch einmal“.\n\n(" + e.getMessage() + ")";
            }
            String text = problem;
            main.post(() -> {
                if (a.isDestroyed()) return;
                if (text == null && !cancelled.get()) {
                    dialog.setTitle("Wird installiert …");
                    dialog.setMessage("Der Kartendreher schließt sich gleich. Öffnet er sich nicht von selbst wieder, tippe auf sein Symbol.");
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setVisibility(View.GONE);
                    watch(a, dialog, main, 0);
                    return;
                }
                dialog.dismiss();
                if (!cancelled.get()) explain(a, text);
            });
        });
        onProblem = text -> {
            if (a.isDestroyed()) return;
            dialog.dismiss();
            explain(a, text);
        };
    }

    /**
     * Klappt die Installation, beendet Android diese App. Ist sie nach 25 Sekunden noch da, wurde etwas gestoppt,
     * ohne dass Android es meldet. Solange eine Nachfrage davorliegt, läuft die Zeit nicht.
     */
    private void watch(Activity a, AlertDialog dialog, Handler main, int seconds) {
        main.postDelayed(() -> {
            if (a.isDestroyed() || !dialog.isShowing()) return;
            if (seconds < 25) {
                watch(a, dialog, main, dialog.getWindow().getDecorView().hasWindowFocus() ? seconds + 1 : seconds);
                return;
            }
            dialog.dismiss();
            if (samsung()) explainSamsung(a);
            else explain(a, "Dein Handy hat die Installation nicht abgeschlossen und keinen Grund genannt. Vielleicht hat ein Schutzprogramm sie gestoppt.\n\nSo behebst du es: Tippe auf „Noch einmal“ und bestätige alle Fragen. Klappt das nicht, schalte das Schutzprogramm kurz aus oder nimm „Im Browser laden“.");
        }, 1000);
    }

    /** Sagt, woran es lag, und bietet den Weg über den Browser an. */
    private void explain(Activity a, String text) {
        if (a.isDestroyed()) return;
        new AlertDialog.Builder(a)
                .setTitle("Noch nicht aktualisiert")
                .setMessage(text)
                .setPositiveButton("Im Browser laden", (d, w) -> {
                    try {
                        a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(a, "Kein Browser gefunden. Installiere einen, zum Beispiel Chrome, und versuch es noch einmal.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("Noch einmal", (d, w) -> start(a))
                .setNegativeButton(samsung() ? "Samsung-Sperre?" : "Schließen", (d, w) -> {
                    if (samsung()) explainSamsung(a);
                })
                .show();
    }

    /** Grund in einfachen Worten, dahinter Androids eigene Angabe für die Fehlersuche. */
    static String reason(int status, String detail) {
        String text;
        switch (status) {
            case PackageInstaller.STATUS_FAILURE_ABORTED:
                text = "Die Installation wurde abgebrochen. Entweder wurde die letzte Frage nicht mit „Aktualisieren“ oder „Installieren“ bestätigt, oder Play Protect hat sie gestoppt.\n\nSo behebst du es: Tippe auf „Noch einmal“ und bestätige die letzte Frage. Meldet sich Play Protect, wähle dort „Weitere Details“ und „Trotzdem installieren“.";
                break;
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                text = "Dein Handy hat die Installation blockiert, zum Beispiel durch Play Protect oder die automatische Sperre von Samsung.\n\nSo behebst du es: Schalte auf Samsung-Geräten die „Automatische Sperre“ kurz aus (Einstellungen, „Sicherheit und Datenschutz“) und tippe auf „Noch einmal“.";
                break;
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                text = "Die neue Version passt nicht zur installierten.\n\nSo behebst du es: Lade sie über „Im Browser laden“. Lässt sie sich auch so nicht installieren, lösche den Kartendreher und installiere ihn neu. Dabei gehen eine laufende Partie und deine Einstellungen verloren.";
                break;
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                text = "Auf dem Gerät ist zu wenig Speicher frei.\n\nSo behebst du es: Lösche ein paar Videos oder Apps, die du nicht brauchst, und tippe auf „Noch einmal“.";
                break;
            default:
                text = "Android konnte die neue Version nicht installieren.\n\nSo behebst du es: Starte das Gerät neu und tippe auf „Noch einmal“. Hilft das nicht, nimm „Im Browser laden“.";
        }
        return text + "\n\n(Code " + status + (detail == null ? "" : ": " + detail) + ")";
    }

    private void install(Context app, Consumer<Integer> progress, AtomicBoolean cancelled) throws IOException {
        PackageInstaller installer = app.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.getPackageName());
        // Ab Android 12 darf eine App sich selbst ohne weitere Nachfrage aktualisieren; Android fragt trotzdem, wenn es will
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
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
            app.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putLong(UPDATING, System.currentTimeMillis()).commit();
            session.commit(PendingIntent.getBroadcast(app, 0, new Intent(app, Result.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | mutable).getIntentSender());
            done = true;
        } finally {
            c.disconnect();
            if (!done) installer.abandonSession(id);
        }
    }

    /** Nach dem Update wieder öffnen. Android lässt das nur zu, wenn „Über anderen Apps einblenden“ erlaubt ist. */
    public static final class Replaced extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
            SharedPreferences p = c.getSharedPreferences("app", Context.MODE_PRIVATE);
            long since = System.currentTimeMillis() - p.getLong(UPDATING, 0);
            p.edit().remove(UPDATING).apply();
            if (since < 120000) c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    /** Antwort von Android: nachfragen oder Fehler zeigen. Nicht exportiert, nur das System erreicht ihn. */
    public static final class Result extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                try {
                    if (ask != null) c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (ActivityNotFoundException | SecurityException e) {
                    report(c, reason(PackageInstaller.STATUS_FAILURE, e.getMessage()));
                }
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                report(c, reason(status, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)));
            }
        }

        private static void report(Context c, String text) {
            Log.w("Kartendreher", "Update: " + text);
            if (onProblem != null) onProblem.accept(text);
            else Toast.makeText(c, text, Toast.LENGTH_LONG).show();
        }
    }
}
