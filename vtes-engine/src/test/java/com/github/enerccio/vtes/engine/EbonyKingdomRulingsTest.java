package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.TwilightRebellionRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Ebony Kingdom's cards, and the earlier ones that waited for them. */
class EbonyKingdomRulingsTest {

    /** Week of Nightmares stops the hunt as normal, not Abactor's hunt, whose own text applies (G00120, LSJ 20090606). */
    @Test
    void abactorUnderWeekOfNightmares() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 1);
        s.card("Anna", "Week of Nightmares", Zone.IN_PLAY);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().contains("Andrei Puxon hunts"), log(s));
        s.run("Anna: Andrei Puxon plays Abactor");
        assertEquals(Math.min(6, s.g.capacity(andrei)), s.c(andrei).counters, log(s));
    }

    /** Set's Curse on Ilomba: Ilomba isn't burned, its bearer burns a blood instead, so the Curse stays out of play (ANK 20190422). */
    @Test
    void setsCurseOnIlomba() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int curse = s.card("Anna", "Set's Curse", Zone.HAND);
        int bob = s.ready("Bob", "Mamadou Keita", 4);
        int il = s.on("Bob", "Ilomba", bob);
        s.c(il).counters = 1;
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Set's Curse [ser]", "Anna: Ilomba");
        assertEquals(Zone.ON_CARD, s.c(il).zone(), log(s));
        assertEquals(3, s.c(bob).counters, log(s));
        assertTrue(s.c(curse).zone() != Zone.READY && s.c(curse).zone() != Zone.IN_PLAY, log(s));
    }

    /** Abactor: no blood gained, no successful resolution, so no blood hunt (LSJ 20090411). */
    @Test
    void abactorWithoutBloodCallsNoBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 5);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Abactor");
        assertFalse(log(s).contains("blood hunt is called"), log(s));
    }

    /** Abactor is no diablerie: its vampire has committed none (LSJ 20090724). */
    @Test
    void abactorIsNoDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 1);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Abactor");
        assertTrue(log(s).contains("blood hunt on Andrei Puxon"), log(s));
        assertEquals(-1, s.c(andrei).diablerieTurn, log(s));
    }

    /** Abactor's referendum is a blood hunt: Trophy: Diablerie keeps it from being called (LSJ 20091026). */
    @Test
    void abactorWithTrophyDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 1);
        s.on("Anna", "Trophy: Diablerie", andrei);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Abactor");
        assertTrue(log(s).contains("no blood hunt is called"), log(s));
    }

    /** Impundulu steals from a vampire with no blood too (RTR 20010711): nothing moves. */
    @Test
    void impunduluStealsFromAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int imp = s.ready("Anna", "Impundulu", 1);
        int bob = s.ready("Bob", "Brandon Grime", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Impundulu action: steal", "Anna: Bob", "Anna: Brandon Grime");
        assertTrue(log(s).contains("steals 0 from Brandon Grime"), log(s));
    }

    /** Impundulu stealing from his controller's own minion takes an undirected action: the prey may block (ANK 20180917). */
    @Test
    void impunduluOnYourOwnMinionIsUndirected() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara", "Dan");
        s.ready("Anna", "Impundulu", 1);
        s.ready("Anna", "Mamadou Keita", 3);
        s.ready("Bob", "Brandon Grime", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Impundulu action: steal", "Anna: Anna", "Anna: Mamadou Keita");
        assertFalse(s.asked("Bob", "action.block").isEmpty(), log(s));
    }

    /** Make an Example: by a locked Guruhi too (PIB 20150720). */
    @Test
    void makeAnExampleByALockedGuruhi() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mam = s.ready("Anna", "Mamadou Keita", 5);
        int nana = s.ready("Anna", "Nana Buruku", 3);
        s.c(nana).locked = true;
        int bob = s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Make an Example");
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: play Make an Example with Nana Buruku");
        assertEquals(3, s.c(mam).counters, log(s));
        assertEquals(3, s.c(bob).counters, log(s));
    }

    /** Make an Example: not by a Guruhi in torpor (PIB 20150720). */
    @Test
    void makeAnExampleNotFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mamadou Keita", 5);
        s.torpor("Anna", "Nana Buruku", 3);
        s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Make an Example");
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita bleeds Bob", "Bob: Brandon Grime blocks");
        assertFalse(offered(s, "plays Make an Example"), log(s));
    }
}
