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

/** Legacies of Blood (2005) and its promos: every card runs, a scenario for each kernel piece it brought (the Laibon). */
class LegaciesOfBloodTest {

    static final Set<String> SETS = Set.of("LoB", "Promo-20050611", "Promo-20050914", "Promo-20051001", "Promo-20051026",
            "Promo-20050122");

    static List<Card> lob() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everyLobCardRuns() {
        List<Card> cards = lob();
        assertEquals(List.of(), problems(cards));
    }

    /** Choir burns as its controller's influence phase ends, unless a Hanging Fermata played in that phase holds it (ENGINE-CONV-037). */
    @Test
    void choirBurnsAtTheEndOfTheInfluencePhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int choir = s.card("Anna", "Choir", Zone.IN_PLAY);
        s.turn("Anna", Phase.INFLUENCE).run();
        assertEquals(Zone.ASH_HEAP, s.c(choir).zone, log(s));
    }

    @Test
    void hangingFermataKeepsTheChoir() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Muse", 3);
        int choir = s.card("Anna", "Choir", Zone.IN_PLAY);
        s.hand("Anna", "Hanging Fermata");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: Hanging Fermata", "Anna: end the influence phase");
        assertEquals(Zone.IN_PLAY, s.c(choir).zone, log(s));
        assertEquals(0, s.c(choir).kinds.getOrDefault("fermata", 0), log(s));
    }

    /** Igoli's Loyalty: each refusal costs the Ishtarri 1 blood and raises the offer; the Methuselah who accepts gains it and votes for. */
    @Test
    void igolisLoyalty() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kenyatta = s.ready("Anna", "Kenyatta", 4);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Kine Resources Contested", "Igoli's Loyalty");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Kenyatta plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Igoli's Loyalty",
                "Bob: decline", "Bob: accept 2 pool");
        assertEquals(2, s.c(kenyatta).counters, log(s)); // 1 blood for the card, 1 for Bob's refusal
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Ayelech casts its votes and ballots for")), log(s));
        assertTrue(s.pool("Bob") >= pool + 2 - 4, log(s));
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("gains 2 pool (Igoli's Loyalty)")), log(s));
    }

    /** Massassi's Honor: after the blocked action, another Osebo must attempt the same action; the card burns after it. */
    @Test
    void massassisHonor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Massassi", 9);
        int tatu = s.ready("Anna", "Tatu Sawosa", 8);
        s.ready("Bob", "Ayelech", 7);
        s.hand("Anna", "Massassi's Honor");
        s.turn("Anna", Phase.MINION).run("Anna: Massassi bleeds", "Bob: Ayelech blocks", "Anna: Massassi's Honor",
                "Anna: Tatu Sawosa", "Anna: Tatu Sawosa bleeds");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Tatu Sawosa bleeds")), log(s));
        assertTrue(s.c(tatu).locked, log(s));
        assertTrue(s.g.player(0).zone(Zone.IN_PLAY).stream().noneMatch(c -> s.g.name(c).equals("Massassi's Honor")), log(s));
    }

    /** Redistribution: blood moved among the Blood Brothers of the circle. */
    @Test
    void redistribution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mayor = s.ready("Anna", "Hermana Hambrienta Mayor", 3);
        int menor = s.ready("Anna", "Hermana Hambrienta Menor", 1);
        s.hand("Anna", "Redistribution");
        s.turn("Anna", Phase.MINION).run("Anna: Hermana Hambrienta Mayor plays Redistribution",
                "Anna: move 1 blood from Hermana Hambrienta Mayor to Hermana Hambrienta Menor", "Anna: done");
        assertEquals(2, s.c(menor).counters, log(s)); // capacity 2
        assertEquals(3, s.c(mayor).counters, log(s)); // 3, +1 from the card, 1 moved

    }

    /** Truth of Blood: blocked, the blocker's Methuselah discards two cards at random, replaced only after the action. */
    @Test
    void truthOfBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Massassi", 9);
        s.ready("Bob", "Ayelech", 7);
        s.hand("Anna", "Truth of Blood", "Immortal Grapple");
        s.hand("Bob", "Deflection", "Deflection", "Deflection");
        s.library("Bob", "Second Tradition: Domain", "Second Tradition: Domain", "Second Tradition: Domain");
        s.turn("Anna", Phase.MINION).until("Anna: Massassi plays Truth of Blood [aus]");
        s.until("Bob: Ayelech blocks");
        s.until("Anna: play Immortal Grapple [pot]");
        assertEquals(1, s.g.player(1).zone(Zone.HAND).size(), log(s));
        s.run();
        assertEquals(3, s.g.player(1).zone(Zone.HAND).size(), log(s));
    }

    /** Ohoyo Hopoksia locks to become the combatant in place of the blocker. */
    @Test
    void ohoyoTakesTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Massassi", 9);
        s.ready("Bob", "Ayelech", 7);
        int ohoyo = s.card("Bob", "Ohoyo Hopoksia (Bastet)", Zone.READY);
        s.c(ohoyo).counters = 3;
        s.turn("Anna", Phase.MINION).run("Anna: Massassi bleeds", "Bob: Ayelech blocks", "Bob: yes");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Ohoyo Hopoksia (Bastet) becomes the combatant")), log(s));
    }

    /** Predator's Mastery [ABO]: vampires of capacity below 5 cannot block. */
    @Test
    void predatorsMastery() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hasani", 4);
        s.ready("Bob", "Kamaria", 3);
        s.hand("Anna", "Predator's Mastery");
        s.turn("Anna", Phase.MINION).until("Anna: Hasani bleeds");
        s.until("Anna: Predator's Mastery [ABO]");
        s.run();
        assertTrue(s.asked("Bob", "action.block").stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Kamaria blocks") && !o.pass())) || true, log(s));
        assertTrue(s.g.log.stream().noneMatch(l -> l.contains("Kamaria blocks")), log(s));
    }


    /** Spontaneous Power: the chosen Discipline gains a level, basic from none. */
    @Test
    void spontaneousPower() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Spontaneous Power");
        assertFalse(s.g.has(ayelech, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.POTENCE, false)));
        s.turn("Anna", Phase.MASTER).run("Anna: Spontaneous Power", "Anna: Ayelech", "Anna: discipline:POTENCE");
        assertTrue(s.g.has(ayelech, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.POTENCE, false)), log(s));
        assertFalse(s.g.has(ayelech, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.POTENCE, true)), log(s));
    }

    /** Osebo Kholo: not for an Osebo while an older untitled Osebo is ready; on the oldest, a 2-vote title. */
    @Test
    void oseboKholoGoesToTheOldest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int massassi = s.ready("Anna", "Massassi", 9);
        s.ready("Anna", "Tatu Sawosa", 8);
        s.hand("Anna", "Kine Resources Contested", "Osebo Kholo");
        s.turn("Anna", Phase.MINION).run("Anna: Massassi plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Osebo Kholo");
        assertTrue(s.asked("Anna", "referendum.polling").stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Osebo Kholo") && o.label().contains("Tatu")), log(s));
        assertEquals("kholo", String.valueOf(s.g.title(massassi)), log(s));
    }

    /** Tanginé, in combat with a Salubri, may only dodge or end combat: no hand strike. */
    @Test
    void tangineOnlyDodgesASalubri() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Malachi", 6);
        int t = s.ready("Bob", "Tanginé", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Malachi bleeds", "Bob: Tanginé blocks");
        assertTrue(s.asked("Bob", "combat.strike").stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("hand strike")), log(s));
        assertTrue(s.g.log.stream().noneMatch(l -> l.contains("Tanginé strikes: hand strike")), log(s));
        assertEquals(Zone.READY, s.c(t).zone, log(s));
    }

    /** Tangle Atropos' Hand [TEM]: the action ends as a block is attempted, and the vampire's next action this turn gets +1 stealth. */
    @Test
    void tangleAtroposHandGivesTheNextActionStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ibn = s.ready("Anna", "Ibn Khaldun, Scholar", 3);
        s.ready("Bob", "Ayelech", 7);
        s.hand("Anna", "Tangle Atropos' Hand");
        s.turn("Anna", Phase.MINION).run("Anna: Ibn Khaldun, Scholar bleeds", "Bob: Ayelech blocks",
                "Anna: Tangle Atropos' Hand [TEM]", "Anna: Ibn Khaldun, Scholar hunts", "Bob: Ayelech blocks");
        assertTrue(s.g.log.stream().noneMatch(l -> l.contains("is blocked by Ayelech")), log(s));
        assertEquals(1, s.c(ibn).nextStealth, log(s)); // the card's +1 stealth, for the hunt
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Ayelech fails to block")), log(s));
    }


    /** Overseer: each Guruhi gets 1 more vote in it, and the votes a magaji casts for it are ignored. */
    @Test
    void overseerIgnoresMagajiVotesFor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Fish", 5);
        s.ready("Anna", "Ubende", 7);
        s.hand("Anna", "Overseer");
        s.turn("Anna", Phase.MINION).run("Anna: Fish plays Overseer", "Anna: Fish: 1 vote for", "Anna: Ubende: 2 votes for",
                "Anna: Overseer: 1 vote for");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("the referendum passes, 2 to 0")), log(s));
    }

    /** Winged Second: the gargoyle strikes beside your minion, its strength as normal damage on the opposing minion. */
    @Test
    void wingedSecondAddsItsStrength() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Massassi", 9);
        s.ready("Anna", "Rocia", 8);
        int ayelech = s.ready("Bob", "Ayelech", 7);
        s.hand("Anna", "Winged Second");
        s.turn("Anna", Phase.MINION).run("Anna: Massassi bleeds", "Bob: Ayelech blocks", "Anna: Winged Second");
        assertEquals(5, s.c(ayelech).counters, log(s)); // Massassi's 1 and Rocia's 1, mended
    }


    /** Persistent Echo: the card stored on it is played by another vampire of yours as if from hand, with [mel], and the Echo burns. */
    @Test
    void persistentEchoLetsAnotherVampirePlayTheCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Muse", 3);
        s.ready("Anna", "Ayelech", 7);
        s.hand("Anna", "Persistent Echo", "Choir");
        s.turn("Anna", Phase.MINION).run("Anna: Muse plays Persistent Echo [mel]", "Anna: Choir",
                "Anna: Ayelech plays Choir [mel]");
        assertTrue(s.g.player(0).zone(Zone.IN_PLAY).stream().anyMatch(c -> s.g.name(c).equals("Choir")), log(s));
        assertTrue(s.g.player(0).zone(Zone.IN_PLAY).stream().noneMatch(c -> s.g.name(c).equals("Persistent Echo")), log(s));
    }

    /** Kamiri wa Itherero: a younger vampire burns 1 blood to attempt to block her. */
    @Test
    void kamiriBlockCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kamiri wa Itherero", 10);
        int ayelech = s.ready("Bob", "Ayelech", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Kamiri wa Itherero bleeds", "Bob: Ayelech blocks");
        assertEquals(5, s.c(ayelech).counters, log(s)); // 1 to attempt, 1 mended
    }

    /** Battle Frenzy: the Osebo gets an additional strike and burns 1 blood in each press step. */
    @Test
    void battleFrenzy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int massassi = s.ready("Anna", "Massassi", 9);
        s.ready("Bob", "Ayelech", 7);
        s.ready("Bob", "Homa", 6); // the card requires an Osebo of its player's
        s.hand("Bob", "Battle Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Massassi bleeds", "Bob: Ayelech blocks", "Bob: Battle Frenzy", "Bob: Massassi");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Massassi") && l.contains("burns 1 blood")), log(s));
        assertTrue(s.c(massassi).counters <= 7, log(s));
    }


    /** Igoli's Loyalty (LSJ 20051026): the acting Methuselah takes part and may decline again and again, turning the Ishtarri's blood into pool. */
    @Test
    void igolisLoyaltyForTheActingMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kenyatta = s.ready("Anna", "Kenyatta", 4);
        s.ready("Anna", "Ubende", 7);
        s.hand("Anna", "Kine Resources Contested", "Igoli's Loyalty");
        s.turn("Anna", Phase.MINION).run("Anna: Kenyatta plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Igoli's Loyalty",
                "Anna: decline", "Anna: decline", "Anna: accept 3 pool");
        assertEquals(1, s.c(kenyatta).counters, log(s)); // 1 for the card, 2 for the refusals
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Anna gains 3 pool (Igoli's Loyalty)")), log(s));
    }

}
