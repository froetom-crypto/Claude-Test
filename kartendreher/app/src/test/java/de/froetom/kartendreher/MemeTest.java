package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowMediaPlayer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Läuft nur mit -Pmemes; Bilder und Töne dafür holt memes-holen.py. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w400dp-h800dp-port-hdpi")
public class MemeTest {
    private static final Map<String, String> NAMES = Map.of("name", "Maximiliane", "sieger", "Cem", "jahr", "1987");

    @Before public void nurMemes() {
        assumeTrue(BuildConfig.MEMES);
        ShadowMediaPlayer.setMediaInfoProvider(d -> new ShadowMediaPlayer.MediaInfo(3000, 5));
        Update.worker = r -> { };
    }

    private static void idle(int ms) {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private static JSONArray read(String name) throws Exception {
        try (InputStream in = RuntimeEnvironment.getApplication().getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (int b; (b = in.read()) >= 0; ) out.write(b);
            return new JSONArray(out.toString("UTF-8"));
        }
    }

    @Test public void zuJedemMemeGibtEsBildUndTon() throws Exception {
        AssetManager assets = RuntimeEnvironment.getApplication().getAssets();
        Set<String> files = new HashSet<>(Arrays.asList(assets.list("meme"))), when = new HashSet<>(), sounds = new HashSet<>();
        JSONArray all = read("memes.json");
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.getJSONObject(i);
            when.add(o.getString("wann"));
            assertTrue(o.toString(), files.contains(o.getString("bild") + ".webp"));
            assertTrue(o.toString(), files.contains(o.getString("ton") + ".mp3"));
            assertTrue("Ton doppelt: " + o, sounds.add(o.getString("ton")));
        }
        assertEquals(new HashSet<>(Arrays.asList(Meme.RIGHT, Meme.WRONG, Meme.VETO, Meme.TIME)), when);
    }

    @Test public void memeHitsHabenEinLied() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field d = MainActivity.class.getDeclaredField("deck"), s = MainActivity.class.getDeclaredField("songs");
        d.setAccessible(true);
        s.setAccessible(true);
        Deck deck = (Deck) d.get(a);
        assertEquals("Meme-Hits", deck.label());
        Set<String> songs = ((Map<String, ?>) s.get(a)).keySet();
        for (String key : deck.memes) assertTrue(key, songs.contains(key));
        assertEquals(deck.memes.size(), deck.count(songs, Filter.ALL));
    }

    @Test public void jederTonAufDemBrettIstDa() throws Exception {
        Set<String> files = new HashSet<>(Arrays.asList(RuntimeEnvironment.getApplication().getAssets().list("meme"))), seen = new HashSet<>();
        JSONArray board = read("toene.json");
        for (int i = 0; i < board.length(); i++) {
            JSONArray tones = board.getJSONObject(i).getJSONArray("toene");
            for (int k = 0; k < tones.length(); k++) {
                String name = tones.getJSONArray(k).getString(1);
                assertTrue(name, files.contains(name + ".mp3") && seen.add(name));
            }
        }
    }

    @Test public void folgenKommenVomWdrNeuesteZuerst() throws Exception {
        String item = "<item><title>Top 5 und neue Töne (%s)</title><enclosure url=\"https://wdr.example/%s.mp3\" length=\"1\"/></item>";
        String feed = "<rss><title>1LIVE</title>" + String.format(item, "14.12.2026", "a") + String.format(item, "21.12.2026", "b")
                + String.format(item, "7.12.2026", "c") + String.format(item, "07.12.2026", "d") + "<item><title>kaputt</title></item></rss>";
        java.util.List<String[]> all = Tones.episodes(feed);
        assertEquals(3, all.size());
        assertEquals("https://wdr.example/b.mp3", all.get(0)[2]);
        assertEquals("7.12.2026", all.get(2)[1]);
        Update.http = url -> feed;
        Update.worker = Runnable::run;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("openTones");
        m.setAccessible(true);
        m.invoke(a);
        idle(500);
        View top = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        java.util.ArrayList<View> found = new java.util.ArrayList<>();
        top.findViewsWithText(found, "Folge vom 21.12.2026", View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1, found.size());
        found.get(0).performClick();
        String dir = System.getenv("MEME_BILDER");
        Bitmap b = Bitmap.createBitmap(top.getWidth(), top.getHeight(), Bitmap.Config.ARGB_8888);
        top.draw(new Canvas(b));
        if (dir != null) try (FileOutputStream o = new FileOutputStream(new File(dir, "toene.png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 90, o);
        }
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
        Bitmap h = Bitmap.createBitmap(a.getWindow().getDecorView().getWidth(), a.getWindow().getDecorView().getHeight(), Bitmap.Config.ARGB_8888);
        a.getWindow().getDecorView().draw(new Canvas(h));
        if (dir != null) try (FileOutputStream o = new FileOutputStream(new File(dir, "start.png"))) {
            h.compress(Bitmap.CompressFormat.PNG, 90, o);
        }
    }

    private void draw(String size) throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("meme");
        f.setAccessible(true);
        Meme m = (Meme) f.get(a);
        assertNotNull(m);
        String dir = System.getenv("MEME_BILDER");
        for (int i = 0; i < m.count(); i++) {
            m.show(i, NAMES);
            idle(1000);
            Bitmap b = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
            root.draw(new Canvas(b));
            assertEquals(View.VISIBLE, m.getVisibility());
            if (dir != null) try (FileOutputStream o = new FileOutputStream(new File(dir, size + String.format("%02d", i) + ".png"))) {
                b.compress(Bitmap.CompressFormat.PNG, 90, o);
            }
            idle(8000);
            assertEquals("räumt sich selbst weg", View.GONE, m.getVisibility());
        }
        assertFalse(a.isFinishing());
    }

    @Test public void hoch() throws Exception {
        draw("hoch");
    }

    @Test @Config(qualifiers = "w800dp-h400dp-land-hdpi") public void quer() throws Exception {
        draw("quer");
    }
}
