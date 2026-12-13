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

/** Black Hand (2003) and its promo: every card runs, and a scenario for each kernel piece it brought. */
class BlackHandTest {

    /** Waiting for a kernel piece of their own. */
    static final Set<String> LEFT_OUT = Set.of();

    static List<Card> bh() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("BH") || c.inSet("Promo-20031105")).toList();
    }

    @Test
    void everyBlackHandCardRuns() {
        List<Card> cards = bh().stream().filter(c -> !LEFT_OUT.contains(c.name())).toList();
        assertEquals(List.of(), problems(cards));
        assertEquals(286 - LEFT_OUT.size(), cards.size());
    }

    /** Blooding makes a Sabbat vampire Black Hand, and the Seraph referendum then makes it a Seraph with 2 blood. */
    @Test
    void bloodingThenSeraph() {
        Scenario s = Scenario.table("Anna", "Bob");
        int henry = s.ready("Anna", "Henry Taylor", 2);
        s.hand("Anna", "Blooding");
        s.turn("Anna", Phase.MINION).run("Anna: Henry Taylor plays Blooding");
        assertTrue(s.g.blackHand(henry), log(s));
        assertFalse(s.g.seraph(henry), log(s));
        s.c(henry).locked = false;
        s.hand("Anna", "Seraph");
        s.turn("Anna", Phase.MINION, 6).run("Anna: Henry Taylor plays Seraph", "Anna: Henry Taylor",
                "Anna: Seraph: 1 vote for");
        assertTrue(s.g.seraph(henry), log(s));
        assertEquals(5, s.c(henry).counters(), log(s));
    }

    /** Blackhorse Tanner: once each turn, a card drawn goes to the bottom of the library and another is drawn. */
    @Test
    void blackhorseTannerRedrawsOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tanner = s.ready("Anna", "Blackhorse Tanner", 5);
        s.library("Anna", "Dodge", "Majesty", "Deflection");
        var lib = s.g.player(s.seat("Anna")).zone(Zone.LIBRARY);
        int first = lib.getFirst();
        int second = lib.get(1);
        s.hand("Anna", "Corporal Reservoir");
        s.turn("Anna", Phase.MASTER).run("Anna: play Corporal Reservoir", "Anna: Blackhorse Tanner", "Anna: yes");
        var hand = s.g.player(s.seat("Anna")).zone(Zone.HAND);
        assertTrue(hand.contains(second), log(s));
        assertFalse(hand.contains(first), log(s));
        assertEquals(first, lib.getLast(), log(s));
        assertEquals(1, s.c(tanner).attached.size(), log(s));
    }

    /** Día de los Muertos: the first referendum a Sabbat vampire of yours calls this turn passes with no polling. */
    @Test
    void diaDeLosMuertosPassesASabbatReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Henry Taylor", 4);
        s.hand("Anna", "Día de los Muertos", "Kine Resources Contested");
        s.turn("Anna", Phase.MASTER).run("Anna: play Día de los Muertos");
        s.g.phase = Phase.MINION;
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run("Anna: Henry Taylor plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertTrue(log(s).contains("the referendum passes automatically"), log(s));
    }

    /** Vox Senis in play: every Methuselah has a vote of their own in each referendum. */
    @Test
    void voxSenisGivesEveryoneAVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.card("Anna", "Vox Senis", Zone.IN_PLAY);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: Vox Senis: 1 vote against");
        assertTrue(log(s).contains("the referendum fails, 1 to 1"), log(s));
    }

    /** Loyalist, by a locked Ventrue antitribu: 3 votes against, cast at once. */
    @Test
    void loyalistVotesAgainst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int tanner = s.ready("Bob", "Blackhorse Tanner", 3);
        s.c(tanner).locked = true;
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Loyalist");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: play Loyalist with Blackhorse Tanner");
        assertTrue(log(s).contains("the referendum fails, 1 to 3"), log(s));
    }

    /** Thin-Blooded Seer: the new vampire pays twice the blood for its cards, and it is sterile. */
    @Test
    void thinBloodedSeerDoublesBloodCosts() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Olga Triminov", 3);
        s.hand("Anna", "Thin-Blooded Seer");
        s.turn("Anna", Phase.MINION).run("Anna: Olga Triminov plays Thin-Blooded Seer");
        int seer = s.g.player(s.seat("Anna")).zone(Zone.READY).stream()
                .filter(i -> s.g.name(i).equals("Thin-Blooded Seer")).findFirst().orElseThrow();
        assertTrue(s.g.isVampire(seer), log(s));
        int card = s.card("Anna", "Tenebrous Form", Zone.HAND);
        assertEquals(2, CardPlays.bloodCost(s.g, s.g.program(card), 0, seer), log(s));
        assertTrue(Statics.has(s.g, "sterile", seer), log(s));
    }

    /** Talons of the Dead: the vampire's directed actions cost 1 more blood, paid as the action succeeds. */
    @Test
    void talonsMakeDirectedActionsCostBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int caitlin = s.ready("Anna", "Caitlin", 3);
        s.on("Anna", "Talons of the Dead", caitlin);
        s.turn("Anna", Phase.MINION).run("Anna: Caitlin bleeds Bob");
        assertEquals(2, s.c(caitlin).counters(), log(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** The Admonitions: in its controller's discard phase, control passes counter-clockwise to a Methuselah with a ready Sabbat vampire. */
    @Test
    void admonitionsPassCounterClockwise() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Caitlin", 3);
        s.ready("Cid", "Lauren", 3);
        int adm = s.card("Anna", "Admonitions, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.DISCARD).run();
        assertEquals(s.seat("Bob"), s.g.controller(adm), log(s));
    }

    /** Gemini's Mirror [OBF]: a coin for each strike against the vampire; tails, the strike has no effect on it. */
    @Test
    void geminisMirrorFlipsForEachStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariel", 4);
        int jeffrey = s.ready("Bob", "Jeffrey Mullins", 3);
        s.hand("Bob", "Gemini's Mirror");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Jeffrey Mullins blocks",
                "Bob: play Gemini's Mirror [OBF] with Jeffrey Mullins");
        String log = log(s);
        assertTrue(log.contains("Gemini's Mirror: the coin comes up"), log); // the Mirror's 1 blood, and the strike or not
        boolean tails = log.contains("the coin comes up tails");
        assertEquals(tails ? 2 : 1, s.c(jeffrey).counters(), log);
    }

    /** Lessons in the Steel [AUS][FOR]: once damage got through, an optional press and a card of the opponent's hand discarded. */
    @Test
    void lessonsInTheSteelAfterDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Malachi", 4);
        s.ready("Bob", "Ariel", 4);
        s.hand("Anna", "Dodge");
        int dodge = s.g.player(s.seat("Anna")).zone(Zone.HAND).getFirst();
        s.hand("Bob", "Lessons in the Steel");
        s.turn("Anna", Phase.MINION).run("Anna: Malachi bleeds Bob", "Bob: Ariel blocks",
                "Bob: play Lessons in the Steel [AUS][FOR] with Ariel", "Bob: Dodge");
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).contains(dodge), log(s));
    }

    /** Resilient Mind: a Dominate action card played on the vampire has no effect on it, for 1 blood. */
    @Test
    void resilientMindShrugsOffDominate() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Malachi", 4);
        int ariel = s.ready("Bob", "Ariel", 4);
        s.on("Bob", "Resilient Mind", ariel);
        s.hand("Anna", "Steal the Mind");
        s.turn("Anna", Phase.MINION).run("Anna: Malachi plays Steal the Mind [dom]", "Anna: Ariel", "Bob: use Resilient Mind \"no effect\"");
        assertFalse(s.c(ariel).locked, log(s));
        assertEquals(3, s.c(ariel).counters(), log(s));
    }

    /** Last Stand: another Methuselah ousted ends the turn after the action, with no discard phase; their predator goes next. */
    @Test
    void lastStandEndsTheTurn() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Malachi", 4);
        s.ready("Anna", "Ariel", 4);
        s.ready("Cid", "Tamoszius", 3);
        int stand = s.card("Anna", "Last Stand", Zone.IN_PLAY);
        s.pool("Bob", 1);
        int turn = s.g.turnNumber;
        s.turn("Anna", Phase.MINION, turn);
        s.g.turnLimit(turn + 2);
        s.run("Anna: Malachi bleeds Bob");
        assertTrue(s.g.player(s.seat("Bob")).ousted, log(s));
        assertEquals(s.seat("Anna"), s.g.turnPlayer, log(s) + "\n" + s.asked.stream().map(q -> q.kind() + q.options()).toList());
        assertEquals(turn + 1, s.g.turnNumber, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(stand).zone, log(s));
        assertFalse(log(s).contains("discard phase"), log(s));
    }

    /** Extremis Boon: the Methuselah being ousted auctions the boon; the high bidder's pool keeps them in, the losers pay nothing. */
    @Test
    void extremisBoonKeepsItsPlayerIn() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Malachi", 4);
        s.ready("Cid", "Tamoszius", 3);
        s.hand("Bob", "Extremis Boon");
        s.pool("Bob", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Malachi bleeds Bob", "Bob: play Extremis Boon", "Cid: bid 2 pool",
                "Anna: bid 3 pool", "Cid: pass");
        assertFalse(s.g.player(s.seat("Bob")).ousted, log(s));
        assertEquals(3, s.pool("Bob"), log(s));
        assertEquals(27, s.pool("Anna"), log(s));
        assertEquals(30, s.pool("Cid"), log(s));
        int boon = s.g.player(s.seat("Bob")).zone(Zone.IN_PLAY).getFirst();
        assertEquals(s.seat("Anna"), s.c(boon).markedSeat, log(s));
    }

    /** Inscription [tha]: a Thaumaturgy card stored on it, paid as it is inscribed, used by its bearer, burning it. */
    @Test
    void inscriptionStoresAThaumaturgyCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tremere = s.ready("Anna", "Lauren", 4);
        int other = s.ready("Anna", "Malachi", 4);
        s.hand("Anna", "Inscription", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Lauren equips with Inscription", "Anna: Malachi",
                "Anna: Theft of Vitae");
        int ins = s.c(other).attached.stream().filter(c -> s.g.name(c).equals("Inscription")).findFirst().orElseThrow();
        assertEquals(1, s.c(ins).stored.size(), log(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().noneMatch(c -> s.g.name(c).equals("Theft of Vitae")), log(s));
        assertTrue(s.g.playable(s.seat("Anna")).contains(s.c(ins).stored.getFirst()), log(s));
        // Malachi, with no Thaumaturgy, uses it as its strike, paying nothing; the Inscription burns
        s.ready("Bob", "Tamoszius", 3);
        s.c(other).locked = false;
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds Anna", "Anna: Malachi blocks",
                "Anna: strike with Theft of Vitae [tha]");
        assertEquals(Zone.ASH_HEAP, s.c(ins).zone, log(s));
        assertTrue(log(s).contains("Malachi strikes: strike with Theft of Vitae"), log(s));
    }
}
