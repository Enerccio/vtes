package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The VTES set (1995): Jyhad's reprint under the new name, with four cards of its own (Elder Intervention, Justicar
 * Retribution, Protected Resources, Shadow of the Beast) and Cunctator Motion, an ante card (not ported, as High Stakes).
 */
class VtesSetTest {

    private static final Set<Integer> NOT_PORTED = Set.of(100481, 100928); // ante: Cunctator Motion, High Stakes

    @Test
    void everyVtesCardRuns() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        List<Card> set = db.all().stream().filter(c -> c.inSet("VTES")).toList();
        assertEquals(436, set.size());
        List<String> problems = new ArrayList<>();
        for (Card c : set) {
            if (NOT_PORTED.contains(c.id())) {
                continue;
            }
            var p = Scenario.REGISTRY.find(c.id());
            if (p.isEmpty()) {
                problems.add(c.name() + ": no script");
            } else {
                RunnableCardsTest.missing(p.get()).forEach(m -> problems.add(c.name() + ": " + m));
            }
        }
        assertEquals(List.of(), problems);
    }

    /** Elder Intervention: +2 intercept during a bleed against you, not replaced until after the action. */
    @Test
    void elderInterventionInterceptsABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.hand("Anna", "Cat Burglary");
        s.hand("Bob", "Elder Intervention");
        s.library("Bob", "Open Grate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Cat Burglary [cel]", "Bob: Hector Sosa blocks",
                "Bob: play Elder Intervention with Hector Sosa");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("blocked")), log(s));
        assertEquals(4 - 1 - 1, s.c(hector).counters, "its blood cost, and 1 to mend the hand strike: " + log(s));
        assertEquals(1, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), "replaced once the action is over: " + log(s));
    }

    /** Elder Intervention and Pack Tactics: one vampire cannot play both during the same action. */
    @Test
    void elderInterventionNotWithPackTactics() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dolphin Black", 6);
        s.hand("Anna", "Lost in Crowds", "Swallowed by the Night");
        s.ready("Bob", "Hector Sosa", 5);
        s.hand("Bob", "Elder Intervention", "Pack Tactics");
        s.turn("Anna", Phase.MINION).until("Anna: Dolphin Black bleeds Bob").until("Bob: Hector Sosa blocks")
                .until("Anna: play Swallowed by the Night [obf]").until("Bob: play Elder Intervention with Hector Sosa")
                .until("Anna: play Lost in Crowds [OBF]");
        Question q = s.pending();
        assertEquals(s.seat("Bob"), q.seat(), "Bob may answer the stealth: " + q + log(s));
        assertTrue(q.options().stream().noneMatch(o -> o.label().contains("Pack Tactics")), "not after Elder Intervention: " + q);
    }

    /** Lost in Crowds and Into Thin Air cannot both be played during the same action. */
    @Test
    void lostInCrowdsNotWithIntoThinAir() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dolphin Black", 6);
        s.hand("Anna", "Lost in Crowds", "Into Thin Air", "Swallowed by the Night");
        s.ready("Bob", "Hector Sosa", 5);
        s.hand("Bob", "Elder Intervention");
        s.turn("Anna", Phase.MINION).until("Anna: Dolphin Black bleeds Bob").until("Bob: Hector Sosa blocks")
                .until("Anna: play Lost in Crowds [OBF]").until("Bob: play Elder Intervention with Hector Sosa");
        Question q = s.pending();
        assertEquals(s.seat("Anna"), q.seat(), "Anna may answer the intercept: " + q + log(s));
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Swallowed by the Night")), "other stealth: " + q);
        assertTrue(q.options().stream().noneMatch(o -> o.label().contains("Into Thin Air")), "not after Lost in Crowds: " + q);
    }

    /** Justicar Retribution burns every vampire with a current bleed of 3 or more, the caller's too. */
    @Test
    void justicarRetributionBurnsTheBleeders() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anneke = s.ready("Anna", "Anneke", 4);
        int bleeder = s.ready("Bob", "Test Bleeder", 4);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.hand("Anna", "Justicar Retribution");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Justicar Retribution", "Anna: Anneke: 3 votes for");
        assertEquals(Zone.ASH_HEAP, s.c(bleeder).zone(), "bleed 4: " + log(s));
        assertEquals(Zone.READY, s.c(hector).zone(), "bleed 1: " + log(s));
        assertEquals(Zone.READY, s.c(anneke).zone(), log(s));
    }

    /** Protected Resources: at most 2 pool burned to a bleed, still a successful one (the Edge); burned after your own. */
    @Test
    void protectedResourcesCapsTheBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Test Bleeder", 4);
        int pr = s.card("Bob", "Protected Resources", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Test Bleeder bleeds Bob");
        assertEquals(28, s.pool("Bob"), "bleed 4, 2 burned: " + log(s));
        assertEquals(s.seat("Anna"), s.g.edge, "a successful bleed: " + log(s));
        assertEquals(Zone.IN_PLAY, s.c(pr).zone());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Bob", "Hector Sosa", 4);
        int pr2 = t.card("Bob", "Protected Resources", Zone.IN_PLAY);
        t.turn("Bob", Phase.MINION).run("Bob: Hector Sosa bleeds Anna");
        assertEquals(Zone.ASH_HEAP, t.c(pr2).zone(), "after a minion you control successfully bleeds: " + log(t));
    }

    /** Shadow of the Beast [PRO]: on the acting vampire, an optional maneuver and an optional press each combat. */
    @Test
    void shadowOfTheBeastGivesAManeuverAndAPress() {
        Scenario s = Scenario.table("Anna", "Bob");
        int badger = s.ready("Anna", "Badger", 4);
        int shadow = s.card("Anna", "Shadow of the Beast", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Badger plays Shadow of the Beast [PRO]");
        assertEquals(badger, s.c(shadow).host(), log(s));
        assertEquals(3, s.c(badger).counters, log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int b = t.ready("Anna", "Badger", 4);
        t.on("Anna", "Shadow of the Beast", b);
        t.ready("Bob", "Hector Sosa", 4);
        t.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Hector Sosa blocks");
        assertTrue(DeckRulingsTest.offered(t, "Anna", "maneuver"), DeckRulingsTest.asked(t));
    }

    /** Elder Intervention during a bleed redirected to you: any bleed against you, not only one declared at you (RTR 19960530). */
    @Test
    void elderInterventionOnARedirectedBleed() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Ayelech", 4);
        s.ready("Carol", "Hector Sosa", 4);
        s.hand("Anna", "Cat Burglary");
        s.hand("Bob", "Deflection");
        s.hand("Carol", "Elder Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Cat Burglary [cel]", "Bob: play Deflection [dom]", "Bob: Carol",
                "Carol: Hector Sosa blocks", "Carol: play Elder Intervention with Hector Sosa");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("blocked by Hector Sosa")), log(s));
    }

    /** A bleed reduced to 0 is not a successful bleed, so Protected Resources stays (LSJ 20030701-1). */
    @Test
    void protectedResourcesStaysAfterABleedForZero() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Bob", "Hector Sosa", 4);
        int pr = s.card("Bob", "Protected Resources", Zone.IN_PLAY);
        s.ready("Anna", "Anneke", 4);
        s.hand("Anna", "Telepathic Counter");
        s.turn("Bob", Phase.MINION).run("Bob: Hector Sosa bleeds Anna", "Anna: play Telepathic Counter [aus]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("bleeds Anna for 0")), log(s));
        assertEquals(Zone.IN_PLAY, s.c(pr).zone(), log(s));
    }
}
