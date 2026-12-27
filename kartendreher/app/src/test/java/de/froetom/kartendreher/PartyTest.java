package de.froetom.kartendreher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Random;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PartyTest {
    private static Party two() {
        return Party.start(Arrays.asList("Anna", "Ben", "Cem"), Arrays.asList(1980, 1990, 2000));
    }

    @Test public void richtigGelegtGibtDieKarteUndVetoKostetTrotzdem() {
        Party p = two();
        p.song("de/1", 1999);
        p.place(1);
        p.confirm();
        assertFalse("wer dran ist, kann nicht selbst widersprechen", p.canVeto(0));
        assertFalse("belegte Stelle", p.veto(1, 1));
        assertTrue(p.veto(1, 0));
        assertFalse("alle Stellen belegt", p.canVeto(2));
        p.reveal();
        assertEquals(0, p.winner);
        assertEquals(Arrays.asList(1980, 1999), p.players.get(0).years);
        assertEquals(1, p.players.get(1).coins);
        p.name();
        p.name();
        assertEquals("nur eine Münze je Lied", 3, p.players.get(0).coins);
        p.next();
        assertEquals("Ben", p.current().name);
    }

    @Test public void erfolgreichesVetoBringtDieKarteInDieEigeneReihe() {
        Party p = two();
        p.song("de/1", 1970);
        p.place(1);
        p.confirm();
        assertTrue(p.veto(2, 0));
        p.reveal();
        assertEquals(2, p.winner);
        assertEquals(Arrays.asList(1970, 2000), p.players.get(2).years);
        assertEquals(Arrays.asList(1980), p.players.get(0).years);
    }

    @Test public void ohneVetoBekommtBeiFalscherStelleNiemandDieKarte() {
        Party p = two();
        p.song("de/1", 1970);
        p.place(1);
        p.confirm();
        p.reveal();
        assertEquals(-1, p.winner);
    }

    @Test public void gleichesJahrIstBeidseitigRichtig() {
        assertTrue(two().players.get(0).fits(0, 1980));
        assertTrue(two().players.get(0).fits(1, 1980));
    }

    @Test public void ganzePartienEndenMitZehnKartenUndUeberlebenDasSpeichern() {
        for (int seed = 0; seed < 200; seed++) {
            Random r = new Random(seed);
            Party p = two();
            for (int step = 0; p.phase != Party.Phase.OVER; step++) {
                assertTrue("endet", step < 5000);
                p = Party.load(p.save());
                switch (p.phase) {
                    case TURN:
                        if (p.canBuy() && r.nextBoolean()) p.buy(1950 + r.nextInt(75));
                        else p.song("de/1", 1950 + r.nextInt(75));
                        break;
                    case PLACE:
                        p.place(r.nextInt(p.current().years.size() + 1));
                        p.confirm();
                        break;
                    case VETO:
                        for (int i = 0; i < 3; i++) if (r.nextBoolean()) p.veto(i, r.nextInt(p.current().years.size() + 1));
                        p.reveal();
                        break;
                    default:
                        if (r.nextInt(3) == 0) p.name();
                        p.next();
                }
                for (Party.Player x : p.players) {
                    assertTrue(x.coins >= 0 && x.coins <= Party.MAX_COINS);
                    for (int i = 1; i < x.years.size(); i++) assertTrue(x.years.get(i - 1) <= x.years.get(i));
                }
            }
            assertTrue(p.players.get(p.winner).years.size() >= Party.GOAL);
            assertEquals("alle waren gleich oft dran", p.players.size() - 1, p.turn);
            for (int i = 0; i < p.players.size(); i++) assertTrue(p.compare(p.winner, i) <= 0);
            p.goOn();
            assertEquals(Party.Phase.TURN, p.phase);
            assertEquals(0, p.turn);
            assertFalse(p.anyDone());
        }
    }

    @Test public void kaputterSpielstandWirdIgnoriert() {
        assertNull(Party.load(""));
        assertNull(Party.load("{}"));
    }

    @Test public void rueckgaengigGibtDieMuenzeZurueck() {
        Party p = two();
        p.song("de/1", 1970);
        p.place(1);
        p.confirm();
        p.veto(2, 0);
        p.undo();
        assertEquals(2, p.players.get(2).coins);
        assertEquals(Party.Phase.VETO, p.phase);
        p.undo();
        assertEquals(Party.Phase.PLACE, p.phase);
    }

    @Test public void werWenigerKartenBrauchtGewinntFrueher() {
        Party p = Party.start(java.util.Arrays.asList("Kind", "Oma", "Tom"), java.util.Arrays.asList(1990, 1990, 1990));
        p.players.get(0).goal = 3;
        for (int i = 0; i < 6; i++) p.players.get(1).add(1960 + i); // 7 von 10
        for (int i = 0; i < 7; i++) p.players.get(2).add(1960 + i); // 8 von 15
        p.players.get(2).goal = 15;
        p.players.get(0).add(2000);
        p = Party.load(p.save());
        assertEquals(3, p.players.get(0).goal);
        p.song("de/1", 2010);
        p.place(2);
        p.confirm();
        p.reveal();
        p.next();
        for (int i = 1; i < 3; i++) { // die anderen dürfen noch nachziehen
            assertEquals(Party.Phase.TURN, p.phase);
            assertEquals(i, p.turn);
            p.song("de/2", 1900);
            p.place(p.current().years.size());
            p.confirm();
            p.reveal();
            p.next();
        }
        assertEquals(Party.Phase.OVER, p.phase);
        assertEquals("Kind", p.winners());
        assertEquals(java.util.Arrays.asList(0, 1, 2), Ceremony.ranking(p)); // Oma fehlen drei, Tom sieben
        assertEquals("alte Spielstände", Party.GOAL, Party.load(p.save().replaceAll("\"goal\":\\d+,?", "")).players.get(0).goal);
    }

    @Test public void gleichstandGewinnenAlle() {
        Party p = Party.start(java.util.Arrays.asList("A", "B", "C"), java.util.Arrays.asList(1990, 1990, 1990));
        for (int i = 0; i < 9; i++) for (int k = 0; k < 2; k++) p.players.get(k).add(1960 + i);
        assertEquals("A & B", p.winners());
        java.util.List<Integer> order = Ceremony.ranking(p);
        assertEquals("[1, 1, 3]", java.util.Arrays.toString(Ceremony.places(p, order)));
        java.util.List<String> jokes = Ceremony.jokes(p, order, new Random(1));
        assertEquals(3, new java.util.HashSet<>(jokes).size());
    }
}
