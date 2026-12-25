package de.froetom.kartendreher;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;

import com.google.zxing.client.android.Intents;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unten liegt der Qobuz-Webplayer, darüber eine deckende Spielfläche.
 * Der Webplayer bleibt "sichtbar" (nur überdeckt), damit Android ihn nicht drosselt.
 */
public class MainActivity extends ComponentActivity {
    private static final String HOME = "https://play.qobuz.com/";
    private static final String FORGOT = "https://www.qobuz.com/signin/forget-password";
    private static final int BG = Color.rgb(0x14, 0x21, 0x1F);
    private static final int TEXT = Color.rgb(0xF3, 0xEE, 0xE2);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private View cover;
    private View backBar;
    private TextView status;
    private TextView solution;
    private Button playPause;
    private Button reveal;
    private final Map<String, JSONArray> cards = new HashMap<>(); // "de-aaaa0012/237"
    private String driver;
    private JSONArray card; // [Ausgabe, Nummer, Interpret, Titel, Jahr]
    private boolean playing;
    private boolean pageReady; // Webplayer geladen?
    private Spinner services;
    private Service service = Service.CLIP;
    private final Clip clip = new Clip();
    private AudioManager audio;
    View curtain; // Vorhang über der fremden Musik-App
    private TextView curtainText;
    private DiscView disc;
    private boolean resumed;
    private final Runnable comeBack = this::comeBack;
    private Runnable external; // laufender Startversuch in einer fremden App
    private boolean externalStarted;
    private boolean webLoaded;
    private boolean loginNeeded;
    private String hint;
    private final List<Service> offered = new ArrayList<>();
    private Button openQobuz;
    private Button setup;
    private String pending; // Auftrag, der auf das Laden wartet

    private final ActivityResultLauncher<ScanOptions> scanner =
            registerForActivityResult(new ScanContract(), r -> {
                if (r.getContents() != null) onScanned(r.getContents());
            });

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (service == Service.QOBUZ_WEB) js("window.__kd ? __kd.status() : null", MainActivity.this::showStatus);
            else if (service == Service.CLIP) showClip();
            else if (externalStarted) showExternalPlaying();
            handler.postDelayed(this, 700);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            driver = asset("match.js") + "\n" + asset("driver.js");
            JSONArray all = new JSONArray(asset("karten.json"));
            for (int i = 0; i < all.length(); i++) {
                JSONArray c = all.getJSONArray(i);
                cards.put(c.getString(0) + "/" + c.getInt(1), c);
            }
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
        audio = getSystemService(AudioManager.class);
        FrameLayout root = new FrameLayout(this);
        root.addView(webSide());
        cover = gameSide();
        root.addView(cover);
        setContentView(root);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (cover.getVisibility() == View.VISIBLE) moveTaskToBack(true);
                else if (web.canGoBack()) web.goBack();
                else showGame(true);
            }
        });
        fillServices();
        if (state != null) return;
        openCard(getIntent());
        if (card == null && !prefs().contains("service")) askForService();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openCard(intent);
    }

    /** Karte wurde mit der Handykamera gescannt und als Link geöffnet. */
    private void openCard(Intent intent) {
        if (!Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getDataString() == null) return;
        showGame(true);
        onScanned(intent.getDataString());
    }

    @Override protected void onStart() {
        super.onStart();
        if (external == null) fillServices(); // inzwischen kann sich etwas geändert haben
        handler.post(poll);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override protected void onStop() {
        handler.removeCallbacks(poll);
        super.onStop();
    }

    @Override protected void onDestroy() {
        cancelExternal();
        clip.stop();
        web.destroy();
        super.onDestroy();
    }

    // ---------- Oberfläche ----------

    private View webSide() {
        LinearLayout box = column();
        web = webView();
        box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(BG);
        bar.addView(button("Zum Spiel", v -> showGame(true)), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button("Diagnose kopieren", v -> copyDiagnosis()), new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(bar);
        backBar = bar;
        return box;
    }

    private View gameSide() {
        LinearLayout box = column();
        box.setBackgroundColor(BG);
        box.setGravity(Gravity.CENTER);
        int p = dp(24);
        box.setPadding(p, p, p, p);
        box.setClickable(true); // Berührungen nicht an den Webplayer durchlassen
        disc = new DiscView(this);
        box.addView(disc, new LinearLayout.LayoutParams(-1, 0, 1));
        status = text(20);
        status.setPadding(0, dp(16), 0, dp(16));
        solution = text(26);
        solution.setVisibility(View.GONE);
        box.addView(status);
        box.addView(solution);
        Button scan = button("Karte scannen", v -> {
            // Ohne die Erlaubnis würde die Karte erkannt, aber kein Song starten
            if (missingSteps() > 0) askForCurtain();
            else if (service == Service.QOBUZ_WEB && loginNeeded) {
                showGame(false);
                Toast.makeText(this, "Melde dich mit E-Mail und Passwort an (nicht über Google) und tippe dann unten auf „Zum Spiel“.", Toast.LENGTH_LONG).show();
            } else scan();
        });
        scan.setTextSize(22);
        scan.setMinHeight(dp(96));
        box.addView(scan, new LinearLayout.LayoutParams(-1, -2));
        services = new Spinner(this);
        services.setMinimumHeight(dp(56));
        services.setContentDescription("Musikdienst");
        services.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { choose(offered.get(pos)); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        box.addView(services, new LinearLayout.LayoutParams(-1, -2));
        playPause = button("Pause", v -> {
            if (service == Service.CLIP) {
                clip.toggle();
                showClip();
            } else if (service == Service.QOBUZ_WEB) js("window.__kd && __kd." + (playing ? "pause()" : "resume()"), null);
            else mediaKey(playing ? KeyEvent.KEYCODE_MEDIA_PAUSE : KeyEvent.KEYCODE_MEDIA_PLAY);
        });
        reveal = button("Auflösen", v -> showSolution(solution.getVisibility() != View.VISIBLE));
        playPause.setEnabled(false);
        reveal.setEnabled(false);
        box.addView(playPause, new LinearLayout.LayoutParams(-1, -2));
        box.addView(reveal, new LinearLayout.LayoutParams(-1, -2));
        openQobuz = button("Qobuz öffnen", v -> askShowQobuz());
        setup = button("Titel verdecken erlauben", v -> askForCurtain());
        for (Button b : new Button[] {openQobuz, setup}) box.addView(b, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    private void showSolution(boolean show) {
        solution.setVisibility(show ? View.VISIBLE : View.GONE);
        reveal.setText(show ? "Verdecken" : "Auflösen");
    }

    private void askShowQobuz() {
        if (card == null) {
            showGame(false);
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage("Achtung: Dort ist der aktuelle Titel zu sehen.")
                .setPositiveButton("Trotzdem öffnen", (d, w) -> showGame(false))
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void showGame(boolean game) {
        cover.setVisibility(game ? View.VISIBLE : View.GONE);
        // Verdeckte Webseite auch für Vorlesehilfen ausblenden, sonst verraten sie den Titel
        web.setImportantForAccessibility(game
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        backBar.setImportantForAccessibility(game
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(int sp) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(24));
        return t;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------- Spiel ----------

    private void scan() {
        stopMusic();
        ScanOptions o = new ScanOptions();
        o.setCaptureActivity(ScanActivity.class);
        o.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        o.setBeepEnabled(false);
        o.setPrompt("QR-Code der Karte ins Bild halten");
        // Die Karten haben teils helle Codes auf dunklem Grund: beide Varianten lesen
        o.addExtra(Intents.Scan.SCAN_TYPE, Intents.Scan.MIXED_SCAN);
        scanner.launch(o);
    }

    private void onScanned(String content) {
        card = null;
        pending = null;
        stopMusic();
        showSolution(false);
        reveal.setEnabled(false);
        playPause.setEnabled(false);
        CardCode code = CardCode.parse(content);
        if (code == null) {
            status.setText("Das ist kein Karten-Code.");
            return;
        }
        JSONArray found = cards.get(code.edition + "/" + code.number);
        if (found == null) {
            status.setText("Karte " + code.number + " der Ausgabe „" + code.edition + "“ ist nicht in der Liste.");
            return;
        }
        card = found;
        solution.setText(card.optString(2) + "\n" + card.optString(3) + "\n" + card.optString(4));
        reveal.setEnabled(true);
        status.setText("Song wird gesucht …");
        if (service == Service.CLIP) {
            clip.play(card.optString(2), card.optString(3), new Clip.Listener() {
                @Override public void started() { showClip(); }
                @Override public void failed(String message) { status.setText(message); }
            });
            return;
        }
        if (service.isApp()) {
            playExternal(card.optString(2), card.optString(3));
            return;
        }
        pending = "__kd.play(" + JSONObject.quote(card.optString(2)) + ","
                + JSONObject.quote(card.optString(3)) + ")";
        startPending();
    }

    private void startPending() {
        if (!pageReady || pending == null) return;
        js(driver + "\n;" + pending, null);
        pending = null;
    }

    private void showStatus(String raw) {
        if (raw == null || "null".equals(raw)) return;
        JSONObject s;
        try {
            // evaluateJavascript liefert den zurückgegebenen JSON-Text noch einmal als JSON-String
            s = new JSONObject((String) new JSONTokener(raw).nextValue());
        } catch (JSONException | ClassCastException e) {
            return;
        }
        loginNeeded = s.optBoolean("login");
        if (card == null) return;
        playing = s.optBoolean("playing");
        disc.spin(playing);
        playPause.setText(playing ? "Pause" : "Weiter");
        String state = s.optString("state");
        playPause.setEnabled("done".equals(state));
        switch (state) {
            case "search": status.setText("Song wird gesucht …"); break;
            case "start": status.setText("Song wird gestartet …"); break;
            case "done": status.setText(playing ? "♪ Song läuft" : "Pausiert"); break;
            case "login": status.setText("Bitte zuerst bei Qobuz anmelden („Qobuz öffnen“), dann die Karte neu scannen."); break;
            case "notfound": status.setText("Diesen Song habe ich bei Qobuz nicht gefunden. Nimm eine andere Karte."); break;
            case "failed": status.setText("Der Song ließ sich nicht starten. Scanne noch einmal oder starte ihn über „Qobuz öffnen“ von Hand."); break;
            default: break;
        }
    }

    private void showClip() {
        if (!clip.active()) return;
        playing = clip.playing();
        disc.spin(playing);
        playPause.setEnabled(true);
        playPause.setText(playing ? "Pause" : "Abspielen");
        status.setText(playing ? "♪ Song läuft" : "Raten! Danach „Auflösen“ antippen.");
    }

    // ---------- Andere Musik-Apps ----------

    private SharedPreferences prefs() {
        return getSharedPreferences("app", MODE_PRIVATE);
    }

    /** Nur Dienste, die auf diesem Handy von selbst starten; ohne eigene Wahl die Hörprobe. */
    private void fillServices() {
        offered.clear();
        for (Service s : Service.values()) if (s.available(this)) offered.add(s);
        Service saved = null;
        try {
            saved = Service.valueOf(prefs().getString("service", ""));
        } catch (IllegalArgumentException ignored) { }
        service = saved != null && offered.contains(saved) ? saved : Service.CLIP;
        String[] names = new String[offered.size()];
        for (int i = 0; i < names.length; i++) names[i] = "♫ " + offered.get(i).label;
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        services.setAdapter(a);
        services.setSelection(offered.indexOf(service));
        showService();
    }

    private void askForService() {
        String[] names = new String[offered.size()];
        for (int i = 0; i < names.length; i++) names[i] = offered.get(i).label;
        new AlertDialog.Builder(this)
                .setTitle("Womit möchtest du die Songs abspielen?")
                .setItems(names, (d, i) -> {
                    prefs().edit().putString("service", offered.get(i).name()).apply();
                    services.setSelection(i);
                })
                .show();
    }

    private void choose(Service s) {
        if (s == service) return;
        stopMusic();
        service = s;
        prefs().edit().putString("service", s.name()).apply();
        card = null;
        showSolution(false);
        reveal.setEnabled(false);
        playPause.setEnabled(false);
        status.setText("");
        showService();
    }

    /** Knöpfe und Hinweis passend zum gewählten Dienst. */
    private void showService() {
        boolean web = service == Service.QOBUZ_WEB;
        int missing = missingSteps();
        openQobuz.setVisibility(web ? View.VISIBLE : View.GONE);
        setup.setVisibility(missing > 0 ? View.VISIBLE : View.GONE);
        if (web && !webLoaded) {
            webLoaded = true;
            this.web.loadUrl(HOME);
        }
        // Nur einen früheren Hinweis ersetzen, keine Meldung zur letzten Karte
        if (status.length() > 0 && !status.getText().toString().equals(hint)) return;
        hint = web ? "Einmalig: „Qobuz öffnen“ und mit E-Mail und Passwort anmelden. Danach eine Karte scannen."
                : missing > 0 ? service.label + " gewählt. Erlaube einmalig das Verdecken, dann scanne eine Karte."
                : service == Service.CLIP ? "Scanne eine Karte. Der Song startet von selbst."
                : service.label + " ist bereit. Scanne eine Karte.";
        status.setText(hint);
    }

    private int missingSteps() {
        return !service.isApp() || Settings.canDrawOverlays(this) ? 0 : 1;
    }

    private void copy(String text) {
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Diagnose", text));
        Toast.makeText(this, "Diagnose kopiert", Toast.LENGTH_SHORT).show();
    }

    private void askForCurtain() {
        new AlertDialog.Builder(this)
                .setTitle("Titel verdecken")
                .setMessage("Beim Starten öffnet sich kurz die Musik-App. Damit dabei niemand den Titel sieht, "
                        + "braucht der Kartendreher die Erlaubnis „Über anderen Apps einblenden“.")
                .setPositiveButton("Erlauben", (d, w) -> startActivity(new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("Später", null)
                .show();
    }

    private void mediaKey(int code) {
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private void stopMusic() {
        disc.spin(false);
        cancelExternal();
        clip.stop();
        js("window.__kd && __kd.stop()", null);
        if (externalStarted) mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
        externalStarted = false;
    }

    private void playExternal(String artist, String title) {
        if (!Settings.canDrawOverlays(this)) {
            // Ohne Vorhang wäre der Titel zu sehen: dann lieber gar nicht starten
            status.setText("Damit niemand den Titel sieht, fehlt noch eine Erlaubnis. Danach die Karte neu scannen.");
            askForCurtain();
            return;
        }
        status.setText("Song wird gestartet …");
        showCurtain();
        external = new Attempt(artist, title);
        handler.post(external);
    }

    /** Startet den Song in der Musik-App mit Androids Befehl „Spiel dieses Lied“. */
    private final class Attempt implements Runnable {
        private final String artist;
        private final String title;
        private final long begin = SystemClock.uptimeMillis();
        private long launched; // 0 = noch nicht geöffnet
        private int heard;

        Attempt(String artist, String title) {
            this.artist = artist;
            this.title = title;
        }

        @Override public void run() {
            if (step()) handler.postDelayed(this, 400);
        }

        private boolean step() {
            long now = SystemClock.uptimeMillis();
            if (launched == 0) {
                // Erst wenn der alte Song verstummt ist, lässt sich der neue erkennen
                if (audio.isMusicActive() && now - begin < 3000) return true;
                launched = now;
                externalStarted = true;
                if (launch(service.playIntent(artist, title))) return true;
                endExternal("Die App ließ sich nicht öffnen.");
                return false;
            }
            if (audio.isMusicActive()) {
                if (++heard < 3) return true;
                endExternal("♪ Song läuft");
                return false;
            }
            heard = 0;
            if (now - launched < 15000) return true;
            endExternal(service.label + " hat den Song nicht gestartet. Wähle am besten „" + Service.CLIP.label + "“.");
            return false;
        }
    }

    private boolean launch(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** Kartendreher wieder nach vorn holen; der Vorhang fällt erst, wenn das geklappt hat. */
    private void endExternal(String message) {
        external = null;
        status.setText(message);
        showService();
        if (curtain != null) curtainText.setText(message);
        comeBack();
    }

    private void comeBack() {
        if (resumed) {
            handler.postDelayed(this::hideCurtain, 300); // eigene Oberfläche erst zeichnen lassen
            return;
        }
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        handler.postDelayed(comeBack, 700);
    }

    private void cancelExternal() {
        if (external != null) handler.removeCallbacks(external);
        external = null;
        handler.removeCallbacks(comeBack);
        hideCurtain();
    }

    private void showExternalPlaying() {
        if (card == null || external != null) return;
        playing = audio.isMusicActive();
        disc.spin(playing);
        playPause.setText(playing ? "Pause" : "Weiter");
        playPause.setEnabled(true);
        if (playing) status.setText("♪ Song läuft");
    }

    private void showCurtain() {
        if (curtain != null) return;
        LinearLayout box = column();
        box.setBackgroundColor(BG);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        DiscView d = new DiscView(this);
        d.spin(true);
        box.addView(d, new LinearLayout.LayoutParams(-1, 0, 1));
        curtainText = text(24);
        curtainText.setPadding(0, dp(16), 0, dp(24));
        curtainText.setText("Song wird gestartet …");
        box.addView(curtainText);
        box.addView(button("Zurück zum Kartendreher", v -> {
            if (external != null) {
                handler.removeCallbacks(external);
                mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
                endExternal("Abgebrochen. Scanne eine Karte.");
            } else {
                handler.removeCallbacks(comeBack);
                comeBack();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE);
        getSystemService(WindowManager.class).addView(box, p);
        curtain = box;
    }

    private void hideCurtain() {
        if (curtain != null) getSystemService(WindowManager.class).removeView(curtain);
        curtain = null;
    }

    // ---------- Webplayer ----------

    @SuppressLint("SetJavaScriptEnabled")
    private WebView webView() {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        // Der Webplayer ist für Desktop-Browser gedacht
        s.setUserAgentString(s.getUserAgentString()
                .replaceFirst("\\(Linux; Android[^)]*\\)", "(X11; Linux x86_64)")
                .replace("Version/4.0 ", "").replace(" Mobile ", " "));
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.setWebChromeClient(new WebChromeClient() {
            @Override public Bitmap getDefaultVideoPoster() {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String host = String.valueOf(r.getUrl().getHost());
                if (r.isForMainFrame() && (host.equals("accounts.google.com") || host.endsWith("facebook.com"))) {
                    explainPasswordLogin();
                    return true;
                }
                return !"https".equals(r.getUrl().getScheme()); // keine App-Links, kein http
            }
            @Override public void onPageFinished(WebView v, String url) {
                if (url.startsWith(HOME)) {
                    js(driver, null);
                    pageReady = true;
                    startPending();
                }
                CookieManager.getInstance().flush();
            }
        });
        return w;
    }

    /** Google und Facebook lassen Anmeldungen in eingebauten Browsern nicht zu. Ein Qobuz-Passwort geht immer. */
    private void explainPasswordLogin() {
        new AlertDialog.Builder(this)
                .setTitle("Bitte mit Passwort anmelden")
                .setMessage("Google und Facebook erlauben die Anmeldung nur im normalen Browser, nicht innerhalb einer App.\n\n"
                        + "So geht es trotzdem: Lege bei Qobuz ein Passwort fest. Nimm dafür die E-Mail-Adresse deines "
                        + "Google- oder Facebook-Kontos. Melde dich dann hier mit E-Mail und Passwort an.")
                .setPositiveButton("Passwort festlegen", (d, w) -> launch(new Intent(Intent.ACTION_VIEW, Uri.parse(FORGOT))))
                .setNegativeButton("Zurück", null)
                .show();
    }

    private interface Result { void got(String json); }

    private void js(String code, Result r) {
        web.evaluateJavascript(code, r == null ? null : r::got);
    }

    private void copyDiagnosis() {
        js("window.__kd ? __kd.diagnose() : 'Steuerung nicht geladen: ' + location.host", raw -> {
            String t = raw;
            try {
                t = String.valueOf(new JSONTokener(raw).nextValue());
            } catch (JSONException ignored) { }
            copy(t);
        });
    }

    private String asset(String name) throws IOException {
        try (InputStream in = getAssets().open(name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
