package de.froetom.kartendreher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Bedienungshilfe, die in der Musik-App den gesuchten Song antippt.
 * Sie tut von sich aus nichts: MainActivity ruft sie nur auf, während ein Song gestartet wird.
 */
public class Tapper extends AccessibilityService {
    static Tapper instance; // nur im Hauptthread benutzt

    @Override protected void onServiceConnected() {
        instance = this;
    }

    @Override public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    /** Tippt den passenden Song an. false, wenn (noch) keiner zu sehen ist. */
    boolean tapSong(String pkg, String artist, String title) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) return false;
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        clickables(root, nodes);
        // Erst nur der eigene Text jeder Zeile, dann auch der Text verschachtelter Knöpfe (z. B. Interpret als Link)
        for (boolean nested : new boolean[] {false, true}) {
            List<String> texts = new ArrayList<>();
            for (AccessibilityNodeInfo n : nodes) texts.add(text(n, nested));
            int i = Match.best(texts, artist, title);
            if (i >= 0 && nodes.get(i).performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        return false;
    }

    /** Falls das Antippen nur eine Detailseite geöffnet hat. */
    boolean tapPlay(String pkg) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) return false;
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        clickables(root, nodes);
        for (AccessibilityNodeInfo n : nodes) {
            if (Match.isPlayButton(text(n, true))) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        return false;
    }

    /** Antippbare Einträge der Musik-App, für die Fehlersuche. */
    String describe(String pkg) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) return "kein Fenster von " + pkg;
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        clickables(root, nodes);
        StringBuilder b = new StringBuilder();
        for (AccessibilityNodeInfo n : nodes) {
            String t = text(n, false);
            b.append("- ").append(n.getViewIdResourceName()).append(": ")
                    .append(t, 0, Math.min(120, t.length())).append('\n');
        }
        return b.toString();
    }

    private AccessibilityNodeInfo root(String pkg) {
        for (AccessibilityWindowInfo w : getWindows()) {
            AccessibilityNodeInfo r = w.getRoot();
            if (r != null && pkg.contentEquals(String.valueOf(r.getPackageName()))) return r;
        }
        AccessibilityNodeInfo r = getRootInActiveWindow();
        return r != null && pkg.contentEquals(String.valueOf(r.getPackageName())) ? r : null;
    }

    static void clickables(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out) {
        if (n == null || out.size() > 400) return;
        if (n.isClickable() && n.isVisibleToUser() && !n.isEditable()) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) clickables(n.getChild(i), out);
    }

    static String text(AccessibilityNodeInfo n, boolean nested) {
        StringBuilder b = new StringBuilder();
        collect(n, true, nested, b);
        return b.length() > 300 ? "" : b.toString().trim(); // lange Texte sind ganze Listen
    }

    private static void collect(AccessibilityNodeInfo n, boolean top, boolean nested, StringBuilder b) {
        if (n == null || b.length() > 300) return;
        if (!top && n.isClickable()) {
            // Knöpfe wie „Mehr Optionen“ gehören nie zum Text der Zeile
            if (!nested || n.getText() == null) return;
        }
        if (n.getText() != null) b.append(n.getText()).append('\n');
        else if (n.getContentDescription() != null) b.append(n.getContentDescription()).append('\n');
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), false, nested, b);
    }
}
