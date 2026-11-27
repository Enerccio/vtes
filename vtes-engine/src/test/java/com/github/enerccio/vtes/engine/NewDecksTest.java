package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cards of the Milestone 2 and 3 decks (Agaitas, Only Barons, Nephando events) played through the kernel: the pieces it
 * gained for them (triggers of cards in play, entering play, events, out-of-turn masters, recruiting allies, abilities
 * of other Methuselahs in a phase, the hand rule).
 */
class NewDecksTest {

    /** Erlik: "As Erlik enters play, you may move up to 5 blood from him to Harbinger vampires in your uncontrolled region". */
    @Test
    void erlikMovesBloodAsHeEntersPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.uncontrolled("Anna", "Erlik", 10);
        int egothha = s.uncontrolled("Anna", "Egothha", 0);
        s.uncontrolled("Anna", "Anarch Convert", 0); // not a Harbinger
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Erlik to the ready region", "Anna: 1 blood to Egothha",
                "Anna: 1 blood to Egothha", "Anna: stop");
        assertEquals(Zone.READY, s.c(erlik).zone());
        assertEquals(8, s.c(erlik).counters());
        assertEquals(2, s.c(egothha).counters());
        assertEquals(8, s.g.handSize(s.seat("Anna")), "+1 hand size");
    }

    /** Egothha: during your unlock phase, burn the top card of your prey's library; a master card gives him 1 blood. */
    @Test
    void egothhaBurnsThePreysTopCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int egothha = s.ready("Anna", "Egothha", 3);
        int villein = s.card("Bob", "Villein", Zone.LIBRARY);
        int deflection = s.card("Bob", "Deflection", Zone.LIBRARY);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(Zone.ASH_HEAP, s.c(villein).zone());
        assertEquals(4, s.c(egothha).counters(), "a master card: +1 blood");
        assertEquals(Zone.LIBRARY, s.c(deflection).zone());
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(Zone.ASH_HEAP, s.c(deflection).zone());
        assertEquals(4, s.c(egothha).counters(), "not a master card");
    }

    /** Recruit ally (Rulebook p. 22): Erebus pays 1 less for a wraith; the ally enters with its life and can't act this turn. */
    @Test
    void erebusRecruitsAWraith() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Erebus", 3);
        int legionnaire = s.card("Anna", "Emerald Legionnaire", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Erebus recruits Emerald Legionnaire");
        assertEquals(Zone.READY, s.c(legionnaire).zone());
        assertEquals(2, s.c(legionnaire).counters(), "2 life");
        assertEquals(30, s.pool("Anna"), "a wraith costs Erebus 1 fewer pool: 0");
        assertTrue(s.labels().stream().noneMatch(l -> l.startsWith("Emerald Legionnaire")), "it cannot act this turn");
    }

    /** Anarch Convert: as he enters play, remove him from the game to make an untitled vampire you control Anarch. */
    @Test
    void anarchConvert() {
        Scenario s = Scenario.table("Anna", "Bob");
        int egothha = s.ready("Anna", "Egothha", 3);
        int convert = s.uncontrolled("Anna", "Anarch Convert", 1);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Anarch Convert to the ready region", "Anna: use Anarch Convert",
                "Anna: Egothha", "Anna: gain_pool");
        assertEquals(Zone.REMOVED, s.c(convert).zone());
        assertEquals("Anarch", s.g.sect(egothha));
        assertEquals(31, s.pool("Anna"));
    }

    /**
     * Archon Investigation, an out-of-turn master card: "Only usable when a bleed against you is successful, and for 4 or
     * more": the acting minion is burned and the action ends. It uses a master phase action of Anna's next master phase
     * (Rulebook p. 9).
     */
    @Test
    void archonInvestigation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bleeder = s.ready("Bob", "Test Bleeder", 3); // bleed 1 + 3
        s.hand("Anna", "Archon Investigation");
        s.turn("Bob", Phase.MINION).run("Bob: Test Bleeder bleeds Anna", "Anna: play Archon Investigation", "Anna: Test Bleeder");
        assertEquals(Zone.ASH_HEAP, s.c(bleeder).zone());
        assertEquals(27, s.pool("Anna"), "the bleed is not made; its cost of 3 is paid");
        PlayerState anna = s.g.player(s.seat("Anna"));
        assertTrue(anna.outOfTurnPlayed);
        assertEquals(1, anna.masterDebt);
    }

    /** Archon Investigation is not playable against a bleed for less than 4, nor on your own turn. */
    @Test
    void archonInvestigationNeedsFour() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Bob", "Erlik", 3); // bleed 2
        s.hand("Anna", "Archon Investigation");
        s.turn("Bob", Phase.MINION).run("Bob: Erlik bleeds Anna");
        assertEquals(28, s.pool("Anna"));
        assertTrue(s.asked("Anna", "action.reactions").isEmpty());
    }

    /** An out-of-turn master used a master phase action: the next master phase has none left (Rulebook p. 9). */
    @Test
    void outOfTurnMasterCostsTheNextMasterPhaseAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Egothha", 3);
        s.hand("Anna", "Villein");
        s.g.player(s.seat("Anna")).masterDebt = 1;
        s.turn("Anna", Phase.MASTER).run();
        assertTrue(s.asked("Anna", "master").isEmpty(), "no master phase action left");
    }

    /**
     * Dreams of the Sphinx: a lock ability with the Edge in the unlock phase; each time it locks it gets a counter, burned
     * at 3.
     */
    @Test
    void dreamsOfTheSphinx() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dreams = s.card("Anna", "Dreams of the Sphinx", Zone.IN_PLAY);
        s.c(dreams).counters = 2;
        s.edge("Anna");
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Dreams of the Sphinx \"pool\"", "Anna: end the unlock phase");
        assertEquals(31, s.pool("Anna"));
        assertEquals(Zone.ASH_HEAP, s.c(dreams).zone(), "the third counter burns it");
    }

    /**
     * Keith Moody: "During your unlock phase, your prey can burn the Edge to make Keith burn 1 blood" (if Bob holds it).
     * Bob is asked once Anna is done with her unlock phase.
     */
    @Test
    void keithMoodyIsUsedByThePrey() {
        Scenario s = Scenario.table("Anna", "Bob");
        int keith = s.ready("Anna", "Keith Moody", 3);
        s.edge("Bob");
        s.turn("Anna", Phase.UNLOCK).run("Bob: use Keith Moody");
        assertEquals(2, s.c(keith).counters());
        org.junit.jupiter.api.Assertions.assertNull(s.edge(), "the Edge is burned");
    }

    /** Heart of Nizchetus: draw up to 3 cards, then put that many from your hand on the bottom of your library. */
    @Test
    void heartOfNizchetus() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.on("Anna", "Heart of Nizchetus", ayelech);
        int a = s.card("Anna", "Deflection", Zone.HAND);
        int b = s.card("Anna", "Bonding", Zone.LIBRARY);
        int c = s.card("Anna", "Villein", Zone.LIBRARY);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Heart of Nizchetus", "Anna: 2", "Anna: Deflection", "Anna: Villein");
        assertEquals(Zone.HAND, s.c(b).zone());
        assertEquals(java.util.List.of(a, c), s.g.player(s.seat("Anna")).zone(Zone.LIBRARY), "at the bottom, in order");
    }

    /** Events (Rulebook p. 13): put in play as the discard phase action; each event only once in a game. */
    @Test
    void eventsAreADiscardPhaseAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Egothha", 3);
        int fall = s.card("Anna", "Thirst", Zone.HAND);
        s.turn("Anna", Phase.DISCARD).run("Anna: play Thirst");
        assertEquals(Zone.IN_PLAY, s.c(fall).zone());
        int second = s.card("Bob", "Thirst", Zone.HAND);
        s.ready("Bob", "Erlik", 3);
        s.turn("Bob", Phase.DISCARD).run();
        assertTrue(s.asked("Bob", "discard").stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("play Thirst"))), "only once in a game");
        assertEquals(Zone.HAND, s.c(second).zone());
    }

    /** Wormwood: capacity above its counters (10) is that number; Fall of the Camarilla: Camarilla vampires are Independent. */
    @Test
    void gehennaRewrites() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.ready("Anna", "Erlik", 3);
        assertEquals(10, s.g.capacity(erlik));
        int wormwood = s.card("Anna", "Wormwood", Zone.IN_PLAY);
        s.c(wormwood).counters = 8;
        assertEquals(8, s.g.capacity(erlik));
        int ayelech = s.ready("Bob", "Ayelech", 3);
        assertEquals("Camarilla", s.g.sect(ayelech));
        s.card("Anna", "Fall of the Camarilla", Zone.IN_PLAY);
        assertEquals("Independent", s.g.sect(ayelech));
    }

    /**
     * Wormwood comes in with 10 counters and loses one after another Gehenna event is played; Torpid Blood is not replaced
     * until a vampire moves from torpor to the ready region.
     */
    @Test
    void wormwoodAndTorpidBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.card("Anna", "Thirst", Zone.IN_PLAY);
        int wormwood = s.card("Anna", "Wormwood", Zone.HAND);
        int torpid = s.card("Bob", "Torpid Blood", Zone.HAND);
        s.library("Anna", "Deflection");
        int bobsNext = s.card("Bob", "Bonding", Zone.LIBRARY);
        s.turn("Anna", Phase.DISCARD).run("Anna: play Wormwood");
        assertEquals(10, s.c(wormwood).counters());
        assertEquals(0, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), "not replaced until the next discard phase");
        s.ready("Bob", "Erlik", 3);
        s.turn("Bob", Phase.DISCARD).run("Bob: play Torpid Blood");
        assertEquals(Zone.IN_PLAY, s.c(torpid).zone());
        assertEquals(9, s.c(wormwood).counters(), "another Gehenna event played");
        assertEquals(Zone.LIBRARY, s.c(bobsNext).zone(), "not replaced yet");
        int t = s.torpor("Bob", "Egothha", 2);
        s.g.move(t, Zone.READY, s.seat("Bob"));
        s.turn("Bob", Phase.MINION).run();
        assertEquals(Zone.HAND, s.c(bobsNext).zone(), "replaced: a vampire moved from torpor to the ready region");
    }

    /** Fall of the Camarilla requires 3 other Gehenna events in play. */
    @Test
    void fallNeedsThreeEvents() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.card("Anna", "Fall of the Camarilla", Zone.HAND);
        s.card("Anna", "Thirst", Zone.IN_PLAY);
        s.card("Anna", "Unmasking, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.DISCARD).run();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("play Fall of the Camarilla")));
        s.card("Bob", "Blood Trade", Zone.IN_PLAY);
        s.turn("Anna", Phase.DISCARD).run("Anna: play Fall of the Camarilla");
    }

    /** Blood Trade: having said yes to the optional move, the person can still back out of choosing the vampires. */
    @Test
    void bloodTradeCanBeDeclinedWhileChoosing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Blood Trade", Zone.IN_PLAY);
        int a = s.ready("Anna", "Ayelech", 3);
        int b = s.ready("Bob", "Erlik", 3);
        s.turn("Anna", Phase.UNLOCK).run("Anna: yes");
        assertEquals(3, s.c(a).counters(), s.g.log().toString());
        assertEquals(3, s.c(b).counters());
    }

    /** Recalled to the Founder with no 3 vampires of a clan does nothing, so it is not offered to be resolved. */
    @Test
    void recalledToTheFounderNotOfferedWhenItCannotAct() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Recalled to the Founder", Zone.IN_PLAY);
        s.card("Bob", "Blood Trade", Zone.IN_PLAY);
        s.ready("Anna", "Ayelech", 3);
        s.turn("Anna", Phase.UNLOCK).run();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Recalled")), s.labels().toString());
    }

    /** Thirst: after a minion phase, the Methuselah's ready vampires younger than the Gehenna event count that didn't hunt burn 1 blood. */
    @Test
    void thirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Thirst", Zone.IN_PLAY);
        s.card("Bob", "Unmasking, The", Zone.IN_PLAY);
        s.card("Bob", "Blood Trade", Zone.IN_PLAY);
        s.card("Bob", "Slow Withering, The", Zone.IN_PLAY);
        s.card("Bob", "Torpid Blood", Zone.IN_PLAY);
        int keith = s.ready("Anna", "Keith Moody", 3); // capacity 3 < 5
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int hunter = s.ready("Anna", "Anarch Convert", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Anarch Convert hunts", "Anna: end the minion phase");
        assertEquals(2, s.c(keith).counters());
        assertEquals(1, s.c(hunter).counters(), "hunted: no burn");
        assertEquals(3, s.c(ayelech).counters(), "capacity 7: not affected");
    }

    /** The Kiss of Ra [FOR]: a vampire without Fortitude attempts to block: it burns 2 blood, goes to torpor, the action ends. */
    @Test
    void kissOfRa() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.ready("Anna", "Erlik", 4);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Kiss of Ra, The");
        s.turn("Anna", Phase.MINION).run("Anna: Erlik bleeds Bob", "Bob: Ayelech blocks", "Anna: play Kiss of Ra, The [FOR]",
                "Anna: Ayelech");
        assertEquals(Zone.TORPOR, s.c(ayelech).zone());
        assertEquals(1, s.c(ayelech).counters(), "2 blood burned");
        assertEquals(30, s.pool("Bob"), "the action ended, no bleed");
        assertTrue(s.c(erlik).locked(), "the acting vampire stays locked");
    }

    /** Call of the Hungry Dead [NEC]: the block attempt fails, the blocker can't try again, the bleed goes through. */
    @Test
    void callOfTheHungryDead() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.ready("Anna", "Erlik", 4);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Call of the Hungry Dead");
        s.turn("Anna", Phase.MINION).run("Anna: Erlik bleeds Bob", "Bob: Ayelech blocks", "Anna: play Call of the Hungry Dead [NEC]");
        assertEquals(3, s.c(erlik).counters(), "1 blood");
        assertEquals(28, s.pool("Bob"), "bleed 2");
        assertTrue(!s.c(ayelech).locked());
    }

    /** Freak Drive [for] after a successful action: unlock the acting vampire. */
    @Test
    void freakDrive() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.ready("Anna", "Erlik", 4);
        s.hand("Anna", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Erlik bleeds Bob", "Anna: play Freak Drive [for]");
        assertEquals(28, s.pool("Bob"));
        assertTrue(!s.c(erlik).locked());
        assertEquals(3, s.c(erlik).counters());
    }

    /** Freak Drive [FOR] is only usable if the action was blocked; not after a successful one. */
    @Test
    void freakDriveBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erlik = s.ready("Anna", "Erlik", 4);
        s.hand("Anna", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Erlik bleeds Bob");
        assertTrue(s.asked("Anna", "action.after").stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("[FOR]"))), "not after a successful action");
    }

    /** Smiling Jack: Anna moves a pool to it in her unlock phase; in Bob's, Bob burns that much pool and/or blood. */
    @Test
    void smilingJack() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = s.card("Anna", "Smiling Jack, The Anarch", Zone.IN_PLAY);
        s.ready("Anna", "Ayelech", 3);
        int keith = s.ready("Bob", "Keith Moody", 3);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(1, s.c(jack).counters());
        assertEquals(29, s.pool("Anna"));
        s.turn("Bob", Phase.UNLOCK).run("Bob: 0", "Bob: 1 blood from Keith Moody");
        assertEquals(30, s.pool("Bob"));
        assertEquals(2, s.c(keith).counters());
    }

    /** Carlton van Wyk: in your discard phase, burn him to burn a vampire who committed diablerie since your last turn. */
    @Test
    void carltonBurnsADiablerist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int carlton = s.card("Anna", "Carlton Van Wyk", Zone.READY);
        int erlik = s.ready("Bob", "Erlik", 4);
        s.c(erlik).diablerieTurn = s.g.turnNumber;
        s.g.player(s.seat("Anna")).lastTurn = s.g.turnNumber;
        s.turn("Anna", Phase.DISCARD).run("Anna: use Carlton Van Wyk", "Anna: Erlik");
        assertEquals(Zone.ASH_HEAP, s.c(carlton).zone());
        assertEquals(Zone.ASH_HEAP, s.c(erlik).zone());
    }

    /** A clan requirement is met by a vampire of that clan only: Nephandus (an ally) can't recruit another Nephandus. */
    @Test
    void anAllyCannotRecruitAClanRestrictedAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Nephandus", Zone.READY);
        s.hand("Anna", "Nephandus");
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("recruits")), s.labels().toString());
    }

    /** A recruited ally's card is replaced once: the hand rule doesn't draw for it too while its as-played window is over. */
    @Test
    void recruitingDrawsOneReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Antonio d'Erlette", 5);
        int neph = s.card("Anna", "Nephandus", Zone.HAND);
        s.hand("Anna", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection");
        for (int i = 0; i < 9; i++) {
            s.library("Anna", "Bonding");
        }
        s.g.handRule = true;
        s.turn("Anna", Phase.MINION).run("Anna: Antonio d'Erlette recruits Nephandus");
        assertEquals(7, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), s.g.log().toString());
        assertEquals(Zone.READY, s.c(neph).zone());
    }

    /** The action in progress records what the table shows: its card in the stack, the cards played in it, and its aims. */
    @Test
    void actionStackAndAims() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int bob = s.seat("Bob");
        s.ready("Bob", "Erlik", 3);
        s.turn("Anna", Phase.MINION).answer("Anna: Ayelech bleeds Bob");
        s.g.next();
        var a = s.g.action();
        assertTrue(a.aims().contains(new ActionState.Aim("seat", bob, -1)), a.aims().toString());
        assertTrue(a.directed());
        assertEquals(ayelech, a.acting());
    }

    /** Nephandus can burn another Methuselah's vampire in torpor as an action, and gains 1 life. */
    @Test
    void nephandusBurnsAVampireInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int neph = s.card("Anna", "Nephandus", Zone.READY);
        int victim = s.torpor("Bob", "Egothha", 2);
        s.ready("Bob", "Ayelech", 4);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Nephandus action: burn")), s.labels().toString());
        s.answer("Anna: Nephandus action: burn a vampire in torpor");
        s.answer("Anna: Bob");
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Egothha")), s.labels().toString());
        s.answer("Anna: Egothha");
        s.run();
        // "(D)": directed at the victim's controller, so Bob may block it (found in a played game: it was undirected)
        assertFalse(s.asked("Bob", "action.block").isEmpty(), s.g.log().toString());
        assertEquals(Zone.ASH_HEAP, s.c(victim).zone(), s.g.log().toString());
    }

    /** Nephandus: each strike of the opposing minion against him in combat inflicts 1 less damage. */
    @Test
    void nephandusTakesLessDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Erlik", 4);
        int nephandus = s.card("Bob", "Nephandus", Zone.READY);
        s.c(nephandus).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Erlik bleeds Bob", "Bob: Nephandus blocks");
        assertEquals(2, s.c(nephandus).counters(), "a hand strike for 1, reduced to 0: " + s.g.log());
        assertEquals(30, s.pool("Bob"));
    }

    /** Restricted Vitae: vampires cannot hunt unless they must. */
    @Test
    void restrictedVitae() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 1);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().noneMatch(l -> l.equals("Ayelech hunts")), s.labels().toString());
        assertTrue(s.labels().stream().anyMatch(l -> l.equals("Ayelech bleeds Bob")), s.labels().toString());
    }
}
