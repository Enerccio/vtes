package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Fifth Edition (Companion)'s cards. */
class FifthEditionCompanionRulingsTest {

    /** Break the Bonds [pre] needs an uncontrolled vampire, chosen as the action is announced (ANK 20240706). */
    @Test
    void breakTheBondsPreNeedsAnUncontrolledVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 6);
        s.hand("Anna", "Break the Bonds");
        s.ready("Bob", "Baixinho", 3);
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase");
        assertFalse(offered(s, "Anna", "Break the Bonds [pre]"), asked(s));
        assertTrue(offered(s, "Anna", "Break the Bonds [obf]"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Crystal Lynn", 6);
        int u = t.uncontrolled("Anna", "Marcel", 0);
        t.hand("Anna", "Break the Bonds");
        t.ready("Bob", "Baixinho", 3);
        t.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Break the Bonds [pre]", "Anna: Marcel", "Bob: no block");
        assertEquals(1, t.c(u).counters, log(t));
    }

    /** Break the Bonds [obf]: the prey need control no minion, the minion is chosen as the bleed succeeds (ANK 20240706). */
    @Test
    void breakTheBondsObfWithNoMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 6);
        s.hand("Anna", "Break the Bonds");
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Break the Bonds [obf]");
        assertTrue(log(s).contains("bleeds Bob for"), log(s));
    }

    /** Feast of the Soul's Secrets [DOM]: the vampire is chosen as the card is played (ANK 20240628-2). */
    @Test
    void feastChoosesAsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Malachi", 6);
        s.hand("Anna", "Feast of the Soul's Secrets");
        s.ready("Bob", "Baixinho", 3);
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase");
        assertFalse(offered(s, "Anna", "Feast of the Soul's Secrets [DOM]"), "no younger vampire: " + asked(s));
        assertTrue(offered(s, "Anna", "Feast of the Soul's Secrets [dom]"), asked(s));
    }

    /**
     * Feast of the Soul's Secrets [DOM] on a vampire in the uncontrolled region adds counters to an uncontrolled vampire:
     * Blood Cult Awareness Network's -1 stealth applies (LSJ 20060414).
     */
    @Test
    void feastUnderBloodCultAwarenessNetwork() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Malachi", 6);
        int u = s.uncontrolled("Anna", "Marcel", 0);
        s.hand("Anna", "Feast of the Soul's Secrets");
        s.ready("Bob", "Baixinho", 3);
        s.ready("Bob", "Earl \"Shaka74\" Deams", 6);
        s.card("Bob", "Blood Cult Awareness Network", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Malachi plays Feast of the Soul's Secrets [DOM]", "Anna: Marcel", "Bob: no block");
        // its cost, 1 blood, and 1 more from the Network
        assertEquals(4, s.c(k).counters, log(s));
        assertEquals(2, s.c(u).counters, log(s));
    }

    /** Night Terrors [OBF][PRE]: the combat-ends strike is for the block's combat only, not a queued one (LSJ 20010814). */
    @Test
    void nightTerrorsOnlyInTheBlocksCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Klaus Konrecht", 8);
        s.hand("Anna", "Psyche!");
        s.ready("Bob", "Roberto Rivamonte", 6);
        s.hand("Bob", "Night Terrors");
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht bleeds Bob", "Bob: play Night Terrors [OBF][PRE]",
                "Bob: Roberto Rivamonte blocks", "Bob: pass", "Anna: pass", "Anna: play Psyche! [CEL]");
        assertTrue(log(s).contains("the queued combat begins"), log(s));
        long ends = s.asked.stream().filter(q -> q.seat() == s.seat("Bob"))
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("combat ends"))).count();
        assertEquals(1, ends, asked(s));
    }

    /** Unleashing the Bestial Soul: a locked minion may wake as it is played, before it applies (ANK 20231028). */
    @Test
    void unleashingAnsweredByAWake() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Malachi", 6);
        s.hand("Anna", "Unleashing the Bestial Soul");
        int b = s.ready("Bob", "Ayelech", 7);
        s.c(b).locked = true;
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).until("Anna: Malachi bleeds Bob");
        s.run("Anna: play Unleashing the Bestial Soul [dom]", "Anna: Ayelech", "Bob: play Eyes of Argus [AUS]");
        String l = log(s);
        assertTrue(l.indexOf("Ayelech wakes") >= 0 && l.indexOf("Ayelech wakes") < l.indexOf("bleeds Bob for"), l + asked(s));
    }
}
