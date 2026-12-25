package de.froetom.kartendreher;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.MediaStore;

/** Musikdienste und die Wege, dort einen Song zu starten. */
enum Service {
    /** Webplayer in dieser App, gesteuert von driver.js. */
    QOBUZ_WEB("Qobuz ohne App (Webplayer)", null, "https://play.qobuz.com/search/tracks/"),
    QOBUZ("Qobuz-App", "com.qobuz.music", "https://play.qobuz.com/search/tracks/"),
    SPOTIFY("Spotify", "com.spotify.music", "https://open.spotify.com/search/"),
    APPLE("Apple Music", "com.apple.android.music", "https://music.apple.com/de/search?term="),
    YTMUSIC("YouTube Music", "com.google.android.apps.youtube.music", "https://music.youtube.com/search?q="),
    AMAZON("Amazon Music", "com.amazon.mp3", "https://music.amazon.de/search/"),
    DEEZER("Deezer", "deezer.android.app", "https://www.deezer.com/search/"),
    TIDAL("Tidal", "com.aspiro.tidal", "https://tidal.com/search?q="),
    SOUNDCLOUD("SoundCloud", "com.soundcloud.android", "https://soundcloud.com/search?q=");

    final String label;
    final String pkg;
    private final String searchUrl;

    Service(String label, String pkg, String searchUrl) {
        this.label = label;
        this.pkg = pkg;
        this.searchUrl = searchUrl;
    }

    boolean installed(Context c) {
        if (pkg == null) return true;
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Nimmt die App Androids Befehl „Spiel dieses Lied“ an? */
    boolean startsItself(Context c) {
        return pkg == null || playIntent("", "").resolveActivity(c.getPackageManager()) != null;
    }

    /** Erste installierte Musik-App, sonst der eingebaute Qobuz-Webplayer. */
    static Service detect(Context c) {
        for (Service s : values()) if (s.pkg != null && s.installed(c)) return s;
        return QOBUZ_WEB;
    }

    /** Suche direkt in der installierten App oder null, wenn sie keinen Suchaufruf annimmt. */
    Intent appSearch(Context c, String artist, String title) {
        String q = query(artist, title);
        Intent[] ways = {
                this == SPOTIFY ? new Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q))) : null,
                new Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl + Uri.encode(q))),
                new Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, q),
        };
        for (Intent i : ways) {
            if (i == null) continue;
            i.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(c.getPackageManager()) != null) return i;
        }
        return null;
    }

    Intent playIntent(String artist, String title) {
        return new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .setPackage(pkg)
                .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
                .putExtra(MediaStore.EXTRA_MEDIA_ARTIST, artist)
                .putExtra(MediaStore.EXTRA_MEDIA_TITLE, cleanTitle(title))
                .putExtra(SearchManager.QUERY, query(artist, title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Suche in App oder Browser; Play muss man dort selbst drücken. */
    Intent searchIntent(Context c, String artist, String title) {
        Intent inApp = appSearch(c, artist, title);
        return inApp != null ? inApp
                : new Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl + Uri.encode(query(artist, title))))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Zusätze wie „- 2019 Remaster“ und „(feat. X)“ stören die Suche. */
    static String cleanTitle(String title) {
        String t = title.replaceAll("\\s+-\\s+.*$", "").replaceAll("(?i)[(\\[](feat|ft)\\.?[^)\\]]*[)\\]]", "").trim();
        return t.isEmpty() ? title : t;
    }

    static String query(String artist, String title) {
        return (artist + " " + cleanTitle(title)).replaceAll("[()\"/]", " ").replaceAll("\\s+", " ").trim();
    }
}
