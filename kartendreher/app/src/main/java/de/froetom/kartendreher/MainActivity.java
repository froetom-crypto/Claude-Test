package de.froetom.kartendreher;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.util.Log;
import android.content.pm.ActivityInfo;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;

import com.google.zxing.client.android.Intents;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.text.TextUtils;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.widget.CompoundButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unten liegt der Qobuz-Webplayer, darüber eine deckende Spielfläche.
 * Der Webplayer bleibt "sichtbar" (nur überdeckt), damit Android ihn nicht drosselt.
 */
public class MainActivity extends ComponentActivity {
    private static final String HOME = "https://play.qobuz.com/";
    private static final String FORGOT = "https://www.qobuz.com/signin/forget-password";
    private static final int BG = SongCard.NIGHT;
    private static final int TEXT = Color.WHITE;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private View cover;
    private View backBar;
    private TextView status;
    private Button playPause;
    private Button reveal;
    private final Map<String, JSONArray> cards = new HashMap<>(); // "de-aaaa0012/237"
    private final Map<String, JSONArray> songs = new HashMap<>(); // Karte → [Ausgabe, Nummer, iTunes-Nummer, Hörprobe]
    private final Map<String, JSONArray> originals = new HashMap<>(); // Karte → [Interpret, Titel, Jahr, Art, bekannt durch], nur bei Covern und Remixen
    private final Map<String, JSONArray> links = new HashMap<>(); // Karte → [Ausgabe, Nummer, YouTube-Nummer, Deezer-Nummer]
    private final Map<Service, Integer> misses = new HashMap<>(); // so oft hat die App seit der Auswahl nichts gestartet
    private Service player; // diese App spielt gerade
    private String driver;
    private Meme meme; // nur in der Meme-Ausgabe
    private Deck deck;
    private Button edition;
    private Party party; // null = keine Partie angefangen
    private PartyView partyView;
    private Button partyButton;
    private View[] soloViews; // im Partie-Modus ausgeblendet
    private boolean partyMode;
    private Update update; // neuere Version, sonst null
    private boolean updateOffered;
    private long looked; // wann zuletzt nach Updates gesehen wurde
    private boolean lookFailed;
    private Button updateButton;
    private boolean songBroken;
    private JSONArray card; // [Ausgabe, Nummer, Interpret, Titel, Jahr]
    private boolean playing;
    private boolean pageReady; // Webplayer geladen?
    private Spinner services;
    private Service service = Service.CLIP;
    static int ahead = 4; // so viele Zufallslieder stehen bereit
    private final Clip clip = new Clip();
    private String fallback; // Grund, warum statt des gewählten Dienstes die Hörprobe läuft
    private Trouble trouble; // was gerade nicht klappt, sonst null
    private Button solve;
    private long scannedAt;
    private AudioManager audio;
    View mask; // Standbild des Kartendrehers über der startenden Musik-App
    private SongCard songCard;
    private GameLayout game;
    private LinearLayout news, music;
    private ViewGroup.LayoutParams below; // Platz des Pause-Knopfs unter der Sanduhr
    private final ViewGroup.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
    HourGlass glass;
    private boolean resumed;
    private final Runnable comeBack = this::comeBack;
    private Runnable external; // laufender Startversuch in einer fremden App
    private boolean externalStarted;
    private boolean webLoaded;
    private boolean loginNeeded;
    private String hint;
    private final List<Service> offered = new ArrayList<>();
    private Button openQobuz;
    private Button setup;
    private String pending; // Auftrag, der auf das Laden wartet

    private final ActivityResultLauncher<ScanOptions> scanner =
            registerForActivityResult(new ScanContract(), r -> {
                // Bei Speichermangel wurde die App hinter der Kamera neu gestartet: zurück in die Partie
                if (prefs().getBoolean("scanParty", false) && !partyMode && party != null) enterParty();
                if (r.getContents() != null) onScanned(r.getContents());
                else if (r.getOriginalIntent() != null && r.getOriginalIntent().getBooleanExtra(Intents.Scan.MISSING_CAMERA_PERMISSION, false)) {
                    trouble(Trouble.noCamera().with("Einstellungen", () -> launch(appSettings(getPackageName()))));
                }
            });

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (service == Service.QOBUZ_WEB) js("window.__kd ? __kd.status() : null", MainActivity.this::showStatus);
            if (clipMode()) showClip();
            else if (externalStarted) showExternalPlaying();
            lookForUpdate(300000);
            if (hasWindowFocus()) offerUpdate(); // aufgeschoben, solange ein Lied zu raten oder ein anderes Fenster offen war
            handler.postDelayed(this, 700);
        }
    };

    private boolean scaled;
    private float builtFor;

    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(base);
        builtFor = Screen.scale(base.getResources().getConfiguration().smallestScreenWidthDp);
        scaled = Screen.fit(this, base, Screen.PLAY);
    }

    /** Auch Dialoge fragen hier nach. Android setzt die Größe zwischendurch zurück, deshalb bei jeder Abfrage. */
    @Override public android.content.res.Resources getResources() {
        android.content.res.Resources r = super.getResources();
        if (scaled) Screen.measure(r);
        return r;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            driver = asset("match.js") + "\n" + asset("driver.js");
            read("karten.json", cards);
            read("lieder.json", songs);
            read("links.json", links);
            JSONObject older = new JSONObject(asset("originale.json"));
            for (Iterator<String> i = older.keys(); i.hasNext(); ) {
                String key = i.next();
                originals.put(key, older.getJSONArray(key));
            }
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
        deck = new Deck(getSharedPreferences("app", MODE_PRIVATE));
        try {
            for (Iterator<String> i = new JSONObject(asset("kinder.json")).keys(); i.hasNext(); ) deck.easy.add(i.next());
            JSONObject genres = new JSONObject(asset("genres.json"));
            for (Iterator<String> i = genres.keys(); i.hasNext(); ) {
                String key = i.next();
                deck.genres.put(key, genres.getString(key));
            }
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
        if (BuildConfig.MEMES) try {
            JSONArray hits = new JSONArray(asset("memehits.json"));
            for (int i = 0; i < hits.length(); i++) deck.memes.add(hits.getString(i));
            meme = new Meme(this, new JSONArray(asset("memes.json")));
            meme.onSound = clip::quiet;
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
        deck.year = key -> cards.get(key).optInt(4);
        audio = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC); // Lautstärketasten regeln immer die Musik
        FrameLayout root = new FrameLayout(this);
        root.addView(webSide());
        cover = gameSide();
        root.addView(cover);
        if (meme != null) root.addView(meme);
        setContentView(root);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (cover.getVisibility() == View.VISIBLE && partyMode) leaveParty();
                else if (cover.getVisibility() == View.VISIBLE) moveTaskToBack(true);
                else if (web.canGoBack()) web.goBack();
                else showGame(true);
            }
        });
        fillServices();
        // Aus der Liste der letzten Apps kommt die zuletzt gescannte Karte noch einmal an: nicht wieder abspielen
        if (state == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) openCard(getIntent());
        Update.announce(this);
        Update.remindLock(this);
    }

    /** Beim Öffnen, bei jedem Zurückkommen und alle fünf Minuten, solange die App offen ist. Ohne Netz bald noch einmal. */
    private void lookForUpdate(long pause) {
        if (BuildConfig.MEMES) return; // dort läge nur die normale App
        long now = SystemClock.elapsedRealtime();
        if (looked != 0 && now - looked < (lookFailed ? Math.min(pause, 30000) : pause)) return;
        looked = now;
        Update.check(this, (u, reached) -> {
            lookFailed = !reached;
            if (u != null) found(u, pause < 300000 || hasWindowFocus());
        });
    }

    /** Von selbst fragt die App je Version nur einmal und nie mitten im Lied, der Knopf bleibt aber stehen. */
    private void found(Update u, boolean now) {
        if (isDestroyed()) return;
        boolean fresh = update == null || update.code != u.code;
        update = u;
        labelUpdate();
        if (fresh) updateOffered = false;
        if (now) offerUpdate(); // sonst in poll, sobald kein anderes Fenster mehr offen ist
    }

    private void offerUpdate() {
        if (update == null || updateOffered || !updateFits() || !partyMode && card != null && !songCard.open()) return;
        updateOffered = true;
        update.offer(this);
    }

    private void openTones() {
        try {
            if (clip.playing()) {
                clip.toggle();
                showClip();
            }
            Tones.open(this, meme, new JSONArray(asset("toene.json")));
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void labelUpdate() {
        if (meme != null) { // hier sitzt in der Meme-Ausgabe der Knopf für die O-Töne
            show(updateButton, updateFits() || party.phase == Party.Phase.RESULT);
            return;
        }
        if (update != null) updateButton.setText("Update laden: " + update.name.replace("Kartendreher ", ""));
        show(updateButton, update != null && updateFits());
    }

    /** In der Partie nur zwischen zwei Liedern. Der Spielstand ist dann gespeichert und geht nach dem Update weiter. */
    private boolean updateFits() {
        return !partyMode || party.phase == Party.Phase.TURN || party.phase == Party.Phase.OVER;
    }

    /** Aus der Anleitung heraus, immer mit Antwort. */
    private void askForUpdate() {
        Toast.makeText(this, "Suche nach Updates …", Toast.LENGTH_SHORT).show();
        Update.check(this, (u, reached) -> {
            if (isDestroyed()) return;
            if (u != null) {
                update = u;
                updateOffered = true;
                labelUpdate();
                u.offer(this);
                return;
            }
            String mine = Update.installed(this).versionName;
            new AlertDialog.Builder(this)
                    .setTitle(reached ? "Alles aktuell" : "Keine Verbindung")
                    .setMessage(reached ? "Du hast Version " + mine + ", das ist die neueste. Ganz frische Updates erscheinen manchmal erst nach ein paar Minuten."
                            : "Die Update-Seite (raw.githubusercontent.com) ist nicht erreichbar. Installiert ist Version " + mine + ".\n\nSo behebst du es: Prüfe WLAN oder mobile Daten und schalte Werbeblocker, VPN oder „Privates DNS“ kurz aus. Dann versuch es noch einmal.")
                    .setPositiveButton(reached ? "OK" : "Noch einmal", (d, w) -> {
                        if (!reached) askForUpdate();
                    })
                    .setNegativeButton(reached ? null : "Schließen", null)
                    .show();
        });
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openCard(intent);
    }

    /** Karte wurde mit der Handykamera gescannt und als Link geöffnet. */
    private void openCard(Intent intent) {
        if (!Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getDataString() == null) return;
        showGame(true);
        if (partyMode && party.phase != Party.Phase.TURN) leaveParty();
        onScanned(intent.getDataString());
    }

    @Override protected void onStart() {
        super.onStart();
        if (external == null) fillServices(); // inzwischen kann sich etwas geändert haben
        preload();
        handler.post(poll);
        lookForUpdate(60000);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override protected void onStop() {
        handler.removeCallbacks(poll);
        if (meme != null) meme.clear();
        super.onStop();
    }

    @Override protected void onDestroy() {
        cancelExternal();
        clip.stop();
        clip.preload(new LinkedHashMap<>());
        web.destroy();
        super.onDestroy();
    }

    // ---------- Oberfläche ----------

    private View webSide() {
        LinearLayout box = column();
        web = webView();
        box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(BG);
        bar.addView(button("Zum Spiel", v -> showGame(true)), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button("Diagnose kopieren", v -> copyDiagnosis()), new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(bar);
        backBar = bar;
        return box;
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        // Zugeklapptes Faltgerät oder geteilter Bildschirm: neu aufbauen, sonst wäre alles zu groß. Die Partie ist gespeichert.
        if (Screen.scale(c.smallestScreenWidthDp) < builtFor * 0.97f) recreate();
        else arrange(getResources().getConfiguration());
    }

    /** Quer bleibt die Karte kleiner. Ist die Höhe knapp, rückt „Pause“ in der Partie neben die Sanduhr. */
    private void arrange(android.content.res.Configuration c) {
        boolean wide = GameLayout.wide(c.screenWidthDp, c.screenHeightDp);
        songCard.limit(wide ? Math.max(dp(190), getResources().getDisplayMetrics().heightPixels * 48 / 100) : Integer.MAX_VALUE);
        ViewGroup.LayoutParams p = partyMode && !songBroken && (wide || trouble == null) ? beside : below;
        if (playPause.getLayoutParams() == p) return;
        ((ViewGroup) playPause.getParent()).removeView(playPause);
        if (p == beside) news.addView(playPause, p);
        else music.addView(playPause, 0, p);
    }

    private View gameSide() {
        LinearLayout stage = column(), box = column();
        stage.setClipChildren(false); // das Siegel ragt über die Karte hinaus
        partyView = new PartyView(this, partyHost);
        game = new GameLayout(this, stage, partyView.line, box);
        game.setBackground(new NeonBackground());
        game.setClickable(true); // Berührungen nicht an den Webplayer durchlassen
        songCard = new SongCard(this);
        stage.addView(songCard, new LinearLayout.LayoutParams(-1, 0, 1));
        status = text(20);
        status.setPadding(0, dp(16), 0, dp(16));
        glass = new HourGlass(this, prefs().getInt("glass", HourGlass.CHOICES[0]));
        glass.setOnClickListener(v -> askGlass());
        glass.onEnd = this::timeUp;
        news = new LinearLayout(this);
        news.setGravity(Gravity.CENTER_VERTICAL);
        news.addView(glass, new LinearLayout.LayoutParams(dp(96), dp(64)));
        news.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        stage.addView(news, new LinearLayout.LayoutParams(-1, -2));
        // Ohne die Erlaubnis würde die Karte erkannt, aber kein Song starten
        Button scan = button("Karte scannen", v -> {
            if (missingSteps() > 0) askToReturn();
            else scan();
        });
        Button random = button("Zufallskarte", v -> {
            if (missingSteps() > 0) askToReturn();
            else drawCard();
        });
        style(random, Color.TRANSPARENT, SongCard.YELLOW, TEXT);
        edition = button("", v -> askEdition(() -> { }));
        style(edition, Color.TRANSPARENT, SongCard.LIME, TEXT);
        edition.setSingleLine();
        edition.setMinHeight(dp(56)); // setSingleLine setzt sie zurück
        edition.setEllipsize(TextUtils.TruncateAt.END);
        describeEdition();
        style(scan, SongCard.YELLOW, SongCard.PINK, BG);
        scan.setTextSize(22);
        scan.setMinHeight(dp(96));
        services = new Spinner(this, Spinner.MODE_DIALOG); // als Aufklappliste bricht Android lange Namen nicht um
        services.setPrompt("Womit spielt die Musik?");
        services.setMinimumHeight(dp(56));
        services.setContentDescription("Musikdienst");
        services.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos < offered.size()) choose(offered.get(pos));
                else explainSpotify();
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        playPause = button("Pause", v -> {
            if (clipMode()) {
                if (clip.active()) {
                    clip.toggle();
                    showClip();
                } else startClip();
            } else if (service == Service.QOBUZ_WEB) js("window.__kd && __kd." + (playing ? "pause()" : "resume()"), null);
            else {
                handler.removeCallbacks(checkBackground); // selbst pausiert ist kein Ausfall
                if (playing) hush();
                else {
                    handler.removeCallbacks(insist);
                    mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
                }
            }
        });
        reveal = button("Auflösen", v -> showSolution(!songCard.open()));
        show(playPause, false);
        show(reveal, false);
        style(playPause, Color.TRANSPARENT, SongCard.CYAN, TEXT);
        style(reveal, Color.TRANSPARENT, SongCard.PINK, TEXT);
        for (Button b : new Button[] {playPause, reveal}) b.setMinHeight(dp(68));
        music = row(playPause, reveal);
        stage.addView(music);
        solve = button("ⓘ Grund und Lösung", v -> explain(trouble));
        style(solve, Color.TRANSPARENT, SongCard.ORANGE, TEXT);
        solve.setTextSize(15);
        solve.setMinHeight(dp(56));
        stage.addView(solve, new LinearLayout.LayoutParams(-1, -2));
        show(solve, false);
        below = playPause.getLayoutParams();
        partyView.setVisibility(View.GONE);
        partyView.line.setVisibility(View.GONE);
        box.addView(partyView, new LinearLayout.LayoutParams(-1, -2));
        updateButton = button("", v -> {
            if (meme == null) update.offer(this);
            else openTones();
        });
        style(updateButton, Color.TRANSPARENT, SongCard.LIME, TEXT);
        show(updateButton, meme != null);
        if (meme != null) updateButton.setText("🔊 O-Töne");
        box.addView(updateButton, new LinearLayout.LayoutParams(-1, -2));
        box.addView(scan, new LinearLayout.LayoutParams(-1, -2));
        View randomRow = row(random, edition);
        box.addView(randomRow);
        party = Party.load(prefs().getString("party", ""));
        partyButton = button("", v -> openParty());
        style(partyButton, Color.TRANSPARENT, SongCard.PINK, TEXT);
        labelParty();
        LinearLayout partyRow = new LinearLayout(this);
        partyRow.setBaselineAligned(false);
        partyRow.addView(partyButton, new LinearLayout.LayoutParams(0, -2, 1));
        Button ideas = button("Ideen", v -> Ideas.open(this, prefs()));
        style(ideas, Color.TRANSPARENT, SongCard.ORANGE, TEXT);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.setMarginStart(dp(8));
        partyRow.addView(ideas, gap);
        box.addView(partyRow, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.addView(services, new LinearLayout.LayoutParams(0, -2, 1));
        bottom.addView(button("Anleitung", v -> askHelp()), new LinearLayout.LayoutParams(-2, -2));
        box.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
        openQobuz = button("Qobuz öffnen", v -> askShowQobuz());
        setup = button("Titel verdecken erlauben", v -> askToReturn());
        soloViews = new View[] {scan, randomRow, partyRow, bottom};
        for (Button b : new Button[] {openQobuz, setup}) box.addView(b, new LinearLayout.LayoutParams(-1, -2));
        arrange(getResources().getConfiguration());
        return game;
    }

    // ---------- Partie mit Punkten ----------

    private final PartyHost partyHost = new PartyHost();

    private final class PartyHost implements PartyView.Host {
        @Override public boolean drawSong() {
            if (missingSteps() > 0) {
                askToReturn();
                return false;
            }
            prefs().edit().putBoolean("scanned", false).apply();
            drawCard();
            party.song(card.optString(0) + "/" + card.optInt(1), card.optInt(4));
            show(reveal, false);
            return true;
        }

        @Override public void scan() {
            if (missingSteps() > 0) askToReturn();
            else MainActivity.this.scan();
        }

        @Override public boolean scanned() { return prefs().getBoolean("scanned", false); }
        @Override public int drawYear() { return cards.get(deck.drawSilent(songs.keySet(), party.current())).optInt(4); }
        @Override public boolean songBroken() { return songBroken; }
        @Override public void flipCard(boolean open) {
            showSolution(open);
            if (open) songCard.judge(verdict(), true);
            if (open && meme != null) handler.postDelayed(() -> {
                if (party != null && party.phase == Party.Phase.RESULT) react(party.winner == party.turn ? Meme.RIGHT : party.winner >= 0 ? Meme.VETO : Meme.WRONG);
            }, 1300); // erst die Karte, dann der Gag
        }

        @Override public void changed() {
            if (party == null) return;
            if (party.phase != Party.Phase.PLACE) glass.stop();
            if (meme != null && party.phase != Party.Phase.RESULT) meme.clear();
            if (meme != null && party.phase == Party.Phase.OVER) meme.sound("cena");
            if ((party.phase == Party.Phase.TURN || party.phase == Party.Phase.OVER) && card != null) { // nächste Person oder Siegerehrung: Karte wieder verdecken
                if (service != Service.CLIP && fallback == null) showSolution(false); // ganzer Song läuft weiter bis zum nächsten Lied
                else {
                    reset();
                    status.setText("");
                }
            }
            prefs().edit().putString("party", party.save()).apply();
            if (updateButton != null) labelUpdate();
            preload(); // passend zu denen, die als Nächste dran sind
        }

        @Override public String hits() { return deck.shortLabel(); }
        @Override public void chooseProfile(Party.Player p) {
            askProfile(p.name, p, () -> {
                changed();
                partyView.refresh();
            });
        }

        @Override public void chooseHits() { askEdition(partyView::refresh); }
        @Override public void leave() { leaveParty(); }
        @Override public void askDelete() { askDeleteParty(); }

        @Override public void newParty() {
            leaveParty();
            askPlayers();
        }
    }

    private void react(String when) {
        if (party == null) return;
        Map<String, String> names = new LinkedHashMap<>();
        names.put("name", party.current().name);
        names.put("sieger", party.winner < 0 ? "" : party.players.get(party.winner).name);
        names.put("jahr", String.valueOf(party.year));
        meme.react(when, names);
    }

    private int verdict() {
        return party.winner == party.turn ? SongCard.RIGHT : party.winner >= 0 ? SongCard.VETO : SongCard.WRONG;
    }

    private void labelParty() {
        partyButton.setText(party == null || party.phase == Party.Phase.OVER ? "Partie mit Punkten" : "Partie fortsetzen");
    }

    private void openParty() {
        if (party == null) {
            askPlayers();
            return;
        }
        if (party.phase == Party.Phase.OVER) {
            new AlertDialog.Builder(this)
                    .setTitle("Eure letzte Partie ist zu Ende")
                    .setMessage("Ihr könnt mit denselben Karten weiterspielen: Alle brauchen dann fünf Karten mehr zum Sieg.")
                    .setPositiveButton("Neue Partie", (d, w) -> askPlayers())
                    .setNegativeButton("Weiterspielen", (d, w) -> {
                        party.goOn();
                        enterParty();
                    })
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Partie läuft noch")
                .setPositiveButton("Fortsetzen", (d, w) -> enterParty())
                .setNegativeButton("Neue Partie", (d, w) -> askPlayers())
                .setNeutralButton("Löschen", (d, w) -> askDeleteParty())
                .show();
    }

    private void askDeleteParty() {
        new AlertDialog.Builder(this)
                .setTitle("Partie löschen?")
                .setMessage("Alle Karten und Münzen dieser Partie sind dann weg.")
                .setPositiveButton("Löschen", (d, w) -> {
                    party = null;
                    prefs().edit().remove("party").apply();
                    leaveParty();
                    status.setText("Die Partie ist gelöscht.");
                })
                .setNegativeButton("Behalten", null)
                .show();
    }

    private void askPlayers() {
        LinearLayout list = column();
        list.setPadding(dp(20), dp(8), dp(20), 0);
        TextView info = text(16);
        info.setGravity(Gravity.START);
        info.setPadding(0, dp(8), 0, dp(8));
        info.setText("Alle bekommen eine Startkarte und zwei Münzen. Wer dran ist, spielt ein Zufallslied ab oder scannt eine eigene Karte. Wer zuerst zehn Karten hat (oder so viele, wie im Profil steht), gewinnt. Die Runde wird noch zu Ende gespielt, damit alle gleich oft dran waren und nachziehen können. Danach könnt ihr aufhören oder weiterspielen. Legt das Handy in die Mitte: Wer Veto einlegen will, haut zuerst auf das eigene Farbfeld. Veto oder ein anderes Lied kosten eine Münze. Eine Münze gibt es, wenn du Titel und Interpret weißt.\n\nFür faire Runden: Tippe neben dem Namen auf „Profil“. Dort wählst du Musikrichtungen und Generation oder stellst selbst ein, welche Lieder kommen und wie viele Karten zum Sieg reichen.");
        Button hits = button("♫ Lieder: " + deck.shortLabel(), null);
        hits.setOnClickListener(v -> askEdition(() -> hits.setText("♫ Lieder: " + deck.shortLabel())));
        style(hits, Color.TRANSPARENT, SongCard.LIME, TEXT);
        list.addView(hits, new LinearLayout.LayoutParams(-1, -2));
        list.addView(info);
        LinearLayout names = column();
        list.addView(names);
        String[] last = prefs().getString("names", "").split("\n"), ages = prefs().getString("generations", "").split("\n", -1), goals = prefs().getString("goals", "").split("\n");
        for (int i = 0; i < Math.max(2, last.length); i++) {
            Party.Player p = new Party.Player("");
            if (i < ages.length) p.filter = Filter.of(ages[i]);
            if (i < goals.length && !goals[i].isEmpty()) p.goal = Integer.parseInt(goals[i]);
            addName(names, i < last.length ? last[i] : "", p);
        }
        Button more = button("+ Person dazu", v -> addName(names, "", new Party.Player("")).requestFocus());
        list.addView(more, new LinearLayout.LayoutParams(-1, -2));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Wer spielt mit?")
                .setView(scroll)
                .setPositiveButton("Los geht’s", null)
                .setNegativeButton("Abbrechen", null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<String> chosen = new ArrayList<>(), filters = new ArrayList<>(), aims = new ArrayList<>();
            List<Party.Player> profiles = new ArrayList<>();
            for (int i = 0; i < names.getChildCount(); i++) {
                String n = ((EditText) ((ViewGroup) names.getChildAt(i)).getChildAt(0)).getText().toString().trim();
                if (n.isEmpty()) continue;
                chosen.add(n);
                Party.Player p = (Party.Player) names.getChildAt(i).getTag();
                profiles.add(p);
                filters.add(p.filter.toString());
                aims.add("" + p.goal);
            }
            if (chosen.size() < 2) {
                Toast.makeText(this, "Trage mindestens zwei Namen ein.", Toast.LENGTH_LONG).show();
                return;
            }
            List<Integer> years = new ArrayList<>();
            for (Party.Player p : profiles) years.add(cards.get(deck.drawSilent(songs.keySet(), p)).optInt(4));
            party = Party.start(chosen, years);
            for (int i = 0; i < profiles.size(); i++) {
                party.players.get(i).filter = profiles.get(i).filter;
                party.players.get(i).goal = profiles.get(i).goal;
            }
            prefs().edit().putString("names", String.join("\n", chosen)).putString("generations", String.join("\n", filters)).putString("goals", String.join("\n", aims)).putString("party", party.save()).apply();
            dialog.dismiss();
            enterParty();
        });
    }

    /** Eine Zeile: Name und Spielprofil (steht als Tag an der Zeile, ohne Namen). */
    private EditText addName(LinearLayout names, String name, Party.Player profile) {
        EditText e = new EditText(this);
        e.setHint("Name " + (names.getChildCount() + 1));
        e.setText(name);
        e.setTextSize(18);
        e.setSingleLine();
        e.setMinHeight(dp(48));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(14)});
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setTag(profile);
        line.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        Button age = button(profile.filter.button(), null);
        age.setOnClickListener(v -> askProfile(e.getText().toString().trim(), profile, () -> age.setText(profile.filter.button())));
        style(age, Color.TRANSPARENT, SongCard.VIOLET, TEXT);
        line.addView(age, new LinearLayout.LayoutParams(-2, -2));
        names.addView(line, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private void askGeneration(Filter now, java.util.function.Consumer<Filter> done) {
        Filter[] all = Filter.PRESETS;
        String[] items = new String[all.length];
        for (int i = 0; i < all.length; i++) items[i] = all[i].label + (all[i].born.isEmpty() ? "" : " (" + all[i].born + ")") + "\n" + all[i].songs();
        new AlertDialog.Builder(this)
                .setTitle("Welche Generation?")
                .setSingleChoiceItems(items, java.util.Arrays.asList(all).indexOf(now), (d, i) -> {
                    d.dismiss();
                    done.accept(all[i]);
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    /** Karten bis zum Sieg und welche Lieder kommen: Generation wählen oder die Regler schieben. */
    private void askProfile(String name, Party.Player p, Runnable done) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), 0);
        TextView goalText = text(16), fromText = text(16), toText = text(16), gapText = text(16), count = text(16);
        // Wer schon Karten hat, braucht mindestens noch eine. Wer am Ziel ist, bleibt es.
        int least = p.done() ? p.goal : Math.max(Party.LEAST_GOAL, p.years.size() + 1);
        // Zählt ab null: Mit setMin rechnet Android 8 beim Schieben falsch.
        SeekBar goal = slider(box, goalText, Math.max(Party.MOST_GOAL, least) - least, p.goal - least);
        goal.setEnabled(!p.done());
        Button generation = button("", null);
        style(generation, Color.TRANSPARENT, SongCard.VIOLET, TEXT);
        box.addView(generation, new LinearLayout.LayoutParams(-1, -2));
        Button genre = button("", null);
        style(genre, Color.TRANSPARENT, SongCard.LIME, TEXT);
        box.addView(genre, new LinearLayout.LayoutParams(-1, -2));
        int steps = (Filter.LAST - Filter.FIRST) / Filter.STEP;
        SeekBar from = slider(box, fromText, steps, 0), to = slider(box, toText, steps, steps), gap = slider(box, gapText, Filter.MOST_GAP, 0);
        CheckBox easy = new CheckBox(this);
        easy.setText("Nur sehr bekannte Hits");
        easy.setTextSize(16);
        easy.setTextColor(TEXT);
        easy.setMinHeight(dp(48));
        box.addView(easy);
        count.setPadding(0, dp(8), 0, 0);
        box.addView(count);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(name.isEmpty() ? "Spielprofil" : "Spielprofil: " + name)
                .setView(scroll)
                .setPositiveButton("Fertig", null)
                .setNegativeButton("Abbrechen", null)
                .show();
        Filter[] chosen = {p.filter};
        boolean[] setting = {false}; // Die Regler folgen gerade der Generation
        Runnable show = () -> {
            Filter f = chosen[0];
            goalText.setText("Karten bis zum Sieg: " + (least + goal.getProgress()));
            generation.setText(f.isOwn() ? "Eigene Lieder-Auswahl" : f == Filter.ALL ? "Generation wählen" : f.label);
            genre.setText("♫ Musikrichtung: " + (f.genres.isEmpty() ? "alle" : Genre.all(f.genres)));
            fromText.setText(f.from == Filter.FIRST ? "Älteste Lieder: egal" : "Älteste Lieder: ab " + f.from);
            toText.setText(f.to == Filter.LAST ? "Neueste Lieder: egal" : "Neueste Lieder: bis " + f.to);
            gapText.setText(f.gap == 0 ? "Abstand zwischen den Karten: egal" : "Abstand zwischen den Karten: möglichst " + f.gap + (f.gap == 1 ? " Jahr" : " Jahre"));
            goal.setContentDescription(goalText.getText());
            from.setContentDescription(fromText.getText());
            to.setContentDescription(toText.getText());
            gap.setContentDescription(gapText.getText());
            int n = deck.count(songs.keySet(), f);
            count.setText((n == 1 ? "1 Lied passt" : n + " Lieder passen") + (n < 30 ? ". Das sind wenige, sie wiederholen sich bald." : "."));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(n > 0);
        };
        Runnable moved = () -> {
            if (setting[0]) return;
            chosen[0] = Filter.own(Filter.FIRST + from.getProgress() * Filter.STEP, Filter.FIRST + to.getProgress() * Filter.STEP, gap.getProgress(), easy.isChecked(), chosen[0].genres);
            show.run();
        };
        java.util.function.Consumer<Filter> preset = f -> {
            setting[0] = true;
            from.setProgress((f.from - Filter.FIRST) / Filter.STEP);
            to.setProgress((f.to - Filter.FIRST) / Filter.STEP);
            gap.setProgress(f.gap);
            easy.setChecked(f.easy);
            setting[0] = false;
            chosen[0] = f;
            show.run();
        };
        preset.accept(p.filter);
        SeekBar.OnSeekBarChangeListener slide = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int value, boolean user) {
                if (setting[0]) return;
                if (s == goal) {
                    show.run();
                    return;
                }
                // Mindestens zehn Jahre dazwischen: Ein Regler schiebt den anderen mit.
                if (s == from && value > steps - 2) from.setProgress(steps - 2);
                else if (s == to && value < 2) to.setProgress(2);
                else if (s == from && to.getProgress() < value + 2) to.setProgress(value + 2);
                else if (s == to && from.getProgress() > value - 2) from.setProgress(value - 2);
                moved.run();
            }

            @Override public void onStartTrackingTouch(SeekBar s) { }

            @Override public void onStopTrackingTouch(SeekBar s) { }
        };
        for (SeekBar s : new SeekBar[] {goal, from, to, gap}) s.setOnSeekBarChangeListener(slide);
        easy.setOnCheckedChangeListener((b, on) -> moved.run());
        generation.setOnClickListener(v -> askGeneration(chosen[0], f -> preset.accept(f.with(chosen[0].genres))));
        genre.setOnClickListener(v -> askGenres(chosen[0], preset));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialog.dismiss();
            p.filter = chosen[0];
            p.goal = least + goal.getProgress();
            done.run();
        });
    }

    /** Mehrere Musikrichtungen ankreuzen; keine heißt alle. */
    private void askGenres(Filter now, java.util.function.Consumer<Filter> done) {
        String[] letters = Genre.NAMES.keySet().toArray(new String[0]), names = new String[letters.length];
        boolean[] on = new boolean[letters.length];
        for (int i = 0; i < letters.length; i++) {
            names[i] = Genre.NAMES.get(letters[i]) + " (" + deck.count(songs.keySet(), Filter.ALL.with(letters[i])) + ")";
            on[i] = now.genres.contains(letters[i]);
        }
        new AlertDialog.Builder(this)
                .setTitle("Welche Musikrichtungen? (keine = alle)")
                .setMultiChoiceItems(names, on, (d, i, checked) -> on[i] = checked)
                .setPositiveButton("Fertig", (d, w) -> {
                    StringBuilder s = new StringBuilder();
                    for (int i = 0; i < on.length; i++) if (on[i]) s.append(letters[i]);
                    done.accept(now.with(s.toString()));
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private SeekBar slider(LinearLayout box, TextView label, int max, int value) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(value);
        label.setPadding(0, dp(8), 0, 0);
        box.addView(label);
        box.addView(s, new LinearLayout.LayoutParams(-1, dp(48)));
        return s;
    }

    private void enterParty() {
        partyMode = true;
        labelUpdate();
        reset();
        status.setText("");
        for (View v : soloViews) v.setVisibility(View.GONE);
        partyView.setVisibility(View.VISIBLE);
        partyView.line.setVisibility(View.VISIBLE);
        arrange(getResources().getConfiguration());
        game.toTop();
        party.restartRound();
        JSONArray running = cards.get(party.card);
        if (running != null) { // schon gelegt: gleiches Lied noch einmal
            play(running);
            show(reveal, false);
            showSolution(party.phase == Party.Phase.RESULT);
            if (party.phase == Party.Phase.RESULT) songCard.judge(verdict(), false);
        }
        partyView.show(party);
    }

    private void leaveParty() {
        partyMode = false;
        reset();
        partyView.setVisibility(View.GONE);
        partyView.line.setVisibility(View.GONE);
        arrange(getResources().getConfiguration());
        game.toTop();
        for (View v : soloViews) v.setVisibility(View.VISIBLE);
        labelParty();
        status.setText("Scanne eine Karte oder zieh eine Zufallskarte.");
        labelUpdate();
        offerUpdate();
    }

    private void askGlass() {
        String[] names = new String[HourGlass.CHOICES.length];
        int now = 0;
        for (int i = 0; i < names.length; i++) {
            names[i] = HourGlass.CHOICES[i] == 0 ? "Ohne Sanduhr" : HourGlass.CHOICES[i] + " Sekunden";
            if (HourGlass.CHOICES[i] == glass.seconds()) now = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Zeit zum Raten")
                .setSingleChoiceItems(names, now, (d, i) -> {
                    glass.choose(HourGlass.CHOICES[i]);
                    prefs().edit().putInt("glass", HourGlass.CHOICES[i]).apply();
                    if (songCard.open() || partyMode && party.phase != Party.Phase.PLACE) glass.stop();
                    d.dismiss();
                })
                .show();
    }

    /** Zeigt den Musikzustand auf der Karte; mit dem ersten Ton läuft die Sanduhr los. */
    private void dance(boolean on) {
        songCard.play(on);
        if (on && !songCard.open()) glass.begin();
    }

    private void showSolution(boolean show) {
        if (show) glass.stop();
        songCard.flip(show);
        reveal.setText(show ? "Verdecken" : "Auflösen");
    }

    private void describeEdition() {
        edition.setText(deck.shortLabel());
        edition.setContentDescription("Zufallskarten aus: " + deck.label() + ". Ändern");
    }

    /** Ein Spiel wählen und beliebig viele Erweiterungen dazu. */
    private void askEdition(Runnable done) {
        LinearLayout list = column();
        list.setPadding(dp(20), dp(8), dp(20), 0);
        list.addView(heading("Spiel (Erweiterungen weiter unten)"));
        RadioGroup games = new RadioGroup(this);
        Map<String, String> choices = new LinkedHashMap<>();
        choices.put(Deck.ALL, "Alles gemischt");
        choices.putAll(Deck.GAMES);
        choices.put(Deck.NONE, "Kein Spiel, nur Erweiterungen");
        for (Map.Entry<String, String> e : choices.entrySet()) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            option(b, e);
            games.addView(b, new RadioGroup.LayoutParams(-1, -2));
            if (e.getKey().equals(deck.game)) games.check(b.getId());
        }
        list.addView(games);
        ScrollView scroll = new ScrollView(this); // alles zusammen, sonst bleibt quer kein Platz für die Spiele
        scroll.addView(list);
        scroll.setScrollbarFadingEnabled(false);
        list.addView(heading("Erweiterungen dazu"));
        List<CheckBox> extras = new ArrayList<>();
        for (Map.Entry<String, String> e : Deck.EXTRAS.entrySet()) {
            CheckBox b = new CheckBox(this);
            option(b, e);
            b.setChecked(deck.extras.contains(e.getKey()));
            extras.add(b);
            list.addView(b, new LinearLayout.LayoutParams(-1, -2));
        }
        RadioGroup.OnCheckedChangeListener extrasUseful = (g, id) -> {
            boolean all = Deck.ALL.equals(g.findViewById(id).getTag()); // dann sind sie schon dabei
            for (CheckBox b : extras) {
                b.setEnabled(!all);
                b.setAlpha(all ? 0.4f : 1);
            }
        };
        games.setOnCheckedChangeListener(extrasUseful);
        extrasUseful.onCheckedChanged(games, games.getCheckedRadioButtonId());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Woraus soll ich ziehen?")
                .setView(scroll)
                .setPositiveButton("Fertig", null)
                .setNegativeButton("Abbrechen", null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String game = (String) games.findViewById(games.getCheckedRadioButtonId()).getTag();
            Set<String> chosen = new HashSet<>();
            for (CheckBox b : extras) if (b.isChecked()) chosen.add((String) b.getTag());
            if (Deck.NONE.equals(game) && chosen.isEmpty()) {
                Toast.makeText(this, "Wähle ein Spiel oder eine Erweiterung.", Toast.LENGTH_LONG).show();
                return;
            }
            deck.choose(game, chosen);
            describeEdition();
            preload();
            dialog.dismiss();
            done.run();
        });
    }

    private void option(CompoundButton b, Map.Entry<String, String> e) {
        b.setText(e.getValue());
        b.setTag(e.getKey());
        b.setTextSize(18);
        b.setTextColor(TEXT);
        b.setMinHeight(dp(56));
    }

    private TextView heading(String s) {
        TextView t = text(16);
        t.setText(s);
        t.setTextColor(SongCard.YELLOW);
        t.setGravity(Gravity.START);
        t.setPadding(0, dp(12), 0, dp(4));
        return t;
    }

    private void askHelp() {
        String[] titles;
        try {
            JSONArray chapters = HelpActivity.chapters(this);
            titles = new String[chapters.length()];
            for (int i = 0; i < titles.length; i++) titles[i] = (i + 1) + ". " + chapters.getJSONObject(i).getString("titel");
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
        new AlertDialog.Builder(this)
                .setTitle("Anleitung (Version " + Update.installed(this).versionName + ")")
                .setItems(titles, (d, which) -> {
                    if (clip.playing()) { // das Video hat eigenen Ton
                        clip.toggle();
                        showClip();
                    }
                    startActivity(new Intent(this, HelpActivity.class).putExtra(HelpActivity.CHAPTER, which));
                })
                .setPositiveButton(BuildConfig.MEMES ? null : "Nach Update suchen", (d, w) -> askForUpdate())
                .show();
    }

    private void askShowQobuz() {
        if (card == null || fallback != null) { // kein Titel zu sehen
            showGame(false);
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage("Achtung: Dort ist der aktuelle Titel zu sehen.")
                .setPositiveButton("Trotzdem öffnen", (d, w) -> showGame(false))
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void showGame(boolean game) {
        cover.setVisibility(game ? View.VISIBLE : View.GONE);
        // Verdeckte Webseite auch für Vorlesehilfen ausblenden, sonst verraten sie den Titel
        web.setImportantForAccessibility(game
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        backBar.setImportantForAccessibility(game
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(int sp) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(24));
        return t;
    }

    /** Zwei Knöpfe nebeneinander; ist nur einer sichtbar, nimmt er die ganze Breite. */
    private LinearLayout row(Button a, Button b) {
        LinearLayout l = new LinearLayout(this);
        l.setBaselineAligned(false);
        for (Button x : new Button[] {a, b}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(4), 0, dp(4), 0);
            l.addView(x, p);
        }
        return l;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        style(b, Color.TRANSPARENT, SongCard.VIOLET, TEXT);
        b.setOnClickListener(l);
        return b;
    }

    /** Gefüllt mit Farbverlauf von fill nach line, oder blass in line mit kräftigem Rand. */
    static void style(Button b, int fill, int line, int ink) {
        float d = b.getResources().getDisplayMetrics().density;
        int pale = line == Color.TRANSPARENT ? 0x33000000 : line & 0xFFFFFF | 0x4D000000; // 30 % der Randfarbe
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                fill == Color.TRANSPARENT ? new int[] {pale, pale} : new int[] {fill, line});
        shape.setCornerRadius(40 * d);
        if (fill == Color.TRANSPARENT) shape.setStroke(Math.round(2 * d), line);
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(40 * d);
        mask.setColor(Color.WHITE);
        b.setTextColor(ink);
        b.setTextSize(17);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setMinHeight(Math.round(56 * d));
        b.setStateListAnimator(null);
        int side = Math.round(18 * d);
        b.setBackground(new InsetDrawable(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), shape, mask), 0, Math.round(5 * d), 0, Math.round(5 * d)));
        int high = Math.round(9 * d); // Luft, falls der Text zwei Zeilen braucht
        b.setPadding(side, high, side, high);
    }

    /** Knöpfe nur zeigen, wenn sie etwas bewirken. */
    private void show(Button b, boolean usable) {
        b.setEnabled(usable);
        b.setVisibility(usable ? View.VISIBLE : View.GONE);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------- Spiel ----------

    private void scan() {
        prefs().edit().putBoolean("scanParty", partyMode).apply();
        if (!partyMode || party.phase == Party.Phase.TURN) { // sonst läuft das Lied weiter, falls niemand scannt
            stopMusic();
            glass.stop();
        }
        ScanOptions o = new ScanOptions();
        o.setCaptureActivity(ScanActivity.class);
        o.setOrientationLocked(false);
        o.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        o.setBeepEnabled(false);
        o.setPrompt("QR-Code der Karte ins Bild halten");
        // Die Karten haben teils helle Codes auf dunklem Grund: beide Varianten lesen
        o.addExtra(Intents.Scan.SCAN_TYPE, Intents.Scan.MIXED_SCAN);
        scanner.launch(o);
    }

    /** Die nächsten Zufallslieder schon laden, damit sie ohne Pause starten. Geht nur bei Hörproben. */
    private void preload() {
        Map<Long, String> next = new LinkedHashMap<>();
        List<Party.Player> turns = new ArrayList<>();
        for (int i = 0; i < ahead; i++) turns.add(partyMode ? party.players.get((party.turn + i) % party.players.size()) : null);
        if (service == Service.CLIP) for (String key : deck.upcoming(songs.keySet(), turns)) {
            JSONArray song = songs.get(key);
            next.put(song.optLong(2), song.optString(3));
        }
        clip.preload(next);
    }

    private void drawCard() {
        reset();
        play(cards.get(deck.draw(songs.keySet(), k -> clip.loaded(songs.get(k).optLong(2)), partyMode ? party.current() : null)));
        preload();
    }

    private void reset() {
        songBroken = false;
        clearTrouble();
        card = null;
        fallback = null;
        scannedAt = SystemClock.uptimeMillis();
        pending = null;
        stopMusic();
        showSolution(false);
        glass.ready();
        show(reveal, false);
        show(playPause, false);
    }

    private void onScanned(String content) {
        if (!partyMode || party.phase == Party.Phase.TURN) reset();
        CardCode code = CardCode.parse(content);
        if (code == null) {
            trouble(Trouble.noCode());
            return;
        }
        JSONArray found = cards.get(code.edition + "/" + code.number);
        if (found == null) {
            trouble(Trouble.unknownCard(code.number, code.edition));
            return;
        }
        if (partyMode) playInParty(found);
        else play(found);
    }

    /** Eigene Karte statt Zufallslied. Wird damit ein laufendes Lied getauscht, kostet das wie sonst eine Münze. */
    private void playInParty(JSONArray found) {
        boolean swap = party.phase == Party.Phase.PLACE, free = songBroken;
        if (!swap && party.phase != Party.Phase.TURN || swap && !free && !party.canSkip()) return;
        reset();
        String key = found.optString(0) + "/" + found.optInt(1);
        deck.seen(key);
        prefs().edit().putBoolean("scanned", true).apply();
        party.song(key, found.optInt(4));
        if (swap && !free) party.paySkip();
        play(found);
        show(reveal, false);
        partyHost.changed();
        partyView.refresh();
    }

    private void play(JSONArray next) {
        card = next;
        songCard.set(card.optString(2), card.optString(3), card.optString(4), card.optInt(1), originals.get(card.optString(0) + "/" + card.optInt(1)));
        show(reveal, true);
        status.setText("Song wird gesucht …");
        if (service == Service.CLIP) {
            startClip();
            return;
        }
        if (service.isApp()) {
            playExternal(card.optString(2).replaceFirst(" feat\\. .*", ""), card.optString(3)); // Gäste verwirren manche App-Suche
            return;
        }
        String url = String.valueOf(web.getUrl());
        if (pageReady && !url.startsWith(HOME)) { // z. B. auf der Anmeldeseite stehen geblieben
            pageReady = false;
            web.loadUrl(HOME);
            loginNeeded = true;
        }
        if (loginNeeded) {
            useClip(Trouble.qobuzLogin());
            return;
        }
        pending = "__kd.play(" + JSONObject.quote(card.optString(2)) + ","
                + JSONObject.quote(card.optString(3)) + ")";
        startPending();
    }

    private boolean clipMode() {
        return service == Service.CLIP || fallback != null;
    }

    /** Der gewählte Dienst spielt den Song nicht: Damit das Spiel weitergeht, läuft die Hörprobe. */
    private void useClip(Trouble reason) {
        trouble(reason);
        fallback = reason.brief;
        pending = null;
        js("window.__kd && __kd.stop()", null);
        startClip();
    }

    private void startClip() {
        show(playPause, false);
        JSONArray song = songs.get(card.optString(0) + "/" + card.optInt(1));
        if (song == null) {
            trouble(Trouble.noClip());
            if (partyMode) {
                broken(true); // Tausch kostet dann nichts
                show(playPause, false);
            }
            return;
        }
        status.setText("Song wird geladen …");
        clip.play(song.optLong(2), song.optString(3), new Clip.Listener() {
            @Override public void started() {
                if (fallback == null) clearTrouble();
                if (songBroken) {
                    broken(false);
                }
                showClip();
            }
            @Override public void failed(String message) {
                Trouble t = online() ? Trouble.clipFailed() : Trouble.offline();
                trouble(t);
                status.setText(online() ? t.brief : message + " " + t.brief);
                songCard.play(false);
                broken(true);
                playPause.setText("Noch einmal versuchen");
                show(playPause, true);
            }
        });
    }

    /** Der Knopf zum Wiederholen ist breit und braucht eine eigene Zeile. */
    private void broken(boolean now) {
        songBroken = now;
        arrange(getResources().getConfiguration());
        partyView.refresh();
    }

    private void startPending() {
        if (!pageReady || pending == null) return;
        js(driver + "\n;" + pending, null);
        pending = null;
    }

    private void showStatus(String raw) {
        if (raw == null || "null".equals(raw)) {
            // Seite lädt nicht (kein Netz, Sperre, Umleitung)
            if (card != null && fallback == null && SystemClock.uptimeMillis() - scannedAt > 10000) useClip(online() ? Trouble.qobuzSilent() : Trouble.offline());
            return;
        }
        JSONObject s;
        try {
            // evaluateJavascript liefert den zurückgegebenen JSON-Text noch einmal als JSON-String
            s = new JSONObject((String) new JSONTokener(raw).nextValue());
        } catch (JSONException | ClassCastException e) {
            return;
        }
        loginNeeded = s.optBoolean("login");
        if (card == null || fallback != null) return;
        playing = s.optBoolean("playing");
        dance(playing);
        playPause.setText(playing ? "Pause" : "Weiter");
        String state = s.optString("state");
        show(playPause, "done".equals(state));
        switch (state) {
            case "search": status.setText("Song wird gesucht …"); break;
            case "start": status.setText("Song wird gestartet …"); break;
            case "done": status.setText(playing ? "♪ Song läuft" : "Pausiert"); break;
            case "login": useClip(Trouble.qobuzLogin()); break;
            case "notfound": useClip(Trouble.qobuzMissing()); break;
            case "failed": useClip(Trouble.qobuzFailed()); break;
            default: break;
        }
    }

    private void showClip() {
        if (!clip.active()) return;
        playing = clip.playing();
        dance(playing);
        show(playPause, true);
        playPause.setText(playing ? "Pause" : "Abspielen");
        boolean mute = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
        if (playing && mute) mute();
        else if (muted) unmute();
        status.setText(playing && mute ? "Song läuft, aber die Medienlautstärke ist auf 0. Drücke die Lauter-Taste."
                : !playing ? (songCard.open() ? (partyMode ? "" : "Bereit für die nächste Karte?") : partyMode ? "„Abspielen“ wiederholt das Lied." : "Raten! Danach „Auflösen“ antippen.")
                : fallback == null ? "♪ Song läuft" : "♪ Hörprobe läuft");
        if (fallback != null && !muted) solve.setText("ⓘ " + fallback + " Was tun?");
    }

    // ---------- Andere Musik-Apps ----------

    private SharedPreferences prefs() {
        return getSharedPreferences("app", MODE_PRIVATE);
    }

    /** Nur Dienste, die auf diesem Handy von selbst starten; ohne eigene Wahl die Hörprobe. */
    private void fillServices() {
        offered.clear();
        for (Service s : Service.values()) if (s.available(this)) offered.add(s);
        Service saved = null;
        try {
            saved = Service.valueOf(prefs().getString("service", ""));
        } catch (IllegalArgumentException ignored) { }
        service = saved != null && offered.contains(saved) && saved.available(this) ? saved : Service.CLIP;
        for (Service s : Service.values()) if (!offered.contains(s)) offered.add(s); // was nicht geht, ans Ende
        String[] names = new String[offered.size() + 1];
        names[offered.size()] = "ⓘ Warum kein Spotify?";
        for (int i = 0; i < offered.size(); i++) names[i] = "♫ " + offered.get(i).label + (offered.get(i).available(this) ? offered.get(i).isApp() ? offered.get(i) == Service.YTMUSIC ? " (ganze Songs, oft gratis)" : " (ganze Songs)" : "" : offered.get(i).missing(this) ? " (nicht installiert)" : " (startet nicht)");
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
            @Override public View getView(int i, View old, ViewGroup parent) {
                return whole(super.getView(i, old, parent), 15);
            }

            @Override public View getDropDownView(int i, View old, ViewGroup parent) {
                TextView t = text(17);
                t.setText(getItem(i));
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setMinHeight(dp(56));
                t.setPadding(dp(24), dp(6), dp(24), dp(6));
                return t;
            }

            /** Lange Namen brechen um, statt mit Pünktchen zu enden. */
            private View whole(View v, int size) {
                TextView t = (TextView) v;
                t.setSingleLine(false);
                t.setEllipsize(null);
                t.setTextSize(size);
                t.setMinHeight(dp(48));
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                return v;
            }
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        services.setAdapter(a);
        services.setSelection(offered.indexOf(service));
        showService();
    }

    private void choose(Service s) {
        if (s == service) return;
        if (!s.available(this)) {
            services.setSelection(offered.indexOf(service));
            if (s.missing(this)) askInstall(s);
            else new AlertDialog.Builder(this).setTitle(s.label)
                    .setMessage(new Trouble("", "Diese App erlaubt anderen Apps auf diesem Gerät nicht, ein Lied zu starten. Vielleicht ist sie veraltet.",
                            "Aktualisiere die App im Play Store.", "Wähle den Dienst hier noch einmal.", "Geht es weiter nicht, nimm die Hörprobe oder einen anderen Dienst.").text())
                    .setPositiveButton("OK", null).show();
            return;
        }
        stopMusic();
        glass.ready();
        service = s;
        misses.clear();
        preload();
        prefs().edit().putString("service", s.name()).apply();
        clearTrouble();
        card = null;
        fallback = null;
        showSolution(false);
        show(reveal, false);
        show(playPause, false);
        status.setText("");
        showService();
    }

    /** Knöpfe und Hinweis passend zum gewählten Dienst. */
    private void showService() {
        boolean web = service == Service.QOBUZ_WEB;
        int missing = missingSteps();
        openQobuz.setVisibility(web ? View.VISIBLE : View.GONE);
        ((View) this.web.getParent()).setVisibility(web ? View.VISIBLE : View.INVISIBLE); // sonst zeichnet er sich verdeckt ständig neu
        setup.setVisibility(missing > 0 || !partyMode && service.isApp() && !Settings.canDrawOverlays(this) ? View.VISIBLE : View.GONE);
        if (web && !webLoaded) {
            webLoaded = true;
            this.web.loadUrl(HOME);
        }
        // Nur einen früheren Hinweis ersetzen, keine Meldung zur letzten Karte
        if (status.length() > 0 && !status.getText().toString().equals(hint)) return;
        hint = web ? "Scanne eine Karte. Für ganze Songs vorher „Qobuz öffnen“ und mit E-Mail und Passwort anmelden."
                : missing > 0 ? service.label + " gewählt. Erlaube einmalig das Verdecken, dann scanne eine Karte."
                : service == Service.CLIP ? "Scanne eine Karte oder zieh eine Zufallskarte."
                : service.label + " ist bereit. Scanne eine Karte.";
        status.setText(hint);
    }

    private void explainSpotify() {
        services.setSelection(offered.indexOf(service));
        new AlertDialog.Builder(this)
                .setTitle("Warum kein Spotify?")
                .setMessage("Spotify erlaubt in seinen Regeln für Entwickler nicht, mit seiner Schnittstelle Spiele zu bauen, "
                        + "auch keine Musikquiz. Daran halten wir uns.\n\n"
                        + "Ohne diese Schnittstelle startete die Spotify-App im Test kein Lied von selbst.\n\n"
                        + "Kostenlos geht es mit der Hörprobe, oder mit ganzen Songs über YouTube Music (App installieren und mit Google-Konto anmelden).")
                .setPositiveButton("Verstanden", null)
                .show();
    }

    private void askInstall(Service s) {
        new AlertDialog.Builder(this)
                .setTitle(s.label)
                .setMessage("Installiere die App und melde dich dort an. "
                        + (s == Service.YTMUSIC ? "Auf vielen Handys geht das kostenlos, sonst spielt die Hörprobe. " : "Für ganze Songs brauchst du meist ein Abo. ")
                        + "Komm danach hierher zurück und wähle den Dienst noch einmal.")
                .setPositiveButton("Zum Play Store", (d, w) -> {
                    Uri page = Uri.parse("https://play.google.com/store/apps/details?id=" + s.pkg);
                    if (!launch(new Intent(Intent.ACTION_VIEW, page))) trouble(Trouble.noStore(s.label));
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    /** Seit Android 10 darf eine App nur mit dieser Erlaubnis von selbst wieder nach vorn kommen. */
    private boolean mayReturn() {
        return android.os.Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this);
    }

    private int missingSteps() {
        if (!service.isApp() || Settings.canDrawOverlays(this)) return 0;
        // Bis Android 9 geht es auch ohne, nur sieht man dann kurz den Titel: einmal fragen reicht
        return mayReturn() && prefs().getBoolean("coverAsked", false) ? 0 : 1;
    }

    // ---------- Störungen: immer mit Grund und Lösung ----------

    private void trouble(Trouble t) {
        trouble = t;
        muted = false;
        status.setText(t.brief);
        solve.setText("ⓘ Grund und Lösung");
        show(solve, true);
        arrange(getResources().getConfiguration());
    }

    private void clearTrouble() {
        trouble = null;
        muted = false;
        show(solve, false);
        arrange(getResources().getConfiguration());
    }

    private boolean muted;
    private Trouble covered; // Störung, die vor dem Stummschalten galt

    private void mute() {
        if (muted) return;
        covered = trouble;
        trouble(Trouble.mute());
        muted = true;
    }

    private void unmute() {
        Trouble before = covered;
        clearTrouble();
        if (before != null) trouble(before);
    }

    private void explain(Trouble t) {
        if (t == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(t.brief)
                .setMessage(t.text())
                .setNegativeButton("Schließen", null)
                .setNeutralButton("Bericht kopieren", (d, w) -> copy(report(t)));
        if (t.go != null) b.setPositiveButton(t.label, (d, w) -> t.go.run());
        b.show();
    }

    /** Zum Weiterschicken, wenn die Lösung nicht hilft. Ohne Titel, damit nichts verraten wird. */
    private String report(Trouble t) {
        return "Kartendreher " + Update.installed(this).versionName + "\nGerät: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + ", Android " + android.os.Build.VERSION.RELEASE + "\nMusikdienst: " + service.label
                + (service.isApp() ? " " + version(service.pkg) : "")
                + "\nMeldung: " + t.brief + (card == null ? "" : "\nKarte: " + card.optString(0) + "/" + card.optInt(1)) + "\nInternet: " + (online() ? "ja" : "nein");
    }

    private String version(String pkg) {
        try {
            return getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "(nicht installiert)";
        }
    }

    private boolean online() {
        return getSystemService(android.net.ConnectivityManager.class).getActiveNetwork() != null;
    }

    private void openApp(Service s) {
        Intent i = getPackageManager().getLaunchIntentForPackage(s.pkg);
        if (i == null || !launch(i)) launch(appSettings(s.pkg));
    }

    private void copy(String text) {
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Diagnose", text));
        Toast.makeText(this, "Kopiert. Du kannst es jetzt in eine Nachricht einfügen.", Toast.LENGTH_SHORT).show();
    }

    private void askToReturn() {
        prefs().edit().putBoolean("coverAsked", true).apply();
        new AlertDialog.Builder(this)
                .setTitle("Titel verdecken")
                .setMessage("Beim Starten öffnet sich im Hintergrund kurz die Musik-App. Damit dabei niemand den Titel sieht und der Kartendreher vorn bleibt, "
                        + "braucht er die Erlaubnis „Über anderen Apps einblenden“.")
                .setPositiveButton("Erlauben", (d, w) -> allowReturn())
                .setNegativeButton("Später", null)
                .show();
    }

    private void allowReturn() {
        if (launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())))) return;
        launch(appSettings(getPackageName()));
    }

    private static Intent appSettings(String pkg) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
    }

    private void mediaKey(int code) {
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    /** Fremde Musik-App anhalten. Hört sie nicht auf die Pause-Taste, nimmt ihr der Kartendreher den Ton weg. */
    private void hush() {
        mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
        handler.removeCallbacks(insist);
        handler.postDelayed(insist, 1200);
    }

    private final Runnable insist = () -> {
        if (!audio.isMusicActive()) return;
        android.media.AudioFocusRequest r = new android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).build();
        audio.requestAudioFocus(r);
        audio.abandonAudioFocusRequest(r);
    };

    /** Die Sanduhr ist durch: Musik aus. „Weiter“ spielt das Lied trotzdem noch weiter. */
    private void timeUp() {
        if (card == null) return;
        if (meme != null && partyMode) react(Meme.TIME);
        if (clipMode()) {
            if (clip.playing()) clip.toggle();
            showClip();
        } else if (service == Service.QOBUZ_WEB) js("window.__kd && __kd.pause()", null);
        else if (externalStarted && external == null) {
            handler.removeCallbacks(checkBackground); // selbst angehalten ist kein Ausfall
            hush();
            status.setText("Die Zeit ist um. „Weiter“ spielt das Lied weiter.");
        }
    }

    private void stopMusic() {
        songCard.play(false);
        cancelExternal();
        clip.stop();
        js("window.__kd && __kd.stop()", null);
        if (externalStarted) mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
        externalStarted = false;
    }

    private void playExternal(String artist, String title) {
        if (!mayReturn()) {
            // Der Kartendreher käme nicht zurück und der Titel bliebe stehen: dann lieber gar nicht starten
            trouble(Trouble.noReturn().with("Erlauben", this::allowReturn));
            askToReturn();
            return;
        }
        List<Route> routes = routes(artist, title);
        if (routes.isEmpty()) {
            useClip(Trouble.noLink(service));
            return;
        }
        status.setText("Song wird gestartet …");
        external = new Attempt(routes);
        handler.postDelayed(external, 80); // der neue Text soll schon auf dem Standbild stehen
    }

    /**
     * Legt ein Bild des Kartendrehers über alles, damit man die startende Musik-App und ihren Titel nicht sieht.
     * Es verschwindet mit der Rückkehr, spätestens drei Sekunden nach dem Ende des Starts (endExternal).
     */
    private void hide() {
        View me = getWindow().getDecorView();
        if (mask != null || !Settings.canDrawOverlays(this) || me.getWidth() == 0) return;
        Bitmap b = Bitmap.createBitmap(me.getWidth(), me.getHeight(), Bitmap.Config.ARGB_8888);
        me.draw(new android.graphics.Canvas(b));
        android.widget.ImageView still = new android.widget.ImageView(this);
        still.setImageBitmap(b);
        still.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
        int[] at = new int[2];
        me.getLocationOnScreen(at);
        FrameLayout all = new FrameLayout(this);
        all.setBackgroundColor(BG);
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(me.getWidth(), me.getHeight());
        place.leftMargin = at[0];
        place.topMargin = at[1];
        all.addView(still, place);
        // Dauert der Start zu lang, genügt ein Tippen
        long begin = SystemClock.uptimeMillis();
        all.setOnClickListener(v -> {
            if (SystemClock.uptimeMillis() - begin < 4000) return;
            if (external == null) uncover();
            else {
                handler.removeCallbacks(external);
                failExternal(Trouble.notStarted(service).with("App öffnen", () -> openApp(service)));
            }
        });
        android.graphics.Point screen = new android.graphics.Point();
        WindowManager windows = getSystemService(WindowManager.class);
        windows.getDefaultDisplay().getRealSize(screen);
        int size = Math.max(screen.x, screen.y); // reicht auch, wenn die Musik-App das Gerät dreht
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED;
        if (android.os.Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        try {
            windows.addView(all, p);
            mask = all;
        } catch (RuntimeException e) { // z. B. Erlaubnis gerade entzogen: dann ohne
            Log.w("Kartendreher", "Kein Standbild", e);
        }
    }

    private final Runnable uncover = this::uncover;

    private void uncover() {
        handler.removeCallbacks(uncover);
        if (mask != null) getSystemService(WindowManager.class).removeViewImmediate(mask);
        mask = null;
    }

    /** Ein Weg, das Lied in einer Musik-App zu starten. */
    private static final class Route {
        final Service app;
        final Intent intent;

        Route(Service app, Intent intent) {
            this.app = app;
            this.intent = intent;
        }
    }

    /** Der sicherste Weg zuerst: direkter Link, dann Androids Suchbefehl, zuletzt YouTube Music als Ersatz. */
    private List<Route> routes(String artist, String title) {
        JSONArray l = links.get(card.optString(0) + "/" + card.optInt(1));
        String video = l == null ? "" : l.optString(2);
        long track = l == null ? 0 : l.optLong(3);
        List<Route> all = new ArrayList<>();
        if (service == Service.DEEZER && track != 0) all.add(new Route(service, Service.deezer(track)));
        if (service != Service.YTMUSIC) all.add(new Route(service, service.playIntent(artist, title)));
        if (!video.isEmpty() && Service.YTMUSIC.available(this)) {
            // Hat die gewählte App schon zweimal nichts gestartet, nicht bei jeder Karte wieder auf sie warten
            if (misses.getOrDefault(service, 0) >= 2) all.clear();
            all.add(new Route(Service.YTMUSIC, Service.youtube(video)));
        }
        return all;
    }

    /** Startet den Song in der Musik-App, bei Bedarf auf mehreren Wegen nacheinander. */
    private final class Attempt implements Runnable {
        private final List<Route> routes;
        private final long begin = SystemClock.uptimeMillis();
        private int next;
        private long launched; // 0 = noch nicht geöffnet
        private int heard;
        private boolean hidden;

        Attempt(List<Route> routes) {
            this.routes = routes;
        }

        @Override public void run() {
            if (step()) handler.postDelayed(this, 200);
        }

        private boolean step() {
            long now = SystemClock.uptimeMillis();
            if (launched == 0) {
                // Erst wenn der alte Song verstummt ist, lässt sich der neue erkennen
                if (audio.isMusicActive() && now - begin < 3000) return true;
                if (!hidden) {
                    hidden = true;
                    hide();
                    if (mask != null) return true; // erst zeichnen lassen, dann die Musik-App öffnen
                }
                return tryNext();
            }
            if (audio.isMusicActive()) {
                if (++heard < 2) return true; // schnell zurück, denn die Musik-App zeigt den Titel
                if (player == service) misses.remove(service);
                else misses.merge(service, 1, Integer::sum);
                endExternal("♪ Song läuft");
                handler.postDelayed(checkBackground, 4000);
                return false;
            }
            heard = 0;
            // YouTube Music braucht beim ersten Öffnen etwas länger
            return now - launched < (player == Service.YTMUSIC ? 15000 : 10000) || tryNext();
        }

        private boolean tryNext() {
            while (next < routes.size()) {
                Route r = routes.get(next++);
                player = r.app;
                launched = SystemClock.uptimeMillis();
                externalStarted = true;
                if (launch(r.intent)) return true;
            }
            failExternal(!online() ? Trouble.offline() : Trouble.notStarted(service).with("App öffnen", () -> openApp(service)));
            return false;
        }
    }

    private boolean launch(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** Kartendreher wieder nach vorn holen. */
    private void endExternal(String message) {
        external = null;
        status.setText(message);
        showService();
        handler.postDelayed(uncover, 3000); // darf nie hängen bleiben
        comeBack();
    }

    /** Ohne Abo verstummen manche Apps, sobald der Kartendreher wieder vorn ist. */
    private final Runnable checkBackground = () -> {
        if (!resumed || card == null || fallback != null || audio.isMusicActive()) return;
        mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
        externalStarted = false;
        Service app = player;
        useClip(Trouble.silent(app).with("App-Einstellungen", () -> launch(appSettings(app.pkg))));
    };

    private void failExternal(Trouble reason) {
        mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE); // falls die App doch noch loslegt
        externalStarted = false;
        endExternal("Song wird gesucht …");
        useClip(reason);
    }

    private void comeBack() {
        if (resumed) {
            handler.postDelayed(uncover, 300); // eigene Oberfläche erst zeichnen lassen
            return;
        }
        // Über die Anwendung: Aus einem Fenster heraus, das schon hinten liegt, holt Android die App nicht nach vorn.
        getApplicationContext().startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        handler.postDelayed(comeBack, 700);
    }

    private void cancelExternal() {
        if (external != null) handler.removeCallbacks(external);
        external = null;
        handler.removeCallbacks(checkBackground);
        handler.removeCallbacks(comeBack);
        handler.removeCallbacks(insist);
        uncover();
    }

    private void showExternalPlaying() {
        if (card == null || external != null) return;
        playing = audio.isMusicActive();
        dance(playing);
        playPause.setText(playing ? "Pause" : "Weiter");
        show(playPause, true);
        boolean mute = playing && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
        if (mute) mute();
        else if (muted) unmute();
        if (!playing && status.getText().toString().startsWith("♪")) status.setText("Pausiert. „Weiter“ spielt das Lied weiter.");
        if (playing) status.setText(mute ? "Song läuft, aber die Medienlautstärke ist auf 0. Drücke die Lauter-Taste." : "♪ Song läuft");
    }

    // ---------- Webplayer ----------

    @SuppressLint("SetJavaScriptEnabled")
    private WebView webView() {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        // Der Webplayer ist für Desktop-Browser gedacht
        s.setUserAgentString(s.getUserAgentString()
                .replaceFirst("\\(Linux; Android[^)]*\\)", "(X11; Linux x86_64)")
                .replace("Version/4.0 ", "").replace(" Mobile ", " "));
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.setWebChromeClient(new WebChromeClient() {
            @Override public Bitmap getDefaultVideoPoster() {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
        w.setWebViewClient(new WebViewClient() {
            /** Bei Speichermangel beendet Android den eingebauten Browser; ohne Ersatz stürzte die ganze App ab. */
            @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail detail) {
                LinearLayout box = (LinearLayout) v.getParent();
                if (box != null) box.removeView(v);
                v.destroy();
                if (v != web || isDestroyed()) return true;
                webLoaded = pageReady = false;
                web = webView();
                if (box != null) box.addView(web, 0, new LinearLayout.LayoutParams(-1, 0, 1));
                return true;
            }

            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String host = String.valueOf(r.getUrl().getHost());
                if (r.isForMainFrame() && (host.equals("accounts.google.com") || host.endsWith("facebook.com"))) {
                    explainPasswordLogin();
                    return true;
                }
                return !"https".equals(r.getUrl().getScheme()); // keine App-Links, kein http
            }
            @Override public void onPageFinished(WebView v, String url) {
                if (url.startsWith(HOME)) {
                    js(driver, null);
                    pageReady = true;
                    startPending();
                }
                CookieManager.getInstance().flush();
            }
        });
        return w;
    }

    /** Google und Facebook lassen Anmeldungen in eingebauten Browsern nicht zu. Ein Qobuz-Passwort geht immer. */
    private void explainPasswordLogin() {
        new AlertDialog.Builder(this)
                .setTitle("Bitte mit Passwort anmelden")
                .setMessage("Google und Facebook erlauben die Anmeldung nur im normalen Browser, nicht innerhalb einer App.\n\n"
                        + "So geht es trotzdem: Lege bei Qobuz ein Passwort fest. Nimm dafür die E-Mail-Adresse deines "
                        + "Google- oder Facebook-Kontos. Melde dich dann hier mit E-Mail und Passwort an.")
                .setPositiveButton("Passwort festlegen", (d, w) -> launch(new Intent(Intent.ACTION_VIEW, Uri.parse(FORGOT))))
                .setNegativeButton("Zurück", null)
                .show();
    }

    private interface Result { void got(String json); }

    private void js(String code, Result r) {
        web.evaluateJavascript(code, r == null ? null : r::got);
    }

    private void copyDiagnosis() {
        js("window.__kd ? __kd.diagnose() : 'Steuerung nicht geladen: ' + location.host", raw -> {
            String t = raw;
            try {
                t = String.valueOf(new JSONTokener(raw).nextValue());
            } catch (JSONException ignored) { }
            copy(t);
        });
    }

    private void read(String name, Map<String, JSONArray> into) throws IOException, JSONException {
        JSONArray all = new JSONArray(asset(name));
        for (int i = 0; i < all.length(); i++) {
            JSONArray c = all.getJSONArray(i);
            into.put(c.getString(0) + "/" + c.getInt(1), c);
        }
    }

    private String asset(String name) throws IOException {
        try (InputStream in = getAssets().open(name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
