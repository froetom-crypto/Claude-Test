package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.SearchManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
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
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.util.DataSource;

import java.io.FileOutputStream;
import org.json.JSONArray;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Startet die echte Oberfläche, aber ohne echte Webseite. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {
    @org.junit.Before public void ohneVorladen() {
        MainActivity.ahead = 0; // nur die Tests dazu laden vor
        Update.worker = Runnable::run;
        Update.http = url -> { throw new IOException("offline"); };
    }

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
        select("QOBUZ_WEB");
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        View root = a.getWindow().getDecorView();
        assertFalse(find(root, TextView.class, "Jolene").isShown());
        WebView web = find(root, WebView.class, null);
        String before = shadowOf(web).getLastEvaluatedJavascript();
        assertFalse(before != null && before.contains("Jolene"));
        shadowOf(web).getWebViewClient().onPageFinished(web, "https://play.qobuz.com/discover");
        assertTrue(shadowOf(web).getLastEvaluatedJavascript().endsWith("__kd.play(\"Dolly Parton\",\"Jolene\")"));
        find(root, TextView.class, "Auflösen").performClick();
        assertTrue(find(root, TextView.class, "Jolene").isShown());
        assertTrue(find(root, TextView.class, "1973").isShown());
    }

    private static void select(String service) {
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("service", service).commit();
    }

    /** Adresse der Hörprobe zu „Jolene“ (Karte de/276) aus der festen Zuordnung. */
    private static String jolene() {
        try {
            for (String line : Files.readAllLines(Paths.get("src/main/assets/lieder.json"))) {
                if (line.startsWith("[\"de\",276,")) return line.replaceAll(".*\"(https://[^\"]+)\".*", "$1");
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("Karte 276 fehlt");
    }

    @Test public void hoerprobeStartetVonSelbstUndBleibtVerdeckt() {
        fakeClips();
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertTrue(find(root, TextView.class, "Song läuft") != null);
        assertFalse(find(root, TextView.class, "Jolene").isShown());
        find(root, TextView.class, "Pause").performClick();
        assertTrue(find(root, TextView.class, "Raten!") != null);
        find(root, TextView.class, "Abspielen").performClick();
        assertTrue(find(root, TextView.class, "Song läuft") != null);
    }

    /** Apple ändert Adressen: Dann gilt die aktuelle zum selben Lied. */
    @Test public void veralteteAdresseWirdErneuert() {
        volume(5);
        List<String> asked = new ArrayList<>();
        Clip.worker = Runnable::run;
        Clip.http = url -> { asked.add(url); return "{\"results\":[{\"previewUrl\":\"https://a.test/neu\"}]}"; };
        ShadowMediaPlayer.addException(DataSource.toDataSource(jolene()), new IOException("404"));
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource("https://a.test/neu"), new ShadowMediaPlayer.MediaInfo(30000, 5));
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertTrue(asked.get(0).contains("/lookup?country=de&id="));
        assertTrue(find(root, TextView.class, "Song läuft") != null);
    }

    private static void volume(int v) {
        RuntimeEnvironment.getApplication().getSystemService(AudioManager.class).setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
    }

    @Test public void stummesHandyWirdErklaert() {
        fakeClips();
        volume(0);
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(find(root, TextView.class, "Medienlautstärke ist auf 0") != null);
    }

    private static void fakeClips() {
        volume(5);
        Clip.worker = Runnable::run;
        Clip.http = url -> { throw new IOException("offline"); };
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(jolene()), new ShadowMediaPlayer.MediaInfo(30000, 5));
    }

    @Test public void frueherGewaehltesSpotifyWirdZurHoerprobe() {
        select("SPOTIFY");
        fakeClips();
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(find(root, TextView.class, "Song läuft") != null);
    }

    /** Qobuz gewählt, aber die Seite kommt nie an: Das Lied muss trotzdem laufen. */
    @Test public void ohneQobuzLaeuftDieHoerprobe() {
        select("QOBUZ_WEB");
        fakeClips();
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        for (int n = 0; n < 24; n++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700));
            WebView w = find(root, WebView.class, null);
            if (shadowOf(w).getLastEvaluatedJavascriptCallback() != null) shadowOf(w).getLastEvaluatedJavascriptCallback().onReceiveValue("null");
        }
        assertTrue(find(root, TextView.class, "Hörprobe läuft") != null);
        assertFalse(find(root, TextView.class, "Jolene").isShown());
    }

    /** Nicht angemeldet: Scannen geht sofort, und die Hörprobe springt ein. */
    @Test public void ohneAnmeldungLaeuftDieHoerprobe() {
        select("QOBUZ_WEB");
        fakeClips();
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        WebView w = find(root, WebView.class, null);
        shadowOf(w).getLastEvaluatedJavascriptCallback().onReceiveValue("\"{\\\"state\\\":\\\"login\\\",\\\"playing\\\":false,\\\"login\\\":true}\"");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(find(root, TextView.class, "Hörprobe läuft") != null);
    }

    @Test public void ohneInternetKommtEineMeldung() {
        Clip.worker = Runnable::run;
        Clip.http = url -> { throw new IOException("offline"); };
        ShadowMediaPlayer.addException(DataSource.toDataSource(jolene()), new IOException("offline"));
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(find(root, TextView.class, "lädt gerade nicht") != null);
        ShadowMediaPlayer.resetStaticState();
        fakeClips();
        find(root, TextView.class, "Noch einmal versuchen").performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(find(root, TextView.class, "Song läuft") != null);
    }

    @Test public void googleAnmeldungFuehrtZumPasswort() {
        select("QOBUZ_WEB");
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        WebView web = find(a.getWindow().getDecorView(), WebView.class, null);
        assertFalse(shadowOf(web).getWebViewClient().shouldOverrideUrlLoading(web, request("https://www.qobuz.com/signin")));
        assertTrue(shadowOf(web).getWebViewClient().shouldOverrideUrlLoading(web, request("https://accounts.google.com/o/oauth2/auth")));
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("https://www.qobuz.com/signin/forget-password", shadowOf(a).getNextStartedActivity().getDataString());
    }

    private static WebResourceRequest request(String url) {
        return new WebResourceRequest() {
            @Override public Uri getUrl() { return Uri.parse(url); }
            @Override public boolean isForMainFrame() { return true; }
            @Override public boolean isRedirect() { return true; }
            @Override public boolean hasGesture() { return true; }
            @Override public String getMethod() { return "GET"; }
            @Override public Map<String, String> getRequestHeaders() { return new HashMap<>(); }
        };
    }

    private static void installDeezer(Application app, boolean playable) throws Exception {
        ShadowPackageManager pm = shadowOf(app.getPackageManager());
        ComponentName c = new ComponentName("deezer.android.app", "deezer.android.app.Main");
        pm.addActivityIfNotPresent(c);
        if (playable) {
            IntentFilter f = new IntentFilter(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            pm.addIntentFilterForActivity(c, f);
        }
        app.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("service", "DEEZER").commit();
    }

    @Test public void deezerStartetVerdecktUndKartendreherKommtZurueck() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        installDeezer(app, true);
        ShadowSettings.setCanDrawOverlays(true);
        Intent card = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500"));
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, card).setup();
        MainActivity a = c.get();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        Intent i = shadowOf(a).getNextStartedActivity();
        if (Intent.ACTION_VIEW.equals(i.getAction())) { // erst der direkte Link, dann der Suchbefehl
            assertTrue(i.getDataString().matches("deezer://www.deezer.com/track/\\d+\\?autoplay=true"));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11));
            i = shadowOf(a).getNextStartedActivity();
        }
        assertEquals("deezer.android.app", i.getPackage());
        assertEquals("The Clash Should I Stay or Should I Go", i.getStringExtra(SearchManager.QUERY));
        c.pause(); // Deezer liegt jetzt vorn
        shadowOf(a.getSystemService(AudioManager.class)).setIsMusicActive(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));
        assertEquals(MainActivity.class.getName(), shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        c.resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        View root = a.getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "Song läuft") != null);
        assertTrue(find(root, TextView.class, "Pause").isEnabled());
        assertFalse(find(root, TextView.class, "The Clash").isShown());
    }

    @Test public void scannenFragtErstNachDerErlaubnis() throws Exception {
        installDeezer(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(false);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        TextView scan = find(a.getWindow().getDecorView(), TextView.class, "Karte scannen");
        scan.performClick();
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        ShadowSettings.setCanDrawOverlays(true);
        scan.performClick();
        assertEquals(ScanActivity.class.getName(), shadowOf(a).getNextStartedActivity().getComponent().getClassName());
    }

    /** Play Protect blockiert Apps von außerhalb des Play Stores, die solche Rechte anmelden. */
    @Test public void keineRechteDiePlayProtectBlockiert() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        PackageInfo i = app.getPackageManager().getPackageInfo(app.getPackageName(),
                PackageManager.GET_SERVICES | PackageManager.GET_PERMISSIONS);
        if (i.services != null) for (ServiceInfo s : i.services) assertFalse(String.valueOf(s.permission).startsWith("android.permission.BIND_"));
        for (String p : i.requestedPermissions) assertFalse(p, p.contains("SMS"));
    }

    @Test public void ersterStartIstSofortSpielbereit() {
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertEquals(null, ShadowAlertDialog.getLatestAlertDialog());
        assertTrue(find(root, TextView.class, "zieh eine Zufallskarte") != null);
        assertEquals(View.GONE, find(root, TextView.class, "Qobuz öffnen").getVisibility());
        assertEquals(View.GONE, find(root, TextView.class, "Auflösen").getVisibility());
        assertEquals(View.GONE, find(root, TextView.class, "Pause").getVisibility());
    }

    @Test public void ohneVorhangWirdNichtsGeoeffnet() throws Exception {
        installDeezer(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(false);
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertEquals(null, shadowOf(a).getNextStartedActivity());
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w390dp-h800dp-xhdpi")
    public void ansichtZeichnen() throws Exception {
        fakeClips();
        View root = open("https://www.hitstergame.com/de/00276").getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        Bitmap b = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream("build/ansicht.png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test public void deezerGewaehltOhneQobuzHinweise() throws Exception {
        installDeezer(RuntimeEnvironment.getApplication(), true);
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "Deezer-App gewählt") != null);
        assertEquals(View.GONE, find(root, TextView.class, "Qobuz öffnen").getVisibility());
        assertEquals(View.VISIBLE, find(root, TextView.class, "Titel verdecken erlauben").getVisibility());
    }

    @Test public void startetDerSongNichtLaeuftDieHoerprobe() throws Exception {
        fakeClips();
        installDeezer(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(true);
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        for (int n = 0; n < 60; n++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));
        }
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "Hörprobe läuft") != null);
    }

    @Test public void appOhneAbspielbefehlWirdNichtAngeboten() throws Exception {
        installDeezer(RuntimeEnvironment.getApplication(), false);
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "Zufallskarte") != null);
    }

    @Test public void unbekannteAusgabe() {
        View root = open("https://www.hitstergame.com/de/zzzz0099/00003").getWindow().getDecorView();
        assertTrue(find(root, TextView.class, "nicht in der Liste") != null);
    }

    @Test public void anleitungHatKapitelMitBildernUndVideo() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        JSONArray chapters = HelpActivity.chapters(app);
        assertEquals(6, chapters.length());
        for (int i = 0; i < chapters.length(); i++) {
            HelpActivity a = Robolectric.buildActivity(HelpActivity.class,
                    new Intent(app, HelpActivity.class).putExtra(HelpActivity.CHAPTER, i)).setup().get();
            View root = a.getWindow().getDecorView();
            JSONArray steps = chapters.getJSONObject(i).getJSONArray("schritte");
            assertTrue(find(root, TextView.class, steps.length() + ". ") != null);
            find(root, TextView.class, "Als Video").performClick();
            Intent video = shadowOf(a).getNextStartedActivity();
            assertEquals(i, video.getIntExtra(HelpActivity.CHAPTER, -1));
            assertTrue(video.getBooleanExtra(HelpActivity.VIDEO, false));
            assertFalse(Robolectric.buildActivity(HelpActivity.class, video).setup().get().isFinishing());
        }
    }

    /** Jede Zeile der festen Zuordnung gehört zu einer Karte und hat eine Hörprobe. */
    @Test public void festeZuordnungIstVollstaendigGenug() throws Exception {
        JSONArray cards = new JSONArray(new String(Files.readAllBytes(Paths.get("src/main/assets/karten.json")), "UTF-8"));
        JSONArray songs = new JSONArray(new String(Files.readAllBytes(Paths.get("src/main/assets/lieder.json")), "UTF-8"));
        java.util.Set<String> known = new java.util.HashSet<>();
        for (int i = 0; i < cards.length(); i++) known.add(cards.getJSONArray(i).getString(0) + "/" + cards.getJSONArray(i).getInt(1));
        for (int i = 0; i < songs.length(); i++) {
            JSONArray s = songs.getJSONArray(i);
            assertTrue(s.toString(), known.remove(s.getString(0) + "/" + s.getInt(1)));
            assertTrue(s.toString(), s.getLong(2) > 0 && s.getString(3).startsWith("https://audio-ssl.itunes.apple.com/"));
        }
        assertTrue("Karten ohne Lied: " + known, known.size() <= 20);
    }

    @Test public void zufallskarteKommtAusSpielUndErweiterungOhneWiederholung() throws Exception {
        java.util.Set<String> songs = new java.util.HashSet<>();
        JSONArray all = new JSONArray(new String(Files.readAllBytes(Paths.get("src/main/assets/lieder.json")), "UTF-8"));
        for (int i = 0; i < all.length(); i++) songs.add(all.getJSONArray(i).getString(0) + "/" + all.getJSONArray(i).getInt(1));
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        Deck deck = new Deck(prefs);
        deck.choose("de-aaaa0039", java.util.Collections.singleton("de-aaaa0042"));
        assertEquals("Rock + Christmas", new Deck(prefs).label());
        java.util.Set<String> drawn = new java.util.HashSet<>();
        for (int i = 0; i < 308 + 153; i++) assertTrue(drawn.add(deck.draw(songs, k -> false)));
        for (String k : drawn) assertTrue(k, k.startsWith("de-aaaa0039/") || k.startsWith("de-aaaa0042/"));
        assertTrue(drawn.contains(deck.draw(songs, k -> false))); // alle dran gewesen: von vorn
        for (String game : Deck.GAMES.keySet()) {
            deck.choose(game, java.util.Collections.emptySet());
            assertTrue(deck.draw(songs, k -> false).startsWith(game + "/"));
        }
        deck.choose(Deck.ALL, java.util.Collections.emptySet());
        java.util.Set<String> editions = new java.util.HashSet<>();
        for (int i = 0; i < 2000; i++) editions.add(deck.draw(songs, k -> false).split("/")[0]);
        assertEquals(13, editions.size());
    }

    @Test public void zufallsknopfSpieltVerdecktUndAuswahlWirdGemerkt() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(30000, 5));
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        find(root, TextView.class, "Original").performClick();
        android.app.AlertDialog dialog = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View list = dialog.getWindow().getDecorView();
        find(list, TextView.class, "nur Erweiterungen").performClick();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertTrue("ohne Auswahl bleibt das Fenster offen", dialog.isShowing());
        find(list, TextView.class, "Christmas").performClick();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(dialog.isShowing());
        assertTrue(find(root, TextView.class, "Christmas") != null);
        find(root, android.widget.Button.class, "Zufallskarte").performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(find(root, TextView.class, "Song läuft") != null);
        find(root, TextView.class, "Auflösen").performClick();
        assertTrue(find(root, SongCard.class, null).open());
    }

    @Test public void fehlendeAppWirdAngebotenUndFuehrtZumPlayStore() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.widget.Spinner services = find(a.getWindow().getDecorView(), android.widget.Spinner.class, null);
        int apple = -1;
        for (int i = 0; i < services.getCount(); i++) if (services.getItemAtPosition(i).toString().contains("Apple-Music-App (nicht installiert)")) apple = i;
        services.setSelection(apple);
        shadowOf(Looper.getMainLooper()).idle();
        services.getOnItemSelectedListener().onItemSelected(services, null, apple, 0);
        assertEquals("Hörprobe bleibt gewählt", 0, services.getSelectedItemPosition());
        android.app.AlertDialog dialog = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(shadowOf(a).getNextStartedActivity().getDataString().endsWith("id=com.apple.android.music"));
    }

    private static void tap(View root, String button) {
        find(root, android.widget.Button.class, button).performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    }

    private static void touch(View v, int action, long wait) {
        long now = android.os.SystemClock.uptimeMillis();
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now, action, 5, 5, 0));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(wait));
    }

    @Test public void buzzerZaehltNurDenErstenSchlag() {
        android.app.Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.util.List<Integer> got = new java.util.ArrayList<>();
        Buzzer b = new Buzzer(a, java.util.Arrays.asList("Ben", "Cem", "Dana"), got::add);
        b.show();
        ViewGroup board = (ViewGroup) ((ViewGroup) ((ViewGroup) b.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0);
        View ben = ((ViewGroup) board.getChildAt(0)).getChildAt(0), dana = ((ViewGroup) board.getChildAt(1)).getChildAt(0);
        touch(ben, android.view.MotionEvent.ACTION_DOWN, 1000); // zu früh: Finger noch vom Knopf davor
        assertTrue(got.isEmpty() && b.isShowing());
        touch(dana, android.view.MotionEvent.ACTION_DOWN, 50);
        touch(ben, android.view.MotionEvent.ACTION_DOWN, 3000);
        assertEquals(java.util.Collections.singletonList(2), got);
        assertFalse(b.isShowing());

        Buzzer quiet = new Buzzer(a, java.util.Arrays.asList("Ben", "Cem"), got::add);
        quiet.show();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11));
        assertEquals("niemand gedrückt", java.util.Arrays.asList(2, -1), got);
    }

    @Test public void partieMitVetoUndFortsetzen() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(30000, 5));
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        tap(root, "Partie mit Punkten");
        android.app.AlertDialog dialog = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertTrue("ohne Namen geht es nicht los", dialog.isShowing());
        View names = dialog.getWindow().getDecorView();
        find(names, android.widget.EditText.class, "").setText("Anna");
        find(((ViewGroup) find(names, android.widget.EditText.class, "Anna").getParent().getParent()).getChildAt(1), android.widget.EditText.class, "").setText("Ben");
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertFalse(find(root, TextView.class, "Zufallskarte").isShown());
        assertTrue(find(root, TextView.class, "Anna ist dran") != null);
        tap(root, "Lied abspielen");
        assertTrue(find(root, TextView.class, "Song läuft") != null);
        assertFalse(find(root, SongCard.class, null).open());
        assertFalse("Auflösen erst nach dem Legen", find(root, TextView.class, "Auflösen").isShown());
        tap(root, "+");
        tap(root, "Fertig");
        tap(root, "buzzern"); // zehn Sekunden ohne Schlag sind noch nicht um
        View field = ((ViewGroup) ((ViewGroup) ((ViewGroup) org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0)).getChildAt(0);
        field = ((ViewGroup) field).getChildAt(0);
        assertEquals("Veto: Ben", field.getContentDescription());
        touch(field, android.view.MotionEvent.ACTION_DOWN, 2000);
        View where = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue("bezahlt wird erst mit der Stelle", find(root, TextView.class, "●1") == null);
        tap(where, "Nach");
        assertTrue(find(root, TextView.class, "●1") != null);

        // App neu gestartet: Die Partie geht an derselben Stelle weiter
        root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        PartyView party = find(root, PartyView.class, null);
        assertTrue(find(party, TextView.class, "Veto von Ben") != null);
        View hold = find(party, android.widget.Button.class, "Auflösen");
        touch(hold, android.view.MotionEvent.ACTION_DOWN, 300);
        touch(hold, android.view.MotionEvent.ACTION_UP, 2000);
        assertFalse("kurz angetippt löst nicht auf", find(root, SongCard.class, null).open());
        touch(hold, android.view.MotionEvent.ACTION_DOWN, 2000);
        assertTrue(find(root, SongCard.class, null).open());
        assertTrue("eine der beiden Stellen stimmt immer", find(party, TextView.class, "bekommt die Karte") != null);
        assertEquals(null, find(party, TextView.class, "niemand"));
        tap(party, "Weiter: Ben");
        assertTrue(find(party, TextView.class, "Ben ist dran") != null);
        assertFalse(find(root, SongCard.class, null).open());
    }

    /** Karte 500 in Deezer gestartet, Kartendreher wieder vorn. */
    private static MainActivity deezerRunning(Intent card) throws Exception {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(30000, 5));
        installDeezer(RuntimeEnvironment.getApplication(), true);
        ShadowSettings.setCanDrawOverlays(true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class, card).setup().get();
        if (card.getData() == null) {
            find(a.getWindow().getDecorView(), TextView.class, "Partie fortsetzen").performClick();
            ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        shadowOf(a.getSystemService(AudioManager.class)).setIsMusicActive(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        return a;
    }

    @Test public void standbildVerdecktJedeMusikApp() throws Exception {
        for (Service s : Service.values()) if (s.isApp()) standbild(s);
    }

    private static void standbild(Service s) throws Exception {
        volume(5);
        Application app = RuntimeEnvironment.getApplication();
        ComponentName main = new ComponentName(s.pkg, s.pkg + ".Main");
        shadowOf(app.getPackageManager()).addActivityIfNotPresent(main);
        for (String action : new String[] {MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH, Intent.ACTION_VIEW}) {
            IntentFilter f = new IntentFilter(action);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            if (action.equals(Intent.ACTION_VIEW)) f.addDataScheme("https");
            shadowOf(app.getPackageManager()).addIntentFilterForActivity(main, f);
        }
        app.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("service", s.name()).commit();
        shadowOf(app.getSystemService(AudioManager.class)).setIsMusicActive(false);
        while (shadowOf(app).getNextStartedActivity() != null) { } // Reste der vorigen App
        ShadowSettings.setCanDrawOverlays(true);
        org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class,
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500"))).setup();
        MainActivity a = c.get();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
        assertTrue(s + ": liegt schon davor, bevor die App aufgeht", a.mask != null);
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));
        assertEquals(s.pkg, shadowOf(a).getNextStartedActivity().getPackage());
        c.pause();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(a.mask != null);
        shadowOf(a.getSystemService(AudioManager.class)).setIsMusicActive(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        assertTrue("bis der Kartendreher zurück ist", a.mask != null);
        c.resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1100));
        assertEquals(null, a.mask);
        c.pause().stop().destroy();
    }

    @Test public void standbildBleibtNieHaengen() throws Exception {
        MainActivity a = deezerRunning(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500")));
        assertEquals(null, a.mask);
        org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class,
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500"))).setup();
        shadowOf(c.get().getSystemService(AudioManager.class)).setIsMusicActive(false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        c.pause(); // und Android holt den Kartendreher nie zurück
        shadowOf(c.get().getSystemService(AudioManager.class)).setIsMusicActive(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertEquals(null, c.get().mask);
    }

    @Test public void verstummtDieAppImHintergrundSpringtDieHoerprobeEin() throws Exception {
        MainActivity a = deezerRunning(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500")));
        shadowOf(a.getSystemService(AudioManager.class)).setIsMusicActive(false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "spielt im Hintergrund nicht weiter") != null);
    }

    @Test public void musikStopptMitDerSanduhr() throws Exception {
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1980, 1990));
        p.song("de-aaaa0054/500", 1982);
        p.place(1);
        p.confirm();
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        MainActivity a = deezerRunning(new Intent());
        View root = a.getWindow().getDecorView();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20));
        assertTrue("läuft noch", find(root, TextView.class, "Song läuft") != null);
        assertTrue(shadowOf(a.getSystemService(AudioManager.class)).getDispatchedMediaKeyEvents().isEmpty());
        View party = find(root, PartyView.class, null);
        tap(party, "Auflösen");
        tap(party, "Weiter: Ben");
        assertFalse("Karte wieder verdeckt", find(root, SongCard.class, null).open());
        assertTrue(find(root, TextView.class, "Song läuft") != null);
        assertTrue(find(root, android.widget.Button.class, "Pause").isShown());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(15));
        assertEquals("nach der Sanduhr ist Schluss, auch wenn längst aufgelöst ist", android.view.KeyEvent.KEYCODE_MEDIA_PAUSE,
                shadowOf(a.getSystemService(AudioManager.class)).getDispatchedMediaKeyEvents().get(0).getKeyCode());
        assertTrue("wer die Taste überhört, verliert den Ton", shadowOf(a.getSystemService(AudioManager.class)).getLastAudioFocusRequest() != null);
    }

    /** Läuft gut eine Sekunde vor Ablauf noch, ist kurz danach angehalten. */
    private static void stopsAfter(MainActivity a, int seconds, int gone) {
        AudioManager audio = a.getSystemService(AudioManager.class);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds - gone - 2));
        assertTrue(seconds + " s: zu früh gestoppt", shadowOf(audio).getDispatchedMediaKeyEvents().isEmpty());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));
        assertFalse(seconds + " s: läuft weiter", shadowOf(audio).getDispatchedMediaKeyEvents().isEmpty());
        assertEquals(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE, shadowOf(audio).getDispatchedMediaKeyEvents().get(0).getKeyCode());
    }

    private static MainActivity songWith(int seconds) throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putInt("glass", seconds).commit();
        return deezerRunning(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500")));
    }

    @Test public void musikStopptNach30Sekunden() throws Exception { stopsAfter(songWith(30), 30, 2); }
    @Test public void musikStopptNach60Sekunden() throws Exception { stopsAfter(songWith(60), 60, 2); }
    @Test public void musikStopptNach90Sekunden() throws Exception { stopsAfter(songWith(90), 90, 2); }

    private static void chooseTime(MainActivity a, int index) {
        find(a.getWindow().getDecorView(), HourGlass.class, null).performClick();
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        shadowOf(d.getListView()).performItemClick(index);
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void zeitMittenImLiedGeaendert() throws Exception {
        MainActivity a = songWith(30);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        chooseTime(a, 1);
        stopsAfter(a, 60, 12); // die schon gelaufene Zeit zählt mit
    }

    @Test public void zeitNachDemAufloesenGeaendert() throws Exception {
        MainActivity a = songWith(30);
        tap(a.getWindow().getDecorView(), "Auflösen");
        chooseTime(a, 1);
        stopsAfter(a, 60, 2);
    }

    @Test public void spotifyWirdErklaertUndDerDienstBleibt() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.widget.Spinner services = find(a.getWindow().getDecorView(), android.widget.Spinner.class, null);
        int last = services.getCount() - 1;
        assertTrue(services.getItemAtPosition(last).toString().contains("Spotify"));
        services.setSelection(last);
        services.getOnItemSelectedListener().onItemSelected(services, null, last, 0);
        View dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(find(dialog, TextView.class, "Musikquiz") != null);
        assertEquals(0, services.getSelectedItemPosition());
    }

    @Test public void liederLassenSichInDerPartieWechseln() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(30000, 5));
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1980, 1990));
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        View party = find(root, PartyView.class, null);
        tap(party, "Lieder:");
        android.app.AlertDialog dialog = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        find(dialog.getWindow().getDecorView(), android.widget.RadioButton.class, "Rock").performClick();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertTrue(find(party, TextView.class, "Lieder: Rock") != null);
        tap(party, "Lied abspielen");
        String saved = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).getString("party", "");
        assertTrue("Karte aus Rock: " + saved, Party.load(saved).card.startsWith("de-aaaa0039/"));
        assertEquals("Spielstand bleibt", 2, Party.load(saved).players.size());
    }

    @Test public void fortsetzenSpieltNichtImmerDasselbeLied() {
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1980, 1990));
        p.song("de/276", 1973);
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(find(root, TextView.class, "Anna ist dran") != null);
        assertEquals("kein Lied von selbst", null, find(root, TextView.class, "Song"));
    }

    @Test public void ausDenLetztenAppsStartetKeineAlteKarte() {
        Intent old = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/aaaa0054/00500"))
                .addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY);
        View root = Robolectric.buildActivity(MainActivity.class, old).setup().get().getWindow().getDecorView();
        assertEquals(null, find(root, TextView.class, "Song"));
    }

    @Test public void nachNeustartKommtNichtsDoppelt() {
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        java.util.Set<String> all = new java.util.HashSet<>(), seen = new java.util.HashSet<>();
        for (int i = 0; i < 50; i++) all.add("de/" + i);
        for (int i = 0; i < 50; i++) assertTrue("doppelt", seen.add(new Deck(prefs).draw(all, k -> false)));
    }

    @Test public void zufallsliederStehenBereitUndStartenSofort() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(30000, 1000)); // jedes Lied lädt eine Sekunde
        java.util.List<org.robolectric.shadows.ShadowMediaPlayer> made = new java.util.ArrayList<>();
        ShadowMediaPlayer.setCreateListener((p, shadow) -> made.add(shadow));
        MainActivity.ahead = 4;
        try {
            View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
            assertEquals("eins nach dem anderen", 1, made.size());
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
            assertEquals(4, made.size());
            for (int i = 1; i <= 3; i++) {
                find(root, android.widget.Button.class, "Zufallskarte").performClick();
                assertTrue("ohne Laden", find(root, TextView.class, "Song läuft") != null);
                long playing = made.stream().filter(p -> p.getState() == ShadowMediaPlayer.State.STARTED).count();
                assertEquals("nur ein Lied ist zu hören", 1, playing);
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
                assertEquals("wieder vier in Reserve", 4 + i, made.size());
            }
        } finally {
            ShadowMediaPlayer.setCreateListener(null);
        }
    }

    @Test public void inFremdenAppsWirdNichtsVorgeladen() throws Exception {
        java.util.List<Object> made = new java.util.ArrayList<>();
        ShadowMediaPlayer.setCreateListener((p, shadow) -> made.add(shadow));
        MainActivity.ahead = 4;
        installDeezer(RuntimeEnvironment.getApplication(), true);
        Robolectric.buildActivity(MainActivity.class).setup();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        ShadowMediaPlayer.setCreateListener(null);
        assertTrue(made.isEmpty());
    }

    private static String version(int code) {
        return "{\"code\":" + code + ",\"name\":\"Kartendreher " + code + "\",\"notes\":\"Neues\"}";
    }

    @Test public void updateNimmtDieNeuesteVersion() {
        Update.http = url -> {
            if (url.contains("/main/")) throw new IOException("HTTP 404");
            return version(22);
        };
        assertTrue(Update.newest(19).url.endsWith("mgwwvg/kartendreher/download/kartendreher-22.apk"));
        assertEquals(null, Update.newest(22));
        Update.http = url -> version(url.contains("/main/") ? 23 : 22);
        assertEquals(23, Update.newest(19).code);
        Update.http = url -> "kaputt";
        assertEquals(null, Update.newest(1));
    }

    @Test public void updateWirdBeimStartAngeboten() {
        Update.http = url -> version(999999);
        Robolectric.buildActivity(MainActivity.class).setup();
        shadowOf(Looper.getMainLooper()).idle();
        View dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(find(dialog, TextView.class, "ist da") != null);
        find(dialog, TextView.class, "Jetzt aktualisieren").performClick();
        shadowOf(Looper.getMainLooper()).idle();
        View allow = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue("erst die Erlaubnis", find(allow, TextView.class, "den Schalter für den Kartendreher") != null);
    }

    @Test public void updateErscheintAuchBeimZurueckkommen() {
        Update.http = url -> version(1);
        org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        shadowOf(Looper.getMainLooper()).idle();
        View root = c.get().getWindow().getDecorView();
        assertEquals(null, find(root, android.widget.Button.class, "Update laden"));
        Update.http = url -> version(999999);
        c.pause().stop();
        wait(120);
        c.start().resume();
        assertTrue(find(topDialog(), TextView.class, "ist da") != null);
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss(); // „Später“
        assertTrue("der Knopf bleibt", find(root, android.widget.Button.class, "Update laden: 999999") != null);
        org.robolectric.shadows.ShadowDialog.reset();
        c.pause().stop();
        wait(120);
        c.start().resume();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("nicht ständig fragen", null, org.robolectric.shadows.ShadowDialog.getLatestDialog());
        tap(root, "Update laden");
        assertTrue(find(topDialog(), TextView.class, "ist da") != null);
    }

    @Test public void updateErscheintOhneNeustartUndInDerPartie() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(30000, 5));
        Update.http = url -> version(1);
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1980, 1990));
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        tap(root, "Lied abspielen");
        org.robolectric.shadows.ShadowDialog.reset();
        Update.http = url -> version(999999);
        wait(330); // die App bleibt einfach offen
        assertEquals("nicht mitten im Lied", null, org.robolectric.shadows.ShadowDialog.getLatestDialog());
        View party = find(root, PartyView.class, null);
        tap(root, "+");
        tap(party, "Fertig");
        tap(topDialog(), "Kein Veto");
        wait(1);
        assertFalse(find(root, android.widget.Button.class, "Update laden").isShown());
        tap(party, "Auflösen");
        tap(party, "Weiter: Ben");
        c.windowFocusChanged(true);
        wait(2);
        assertTrue(find(topDialog(), TextView.class, "ist da") != null);
        assertTrue(find(root, android.widget.Button.class, "Update laden: 999999").isShown());
    }

    @Test public void updateKommtSofortVomNeuestenStand() {
        String sha = "3deefd8fb702cea81741552a4a19c2065178a2e1";
        Update.http = url -> {
            if (url.contains("api.github.com")) return "{\"object\":{\"sha\":\"" + sha + "\"}}";
            if (url.contains("/main/")) throw new IOException("HTTP 404");
            return version(url.contains(sha) ? 23 : 22); // der Zweig zeigt noch den alten Stand
        };
        Update u = Update.newest(22);
        assertEquals("https://raw.githubusercontent.com/froetom-crypto/Claude-Test/" + sha + "/kartendreher/download/kartendreher-23.apk", u.url);
    }

    @Test public void updateSucheAntwortetImmer() {
        for (boolean online : new boolean[] {false, true}) {
            Update.http = url -> {
                if (!online) throw new IOException("offline");
                return version(1);
            };
            View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
            tap(root, "Anleitung");
            topDialog();
            ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(DialogInterface.BUTTON_POSITIVE).performClick();
            assertTrue(find(topDialog(), TextView.class, online ? "Alles aktuell" : "Keine Verbindung") != null);
        }
    }

    @Test public void updateKommtNachDerErlaubnisWieder() {
        Update.http = url -> version(999999);
        org.robolectric.shadows.ShadowDialog.reset();
        Robolectric.buildActivity(MainActivity.class).setup(new android.os.Bundle()); // Android hatte die App beendet
        shadowOf(Looper.getMainLooper()).idle();
        View dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(find(dialog, TextView.class, "ist da") != null);
    }

    @Test public void abgebrochenesUpdateBleibtNichtStumm() {
        String text = Update.reason(android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_VERIFICATION_FAILURE");
        assertTrue(text.contains("Play Protect") && text.contains("VERIFICATION_FAILURE"));
        new Update.Result().onReceive(RuntimeEnvironment.getApplication(), new Intent()
                .putExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED));
        assertTrue(org.robolectric.shadows.ShadowToast.getTextOfLatestToast().contains("abgebrochen"));
    }

    private static void installYouTubeMusic() throws Exception {
        ShadowPackageManager pm = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ComponentName c = new ComponentName("com.google.android.apps.youtube.music", "yt.Main");
        pm.addActivityIfNotPresent(c);
        IntentFilter f = new IntentFilter(Intent.ACTION_VIEW);
        f.addCategory(Intent.CATEGORY_DEFAULT);
        f.addDataScheme("https");
        f.addDataAuthority("music.youtube.com", null);
        pm.addIntentFilterForActivity(c, f);
        ShadowSettings.setCanDrawOverlays(true);
    }

    @Test public void youTubeMusicBekommtDenDirektenLink() throws Exception {
        fakeClips();
        installYouTubeMusic();
        select("YTMUSIC");
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals("https://music.youtube.com/watch?v=Ixrje2rXLMA", i.getDataString());
        assertEquals("com.google.android.apps.youtube.music", i.getPackage());
        shadowOf(a.getSystemService(AudioManager.class)).setIsMusicActive(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "♪ Song läuft") != null);
    }

    /** Karte de-aaaa0019/124 (One Way Or Another): Die Quelle verlinkt ein anderes Lied. */
    @Test public void falscherLinkWirdNieGeoeffnet() throws Exception {
        volume(5);
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(30000, 5));
        installYouTubeMusic();
        select("YTMUSIC");
        MainActivity a = open("https://www.hitstergame.com/de/aaaa0019/00124");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "fehlt der Link") != null);
    }

    @Test public void bleibtDeezerStummUebernimmtYouTubeMusic() throws Exception {
        fakeClips();
        installDeezer(RuntimeEnvironment.getApplication(), true);
        installYouTubeMusic();
        MainActivity a = open("https://www.hitstergame.com/de/00276");
        Intent last = null;
        for (int n = 0; n < 80 && (last == null || !"com.google.android.apps.youtube.music".equals(last.getPackage())); n++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));
            Intent i = shadowOf(a).getNextStartedActivity();
            if (i != null) last = i;
        }
        assertEquals("com.google.android.apps.youtube.music", last.getPackage());
        shadowOf(a.getSystemService(AudioManager.class)).setIsMusicActive(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertTrue(find(a.getWindow().getDecorView(), TextView.class, "♪ Song läuft") != null);
    }

    @Test public void neueVersionMeldetSichGenauEinmal() {
        Robolectric.buildActivity(MainActivity.class).setup();
        assertTrue(org.robolectric.shadows.ShadowToast.getTextOfLatestToast().contains("ist installiert"));
        org.robolectric.shadows.ShadowToast.reset();
        Robolectric.buildActivity(MainActivity.class).setup();
        assertEquals(0, org.robolectric.shadows.ShadowToast.shownToastCount());
    }

    private static View topDialog() {
        shadowOf(Looper.getMainLooper()).idle();
        return org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
    }

    @Test public void nachDemUpdateErinnertDieAppAnDieSperre() {
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        prefs.edit().putInt("version", 1).commit();
        Robolectric.buildActivity(MainActivity.class).setup();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("ohne Samsungs Sperre keine Frage", null, org.robolectric.shadows.ShadowDialog.getLatestDialog());

        android.content.pm.PackageInfo lock = new android.content.pm.PackageInfo();
        lock.packageName = "com.samsung.android.rampart";
        lock.applicationInfo = new android.content.pm.ApplicationInfo();
        lock.applicationInfo.packageName = lock.packageName;
        android.content.pm.ActivityInfo page = new android.content.pm.ActivityInfo();
        page.packageName = lock.packageName;
        page.name = "com.samsung.android.rampart.ui.MainActivity";
        page.exported = page.enabled = true;
        page.applicationInfo = lock.applicationInfo;
        lock.activities = new android.content.pm.ActivityInfo[] {page};
        shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).installPackage(lock);
        prefs.edit().putInt("version", 1).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(find(topDialog(), TextView.class, "Sperre wieder an?") != null);
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(page.name, shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        assertTrue("wartet beim Zurückkommen", find(topDialog(), TextView.class, "Sperre wieder an?") != null);
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        org.robolectric.shadows.ShadowDialog.reset();
        Robolectric.buildActivity(MainActivity.class).setup();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("danach ist Ruhe", null, org.robolectric.shadows.ShadowDialog.getLatestDialog());
    }

    @Test public void samsungSperreWirdErklaertUndFuehrtZurEinstellung() {
        org.robolectric.shadows.ShadowBuild.setManufacturer("samsung");
        Update.http = url -> version(999999);
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putLong("updating", 1).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(find(topDialog(), TextView.class, "kam das Update nicht an") != null);
        find(topDialog(), TextView.class, "Woran liegt das?").performClick();
        assertTrue(find(topDialog(), TextView.class, "Samsung blockiert") != null);
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(android.provider.Settings.ACTION_SECURITY_SETTINGS, shadowOf(a).getNextStartedActivity().getAction());
        assertTrue("wartet beim Zurückkommen", find(topDialog(), TextView.class, "ist da") != null);
    }

    /** Samsung schreibt den Titel des laufenden Lieds in die Statusleiste. */
    @Test public void statusleisteVerraetDenTitelNicht() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        int full = android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN;
        assertEquals(full, a.getWindow().getAttributes().flags & full);
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(a).setMessage("x").show();
        assertEquals(full, d.getWindow().getAttributes().flags & full);
    }

    @Test public void beendeterBrowserReisstDieAppNichtMit() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.webkit.WebView old = find(a.getWindow().getDecorView(), android.webkit.WebView.class, null);
        assertTrue(shadowOf(old).getWebViewClient().onRenderProcessGone(old, null));
        android.webkit.WebView fresh = find(a.getWindow().getDecorView(), android.webkit.WebView.class, null);
        assertTrue(fresh != null && fresh != old);
        assertFalse(a.isFinishing());
    }

    private static void wait(int seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(seconds));
    }

    @Test public void sanduhrLaeuftEinmalMitDemLiedUndHaeltBeimAufloesen() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        MainActivity a = open("https://www.hitstergame.com/de/aaaa0039/00210");
        View root = a.getWindow().getDecorView();
        wait(2);
        assertTrue("läuft mit der Musik", a.glass.running());
        find(root, TextView.class, "Pause").performClick();
        wait(20);
        assertTrue("Pause hält die Zeit nicht an", a.glass.running());
        wait(12);
        assertTrue(a.glass.over());
        find(root, TextView.class, "Abspielen").performClick();
        wait(2);
        assertTrue("Wiederholen startet nicht neu", a.glass.over());
        find(root, TextView.class, "Zufallskarte").performClick();
        wait(2);
        assertTrue("neues Lied, neue Zeit", a.glass.running());
        find(root, TextView.class, "Auflösen").performClick();
        assertFalse(a.glass.running() || a.glass.over());
    }

    @Test public void sanduhrLaesstSichAusschaltenUndMerktEsSich() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(30, a.glass.seconds());
        a.glass.performClick();
        android.widget.ListView list = ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getListView();
        shadowOf(list).performItemClick(HourGlass.CHOICES.length - 1);
        assertEquals(0, a.glass.seconds());
        MainActivity b = open("https://www.hitstergame.com/de/aaaa0039/00210");
        wait(2);
        assertEquals(0, b.glass.seconds());
        assertFalse(b.glass.running());
    }

    @Test public void coverZeigtNachDemAufloesenDasOriginal() {
        volume(5);
        Clip.worker = Runnable::run;
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        View root = open("https://www.hitstergame.com/de/00235").getWindow().getDecorView(); // Knock On Wood, 1979
        wait(2);
        assertFalse("verrät vorher nichts", find(root, TextView.class, "Original: 1966").isShown());
        find(root, TextView.class, "Auflösen").performClick();
        TextView other = find(root, TextView.class, "Original: 1966");
        assertTrue(other.isShown());
        other.performClick();
        assertTrue(find(root, TextView.class, "Eddie Floyd").isShown());
        assertTrue(find(root, TextView.class, "1966").isShown());
        find(root, TextView.class, "Zurück zur Karte").performClick();
        assertTrue(find(root, TextView.class, "Amii Stewart").isShown());
        other.performClick();
        find(root, TextView.class, "Verdecken").performClick();
        find(root, TextView.class, "Auflösen").performClick();
        assertTrue("wieder zuerst die Karte", find(root, TextView.class, "Amii Stewart").isShown());

        root = open("https://www.hitstergame.com/de/aaaa0039/00210").getWindow().getDecorView(); // kein Cover
        wait(2);
        find(root, TextView.class, "Auflösen").performClick();
        assertEquals(null, find(root, TextView.class, "Original:"));
    }

    @Test public void vetozeitLaesstSichAbbrechen() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        List<Integer> got = new ArrayList<>();
        Buzzer b = new Buzzer(a, java.util.Arrays.asList("Ben", "Cem"), got::add);
        b.show();
        TextView skip = find(b.getWindow().getDecorView(), TextView.class, "Kein Veto");
        skip.performClick();
        assertTrue("nicht mit dem Tipp davor", b.isShowing());
        wait(1);
        skip.performClick();
        assertFalse(b.isShowing());
        wait(12);
        assertEquals(java.util.Collections.singletonList(-1), got);
    }

    @Test public void siegerehrungKommtMitTreppchenUndImmerAnders() {
        Party p = Party.start(java.util.Arrays.asList("Anna", "Cem", "Dana", "Ben"), java.util.Arrays.asList(1950, 1970, 1971, 1990));
        for (int i = 0; i < 8; i++) p.players.get(3).add(1991 + i);
        p.players.get(1).add(2000);
        p.players.get(2).add(2001);
        p.turn = 3; // am Ende der Runde
        p.players.get(3).coins = 3;
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        View view = find(root, PartyView.class, null);
        tap(view, "Karte kaufen"); // zehnte Karte
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        int last = -1;
        for (int i = 0; i < 40; i++) {
            Ceremony c = (Ceremony) org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(c.isShowing());
            assertTrue("nie zweimal dieselbe", c.show != last);
            seen.add(last = c.show);
            View stage = ((ViewGroup) ((ViewGroup) c.getWindow().getDecorView().findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0);
            String said = stage.getContentDescription().toString();
            for (String n : new String[] {" Anna ", " Ben ", " Cem ", " Dana "}) assertTrue(said, said.contains(n)); // zu jeder Person ein Spruch
            assertTrue(said, said.startsWith("Siegerehrung. Platz 1: Ben, 10 Karten. Platz 2: Cem, 2 Karten. Platz 2: Dana, 2 Karten. Platz 4: Anna, 1 Karte."));
            tap(c.getWindow().getDecorView(), "✕");
            assertFalse(c.isShowing());
            tap(view, "noch einmal");
        }
        assertEquals(Ceremony.SHOWS, seen.size());
        tap(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Neue Partie");
        assertFalse(view.isShown());
    }

    @Test public void nachDerSiegerehrungGehtEsWeiter() {
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1950, 1990));
        for (int i = 0; i < 9; i++) p.players.get(1).add(1991 + i);
        p.turn = 1;
        p.phase = Party.Phase.RESULT;
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        View view = find(root, PartyView.class, null);
        tap(view, "Zur Siegerehrung");
        tap(topDialog(), "Weiterspielen");
        assertTrue(find(view, TextView.class, "Anna ist dran") != null);
        assertTrue(find(view, TextView.class, "10/15 Karten") != null);
    }

    @Test public void inDerPartieLaesstSichEineKarteScannen() throws Exception {
        fakeClips();
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1950, 1990));
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        View view = find(root, PartyView.class, null);
        tap(view, "Karte scannen");
        assertEquals(ScanActivity.class.getName(), shadowOf(c.get()).getNextStartedActivity().getComponent().getClassName());
        c.newIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hitstergame.com/de/00276")));
        wait(1);
        assertTrue(view.isShown());
        assertTrue(find(view, TextView.class, "Wo gehört das Lied hin") != null);
        assertTrue(find(view, TextView.class, "Andere Karte scannen (1 Münze)") != null);
        Party saved = Party.load(RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).getString("party", ""));
        assertEquals("de/276", saved.card);
        assertEquals(Party.START_COINS, saved.players.get(0).coins);
        assertFalse("nichts verraten", find(root, SongCard.class, null).open());
    }

    @Test public void musikrichtungenGeltenFuerAlleAusgaben() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.json.JSONObject genres = new org.json.JSONObject(read("genres.json"));
        java.util.Set<String> all = new java.util.HashSet<>();
        for (JSONArray s : songsOf("lieder.json")) all.add(s.getString(0) + "/" + s.getInt(1));
        Deck deck = new Deck(a.getSharedPreferences("app", Context.MODE_PRIVATE));
        for (String k : all) deck.genres.put(k, genres.getString(k)); // jede Karte mit Lied hat eine Richtung
        for (String g : Genre.NAMES.keySet()) assertTrue(g, deck.count(all, Filter.ALL.with(g)) >= 40);
        Filter two = Filter.of(Filter.ALL.with("MV").toString());
        assertEquals("Hard Rock & Metal +1", two.brief());
        assertEquals("Hard Rock & Metal, Schlager", Genre.all("MV"));
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            String key = deck.draw(all, k -> false, person(two));
            assertTrue(key, Genre.match(deck.genres.get(key), "MV"));
            seen.add(key.split("/")[0]);
        }
        assertTrue("" + seen, seen.size() > 3);
        assertEquals(Filter.ALL, two.with(""));
        assertEquals(67, deck.count(all, Filter.ALL.with(Genre.CARNIVAL)));
        deck.choose(Deck.CARNIVAL, java.util.Collections.emptySet());
        assertEquals("Kölner Karneval", deck.label());
        assertEquals(67, deck.count(all, Filter.ALL));
    }

    @Test public void aufloesungZeigtRichtigFalschOderVeto() {
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        for (int[] c : new int[][] {{1, 0, SongCard.RIGHT}, {0, 0, SongCard.WRONG}, {0, 1, SongCard.VETO}}) { // [gelegt, Veto?, Urteil]
            Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1950, 1990));
            p.song("de-aaaa0039/210", 1960);
            p.place(c[0]);
            p.confirm();
            if (c[1] == 1) assertTrue(p.veto(1, 1));
            RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
            View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
            tap(root, "Partie fortsetzen");
            ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            wait(1);
            SongCard card = find(root, SongCard.class, null);
            assertEquals("vorher nichts verraten", SongCard.NONE, card.verdict());
            find(root, TextView.class, "gedrückt halten").performClick();
            assertEquals(c[2], card.verdict());
            tap(root, "Weiter");
            assertEquals(SongCard.NONE, card.verdict());
        }
    }

    @Test public void pinnwandIstFuerAlleDieselbe() throws Exception {
        List<String[]> wall = new ArrayList<>(); // [Gerät, Idee, Name], ein nachgebauter Speicher
        boolean[] offline = {false};
        Ideas.worker = Runnable::run;
        Ideas.http = (method, url, device, body) -> {
            if (offline[0]) throw new IOException("offline");
            try {
                if (method.equals("POST")) {
                    org.json.JSONObject o = new org.json.JSONObject(body);
                    if (o.getString("text").equals("zu viel")) throw new Ideas.Refused(429);
                    wall.add(new String[] {device, o.getString("text"), o.getString("name")});
                }
                if (method.equals("DELETE")) wall.remove(Integer.parseInt(url.substring(url.indexOf("id=") + 3)));
                org.json.JSONArray all = new org.json.JSONArray();
                for (int i = 0; i < wall.size(); i++) all.put(new org.json.JSONObject().put("id", "" + i).put("text", wall.get(i)[1]).put("name", wall.get(i)[2]).put("mine", wall.get(i)[0].equals(device)));
                return new org.json.JSONObject().put("ideas", all).toString();
            } catch (org.json.JSONException e) {
                throw new IOException(e);
            }
        };
        wall.add(new String[] {"anderes Handy", "Mehr Wacken", "Ben"});
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("ideas", "[[\"Alter Zettel\",\"Anna\"]]").commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Ideen");
        wait(1);
        View box = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        TextView foreign = find(box, TextView.class, "Mehr Wacken\n– Ben");
        assertFalse("fremde Zettel bleiben hängen", foreign.hasOnClickListeners());
        assertEquals("alte Zettel gehen nicht ungefragt raus", 1, wall.size());
        tap(box, "1 alten Zettel");
        wait(1);
        assertEquals("Alter Zettel", wall.get(1)[1]);
        assertFalse(find(box, TextView.class, "0 alte Zettel").isShown());

        android.widget.EditText idea = find(box, android.widget.EditText.class, "");
        tap(box, "Anpinnen"); // leer
        assertEquals(2, wall.size());
        idea.setText("  Teams\ngegeneinander ");
        tap(box, "Anpinnen");
        wait(1);
        assertEquals("Teams gegeneinander", wall.get(2)[1]);
        assertEquals("", idea.getText().toString());
        idea.setText("zu viel");
        tap(box, "Anpinnen");
        wait(1);
        assertTrue(find(box, TextView.class, "sehr viele Zettel") != null);
        assertEquals("Idee geht nicht verloren", "zu viel", idea.getText().toString());

        offline[0] = true;
        tap(box, "Neu laden");
        wait(1);
        assertTrue(find(box, TextView.class, "Hast du Internet") != null);
        offline[0] = false;
        find(box, TextView.class, "Teams gegeneinander").performClick();
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        assertEquals(2, wall.size());
        assertEquals(null, find(box, TextView.class, "Teams gegeneinander"));
    }

    @Test public void laufendePartieLaesstSichLoeschen() {
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        for (boolean inside : new boolean[] {true, false}) { // mitten im Lied oder vom Start aus
            Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1980, 1990));
            p.song("de-aaaa0039/210", 1960);
            p.place(0);
            p.confirm();
            p.reveal();
            prefs.edit().putString("party", p.save()).commit();
            View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
            tap(root, "Partie fortsetzen");
            android.app.AlertDialog running = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
            running.getButton(inside ? android.app.AlertDialog.BUTTON_POSITIVE : android.app.AlertDialog.BUTTON_NEUTRAL).performClick();
            wait(1);
            PartyView view = find(root, PartyView.class, null);
            if (inside) {
                tap(view, "Partie löschen");
                ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
                wait(1);
                assertTrue("behalten heißt behalten", view.isShown() && prefs.contains("party"));
                tap(view, "Partie löschen");
            }
            ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            wait(1);
            assertFalse(prefs.contains("party"));
            assertFalse(view.isShown());
            assertFalse("Karte wieder verdeckt", find(root, SongCard.class, null).open());
            assertTrue(find(root, TextView.class, "Partie mit Punkten").isShown());
            assertTrue(find(Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView(), TextView.class, "Partie mit Punkten") != null);
        }
    }

    private static int[] place(View v) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        return new int[] {at[0], at[1], at[0] + v.getWidth(), at[1] + v.getHeight()};
    }

    @Test @Config(sdk = 34, qualifiers = "w390dp-h800dp-port-xhdpi") public void drehenLaesstPartieUndLiedWeiterlaufen() {
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1980, 1990));
        p.song("de-aaaa0039/210", 1960);
        p.place(0);
        p.confirm();
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        View root = a.getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        View card = find(root, SongCard.class, null), party = find(root, PartyView.class, null);
        assertTrue("hochkant: Karte über der Bedienung", place(card)[3] <= place(party)[1]);

        RuntimeEnvironment.setQualifiers("w800dp-h390dp-land-xhdpi");
        c.configurationChange(RuntimeEnvironment.getApplication().getResources().getConfiguration());
        wait(1);
        assertTrue("dieselbe App läuft weiter", c.get() == a && !a.isFinishing() && !a.isDestroyed());
        assertTrue(party.isShown());
        assertTrue(find(party, TextView.class, "Auflösen") != null);
        View game = find(root, GameLayout.class, null);
        game.measure(View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY));
        game.layout(0, 0, 1600, 780);
        assertTrue("quer: Karte links neben der Bedienung", place(card)[2] <= place(party)[0]);
        assertTrue("Karte bleibt groß genug: " + card.getHeight(), card.getHeight() > 270);
    }

    @Test @Config(sdk = 34, qualifiers = "w800dp-h1280dp-port-mdpi") public void aufTabletsWirdAllesGroesser() {
        assertEquals(1, Screen.scale(411), 0);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(1.6f, a.getResources().getDisplayMetrics().density, 0.01f);
    }

    @Test @Config(sdk = 34, qualifiers = "w390dp-h800dp-port-xhdpi") public void waehrendDesBuzzernsDrehtSichNichts() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        int before = a.getRequestedOrientation();
        Buzzer b = new Buzzer(a, java.util.Arrays.asList("Ben", "Cem"), i -> { });
        b.show();
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED, a.getRequestedOrientation());
        wait(12);
        assertFalse(b.isShowing());
        assertEquals(before, a.getRequestedOrientation());
    }

    @Test @Config(sdk = 34, qualifiers = "w800dp-h390dp-land-mdpi") public void anleitungPasstNachDemDrehen() {
        HelpActivity a = Robolectric.buildActivity(HelpActivity.class, new Intent().putExtra(HelpActivity.CHAPTER, 0)).setup().get();
        View scroll = find(a.getWindow().getDecorView(), android.widget.ScrollView.class, null);
        TextView title = (TextView) find(scroll, TextView.class, null);
        for (int[] size : new int[][] {{800, 390}, {390, 800}}) {
            scroll.measure(View.MeasureSpec.makeMeasureSpec(size[0], View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size[1], View.MeasureSpec.EXACTLY));
            assertEquals(Math.min(640, size[0] - 40), title.getMeasuredWidth());
        }
    }

    @Test @Config(sdk = 34, qualifiers = "w1280dp-h800dp-land-mdpi") public void zeitreiheBleibtLesbar() {
        RuntimeEnvironment.setFontScale(1.5f);
        Context c = Robolectric.buildActivity(MainActivity.class).setup().get();
        float d = c.getResources().getDisplayMetrics().density;
        for (int cards : new int[] {1, 5, 10}) {
            Timeline line = new Timeline(c);
            for (int i = 0; i < cards; i++) {
                TextView t = new TextView(c);
                t.setText("2008");
                line.add(t, false);
            }
            int width = Math.round(700 * d);
            line.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(95 * d), View.MeasureSpec.AT_MOST));
            line.layout(0, 0, line.getMeasuredWidth(), line.getMeasuredHeight());
            TextView first = find(line, TextView.class, "2008");
            assertTrue(cards + " Karten: Kärtchen groß genug", first.getWidth() >= Timeline.SMALLEST * d - 1);
            assertTrue("nichts ragt hinaus", line.getChildAt(cards - 1).getRight() <= width && line.getChildAt(cards - 1).getBottom() <= line.getHeight());
            assertEquals("Zahl in einer Zeile", 1, first.getLineCount());
            assertTrue("Zahl passt hinein", first.getPaint().measureText("2008") <= first.getWidth());
        }
    }

    @Test @Config(sdk = 34, qualifiers = "sw320dp-w320dp-h640dp-port-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) public void vergroesserteAnzeigeSchneidetHochkantNichtsAb() throws Exception {
        nothingCut(2, 480, 960);
    }

    @Test @Config(sdk = 34, qualifiers = "sw320dp-w640dp-h320dp-land-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) public void vergroesserteAnzeigeSchneidetQuerNichtsAb() throws Exception {
        nothingCut(2, 960, 480);
    }

    @Test @Config(sdk = 34, qualifiers = "sw600dp-w600dp-h960dp-port-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) public void vergroessertesTabletSchneidetNichtsAb() throws Exception {
        nothingCut(1.5f, 900, 1440);
    }

    /** In jeder Phase liegt alles, was zu sehen ist, ganz im Bild. */
    private void nothingCut(float font, int w, int h) throws Exception {
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        RuntimeEnvironment.setFontScale(font);
        for (int phase = 0; phase < 4; phase++) {
            Party p = Party.start(java.util.Arrays.asList("Anna", "Maximiliane", "Cem", "Dana"), java.util.Arrays.asList(1950, 1990, 1970, 1980));
            for (int i = 0; i < 8; i++) p.current().add(1962 + 7 * i);
            p.current().coins = 4;
            if (phase > 0) p.song("de-aaaa0039/210", 1960);
            if (phase > 1) {
                p.place(1);
                p.confirm();
            }
            if (phase > 2) p.reveal();
            RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
            View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
            tap(root, "Partie fortsetzen");
            ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            wait(2);
            inside(find(root, GameLayout.class, null), new android.graphics.Rect(0, 0, w, h), phase);
            above(root);
        }
        // Partie mit angebotenem Update
        Update.http = url -> version(999999);
        Party turn = Party.start(java.util.Arrays.asList("Anna", "Maximiliane", "Cem", "Dana"), java.util.Arrays.asList(1950, 1990, 1970, 1980));
        for (int i = 0; i < 8; i++) turn.current().add(1962 + 7 * i);
        turn.current().coins = 4;
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", turn.save()).commit();
        View playing = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        topDialog();
        tap(playing, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(2);
        assertTrue(find(playing, android.widget.Button.class, "Update laden").isShown());
        inside(find(playing, GameLayout.class, null), new android.graphics.Rect(0, 0, w, h), 0);
        // Startbildschirm mit angebotenem Update
        Update.http = url -> version(999999);
        View start = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        topDialog();
        wait(1);
        assertTrue(find(start, android.widget.Button.class, "Update laden") != null);
        inside(find(start, GameLayout.class, null), new android.graphics.Rect(0, 0, w, h), -1);
        Update.http = url -> version(1);
        // Auch wenn ein Lied ausfällt: Meldung, Lösung und Wiederholen sind da
        Party p = Party.start(java.util.Arrays.asList("Anna", "Maximiliane", "Cem", "Dana"), java.util.Arrays.asList(1950, 1990, 1970, 1980));
        for (int i = 0; i < 8; i++) p.current().add(1962 + 7 * i);
        p.song("de-aaaa0039/210", 1960);
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        Clip.worker = Runnable::run;
        Clip.http = url -> { throw new IOException("offline"); };
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        for (JSONArray song : songsOf("lieder.json")) ShadowMediaPlayer.addException(DataSource.toDataSource(song.optString(3)), new IOException("offline"));
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        tap(root, "Lied abspielen");
        wait(2);
        assertTrue(find(root, TextView.class, "Noch einmal versuchen").isShown());
        assertTrue(find(root, TextView.class, "Grund und Lösung").isShown());
        inside(find(root, GameLayout.class, null), new android.graphics.Rect(0, 0, w, h), 9);
        above(root);
        ShadowMediaPlayer.resetStaticState();
        fakeClips();
    }

    /** Die Knöpfe unter der Karte rutschen nicht in die Zeitreihe. */
    private void above(View root) {
        View b = find(root, TextView.class, "Grund und Lösung"), stage = (View) b.getParent();
        for (int i = 0; i < ((android.view.ViewGroup) stage).getChildCount(); i++) {
            View v = ((android.view.ViewGroup) stage).getChildAt(i);
            assertTrue("passt über die Zeitreihe: " + v, !v.isShown() || v.getBottom() <= stage.getHeight());
        }
    }

    private static java.util.List<JSONArray> songsOf(String asset) throws Exception {
        java.util.List<JSONArray> all = new java.util.ArrayList<>();
        JSONArray a = new JSONArray(read(asset));
        for (int i = 0; i < a.length(); i++) all.add(a.getJSONArray(i));
        return all;
    }

    private void inside(View v, android.graphics.Rect all, int phase) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) inside(((android.view.ViewGroup) v).getChildAt(i), all, phase);
        if (!(v instanceof TextView) || v.getWidth() == 0) return;
        android.graphics.Rect seen = new android.graphics.Rect();
        String what = "Phase " + phase + ": „" + ((TextView) v).getText() + "“ ";
        assertTrue(what + "ist zu sehen", v.getGlobalVisibleRect(seen));
        assertTrue(what + "liegt im Bild " + seen, all.contains(seen));
        android.text.Layout text = ((TextView) v).getLayout();
        for (int i = 0; text != null && i < text.getLineCount(); i++) {
            assertTrue(what + "steht ganz in seinem Feld", text.getLineLeft(i) - v.getScrollX() >= -2 && text.getLineRight(i) - v.getScrollX() + ((TextView) v).getTotalPaddingLeft() <= v.getWidth() + 2);
        }
        float scale = 1; // die Bedienung ist bei wenig Platz verkleinert (Shrink)
        for (Object o = v; o instanceof View; o = ((View) o).getParent()) scale *= ((View) o).getScaleX();
        assertTrue(what + "ist ganz zu sehen", seen.width() >= v.getWidth() * scale - 2 && seen.height() >= v.getHeight() * scale - 2);
    }

    @Test @Config(sdk = 34, qualifiers = "sw390dp-w390dp-h800dp-port-xhdpi") public void knoepfeTrifftManAuchUngenau() {
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1980, 1990));
        RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("party", p.save()).commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        float d = root.getResources().getDisplayMetrics().density;
        int[] layouts = {0};
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> layouts[0]++);
        wait(3);
        assertTrue("in Ruhe wird nicht ständig neu angeordnet: " + layouts[0], layouts[0] <= 2);
        View main = find(root, android.widget.Button.class, "Lied abspielen");
        assertTrue("wichtigster Knopf groß: " + main.getHeight() / d, main.getHeight() >= 88 * d);
        tap(root, "Lied abspielen");
        wait(1);
        Timeline line = find(root, Timeline.class, null);
        for (int at : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) { // ganz rechts am Rand, weit neben dem Plus
            line.dispatchTouchEvent(MotionEvent.obtain(0, 0, at, line.getWidth() - 2, line.getHeight() - 2, 0));
        }
        wait(1);
        assertTrue("die letzte Stelle ist gewählt", ((TextView) line.getChildAt(2)).getText().toString().contains("?"));
        assertTrue(find(root, android.widget.Button.class, "Fertig, hier liegt es") != null);
    }

    @Test public void jedeStoerungNenntGrundUndLoesung() {
        for (Trouble t : new Trouble[] {Trouble.offline(), Trouble.noCode(), Trouble.unknownCard(1, "x"), Trouble.noClip(), Trouble.clipFailed(), Trouble.noCamera(),
                Trouble.noReturn(), Trouble.noLink(Service.YTMUSIC), Trouble.notStarted(Service.YTMUSIC), Trouble.silent(Service.DEEZER), Trouble.qobuzLogin(),
                Trouble.qobuzMissing(), Trouble.qobuzFailed(), Trouble.qobuzSilent(), Trouble.mute(), Trouble.noStore("Tidal-App")}) {
            assertFalse(t.brief.isEmpty() || t.why.isEmpty() || t.fix.isEmpty());
        }
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        RuntimeEnvironment.getApplication().getSystemService(AudioManager.class).setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0);
        View root = open("https://www.hitstergame.com/de/aaaa9999/00001").getWindow().getDecorView();
        tap(root, "Grund und Lösung");
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        String said = ((TextView) d.findViewById(android.R.id.message)).getText().toString();
        assertTrue(said, said.contains("Grund\n") && said.contains("So behebst du es\n1. "));
        d.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).performClick();
        tap(root, "Zufallskarte");
        assertFalse("mit dem nächsten Lied ist die Störung vorbei", find(root, TextView.class, "Grund und Lösung").isShown());
    }

    private static Party.Player person(Filter g) {
        Party.Player p = new Party.Player("Anna");
        p.filter = g;
        return p;
    }

    private static String read(String asset) throws Exception {
        java.util.Scanner s = new java.util.Scanner(RuntimeEnvironment.getApplication().getAssets().open(asset), "UTF-8").useDelimiter("\\A");
        return s.next();
    }

    @Test public void eigenerFilterMitReglern() {
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        Party p = Party.start(java.util.Arrays.asList("Anna", "Ben"), java.util.Arrays.asList(1990, 2000));
        prefs.edit().putString("party", p.save()).commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie fortsetzen");
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        View party = find(root, PartyView.class, null);
        tap(party, "Profil");
        android.app.AlertDialog own = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View box = own.getWindow().getDecorView();
        List<android.widget.SeekBar> bars = new ArrayList<>();
        ViewGroup column = (ViewGroup) find(box, TextView.class, "Älteste Lieder: egal").getParent();
        for (int i = 0; i < column.getChildCount(); i++) if (column.getChildAt(i) instanceof android.widget.SeekBar) bars.add((android.widget.SeekBar) column.getChildAt(i));
        bars.get(0).setProgress(2); // beginnt bei drei Karten
        bars.get(2).setProgress(4); // bis 1970
        bars.get(1).setProgress(6); // ab 1980 schiebt das Ende mit
        bars.get(3).setProgress(3);
        assertTrue(find(box, TextView.class, "Karten bis zum Sieg: 5") != null);
        assertTrue(find(box, TextView.class, "ab 1980") != null);
        assertTrue(find(box, TextView.class, "bis 1990") != null);
        assertTrue(find(box, TextView.class, "möglichst 3 Jahre") != null);
        assertTrue(find(box, TextView.class, "Lieder passen") != null);
        own.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        Filter f = Party.load(prefs.getString("party", "")).players.get(0).filter;
        assertEquals(Filter.own(1980, 1990, 3, false), f);
        assertTrue(find(party, TextView.class, "Anna · 1980–1990\n1/5 Karten") != null);
        assertTrue(find(party, TextView.class, "Ben\n1/10 Karten") != null);
        tap(party, "Lied abspielen");
        wait(1);
        int year = Party.load(prefs.getString("party", "")).year;
        assertTrue("" + year, year >= 1980 && year <= 1990);
    }

    @Test public void filterOhneTrefferSpieltTrotzdem() {
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        Deck deck = new Deck(prefs);
        deck.year = k -> 1990;
        java.util.Set<String> all = new java.util.HashSet<>(java.util.Arrays.asList("de/1", "de/2"));
        Party.Player p = person(Filter.own(2000, 2010, 5, false));
        p.years.add(1990);
        for (int i = 0; i < 6; i++) assertTrue(all.contains(deck.draw(all, k -> false, p)));
        assertEquals(Filter.ALL, Filter.of("quatsch"));
        assertEquals(p.filter, Filter.of(p.filter.toString()));
    }

    @Test public void kinderBekommenBekannteLiederMitAbstand() throws Exception {
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        Map<String, Integer> years = new HashMap<>();
        Map<String, String> titles = new HashMap<>();
        org.json.JSONArray cards = new org.json.JSONArray(read("karten.json")), songs = new org.json.JSONArray(read("lieder.json"));
        java.util.Set<String> withSong = new java.util.HashSet<>();
        for (int i = 0; i < cards.length(); i++) {
            org.json.JSONArray c = cards.getJSONArray(i);
            years.put(c.getString(0) + "/" + c.getInt(1), c.getInt(4));
            titles.put(c.getString(0) + "/" + c.getInt(1), c.getString(2) + ": " + c.getString(3) + " (" + c.getInt(4) + ")");
        }
        for (int i = 0; i < songs.length(); i++) withSong.add(songs.getJSONArray(i).getString(0) + "/" + songs.getJSONArray(i).getInt(1));
        org.json.JSONObject kids = new org.json.JSONObject(read("kinder.json"));
        java.util.Set<String> easy = new java.util.HashSet<>();
        for (java.util.Iterator<String> i = kids.keys(); i.hasNext(); ) {
            String key = i.next();
            assertEquals("Liste passt zur Karte", titles.get(key), kids.getString(key));
            assertTrue(key + " hat eine Hörprobe", withSong.contains(key));
            easy.add(key);
        }
        for (int round = 0; round < 40; round++) {
            Deck deck = new Deck(prefs); // gemerkte Lieder bleiben über Partien hinweg
            deck.easy = easy;
            deck.year = years::get;
            Party.Player kid = person(Filter.ALPHA);
            kid.add(years.get(deck.drawSilent(withSong, kid)));
            while (kid.years.size() < Party.GOAL) {
                deck.upcoming(withSong, java.util.Arrays.asList(kid, null, kid, null));
                String key = deck.draw(withSong, k -> false, kid);
                assertTrue(easy.contains(key));
                int year = years.get(key), gap = 99;
                for (int y : kid.years) gap = Math.min(gap, Math.abs(y - year));
                int least = kid.years.size() < 4 ? 6 : kid.years.size() < 6 ? 3 : 1;
                assertTrue(kid.years + " + " + year, gap >= least);
                kid.add(year);
            }
        }
    }

    @Test public void generationBegrenztDieLieder() {
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        java.util.Set<String> all = new java.util.HashSet<>();
        for (int y = 1950; y < 2025; y++) for (int i = 0; i < 4; i++) all.add("de/" + (y * 100 + i));
        for (Filter g : Filter.PRESETS) {
            if (g == Filter.ALPHA) continue; // eigene Liste
            prefs.edit().clear().commit();
            Deck deck = new Deck(prefs);
            deck.year = k -> Integer.parseInt(k.substring(3)) / 100;
            int oldest = 9999, newest = 0;
            for (int i = 0; i < 300; i++) { // auch wenn die eigenen Lieder einmal durch sind
                int y = deck.year.applyAsInt(i % 5 == 0 ? deck.drawSilent(all, person(g)) : deck.draw(all, k -> false, person(g)));
                oldest = Math.min(oldest, y);
                newest = Math.max(newest, y);
            }
            assertEquals(g.label, 1950, oldest);
            assertEquals(g.label, g == Filter.BOOMER ? 2010 : g == Filter.X ? 2015 : 2024, newest);
        }
    }

    @Test public void vorgeladenWirdFuerDieNaechstenPersonen() {
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        java.util.Set<String> all = new java.util.HashSet<>();
        for (int i = 0; i < 100; i++) all.add("de/" + i);
        Deck deck = new Deck(prefs);
        java.util.List<String> four = deck.upcoming(all, java.util.Arrays.asList(person(Filter.X), person(Filter.Z), person(Filter.X), person(Filter.Z)));
        assertEquals(four.get(3), deck.draw(all, four.get(3)::equals, person(Filter.Z))); // das fertig geladene
        assertEquals(four.get(0), deck.draw(all, k -> false, person(Filter.X)));
        java.util.List<String> then = deck.upcoming(all, java.util.Arrays.asList(person(Filter.Z), null));
        assertEquals(2, then.size());
        assertEquals(four.get(1), then.get(0));
        assertFalse(then.contains(four.get(2))); // für X wird gerade nichts gebraucht
    }

    @Test public void generationWaehlenBeimNamenUndInDerPartie() {
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(60000, 5));
        android.content.SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("app", Context.MODE_PRIVATE);
        prefs.edit().putString("names", "Anna\nBen").commit();
        View root = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        tap(root, "Partie mit Punkten");
        android.app.AlertDialog who = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        tap(who.getWindow().getDecorView(), "Profil");
        android.app.AlertDialog profile = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        tap(profile.getWindow().getDecorView(), "Generation wählen");
        shadowOf((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).clickOnItem(3);
        wait(1);
        find(profile.getWindow().getDecorView(), android.widget.SeekBar.class, null).setProgress(4);
        profile.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        who.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        assertEquals(Filter.Y, Party.load(prefs.getString("party", "")).players.get(0).filter);
        assertEquals(7, Party.load(prefs.getString("party", "")).players.get(0).goal);
        assertEquals("Y\n", prefs.getString("generations", ""));
        assertEquals("7\n10", prefs.getString("goals", ""));
        View party = find(root, PartyView.class, null);
        assertTrue(find(party, TextView.class, "Anna · Y") != null);
        tap(party, "Gen Y"); // mitten in der Partie ändern
        profile = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        tap(profile.getWindow().getDecorView(), "Generation Y");
        shadowOf((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).clickOnItem(5);
        wait(1);
        profile.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        wait(1);
        assertEquals(Filter.ALPHA, Party.load(prefs.getString("party", "")).players.get(0).filter);
        assertTrue(find(party, TextView.class, "Gen Alpha") != null);
        tap(party, "Lied abspielen");
        wait(1);
        assertEquals(Party.Phase.PLACE, Party.load(prefs.getString("party", "")).phase);
    }

    @Test @Config(qualifiers = "sw800dp-w800dp-h1280dp-hdpi") public void dialogePassenAufsTablet() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        assertEquals(384, a.getResources().getConfiguration().densityDpi);
        assertEquals(m.widthPixels, a.getResources().getConfiguration().screenWidthDp * m.density, m.density);
        RuntimeEnvironment.setQualifiers("+land"); // Android überschreibt die Größe dabei
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(m.widthPixels, a.getResources().getConfiguration().screenWidthDp * m.density, m.density);
    }
}
