package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Deck plans (docs/design.md, Bots → Deck plans): the loader's checks, the plans in data/decks/plans, and play. */
class DeckPlanTest {

    static final Path PLANS = Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks/plans");
    static final Deck ARIKA = TournamentTest.decks(List.of("Arika Turbo.txt")).getFirst();

    static DeckPlan arika(String text) {
        return DeckPlan.parse(text, "test", BotGamesTest.REGISTRY, ARIKA);
    }

    static String error(String text) {
        return assertThrows(IllegalArgumentException.class, () -> arika(text)).getMessage();
    }

    /** Every plan in data/decks/plans is for a deck of data/decks and reads against it with no mistake. */
    @Test
    void everyPlanReads() throws IOException {
        DeckPlan.Library plans = TournamentTest.plans();
        try (var files = Files.list(PLANS)) {
            List<String> names = files.map(f -> f.getFileName().toString()).filter(f -> f.endsWith(".yaml"))
                    .map(f -> f.substring(0, f.length() - ".yaml".length())).sorted().toList();
            assertEquals(names, plans.plans().keySet().stream().sorted().toList(), "a plan for a deck not in the index");
            assertTrue(names.size() >= 2, names.toString());
        }
        DeckPlan a = plans.forDeck("Arika Turbo.txt");
        assertNotNull(a);
        assertEquals(1, a.combos().size());
        assertEquals(11, a.combos().getFirst().steps().size()); // 7 for the loop, 4 digging with Distraction
        assertEquals(3, a.groups().get("Praxis Seizure").size());
        assertEquals(new DeckPlan.X(true, 2), a.combos().getFirst().steps().get(3).x());
        assertEquals(1, a.params(RuleBot.Params.DEFAULT).maxMinions());
        DeckPlan t = plans.forDeck("v5-toreador");
        assertNotNull(t);
        assertEquals(-1.0, t.cards().get(101989)); // Toreador Grand Ball: never
        assertEquals(DeckPlan.Style.DEFAULT, t.style());
        assertEquals(DeckPlan.Style.BRUISE, plans.forDeck("Polish Caine Murderhobos.txt").style());
        assertTrue(error("deck: Arika Turbo\nstyle: brawl\n").contains("style: 'brawl' is not default or bruise"));
        assertTrue(error("deck: Arika Turbo\nsearch: [Helicopter]\n").contains("search: 'Helicopter' is not a library card"));
    }

    @Test
    void aSmallPlan() {
        DeckPlan p = arika("""
                deck: Arika Turbo
                vampires: {Arika: [acts]}
                priorities: {influence: {reserve: 5}}
                cards: {Distraction: 12}
                reserve: {Awe: 2}
                targeting: {methuselah: weakest}
                combos:
                  - by: acts
                    steps: [{card: Awe, when: [acting, "blood >= 3"], x: 4}]
                """);
        assertEquals(5, p.params(RuleBot.Params.DEFAULT).reserve());
        assertEquals(DeckPlan.Targeting.WEAKEST, p.targeting());
        assertEquals(DeckPlan.Role.ACTS, p.combos().getFirst().byRole());
        assertEquals(new DeckPlan.X(false, 4), p.combos().getFirst().steps().getFirst().x());
        assertEquals(List.of("acting", "blood >= 3"),
                p.combos().getFirst().steps().getFirst().when().stream().map(Object::toString).toList());
    }

    /** A plan may name only the deck's own cards and vampires, and is checked as a whole: every mistake reported. */
    @Test
    void mistakesAreReported() {
        String m = error("""
                deck: Arika Turbo
                vampires: {Arika: [boss], Theo Bell: [acts]}
                priorities: {minion: {reserve: 3}, lunch: {x: 1}}
                reserve: {Kevlar Vest: 1, Awe: 0}
                cards: {No Such Card: 3}
                targeting: {methuselah: nobody}
                combos:
                  - by: Arika
                    steps:
                      - {card: Awe, when: [has Theo Bell, "blood ~ 3", tired], x: lots}
                      - {card: Arika}
                  - by: Nobody
                    steps: []
                strategy: win
                """);
        for (String expected : List.of("unknown part 'strategy'", "'boss' is neither", "'Theo Bell' is not a vampire of the deck",
                "no number 'reserve'", "no phase 'lunch'", "'Kevlar Vest' is not a library card of the deck",
                "reserve Awe: not a count", "'No Such Card'", "'nobody' is not prey", "no condition 'blood ~ 3'",
                "no condition 'tired'", "x is a number or blood-N", "'Arika' is not a library card",
                "'Nobody' is neither", "no steps")) {
            assertTrue(m.contains(expected), expected + " in\n" + m);
        }
        // a crypt card may be named in a condition (has: on the vampire), not as a step
        assertTrue(error("deck: Only Barons\n").contains("not 'Arika Turbo'"));
        assertTrue(error("deck: [x]\n").contains("deck: not a name"));
        assertTrue(error("- a list\n").contains("a plan is a map"));
    }

    /**
     * The plan makes the loop happen: over the same seeded two-seat games against the rule bot, the planned Arika
     * passes Praxis Seizure (the step that lets the Gem bring the next Arika) far more often than the unplanned one. Seeded, so it
     * either always passes or always fails.
     */
    @Test
    void thePlanRunsTheLoop() {
        DeckPlan.Library plans = TournamentTest.plans();
        Deck other = TournamentTest.decks(List.of("v5-tremere.txt")).getFirst();
        int planned = 0;
        int unplanned = 0;
        for (long seed = 1; seed <= 60; seed++) {
            planned += loops(seed, other, plans);
            unplanned += loops(seed, other, DeckPlan.Library.NONE);
        }
        System.out.println("Praxis Seizures passed: planned " + planned + ", unplanned " + unplanned);
        assertTrue(planned >= 2 * unplanned + 5, "planned " + planned + ", unplanned " + unplanned);
    }

    /** How many Praxis Seizures Arika passed in one game: the step that makes the next Arika younger. */
    private static int loops(long seed, Deck other, DeckPlan.Library plans) {
        Game g = Game.start(BotGamesTest.REGISTRY, List.of(ARIKA, other), seed);
        g.turnLimit(40);
        Agent[] bots = {new RuleBot(seed * 31, RuleBot.Params.DEFAULT, plans), new RuleBot(seed * 37)};
        g.play(s -> bots[s], 100_000);
        int n = 0;
        boolean praxis = false;
        for (String l : g.log()) {
            if (l.contains(" takes an action with ")) {
                praxis = l.startsWith("Arika takes an action with Praxis Seizure");
            } else if (praxis && l.startsWith("the referendum passes")) {
                n++;
                praxis = false;
            }
        }
        return n;
    }
}
