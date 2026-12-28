package de.froetom.kartendreher;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Nur in der Meme-Ausgabe (-Pmemes): Bild mit Spruch und O-Ton, legt sich kurz über das Spiel. Tippen räumt es weg. */
final class Meme extends View {
    static final String RIGHT = "right", WRONG = "wrong", VETO = "veto", TIME = "time";
    private static final int POP = 260, LEAST = 3400, MOST = 7000, FADE = 250;

    private static final AudioAttributes KIND = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    static final String[] JOKES = {
            "hat Main-Character-Energy", "ist lowkey der GOAT", "hat gecooked, nur leider Wasser", "bekommt Aura auf Raten",
            "ist ein NPC mit Taktgefühl", "hat mehr Rizz als Treffer", "sagt 6-7 und meint das Jahr", "ist wild, aber cringe",
            "hat Bluetooth im Kopf, Akku leer", "lebt im Ohio-Modus", "war AFK im Refrain", "hat den Skill, aber auch das Issue",
            "ist Team „Digga, keine Ahnung“", "macht daraus ein Drama in drei Storys", "hat die Playlist nicht verstanden", "ist offiziell ein Ehrenmensch",
            "lagt seit Runde zwei", "braucht erst mal Touch Grass", "ist so Boomer, das ist schon wieder Retro", "kam, sah und skippte"};

    private final JSONArray all;
    private final Map<String, List<Integer>> waiting = new HashMap<>(); // je Anlass gemischt, nichts kommt doppelt, bis alle dran waren
    private final Random random = new Random();
    private final TextPaint ink = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF panel = new RectF(), picture = new RectF(), box = new RectF();
    private final AudioManager audio;
    private AudioFocusRequest focus;
    private MediaPlayer player;
    private JSONObject meme;
    private Map<String, String> names = Collections.emptyMap();
    private Bitmap bitmap;
    private long begin;
    private int length;
    /** true, solange ein O-Ton läuft: die eigene Musik soll dann leiser sein. */
    java.util.function.Consumer<Boolean> onSound = on -> { };
    private final Runnable end = this::hide; // ein langer O-Ton läuft ohne Bild zu Ende

    Meme(Context c, JSONArray all) {
        super(c);
        audio = c.getSystemService(AudioManager.class);
        setVisibility(GONE);
        this.all = all;
    }

    /** names: Platzhalter ohne Klammern → Text, z. B. name, sieger, jahr */
    void react(String when, Map<String, String> names) {
        List<Integer> left = waiting.computeIfAbsent(when, k -> new ArrayList<>());
        if (left.isEmpty()) {
            for (int i = 0; i < all.length(); i++) if (when.equals(all.optJSONObject(i).optString("wann"))) left.add(i);
            Collections.shuffle(left, random);
        }
        show(left.remove(0), names);
    }

    int count() {
        return all.length();
    }

    void show(int index, Map<String, String> names) {
        clear();
        meme = all.optJSONObject(index);
        this.names = names;
        bitmap = picture(meme.optString("bild"));
        length = Math.min(MOST, Math.max(LEAST, sound(meme.optString("ton")) + 200));
        begin = SystemClock.uptimeMillis();
        setContentDescription("Meme: " + fill(meme.optString("text")));
        setVisibility(VISIBLE);
        invalidate();
        postDelayed(end, length);
    }

    /** Bild und Ton weg */
    void clear() {
        hide();
        silence();
    }

    private void hide() {
        removeCallbacks(end);
        setVisibility(GONE);
        bitmap = null;
        meme = null;
    }

    private Bitmap picture(String name) {
        try (InputStream in = getContext().getAssets().open("meme/" + name + ".webp")) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException e) {
            Log.w("Kartendreher", "Meme-Bild", e);
            return null;
        }
    }

    /** Spielt den O-Ton und gibt seine Länge zurück; die Musik wird so lange leiser. */
    int sound(String name) {
        silence();
        MediaPlayer p = new MediaPlayer();
        try (AssetFileDescriptor f = getContext().getAssets().openFd("meme/" + name + ".mp3")) {
            p.setAudioAttributes(KIND);
            p.setDataSource(f.getFileDescriptor(), f.getStartOffset(), f.getLength());
            p.prepare();
            p.setOnCompletionListener(x -> {
                if (x == player) silence();
            });
            player = p;
            start(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            return p.getDuration();
        } catch (IOException | RuntimeException e) {
            Log.w("Kartendreher", "O-Ton " + name, e);
            p.release();
            player = null;
            return 0;
        }
    }

    private void start(int gain) {
        focus = new AudioFocusRequest.Builder(gain).setAudioAttributes(KIND).build();
        audio.requestAudioFocus(focus);
        onSound.accept(true);
        player.start();
    }

    /** Lange Aufnahme aus dem Netz. done: true = läuft jetzt, false = lädt nicht. */
    void stream(String url, java.util.function.Consumer<Boolean> done) {
        silence();
        MediaPlayer p = new MediaPlayer();
        player = p;
        p.setAudioAttributes(KIND);
        p.setOnPreparedListener(x -> {
            if (x != player) return;
            start(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            done.accept(true);
        });
        p.setOnCompletionListener(x -> {
            if (x == player) silence();
        });
        p.setOnErrorListener((x, what, extra) -> {
            if (x == player) {
                silence();
                done.accept(false);
            }
            return true;
        });
        try {
            p.setDataSource(url);
            p.prepareAsync();
        } catch (IOException e) {
            silence();
            done.accept(false);
        }
    }

    boolean sounding() {
        return player != null;
    }

    void silence() {
        if (player != null) player.release();
        player = null;
        if (focus != null) audio.abandonAudioFocusRequest(focus);
        focus = null;
        onSound.accept(false);
    }

    private String fill(String s) {
        for (Map.Entry<String, String> e : names.entrySet()) s = s.replace("{" + e.getKey() + "}", e.getValue());
        return s;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!panel.contains(e.getX(), e.getY())) return false; // daneben bleibt alles bedienbar
        if (e.getAction() == MotionEvent.ACTION_UP) clear();
        return true;
    }

    @Override protected void onDetachedFromWindow() {
        clear();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        if (meme == null) return;
        float d = getResources().getDisplayMetrics().density;
        long t = SystemClock.uptimeMillis() - begin;
        boolean move = android.animation.ValueAnimator.areAnimatorsEnabled();
        float w = getWidth(), h = getHeight(), pad = 12 * d;
        String text = fill(meme.optString("text"));
        int iw = bitmap == null ? 4 : bitmap.getWidth(), ih = bitmap == null ? 3 : bitmap.getHeight();
        // Weißer Streifen mit Text über dem Bild, zusammen höchstens so groß wie der Bildschirm
        float most = Math.min(w - 2 * pad, 560 * d), room = h * 0.86f, wide = most;
        StaticLayout caption = null;
        for (; ; wide *= 0.95f) {
            caption = text.isEmpty() ? null : layout(text, Math.round(wide - 2 * pad), Math.max(16 * d, wide * 0.068f));
            float top = caption == null ? 0 : caption.getHeight() + pad * 1.4f;
            if (top + wide * ih / iw <= room || wide < 120 * d) {
                panel.set(0, 0, wide, top + wide * ih / iw);
                picture.set(0, top, wide, panel.bottom);
                break;
            }
        }
        float x = (w - wide) / 2, y = (h - panel.height()) / 2;
        float in = move ? Math.min(1, t / (float) POP) : 1, s = 1 + 2.7f * (in - 1) * (in - 1) * (in - 1) + 1.7f * (in - 1) * (in - 1);
        float out = move ? Math.max(0, Math.min(1, (t - length + FADE) / (float) FADE)) : 0;
        rain(c, d, move ? t : 1500, 1 - out);
        float shake = move && t < 700 ? (float) Math.sin(t / 22f) * 7 * d * (1 - t / 700f) : 0;
        c.save();
        c.translate(x + shake, y);
        c.scale(Math.max(0.01f, s - out * 0.4f), Math.max(0.01f, s - out * 0.4f), wide / 2, panel.height() / 2);
        ink.setShader(null);
        ink.setColor(SongCard.YELLOW);
        c.drawRoundRect(-3 * d, -3 * d, wide + 3 * d, panel.height() + 3 * d, 8 * d, 8 * d, ink);
        ink.setColor(Color.WHITE);
        c.drawRect(panel, ink);
        if (caption != null) {
            c.save();
            c.translate(pad, pad * 0.7f);
            caption.draw(c);
            c.restore();
        }
        c.clipRect(picture);
        if (meme.has("hinten")) {
            ink.setColor(0xFF4A3B66);
            c.drawRect(picture, ink);
            emoji(c, meme.optString("hinten"), picture);
        }
        JSONArray holes = meme.optJSONArray("loecher");
        for (int i = 0; holes != null && i < holes.length(); i++) { // Gesicht hinter das Loch im Bild
            if (box(holes.optJSONArray(i))) {
                ink.setColor(0xFF2A1840);
                c.drawRect(box, ink);
                emoji(c, holes.optJSONArray(i).optString(4), box);
            }
        }
        ink.setColor(Color.WHITE);
        if (bitmap != null) c.drawBitmap(bitmap, null, picture, ink);
        words(c, meme.optJSONArray("zettel"), false, d);
        words(c, meme.optJSONArray("woerter"), true, d);
        c.restore();
        panel.offset(x, y);
        if (move) postInvalidateOnAnimation();
    }

    private boolean box(JSONArray a) {
        box.set(picture.left + picture.width() * (float) a.optDouble(0), picture.top + picture.height() * (float) a.optDouble(1),
                picture.left + picture.width() * (float) a.optDouble(2), picture.top + picture.height() * (float) a.optDouble(3));
        return !box.isEmpty();
    }

    private void emoji(Canvas c, String s, RectF r) {
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setColor(Color.BLACK);
        ink.setTextSize(Math.min(r.width(), r.height()) * 0.86f);
        Paint.FontMetrics m = ink.getFontMetrics();
        c.drawText(s, r.centerX(), r.centerY() - (m.ascent + m.descent) / 2, ink);
        ink.setTextAlign(Paint.Align.LEFT);
    }

    /** Text in ein Feld des Bildes, so groß wie möglich; bunt mit schwarzem Rand oder schlicht schwarz. */
    private void words(Canvas c, JSONArray fields, boolean loud, float d) {
        int[] colors = {SongCard.PINK, SongCard.CYAN, SongCard.LIME, SongCard.YELLOW};
        for (int i = 0; fields != null && i < fields.length(); i++) {
            if (!box(fields.optJSONArray(i))) continue;
            String s = fill(fields.optJSONArray(i).optString(4));
            float size = loud ? box.height() : box.width() / 5;
            StaticLayout l = layout(s, Math.max(1, Math.round(box.width())), size);
            while (size > 6 && (l.getHeight() > box.height() * 1.25f || broken(l, s, size))) l = layout(s, Math.round(box.width()), size *= 0.92f);
            c.save();
            c.translate(box.left, box.centerY() - l.getHeight() / 2f);
            if (loud) {
                l.getPaint().setStyle(Paint.Style.STROKE);
                l.getPaint().setStrokeWidth(size / 6);
                l.getPaint().setStrokeJoin(Paint.Join.ROUND);
                l.draw(c);
                l.getPaint().setStyle(Paint.Style.FILL);
                l.getPaint().setColor(colors[i % colors.length]);
            }
            l.draw(c);
            c.restore();
        }
    }

    /** Ein einzelnes Wort ist breiter als das Feld. */
    private static boolean broken(StaticLayout l, String s, float size) {
        for (String word : s.split(" ")) if (l.getPaint().measureText(word) > l.getWidth()) return true;
        return false;
    }

    private static StaticLayout layout(String s, int width, float size) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextSize(size);
        p.setColor(Color.BLACK);
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, width).setAlignment(Layout.Alignment.ALIGN_CENTER).build();
    }

    private void rain(Canvas c, float d, long t, float alpha) {
        String when = meme.optString("wann");
        String[] drops = RIGHT.equals(when) ? new String[] {"🔥", "🗿", "💯", "😎"} : WRONG.equals(when) ? new String[] {"💀", "😭", "🤡", "📉"}
                : VETO.equals(when) ? new String[] {"✋", "😤", "😼", "👀"} : new String[] {"⏰", "😴", "⌛", "🐌"};
        ink.setTextSize(34 * d);
        ink.setColor(Color.BLACK);
        ink.setAlpha(Math.round(255 * alpha));
        for (int i = 0; i < 22; i++) {
            float speed = 0.28f + i * 37 % 17 / 60f, y = (t / 1000f * speed - i * 53 % 29 / 29f * 0.7f) * (getHeight() + 80 * d);
            c.drawText(drops[i % drops.length], (i * 0.618f % 1) * getWidth() - 10 * d, y, ink);
        }
        ink.setAlpha(255);
    }
}
