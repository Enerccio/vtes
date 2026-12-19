package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sabbat Preconstructed (2019) and the promos up to the 2020 Promo Pack 2: every card runs, a scenario for each new
 * vampire.
 */
class SabbatPreconstructedTest {

    static List<Card> sabbatPreconstructed() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("SP") || c.sets().stream().anyMatch(p -> p.startsWith("Promo-2019")
                || p.startsWith("Promo-20200511"))).toList();
    }

    @Test
    void everySabbatPreconstructedCardRuns() {
        assertEquals(List.of(), problems(sabbatPreconstructed()));
    }

    /** Charles Delmare: 1 optional press each combat, so a second round. */
    @Test
    void charlesDelmarePresses() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Charles Delmare", 8);
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Charles Delmare bleeds Bob", "Bob: Brandon Grime blocks", "Anna: press");
        assertTrue(log(s).contains("round 2"), log(s));
    }

    /** Rurik Rakoczy: +1 bleed while Ludmijla Rakoczy is ready, anyone's. */
    @Test
    void rurikBleedsMoreWithLudmijla() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rurik Rakoczy", 6);
        s.ready("Bob", "Ludmijla Rakoczy", 4);
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Rurik Rakoczy bleeds Bob", "Bob: no block");
        assertEquals(before - 2, s.pool("Bob"), log(s));
    }

    /** Lady Vadislava burns 1 blood to make her hand strikes aggravated that round. */
    @Test
    void ladyVadislavaAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Lady Vadislava", 6);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Lady Vadislava bleeds Bob", "Bob: Brandon Grime blocks", "Anna: use Lady Vadislava");
        assertEquals(4, s.c(v).counters, "1 burned, 1 damage: " + log(s));
        assertEquals(Zone.TORPOR, s.c(b).zone, "an aggravated hand strike: " + log(s));
    }

    /** Lord Leopold Valdemar strikes, ranged, to steal 2 blood. */
    @Test
    void leopoldSteals() {
        Scenario s = Scenario.table("Anna", "Bob");
        int l = s.ready("Anna", "Lord Leopold Valdemar", 4);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Lord Leopold Valdemar bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: steal 2 blood or life");
        assertEquals(5, s.c(l).counters, "2 stolen, 1 damage: " + log(s));
    }

    /** Nefertiti fetches an Aabbt Kindred from the crypt as a +1 stealth action. */
    @Test
    void nefertitiFetchesAabbtKindred() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 201520, Zone.READY, 10);
        s.crypt("Anna", "Aabbt Kindred", "Claus Wegener");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Nefertiti action: search", "Bob: no block", "Anna: Aabbt Kindred");
        assertTrue(s.g.player(0).zone(Zone.UNCONTROLLED).stream().anyMatch(i -> s.g.name(i).equals("Aabbt Kindred")), log(s));
    }

    /** Merged, Nefertiti can unlock during your minion phase. */
    @Test
    void mergedNefertitiUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = AnarchsTest.put(s, "Anna", 201042, Zone.READY, 8);
        int adv = AnarchsTest.put(s, "Anna", 201520, Zone.UNCONTROLLED, 2);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Nefertiti with Nefertiti");
        assertEquals(adv, s.c(base).merged, log(s));
        s.c(base).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: use Nefertiti \"unlock\"");
        assertFalse(s.c(base).locked, log(s));
    }

    /** Benedito, a Lanterna and Jacques Rouge are barons of their cities: 2 votes each. */
    @Test
    void baronsVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.ready("Anna", "Benedito, a Lanterna", 6);
        int j = s.ready("Anna", "Jacques Rouge", 6);
        assertEquals(2, s.g.votes(b), log(s));
        assertEquals(2, s.g.votes(j), log(s));
    }
}
