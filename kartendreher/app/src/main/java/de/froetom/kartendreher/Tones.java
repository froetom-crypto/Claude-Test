package de.froetom.kartendreher;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Nur in der Meme-Ausgabe: O-Töne zum Antippen, dazu die Folgen der 1LIVE O-Ton-Charts direkt vom WDR. */
final class Tones {
    static final String FEED = "https://www1.wdr.de/mediathek/audio/1live/1live-o-ton-charts/einslive-o-ton-charts-podcast-100.podcast";
    private static final Pattern ITEM = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL);
    private static final Pattern DAY = Pattern.compile("<title>[^<]*\\((\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})\\)"), SOUND = Pattern.compile("url=\"(https://[^\"]+\\.mp3)\"");

    private final Activity a;
    private final Meme meme;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LinearLayout box, shows;
    private final TextView status;
    private Button active;

    static void open(Activity a, Meme meme, JSONArray board) throws JSONException {
        new Tones(a, meme, board);
    }

    private Tones(Activity a, Meme meme, JSONArray board) throws JSONException {
        this.a = a;
        this.meme = meme;
        meme.clear();
        box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        for (int i = 0; i < board.length(); i++) {
            box.addView(heading(board.getJSONObject(i).getString("titel")));
            JSONArray tones = board.getJSONObject(i).getJSONArray("toene");
            for (int k = 0; k < tones.length(); k++) {
                String name = tones.getJSONArray(k).getString(1);
                box.addView(button(tones.getJSONArray(k).getString(0), b -> meme.sound(name)));
            }
        }
        box.addView(heading("Ganze Folgen der 1LIVE O-Ton-Charts"));
        status = new TextView(a);
        status.setTextSize(16);
        status.setTextColor(Color.WHITE);
        box.addView(status);
        shows = column();
        box.addView(shows);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        scroll.setScrollbarFadingEnabled(false);
        AlertDialog d = new AlertDialog.Builder(a).setTitle("O-Töne").setView(scroll).setPositiveButton("Schließen", null).setNeutralButton("■ Stopp", null).create();
        d.setOnDismissListener(x -> meme.clear());
        d.show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> meme.silence());
        load();
    }

    private void load() {
        status.setText("Folgen werden geladen …");
        Update.worker.execute(() -> {
            List<String[]> found = new ArrayList<>();
            try {
                found = episodes(Update.http.get(FEED));
            } catch (IOException e) {
                Log.w("Kartendreher", "O-Ton-Charts", e);
            }
            List<String[]> all = found;
            main.post(() -> {
                if (a.isDestroyed()) return;
                status.setText(all.isEmpty() ? "Die Folgen laden gerade nicht. Prüfe WLAN oder mobile Daten und öffne „O-Töne“ dann neu. Alle Töne darüber gehen auch ohne Internet." : "Jede Woche Top 5 und neue Töne, direkt vom WDR.");
                for (String[] e : all) shows.addView(button("Folge vom " + e[1], b -> {
                    status.setText("Folge lädt …");
                    b.setText("Folge vom " + e[1] + " lädt …");
                    meme.stream(e[2], on -> {
                        status.setText(on ? "Folge vom " + e[1] + " läuft." : "Die Folge lädt nicht. Prüfe WLAN oder mobile Daten und tippe sie noch einmal an.");
                        b.setText("Folge vom " + e[1] + (on ? "" : ": lädt nicht. Internet prüfen, dann noch einmal tippen"));
                    });
                }));
            });
        });
    }

    /** Sortierschlüssel, Datum, Adresse; neueste zuerst, jede Woche einmal. */
    static List<String[]> episodes(String feed) {
        java.util.TreeMap<String, String[]> all = new java.util.TreeMap<>(java.util.Collections.reverseOrder());
        for (Matcher m = ITEM.matcher(feed); m.find(); ) {
            Matcher day = DAY.matcher(m.group(1).replace("<![CDATA[", "")), sound = SOUND.matcher(m.group(1));
            if (!day.find() || !sound.find()) continue;
            int d = Integer.parseInt(day.group(1)), mo = Integer.parseInt(day.group(2));
            String key = String.format(java.util.Locale.ROOT, "%s-%02d-%02d", day.group(3), mo, d);
            all.putIfAbsent(key, new String[] {key, d + "." + mo + "." + day.group(3), sound.group(1)});
        }
        return new ArrayList<>(all.values());
    }

    private interface Tap {
        void on(Button b);
    }

    private Button button(String label, Tap tap) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        MainActivity.style(b, 0, SongCard.CYAN, Color.WHITE);
        b.setMinHeight(dp(60));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(4), 0, dp(4));
        b.setLayoutParams(p);
        b.setOnClickListener(v -> {
            if (active != null) MainActivity.style(active, 0, SongCard.CYAN, Color.WHITE);
            active = b;
            MainActivity.style(b, SongCard.YELLOW, SongCard.PINK, SongCard.NIGHT);
            tap.on(b);
        });
        return b;
    }

    private TextView heading(String s) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(18);
        t.setTextColor(SongCard.YELLOW);
        t.setPadding(0, dp(16), 0, dp(4));
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private int dp(int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}
