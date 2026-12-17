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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Third Edition (2006) and its promos of 2006: every card runs, a scenario for each kernel piece it brought. */
class ThirdEditionTest {

    static final Set<String> SETS = Set.of("Third", "Promo-20060710", "Promo-20060902", "Promo-20061026", "Promo-20061101",
            "Promo-20061126");

    static List<Card> third() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everyThirdEditionCardRuns() {
        assertEquals(List.of(), problems(third()));
    }

    /** Cracking the Wall: the loser discards their hand; a tie makes each discard 1 card at random. */
    @Test
    void crackingTheWallLoserDiscardsHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alicia Barrows", 3);
        s.hand("Anna", "Cracking the Wall");
        s.hand("Bob", "Deflection", "Deflection", "Deflection");
        s.turn("Anna", Phase.MASTER).run("Anna: play Cracking the Wall", "Anna: Bob", "Bob: scissors", "Anna: rock");
        assertTrue(log(s).contains("Bob loses and discards their hand"), log(s));
        assertEquals(3, s.g.player(1).zone(Zone.ASH_HEAP).size(), log(s));
    }

    @Test
    void crackingTheWallTie() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alicia Barrows", 3);
        s.hand("Anna", "Cracking the Wall", "Deflection");
        s.hand("Bob", "Deflection", "Deflection");
        s.turn("Anna", Phase.MASTER).run("Anna: play Cracking the Wall", "Anna: Bob", "Bob: rock", "Anna: rock");
        assertTrue(log(s).contains("a tie: each discards 1 card at random"), log(s));
        assertEquals(1, s.g.player(1).zone(Zone.ASH_HEAP).size(), log(s));
    }

    /** Yawp Court: before the referendum a Sabbat vampire enters combat with the acting vampire; no referendum if it is not ready. */
    @Test
    void yawpCourtNoReferendumAfterTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamo = s.ready("Anna", "Tamoszius", 1);
        s.hand("Anna", "Kine Resources Contested");
        s.card("Bob", "Yawp Court", Zone.IN_PLAY);
        s.ready("Bob", "Hektor", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: use Yawp Court",
                "Bob: Hektor");
        assertTrue(log(s).contains("no referendum"), log(s));
        assertEquals(Zone.TORPOR, s.c(tamo).zone, log(s));
    }

    @Test
    void yawpCourtDamageThenReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.card("Bob", "Yawp Court", Zone.IN_PLAY);
        int h = s.ready("Bob", "Antón de Concepción", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: use Yawp Court",
                "Bob: Antón", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertTrue(log(s).contains("referendum:"), log(s));
        assertTrue(s.c(h).counters < 5, log(s));
    }

    /** Servius: +1 hand size for each ready vampire above capacity 7 a Methuselah controls. */
    @Test
    void serviusHandSize() {
        Scenario s = Scenario.table("Anna", "Bob");
        int base = s.g.handSize(1);
        s.ready("Anna", "Servius Marius Pustula", 3);
        s.ready("Bob", "Arika", 3);
        assertEquals(base + 1, s.g.handSize(1));
    }

    /** Orlando: your vampires' votes are doubled at the tally. */
    @Test
    void orlandoDoublesVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Orlando Oriundus", 4);
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Anna: Orlando Oriundus: 1 vote for");
        assertTrue(log(s).contains("passes, 3 to 0"), log(s));
    }

    /** Nickolai gains a level of a Discipline another of your ready vampires has at superior. */
    @Test
    void nickolaiLearns() {
        Scenario s = Scenario.table("Anna", "Bob");
        int n = s.ready("Anna", "Nickolai, The Survivor", 4);
        s.ready("Anna", "Arika", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Nickolai, The Survivor action: Discipline", "Anna: FOR");
        assertTrue(s.g.has(n, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.FORTITUDE, false)), log(s));
    }

    /** Hektor: Baali get +1 bleed against his controller. */
    @Test
    void hektorBaaliBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hektor", 4);
        s.ready("Bob", "Nergal", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Nergal bleeds Anna");
        assertTrue(log(s).contains("Nergal bleeds Anna for 4"), log(s)); // 1, +2 his own, +1 Hektor's
    }

    /** Danse Macabre: once this turn, after a successful action, the vampire may burn a blood to unlock. */
    @Test
    void danseMacabreUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int h = s.ready("Anna", "Hektor", 4);
        s.hand("Anna", "Danse Macabre");
        s.turn("Anna", Phase.MASTER).run("Anna: play Danse Macabre", "Anna: Hektor", "Anna: Hektor bleeds Bob", "Anna: yes");
        assertFalse(s.c(h).locked, log(s));
        assertEquals(3, s.c(h).counters, log(s));
    }
}
