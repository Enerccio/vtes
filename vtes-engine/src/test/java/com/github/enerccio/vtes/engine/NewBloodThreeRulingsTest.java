package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of New Blood III's cards. */
class NewBloodThreeRulingsTest {

    /** Bone Shambler: a copy recruited this turn may be locked for the other's +1 bleed (ANK 20180517). */
    @Test
    void boneShamblerLocksAFreshCopy() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Monica Giovanni", 6);
        int a = s.ready("Anna", "Bone Shambler", 1);
        s.hand("Anna", "Bone Shambler");
        s.ready("Bob", "Baixinho", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Monica Giovanni recruits Bone Shambler [obl]", "Bob: no block");
        int fresh = s.g.player(s.seat("Anna")).zone(Zone.READY).stream()
                .filter(x -> x != a && s.g.name(x).equals("Bone Shambler")).findFirst().orElseThrow();
        s.run("Anna: Bone Shambler bleeds Bob", "Anna: use Bone Shambler \"bleed\"", "Anna: Bone Shambler");
        assertTrue(s.c(fresh).locked || s.c(a).locked, log(s));
        assertTrue(log(s).contains("bleeds Bob for 2"), log(s) + asked(s) + s.labels());
    }

    /** Rotting Behemoth: its controller may choose not to remove a card from the ash heap, and it is burned (LSJ 20030701-2). */
    @Test
    void rottingBehemothMayBeBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Monica Giovanni", 6);
        s.card("Anna", "Baixinho", Zone.ASH_HEAP);
        s.hand("Anna", "Rotting Behemoth");
        s.ready("Bob", "Ayelech", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Monica Giovanni recruits Rotting Behemoth [obl]", "Bob: no block");
        // remove the ally or vampire in the ash heap, or burn the Behemoth
        assertTrue(s.labels().contains("burn") && s.labels().stream().anyMatch(l -> l.contains("remove_from_game")), log(s) + s.labels());
        s.run("Anna: burn");
        assertTrue(log(s).contains("Rotting Behemoth is burned") || s.g.player(0).cards(Zone.ASH_HEAP).stream()
                .anyMatch(x -> s.g.name(x).equals("Rotting Behemoth")), log(s));
    }

    /** Rotting Behemoth paying its last life for its action: the action succeeds and combat ends at once (LSJ 20080512). */
    @Test
    void rottingBehemothLastLife() {
        Scenario s = Scenario.table("Anna", "Bob");
        int r = s.ready("Anna", "Rotting Behemoth", 1);
        s.ready("Bob", "Ayelech", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Rotting Behemoth action: enter combat", "Anna: Bob", "Anna: Ayelech", "Bob: no block");
        assertEquals(Zone.ASH_HEAP, s.c(r).zone(), log(s));
        assertFalse(log(s).contains("strikes"), log(s));
    }
}
