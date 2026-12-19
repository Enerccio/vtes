package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nights of Reckoning (2006) and its promos: every card runs, a scenario for each kernel piece it brought (the imbued). */
class NightsOfReckoningTest {

    static final Set<String> SETS = Set.of("NoR", "Promo-20060123", "Promo-20060213", "Promo-20060417");

    static List<Card> nor() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everyNorCardRuns() {
        List<Card> cards = nor();
        assertEquals(List.of(), problems(cards));
    }

    static final String JACK = "Jack \"Hannibal137\" Harmon";
    static final String LEAF = "Leaf \"Potter116\" Pankowski";

    /** In the unlock phase each imbued may get 1 conviction from its controller's hand or ash heap (the imbued appendix). */
    @Test
    void convictionInTheUnlockPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.ready("Anna", JACK, 4);
        s.hand("Anna", "React with Conviction");
        s.turn("Anna", Phase.UNLOCK).run("Anna: put React with Conviction from your hand");
        assertEquals(1, s.g.conviction(jack), log(s));
    }

    /** A power is gained as a +1 stealth action, the imbued unlocking if it succeeds. */
    @Test
    void aPowerIsGainedAsAnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.ready("Anna", JACK, 4);
        s.hand("Anna", "Discern");
        s.turn("Anna", Phase.MINION).run("Anna: gains the power Discern");
        assertTrue(s.c(jack).attached.stream().anyMatch(c -> s.g.name(c).equals("Discern")), log(s));
        assertTrue(!s.c(jack).locked, log(s));
    }

    /** An imbued with no life left is incapacitated, not burned, and leaves the region by burning 3 conviction. */
    @Test
    void incapacitatedAndRecovered() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.ready("Anna", JACK, 4);
        s.on("Anna", "React with Conviction", jack);
        s.on("Anna", "Second Sight", jack);
        s.on("Anna", "Strike with Conviction", jack);
        s.g.incapacitate(jack);
        assertEquals(Zone.INCAPACITATED, s.c(jack).zone, log(s));
        s.turn("Anna", Phase.UNLOCK).run("Anna: burns 3 conviction");
        assertEquals(Zone.READY, s.c(jack).zone, log(s));
        assertEquals(1, s.c(jack).counters, log(s));
        assertEquals(0, s.g.conviction(jack), log(s));
    }

    /** Any minion may burn an incapacitated imbued as a (D) action; each ready imbued may then burn 1 conviction for 1 damage. */
    @Test
    void burningAnIncapacitatedImbued() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.ready("Anna", JACK, 4);
        int leaf = s.ready("Anna", LEAF, 4);
        s.on("Anna", "React with Conviction", leaf);
        int tamo = s.ready("Bob", "Tamoszius", 4);
        s.g.incapacitate(jack);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius burns the incapacitated", "Anna: burns 1 conviction");
        assertEquals(Zone.ASH_HEAP, s.c(jack).zone, log(s));
        assertEquals(3, s.c(tamo).counters, log(s));
    }

    /** Victor Pelletier yields a title at once when it would be contested. */
    @Test
    void victorYieldsAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        int victor = s.ready("Anna", "Victor Pelletier", 5);
        s.c(victor).kinds.put("justicar", 1);
        assertEquals("justicar", s.g.title(victor));
        AnarchsTest.put(s, "Bob", 200873, Zone.READY, 8);
        s.turn("Anna", Phase.MINION).run();
        assertNull(s.g.title(victor), log(s));
    }

    /** An imbued entering play with no conviction may gain one from its controller's library, hand or ash heap. */
    @Test
    void anImbuedEntersPlayWithAConviction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.uncontrolled("Anna", JACK, 4);
        s.hand("Anna", "Second Sight");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: to the ready region", "Anna: put Second Sight from your hand");
        assertEquals(Zone.READY, s.c(jack).zone, log(s));
        assertEquals(1, s.g.conviction(jack), log(s));
    }

    /** Imprison: the opposing monster's strikes other than strikes to end combat cost it 1 more blood. */
    @Test
    void imprisonTaxesTheMonstersStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.ready("Anna", JACK, 4);
        s.on("Anna", "React with Conviction", jack);
        s.on("Anna", "Second Sight", jack);
        s.hand("Anna", "Imprison");
        int tamo = s.ready("Bob", "Tamoszius", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: blocks", "Anna: Imprison");
        assertTrue(log(s).contains("Tamoszius burns 1 blood to strike"), log(s));
        assertEquals(0, s.g.conviction(jack), log(s));
        assertTrue(s.c(tamo).counters <= 3, log(s));
    }

    /** Inflict: the damage a hand strike inflicts on the imbued is inflicted on the striker too. */
    @Test
    void inflictReflectsHandStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int pedro = s.ready("Anna", "Pedro Cortez", 4);
        s.on("Anna", "React with Conviction", pedro);
        s.hand("Anna", "Inflict");
        s.ready("Bob", "Tamoszius", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: blocks", "Anna: Inflict");
        assertTrue(log(s).contains("Tamoszius takes 1 damage from Inflict"), log(s));
    }
}
