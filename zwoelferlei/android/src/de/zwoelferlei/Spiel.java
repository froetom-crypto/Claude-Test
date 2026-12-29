package de.zwoelferlei;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.*;
import java.io.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Zeigt die mitgelieferte Seite. Als Mitspieler lädt sie dieselbe Seite vom Handy des Gastgebers. */
public class Spiel extends Activity {
    // von Google für App-eigene Dateien reservierter Name, es geht keine Anfrage dorthin
    private static final String HEIM = "appassets.androidplatform.net", START = "https://" + HEIM + "/index.html";
    /** Webseite für Online-Tische, falls jemand so einen Code scannt */
    private static final String NETZSEITE = "froetom-crypto.github.io";
    private WebView web;
    private PermissionRequest kamera;
    private Netz netz;
    private WifiManager.MulticastLock rundruf;
    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback wlan;
    /** Nur die eigene Seite darf die Brücke benutzen, nicht die vom Gastgeber geladene. */
    private volatile boolean daheim = true;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        netz = new Netz(this::lies, this::melde);
        rundruf = ((WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE)).createMulticastLock("zwoelferlei");
        rundruf.setReferenceCounted(false);
        cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        // Ein WLAN ohne Internet würde Android sonst übergehen und den Mitspieler im Mobilfunknetz suchen.
        wlan = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { cm.bindProcessToNetwork(n); }
            @Override public void onLost(Network n) { if (n.equals(cm.getBoundNetworkForProcess())) cm.bindProcessToNetwork(null); }
        };
        cm.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), wlan);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        web.setBackgroundColor(0xff0b4a50);
        web.addJavascriptInterface(new Bruecke(), "Geraet");
        web.setWebChromeClient(new WebChromeClient() {
            // Kamera für den QR-Scanner, nur für die eigenen Seiten und nur das Bild
            @Override public void onPermissionRequest(PermissionRequest p) {
                String h = String.valueOf(p.getOrigin().getHost());
                boolean bild = p.getResources().length == 1 && PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(p.getResources()[0]);
                if (!bild || !"https".equals(p.getOrigin().getScheme()) || !(HEIM.equals(h) || NETZSEITE.equals(h))) { p.deny(); return; }
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) { p.grant(p.getResources()); return; }
                if (kamera != null) kamera.deny();
                kamera = p;
                requestPermissions(new String[] { Manifest.permission.CAMERA }, 1);
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest p) { if (p == kamera) kamera = null; }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HEIM.equals(u.getHost())) return null;
                String f = u.getLastPathSegment() == null ? "index.html" : u.getLastPathSegment();
                try { return new WebResourceResponse(Netz.typ(f).split(";")[0], f.endsWith(".woff2") ? null : "utf-8", getAssets().open(f)); }
                catch (IOException e) { return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null); }
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap i) { daheim = url.startsWith("https://" + HEIM + "/"); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String h = String.valueOf(r.getUrl().getHost());
                return !HEIM.equals(h) && !(NETZSEITE.equals(h) && "https".equals(r.getUrl().getScheme())) && !h.matches("(10|172|192)(\\.\\d{1,3}){3}");
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && !HEIM.equals(r.getUrl().getHost())) v.loadUrl(START + "#weg");
            }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
        });
        setContentView(web);
        web.loadUrl(START);
    }

    @Override public void onRequestPermissionsResult(int nr, String[] was, int[] ja) {
        PermissionRequest p = kamera; kamera = null;
        if (p == null) return;
        if (ja.length > 0 && ja[0] == PackageManager.PERMISSION_GRANTED) p.grant(p.getResources()); else p.deny();
    }

    private byte[] lies(String f) throws IOException {
        try (InputStream in = getAssets().open(f)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    private void melde(String art, String id, String text) {
        runOnUiThread(() -> {
            if (daheim && !isDestroyed())
                web.evaluateJavascript("window.vomGeraet&&vomGeraet(" + JSONObject.quote(art) + "," + JSONObject.quote(id) + "," + JSONObject.quote(text) + ")", null);
        });
    }

    private class Bruecke {
        @JavascriptInterface public void suchen() { if (daheim) { rundruf.acquire(); netz.schliessen(); netz.suchen(); } }
        @JavascriptInterface public int oeffnen() {
            if (!daheim) return 0;
            netz.suchenEnde();
            if (rundruf.isHeld()) rundruf.release();
            try { return netz.oeffnen(); } catch (IOException e) { return 0; }
        }
        @JavascriptInterface public void info(String i) { if (daheim) netz.info(i); }
        @JavascriptInterface public void senden(String id, String text) { if (daheim) netz.senden(id, text); }
        @JavascriptInterface public String adressen() { return daheim ? new JSONArray(Netz.adressen()).toString() : "[]"; }
    }

    @Override protected void onDestroy() {
        netz.schliessen(); netz.suchenEnde();
        if (rundruf.isHeld()) rundruf.release();
        cm.unregisterNetworkCallback(wlan);
        cm.bindProcessToNetwork(null);
        web.destroy();
        super.onDestroy();
    }

    /** Zurück fragt im Spiel erst nach, vom Startbild aus schließt es die App. */
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.zurueck?zurueck():false", r -> { if ("true".equals(r)) return; if (daheim) finish(); else web.loadUrl(START); });
    }
}
