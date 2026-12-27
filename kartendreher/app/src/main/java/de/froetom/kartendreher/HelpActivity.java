package de.froetom.kartendreher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Ein Kapitel der Anleitung, als Schritte mit Bildern oder als Video. Liegt in der App und braucht kein Internet. */
public class HelpActivity extends Activity {
    static final String CHAPTER = "chapter";
    static final String VIDEO = "video";
    private static final int[] VIDEOS = {R.raw.kapitel1, R.raw.kapitel2, R.raw.kapitel3, R.raw.kapitel4, R.raw.kapitel5, R.raw.kapitel6};
    private VideoView video;
    private int position;

    /** Kapitel: {titel, schritte: [{titel, text, bild}]} */
    static JSONArray chapters(Context c) throws IOException, JSONException {
        try (InputStream in = c.getAssets().open("anleitung/anleitung.json"); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return new JSONArray(out.toString("UTF-8"));
        }
    }

    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(base);
        Screen.fit(this, base, Screen.READ);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int chapter = getIntent().getIntExtra(CHAPTER, 0);
        if (getIntent().getBooleanExtra(VIDEO, false)) {
            position = state == null ? 0 : state.getInt(VIDEO);
            showVideo(chapter);
            return;
        }
        try {
            showSteps(chapter);
        } catch (IOException | JSONException e) {
            Log.w("Kartendreher", "Anleitung", e);
            sorry();
        }
    }

    @SuppressLint("SourceLockedOrientationActivity") // das Video ist im Querformat
    private void showVideo(int chapter) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(Color.BLACK);
        video = new VideoView(this);
        box.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        setContentView(box);
        MediaController controls = new MediaController(this);
        controls.setAnchorView(video);
        video.setMediaController(controls);
        video.setOnErrorListener((p, what, extra) -> {
            sorry();
            return true;
        });
        video.setOnCompletionListener(p -> finish());
        video.setVideoURI(Uri.parse("android.resource://" + getPackageName() + "/" + VIDEOS[chapter]));
    }

    private void showSteps(int chapter) throws IOException, JSONException {
        JSONObject c = chapters(this).getJSONObject(chapter);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(20);
        list.setPadding(pad, pad, pad, dp(40));
        list.addView(text(c.getString("titel"), 28, 0), new LinearLayout.LayoutParams(-1, -2));
        Button play = new Button(this);
        play.setText("▶  Als Video ansehen");
        play.setAllCaps(false);
        MainActivity.style(play, SongCard.YELLOW, SongCard.PINK, SongCard.NIGHT);
        play.setOnClickListener(v -> startActivity(new Intent(this, HelpActivity.class).putExtra(CHAPTER, chapter).putExtra(VIDEO, true)));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(-2, -2);
        wide.topMargin = dp(14);
        list.addView(play, wide);
        JSONArray steps = c.getJSONArray("schritte");
        for (int i = 0; i < steps.length(); i++) {
            JSONObject s = steps.getJSONObject(i);
            list.addView(text((i + 1) + ". " + s.getString("titel"), 22, 32), new LinearLayout.LayoutParams(-1, -2));
            list.addView(text(s.getString("text"), 18, 6), new LinearLayout.LayoutParams(-1, -2));
            ImageView picture = new ImageView(this);
            Bitmap image;
            try (InputStream in = getAssets().open("anleitung/" + s.getString("bild"))) {
                image = BitmapFactory.decodeStream(in);
            }
            picture.setImageBitmap(image);
            picture.setAdjustViewBounds(true);
            picture.setContentDescription("Bild zu Schritt " + (i + 1));
            // Handybilder sind schmal und hoch, Tischbilder dürfen breiter sein
            int width = image.getHeight() * 3 > image.getWidth() * 5 ? 230 : 310;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(width), dp(width * image.getHeight() / image.getWidth()));
            p.gravity = Gravity.CENTER_HORIZONTAL;
            p.topMargin = dp(14);
            list.addView(picture, p);
        }
        ScrollView scroll = new ScrollView(this) {
            @Override protected void onMeasure(int w, int h) { // auch nach dem Drehen: lange Zeilen liest niemand gern
                int side = Math.max(pad, (MeasureSpec.getSize(w) - dp(640)) / 2);
                if (list.getPaddingLeft() != side) list.setPadding(side, pad, side, dp(40));
                super.onMeasure(w, h);
            }
        };
        scroll.setFitsSystemWindows(true);
        scroll.setBackground(new NeonBackground());
        scroll.addView(list);
        setContentView(scroll);
    }

    private TextView text(String s, int sp, int above) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        t.setPadding(0, dp(above), 0, 0);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void sorry() {
        Toast.makeText(this, "Die Anleitung lässt sich nicht öffnen: Teile der App fehlen. Installiere den Kartendreher neu, einfach über den alten.", Toast.LENGTH_LONG).show();
        finish();
    }

    @Override protected void onResume() {
        super.onResume();
        if (video == null) return;
        video.seekTo(position);
        video.start();
    }

    @Override protected void onPause() {
        if (video != null) {
            position = video.getCurrentPosition();
            video.pause();
        }
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(VIDEO, position);
        super.onSaveInstanceState(out);
    }
}
