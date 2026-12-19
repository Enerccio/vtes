package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rulings of The Unaligned and its storyline promos of February 2015, each a scenario. */
class TheUnalignedRulingsTest {

    /** Dam the Heart's River adds to environmental damage on the opposing minion (Gianna di Canneto's, ANK 20181128). */
    @Test
    void damAddsToEnvironmentalDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enam", 5);
        s.card("Anna", "Gianna di Canneto", Zone.READY);
        int bob = s.ready("Bob", "Brandon Grime", 8);
        s.hand("Anna", "Dam the Heart's River");
        s.turn("Anna", Phase.MINION).run("Anna: Enam bleeds Bob", "Bob: Brandon Grime blocks", "Anna: play Dam the Heart's River [qui]",
                "Anna: use Gianna di Canneto \"1 damage\"");
        assertEquals(8 - 2 - 2, s.c(bob).counters, "a hand strike and Gianna's point, each +1: " + log(s));
    }

    /** The opposing minion is the one affected by Dam the Heart's River: not against a bearer of Blade of Enoch (ANK 20220409). */
    @Test
    void damNotOnABladeOfEnochBearer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enam", 5);
        int bob = s.ready("Bob", "Aziz, Dammar of Istanbul", 6);
        s.on("Bob", "Blade of Enoch", bob);
        s.hand("Anna", "Dam the Heart's River");
        s.turn("Anna", Phase.MINION).run("Anna: Enam bleeds Bob", "Bob: Aziz, Dammar of Istanbul blocks");
        assertFalse(offered(s, "Anna", "Dam the Heart's River"), log(s));
    }

    /** Gianna di Canneto's damage is not dealt when a combat-ends strike ended the combat (Majesty, ANK 20211130). */
    @Test
    void giannaNoDamageAfterCombatEnds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enam", 5);
        s.card("Anna", "Gianna di Canneto", Zone.READY);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Enam bleeds Bob", "Bob: Kathy Glens blocks", "Bob: strike with Majesty [pre]");
        assertEquals(4 - 1, s.c(kathy).counters, "Majesty's blood only: " + log(s));
        assertFalse(offered(s, "Anna", "use Gianna di Canneto \"1 damage\""), log(s));
    }

    /**
     * Gianna di Canneto burns a weapon the opposing minion committed to as its strike (.44 Magnum's maneuver): the strike
     * has no effect (PIB 20141026).
     */
    @Test
    void giannaBurnsACommittedWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int enam = s.ready("Anna", "Enam", 5);
        s.card("Anna", "Gianna di Canneto", Zone.READY);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        int gun = s.on("Bob", ".44 Magnum", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Enam bleeds Bob", "Bob: Brandon Grime blocks", "Bob: use .44 Magnum",
                "Anna: use Gianna di Canneto \"burn equipment\"", "Anna: .44 Magnum");
        assertEquals(Zone.ASH_HEAP, s.c(gun).zone(), log(s));
        assertEquals(5, s.c(enam).counters, "no strike: " + log(s));
    }

    /** Serpent's Numbing Kiss [PRE][SER]: the blood burn, the card and the lock come after the end of combat (RTR 19970630). */
    @Test
    void numbingKissAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aziz = s.ready("Anna", "Ankh-sen-Sutekh", 6);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        int kiss = s.card("Anna", "Serpent's Numbing Kiss", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ankh-sen-Sutekh bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: strike with Serpent's Numbing Kiss [PRE][SER]");
        String l = log(s);
        assertTrue(l.indexOf("combat ends") < l.indexOf("burns 1 blood"), l);
        assertEquals(bob, s.c(kiss).host, l);
        assertTrue(s.c(bob).locked, l);
        assertEquals(5, s.c(aziz).counters, "the burn is not a choice (ANK 20180420-2): " + l);
    }

    /** Serpent's Numbing Kiss [PRE][SER] dodged: not put on the opposing minion, no lock (RTR 20041202). */
    @Test
    void numbingKissDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aziz = s.ready("Anna", "Ankh-sen-Sutekh", 6);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        int kiss = s.card("Anna", "Serpent's Numbing Kiss", Zone.HAND);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Ankh-sen-Sutekh bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: strike with Serpent's Numbing Kiss [PRE][SER]", "Bob: strike with Dodge");
        assertFalse(s.c(kiss).host == bob, log(s));
        assertEquals(6, s.c(aziz).counters, log(s));
    }

    /** Ophidian Gaze [PRE][SER] cancels an action modifier played after the referendum (Voter Captivation, ANK 20180909). */
    @Test
    void ophidianGazeCancelsVoterCaptivation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 1);
        s.ready("Bob", "Ankh-sen-Sutekh", 6);
        s.hand("Anna", "Kine Resources Contested", "Voter Captivation");
        s.hand("Bob", "Ophidian Gaze");
        s.edge("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Anna: burn the Edge: 1 vote for",
                "Anna: play Voter Captivation [pre] with Tamoszius", "Bob: play Ophidian Gaze [PRE][SER] with Ankh-sen-Sutekh");
        assertTrue(log(s).contains("Voter Captivation is cancelled") || log(s).contains("cancels Voter Captivation"), log(s));
        assertEquals(1, s.c(t).counters, log(s));
    }

    /** Zephyr after a failed action: the action reached resolution, unsuccessful (RTR 20180719). */
    @Test
    void zephyrAfterAFailedAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Enam", 5);
        s.ready("Bob", "Brandon Grime", 4);
        s.hand("Anna", "Zephyr");
        s.turn("Anna", Phase.MINION).run("Anna: Enam bleeds Bob", "Bob: Brandon Grime blocks", "Anna: play Zephyr [CEL] with Enam");
        assertFalse(s.c(v).locked, log(s));
    }

    /** Zephyr is not played after an action that fizzled: it was successful (ANK 20220218). */
    @Test
    void zephyrNotAfterAFizzledAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Angelica, The Canonicus", 6);
        int younger = s.uncontrolled("Anna", "Ayelech", 0);
        s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Govern the Unaligned", "Zephyr");
        s.turn("Anna", Phase.MINION).answer("Anna: Angelica, The Canonicus plays Govern the Unaligned [DOM]").answer("Anna: Ayelech");
        s.pending();
        s.g.move(younger, Zone.ASH_HEAP, 0);
        s.run("Bob: no block");
        assertTrue(log(s).contains("fizzles"), log(s));
        assertTrue(s.c(v).locked, log(s));
        assertFalse(offered(s, "Anna", "Zephyr"), "a fizzled action is successful: " + log(s));
    }

    /** Priority Contract gives its 3 pool when its minion leaves the ready region as its controller is ousted (ANK 20180129-2). */
    @Test
    void priorityContractOnAnOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        int a = s.ready("Anna", "Tariq, The Silent", 5);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        int pc = s.on("Anna", "Priority Contract", bob);
        s.c(pc).marked = a;
        int pool = s.g.player(s.seat("Anna")).pool;
        s.g.player(s.seat("Bob")).pool = 1;
        s.turn("Anna", Phase.MINION);
        s.g.burnPool(s.seat("Bob"), 1, "test");
        s.run("Anna: yes");
        assertEquals(pool + 6 + 3, s.g.player(s.seat("Anna")).pool, "the oust and the contract: " + log(s));
    }

    /** The Capuchin burned loses the cards on him and comes back as a new vampire (ANK 20200417). */
    @Test
    void capuchinIsANewVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Capuchin, The", 3);
        int vest = s.on("Anna", "Kevlar Vest", c);
        s.turn("Anna", Phase.MINION);
        s.g.burn(c);
        s.run();
        assertEquals(Zone.UNCONTROLLED, s.c(c).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(vest).zone(), log(s));
        assertEquals(0, s.c(c).counters, log(s));
    }

    /**
     * The Capuchin controlled by another Methuselah goes to his owner's uncontrolled region, and the one who controlled
     * him gets the transfers (ANK 20200417).
     */
    @Test
    void capuchinGoesToHisOwner() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Capuchin, The", 3);
        s.c(c).zoneSeat = s.seat("Bob");
        s.turn("Bob", Phase.MINION);
        s.g.burn(c);
        s.run();
        assertEquals(Zone.UNCONTROLLED, s.c(c).zone(), log(s));
        assertEquals(s.seat("Anna"), s.c(c).zoneSeat, log(s));
    }

    /** Ivan Krenyenko's reduction counts for effects reading the cost of equipment on him (RTR 19941109). */
    @Test
    void ivanEquipmentCostRead() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ivan = s.g.newCard(200649, s.seat("Bob"), Zone.READY);
        s.c(ivan).counters = 5;
        s.on("Bob", "Combat Shotgun", ivan);
        s.hand("Anna", "Illegal Search and Seizure");
        s.turn("Anna", Phase.MASTER).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("play Illegal Search")), "Combat Shotgun costs him 1: " + s.labels());
    }

    /** Lisandro Giovanni doesn't keep the burn option of a card requiring a Samedi he could play (LSJ 20050225). */
    @Test
    void lisandroLeavesTheBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisandro Giovanni", 5);
        s.hand("Anna", "Regenerative Blood");
        s.turn("Bob", Phase.UNLOCK).run("Anna: burn option: discard Regenerative Blood and replace it");
        assertTrue(log(s).contains("Regenerative Blood"), log(s));
    }

    /** Lisandro Giovanni in the crypt is not a Samedi (Coroner's Contact can't fetch him, PIB 20150530). */
    @Test
    void lisandroNotASamediInTheCrypt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int l = s.card("Anna", "Lisandro Giovanni", Zone.CRYPT);
        assertFalse(s.g.clans(l).contains("Samedi"), log(s));
    }

    /** Lord Tremere's lock or unlock is usable from torpor (LSJ 20011022). */
    @Test
    void lordTremereFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Lord Tremere", 3);
        int r = s.ready("Anna", "Rosalina Cortez", 2);
        s.c(r).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: use Lord Tremere \"lock or unlock\"", "Anna: Rosalina Cortez", "Anna: unlock");
        assertFalse(s.c(r).locked, log(s));
    }

    /** Montano gives his stealth while locked (ANK 20220705). */
    @Test
    void montanoWhileLocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int m = s.ready("Anna", "Montano", 4);
        s.c(m).locked = true;
        s.ready("Anna", "Ankh-sen-Sutekh", 5);
        s.ready("Bob", "Adri, The Seeker", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Ankh-sen-Sutekh bleeds Bob", "Bob: Adri, The Seeker blocks",
                "Anna: use Montano \"stealth\"", "Anna: Ankh-sen-Sutekh");
        assertEquals(3, s.c(m).counters, log(s));
    }

    /** Montano gives his stealth from torpor (LSJ 20100705). */
    @Test
    void montanoFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int m = s.torpor("Anna", "Montano", 4);
        s.ready("Anna", "Ankh-sen-Sutekh", 5);
        s.ready("Bob", "Adri, The Seeker", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Ankh-sen-Sutekh bleeds Bob", "Bob: Adri, The Seeker blocks",
                "Anna: use Montano \"stealth\"", "Anna: Ankh-sen-Sutekh");
        assertEquals(3, s.c(m).counters, log(s));
    }

    /** Vlad Tepes uses a card requiring a sect to be played (Abbot, as a Sabbat vampire, PIB 20150306). */
    @Test
    void vladPlaysAbbot() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Vlad Tepes", 5);
        int abbot = s.card("Anna", "Abbot", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Vlad Tepes plays Abbot");
        assertEquals(v, s.c(abbot).host, log(s));
    }

    /** Vlad Tepes gets nothing from a card that doesn't require the sect or title (Powerbase: Madrid, PIB 20150304). */
    @Test
    void vladNoPowerbaseMadrid() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Vlad Tepes", 5);
        s.ready("Anna", "Tamoszius", 1);
        int madrid = s.card("Anna", "Powerbase: Madrid", Zone.IN_PLAY);
        s.c(madrid).counters = 3;
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertFalse(offered(s, "Anna", "Powerbase: Madrid"), log(s));
    }

    /** Vlad Tepes with a title card of a sect he isn't has a dormant title: no votes (ANK 20190211). */
    @Test
    void vladDormantTitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Vlad Tepes", 5);
        s.on("Anna", "Fee Stake: Perth", v);
        assertNotNull(s.g.title(v), log(s));
        assertEquals(0, s.g.votes(v), log(s));
    }
}
