package de.froetom.kartendreher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;

/** Pinnwand für Ideen. Die Zettel liegen nur auf diesem Handy; weiter geht es über Androids Teilen-Menü. */
final class Ideas {
    private static final int[] PAPER = {SongCard.YELLOW, SongCard.CYAN, SongCard.LIME, SongCard.ORANGE, SongCard.PINK};

    private final Activity a;
    private final SharedPreferences prefs;
    private final LinearLayout notes;
    private final Button share;
    private JSONArray all; // [Idee, Name], neueste zuletzt

    static void open(Activity a, SharedPreferences prefs) {
        new Ideas(a, prefs);
    }

    private Ideas(Activity a, SharedPreferences prefs) {
        this.a = a;
        this.prefs = prefs;
        try {
            all = new JSONArray(prefs.getString("ideas", "[]"));
        } catch (JSONException e) {
            all = new JSONArray();
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        EditText idea = field("Was wäre cool?", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText name = field("Dein Name (freiwillig)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        box.addView(idea);
        box.addView(name);
        Button pin = button("Anpinnen", SongCard.YELLOW, SongCard.PINK, SongCard.NIGHT);
        pin.setOnClickListener(v -> {
            String text = clean(idea);
            if (text.isEmpty()) {
                idea.setError("Schreib erst eine Idee auf.");
                return;
            }
            all.put(new JSONArray().put(text).put(clean(name)));
            idea.setText("");
            save();
        });
        box.addView(pin);
        share = button("Alle Ideen teilen", 0, SongCard.CYAN, Color.WHITE);
        share.setOnClickListener(v -> a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text()), "Ideen teilen")));
        box.addView(share);
        notes = new LinearLayout(a);
        notes.setOrientation(LinearLayout.VERTICAL);
        box.addView(notes);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        show();
        new AlertDialog.Builder(a).setTitle("Ideen-Pinnwand").setView(scroll).setPositiveButton("Schließen", null).show();
    }

    private static String clean(EditText e) {
        return e.getText().toString().trim().replaceAll("\\s+", " ");
    }

    private void save() {
        prefs.edit().putString("ideas", all.toString()).apply();
        show();
    }

    private String line(int i) {
        JSONArray n = all.optJSONArray(i);
        return n.optString(0) + (n.optString(1).isEmpty() ? "" : " (" + n.optString(1) + ")");
    }

    /** Ein Punkt je Zeile: So trennt die Online-Pinnwand mehrere eingefügte Ideen. */
    private String text() {
        StringBuilder s = new StringBuilder("Ideen für den Kartendreher:");
        for (int i = 0; i < all.length(); i++) s.append("\n• ").append(line(i));
        return s.toString();
    }

    private void show() {
        notes.removeAllViews();
        share.setVisibility(all.length() == 0 ? Button.GONE : Button.VISIBLE);
        if (all.length() == 0) {
            TextView empty = new TextView(a);
            empty.setText("Noch keine Zettel. Die erste Idee ist deine!");
            empty.setTextColor(Color.WHITE);
            empty.setTextSize(16);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(16), 0, dp(16));
            notes.addView(empty);
        }
        for (int i = all.length() - 1; i >= 0; i--) {
            int index = i;
            TextView t = new TextView(a);
            t.setText(line(i));
            t.setTextSize(18);
            t.setTextColor(SongCard.NIGHT);
            t.setPadding(dp(16), dp(14), dp(16), dp(14));
            GradientDrawable paper = new GradientDrawable();
            paper.setColor(PAPER[i % PAPER.length]);
            paper.setCornerRadius(dp(6));
            t.setBackground(paper);
            t.setRotation(i % 2 == 0 ? -1 : 1);
            t.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle("Zettel abnehmen?").setMessage(line(index))
                    .setPositiveButton("Abnehmen", (d, w) -> {
                        all.remove(index);
                        save();
                    }).setNegativeButton("Behalten", null).show());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(dp(4), dp(10), dp(4), dp(2));
            notes.addView(t, lp);
        }
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setInputType(type);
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
