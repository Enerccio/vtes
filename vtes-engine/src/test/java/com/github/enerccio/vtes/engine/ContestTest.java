package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contested unique cards (Rulebook p. 17; docs/design.md, Unique cards and contests): a second copy brought into play
 * turns every copy face down and out of play; each unlock phase its controller pays 1 pool or yields it; a card left
 * alone is unlocked and turned face up in its controller's next unlock phase. Titles contest with blood instead (p. 18).
 */
class ContestTest {

    /**
     * Two Elder Libraries: both face down, out of play; neither gives its +1 hand size (ANK 20221028). Each unlock phase
     * the contest costs 1 pool or a yield, and the copy left alone turns face up in its controller's next unlock phase.
     */
    @Test
    void elderLibraryContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Lauren", 4);
        int bobs = s.card("Bob", "Elder Library", Zone.IN_PLAY);
        int annas = s.card("Anna", "Elder Library", Zone.HAND);
        int anna = s.seat("Anna");
        int bob = s.seat("Bob");
        assertEquals(8, s.g.handSize(bob));
        s.turn("Anna", Phase.MASTER).run("Anna: play Elder Library");
        assertEquals(Zone.CONTESTED, s.c(annas).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(bobs).zone());
        assertEquals(7, s.g.handSize(anna), "contested without modifying the hand size");
        assertEquals(7, s.g.handSize(bob));

        s.turn("Bob", Phase.UNLOCK).run("Bob: pay 1 pool to go on contesting Elder Library");
        assertEquals(29, s.g.player(bob).pool(), log(s));
        s.turn("Anna", Phase.UNLOCK).run("Anna: yield Elder Library");
        assertEquals(Zone.ASH_HEAP, s.c(annas).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(bobs).zone(), "face up only in its controller's next unlock phase");
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(Zone.IN_PLAY, s.c(bobs).zone(), log(s));
        assertEquals(8, s.g.handSize(bob));
        assertEquals(29, s.g.player(bob).pool(), "nothing to pay once it is face up");
    }

    /** You cannot contest your own card (p. 17): a second copy you would play is not offered. */
    @Test
    void notYourOwnCopy() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Anna", "Elder Library", Zone.IN_PLAY);
        s.hand("Anna", "Elder Library");
        s.turn("Anna", Phase.MASTER).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Elder Library")), s.labels().toString());
    }

    /**
     * Dreams of the Sphinx can't be locked "in response to" another copy being played (RBK 2-card-types): the second
     * copy is contested as it enters play, with no impulse in between, so Bob is never offered his.
     */
    @Test
    void dreamsOfTheSphinxNotInResponse() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Lauren", 4);
        int bobs = s.card("Bob", "Dreams of the Sphinx", Zone.IN_PLAY);
        int annas = s.card("Anna", "Dreams of the Sphinx", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Dreams of the Sphinx");
        assertEquals(Zone.CONTESTED, s.c(bobs).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(annas).zone());
        assertFalse(offered(s, "Bob", "Dreams of the Sphinx"), asked(s));
    }

    /**
     * Anarch Convert's "as he enters play" ability can be used before he enters a contest with another in play, which is
     * not self-contesting (LSJ 20080526): removed from the game, so there is no contest; declined, both are contested.
     */
    @Test
    void anarchConvertBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lauren", 3);
        int bobs = s.ready("Bob", "Anarch Convert", 1);
        int convert = s.uncontrolled("Anna", "Anarch Convert", 1);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Anarch Convert to the ready region", "Anna: use Anarch Convert",
                "Anna: Lauren");
        assertEquals(Zone.REMOVED, s.c(convert).zone(), log(s));
        assertEquals(Zone.READY, s.c(bobs).zone(), "no contest");

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Lauren", 3);
        int bobs2 = t.ready("Bob", "Anarch Convert", 1);
        int convert2 = t.uncontrolled("Anna", "Anarch Convert", 1);
        t.turn("Anna", Phase.INFLUENCE).run("Anna: move Anarch Convert to the ready region", "Anna: no");
        assertEquals(Zone.CONTESTED, t.c(convert2).zone(), log(t));
        assertEquals(Zone.CONTESTED, t.c(bobs2).zone());
        assertEquals(1, t.c(convert2).counters(), "with its blood");
    }

    /**
     * Erlik's "as he enters play" distribution comes before the contest, not after (LSJ 20080526): he goes face down
     * with the blood he kept.
     */
    @Test
    void erlikBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bobs = s.ready("Bob", "Erlik", 5);
        int erlik = s.uncontrolled("Anna", "Erlik", 10);
        int egothha = s.uncontrolled("Anna", "Egothha", 0);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Erlik to the ready region", "Anna: 1 blood to Egothha",
                "Anna: 1 blood to Egothha", "Anna: stop");
        assertEquals(2, s.c(egothha).counters(), log(s));
        assertEquals(Zone.CONTESTED, s.c(erlik).zone(), log(s));
        assertEquals(8, s.c(erlik).counters(), "face down with the blood he kept");
        assertEquals(Zone.CONTESTED, s.c(bobs).zone());
        assertEquals(7, s.g.handSize(s.seat("Anna")), "no +1 hand size while contested");
    }

    /**
     * A contested Secure Haven is not burned when its vampire goes to torpor, nor when it comes back while the vampire
     * is in torpor (RTR 19960124): it goes back on the vampire.
     */
    @Test
    void secureHavenContested() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 3);
        int haven = s.on("Anna", "Secure Haven", lauren);
        s.ready("Bob", "Trevon Parker", 4);
        int bobs = s.card("Bob", "Secure Haven", Zone.HAND);
        s.turn("Bob", Phase.MASTER).run("Bob: play Secure Haven", "Bob: Trevon Parker");
        assertEquals(Zone.CONTESTED, s.c(haven).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(bobs).zone());
        s.g.sendToTorpor(lauren);
        s.turn("Bob", Phase.UNLOCK).run("Bob: yield Secure Haven");
        assertEquals(Zone.ASH_HEAP, s.c(bobs).zone(), log(s));
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(Zone.ON_CARD, s.c(haven).zone(), log(s));
        assertEquals(lauren, s.c(haven).host());
    }

    /** The Coven contests as it is played, and its trifle's master phase action is still gained (RBK contested-cards). */
    @Test
    void contestedTrifleStillGivesTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Lauren", 4);
        s.card("Bob", "Coven, The", Zone.IN_PLAY);
        int coven = s.card("Anna", "Coven, The", Zone.HAND);
        s.hand("Anna", "Elder Library");
        s.turn("Anna", Phase.MASTER).run("Anna: play Coven, The", "Anna: play Elder Library");
        assertEquals(Zone.CONTESTED, s.c(coven).zone(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Elder Library")), "a second master card: " + log(s));
    }

    /**
     * A contested title card is turned face down, out of play, and the action it provides can't be used
     * (LSJ 20070808-2): two barons of Perth, and neither Fee Stake can be burned by referendum.
     */
    @Test
    void contestedTitleCardGivesNoAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 6);
        s.c(a).sect = "Anarch";
        int b = s.ready("Bob", "Lauren", 6);
        s.c(b).sect = "Anarch";
        s.on("Anna", "Fee Stake: Perth", a);
        s.on("Bob", "Fee Stake: Perth", b);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Fee Stake")), s.labels().toString());
    }
}
