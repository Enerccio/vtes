package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Milestone 7 "Clown Car" deck (a Ravnos swarm of Embraces and Week of Nightmares): its kernel pieces and rulings. */
class ClownCarTest {

    // ---- The Embrace, Mozambique Allure -------------------------------------------------------------------------

    /** The Embrace: a 1-capacity non-unique vampire of the acting vampire's clan and sect, which must hunt this turn. */
    @Test
    void embraceMakesARavnos() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 5);
        int embrace = s.card("Anna", "Embrace, The", Zone.HAND);
        s.library("Anna", "Wash", "Wash");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Embrace, The");
        assertEquals(Zone.READY, s.c(embrace).zone(), log(s));
        assertTrue(s.g.isVampire(embrace), log(s));
        assertEquals(1, s.g.capacity(embrace), log(s));
        assertEquals(java.util.List.of("Ravnos"), s.g.clans(embrace), log(s));
        assertEquals("Independent", s.g.sect(embrace), log(s));
        assertEquals(3, s.c(andrei).counters, "2 blood paid: " + log(s));
    }

    /** Mozambique Allure: a non-titled Ravnos becomes Laibon and unlocks; a Laibon draws a crypt card. */
    @Test
    void mozambiqueAllureMakesALaibon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 5);
        int zip = s.ready("Anna", "Zip", 2);
        s.c(zip).sect = "Laibon";
        s.hand("Anna", "Mozambique Allure", "Mozambique Allure");
        s.library("Anna", "Wash", "Wash", "Wash");
        s.crypt("Anna", "Sasha Miklos");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Mozambique Allure");
        assertEquals("Laibon", s.g.sect(andrei), log(s));
        assertFalse(s.c(andrei).locked, "a Ravnos unlocks: " + log(s));
        s.run("Anna: Zip plays Mozambique Allure");
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.UNCONTROLLED).size(), "a Laibon draws: " + log(s));
    }

    /** Mozambique Allure can't be played by a Laibon whose controller's crypt is empty (LSJ 20070411-2). */
    @Test
    void mozambiqueAllureNotWithAnEmptyCrypt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 5);
        s.c(andrei).sect = "Laibon";
        s.hand("Anna", "Mozambique Allure");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Mozambique")), s.labels().toString());
    }

    // ---- Week of Nightmares -------------------------------------------------------------------------------------

    /** Week of Nightmares: Ravnos get +1 bleed and +1 strength and do not hunt as normal; it comes with 10 counters. */
    @Test
    void weekOfNightmaresInPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 0);
        int week = s.card("Anna", "Week of Nightmares", Zone.HAND);
        s.library("Anna", "Wash", "Wash");
        s.turn("Anna", Phase.MASTER).run("Anna: play Week of Nightmares");
        assertEquals(Zone.IN_PLAY, s.c(week).zone(), log(s));
        assertEquals(10, s.c(week).counters, log(s));
        assertEquals(2, s.g.bleedAmount(andrei), log(s));
        assertEquals(2, s.g.strength(andrei), log(s));
        s.run();
        assertFalse(s.labels().contains("Andrei Puxon hunts"), "no basic hunt: " + s.labels());
    }

    /**
     * The special hunt steals 1 blood from another Ravnos, +1 stealth, directed at its controller (G00121, LSJ 19970224),
     * once each turn (G00064); it can target a vampire with no blood, and is then not a successful hunt (LSJ 20050720-2).
     */
    @Test
    void weekOfNightmaresStealHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 1);
        int zip = s.ready("Bob", "Zip", 2);
        s.card("Anna", "Week of Nightmares", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon hunts Week of Nightmares", "Anna: Zip");
        assertEquals(2, s.c(andrei).counters, log(s));
        assertEquals(1, s.c(zip).counters, log(s));
    }

    /** A Methuselah moves a nightmare counter in their unlock phase; with the last one the card ends it all. */
    @Test
    void weekOfNightmaresEnds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 3);
        int zip = s.ready("Bob", "Zip", 0);
        int week = s.card("Anna", "Week of Nightmares", Zone.IN_PLAY);
        s.c(week).counters = 1;
        s.c(andrei).kinds.put("nightmare", 2);
        s.c(zip).kinds.put("nightmare", 1);
        s.turn("Bob", Phase.UNLOCK).run("Bob: use Week of Nightmares \"nightmare\"", "Bob: Andrei Puxon");
        assertEquals(0, s.c(andrei).counters, "3 counters, 3 blood: " + log(s));
        assertEquals(Zone.READY, s.c(andrei).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(zip).zone(), "no blood for its counter: burned: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(week).zone(), log(s));
        assertTrue(s.c(andrei).kinds.isEmpty(), log(s));
    }

    // ---- The Eldest Are Kholo -----------------------------------------------------------------------------------

    /** The Eldest Are Kholo [REACTION]: each Ravnos gets +1 vote, in the polling step of a political action. */
    @Test
    void eldestAreKholoVotes() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Mistress Fanchon", 6);
        s.hand("Anna", "Camarilla's Iron Fist");
        s.ready("Bob", "Zip", 2);
        s.ready("Bob", "Sasha Miklos", 2);
        s.hand("Bob", "Eldest Are Kholo, The");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Camarilla's Iron Fist", "Anna: Bob",
                "Anna: 1 point to Carol", "Anna: 1 point to Carol", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: 1 point to Anna", "Bob: play Eldest Are Kholo, The with Zip", "Bob: Zip: 1 vote against",
                "Bob: Sasha Miklos: 1 vote against", "Anna: Mistress Fanchon: 4 votes for");
        assertTrue(s.g.log().contains("the referendum passes, 4 to 2"), log(s));
    }

    // ---- Ravnos Carnival ----------------------------------------------------------------------------------------

    /**
     * Ravnos Carnival comes in with a counter for each Ravnos you control; they pay an action card's blood cost with it, so
     * a Ravnos may attempt an action he could not pay alone (LSJ 20050408).
     */
    @Test
    void ravnosCarnivalPaysTheEmbrace() {
        Scenario s = Scenario.table("Anna", "Bob");
        int sasha = s.ready("Anna", "Sasha Miklos", 1);
        s.ready("Anna", "Zip", 1);
        int carnival = s.card("Anna", "Ravnos Carnival", Zone.HAND);
        s.hand("Anna", "Embrace, The");
        s.library("Anna", "Wash", "Wash", "Wash");
        s.turn("Anna", Phase.MASTER).run("Anna: play Ravnos Carnival");
        assertEquals(2, s.c(carnival).counters, log(s));
        s.turn("Anna", Phase.MINION).run("Anna: Sasha Miklos plays Embrace, The", "Anna: use Ravnos Carnival \"pay\"",
                "Anna: use Ravnos Carnival \"pay\"");
        assertEquals(1, s.c(sasha).counters, "paid by the Carnival: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(carnival).zone(), "no counters left: " + log(s));
    }

    /**
     * The counters of the Carnival used are chosen as the action is announced, with its terms, even when the Ravnos could
     * pay alone (RTR 20111202): before any block is attempted. A counter announced is gone even if the action is then
     * blocked (ENGINE-CONV-029).
     */
    @Test
    void ravnosCarnivalIsAnnouncedWithTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sasha Miklos", 2);
        s.ready("Anna", "Zip", 2);
        s.ready("Bob", "Andrei Puxon", 3);
        int carnival = s.card("Anna", "Ravnos Carnival", Zone.HAND);
        s.hand("Anna", "Embrace, The");
        s.library("Anna", "Wash", "Wash", "Wash");
        s.turn("Anna", Phase.MASTER).run("Anna: play Ravnos Carnival");
        s.turn("Anna", Phase.MINION).run("Anna: Sasha Miklos plays Embrace, The", "Anna: use Ravnos Carnival \"pay\"",
                "Anna: pay", "Bob: Andrei Puxon blocks");
        String l = log(s);
        int used = l.indexOf("costs 1 less blood");
        assertTrue(used >= 0 && used < l.indexOf("Andrei Puxon attempts to block"), "used as announced, before blocks: " + l);
        assertEquals(1, s.c(carnival).counters, l);
    }

    /**
     * The hand rule doesn't draw for a card whose replacement is still to come: a master card waiting in its "as played"
     * window for another Methuselah's cancel is replaced once, after it.
     */
    @Test
    void handRuleWaitsForAPlayedCardsReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        s.hand("Anna", "Ravnos Carnival", "Wash", "Wash", "Wash", "Wash", "Wash", "Wash");
        s.library("Anna", "Thirst", "Thirst", "Thirst");
        s.hand("Bob", "Wash", "Thirst", "Thirst", "Thirst", "Thirst", "Thirst", "Thirst");
        s.library("Bob", "Thirst", "Thirst");
        s.g.handRule = true;
        s.turn("Anna", Phase.MASTER).run("Anna: play Ravnos Carnival", "Bob: pass");
        assertEquals(7, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), log(s));
        // one card drawn: not an extra draw by the hand rule and a discard back down
        assertEquals(2, s.g.player(s.seat("Anna")).zone(Zone.LIBRARY).size(), log(s));
        assertEquals(0, s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).size(), log(s));
    }

    // ---- Bleeding the Vine, Wash, Emergency Preparations ----------------------------------------------------------

    /**
     * Bleeding the Vine: lock it to cancel another Methuselah's master card as it is played; no cost is paid and they
     * get another master phase action. In its controller's unlock phase it is locked or costs 1 pool.
     */
    @Test
    void bleedingTheVineCancelsAMaster() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int vine = s.card("Bob", "Bleeding the Vine", Zone.IN_PLAY);
        int carnival = s.card("Anna", "Ravnos Carnival", Zone.HAND);
        s.hand("Anna", "Week of Nightmares");
        s.library("Anna", "Wash", "Wash");
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MASTER).run("Anna: play Ravnos Carnival", "Bob: use Bleeding the Vine \"cancel\"");
        assertTrue(s.c(vine).locked, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(carnival).zone(), log(s));
        assertEquals(10, s.pool("Anna"), "no cost paid: " + log(s));
        assertTrue(offered(s, "Anna", "play Week of Nightmares"), "another master phase action: " + asked(s));
    }

    /** Wash cancels a master card of your prey or predator, its cost not paid, and gives them a master phase action. */
    @Test
    void washCancelsThePreysMaster() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int carnival = s.card("Anna", "Ravnos Carnival", Zone.HAND);
        s.hand("Anna", "Week of Nightmares");
        s.library("Anna", "Wash", "Wash");
        s.hand("Bob", "Wash");
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MASTER).run("Anna: play Ravnos Carnival", "Bob: play Wash");
        assertEquals(Zone.ASH_HEAP, s.c(carnival).zone(), log(s));
        assertEquals(10, s.pool("Anna"), log(s));
        assertTrue(offered(s, "Anna", "play Week of Nightmares"), asked(s));
    }

    /**
     * Wash on a trifle: the cancelled trifle gives no extra master phase action (LSJ 20090626), and the action Wash gives
     * is not a trifle bonus, so a trifle played afterwards still gives one (ANK 20170124).
     */
    @Test
    void washOnATrifle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 7);
        s.hand("Anna", "Villein", "Villein", "Villein", "Villein");
        s.hand("Bob", "Wash");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 2", "Bob: play Wash",
                "Anna: play Villein", "Anna: Ayelech", "Anna: 2",
                "Anna: play Villein", "Anna: Ayelech", "Anna: 2");
        // the action Wash gave, then the bonus of the second Villein (the first, cancelled, gave none): two on the vampire
        assertEquals(2, s.c(ayelech).attached().size(), log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("play Villein")), "no fourth action: " + s.labels());
    }

    /**
     * Wash on an out-of-turn master: the cancelled card still counts as the one out-of-turn master that Methuselah may play
     * before their next master phase (LSJ 20070309-2).
     */
    @Test
    void washOnAnOutOfTurnMasterStillUsesTheSlot() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Sasha Miklos", 3);
        s.ready("Anna", "Zip", 3);
        s.hand("Anna", "Embrace, The", "Embrace, The");
        s.hand("Bob", "Direct Intervention", "Direct Intervention");
        s.hand("Carol", "Wash");
        s.pool("Bob", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Sasha Miklos plays Embrace, The", "Bob: play Direct Intervention",
                "Carol: play Wash");
        assertEquals(10, s.pool("Bob"), "cancelled, so not paid: " + log(s));
        s.run("Anna: Embrace, The hunts", "Anna: Zip plays Embrace, The");
        long offers = s.asked("Bob", "card.as_played").stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Direct Intervention"))).count();
        assertEquals(1, offers, "Bob is offered an out-of-turn master only once: " + asked(s));
    }

    /**
     * Emergency Preparations' alternative: with two Gehenna cards in play, played in your own minion phase to unlock a
     * vampire with capacity above 7. Still an out-of-turn master card: it uses a master phase action of your next master
     * phase (ENGINE-CONV-030).
     */
    @Test
    void emergencyPreparationsUnlocksInYourMinionPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int arika = s.ready("Bob", "Arika", 5);
        s.g.card(arika).locked = true;
        s.card("Bob", "Thirst", Zone.IN_PLAY);
        s.card("Bob", "Unmasking, The", Zone.IN_PLAY);
        s.hand("Anna", "Emergency Preparations");
        s.library("Anna", "Wash", "Wash");
        s.turn("Anna", Phase.MINION).run("Anna: play Emergency Preparations", "Anna: Arika");
        assertFalse(s.c(arika).locked, log(s));
        assertEquals(1, s.g.player(0).masterDebt, "a master phase action of the next master phase: " + log(s));
    }

    /** With fewer than two Gehenna cards in play, or no locked vampire above capacity 7, it can't be played so. */
    @Test
    void emergencyPreparationsNeedsTwoGehennaCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int arika = s.ready("Bob", "Arika", 5);
        s.g.card(arika).locked = true;
        s.card("Bob", "Thirst", Zone.IN_PLAY);
        s.hand("Anna", "Emergency Preparations");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Emergency Preparations")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        int andrei = t.ready("Anna", "Andrei Puxon", 3);
        t.g.card(andrei).locked = true;
        t.ready("Anna", "Zip", 2);
        t.card("Bob", "Thirst", Zone.IN_PLAY);
        t.card("Bob", "Unmasking, The", Zone.IN_PLAY);
        t.hand("Anna", "Emergency Preparations");
        t.turn("Anna", Phase.MINION).run();
        assertFalse(t.labels().stream().anyMatch(l -> l.contains("Emergency Preparations")), "capacity 5: " + t.labels());
    }

    /** Emergency Preparations burns 1 pool to cancel a Gehenna card as it is played. */
    @Test
    void emergencyPreparationsCancelsAGehennaEvent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int thirst = s.card("Anna", "Thirst", Zone.HAND);
        s.library("Anna", "Wash", "Wash");
        s.hand("Bob", "Emergency Preparations");
        s.pool("Bob", 10);
        s.turn("Anna", Phase.DISCARD).run("Anna: play Thirst", "Bob: play Emergency Preparations");
        assertEquals(Zone.ASH_HEAP, s.c(thirst).zone(), log(s));
        assertEquals(9, s.pool("Bob"), log(s));
    }

    // ---- Jake Washington ----------------------------------------------------------------------------------------

    /** Jake Washington becomes a mortal ally with 1 life; burned in the unlock phase, up to 4 blood to an empty vampire. */
    @Test
    void jakeWashington() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 0);
        int jake = s.card("Anna", "Jake Washington", Zone.HAND);
        s.library("Anna", "Wash", "Wash");
        s.turn("Anna", Phase.MASTER).run("Anna: play Jake Washington");
        assertEquals(Zone.READY, s.c(jake).zone(), log(s));
        assertTrue(s.g.isAlly(jake), log(s));
        assertEquals(1, s.c(jake).counters, log(s));
        assertEquals(0, s.g.strength(jake), log(s));
        s.turn("Anna", Phase.UNLOCK, 3).run("Anna: use Jake Washington \"burn\"", "Anna: Andrei Puxon", "Anna: 4");
        assertEquals(4, s.c(andrei).counters, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(jake).zone(), log(s));
        assertFalse(s.g.isAlly(jake), "not an ally in the ash heap (LSJ 20071014): " + log(s));
    }

    // ---- Shilmulo Tarot -----------------------------------------------------------------------------------------

    /**
     * Shilmulo Tarot, equipped, takes the top 2 library cards face down; its controller may draw one of them instead of
     * a replacement while the bearer is ready, and adds one in each unlock phase. The cards are burned with it (G00028).
     */
    @Test
    void shilmuloTarotStoresCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 3);
        s.ready("Anna", "Zip", 3); // equipping locks Andrei, so Zip plays the Embrace
        int tarot = s.card("Anna", "Shilmulo Tarot", Zone.HAND);
        s.hand("Anna", "Embrace, The");
        // the Tarot is replaced as it is played, so the first card is drawn and the next two are stored
        s.library("Anna", "Thirst");
        int wash = s.card("Anna", "Wash", Zone.LIBRARY);
        s.library("Anna", "Jake Washington", "Jake Washington");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon equips with Shilmulo Tarot");
        assertEquals(2, s.c(tarot).stored.size(), log(s));
        assertEquals(Zone.STORED, s.c(wash).zone(), log(s));
        s.run("Anna: Zip plays Embrace, The", "Anna: instead: Shilmulo Tarot", "Anna: Wash");
        assertEquals(Zone.HAND, s.c(wash).zone(), log(s));
        int left = s.c(tarot).stored.getFirst();
        s.g.burn(tarot);
        assertEquals(Zone.ASH_HEAP, s.c(left).zone(), log(s));
    }

    /** With another copy in play, the cards are put on the new Shilmulo Tarot before it enters the contest (ANK 20221028). */
    @Test
    void shilmuloTarotStoresBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int bobVampire = s.ready("Bob", "Zip", 3);
        s.on("Bob", "Shilmulo Tarot", bobVampire);
        int tarot = s.card("Anna", "Shilmulo Tarot", Zone.HAND);
        s.hand("Anna", "Embrace, The");
        s.library("Anna", "Thirst", "Wash", "Wash", "Jake Washington");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon equips with Shilmulo Tarot");
        assertEquals(Zone.CONTESTED, s.c(tarot).zone(), log(s));
        assertEquals(2, s.c(tarot).stored.size(), "stored before the contest: " + log(s));
    }

    /** Put on a vampire rather than equipped (Alastor), Shilmulo Tarot gets no cards (LSJ 20090506). */
    @Test
    void shilmuloTarotPutOnGetsNoCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 3);
        int tarot = s.on("Anna", "Shilmulo Tarot", andrei);
        assertTrue(s.c(tarot).stored.isEmpty());
    }

    // ---- The Uncoiling ------------------------------------------------------------------------------------------

    /**
     * The Uncoiling burns another event at random in its controller's discard phase; another Methuselah can burn it with
     * their discard phase action and X pool, X the other events in play.
     */
    @Test
    void uncoiling() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        s.card("Anna", "Uncoiling, The", Zone.IN_PLAY);
        int thirst = s.card("Bob", "Thirst", Zone.IN_PLAY);
        int wormwood = s.card("Bob", "Wormwood", Zone.IN_PLAY);
        s.turn("Anna", Phase.DISCARD).run();
        assertTrue(s.c(thirst).zone() == Zone.ASH_HEAP ^ s.c(wormwood).zone() == Zone.ASH_HEAP, log(s));
        s.pool("Bob", 10);
        s.turn("Bob", Phase.DISCARD).run("Bob: use Uncoiling, The \"burn\"");
        assertEquals(9, s.pool("Bob"), "one other event: " + log(s));
        assertEquals(0, s.g.events().stream().filter(e -> s.g.name(e).contains("Uncoiling")).count(), log(s));
    }

    // ---- the vampires -------------------------------------------------------------------------------------------

    /** Lázár Dobrescu moves 1 blood from a vampire in his prey's uncontrolled region to one in his own (D). */
    @Test
    void lazarMovesBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lázár Dobrescu", 3);
        int mine = s.uncontrolled("Anna", "Zip", 0);
        int theirs = s.uncontrolled("Bob", "Sasha Miklos", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Lázár Dobrescu action: move blood", "Anna: Bob", "Anna: card 1 of Bob's uncontrolled region", "Anna: Zip");
        assertEquals(1, s.c(theirs).counters, log(s));
        assertEquals(1, s.c(mine).counters, log(s));
    }

    /** Lázár can't use his ability with no vampire in his controller's uncontrolled region (LSJ 19990215). */
    @Test
    void lazarNeedsAnUncontrolledVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lázár Dobrescu", 3);
        s.uncontrolled("Bob", "Sasha Miklos", 2);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("move blood")), s.labels().toString());
    }

    /** Spleen, blocked by an older vampire, burns 1 blood before block resolution. */
    @Test
    void spleenBlockedByAnOlderVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int spleen = s.ready("Anna", "Spleen, Georgio Gutterpunk", 2);
        s.ready("Bob", "Andrei Puxon", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Spleen, Georgio Gutterpunk bleeds Bob", "Bob: Andrei Puxon blocks");
        // 1 burned before block resolution, then the blocker's hand strike does 1 damage
        assertEquals(0, s.c(spleen).counters, log(s));
        // the control: a blocker that is not older (same capacity) costs him only the strike's damage
        Scenario t = Scenario.table("Anna", "Bob");
        int other = t.ready("Anna", "Spleen, Georgio Gutterpunk", 2);
        t.ready("Bob", "Sasha Miklos", 2);
        t.turn("Anna", Phase.MINION).run("Anna: Spleen, Georgio Gutterpunk bleeds Bob", "Bob: Sasha Miklos blocks");
        assertEquals(1, t.c(other).counters, log(t));
    }

    /** Anka can enter combat with a Lasombra as a (D) action. */
    @Test
    void ankaEntersCombatWithALasombra() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anka, Priestess of Thorns", 3);
        s.ready("Bob", "Andrei Puxon", 3);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("enter combat")), "no Lasombra: " + s.labels());
    }
}
