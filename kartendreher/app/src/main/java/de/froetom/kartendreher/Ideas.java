package de.froetom.kartendreher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Gemeinsame Pinnwand: Alle mit der App lesen und schreiben dieselben Zettel. Abnehmen kann nur, wer den Zettel angepinnt hat. */
final class Ideas {
    static final String URL = "https://kartendreher-ideen.higgsfield.app/api/ideas";
    private static final int[] PAPER = {SongCard.YELLOW, SongCard.CYAN, SongCard.LIME, SongCard.ORANGE, SongCard.PINK};
    private static final int MAX_TEXT = 300, MAX_NAME = 30; // dieselben Grenzen wie im Speicher

    interface Http {
        /** Antwort als Text; body darf null sein. */
        String send(String method, String url, String device, String body) throws IOException;
    }

    /** Der Speicher hat geantwortet, aber abgelehnt. */
    static final class Refused extends IOException {
        final int code;

        Refused(int code) {
            super("HTTP " + code);
            this.code = code;
        }
    }

    private interface Job {
        void run() throws IOException, JSONException;
    }

    static Http http = Ideas::send; // im Test ersetzt
    static Executor worker = Executors.newSingleThreadExecutor();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Activity a;
    private final SharedPreferences prefs;
    private final String device;
    private final TextView status;
    private final Button pin, old, again;
    private final LinearLayout notes;
    private boolean busy;

    static void open(Activity a, SharedPreferences prefs) {
        new Ideas(a, prefs);
    }

    private Ideas(Activity a, SharedPreferences prefs) {
        this.a = a;
        this.prefs = prefs;
        if (!prefs.contains("device")) prefs.edit().putString("device", UUID.randomUUID().toString()).apply();
        device = prefs.getString("device", "");
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        TextView hint = text("Alle mit der App sehen diese Zettel samt Namen und können neue anpinnen.");
        box.addView(hint);
        EditText idea = field("Was wäre cool?", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE, MAX_TEXT);
        EditText name = field("Dein Name (freiwillig)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME, MAX_NAME);
        name.setText(prefs.getString("ideaName", ""));
        box.addView(idea);
        box.addView(name);
        pin = button("Anpinnen", SongCard.YELLOW, SongCard.PINK, SongCard.NIGHT);
        pin.setOnClickListener(v -> {
            String text = clean(idea), who = clean(name);
            if (text.isEmpty()) {
                idea.setError("Schreib erst eine Idee auf.");
                return;
            }
            prefs.edit().putString("ideaName", who).apply();
            work("Wird angepinnt …", () -> {
                post(text, who);
                main.post(() -> {
                    if (clean(idea).equals(text)) idea.setText("");
                });
            });
        });
        box.addView(pin);
        old = button("", 0, SongCard.CYAN, Color.WHITE);
        old.setOnClickListener(v -> work("Wird angepinnt …", this::moveOld));
        box.addView(old);
        status = text("");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        box.addView(status);
        again = button("Neu laden", 0, SongCard.VIOLET, Color.WHITE);
        again.setOnClickListener(v -> load());
        notes = new LinearLayout(a);
        notes.setOrientation(LinearLayout.VERTICAL);
        box.addView(notes);
        box.addView(again);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        new AlertDialog.Builder(a).setTitle("Ideen-Pinnwand").setView(scroll).setPositiveButton("Schließen", null).show();
        load();
    }

    private void load() {
        work("Zettel werden geladen …", () -> { });
    }

    /** Erst die Aufgabe, dann die Wand neu laden; die Knöpfe sind so lange gesperrt. */
    private void work(String message, Job job) {
        if (busy) return;
        busy(true);
        status.setText(message);
        worker.execute(() -> {
            String problem = "";
            JSONArray all = null;
            try {
                job.run();
            } catch (IOException | JSONException e) {
                problem = problem(e, "Das hat nicht geklappt. Meist fehlt das Internet. Hast du Internet? Prüfe WLAN oder mobile Daten und versuch es noch einmal.");
            }
            try {
                all = new JSONObject(http.send("GET", URL, device, null)).getJSONArray("ideas");
            } catch (IOException | JSONException e) {
                if (problem.isEmpty()) problem = problem(e, "Die Pinnwand lädt gerade nicht. Hast du Internet? Prüfe WLAN oder mobile Daten und öffne „Ideen“ dann neu.");
            }
            String said = problem;
            JSONArray fresh = all;
            main.post(() -> {
                busy(false);
                if (fresh != null) show(fresh);
                status.setText(!said.isEmpty() ? said : fresh.length() == 0 ? "Noch keine Zettel. Die erste Idee ist deine!" : "");
                status.setVisibility(status.length() == 0 ? View.GONE : View.VISIBLE);
            });
        });
    }

    private static String problem(Exception e, String otherwise) {
        Log.w("Kartendreher", "Pinnwand", e);
        int code = e instanceof Refused ? ((Refused) e).code : 0;
        return code == 429 ? "Von diesem Gerät kamen gerade sehr viele Zettel. Das ist begrenzt. Warte etwas und versuch es später noch einmal."
                : code == 404 ? "Dieser Zettel hängt nicht mehr. Er wurde schon abgenommen, du musst nichts tun." : otherwise;
    }

    private void busy(boolean on) {
        busy = on;
        pin.setEnabled(!on);
        old.setEnabled(!on);
        again.setEnabled(!on);
        status.setVisibility(View.VISIBLE);
        JSONArray left = left();
        old.setVisibility(left.length() == 0 ? View.GONE : View.VISIBLE);
        old.setText(left.length() == 1 ? "1 alten Zettel von diesem Handy anpinnen" : left.length() + " alte Zettel von diesem Handy anpinnen");
    }

    private void post(String text, String name) throws IOException, JSONException {
        http.send("POST", URL, device, new JSONObject().put("text", text).put("name", name).toString());
    }

    /** Zettel aus 1.9.9, die nur auf dem Handy lagen: [Idee, Name]. Sie wandern erst auf Wunsch zu allen. */
    private JSONArray left() {
        try {
            return new JSONArray(prefs.getString("ideas", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void moveOld() throws IOException, JSONException {
        for (JSONArray left = left(); left.length() > 0; ) {
            JSONArray n = left.getJSONArray(0);
            post(cut(n.optString(0), MAX_TEXT), cut(n.optString(1), MAX_NAME));
            left.remove(0);
            prefs.edit().putString("ideas", left.toString()).apply(); // nach jedem einzelnen, damit nichts doppelt hängt
        }
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String clean(EditText e) {
        return e.getText().toString().replaceAll("\\s+", " ").trim();
    }

    private void show(JSONArray all) {
        notes.removeAllViews();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id"), name = o.optString("name");
            boolean mine = o.optBoolean("mine");
            String line = o.optString("text") + (name.isEmpty() ? "" : "\n– " + name);
            TextView t = new TextView(a);
            t.setText(mine ? line + "\n(von dir, antippen zum Abnehmen)" : line);
            t.setTextSize(18);
            t.setTextColor(SongCard.NIGHT);
            t.setPadding(dp(16), dp(14), dp(16), dp(14));
            GradientDrawable paper = new GradientDrawable();
            paper.setColor(PAPER[Math.floorMod(id.hashCode(), PAPER.length)]);
            paper.setCornerRadius(dp(6));
            t.setBackground(paper);
            t.setRotation(i % 2 == 0 ? -1 : 1);
            if (mine) t.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle("Zettel abnehmen?").setMessage(line)
                    .setPositiveButton("Abnehmen", (d, w) -> work("Wird abgenommen …", () -> http.send("DELETE", URL + "?id=" + id, device, null)))
                    .setNegativeButton("Behalten", null).show());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(dp(4), dp(10), dp(4), dp(2));
            notes.addView(t, lp);
        }
    }

    private static String send(String method, String url, String device, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        try {
            c.setRequestMethod(method);
            c.setRequestProperty("X-Device", device);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            if (code / 100 != 2) throw new Refused(code);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }

    private TextView text(String s) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, dp(8));
        return t;
    }

    private EditText field(String hint, int type, int max) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setInputType(type);
        e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(max)});
        e.setTextSize(18);
        e.setMinHeight(dp(48));
        return e;
    }

    private Button button(String label, int fill, int line, int ink) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        MainActivity.style(b, fill, line, ink);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}
