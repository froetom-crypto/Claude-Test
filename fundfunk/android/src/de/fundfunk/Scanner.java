package de.fundfunk;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.*;
import java.io.IOException;
import java.util.Locale;
import org.json.JSONObject;

/** Zeigt die mitgelieferte Seite mit Live-Kamera und deutscher Sprachausgabe. */
public class Scanner extends Activity {
    // von Google für App-eigene Dateien reservierter Name, es geht keine Anfrage dorthin; https ist für die Kamera nötig
    private static final String HOST = "appassets.androidplatform.net";
    private static final int KAMERA = 1, BILD = 2;
    private WebView web;
    private TextToSpeech tts;
    private volatile int ttsBereit; // 0 startet, 1 bereit, -1 kein Deutsch
    private PermissionRequest kameraFrage;
    private ValueCallback<Uri[]> bildAntwort;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        web.setBackgroundColor(0xff8edbd2);
        web.addJavascriptInterface(new Stimme(), "AndroidStimme");
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest r) {
                boolean kamera = false;
                for (String x : r.getResources()) kamera |= PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(x);
                if (!kamera || !HOST.equals(r.getOrigin().getHost())) { r.deny(); return; }
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) { erlaube(r); return; }
                if (kameraFrage != null) kameraFrage.deny();
                kameraFrage = r;
                requestPermissions(new String[]{Manifest.permission.CAMERA}, KAMERA);
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest r) { if (r == kameraFrage) kameraFrage = null; }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> antwort, FileChooserParams p) {
                if (bildAntwort != null) bildAntwort.onReceiveValue(null);
                bildAntwort = antwort;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                try { startActivityForResult(i, BILD); return true; }
                catch (Exception e) { bildAntwort = null; return false; }
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String f = u.getLastPathSegment() == null ? "index.html" : u.getLastPathSegment();
                try { return new WebResourceResponse(f.endsWith(".js") ? "text/javascript" : "text/html", "utf-8", getAssets().open(f)); }
                catch (IOException e) { return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null); }
            }
            // Quellen und andere fremde Seiten gehören in den Browser, nie in diese WebView
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                if ("https".equals(u.getScheme()) || "http".equals(u.getScheme()))
                    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* kein Browser */ }
                return true;
            }
        });
        setContentView(web);
        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) { ttsBereit = -1; return; }
            int l = tts.setLanguage(Locale.GERMANY);
            tts.setPitch(0.95f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { melde("start", id); }
                @Override public void onDone(String id) { melde("ende", id); }
                @Override public void onError(String id) { melde("fehler", id); }
                @Override public void onError(String id, int code) { melde("fehler", id); }
                @Override public void onStop(String id, boolean unterbrochen) { melde("stopp", id); }
            });
            ttsBereit = l == TextToSpeech.LANG_MISSING_DATA || l == TextToSpeech.LANG_NOT_SUPPORTED ? -1 : 1;
        });
        web.loadUrl("https://" + HOST + "/");
    }

    private void erlaube(PermissionRequest r) { r.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE}); }

    private void melde(String was, String id) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window.stimmeMeldet&&stimmeMeldet(" + JSONObject.quote(was) + "," + JSONObject.quote(id) + ")", null); });
    }

    /** Wird aus ersatz.js aufgerufen. */
    private class Stimme {
        @JavascriptInterface public int bereit() { return ttsBereit; }
        @JavascriptInterface public boolean sprich(String text, String id, float tempo) {
            if (ttsBereit != 1) return false;
            tts.setSpeechRate(tempo);
            return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS;
        }
        @JavascriptInterface public void stopp() { if (ttsBereit == 1) tts.stop(); }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code != KAMERA || kameraFrage == null) return;
        PermissionRequest f = kameraFrage; kameraFrage = null;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) erlaube(f); else f.deny();
    }
    @Override protected void onActivityResult(int code, int ergebnis, Intent d) {
        if (code != BILD || bildAntwort == null) return;
        bildAntwort.onReceiveValue(ergebnis == RESULT_OK && d != null && d.getData() != null ? new Uri[]{d.getData()} : null);
        bildAntwort = null;
    }
    // Start/Stop statt Resume/Pause: die Kamera-Nachfrage soll die Seite nicht anhalten
    @Override protected void onStart() { super.onStart(); web.onResume(); }
    @Override protected void onStop() { if (ttsBereit == 1) tts.stop(); web.onPause(); super.onStop(); }
    @Override protected void onDestroy() { tts.shutdown(); WebView w = web; web = null; w.destroy(); super.onDestroy(); }
    @Override public void onBackPressed() {
        web.evaluateJavascript("(()=>{const d=document.querySelector('dialog[open]');if(d)d.close();return !!d})()", r -> { if (!"true".equals(r)) finish(); });
    }
}
