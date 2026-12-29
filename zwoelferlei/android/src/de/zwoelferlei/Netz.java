package de.zwoelferlei;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Verbindung zwischen den Handys im selben WLAN oder Hotspot, ohne Internet. Reines Java, auch ohne Android testbar.
 * Gastgeber: Webserver mit WebSocket, dazu jede Sekunde ein Rundruf. Mitspieler: hört auf die Rundrufe.
 */
public class Netz {
    public interface Dateien { byte[] lies(String name) throws IOException; }
    /** art: auf, text, zu (id = Verbindung) oder gefunden (id = Adresse, text = Angaben). */
    public interface Ohr { void hoere(String art, String id, String text); }

    static final int PORT = 8412, RUF_PORT = 8413;
    static final String KENNUNG = "ZWOELFERLEI1|";
    private static final Set<String> ERLAUBT = new HashSet<>(Arrays.asList(
        "index.html", "style.css", "regeln.js", "gegner.js", "tisch.js", "funk.js", "scanner.js", "spiel.js", "qrcode.js", "fredoka.woff2"));

    private final Dateien dateien;
    private final Ohr ohr;
    private final Map<String, Leitung> leitungen = new ConcurrentHashMap<>();
    /** läuft über Neustarts weiter, damit eine alte Verbindung nie eine neue abmeldet */
    private final AtomicInteger nummer = new AtomicInteger();
    private volatile ServerSocket server;
    private volatile DatagramSocket sucher;
    private volatile String info = "";

    public Netz(Dateien d, Ohr o) { dateien = d; ohr = o; }

    // ---------- Gastgeber ----------

    public synchronized int oeffnen() throws IOException {
        if (server != null) return server.getLocalPort();
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        try { s.bind(new InetSocketAddress(PORT)); }
        catch (IOException belegt) { s.close(); s = new ServerSocket(0); }
        final ServerSocket f = s;
        server = f;
        faden("annehmen", () -> {
            while (!f.isClosed()) {
                try {
                    Socket k = f.accept();
                    if (leitungen.size() > 40) { k.close(); continue; }
                    String id = "g" + nummer.incrementAndGet();
                    faden(id, () -> bediene(k, id));
                } catch (IOException e) { if (!f.isClosed()) schlafe(100); }
            }
        });
        faden("rufen", () -> rufe(f));
        return f.getLocalPort();
    }

    public void info(String i) { info = i; }

    public void senden(String id, String text) { Leitung l = leitungen.get(id); if (l != null) l.schreibe(1, text.getBytes(StandardCharsets.UTF_8)); }

    public synchronized void schliessen() {
        ServerSocket s = server; server = null;
        zu(s);
        for (Leitung l : leitungen.values()) l.ende();
    }

    /** Adressen dieses Geräts, unter denen andere es erreichen. WLAN und Hotspot zuerst. */
    public static List<String> adressen() {
        List<String> gut = new ArrayList<>(), rest = new ArrayList<>();
        for (InterfaceAddress a : schnittstellen()) {
            String n = a.getAddress().getHostAddress();
            (name(a).matches("(wlan|ap|swlan|softap|wifi).*") ? gut : rest).add(n);
        }
        gut.addAll(rest);
        return gut;
    }

    private static String name(InterfaceAddress a) {
        try { return NetworkInterface.getByInetAddress(a.getAddress()).getName(); } catch (Exception e) { return ""; }
    }

    private static List<InterfaceAddress> schnittstellen() {
        List<InterfaceAddress> l = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                // Mobilfunk und VPN sind Punkt-zu-Punkt und haben keine Rundruf-Adresse
                if (!n.isUp() || n.isLoopback() || n.isPointToPoint() || n.getName().matches("(rmnet|ccmni|tun|dummy).*")) continue;
                for (InterfaceAddress a : n.getInterfaceAddresses())
                    if (a.getAddress() instanceof Inet4Address && a.getBroadcast() != null && !a.getAddress().isLinkLocalAddress()) l.add(a);
            }
        } catch (SocketException e) { /* gerade kein Netz */ }
        return l;
    }

    private void rufe(ServerSocket f) {
        while (!f.isClosed()) {
            byte[] b = (KENNUNG + f.getLocalPort() + "|" + info).getBytes(StandardCharsets.UTF_8);
            // jedes Mal neu öffnen: so übersteht der Rundruf einen WLAN-Wechsel
            try (DatagramSocket s = new DatagramSocket()) {
                s.setBroadcast(true);
                for (InterfaceAddress a : schnittstellen())
                    try { s.send(new DatagramPacket(b, b.length, a.getBroadcast(), RUF_PORT)); } catch (IOException e) { /* nächste */ }
            } catch (IOException e) { /* gleich noch einmal */ }
            schlafe(1000);
        }
    }

    private void bediene(Socket k, String id) {
        Leitung l = null;
        try {
            k.setSoTimeout(20000);
            k.setTcpNoDelay(true);
            InputStream in = new BufferedInputStream(k.getInputStream());
            String erste = zeile(in);
            Map<String, String> kopf = new HashMap<>();
            for (int i = 0; i < 100; i++) {
                String z = zeile(in);
                if (z.isEmpty()) break;
                int p = z.indexOf(':');
                if (p > 0) kopf.put(z.substring(0, p).trim().toLowerCase(Locale.ROOT), z.substring(p + 1).trim());
            }
            String[] t = erste.split(" ");
            if (t.length < 2 || !t[0].equals("GET")) return;
            String pfad = t[1].split("[?#]")[0], schluessel = kopf.get("sec-websocket-key");
            if (!pfad.equals("/ws") || schluessel == null) { datei(k.getOutputStream(), pfad); return; }
            // nur Seiten, die dieser Server selbst ausgeliefert hat
            if (!("http://" + kopf.get("host")).equals(kopf.get("origin"))) return;
            byte[] h = MessageDigest.getInstance("SHA-1").digest((schluessel + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII));
            k.getOutputStream().write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
                + Base64.getEncoder().encodeToString(h) + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            k.getOutputStream().flush();
            l = new Leitung(k);
            leitungen.put(id, l);
            if (server == null) return;
            ohr.hoere("auf", id, "");
            lausche(in, l, id);
        } catch (Exception e) {
            // Verbindung weg: unten aufräumen
        } finally {
            if (l != null) { leitungen.remove(id); l.ende(); ohr.hoere("zu", id, ""); }
            zu(k);
        }
    }

    private void lausche(InputStream in, Leitung l, String id) throws IOException {
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        DataInputStream d = new DataInputStream(in);
        while (true) {
            int a = d.readUnsignedByte(), b = d.readUnsignedByte(), art = a & 15;
            long n = b & 127;
            if (n == 126) n = d.readUnsignedShort(); else if (n == 127) n = d.readLong();
            if ((b & 128) == 0 || n < 0 || n + text.size() > 65536) return;
            byte[] m = new byte[4], x = new byte[(int) n];
            d.readFully(m); d.readFully(x);
            for (int i = 0; i < x.length; i++) x[i] ^= m[i & 3];
            if (art == 8) return;
            if (art == 9) { l.schreibe(10, x); continue; }
            if (art == 10) continue;
            text.write(x);
            if ((a & 128) != 0) { ohr.hoere("text", id, new String(text.toByteArray(), StandardCharsets.UTF_8)); text.reset(); }
        }
    }

    private void datei(OutputStream o, String pfad) throws IOException {
        String f = pfad.equals("/") ? "index.html" : pfad.substring(1);
        byte[] b = new byte[0];
        String stand = "404 Not Found";
        if (ERLAUBT.contains(f)) {
            b = dateien.lies(f); stand = "200 OK";
            // daran erkennt die Seite, dass sie von einem Gastgeber kommt
            if (f.equals("index.html")) b = new String(b, StandardCharsets.UTF_8).replaceFirst("<html ", "<html data-gast ").getBytes(StandardCharsets.UTF_8);
        }
        o.write(("HTTP/1.1 " + stand + "\r\nContent-Type: " + typ(f) + "\r\nContent-Length: " + b.length
            + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.write(b);
        o.flush();
    }

    static String typ(String f) {
        return f.endsWith(".css") ? "text/css; charset=utf-8" : f.endsWith(".js") ? "text/javascript; charset=utf-8" : f.endsWith(".woff2") ? "font/woff2" : "text/html; charset=utf-8";
    }

    private static String zeile(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) {
            if (c < 0 || s.length() > 8000) throw new EOFException();
            if (c != '\r') s.append((char) c);
        }
        return s.toString();
    }

    /** Schreibt in eigenem Faden, damit ein eingeschlafenes Handy die anderen nicht aufhält. */
    private static class Leitung {
        final Socket k;
        final ExecutorService stift = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "stift"); t.setDaemon(true); return t; });
        Leitung(Socket k) { this.k = k; }
        void schreibe(int art, byte[] b) {
            try {
                stift.execute(() -> {
                    try {
                        ByteArrayOutputStream o = new ByteArrayOutputStream();
                        o.write(128 | art);
                        if (b.length < 126) o.write(b.length);
                        else if (b.length < 65536) { o.write(126); o.write(b.length >> 8); o.write(b.length); }
                        else { o.write(127); for (int i = 7; i >= 0; i--) o.write((int) ((long) b.length >> (8 * i))); }
                        o.write(b);
                        k.getOutputStream().write(o.toByteArray());
                    } catch (IOException e) { zu(k); }
                });
            } catch (RejectedExecutionException e) { /* schon beendet */ }
        }
        void ende() { stift.shutdown(); zu(k); }
    }

    // ---------- Mitspieler ----------

    public synchronized void suchen() {
        if (sucher != null) return;
        final DatagramSocket s;
        try {
            s = new DatagramSocket(null);
            s.setReuseAddress(true);
            s.bind(new InetSocketAddress(RUF_PORT));
        } catch (IOException e) { return; }
        sucher = s;
        faden("suchen", () -> {
            byte[] b = new byte[600];
            while (!s.isClosed()) {
                try {
                    DatagramPacket p = new DatagramPacket(b, b.length);
                    s.receive(p);
                    String t = new String(b, 0, p.getLength(), StandardCharsets.UTF_8);
                    if (!t.startsWith(KENNUNG)) continue;
                    String[] x = t.substring(KENNUNG.length()).split("\\|", 2);
                    int port = Integer.parseInt(x[0]);
                    if (x.length == 2 && port > 0 && port < 65536) ohr.hoere("gefunden", p.getAddress().getHostAddress() + ":" + port, x[1]);
                } catch (IOException | NumberFormatException e) { if (!s.isClosed()) schlafe(200); }
            }
        });
    }

    public synchronized void suchenEnde() { zu(sucher); sucher = null; }

    // ---------- Kleinkram ----------

    private static void faden(String n, Runnable r) { Thread t = new Thread(r, n); t.setDaemon(true); t.start(); }
    private static void schlafe(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    private static void zu(Closeable c) { if (c != null) try { c.close(); } catch (IOException e) { /* egal */ } }
}
