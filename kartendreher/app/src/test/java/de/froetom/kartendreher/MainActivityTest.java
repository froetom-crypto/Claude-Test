package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.SearchManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowSettings;

import java.io.FileOutputStream;
import java.time.Duration;

/** Startet die echte Oberfläche, aber ohne echte Webseite. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {
    private static <T extends View> T find(View v, Class<T> type, String text) {
        if (type.isInstance(v) && (text == null || ((TextView) v).getText().toString().contains(text))) return type.cast(v);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                T r = find(((ViewGroup) v).getChildAt(i), type, text);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static MainActivity open(String url) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        return Robolectric.buildActivity(MainActivity.class, i).setup().get();
    }

    @Test public void normalerStart() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "Karte scannen").isEnabled());
    }

    @Test public void karteAlsLinkWartetAufDenWebplayerUndBleibtVerdeckt() {
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        View root = a.getWindow().getDecorView();
        assertEquals(View.GONE, find(root, TextView.class, "Jolene").getVisibility());
        WebView web = find(root, WebView.class, null);
        String before = shadowOf(web).getLastEvaluatedJavascript();
        assertFalse(before != null && before.contains("Jolene"));
        shadowOf(web).getWebViewClient().onPageFinished(web, "https://play.qobuz.com/discover");
        assertTrue(shadowOf(web).getLastEvaluatedJavascript().endsWith("__kd.play(\"Dolly Parton\",\"Jolene\")"));
        find(root, TextView.class, "Auflösen").performClick();
        assertEquals(View.VISIBLE, find(root, TextView.class, "Jolene").getVisibility());
    }

    private static void installSpotify(Application app, boolean playable) throws Exception {
        ShadowPackageManager pm = shadowOf(app.getPackageManager());
        ComponentName c = new ComponentName("com.spotify.music", "com.spotify.music.Main");
        pm.addActivityIfNotPresent(c);
        if (playable) {
            IntentFilter f = new IntentFilter(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            pm.addIntentFilterForActivity(c, f);
        }
        app.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("service", "SPOTIFY").commit();
    }

    @Test public void spotifyStartetVerdecktUndKartendreherKommtZurueck() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        installSpotify(app, true);
        ShadowSettings.setCanDrawOverlays(true);
        Intent card = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500"));
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, card).setup();
        MainActivity a = c.get();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals("com.spotify.music", i.getPackage());
        assertEquals("The Clash Should I Stay or Should I Go", i.getStringExtra(SearchManager.QUERY));
        c.pause(); // Spotify liegt jetzt vorn
        shadowOf(a.getSystemService(AudioManager.class)).setIsMusicActive(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));
        assertEquals(MainActivity.class.getName(), shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        assertTrue("Vorhang bleibt, solange Spotify vorn ist", a.curtain != null);
        assertEquals(null, find(a.curtain, TextView.class, "Clash"));
        c.resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(null, a.curtain);
        View root = a.getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "Song läuft") != null);
        assertTrue(find(root, TextView.class, "Pause").isEnabled());
        assertEquals(View.GONE, find(root, TextView.class, "The Clash").getVisibility());
    }

    @Test public void scannenFuehrtErstDurchDieEinrichtung() throws Exception {
        installSpotify(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        TextView scan = find(a.getWindow().getDecorView(), TextView.class, "Karte scannen");
        scan.performClick();
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        Tapper.instance = Robolectric.setupService(Tapper.class);
        try {
            scan.performClick();
            assertEquals(ScanActivity.class.getName(), shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        } finally {
            Tapper.instance = null;
        }
    }

    @Test public void ersterStartFragtNachDemDienstUndNimmtSonstQobuz() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        installSpotify(app, true);
        app.getSharedPreferences("app", Context.MODE_PRIVATE).edit().clear().commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertEquals(2, shadowOf(ShadowAlertDialog.getLatestAlertDialog()).getItems().length);
        assertEquals(View.VISIBLE, find(root, TextView.class, "Qobuz öffnen").getVisibility());
        assertEquals(View.GONE, find(root, TextView.class, "Automatik einrichten").getVisibility());
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(1);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(find(root, TextView.class, "Spotify gewählt") != null);
    }

    @Test public void ohneVorhangWirdNichtsGeoeffnet() throws Exception {
        installSpotify(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(false);
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertEquals(null, shadowOf(a).getNextStartedActivity());
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w390dp-h800dp-xhdpi")
    public void ansichtZeichnen() throws Exception {
        installSpotify(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(true);
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        Bitmap b = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream("build/ansicht.png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test public void mitBedienungshilfeWirdInSpotifyGesucht() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        installSpotify(app, true);
        IntentFilter f = new IntentFilter(Intent.ACTION_VIEW);
        f.addCategory(Intent.CATEGORY_DEFAULT);
        f.addDataScheme("spotify");
        shadowOf(app.getPackageManager()).addIntentFilterForActivity(
                new ComponentName("com.spotify.music", "com.spotify.music.Main"), f);
        ShadowSettings.setCanDrawOverlays(true);
        Tapper.instance = Robolectric.setupService(Tapper.class);
        try {
            MainActivity a = open("https://www.hitstergame.com/de/00276");
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
            assertEquals("spotify:search:Dolly%20Parton%20Jolene", shadowOf(a).getNextStartedActivity().getDataString());
        } finally {
            Tapper.instance = null;
        }
    }

    @Test public void spotifyGewaehltOhneQobuzHinweise() throws Exception {
        installSpotify(RuntimeEnvironment.getApplication(), true);
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "Spotify gewählt") != null);
        assertEquals(View.GONE, find(root, TextView.class, "Qobuz öffnen").getVisibility());
        assertEquals(View.VISIBLE, find(root, TextView.class, "noch 2 Schritte").getVisibility());
    }

    @Test public void startetDerSongNichtKommtEineMeldung() throws Exception {
        installSpotify(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(true);
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        for (int n = 0; n < 60; n++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));
        }
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "nicht gestartet") != null);
        assertEquals(View.VISIBLE, find(a.getWindow().getDecorView(), TextView.class, "Diagnose kopieren").getVisibility());
    }

    @Test public void ohneAutomatikKommtErstEineWarnung() throws Exception {
        installSpotify(RuntimeEnvironment.getApplication(), false);
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "nicht von selbst") != null);
    }

    @Test public void unbekannteAusgabe() {
        View root = open("https://www.hitstergame.com/de/zzzz0099/00003").getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "nicht in der Liste") != null);
    }
}
