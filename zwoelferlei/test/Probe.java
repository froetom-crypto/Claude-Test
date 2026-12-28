package de.zwoelferlei;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
/** Ersetzt im Test die Android-Hülle: gleiche Netz-Klasse, Brücke über Ein- und Ausgabe. */
public class Probe {
    public static void main(String[] a) throws Exception {
        PrintStream o = new PrintStream(System.out, true, "UTF-8");
        Netz n = new Netz(f -> Files.readAllBytes(Paths.get(a[1], f)), (art, id, t) -> { synchronized (o) { o.println(art + "\t" + id + "\t" + t); } });
        if (a[0].equals("suchen")) n.suchen(); else { n.oeffnen(); synchronized (o) { o.println("port\t" + Netz.adressen() + "\t"); } }
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String z; (z = r.readLine()) != null; ) {
            String[] t = z.split("\t", 3);
            if (t[0].equals("info")) n.info(t[2]); else if (t[0].equals("senden")) n.senden(t[1], t[2]);
        }
    }
}
