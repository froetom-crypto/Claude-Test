package de.froetom.kartendreher;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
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
import java.util.HashMap;
import java.util.Map;

/**
 * Unten liegt der Qobuz-Webplayer, darüber eine deckende Spielfläche.
 * Der Webplayer bleibt "sichtbar" (nur überdeckt), damit Android ihn nicht drosselt.
 */
public class MainActivity extends ComponentActivity {
    private static final String HOME = "https://play.qobuz.com/";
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
    private String pending; // Auftrag, der auf das Laden wartet

    private final ActivityResultLauncher<ScanOptions> scanner =
            registerForActivityResult(new ScanContract(), r -> {
                if (r.getContents() != null) onScanned(r.getContents());
            });

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            js("window.__kd ? __kd.status() : null", MainActivity.this::showStatus);
            handler.postDelayed(this, 700);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            driver = asset("driver.js");
            JSONArray all = new JSONArray(asset("karten.json"));
            for (int i = 0; i < all.length(); i++) {
                JSONArray c = all.getJSONArray(i);
                cards.put(c.getString(0) + "/" + c.getInt(1), c);
            }
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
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
        web.loadUrl(HOME);
        if (state == null) openCard(getIntent());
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
        handler.post(poll);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(poll);
        super.onStop();
    }

    @Override protected void onDestroy() {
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
        status = text(20);
        status.setText("Beim ersten Start: „Qobuz öffnen“ und dort anmelden. Danach eine Karte scannen.");
        solution = text(26);
        solution.setVisibility(View.INVISIBLE);
        box.addView(status);
        box.addView(solution);
        Button scan = button("Karte scannen", v -> scan());
        scan.setTextSize(22);
        scan.setMinHeight(dp(96));
        box.addView(scan, new LinearLayout.LayoutParams(-1, -2));
        playPause = button("Pause", v -> js("window.__kd && __kd." + (playing ? "pause()" : "resume()"), null));
        reveal = button("Auflösen", v -> solution.setVisibility(View.VISIBLE));
        playPause.setEnabled(false);
        reveal.setEnabled(false);
        box.addView(playPause, new LinearLayout.LayoutParams(-1, -2));
        box.addView(reveal, new LinearLayout.LayoutParams(-1, -2));
        box.addView(button("Qobuz öffnen", v -> askShowQobuz()), new LinearLayout.LayoutParams(-1, -2));
        return box;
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
        js("window.__kd && __kd.stop()", null);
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
        js("window.__kd && __kd.stop()", null);
        solution.setVisibility(View.INVISIBLE);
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
        if (card == null || raw == null || "null".equals(raw)) return;
        JSONObject s;
        try {
            // evaluateJavascript liefert den zurückgegebenen JSON-Text noch einmal als JSON-String
            s = new JSONObject((String) new JSONTokener(raw).nextValue());
        } catch (JSONException | ClassCastException e) {
            return;
        }
        playing = s.optBoolean("playing");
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
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Diagnose", t));
            Toast.makeText(this, "Diagnose kopiert", Toast.LENGTH_SHORT).show();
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
