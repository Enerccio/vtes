package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sabbat (1996), ported card by card: its crypt first (the Sabbat clans and the Panders, the prisci, bishops,
 * archbishops and cardinals), each kernel piece it brought with a scenario.
 */
class SabbatTest {

    static List<Card> sabbat(boolean crypt) {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("Sabbat") && (c instanceof Card.Crypt) == crypt).toList();
    }

    @Test
    void everySabbatVampireRuns() {
        List<Card> crypt = sabbat(true);
        assertEquals(110, crypt.size());
        assertEquals(List.of(), problems(crypt));
    }

    /** Library cards not yet ported, by name. */
    static final java.util.Set<String> WAITING = java.util.Set.of();

    @Test
    void everyScriptedSabbatLibraryCardRuns() {
        List<Card> lib = sabbat(false).stream().filter(c -> !WAITING.contains(c.name())).toList();
        assertEquals(List.of(), problems(lib));
    }

    /**
     * The prisci block (Rulebook p. 40): each ready priscus has 1 ballot, and the side with more ballots in the
     * sub-referendum gains the block's 3 votes. Kendrick's ballot against beats the calling card's 1 vote.
     */
    @Test
    void prisciBlockVotesWithTheBallots() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Kendrick", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: Kendrick: 1 ballot against");
        assertTrue(s.g.log().contains("the prisci block casts 3 votes against, 1 ballots to 0"), log(s));
        assertTrue(s.g.log().contains("the referendum fails, 1 to 3"), log(s));
    }

    /** Gratiano's "+1 ballot": 2 ballots for, against Kendrick's 1, so the block votes for. A tie abstains. */
    @Test
    void gratianoHasTwoBallots() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gratiano", 3);
        s.ready("Bob", "Kendrick", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Gratiano plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Gratiano: 2 ballots for", "Anna: Kine Resources Contested: 1 vote for",
                "Bob: Kendrick: 1 ballot against");
        assertTrue(s.g.log().contains("the referendum passes, 4 to 0"), log(s));
    }

    /**
     * Ian Forestal "may play cards that require a Discipline as though he has the basic level of that Discipline": Aire
     * of Elation's [pre] mode, not its [PRE] one; a Master: Discipline card gives him the superior level.
     */
    @Test
    void ianForestalPlaysAnyBasicDiscipline() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ian Forestal", 4);
        s.hand("Anna", "Aire of Elation");
        s.turn("Anna", Phase.MINION).run("Anna: Ian Forestal bleeds Bob");
        String asked = asked(s);
        assertTrue(asked.contains("Aire of Elation [pre]"), asked);
        assertFalse(asked.contains("Aire of Elation [PRE]"), asked);
    }

    /**
     * "Jimmy Dunn cannot be contested; if a second Jimmy would enter play, burn the first Jimmy in play instead of
     * contesting him."
     */
    @Test
    void jimmyDunnBurnsTheFirstInsteadOfContesting() {
        Scenario s = Scenario.table("Anna", "Bob");
        int first = s.ready("Bob", "Jimmy Dunn", 4);
        int second = s.ready("Anna", "Jimmy Dunn", 4);
        s.g.checkContest(second);
        assertEquals(Zone.ASH_HEAP, s.c(first).zone(), log(s));
        assertEquals(Zone.READY, s.c(second).zone(), log(s));
    }

    /** Ayelea's control "until the end of your next turn": not this turn's end, the next one of hers. */
    @Test
    void ayeleaControlsUntilTheEndOfTheNextTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelea, The Manipulator", 5);
        int brooke = s.ready("Bob", "Brooke", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelea, The Manipulator action: take control", "Anna: Bob", "Anna: Brooke",
                "Bob: no block");
        assertEquals(s.seat("Anna"), s.g.controller(brooke), log(s));
        s.g.endTemporaryControl(); // this turn ends
        assertEquals(s.seat("Anna"), s.g.controller(brooke), log(s));
        s.g.turnNumber += 2; // Anna's next turn ends
        s.g.turnPlayer = s.seat("Anna");
        s.g.endTemporaryControl();
        assertEquals(s.seat("Bob"), s.g.controller(brooke), log(s));
    }

    /** Donatien may bleed any Methuselah who attempted an unsuccessful bleed since Anna's last turn, not another one. */
    @Test
    void donatienBleedsWhoFailedABleed() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Donatien", 5);
        s.g.player(s.seat("Carol")).failedBleedTurn = s.g.turnNumber;
        s.turn("Anna", Phase.MINION).run("Anna: Donatien action: bleed", "Anna: Carol");
        assertEquals(28, s.pool("Carol"), log(s)); // the only Methuselah he may bleed, for 2
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** "Gillian cannot perform political actions": no political action card is offered to her. */
    @Test
    void gillianTakesNoPoliticalAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gillian Krader", 2);
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run();
        String asked = s.pending().options().toString();
        assertFalse(asked.contains("Gillian Krader plays Kine Resources Contested"), asked);
        assertTrue(asked.contains("Tamoszius plays Kine Resources Contested"), asked + log(s));
    }

    /** "Rescuing Mitchell from torpor costs +1 blood": 3. */
    @Test
    void mitchellCostsMoreToRescue() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 4);
        s.torpor("Anna", "Mitchell, The Headhunter", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius rescues Mitchell, The Headhunter");
        assertEquals(1, s.c(t).counters(), log(s));
    }

    // ---- the library ---------------------------------------------------------------------------------------------------

    /**
     * Reform Body: a vampire that would be burned by diablerie goes to torpor instead, so the diablerie is unsuccessful:
     * the diablerist gets nothing, and no blood hunt is called (LSJ 19970224).
     */
    @Test
    void reformBodySavesFromDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 2);
        int christine = s.torpor("Bob", "Christine Boscacci", 2);
        s.hand("Bob", "Reform Body");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius diablerises Christine Boscacci", "Bob: play Reform Body [vic]");
        assertEquals(Zone.TORPOR, s.c(christine).zone(), log(s));
        assertEquals(2, s.c(christine).counters(), log(s));
        assertEquals(2, s.c(t).counters(), log(s));
        assertFalse(log(s).contains("blood hunt"), log(s));
    }

    /**
     * Blood of Acid [VIC]: the opposing minion takes environmental aggravated damage equal to the damage it inflicts on
     * the vampire, after the strike damage is prevented (ANK 20170427).
     */
    @Test
    void bloodOfAcidHurtsTheStriker() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        int corine = s.ready("Bob", "Corine Marcón", 4);
        s.hand("Bob", "Blood of Acid");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Corine Marcón blocks",
                "Bob: play Blood of Acid [VIC] with Corine Marcón");
        assertTrue(log(s).contains("Tamoszius takes 1 damage from Blood of Acid"), log(s));
        assertEquals(1, s.c(corine).counters(), log(s)); // 2 for the card, Tamoszius's hand strike mended
        // Corine's hand strike mended, the acid's aggravated point can't be: wounded, to torpor (p. 31)
        assertEquals(Zone.TORPOR, s.c(t).zone(), log(s));
    }

    /** Soul Burn: the opposing vampire's strikes with weapons inflict no damage this round. */
    @Test
    void soulBurnStopsWeaponDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", "Flamethrower", t);
        int ayelech = s.ready("Bob", "Ayelech", 4);
        s.hand("Bob", "Soul Burn");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Bob: strike with Soul Burn [THA]");
        assertEquals(Zone.READY, s.c(ayelech).zone(), log(s));
        assertEquals(3, s.c(ayelech).counters(), log(s)); // the card's 1 blood: the Flamethrower did nothing
    }

    /**
     * Shadow Court Satyr uses the combat card on him as played from hand, as a vampire with the basic level, once each
     * combat; the card stays on him (it is not in play, LSJ 20010716) and is not replaced.
     */
    @Test
    void shadowCourtSatyrUsesItsCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int satyr = s.ready("Bob", "Shadow Court Satyr", 3);
        int card = s.card("Bob", "Primal Instincts", Zone.HAND);
        s.g.store(card, satyr);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Shadow Court Satyr blocks",
                "Bob: strike with Primal Instincts [aus]");
        assertTrue(log(s).contains("dodge"), log(s));
        assertEquals(Zone.STORED, s.c(card).zone(), log(s));
        assertEquals(2, s.c(satyr).counters(), log(s)); // the card's 1 blood paid in life
    }

    /** Guardian Ghoul: a card of another Methuselah would burn a location; its controller burns the ghoul instead. */
    @Test
    void guardianGhoulSavesALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int war = s.ready("Anna", "War Ghoul", 5);
        int ghoul = s.ready("Bob", "Guardian Ghoul", 1);
        int alamut = s.card("Bob", "Alamut", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: use War Ghoul \"burn location\"", "Anna: Alamut",
                "Bob: burn Guardian Ghoul instead");
        assertEquals(Zone.IN_PLAY, s.c(alamut).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(ghoul).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(war).zone(), log(s));
    }

    /** Forced Awakening: the woken vampire that doesn't block burns 1 blood as the action resolves. */
    @Test
    void forcedAwakeningCostsABloodWithoutABlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int corine = s.ready("Bob", "Corine Marcón", 4);
        s.c(corine).locked = true;
        s.hand("Bob", "Forced Awakening");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Forced Awakening with Corine Marcón");
        assertEquals(3, s.c(corine).counters(), log(s));
        // before action resolution (LSJ 19990421): the blood goes before the bleed burns any pool
        String l = log(s);
        assertTrue(l.indexOf("Corine Marcón burns 1 blood") >= 0 && l.indexOf("Corine Marcón burns 1 blood") < l.indexOf("Bob burns"), l);
    }

    /** Forced Awakening: woken, the vampire doesn't block, another does; the blood is burned before the combat. */
    @Test
    void forcedAwakeningBurnsBeforeTheBlockResolves() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int corine = s.ready("Bob", "Corine Marcón", 4);
        s.c(corine).locked = true;
        s.ready("Bob", "Tamoszius", 3);
        s.hand("Bob", "Forced Awakening");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: play Forced Awakening with Corine Marcón",
                "Bob: Tamoszius blocks");
        assertEquals(3, s.c(corine).counters(), log(s));
        String l = log(s);
        assertTrue(l.indexOf("Corine Marcón burns 1 blood") >= 0 && l.indexOf("Corine Marcón burns 1 blood") < l.indexOf("combat"), l);
    }

    /** Camarilla Threat: discarding a card as the discard phase action costs 1 pool more. */
    @Test
    void camarillaThreatTaxesTheDiscard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Camarilla Threat", Zone.IN_PLAY);
        s.hand("Bob", "Forced Awakening");
        s.turn("Bob", Phase.DISCARD).run("Bob: discard Forced Awakening");
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /**
     * Political Seizure contests another Methuselah's location; if that location's last copy would be yielded, the
     * Seizure is burned and its player takes the location.
     */
    @Test
    void politicalSeizureTakesALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alvaro, The Scion of Angelica", 3);
        int alamut = s.card("Bob", "Alamut", Zone.IN_PLAY);
        int seizure = s.card("Anna", "Political Seizure", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Political Seizure", "Anna: Alamut");
        assertEquals(Zone.CONTESTED, s.c(alamut).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(seizure).zone(), log(s));
        s.turn("Bob", Phase.UNLOCK).run("Bob: yield Alamut");
        assertEquals(Zone.ASH_HEAP, s.c(seizure).zone(), log(s));
        assertEquals(s.seat("Anna"), s.g.controller(alamut), log(s));
    }

    /** War Ghoul: with no other ally or retainer to burn as it enters play, it burns itself (RTR 19961113). */
    @Test
    void warGhoulBurnsItselfAlone() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Corine Marcón", 5);
        int ghoul = s.card("Anna", "War Ghoul", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Corine Marcón recruits War Ghoul");
        assertEquals(Zone.ASH_HEAP, s.c(ghoul).zone(), log(s));
    }

    /** Secret Horde put in play with X = 0 has no counters, so it burns at once (LSJ 20070308). */
    @Test
    void secretHordeForNothingBurns() {
        Scenario s = Scenario.table("Anna", "Bob");
        int horde = s.card("Anna", "Secret Horde", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Secret Horde (X = 0)");
        assertEquals(Zone.ASH_HEAP, s.c(horde).zone(), log(s));
    }

    // ---- the Sabbat War precons' own cards ------------------------------------------------------------------------------

    /** Every card of the four Sabbat War precons runs (the decks, `data/decks/sw-*.txt`). */
    @Test
    void everySabbatWarPreconCardRuns() throws java.io.IOException {
        Path root = Path.of(System.getProperty("vtes.root", ".."));
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (String f : List.of("sw-brujah-antitribu.txt", "sw-lasombra.txt", "sw-tzimisce.txt", "sw-ventrue-antitribu.txt")) {
            for (String line : java.nio.file.Files.readAllLines(root.resolve("data/decks").resolve(f))) {
                String[] p = line.split("\t");
                if (p.length >= 3 && p[1].matches("\\d+")) {
                    ids.add(p[1]);
                }
            }
        }
        List<Card> cards = CardDatabase.load(root).all().stream().filter(c -> ids.contains(String.valueOf(c.id()))).toList();
        assertEquals(ids.size(), cards.size());
        assertEquals(List.of(), problems(cards));
    }

    /** Amelia enters combat with a vampire of capacity 3 or less as a +1 stealth (D) action. */
    @Test
    void ameliaEntersCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amelia", 7);
        s.ready("Bob", "Christine Boscacci", 2);
        s.ready("Bob", "Corine Marc\u00f3n", 4);
        s.turn("Anna", Phase.MINION).run();
        String asked = s.pending().options().toString();
        assertTrue(asked.contains("Amelia action: enter combat"), asked);
        s.run("Anna: Amelia action: enter combat", "Anna: Christine Boscacci");
        assertTrue(s.g.log().contains("combat: Amelia and Christine Boscacci"), log(s));
    }

    /** Rabble Razing: every vampire with capacity below 4 burns 1 blood. */
    @Test
    void rabbleRazing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amelia", 7);
        int christine = s.ready("Bob", "Christine Boscacci", 2);
        int corine = s.ready("Bob", "Corine Marc\u00f3n", 4);
        s.hand("Anna", "Rabble Razing");
        s.turn("Anna", Phase.MINION).run("Anna: Amelia plays Rabble Razing", "Anna: Rabble Razing: 1 vote for");
        assertEquals(1, s.c(christine).counters(), log(s));
        assertEquals(4, s.c(corine).counters(), log(s));
    }

    /** Orgy of Blood: as the opposing ally would be burned, each vampire of the blocker's Methuselah gains its cost. */
    @Test
    void orgyOfBloodAsTheAllyBurns() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Political Antagonist", 1);
        int hester = s.ready("Bob", "Hester Reed", 1);
        int greer = s.ready("Bob", "Greer Worder", 1);
        s.hand("Bob", "Orgy of Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Political Antagonist bleeds Bob", "Bob: Hester Reed blocks",
                "Bob: Orgy of Blood");
        String l = log(s) + asked(s);
        assertTrue(l.contains("Orgy of Blood"), l);
        assertEquals(3, s.c(greer).counters(), l);
    }

    /** Shadow Twin [obt] on a retainer: 1 damage, its life lost. */
    @Test
    void shadowTwinDamagesARetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hester Reed", 3);
        int caliban = s.ready("Bob", "Caliban", 6);
        int ghoul = s.on("Bob", "Ghoul Retainer", caliban);
        s.c(ghoul).counters = 2;
        s.hand("Anna", "Shadow Twin");
        s.turn("Anna", Phase.MINION).run("Anna: Hester Reed plays Shadow Twin [obt]", "Anna: Bob", "Anna: Ghoul Retainer");
        assertEquals(1, s.c(ghoul).counters(), log(s) + asked(s));
    }
}
