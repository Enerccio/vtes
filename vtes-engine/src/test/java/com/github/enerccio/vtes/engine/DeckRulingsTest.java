package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Scenarios for the rulings on the cards of the Milestone 2 and 3 decks (Agaitas, Only Barons, Nephando events) that no
 * other scenario covers; each names its ruling. Annotated in {@code rulings-coverage.yaml}.
 */
class DeckRulingsTest {

    static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    /** Whether any question asked of the player offered an option whose label contains the text. */
    static boolean offered(Scenario s, String player, String label) {
        int seat = s.seat(player);
        return s.asked.stream().filter(q -> q.seat() == seat)
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains(label)));
    }

    static String asked(Scenario s) {
        StringBuilder b = new StringBuilder();
        s.asked.forEach(q -> b.append(s.g.seatName(q.seat())).append(' ').append(q.kind()).append(": ")
                .append(q.options().stream().map(Question.Option::label).toList()).append('\n'));
        return b.toString();
    }

    /** Archon Investigation targets the bleeding vampire, so Secure Haven makes it cost 1 more (LSJ 20010817). */
    @Test
    void archonInvestigationAgainstSecureHaven() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bleeder = s.ready("Anna", "Test Bleeder", 4);
        s.on("Anna", "Secure Haven", bleeder);
        s.hand("Bob", "Archon Investigation");
        s.turn("Anna", Phase.MINION).run("Anna: Test Bleeder bleeds Bob", "Bob: play Archon Investigation", "Bob: Test Bleeder");
        assertEquals(Zone.ASH_HEAP, s.c(bleeder).zone(), log(s));
        assertEquals(26, s.pool("Bob"), "3 pool, +1 for Secure Haven");
    }

    /**
     * In the "as played" window only cancels go: Bob can't use The Barrens or Dreams of the Sphinx there to dig for a
     * cancel (RTR 20040501, LSJ 20061207). With the impulse later in the action, he can (ANK 20200616).
     */
    @Test
    void noLocationsInTheAsPlayedWindow() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.hand("Anna", "Test Hex");
        s.card("Bob", "Barrens, The", Zone.IN_PLAY);
        s.card("Bob", "Dreams of the Sphinx", Zone.IN_PLAY);
        s.hand("Bob", "Direct Intervention", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Test Hex", "Anna: Ayelech");
        Question window = s.asked.stream().filter(q -> q.seat() == s.seat("Bob")
                && q.options().stream().anyMatch(o -> o.label().contains("Direct Intervention"))).findFirst().orElseThrow();
        assertTrue(window.options().stream().noneMatch(o -> o.label().contains("Barrens") || o.label().contains("Dreams")),
                String.valueOf(window));
        assertTrue(offered(s, "Bob", "use Barrens, The"), "during the action, with the impulse:\n" + asked(s));
    }

    /**
     * Dreams of the Sphinx's +2 hand size lasts through the discard phase, its discard phase action included, and ends
     * with the turn (LSJ 20100812).
     */
    @Test
    void dreamsHandSizeLastsTheDiscardPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Anna", "Dreams of the Sphinx", Zone.IN_PLAY);
        s.hand("Anna", "Bonding");
        int anna = s.seat("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: use Dreams of the Sphinx \"hand size\"");
        assertEquals(9, s.g.handSize(anna));
        s.run("Anna: end the minion phase");
        assertEquals(Phase.DISCARD, s.g.phase, log(s));
        assertEquals(9, s.g.handSize(anna), "still in the discard phase, for its discard phase action");
    }

    /**
     * Cards not yet replaced count against the hand size (ANK 20180318): Liquidation is not replaced until the discard
     * phase, so with Dreams of the Sphinx's +2 the hand is drawn up to 8 cards, not 9.
     */
    @Test
    void unreplacedCardsCountAgainstTheHandSize() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Anna", "Dreams of the Sphinx", Zone.IN_PLAY);
        s.hand("Anna", "Liquidation", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection");
        for (int i = 0; i < 9; i++) {
            s.library("Anna", "Bonding");
        }
        for (int i = 0; i < 7; i++) {
            s.hand("Bob", "Deflection");
        }
        s.g.handRule = true;
        s.turn("Anna", Phase.MASTER).run("Anna: play Liquidation", "Anna: use Dreams of the Sphinx \"hand size\"");
        assertEquals(8, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), log(s));
    }

    /**
     * Carlton Van Wyk, "since your last turn": from the end of your last turn to now, your current turn included
     * (LSJ 20020429). A diablerie in Bob's turn before qualifies; one in Anna's previous turn does not.
     */
    @Test
    void carltonSinceYourLastTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Carlton Van Wyk", Zone.READY);
        int erlik = s.ready("Bob", "Erlik", 4);
        int egothha = s.ready("Bob", "Egothha", 4);
        // Anna's turns are 3 and 5, Bob's 4
        s.g.player(s.seat("Anna")).previousTurn = 3;
        s.g.player(s.seat("Anna")).lastTurn = 5;
        s.c(erlik).diablerieTurn = 4;
        s.c(egothha).diablerieTurn = 3;
        s.turn("Anna", Phase.DISCARD, 5).run("Anna: use Carlton Van Wyk");
        assertTrue(s.labels().contains("Erlik"), s.labels().toString());
        assertFalse(s.labels().contains("Egothha"), s.labels().toString());
    }

    /** Carlton Van Wyk can use his ability the turn he is recruited (ANK 20180517). */
    @Test
    void carltonTheTurnHeIsRecruited() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int carlton = s.card("Anna", "Carlton Van Wyk", Zone.HAND);
        int erlik = s.ready("Bob", "Erlik", 4);
        s.c(erlik).diablerieTurn = 4;
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech recruits Carlton Van Wyk",
                "Anna: use Carlton Van Wyk", "Anna: Erlik");
        assertEquals(Zone.ASH_HEAP, s.c(carlton).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(erlik).zone());
    }

    /** Emerald Legionnaire's ability is used by a ready one, not from the ash heap (ANK 20180511-1). */
    @Test
    void emeraldLegionnaireNotFromTheAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Erlik", 4);
        s.card("Anna", "Emerald Legionnaire", Zone.ASH_HEAP);
        s.card("Anna", "Emerald Legionnaire", Zone.ASH_HEAP);
        for (int i = 0; i < 7; i++) {
            s.card("Anna", "Deflection", Zone.ASH_HEAP);
        }
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(offered(s, "Anna", "Emerald Legionnaire"), asked(s));
    }

    /**
     * Emerald Legionnaire brings another: no ready Harbinger needed for the new one, its pool cost not paid, and it can
     * use its ability at once (ANK 20180509).
     */
    @Test
    void emeraldLegionnaireBringsAnother() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Erlik", 4);
        s.ready("Anna", "Egothha", 4);
        s.ready("Anna", "Erebus", 4);
        int first = s.card("Anna", "Emerald Legionnaire", Zone.READY);
        int second = s.card("Anna", "Emerald Legionnaire", Zone.ASH_HEAP);
        int third = s.card("Anna", "Emerald Legionnaire", Zone.ASH_HEAP);
        List<String> steps = new ArrayList<>(List.of("Anna: use Emerald Legionnaire", "Anna: card:" + second));
        for (int i = 0; i < 14; i++) {
            int d = s.card("Anna", "Deflection", Zone.ASH_HEAP);
            if (i < 7) {
                steps.add("Anna: card:" + d);
            }
        }
        s.turn("Anna", Phase.UNLOCK).run(steps.toArray(String[]::new));
        int brought = second;
        assertEquals(Zone.READY, s.c(brought).zone(), log(s));
        assertEquals(2, s.c(brought).counters());
        assertEquals(30, s.pool("Anna"), "no pool cost");
        List<Question> unlock = s.asked("Anna", "unlock");
        assertTrue(unlock.getLast().options().stream().anyMatch(o -> o.label().equals("use Emerald Legionnaire")),
                "the new one may use it at once: " + asked(s));
        assertEquals(2, s.labels().stream().filter(l -> l.equals("Emerald Legionnaire bleeds Bob")).count(),
                "and act this turn: " + s.labels());
        assertEquals(Zone.READY, s.c(first).zone());
    }

    /**
     * Learjet with a delayed replacement (Mirror Walk [THA]: not until the next discard phase): the additional card is
     * drawn when the replacement is (PIB 20110718).
     */
    @Test
    void learjetWithADelayedReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", "Learjet", ayelech);
        s.ready("Anna", "Lauren", 4); // so the minion phase waits after the action
        s.ready("Bob", "Trevon Parker", 4);
        s.hand("Anna", "Mirror Walk");
        int replacement = s.card("Anna", "Bonding", Zone.LIBRARY);
        int additional = s.card("Anna", "Deflection", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Mirror Walk [THA]");
        assertEquals(Zone.LIBRARY, s.c(replacement).zone(), "not replaced yet");
        assertEquals(Zone.LIBRARY, s.c(additional).zone());
        s.run("Anna: end the minion phase", "Anna: draw an additional card");
        assertEquals(Zone.HAND, s.c(replacement).zone(), log(s));
        assertEquals(Zone.HAND, s.c(additional).zone(), "drawn with the replacement");
        assertTrue(s.g.log().contains("Anna draws an additional card"), log(s));
    }

    /**
     * Enkil Cog: an action cancelled as it is played (Direct Intervention) leaves the Cog locked and the vampire may act
     * again (LSJ 20081213-1); an action that was taken and ended (The Kiss of Ra) counts (ANK 20210124).
     */
    @Test
    void enkilCogAndCancelledActions() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int erlik = s.ready("Bob", "Erlik", 4);
        int cog = s.on("Bob", "Enkil Cog", erlik);
        s.hand("Bob", "Test Hex");
        s.hand("Carol", "Direct Intervention");
        s.ready("Carol", "Lauren", 4);
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase", "Bob: use Enkil Cog", "Bob: Erlik plays Test Hex",
                "Bob: Lauren", "Carol: play Direct Intervention");
        assertTrue(s.c(cog).locked());
        assertFalse(s.c(erlik).locked(), log(s));
        assertTrue(offered(s, "Bob", "Erlik bleeds"), "Erlik may act again: " + asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Ayelech", 4);
        int erlik2 = t.ready("Bob", "Erlik", 4);
        t.on("Bob", "Enkil Cog", erlik2);
        t.hand("Bob", "Kiss of Ra, The");
        t.turn("Anna", Phase.MINION).run("Anna: end the minion phase", "Bob: use Enkil Cog", "Bob: Erlik bleeds Anna",
                "Anna: Ayelech blocks", "Bob: play Kiss of Ra, The [for]");
        assertEquals(30, t.pool("Anna"), "the action ended");
        assertTrue(t.c(erlik2).locked());
        int kiss = 0;
        for (int i = 0; i < t.asked.size(); i++) {
            if (t.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Kiss of Ra"))) {
                kiss = i;
            }
        }
        assertTrue(t.asked.subList(kiss + 1, t.asked.size()).stream().noneMatch(q -> q.seat() == t.seat("Bob")
                && q.options().stream().anyMatch(o -> o.label().startsWith("Erlik bleeds"))),
                "no second action from the Cog: " + asked(t));
    }

    /**
     * Forced March [cel] is played after resolution, still in the action: other "after resolution" effects can come
     * before or after it (LSJ 19981028); The Anarch Free Press's blood after it.
     */
    @Test
    void forcedMarchThenTheFreePress() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 2);
        s.card("Anna", "Anarch Free Press, The", Zone.IN_PLAY);
        s.hand("Anna", "Forced March");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah hunts", "Anna: play Forced March [cel]",
                "Anna: use Anarch Free Press, The");
        assertFalse(s.c(leumeah).locked(), log(s));
        assertEquals(4, s.c(leumeah).counters(), "hunt 1 and the Free Press's 1");
    }

    /** Forced March [cel] unlocks after a successful action with no effect, for want of a target: fizzled (LSJ 20070411). */
    @Test
    void forcedMarchAfterAFizzledAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 4);
        int lauren = s.ready("Bob", "Lauren", 4);
        s.hand("Anna", "Test Hex", "Forced March");
        s.turn("Anna", Phase.MINION).answer("Anna: Leumeah plays Test Hex").answer("Anna: Lauren");
        s.pending();
        s.g.move(lauren, Zone.ASH_HEAP, s.seat("Bob"));
        s.run("Bob: no block", "Anna: play Forced March [cel]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("fizzles")), log(s));
        assertFalse(s.c(leumeah).locked());
    }

    /**
     * The Kiss of Ra by a vampire leaving torpor: no chance of diablerie, the action ends without a successful block
     * (RBK leave-torpor), and nothing can be played afterwards (RTR 20180719).
     */
    @Test
    void kissOfRaLeavingTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.torpor("Anna", "Erlik", 4);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Kiss of Ra, The");
        s.hand("Bob", "On the Qui Vive");
        s.turn("Anna", Phase.MINION).run("Anna: Erlik leaves torpor", "Bob: Ayelech blocks",
                "Anna: play Kiss of Ra, The [for]");
        assertEquals(Zone.TORPOR, s.c(erlik).zone(), log(s));
        assertEquals(Zone.READY, s.c(ayelech).zone());
        assertEquals(1, s.c(ayelech).counters());
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("diablerize")), log(s));
        assertFalse(offered(s, "Bob", "On the Qui Vive"), asked(s));
    }

    /** The Kiss of Ra: the action never reached resolution, so the same action may be taken again (ANK 20211015). */
    @Test
    void kissOfRaTheSameActionAgain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.ready("Anna", "Erlik", 4);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Test Hex", "Test Hex", "Kiss of Ra, The");
        s.ready("Anna", "Lauren", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Erlik plays Test Hex", "Anna: Lauren", "Bob: Ayelech blocks",
                "Anna: play Kiss of Ra, The [for]");
        assertTrue(s.g.log().contains("the action ends") || s.g.log().stream().anyMatch(l -> l.contains("ends")), log(s));
        int hex = s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().filter(c -> s.g.name(c).equals("Test Hex"))
                .findFirst().orElseThrow();
        assertTrue(s.g.mayTake(erlik, "card:" + s.c(hex).cardId), "Erlik may play Test Hex again, once unlocked");
    }

    /**
     * Nightmares upon Nightmares: mortal allies are not affected, nor vampires with capacity above the number of Gehenna
     * events in play (LSJ 20040415); the effect comes once each unlock phase (ANK 20250121).
     */
    @Test
    void nightmaresSparesTheOld() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Nightmares upon Nightmares", Zone.IN_PLAY);
        s.card("Bob", "Thirst", Zone.IN_PLAY);
        int convert = s.ready("Anna", "Anarch Convert", 1);
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.turn("Anna", Phase.UNLOCK).run("Anna: lock");
        assertTrue(s.c(convert).locked(), log(s));
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().equals("lock"))).count(),
                "once each unlock phase (ANK 20250121): " + asked(s));
        assertFalse(s.c(ayelech).locked(), "capacity 7 > 2 events");
    }

    /** Aline Gädeke's ability can be used while she is in torpor (LSJ 20011022). */
    @Test
    void alineInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aline = s.torpor("Anna", "Aline Gädeke", 3);
        s.c(aline).locked = true;
        s.ready("Anna", "Leumeah", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Anna: use Aline Gädeke");
        assertFalse(s.c(aline).locked(), log(s));
        assertEquals(2, s.c(aline).counters());
    }

    /**
     * Channel 10 needs an action before this one in the minion phase: an action cancelled as it is played (Direct
     * Intervention) doesn't count (LSJ 20100505).
     */
    @Test
    void channel10AfterACancelledAction() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Xaviar", 8);
        s.hand("Anna", "Cat Burglary", "Cat Burglary");
        s.ready("Bob", "Ayelech", 4);
        s.card("Bob", "Channel 10", Zone.IN_PLAY);
        s.hand("Carol", "Direct Intervention");
        s.turn("Anna", Phase.MINION).until("Anna: Xaviar plays Cat Burglary [cel]").until("Carol: play Direct Intervention")
                .until("Anna: Xaviar plays Cat Burglary [cel]").until("Bob: Ayelech blocks");
        s.pending();
        // Bob has nothing to answer the stealth with: the block fails without a question
        assertTrue(log(s).contains("Ayelech fails to block"), log(s));
        assertFalse(offered(s, "Bob", "Channel 10"), "the first action: " + asked(s));
    }

    /**
     * Channel 10 after a first action cancelled once it was played (Tangle Atropos' Hand): that one counts, so the next
     * action is not the first (ANK 20210124).
     */
    @Test
    void channel10AfterATangledAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Xaviar", 8);
        s.hand("Anna", "Tangle Atropos' Hand", "Cat Burglary");
        s.ready("Bob", "Ayelech", 4);
        s.card("Bob", "Channel 10", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).until("Anna: Xaviar bleeds Bob").until("Bob: Ayelech blocks")
                .until("Anna: Tangle Atropos' Hand [pot]").until("Anna: Xaviar plays Cat Burglary [cel]")
                .until("Bob: Ayelech blocks");
        Question q = s.pending();
        assertEquals("block.intercept", q.kind(), "Bob may answer the stealth: " + q + log(s));
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Channel 10")), "the second action: " + q);
    }

    /**
     * Garibaldi-Meucci Museum: the card from the hand and the card from the ash heap are both chosen as it is used
     * (LSJ 20000222). Childe of the Revolution ("requires a non-sterile baron") counts as requiring an Anarch
     * (LSJ 20080603, ANK 20250320); Deflection doesn't.
     */
    @Test
    void garibaldiMeucciMuseum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 4);
        s.card("Anna", "Garibaldi-Meucci Museum", Zone.IN_PLAY);
        int childe = s.card("Anna", "Childe of the Revolution", Zone.ASH_HEAP);
        s.card("Anna", "Deflection", Zone.ASH_HEAP);
        int bonding = s.card("Anna", "Bonding", Zone.HAND);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Garibaldi-Meucci Museum", "Anna: Bonding");
        assertEquals("[Childe of the Revolution]", s.labels().toString(), "only the Anarch card");
        s.run("Anna: Childe of the Revolution");
        assertEquals(Zone.HAND, s.c(childe).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(bonding).zone());
        assertEquals(29, s.pool("Anna"));
    }

    /**
     * Smiling Jack: any combination of pool and blood from different vampires (ANK 20181006); an empty vampire doesn't
     * lessen the obligation (LSJ 19971212).
     */
    @Test
    void smilingJackAnyCombination() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.card("Anna", "Smiling Jack, The Anarch", Zone.IN_PLAY);
        s.c(jack).counters = 3;
        s.ready("Anna", "Ayelech", 3);
        int keith = s.ready("Bob", "Keith Moody", 3);
        int saiz = s.ready("Bob", "Saiz", 3);
        s.ready("Bob", "Ember Wright", 0);
        s.turn("Bob", Phase.UNLOCK).run("Bob: 1", "Bob: 1 blood from Keith Moody", "Bob: 1 blood from Saiz");
        assertTrue(offered(s, "Bob", "Saiz"), asked(s));
        assertFalse(offered(s, "Bob", "Ember Wright"), "no blood to burn: " + asked(s));
        assertEquals(29, s.pool("Bob"));
        assertEquals(2, s.c(keith).counters());
        assertEquals(2, s.c(saiz).counters());
    }

    /** Constant Revolution: the cards go at once, and no more than the hand holds; the rest is pool (LSJ 20090618). */
    @Test
    void constantRevolutionRestIsPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rev = s.card("Anna", "Constant Revolution", Zone.IN_PLAY);
        s.c(rev).counters = 3;
        s.ready("Anna", "Leumeah", 3);
        s.ready("Bob", "Ayelech", 3);
        int card = s.card("Bob", "Deflection", Zone.HAND);
        s.library("Bob", "Bonding");
        s.turn("Bob", Phase.UNLOCK).run();
        assertFalse(offered(s, "Bob", "0") && s.asked.stream().anyMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().equals("0") || o.label().equals("1"))), asked(s));
        s.run("Bob: 2");
        assertEquals(28, s.pool("Bob"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(card).zone());
        assertEquals(0, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), "not replaced");
    }

    /** Blood Trade doesn't stop Consanguineous Boon, a political action, never in play (LSJ 20040531-2). */
    @Test
    void bloodTradeAndConsanguineousBoon() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Bob", "Blood Trade", Zone.IN_PLAY);
        s.hand("Anna", "Consanguineous Boon");
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Consanguineous Boon")), s.labels().toString());
    }

    /** A Gehenna event not replaced until X stays so even once it is burned (LSJ 20080805). */
    @Test
    void notReplacedEvenIfBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int fueled = s.card("Anna", "Fueled by Heart's Blood", Zone.HAND);
        int next = s.card("Anna", "Bonding", Zone.LIBRARY);
        s.hand("Anna", "Deflection");
        s.turn("Anna", Phase.DISCARD).run("Anna: play Fueled by Heart's Blood");
        s.g.move(fueled, Zone.ASH_HEAP, s.seat("Anna"));
        s.turn("Anna", Phase.DISCARD).run("Anna: end the discard phase");
        assertEquals(Zone.LIBRARY, s.c(next).zone(), log(s));
        assertFalse(s.g.delayed.isEmpty());
    }

    /** A Gehenna event's "requires N other Gehenna events" is checked only as it is played (PIB 20121031). */
    @Test
    void gehennaRequirementOnlyAsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.card("Anna", "Fall of the Camarilla", Zone.IN_PLAY);
        int thirst = s.card("Anna", "Thirst", Zone.IN_PLAY);
        s.g.move(thirst, Zone.ASH_HEAP, s.seat("Anna"));
        assertEquals("Independent", s.g.sect(ayelech), "the Fall still works with fewer events");
    }

    /** The Slow Withering's extra blood is paid with the card's own cost (ANK 20190625). */
    @Test
    void slowWitheringPaidWithTheCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.uncontrolled("Anna", "Lauren", 0);
        s.card("Bob", "Slow Withering, The", Zone.IN_PLAY);
        s.hand("Anna", "Govern the Unaligned");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Govern the Unaligned [DOM]", "Anna: Lauren");
        assertEquals(2, s.c(ayelech).counters(), "1 blood and The Slow Withering's 1, paid together: " + log(s));
    }

    /**
     * Ashur Tablets: playable with an empty ash heap (PIB 20130119); nothing is chosen as it is played, only once the
     * third copy is in play (LSJ 20091030); the card taken to hand is shown (LSJ 20081129).
     */
    @Test
    void ashurTablets() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        s.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        s.hand("Anna", "Ashur Tablets");
        s.turn("Anna", Phase.MASTER).run("Anna: play Ashur Tablets");
        assertEquals(33, s.pool("Anna"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Ayelech", 4);
        t.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        t.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        int bonding = t.card("Anna", "Bonding", Zone.ASH_HEAP);
        int deflection = t.card("Anna", "Deflection", Zone.ASH_HEAP);
        t.hand("Anna", "Ashur Tablets");
        t.turn("Anna", Phase.MASTER).run("Anna: play Ashur Tablets", "Anna: Bonding", "Anna: Deflection", "Anna: Bonding");
        assertEquals(Zone.HAND, t.c(bonding).zone(), log(t));
        assertEquals(Zone.LIBRARY, t.c(deflection).zone());
        assertTrue(t.g.log().stream().anyMatch(l -> l.contains("Bonding")), "shown: " + log(t));
    }

    /** Ashur Tablets chooses library cards only: a crypt card in the ash heap is not an option. */
    @Test
    void ashurTabletsLibraryCardsOnly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        s.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        s.card("Anna", "Anarch Convert", Zone.ASH_HEAP);
        s.card("Anna", "Bonding", Zone.ASH_HEAP);
        s.hand("Anna", "Ashur Tablets");
        s.turn("Anna", Phase.MASTER).run("Anna: play Ashur Tablets");
        List<String> offered = s.asked.stream().filter(q -> q.kind().equals("effect.select"))
                .flatMap(q -> q.options().stream()).map(Question.Option::label).toList();
        assertTrue(offered.contains("Bonding"), offered.toString());
        assertTrue(offered.stream().noneMatch(l -> l.contains("Anarch Convert")), offered.toString());
    }

    /** Direct Intervention cancels any action card, a political action card included (ANK 20200813-2). */
    @Test
    void directInterventionOnAPoliticalAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int kine = s.card("Anna", "Kine Resources Contested", Zone.HAND);
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Bob: play Direct Intervention");
        assertEquals(Zone.ASH_HEAP, s.c(kine).zone(), log(s));
        assertFalse(s.c(ayelech).locked());
        assertTrue(s.g.log().stream().noneMatch(l -> l.contains("referendum")), log(s));
    }

    /** Liquidation is not playable with fewer than 7 cards in the library (LSJ 20070901). */
    @Test
    void liquidationNeedsSevenCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.hand("Anna", "Liquidation");
        for (int i = 0; i < 6; i++) {
            s.library("Anna", "Bonding");
        }
        s.turn("Anna", Phase.MASTER).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Liquidation")), s.labels().toString());

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Ayelech", 4);
        t.hand("Anna", "Liquidation");
        for (int i = 0; i < 7; i++) {
            t.library("Anna", "Bonding");
        }
        t.turn("Anna", Phase.MASTER).run();
        assertTrue(t.labels().stream().anyMatch(l -> l.contains("Liquidation")), t.labels().toString());
    }

    /** Secure Haven can be played on a vampire in torpor, and isn't burned by it (LSJ 20010610). */
    @Test
    void secureHavenOnAVampireInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int lauren = s.torpor("Anna", "Lauren", 1);
        int haven = s.card("Anna", "Secure Haven", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Secure Haven", "Anna: Lauren");
        assertEquals(lauren, s.c(haven).host(), log(s));
        assertEquals(Zone.ON_CARD, s.c(haven).zone());
    }

    /** The Shard reduces a minion card's cost too: its Methuselah plays it (ANK 20221102). */
    @Test
    void theShardOnAMinionCard() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.uncontrolled("Anna", "Lauren", 0);
        s.card("Anna", "Shard, London, The", Zone.IN_PLAY);
        s.hand("Anna", "Govern the Unaligned");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Govern the Unaligned [DOM]", "Anna: Lauren",
                "Anna: use Shard, London, The");
        assertEquals(4, s.c(ayelech).counters(), "1 blood, reduced: " + log(s));
    }

    /** Visit from the Capuchin can't be played while you have another one, even with one counter left (PIB 20121031). */
    @Test
    void capuchinNotWithAnother() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int first = s.card("Anna", "Visit from the Capuchin", Zone.IN_PLAY);
        s.c(first).counters = 1;
        s.hand("Anna", "Visit from the Capuchin");
        s.turn("Anna", Phase.DISCARD).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("play Visit from the Capuchin")), s.labels().toString());
    }

    /** Nephandus's life can go above his starting life, as any ally's (ANK 20171109). */
    @Test
    void nephandusAboveStartingLife() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nephandus = s.card("Anna", "Nephandus", Zone.READY);
        s.c(nephandus).counters = 3;
        int lauren = s.torpor("Bob", "Lauren", 2);
        s.ready("Bob", "Ayelech", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Nephandus action: burn a vampire in torpor", "Anna: Bob", "Anna: Lauren");
        assertEquals(Zone.ASH_HEAP, s.c(lauren).zone(), log(s));
        assertEquals(4, s.c(nephandus).counters(), "above his starting life of 3");
    }

    /** Nephandus: a weapon wielded by the opposing minion inflicts 1 less (LSJ 20091123-2). */
    @Test
    void nephandusAgainstAWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", ".44 Magnum", ayelech);
        int nephandus = s.card("Bob", "Nephandus", Zone.READY);
        s.c(nephandus).counters = 3;
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Nephandus blocks", "Anna: .44 Magnum: 2R damage");
        assertEquals(2, s.c(nephandus).counters(), "2 damage, 1 less: " + log(s));
    }

    /**
     * Delaying Tactics can be played after votes have been cast (LSJ 19980130); the acting minion has still taken a
     * political action, so no other this turn (RTR 19970630).
     */
    @Test
    void delayingTactics() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Lauren", 4);
        s.hand("Anna", "Kine Resources Contested", "Kine Resources Contested");
        s.hand("Bob", "Delaying Tactics");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Bob", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Ayelech: 2 votes for",
                "Bob: play Delaying Tactics");
        assertTrue(s.g.log().contains("the referendum is cancelled"), log(s));
        assertFalse(s.c(ayelech).locked());
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Kine Resources Contested")), s.labels().toString());
    }

    /** Blood Weakens delays the replacement of an action card requiring a Discipline too: "during any action" (ANK 20201015). */
    @Test
    void bloodWeakensOnAnActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.uncontrolled("Anna", "Lauren", 0);
        s.card("Bob", "Blood Weakens", Zone.IN_PLAY);
        s.hand("Anna", "Govern the Unaligned");
        s.library("Anna", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Govern the Unaligned [DOM]", "Anna: Lauren");
        assertTrue(s.g.log().contains("Govern the Unaligned is not replaced until the end of the action"), log(s));
    }

    /**
     * Fall of the Camarilla overrides the sect only while it is in play: the most recent set sect wins (Anarch
     * Convert making a vampire Anarch), and when the Fall leaves the underlying sect returns (LSJ 20080510).
     */
    @Test
    void fallOfTheCamarillaOverride() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int lauren = s.ready("Anna", "Lauren", 4);
        int fall = s.card("Bob", "Fall of the Camarilla", Zone.IN_PLAY);
        assertEquals("Independent", s.g.sect(ayelech));
        s.c(lauren).sect = "Anarch"; // an Anarch Convert
        assertEquals("Anarch", s.g.sect(lauren));
        s.g.move(fall, Zone.ASH_HEAP, s.seat("Bob"));
        assertEquals("Camarilla", s.g.sect(ayelech));
        assertEquals("Anarch", s.g.sect(lauren));
    }

    /** Under Fall of the Camarilla, a vampire with a Camarilla title loses its benefit: no title votes (LSJ 20060904). */
    @Test
    void fallTakesTheTitleVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Lauren", 4);
        s.card("Bob", "Fall of the Camarilla", Zone.IN_PLAY);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested");
        assertFalse(offered(s, "Anna", "Ayelech votes"), "a prince, but Independent now: " + asked(s));
    }

    /** Scourge of the Enochians: with a vampire burned, it goes to the predator at once (ANK 20200508-1). */
    @Test
    void scourgeOfTheEnochians() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Ayelech", 4);
        int scourge = s.card("Anna", "Scourge of the Enochians", Zone.IN_PLAY);
        int convert = s.ready("Bob", "Anarch Convert", 1);
        s.turn("Anna", Phase.DISCARD).run("Anna: yes", "Anna: Anarch Convert");
        assertEquals(Zone.ASH_HEAP, s.c(convert).zone(), log(s));
        assertEquals(s.g.predator(s.seat("Anna")), s.c(scourge).zoneSeat);
    }

    /** Thirst: the hunt need not succeed; a blocked hunt still spares the vampire (LSJ 20050727). */
    @Test
    void thirstBlockedHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Thirst", Zone.IN_PLAY);
        s.card("Bob", "Unmasking, The", Zone.IN_PLAY);
        s.card("Bob", "Blood Trade", Zone.IN_PLAY);
        s.card("Bob", "Torpid Blood", Zone.IN_PLAY);
        int keith = s.ready("Anna", "Keith Moody", 3);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Keith Moody hunts", "Bob: Ayelech blocks", "Bob: play Precognition [aus]");
        assertTrue(s.g.log().contains("Keith Moody is blocked by Ayelech"), log(s));
        int blood = s.c(keith).zone() == Zone.READY ? s.c(keith).counters() : -1;
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("Thirst") || l.contains("Keith Moody burns 1 blood")),
                "no Thirst: " + log(s) + " " + blood);
    }

    /**
     * Wormwood: an influenced vampire drains to the cap before its "as enters play" effects: Erlik (capacity 10, capped to
     * 5) has 5 blood to move, not 9 (LSJ 20100902).
     */
    @Test
    void wormwoodDrainsBeforeEnteringPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int erlik = s.uncontrolled("Anna", "Erlik", 9);
        int egothha = s.uncontrolled("Anna", "Egothha", 0);
        int wormwood = s.card("Bob", "Wormwood", Zone.IN_PLAY);
        s.c(wormwood).counters = 5;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Erlik to the ready region", "Anna: 1 blood to Egothha",
                "Anna: 1 blood to Egothha", "Anna: 1 blood to Egothha", "Anna: 1 blood to Egothha",
                "Anna: 1 blood to Egothha");
        assertEquals(Zone.READY, s.c(erlik).zone(), log(s));
        assertEquals(0, s.c(erlik).counters(), "drained to 5 first, then 5 moved");
        assertEquals(5, s.c(egothha).counters());
    }

    /** Anarch Convert can convert an already Anarch vampire, if untitled (PIB 20121031). */
    @Test
    void anarchConvertOnAnAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 3);
        s.c(lauren).sect = "Anarch";
        s.ready("Anna", "Leumeah", 3);
        int convert = s.uncontrolled("Anna", "Anarch Convert", 1);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Anarch Convert to the ready region", "Anna: use Anarch Convert", "Anna: Lauren");
        assertTrue(offered(s, "Anna", "Lauren"), asked(s) + log(s));
        assertFalse(offered(s, "Anna", "Leumeah"), "a baron");
        assertTrue(s.c(convert).zone() == Zone.READY || s.c(convert).zone() == Zone.REMOVED);
    }

    /**
     * Concealed Weapon: a weapon in front of you from Agaitas's ability, the prey's card, can be chosen (LSJ 20050913);
     * a weapon's damage is what its strike inflicts against a generic opponent (RTR 19980623): .44 Magnum's 2.
     */
    @Test
    void concealedWeaponWithThePreysWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agaitas = s.ready("Anna", ReplacementTest.AGAITAS, 4);
        s.ready("Anna", "Lauren", 4);
        int magnum = s.card("Bob", ".44 Magnum", Zone.LIBRARY);
        s.g.move(magnum, Zone.HAND, s.seat("Anna"));
        s.c(magnum).faceUp = true;
        s.hand("Anna", "Concealed Weapon");
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).run("Anna: " + ReplacementTest.AGAITAS + " bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Concealed Weapon", "Anna: .44 Magnum");
        assertEquals(agaitas, s.c(magnum).host(), log(s));
    }

    /**
     * Concealed Weapon is not an action to equip: the same vampire can still equip with that card normally, if unlocked
     * (LSJ 20080815). Erlik is unlocked by Freak Drive [FOR] after the combat and may equip with another .44 Magnum.
     */
    @Test
    void concealedWeaponIsNotAnEquipAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Erlik", 6);
        s.ready("Anna", "Lauren", 4);
        s.hand("Anna", "Concealed Weapon", ".44 Magnum", ".44 Magnum", "Freak Drive");
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Erlik bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Concealed Weapon", "Anna: .44 Magnum", "Anna: play Freak Drive [FOR]");
        assertFalse(s.c(ayelech).locked(), log(s));
        assertTrue(s.labels().contains("Erlik equips with .44 Magnum"), s.labels().toString());
    }

    /**
     * Bollix [tha] at long range doesn't protect from the opposing weapon (ANK 20230823): its strike, a hand strike, is
     * not usable there, so the engine doesn't offer it.
     */
    @Test
    void bollixAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", ".44 Magnum", ayelech);
        int bituin = s.ready("Bob", "Bituin", 4);
        s.hand("Bob", "Bollix");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Bituin blocks", "Anna: use .44 Magnum",
                "Anna: .44 Magnum: 2R damage");
        assertEquals("long", s.g.log().stream().filter(l -> l.startsWith("range:")).findFirst().orElse("").substring(7), log(s));
        assertFalse(offered(s, "Bob", "Bollix [tha]"), "a hand strike, not usable at long range: " + asked(s));
        assertEquals(2, s.c(bituin).counters(), "so no protection from the Magnum's 2 damage: " + log(s));
    }

    /**
     * Direct Intervention on Mirror Walk: its "do not replace until" is cancelled too, so it is replaced at once
     * (LSJ 20080630); it still counts as played, so Ayelech can't play another Mirror Walk this action (ANK 20190104).
     */
    @Test
    void directInterventionOnMirrorWalk() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Lauren", 4);
        int walk = s.card("Anna", "Mirror Walk", Zone.HAND);
        s.hand("Anna", "Mirror Walk");
        int drawn = s.card("Anna", "Bonding", Zone.LIBRARY);
        s.ready("Bob", "Trevon Parker", 4);
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Mirror Walk [tha]", "Bob: play Direct Intervention");
        assertEquals(Zone.ASH_HEAP, s.c(walk).zone(), log(s));
        assertEquals(Zone.HAND, s.c(drawn).zone(), "replaced at once");
        Question after = s.asked.getLast();
        assertTrue(s.asked.stream().dropWhile(q -> q.options().stream().noneMatch(o -> o.label().contains("Direct")))
                .filter(q -> q.seat() == s.seat("Anna")).noneMatch(q -> q.options().stream()
                        .anyMatch(o -> o.label().contains("Mirror Walk"))), asked(s) + after);
    }

    /** A cancelled limited bleed modifier doesn't use the limit: another can be played (LSJ 20030224). */
    @Test
    void aCancelledLimitedModifier() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 6);
        s.hand("Anna", "Conditioning", "Aire of Elation");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Conditioning [DOM]",
                "Bob: play Direct Intervention", "Anna: play Aire of Elation [PRE]");
        assertEquals(24, s.pool("Bob"), "Direct Intervention's 1, and bleed 1, +2 Arika, +2 Aire of Elation: " + log(s));
    }

    /**
     * Restricted Vitae's special hunt: directed at a vampire, one with no blood too (LSJ 19970224, LSJ 20050720-2); once
     * each turn, a card in play's action (RBK action-card-or-card-in-play).
     */
    @Test
    void restrictedVitaeSpecialHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 0);
        s.ready("Anna", "Ayelech", 3);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        int rosalina = s.ready("Bob", "Rosalina Cortez", 2);
        s.ready("Bob", "Saiz", 0);
        int rv = s.g.player(s.seat("Bob")).zone(Zone.IN_PLAY).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Lauren hunts Restricted Vitae");
        assertTrue(s.labels().contains("Saiz"), "a vampire with no blood: " + s.labels());
        s.run("Anna: Rosalina Cortez");
        assertEquals(1, s.c(lauren).counters(), log(s));
        assertEquals(1, s.c(rosalina).counters());
        assertFalse(s.g.mayTake(lauren, "ability:" + rv + ":0"), "once each turn, even unlocked");
    }

    /** Restricted Vitae's special hunt can't be taken with no other younger vampire (LSJ 19970224). */
    @Test
    void restrictedVitaeNeedsAVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rosalina Cortez", 0);
        s.ready("Anna", "Ayelech", 3);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        s.ready("Bob", "Lauren", 2);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Restricted Vitae")), s.labels().toString());
        assertTrue(s.labels().contains("Rosalina Cortez hunts"), "the basic hunt: " + s.labels());
    }

    /**
     * Organized Resistance is "usable by a locked baron": a locked Bituin plays it, unlocking Leumeah to block with
     * +1 intercept even if not needed; an unlocked baron could too (tag usable_locked).
     */
    @Test
    void organizedResistanceByALockedBaron() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int bituin = s.ready("Bob", "Bituin", 3);
        int leumeah = s.ready("Bob", "Leumeah", 3);
        s.g.lock(bituin);
        s.g.lock(leumeah);
        s.hand("Bob", "Organized Resistance");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Organized Resistance with Bituin",
                "Bob: unlock, attempt_block and intercept", "Bob: Leumeah");
        assertTrue(s.g.log().contains("Leumeah attempts to block"), log(s));
        assertTrue(s.g.log().contains("Tamoszius is blocked by Leumeah"), log(s));
        assertEquals(30, s.pool("Bob"), "no bleed");
    }

    /**
     * Restricted Vitae's special hunt is not offered when the only younger vampire is another Methuselah's under Secure
     * Haven: its actions can't target it (LSJ 20031010). Found by the tournament harness, where the engine offered the
     * hunt and then had no target for it.
     */
    @Test
    void restrictedVitaeAndSecureHaven() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lauren", 0);
        s.ready("Anna", "Ayelech", 3); // older than Lauren
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        int rosalina = s.ready("Bob", "Rosalina Cortez", 2);
        s.on("Bob", "Secure Haven", rosalina);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Restricted Vitae")), s.labels().toString());
        assertTrue(s.labels().contains("Lauren hunts"), "the basic hunt: " + s.labels());
    }

    /**
     * "A minion cannot play the same reaction card more than once during a single action" (Rulebook p. 10): two barons play one
     * Organized Resistance each for the same blocker, and its intercept adds up to beat 2 stealth.
     */
    @Test
    void twoBaronsStackOrganizedResistance() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jenny Silver", 4);
        s.card("Anna", "Anarch Railroad", Zone.IN_PLAY);
        s.hand("Anna", "Enchanting Gaze");
        int adrino = s.ready("Bob", "Adrino Manauara", 8);
        int angel = s.ready("Bob", "Ángel Guerrero", 7);
        s.g.lock(adrino);
        s.g.lock(angel);
        s.hand("Bob", "Organized Resistance", "Organized Resistance");
        s.turn("Anna", Phase.MINION).run("Anna: Jenny Silver bleeds Bob", "Bob: play Organized Resistance with Adrino Manauara",
                "Bob: unlock, attempt_block and intercept", "Bob: Adrino Manauara", "Anna: use Anarch Railroad",
                "Anna: play Enchanting Gaze [PRE][PRO]", "Bob: play Organized Resistance with Ángel Guerrero", "Bob: intercept",
                "Bob: Adrino Manauara");
        assertTrue(s.g.log().contains("Jenny Silver is blocked by Adrino Manauara"), log(s));
    }

    /** "Give another ready minion +1 intercept" (Babble [dem]) helps a block attempt under way, and isn't for the blocker itself. */
    @Test
    void babbleHelpsTheBlocker() {
        for (boolean byBlocker : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Tamoszius", 4);
            s.ready("Bob", "Ayelech", 3);
            s.ready("Bob", "Jackie", 3); // [dem]
            s.hand("Bob", "Babble");
            s.turn("Anna", Phase.MINION);
            if (byBlocker) {
                s.run("Anna: Tamoszius hunts", "Bob: Jackie blocks");
                assertFalse(offered(s, "Bob", "play Babble [dem] with Jackie"), log(s));
            } else {
                s.run("Anna: Tamoszius hunts", "Bob: Ayelech blocks", "Bob: play Babble [dem] with Jackie", "Bob: Ayelech");
                assertTrue(s.g.log().contains("Tamoszius is blocked by Ayelech"), log(s));
            }
        }
    }

    /**
     * Organized Resistance's "unlock a locked Anarch you control; that Anarch attempts to block" can't pick an Anarch
     * in torpor: it is locked, but a vampire in torpor "cannot block or play reaction cards" (Rulebook p. 34; only
     * ready minions block, p. 25). Found by the tournament harness: the combat began and ended at once, and Nephandus's
     * optional press for it had no combat left.
     */
    @Test
    void organizedResistanceNotFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Bituin", 3);
        int casey = s.torpor("Bob", "Casey Snyder", 1);
        s.g.lock(casey);
        s.hand("Bob", "Organized Resistance");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Organized Resistance with Bituin",
                "Bob: unlock, attempt_block and intercept");
        // the second use finds no Anarch to unlock (Casey Snyder is the only locked one, in torpor), so does nothing
        assertFalse(s.labels().contains("Casey Snyder"), s.labels().toString());
        s.run();
        assertFalse(s.g.log().contains("Casey Snyder attempts to block"), log(s));
        assertTrue(s.c(casey).locked(), log(s));
        assertEquals(Zone.TORPOR, s.c(casey).zone());
    }

    /**
     * Secure Haven: choosing is targeting, so Toreador Grand Ball choosing the vampire costs 1 more, its controller's
     * included (LSJ 20031010).
     */
    @Test
    void secureHavenAndToreadorGrandBall() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Bret Stryker", 4);
        s.on("Anna", "Secure Haven", tamoszius);
        s.hand("Anna", "Toreador Grand Ball");
        s.turn("Anna", Phase.MASTER).run("Anna: play Toreador Grand Ball", "Anna: Tamoszius", "Anna: Bret Stryker");
        assertEquals(28, s.pool("Anna"), "1 pool, +1 for Secure Haven: " + log(s));
    }

    /**
     * Restricted Vitae's special hunt from a vampire with no blood: nothing stolen, so the hunt is unsuccessful though
     * the action succeeds (LSJ 20050720-2, G00121), and The Anarch Free Press can't add its blood ("after an Anarch
     * successfully hunts", LSJ 20050720-2).
     */
    @Test
    void anUnsuccessfulHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 0);
        s.ready("Anna", "Lauren", 3);
        s.card("Anna", "Anarch Free Press, The", Zone.IN_PLAY);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        s.ready("Bob", "Saiz", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah hunts Restricted Vitae", "Anna: Saiz");
        assertTrue(s.g.log().contains("Leumeah's hunt gains no blood: not a successful hunt"), log(s));
        assertEquals(0, s.c(leumeah).counters());
        assertFalse(offered(s, "Anna", "Anarch Free Press"), asked(s));
    }

    /**
     * Illegalism: more than one Discipline can be used to play it, and played so it requires each Discipline used
     * (G00086, LSJ 20011204-3): Leumeah ([pre], [cel]) plays it at both, a successful bleed with +1 bleed that unlocks
     * her; Bituin ([cel], no [pre]) is offered only [cel].
     */
    @Test
    void illegalismWithTwoDisciplines() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 4);
        s.c(leumeah).sect = "Anarch";
        int bituin = s.ready("Anna", "Bituin", 4);
        s.c(bituin).sect = "Anarch";
        s.hand("Anna", "Illegalism");
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().contains("Leumeah plays Illegalism [cel][pre]"), s.labels().toString());
        assertTrue(s.labels().contains("Bituin plays Illegalism [cel]"), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Bituin plays Illegalism [cel][")), s.labels().toString());
        s.run("Anna: Leumeah plays Illegalism [cel][pre]");
        assertEquals(28, s.pool("Bob"), "bleed 1, +1 from [pre]: " + log(s));
        assertFalse(s.c(leumeah).locked(), "unlocked by [cel]");
    }

    /**
     * Concealed Weapon: the weapon is named, and in hand, as the card is played, before the card is replaced (G00128,
     * LSJ 20100130): the replacement is still in the library when the weapon is chosen.
     */
    @Test
    void concealedWeaponNamedAsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 4);
        s.hand("Anna", "Concealed Weapon");
        int magnum = s.card("Anna", ".44 Magnum", Zone.HAND);
        int next = s.card("Anna", "Bonding", Zone.LIBRARY);
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Lauren bleeds Bob");
        while (s.labels().stream().noneMatch(l -> l.contains("play Concealed Weapon"))) {
            Question q = s.pending();
            Question.Option block = q.options().stream().filter(o -> o.label().equals("Trevon Parker blocks")).findFirst().orElse(null);
            s.g.answer(block != null ? block.id()
                    : q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        s.answer("Anna: play Concealed Weapon");
        assertTrue(s.labels().stream().anyMatch(l -> l.contains(".44 Magnum")), s.pending().toString());
        assertEquals(Zone.LIBRARY, s.c(next).zone(), "not replaced yet");
        s.answer("Anna: .44 Magnum");
        s.run();
        assertEquals(lauren, s.c(magnum).host(), log(s));
    }

    /**
     * The Shard reduces the cost of a weapon equipped by Concealed Weapon, which is not an action: cost reductions that
     * don't refer to an action apply (G00130, G00131, ANK 20230824).
     */
    @Test
    void shardOnConcealedWeaponsWeapon() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna");
        int lauren = s.ready("Anna", "Lauren", 4);
        s.card("Anna", "Shard, London, The", Zone.IN_PLAY);
        s.hand("Anna", "Concealed Weapon");
        int magnum = s.card("Anna", ".44 Magnum", Zone.HAND);
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Lauren bleeds Bob");
        while (s.labels().stream().noneMatch(l -> l.contains("play Concealed Weapon"))) {
            Question q = s.pending();
            Question.Option block = q.options().stream().filter(o -> o.label().equals("Trevon Parker blocks")).findFirst().orElse(null);
            s.g.answer(block != null ? block.id()
                    : q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        s.run("Anna: play Concealed Weapon", "Anna: .44 Magnum", "Anna: use Shard, London, The");
        assertEquals(lauren, s.c(magnum).host(), log(s));
        assertEquals(30, s.pool("Anna"), "its 2 pool reduced to 0: " + log(s));
    }

    /**
     * The Shard lets a card be played that could not otherwise be afforded, and then it must be locked as the action is
     * announced (LSJ 20090705): with 2 pool, Ayelech recruits an ally costing 3 pool and 1 blood.
     */
    @Test
    void shardMakesACardAffordable() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna").pool("Anna", 2);
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int shard = s.card("Anna", "Shard, London, The", Zone.IN_PLAY);
        int mage = s.card("Anna", "Test Blood Mage", Zone.HAND);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().contains("Ayelech recruits Test Blood Mage"), s.labels().toString());
        s.answer("Anna: Ayelech recruits Test Blood Mage");
        Question q = s.pending();
        assertEquals("play.cost", q.kind(), "the reduction as the action is announced: " + q);
        assertFalse(s.labels().contains("pay"), "it must be used");
        s.run("Anna: use Shard, London, The");
        assertTrue(s.c(shard).locked());
        assertEquals(Zone.READY, s.c(mage).zone(), log(s));
        assertEquals(1, s.pool("Anna"), log(s));
        assertEquals(3, s.c(ayelech).counters());
    }
}
