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
 * Fifth Edition (2020), with its precons, the Secrets of New York and New Blood Brazil bundles and the promos of 2020:
 * every card runs, a scenario for each kernel piece.
 */
class FifthEditionTest {

    static List<Card> fifthEdition() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("V5") || c.sets().stream().anyMatch(p -> p.startsWith("Promo-2020")
                && !p.startsWith("Promo-20200511"))).toList();
    }

    @Test
    void everyFifthEditionCardRuns() {
        assertEquals(List.of(), problems(fifthEdition()));
    }

    /** Samira, a primogen, cannot cast votes against a referendum a prince calls. */
    @Test
    void samiraCannotVoteAgainstAPrince() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hellene Panhard", 7);
        s.ready("Bob", "Samira", 5);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Hellene Panhard plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        List<String> bob = s.asked("Bob", "referendum.polling").stream().flatMap(q -> q.options().stream())
                .map(Question.Option::label).toList();
        assertTrue(bob.contains("Samira: 1 vote for"), bob.toString());
        assertFalse(bob.contains("Samira: 1 vote against"), bob.toString());
    }

    /** Hellene Panhard is stunned after a referendum she called fails: she doesn't unlock in the next unlock phase. */
    @Test
    void helleneStunnedAfterAFailedReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        int h = s.ready("Anna", "Hellene Panhard", 7);
        s.ready("Bob", "Samira", 5);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION, 2);
        s.g.turnLimit(5);
        s.run("Anna: Hellene Panhard plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: burn the Edge: 1 vote against", "Bob: end the minion phase");
        assertTrue(log(s).contains("the referendum fails"), log(s));
        // Anna's turn 4 passes with Hellene stunned, not unlocked, on to Bob's turn 5
        assertEquals(s.seat("Bob"), s.g.turnPlayer, log(s));
        assertEquals(5, s.g.turnNumber, log(s));
        assertTrue(s.c(h).locked, "stunned through Anna's next unlock phase: " + log(s));
        s.g.turnLimit(7);
        s.run("Bob: end the minion phase");
        assertEquals(s.seat("Anna"), s.g.turnPlayer, log(s));
        assertFalse(s.c(h).locked, "unlocked in the unlock phase after: " + log(s));
    }

    /** Parijat: a minion burns the top card of its library to attempt to block a wraith or zombie ally. */
    @Test
    void parijatBlockersBurnALibraryCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Parijat, the Dark Oracle", 7);
        s.ready("Anna", "Aggressive Corpse", 3);
        s.ready("Bob", "Lauren", 3);
        s.library("Bob", "Bonding", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Aggressive Corpse bleeds Bob", "Bob: Lauren blocks");
        assertTrue(log(s).contains("Lauren burns Bonding from the top of the library to attempt to block"), log(s));
    }

    /** Parijat: with an empty library, no block of a wraith or zombie ally. */
    @Test
    void parijatNoBlockWithAnEmptyLibrary() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Parijat, the Dark Oracle", 7);
        s.ready("Anna", "Aggressive Corpse", 3);
        s.ready("Bob", "Lauren", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Aggressive Corpse bleeds Bob");
        assertTrue(s.asked("Bob", "action.block").stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Lauren blocks")), log(s));
    }

    /** Consign to Oblivion [OBL]: reaction cards cost 1 more blood and are not replaced until the end of the action. */
    @Test
    void consignToOblivionDelaysReactions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lenelle, Mambo of Birmingham", 6);
        int b = s.ready("Bob", "Samira", 5);
        s.hand("Anna", "Consign to Oblivion");
        s.hand("Bob", "Protected District");
        s.library("Bob", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Lenelle, Mambo of Birmingham bleeds Bob",
                "Anna: play Consign to Oblivion [OBL] with Lenelle, Mambo of Birmingham", "Bob: no block",
                "Bob: play Protected District");
        assertEquals(4, s.c(b).counters, "1 more blood: " + log(s));
        assertTrue(log(s).contains("Protected District is not replaced until the end of the action"), log(s));
    }

    /** Vial of Zapathasura's Vitae cannot be moved or stolen; burned, its Ravnos goes to torpor. */
    @Test
    void vialCannotBeMoved() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Sasha Miklos", 6);
        int vial = s.on("Anna", "Vial of Zapathasura's Vitae", v);
        assertTrue(s.g.unmovable(vial));
        s.turn("Anna", Phase.MINION);
        s.g.burn(vial);
        s.run();
        assertEquals(Zone.TORPOR, s.c(v).zone(), log(s));
    }

    /** Porto de Santos: each Methuselah moves one of the top 3 cards of their crypt to the uncontrolled region. */
    @Test
    void portoDeSantos() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Porto de Santos");
        s.crypt("Anna", "Lauren", "Ayelech", "Nassir", "Trevon Parker");
        s.crypt("Bob", "Lauren", "Ayelech");
        s.turn("Anna", Phase.MASTER).run("Anna: play Porto de Santos", "Anna: Ayelech", "Bob: Lauren");
        assertEquals(1, s.g.player(0).cards(Zone.UNCONTROLLED).size(), log(s));
        assertEquals(1, s.g.player(1).cards(Zone.UNCONTROLLED).size(), log(s));
        assertEquals("Trevon Parker", s.g.name(s.g.player(0).cards(Zone.CRYPT).getFirst()), log(s));
    }

    /** Mulher de Branco stays if three ash heap cards are removed from the game, else it burns. */
    @Test
    void mulherDeBranco() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Lenelle, Mambo of Birmingham", 6);
        s.hand("Anna", "Mulher de Branco");
        for (String c : List.of("Bonding", "Deflection", "Vessel")) {
            s.card("Anna", c, Zone.ASH_HEAP);
        }
        s.turn("Anna", Phase.MINION).run("Anna: Lenelle, Mambo of Birmingham recruits Mulher de Branco", "Anna: foreach");
        String l = log(s);
        assertTrue(s.g.player(0).cards(Zone.READY).stream().anyMatch(c -> s.g.name(c).equals("Mulher de Branco")), l);
        assertEquals(0, s.g.player(0).cards(Zone.ASH_HEAP).size(), l);
    }

    /** Marchesa Liliana removes 7 ash heap cards from the game for +1 bleed. */
    @Test
    void lilianaRemovesSeven() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Marchesa Liliana", 6);
        for (int i = 0; i < 7; i++) {
            s.card("Anna", "Bonding", Zone.ASH_HEAP);
        }
        s.turn("Anna", Phase.MINION).run("Anna: Marchesa Liliana bleeds Bob", "Anna: use Marchesa Liliana \"bleed\"");
        assertEquals(0, s.g.player(0).cards(Zone.ASH_HEAP).size(), log(s));
    }
}
