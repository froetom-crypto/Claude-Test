package de.memozaen;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import java.io.IOException;

/** Zeigt das mitgelieferte Spiel. Eine https-Adresse ist nötig, weil YouTube ohne Herkunft nichts abspielt. */
public class Spiel extends Activity {
    // von Google für App-eigene Dateien reservierter Name, es geht keine Anfrage dorthin
    private static final String HOST = "appassets.androidplatform.net";
    private WebView web;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String f = u.getLastPathSegment() == null ? "index.html" : u.getLastPathSegment();
                String typ = f.endsWith(".css") ? "text/css" : f.endsWith(".js") ? "text/javascript" : "text/html";
                try { return new WebResourceResponse(typ, "utf-8", getAssets().open(f)); }
                catch (IOException e) { return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null); }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame() || HOST.equals(r.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception e) { /* kein Browser */ }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://" + HOST + "/");
    }

    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

    /** Zurück führt aus dem Spiel ins Menü, vom Menü aus der App. */
    @Override public void onBackPressed() {
        if (String.valueOf(web.getUrl()).endsWith("schnitt.html")) { web.loadUrl("https://" + HOST + "/"); return; }
        web.evaluateJavascript("(()=>{const b=document.querySelector('[data-a=menue]');if(b)b.click();return !!b})()",
            r -> { if (!"true".equals(r)) finish(); });
    }
}
