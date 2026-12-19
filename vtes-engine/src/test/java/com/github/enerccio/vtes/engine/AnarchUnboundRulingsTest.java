package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rulings of Anarch Unbound and Anthology, each a scenario. */
class AnarchUnboundRulingsTest {

    /** The base version in play, merged with the advanced one: the merged vampire has the advanced card's sect (ANK 20180524). */
    static String mergedSect(int base, int advanced, String name) {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.g.newCard(base, s.seat("Anna"), Zone.READY);
        s.c(b).counters = 3;
        s.g.newCard(advanced, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge " + name + " with " + name);
        assertTrue(s.c(b).merged >= 0, log(s));
        return s.g.sect(b);
    }

    @Test
    void mergedAnarchs() {
        assertEquals("Anarch", mergedSect(200313, 200314, "Dancin' Dana"));
        assertEquals("Anarch", mergedSect(200502, 200503, "Gengis"));
        assertEquals("Anarch", mergedSect(200862, 200863, "Louis Fortier"));
        assertEquals("Anarch", mergedSect(200920, 200921, "Marguerite Foccart"));
        assertEquals("Anarch", mergedSect(201325, 201326, "Sundown"));
        assertEquals("Anarch", mergedSect(201498, 201499, "Zack North"));
        assertEquals("Anarch", mergedSect(200223, 200224, "Brunhilde"));
        assertEquals("Camarilla", mergedSect(201242, 201243, "Sarrasine"));
    }

    /** Merged Brunhilde is the Anarch Baron of Stockholm (ANK 20180524). */
    @Test
    void mergedBrunhildeIsABaron() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.g.newCard(200223, s.seat("Anna"), Zone.READY);
        s.c(b).counters = 3;
        s.g.newCard(200224, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Brunhilde with Brunhilde");
        assertEquals("baron", s.g.title(b), log(s));
    }

    /** Sarrasine made Anarch, then merged: Camarilla, the Anarch sect given to the base gone (ANK 20180524). */
    @Test
    void mergedSarrasineDropsHerAnarchSect() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.g.newCard(201242, s.seat("Anna"), Zone.READY);
        s.c(b).counters = 3;
        s.c(b).sect = "Anarch";
        s.g.newCard(201243, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Sarrasine with Sarrasine");
        assertEquals("Camarilla", s.g.sect(b), log(s));
    }

    /** Dust Up [cel] after a limited additional strike this round is not played even for its dodge (ANK 20220204). */
    @Test
    void dustUpNotForTheDodgeAlone() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.c(s.ready("Anna", "Aisha az-Zahra", 6)).sect = "Anarch";
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Lightning Reflexes", "Dust Up");
        s.turn("Anna", Phase.MINION).until("Anna: Aisha az-Zahra bleeds Bob").until("Bob: Tamoszius blocks")
                .until("Anna: play Lightning Reflexes [cel]");
        int from = s.asked.size();
        s.run();
        assertTrue(s.asked.subList(from, s.asked.size()).stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Dust Up [cel]"))), log(s));
    }

    /** Dust Up [pot]'s +2 is part of the hand strike: Ivan Krenyenko's +1 strength adds to it (TOM 19960225). */
    @Test
    void dustUpInheritsTheStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.c(s.ready("Anna", "Ivan Krenyenko", 5)).sect = "Anarch";
        int bob = s.ready("Bob", "Antoinette, She Who Watches", 8);
        s.hand("Anna", "Dust Up");
        s.turn("Anna", Phase.MINION).run("Anna: Ivan Krenyenko bleeds Bob", "Bob: Antoinette, She Who Watches blocks", "Anna: strike with Dust Up [pot]");
        assertEquals(8 - 4, s.c(bob).counters, "2 strength and 2: " + log(s));
    }

    /** Field Training needs a Discipline at superior to choose from (ANK 20180731-2). */
    @Test
    void fieldTrainingNeedsASuperior() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gengis", 3);
        s.c(s.ready("Anna", "Tamoszius", 3)).sect = "Camarilla";
        s.hand("Anna", "Field Training");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(offered(s, "Anna", "Gengis plays Field Training"), log(s));
    }

    /** Field Training and The Red Question: a sect given by another card wins, and the card burns (Writ of Acceptance, LSJ 20100811). */
    @Test
    void redQuestionBurnsUnderWritOfAcceptance() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        int rq = s.card("Anna", "Red Question, The", Zone.HAND);
        s.hand("Anna", "Writ of Acceptance");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: play Red Question, The with Tamoszius");
        assertEquals(t, s.c(rq).host, log(s));
        assertEquals("Anarch", s.g.sect(t), log(s));
        s.c(t).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius equips with Writ of Acceptance");
        assertEquals(Zone.ASH_HEAP, s.c(rq).zone(), log(s));
    }

    @Test
    void fieldTrainingBurnsUnderWritOfAcceptance() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Leumeah", 3);
        int ft = s.card("Anna", "Field Training", Zone.HAND);
        s.hand("Anna", "Writ of Acceptance");
        s.turn("Anna", Phase.MINION).until("Anna: Leumeah plays Field Training").until("Anna: Tamoszius").until("Anna: PRESENCE");
        s.until("Anna: Tamoszius equips with Writ of Acceptance");
        assertEquals(t, s.c(ft).host, log(s));
        s.run();
        assertEquals(Zone.ASH_HEAP, s.c(ft).zone(), log(s));
    }

    /** The Red Question doesn't make its action one that "makes this vampire Anarch" (ANK 20180125). */
    @Test
    void redQuestionIsNoBecomeAnarchAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        int hs = s.card("Anna", "Hackerspace", Zone.IN_PLAY);
        s.hand("Anna", "Red Question, The");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: play Red Question, The with Tamoszius");
        assertEquals("Anarch", s.g.sect(t), log(s));
        assertEquals(0, s.c(hs).counters, "no becomes_anarch: " + log(s));
    }

    /** The Red Question's burn option: not with a non-titled non-Anarch vampire in torpor (LSJ 20091204). */
    @Test
    void redQuestionBurnOptionWithAVampireInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Tamoszius", 1);
        s.hand("Anna", "Red Question, The");
        s.turn("Bob", Phase.UNLOCK).run();
        assertFalse(offered(s, "Anna", "burn option: discard Red Question"), log(s));
    }

    /** Hackerspace and Anarch Convert: a counter as he enters play, another when he makes a vampire Anarch (ANK 20210410). */
    @Test
    void hackerspaceAndAnarchConvert() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int hs = s.card("Anna", "Hackerspace", Zone.IN_PLAY);
        int ac = s.uncontrolled("Anna", "Anarch Convert", 1);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Anarch Convert to the ready region", "Anna: use Anarch Convert", "Anna: Tamoszius",
                "Anna: gain_pool");
        assertEquals(2, s.c(hs).counters, log(s));
        assertEquals(Zone.REMOVED, s.c(ac).zone(), log(s));
    }

    /** Jenna Cross: a cost reduction may be applied first, so that her +1 doesn't apply (Salvador Garcia, ANK 20200709). */
    @Test
    void jennaWithSalvador() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Salvador Garcia", 5);
        int j = s.ready("Anna", "Jenna Cross", 3);
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Field Training");
        s.turn("Anna", Phase.MINION).run("Anna: Jenna Cross plays Field Training", "Anna: Tamoszius", "Anna: Celerity");
        assertEquals(3 - 1, s.c(j).counters, "1, less 1, plus 1: " + log(s));
    }

    /** Salvador Garcia: a card requiring a baron requires an Anarch (Open War, LSJ 20080603). */
    @Test
    void salvadorWithABaronCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Salvador Garcia", 5);
        int baron = s.ready("Anna", "Leumeah", 3);
        s.hand("Anna", "Childe of the Revolution");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah plays Childe of the Revolution");
        assertEquals(3, s.c(baron).counters, "a card requiring a baron costs 1 blood less: " + log(s));
    }

    /** Tori Longwood locks after the minion phase even from torpor (LSJ 20011022). */
    @Test
    void toriLocksInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.torpor("Anna", "Tori Longwood", 1);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.c(t).locked, log(s));
    }

    /** Vulture: an Anarch equipped with a vehicle from hand another way unlocks (Pier 13, PIB 20150105-2). */
    @Test
    void vultureWithPier13() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Vulture", 5);
        int sg = s.ready("Anna", "Gengis", 3);
        s.c(sg).locked = true;
        s.c(sg).sect = "Anarch";
        s.on("Anna", "Pier 13, Port of Baltimore", sg);
        s.hand("Anna", "Sport Bike");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Pier 13, Port of Baltimore \"equip\"", "Anna: Sport Bike", "Anna: yes");
        assertFalse(s.c(sg).locked, log(s));
    }

    /** The Line reduces the blood cost of any card played as an action, a retainer's too (ANK 20181007). */
    @Test
    void theLineOnARetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        s.card("Anna", "Line, The", Zone.IN_PLAY);
        s.hand("Anna", "Robert Carter");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius employs Robert Carter", "Anna: use Line, The");
        assertEquals(3, s.c(t).counters, log(s));
    }

    /** Vivienne Géroux is not Anarch (ANK 20230417). */
    @Test
    void vivienneIsNotAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.card("Anna", "Vivienne Géroux", Zone.READY);
        assertNotEquals("Anarch", s.g.sect(v), log(s));
    }
}
