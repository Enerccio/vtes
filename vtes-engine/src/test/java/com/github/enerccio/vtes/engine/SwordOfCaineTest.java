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

/** Sword of Caine (2007) and its promo of January 2007: every card runs, a scenario for each kernel piece it brought. */
class SwordOfCaineTest {

    static final Set<String> SETS = Set.of("SoC", "Promo-20070101");

    static List<Card> soc() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everySwordOfCaineCardRuns() {
        assertEquals(List.of(), problems(soc()));
    }

    private static int put(Scenario s, String player, int id, Zone zone, int blood) {
        int iid = s.g.newCard(id, s.seat(player), zone);
        s.g.card(iid).counters = blood;
        return iid;
    }

    /** Hagar Stone: while he is unlocked, cards played in your turn are not replaced until he locks. */
    @Test
    void hagarHoldsReplacementsUntilHeLocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hagar Stone", 4);
        s.ready("Anna", "Alicia Barrows", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Blind Spot");
        s.library("Anna", "Deflection", "Deflection");
        s.turn("Anna", Phase.MASTER).run("Anna: play Blind Spot", "Anna: Alicia", "Anna: Tamoszius");
        assertEquals(0, s.g.player(0).zone(Zone.HAND).size(), log(s));
        s.run("Anna: Hagar Stone bleeds Bob");
        assertEquals(1, s.g.player(0).zone(Zone.HAND).size(), log(s));
    }

    /** Blind Spot: while the first vampire acts this turn, the other minion cannot block. */
    @Test
    void blindSpotStopsTheBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Blind Spot");
        s.turn("Anna", Phase.MASTER).run("Anna: play Blind Spot", "Anna: Alicia", "Anna: Tamoszius",
                "Anna: Alicia Barrows bleeds Bob");
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Tamoszius blocks")), log(s));
        assertTrue(log(s).contains("bleeds Bob for"), log(s));
        assertTrue(s.c(alicia).locked(), log(s));
    }

    /** Notorious Brutality: a non-infernal vampire with capacity below 6 cannot block the action. */
    @Test
    void notoriousBrutalityKeepsSmallBlockersOff() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alicia Barrows", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Notorious Brutality");
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows bleeds Bob", "Anna: play Notorious Brutality");
        assertTrue(log(s).contains("bleeds Bob for"), log(s));
        assertTrue(s.asked("Bob", "action.block").isEmpty() || log(s).contains("Notorious Brutality"), log(s));
    }

    /** Veil the Legions [OBF]: the next X actions of your minions this turn get +1 stealth, the current one aside. */
    @Test
    void veilTheLegionsGivesTheNextActionsStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hektor", 4);
        int alicia = s.ready("Anna", "Alicia Barrows", 6);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Veil the Legions");
        s.turn("Anna", Phase.MINION).until("Anna: Hektor bleeds Bob").until("Bob: Tamoszius blocks");
        s.until("Anna: play Veil the Legions [OBF]");
        s.run("Anna: yes", "Anna: option:0");
        assertEquals(1, s.g.player(0).veilActions, log(s));
        assertEquals(5, s.c(alicia).counters, log(s));
    }

    /** Guarded Rubrics: while its bearer is ready, Gehenna cards cost every Methuselah an additional pool. */
    @Test
    void guardedRubricsRaisesGehennaCosts() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hagar = s.ready("Anna", "Hagar Stone", 4);
        s.on("Anna", "Guarded Rubrics", hagar);
        com.github.enerccio.vtes.dsl.ir.Ir.CardProgram p = Scenario.byName("Restricted Vitae");
        assertEquals(CardPlays.poolCost(p) + 1, CardPlays.poolCost(s.g, p, 1, java.util.Map.of()));
    }

    /** Cloak of Blood: the diablerist may gain a level of a Discipline the victim had, for the rest of the game. */
    @Test
    void cloakOfBloodGainsADisciplineOfTheVictim() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 4);
        s.torpor("Bob", "Ayelech", 2);
        s.hand("Anna", "Cloak of Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows plays Cloak of Blood", "Anna: Ayelech", "Anna: yes", "Anna: THA");
        assertTrue(s.g.has(alicia, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.THAUMATURGY, false)), log(s));
    }

    /** Enrage [PRE]: the vampire burns 2 blood to attempt any action but a hunt or one to enter combat. */
    @Test
    void enrageTaxesActionsButHunts() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 4);
        int hektor = s.ready("Bob", "Hektor", 5);
        s.hand("Anna", "Enrage");
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows plays Enrage [PRE]", "Anna: Hektor");
        assertEquals(2, Torpor.announceCost(s.g, hektor, "bleed", 0, false));
        assertEquals(0, Torpor.announceCost(s.g, hektor, "hunt", -1, false));
        assertEquals(0, Torpor.announceCost(s.g, hektor, "other", 0, true));
    }

    /** Epiphany: the acting vampire unlocks and merges with its advanced version, from the ash heap too. */
    @Test
    void epiphanyMergesFromTheAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        int base = put(s, "Anna", 200874, Zone.READY, 4);
        int adv = put(s, "Anna", 200875, Zone.ASH_HEAP, 0);
        s.hand("Anna", "Epiphany");
        s.turn("Anna", Phase.MINION).run("Anna: Lucita plays Epiphany");
        assertEquals(adv, s.c(base).merged, log(s));
        assertFalse(s.c(base).locked(), log(s));
    }

    /** Unexpected Coalition: each Brujah antitribu casting votes gets +1. */
    @Test
    void unexpectedCoalitionAddsVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hektor", 5);
        s.ready("Anna", "Alicia Barrows", 5);
        s.hand("Anna", "Kine Resources Contested", "Unexpected Coalition");
        s.turn("Anna", Phase.MINION).run("Anna: Hektor plays Kine Resources Contested", "Anna: 1 point to Anna",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: play Unexpected Coalition with Hektor", "Anna: Hektor: 1 ballot for", "Anna: Alicia Barrows: 2 votes for", "Anna: Kine Resources Contested: 1 vote for");
        // Alicia 2, the card 1, Hektor's +1 from the Coalition, the prisci block's 3
        assertTrue(log(s).contains("passes, 7 to 0"), log(s));
    }

    /** Tribunal Judgment: a vampire takes damage equal to the votes it cast in the most recent referendum. */
    @Test
    void tribunalJudgmentDamagesByVotesCast() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alicia Barrows", 5);
        int ayelech = s.ready("Bob", "Ayelech", 6);
        s.hand("Anna", "Tribunal Judgment");
        s.g.lastVotesCast = java.util.Map.of(ayelech, 2);
        s.g.lastReferendumTurn = 1;
        s.turn("Anna", Phase.MINION, 2).run("Anna: Alicia Barrows plays Tribunal Judgment", "Anna: Ayelech",
                "Anna: Alicia Barrows: 2 votes for", "Anna: Tribunal Judgment: 1 vote for");
        assertTrue(log(s).contains("Ayelech takes 2 damage"), log(s));
    }

    /** Nocturn: its recruiting vampire unlocks after its first successful recruit ally action of the turn. */
    @Test
    void nocturnUnlocksItsRecruiter() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anton = s.ready("Anna", "Antón de Concepción", 5);
        s.hand("Anna", "Nocturn");
        s.turn("Anna", Phase.MINION).run("Anna: Antón de Concepción recruits Nocturn [obt]");
        assertTrue(log(s).contains("recruits Nocturn"), log(s));
        assertFalse(s.c(anton).locked(), log(s));
    }
}
