package de.froetom.kartendreher;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.MediaStore;

/** Musikdienste, bei denen ein Song von selbst startet. */
enum Service {
    CLIP("Hörprobe (30\u00a0s)", null),
    /** Webplayer in dieser App, gesteuert von driver.js. */
    QOBUZ_WEB("Qobuz (ganze Songs, mit Abo)", null),
    // Die Apps von Qobuz und Spotify fehlen absichtlich: Sie nehmen den Abspielbefehl an, starten aber nichts (auf einem Handy geprüft)
    APPLE("Apple-Music-App", "com.apple.android.music"),
    YTMUSIC("YouTube-Music-App", "com.google.android.apps.youtube.music"),
    AMAZON("Amazon-Music-App", "com.amazon.mp3"),
    DEEZER("Deezer-App", "deezer.android.app"),
    TIDAL("Tidal-App", "com.aspiro.tidal"),
    SOUNDCLOUD("SoundCloud-App", "com.soundcloud.android");

    final String label;
    final String pkg;

    Service(String label, String pkg) {
        this.label = label;
        this.pkg = pkg;
    }

    boolean isApp() {
        return pkg != null;
    }

    /** Geht ohne App, oder die App ist da und lässt sich ein Lied geben. */
    boolean available(Context c) {
        if (!isApp()) return true;
        Intent i = this == YTMUSIC ? youtube("") : playIntent("", "");
        return i.resolveActivity(c.getPackageManager()) != null;
    }

    /** Direkter Link: spielt genau dieses Lied. Androids Suchbefehl öffnet in YouTube Music nur die Suche. */
    static Intent youtube(String video) {
        return link(YTMUSIC, "https://music.youtube.com/watch?v=" + video);
    }

    static Intent deezer(long track) {
        return link(DEEZER, "deezer://www.deezer.com/track/" + track + "?autoplay=true");
    }

    private static Intent link(Service s, String url) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(s.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    boolean missing(Context c) {
        return isApp() && c.getPackageManager().getLaunchIntentForPackage(pkg) == null && !available(c);
    }

    Intent playIntent(String artist, String title) {
        return new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .setPackage(pkg)
                .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
                .putExtra(MediaStore.EXTRA_MEDIA_ARTIST, artist)
                .putExtra(MediaStore.EXTRA_MEDIA_TITLE, title)
                .putExtra(SearchManager.QUERY, query(artist, title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Suchtext ohne Zusätze wie „- 2019 Remaster“ und „(feat. X)“. */
    static String query(String artist, String title) {
        return (artist + " " + title.replaceAll("\\s+-\\s+.*$", "").replaceAll("(?i)[(\\[](feat|ft)\\.?[^)\\]]*[)\\]]", ""))
                .replaceAll("[()\\[\\]\"/]", " ").replaceAll("\\s+", " ").trim();
    }
}
