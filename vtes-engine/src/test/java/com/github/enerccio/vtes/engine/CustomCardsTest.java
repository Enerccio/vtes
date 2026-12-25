package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Custom cards, the users' own (docs/custom-cards.md): a registry over the official one, two scripts of one id in two games at once, and
 * what a script that goes wrong does to its game (ENGINE-CONV-043, 044).
 */
class CustomCardsTest {

    private static final int ID = 1_000_000;

    private static Ir.CardProgram compile(int id, String source) {
        CardScripts.Result r = CardScripts.compileCustom(id, source, null);
        assertTrue(r.ok(), () -> r.errors().toString());
        return r.scripts().cards().getFirst();
    }

    private static CardRegistry with(Ir.CardProgram... cards) {
        return Scenario.REGISTRY.with(List.of(cards));
    }

    private static Ir.CardProgram master(int id, String name, String body) {
        return compile(id, "card " + id + " \"" + name + "\" {\n traits { type: [MASTER] text: \"Trifle.\" }\n tags trifle\n" + body + "\n}");
    }

    /** A master card that stays in play. */
    private static Ir.CardProgram permanent(String body) {
        return compile(ID, "card " + ID + " \"Odd Card\" {\n traits { type: [MASTER] text: \"Put this card in play.\" }\n"
                + " effect { put_in_play(self) }\n" + body + "\n}");
    }

    private static Ir.CardProgram vampire(int id, String traits, String body) {
        return compile(id, "card " + id + " \"Odd Vampire\" {\n traits { type: [VAMPIRE] clan: Caitiff capacity: 5 group: 5 sect: Camarilla "
                + traits + " text: \"Camarilla: Odd.\" }\n" + body + "\n}");
    }

    // ---- the registry -----------------------------------------------------------------------------------------------

    @Test
    void aRegistryLiesOverTheOfficialOne() {
        CardRegistry official = Scenario.REGISTRY;
        Ir.CardProgram a = master(ID, "Blood Tithe", "effect { gain_pool(you, 1) }");
        Ir.CardProgram b = master(ID + 1, "Second Tithe", "effect { gain_pool(you, 2) }");
        CardRegistry r = official.with(List.of(b, a));
        assertSame(a, r.get(ID));
        assertSame(a, r.byName("Blood Tithe"));
        assertSame(official.get(100001), r.get(100001));
        assertEquals(official.cards().size() + 2, r.cards().size());
        assertEquals(List.of(a, b), r.extra());
        assertTrue(official.find(ID).isEmpty(), "the official registry is as it was");
        assertSame(official, official.with(List.of()));
        assertTrue(CardRegistry.custom(ID) && !CardRegistry.custom(999_999) && !CardRegistry.custom(200_001));
        // one over another is the same as both at once
        CardRegistry twice = official.with(List.of(b)).with(List.of(a));
        assertEquals(r.version(), twice.version());
        assertSame(b, twice.get(ID + 1));
        assertThrows(IllegalArgumentException.class, () -> r.with(List.of(a)));
        assertThrows(IllegalArgumentException.class, () -> official.with(List.of(official.get(100001))));
    }

    @Test
    void theVersionIsThatOfTheScripts() {
        CardRegistry one = with(master(ID, "Blood Tithe", "effect { gain_pool(you, 1) }"));
        assertNotEquals(Scenario.REGISTRY.version(), one.version());
        assertEquals(one.version(), with(master(ID, "Blood Tithe", "effect { gain_pool(you, 1) }")).version());
        assertNotEquals(one.version(), with(master(ID, "Blood Tithe", "effect { gain_pool(you, 2) }")).version());
    }

    @Test
    void aDeckListNamesACustomCard() {
        CardRegistry r = with(master(ID, "Blood Tithe", "effect { gain_pool(you, 1) }"));
        assertEquals(ID, r.names().find("Blood Tithe", null, false).getFirst().id());
        assertTrue(Scenario.REGISTRY.names().find("Blood Tithe", null, false).isEmpty());
        assertFalse(r.names().find("Govern the Unaligned", null, false).isEmpty(), "the official names are there too");
    }

    @Test
    void aHundredCardsAreLaidOverInUnderAMillisecond() {
        List<Ir.CardProgram> cards = IntStream.range(0, 100).mapToObj(i -> master(ID + i, "Tithe " + i, "effect { gain_pool(you, 1) }")).toList();
        long best = Long.MAX_VALUE; // the best of many: the machine may be busy
        for (int i = 0; i < 300; i++) {
            long begun = System.nanoTime();
            Scenario.REGISTRY.with(cards);
            best = Math.min(best, System.nanoTime() - begun);
        }
        assertTrue(best < 1_000_000, best + " ns");
    }

    // ---- two scripts of one id ----------------------------------------------------------------------------------------

    @Test
    void twoGamesMergeAVampireEachByItsOwnScript() {
        Ir.CardProgram base = vampire(ID, "", "static { strength(self, +1) }");
        Scenario a = Scenario.table(with(base, vampire(ID + 1, "advanced: true", "static { bleed(self, +1) }")), "Anna", "Bob");
        Scenario b = Scenario.table(with(base, vampire(ID + 1, "advanced: true", "static { bleed(self, +4) }")), "Anna", "Bob");
        List<Integer> bleeds = new ArrayList<>();
        for (Scenario s : List.of(a, b, a)) {
            int v = s.g.newCard(ID, 0, Zone.READY);
            s.g.card(v).counters = 2;
            s.g.merge(v, s.g.newCard(ID + 1, 0, Zone.UNCONTROLLED));
            bleeds.add(s.g.program(v).modes().stream().mapToInt(m -> m.statics().size()).sum());
            bleeds.add(Statics.minionTotal(s.g, "bleed", v));
            assertEquals(1, Statics.minionTotal(s.g, "strength", v), "the base card's text applies too");
        }
        assertEquals(List.of(2, 1, 2, 4, 2, 1), bleeds);
    }

    @Test
    void twoGamesHaveEachItsOwnPlaceholder() {
        Ir.CardProgram one = vampire(ID, "", "static { bleed(self, +1) }");
        Ir.CardProgram two = compile(ID, "card " + ID + " \"Other Vampire\" {\n traits { type: [VAMPIRE] clan: Brujah capacity: 9"
                + " group: 5 sect: Camarilla text: \"Camarilla.\" }\n}");
        for (Ir.CardProgram p : List.of(one, two, one)) {
            Scenario s = Scenario.table(with(p), "Anna", "Bob");
            int v = s.g.newCard(ID, 0, Zone.READY);
            s.g.card(v).placeholder = true;
            assertEquals(p.traits(), s.g.program(v).traits());
            assertEquals(p.name(), s.g.program(v).name());
            assertTrue(s.g.program(v).modes().isEmpty(), "a placeholder has no text");
        }
    }

    @Test
    void twoGamesOpenTheGainWindowEachByItsOwnScript() {
        Ir.CardProgram moves = vampire(ID, "", """
                ability "move blood" {
                  when blood_would_gain if gainer == self and gained >= 1
                  limit 1 per action
                  target v: vampire where v.ready and v != self
                  effect { replace_gain(1) gain_blood(v, 1) }
                }""");
        Ir.CardProgram plain = vampire(ID, "", "static { strength(self, +1) }");
        for (Ir.CardProgram p : List.of(plain, moves, plain, moves)) {
            Scenario s = Scenario.table(with(p), "Anna", "Bob");
            int v = s.g.newCard(ID, 0, Zone.READY);
            s.g.card(v).counters = 1;
            int friend = s.ready("Anna", "Ayelech", 1);
            s.turn("Anna", Phase.MINION).until("Anna: Odd Vampire hunts");
            s.run(p == moves ? new String[] {"Anna: use Odd Vampire \"move blood\"", "Anna: Ayelech"} : new String[0]);
            assertEquals(p == moves ? 2 : 1, s.c(friend).counters, () -> s.g.log().toString() + s.asked);
            assertEquals(p == moves ? 1 : 2, s.c(v).counters);
        }
    }

    @Test
    void gamesInThreadsKeepTheirOwnScripts() {
        List<CardRegistry> registries = IntStream.rangeClosed(1, 8)
                .mapToObj(i -> with(vampire(ID, "", "static { bleed(self, +" + i + ") }"), vampire(ID + 1, "advanced: true", "static { strength(self, +1) }"))).toList();
        IntStream.range(0, 4000).parallel().forEach(i -> {
            Game g = Game.table(registries.get(i % 8), List.of("Anna", "Bob"), 1);
            int v = g.newCard(ID, 0, Zone.READY);
            g.merge(v, g.newCard(ID + 1, 0, Zone.UNCONTROLLED));
            assertEquals(i % 8 + 1, Statics.minionTotal(g, "bleed", v));
        });
    }

    @Test
    void theCacheOfCustomCardsDoesNotGrowForEver() {
        ProgramCache<Integer> cache = new ProgramCache<>();
        for (int i = 0; i < 3000; i++) {
            int n = i;
            assertEquals(n, cache.get(custom(n), p -> n));
        }
        assertTrue(cache.size() <= 1000, cache.size() + " kept");
    }

    private static Ir.CardProgram custom(int n) {
        Ir.CardProgram p = Scenario.byName("Test Ally");
        return new Ir.CardProgram(ID + n, p.name(), p.file(), "v" + n, p.traits(), p.tags(), p.modes(), p.nativeId(), p.rulings());
    }

    // ---- a statement that fails (ENGINE-CONV-044) -------------------------------------------------------------------------

    private static Scenario play(Ir.CardProgram p) {
        Scenario s = Scenario.table(with(p), "Anna", "Bob", "Carl");
        s.g.newCard(ID, 0, Zone.HAND);
        for (int seat = 0; seat < 3; seat++) {
            for (int i = 0; i < 40; i++) {
                s.g.newCard(Scenario.byName("Test Ally").id(), seat, Zone.LIBRARY);
            }
        }
        return s.turn("Anna", Phase.MASTER);
    }

    @Test
    void aStatementThatFailsIsLeftOut() {
        Scenario s = play(master(ID, "Blood Tithe", "effect { gain_pool(you, 1) gain_pool(you, 1 / (you.pool - you.pool)) gain_pool(you, 2) }"))
                .run("Anna: Blood Tithe");
        assertEquals(33, s.pool("Anna"));
        assertTrue(s.g.log().contains("Blood Tithe: this part could not be run (division by zero)"), s.g.log()::toString);
        assertEquals(List.of(new Game.Skipped(ID, "division by zero")), s.g.skipped());
        assertEquals(s.g.skipped(), s.g.copy().skipped());
    }

    @Test
    void aCardWhoseRequirementFailsIsNotOffered() {
        Scenario s = play(master(ID, "Blood Tithe", "requires 1 / (you.pool - you.pool) == 1 effect { gain_pool(you, 1) }")).run();
        assertTrue(s.asked.stream().flatMap(q -> q.options().stream()).noneMatch(o -> o.label().contains("Blood Tithe")));
        assertEquals("division by zero", s.g.skipped().getFirst().why());
    }

    @Test
    void aStaticAndATriggersConditionThatFailDoNothing() {
        Scenario s = Scenario.table(with(permanent("static { transfers(you, 1 / (you.pool - you.pool)) }\n"
                + "on minion_phase if 1 / (you.pool - you.pool) == 1 { gain_pool(you, 1) }")), "Anna", "Bob");
        s.g.newCard(ID, 0, Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run();
        assertEquals(30, s.pool("Anna"));
        assertEquals("division by zero", s.g.skipped().getFirst().why());
    }

    /** An amount below nothing is nothing: a burn does not give, a steal does not turn round. */
    @Test
    void lessThanNothingIsNothing() {
        for (String e : List.of("burn_pool(you, 0 - 3)", "gain_pool(you, 0 - 3)", "move_pool(you, you.prey, 0 - 3)", "burn_blood(v, 0 - 3)", "gain_blood(v, 0 - 3)", "add_blood(v, 0 - 3)",
                "add_counters(v, 0 - 3)", "remove_counters(v, 0 - 3)", "move_blood(v, w, 0 - 3)", "steal_blood(v, w, 0 - 3)", "damage(v, 0 - 3, unpreventable: true)")) {
            Scenario s = Scenario.table(with(master(ID, "Less", "effect { choose v: vampire where v.controller == you choose w: vampire where w.controller != you " + e + " }")), "Anna", "Bob");
            int v = s.ready("Anna", "Mister Schwartz", 4);
            int w = s.ready("Bob", "Lambach", 4);
            int pool = s.pool("Anna");
            int prey = s.pool("Bob");
            s.g.newCard(ID, 0, Zone.HAND);
            s.turn("Anna", Phase.MASTER).run("Anna: Less", "Anna: Mister Schwartz", "Anna: Lambach");
            assertEquals(List.of(4, 4, pool, prey), List.of(s.c(v).counters, s.c(w).counters, s.pool("Anna"), s.pool("Bob")), e + "\n" + s.g.log);
        }
    }

    @Test
    void numbersStayInReach() {
        Scenario s = play(master(ID, "Blood Tithe", "effect { gain_pool(you, 999 * 999 * 999 * 999) gain_pool(you, 999 * 999) gain_pool(you, 999 * 999) }"))
                .run("Anna: Blood Tithe");
        assertEquals(Prims.MOST, s.pool("Anna"));
    }

    @Test
    void drawingWithoutEndStopsAtTheEmptyLibrary() {
        Scenario s = play(master(ID, "Blood Tithe", "effect { draw(you, 999 * 999) }")).run("Anna: Blood Tithe");
        assertTrue(s.g.player(0).zone(Zone.LIBRARY).isEmpty());
        assertTrue(s.g.workDone() < 200_000, "" + s.g.workDone());
    }

    // ---- too much work (ENGINE-CONV-043) ------------------------------------------------------------------------------------

    /**
     * Plays it, and expects its game to end soon with the card named; its answers lead to the same place again. "Soon" is the time this thread
     * computes, two games within 2 s each: how long it waits for a busy machine says nothing about the game.
     */
    private static void stops(Ir.CardProgram p, String why) {
        assertTimeoutPreemptively(Duration.ofMinutes(1), () -> {
            ThreadMXBean threads = ManagementFactory.getThreadMXBean();
            long begun = threads.getCurrentThreadCpuTime();
            Scenario s = play(p);
            GameStopped e = assertThrows(GameStopped.class, () -> s.run("Anna: " + p.name()));
            assertEquals(ID, e.card());
            assertEquals(p.name() + " stops the game: " + why, e.getMessage());
            assertSame(e, assertThrows(GameStopped.class, s.g::next), "it stays stopped");
            assertSame(e, assertThrows(GameStopped.class, s.g.copy()::next));
            Game again = play(p).g;
            GameStopped other = assertThrows(GameStopped.class, () -> {
                again.next();
                for (String a : s.g.answers()) {
                    again.answer(a);
                    again.next();
                }
            });
            assertEquals(e.getMessage(), other.getMessage());
            assertEquals(s.g.log(), again.log());
            assertEquals(s.g.workDone(), again.workDone());
            long took = (threads.getCurrentThreadCpuTime() - begun) / 1_000_000;
            assertTrue(took < 4_000, took + " ms");
        });
    }

    @Test
    void loopsInLoopsStop() {
        String each = "for each a: card in library(you) { for each b: card in library(you) { for each c: card in library(you) { %s } } }";
        stops(master(ID, "Blood Tithe", "effect { " + each.formatted("if you.pool" + " + you.pool".repeat(90) + " < 0 { gain_pool(you, 1) }") + " }"), "it takes too much work");
        stops(master(ID, "Blood Tithe", "effect { " + each.formatted("gain_pool(you, 1)") + " }"), "the log is too long");
    }

    @Test
    void triggersThatFeedEachOtherStop() {
        stops(permanent("on card_locks() { unlock(self) lock(self) }\non state_check() if not self.locked { lock(self) }"), "it takes too much work");
        stops(permanent("on pool_gained() { for each m: methuselah { gain_pool(m, 1) } }\non state_check() if you.pool <= 30 { gain_pool(you, 1) }"),
                "the log is too long");
    }

    @Test
    void aCardIsNotPutOnItself() {
        Scenario s = play(permanent("on state_check() { put_on(self, self) }")).run("Anna: Odd Card");
        assertEquals("a card can't be put on itself", s.g.skipped().getFirst().why());
    }

    @Test
    void whatIsReadWhileAQuestionIsOpenDoesNotCount() {
        Scenario s = play(master(ID, "Blood Tithe", "effect { gain_pool(you, 1) }"));
        s.g.next();
        long done = s.g.workDone();
        assertTrue(done > 0);
        for (int i = 0; i < 50; i++) {
            Statics.all(s.g);
            s.g.view(0);
        }
        assertEquals(done, s.g.workDone());
        Game copy = s.g.copy();
        assertEquals(done, copy.workDone());
        copy.answer(copy.next().options().getLast().id());
        copy.next();
        assertTrue(copy.workDone() > done);
        assertEquals(done, s.g.workDone(), "a copy counts for itself");
    }

    // ---- deck lists and the search ------------------------------------------------------------------------------------

    /** Two custom cards of one name are told apart by their number, which the text of a deck always has; it has to be that card's. */
    @Test
    void aDeckListTellsCustomCardsByTheirNumber() {
        CardRegistry r = with(master(ID, "Blood Tithe", "effect { gain_pool(you, 1) }"), master(ID + 1, "Blood Tithe", "effect { gain_pool(you, 2) }"),
                vampire(ID + 2, "disciplines: [aus] [DOM]", "static { bleed(self, +1) }"));
        int govern = r.byName("Govern the Unaligned").id();
        Deck deck = new Deck("Odd", List.of(ID + 2, ID + 2, ID + 9), List.of(ID, ID + 1, ID + 1, govern, ID + 8));
        String text = DeckList.write(deck, "me", "", r, id -> id == ID + 9 ? "Lost Vampire" : null);
        assertTrue(text.contains("2x Odd Vampire (custom 1000002)") && text.contains("1x Lost Vampire (custom 1000009)"), text);
        assertTrue(text.contains("2x Blood Tithe (custom 1000001)") && text.contains("1x Custom card (custom 1000008)"), text);

        DeckList back = DeckList.read("x", text.lines().toList(), r);
        assertEquals(List.of(ID + 2, ID + 2), back.deck().crypt());
        assertEquals(List.of(ID, ID + 1, ID + 1, govern).stream().sorted().toList(), back.deck().library().stream().sorted().toList());
        assertEquals(List.of("Lost Vampire (custom 1000009)", "Custom card (custom 1000008)"), back.lines().stream().filter(DeckList.Line::unknown)
                .map(DeckList.Line::written).toList());

        DeckList typed = DeckList.read("x", List.of("Crypt (0)", "Library (3)", "1x Blood Tithe", "1x Another Name (custom 1000000)", "1x Blood Tithe (custom 1000007)"), r);
        assertTrue(typed.lines().stream().allMatch(DeckList.Line::unknown), typed.toString());
        assertEquals(List.of(ID, ID + 1), typed.lines().getFirst().near().stream().sorted().toList());
        assertEquals(List.of(ID, ID + 1), typed.lines().getLast().near().stream().filter(CardRegistry::custom).sorted().toList());
        assertTrue(DeckList.read("x", text.lines().toList(), Scenario.REGISTRY).lines().stream().filter(l -> l.written().contains("custom"))
                .allMatch(DeckList.Line::unknown), "whoever may not use the cards has unknown lines");
        assertEquals("Not legal in tournaments: 5 custom cards.", DeckRules.note(deck));
        assertEquals(null, DeckRules.note(new Deck("Fine", List.of(), List.of(govern))));
    }

    @Test
    void theSearchFindsCustomCardsFirst() {
        CardSearch official = new CardSearch(Scenario.REGISTRY);
        assertSame(official, CardSearch.over(official, Scenario.REGISTRY));
        CardSearch search = CardSearch.over(official, with(master(ID, "Blood Tithe", "effect { gain_pool(you, 1) }")));
        CardSearch.Query q = new CardSearch.Query();
        q.name = "blood";
        List<Integer> found = search.find(q).stream().map(Ir.CardProgram::id).toList();
        assertEquals(ID, found.getFirst());
        assertEquals(official.find(q).stream().map(Ir.CardProgram::id).toList(), found.subList(1, found.size()));
        q.custom = false;
        assertEquals(found.subList(1, found.size()), search.find(q).stream().map(Ir.CardProgram::id).toList());
        q.custom = true;
        assertEquals(List.of(ID), search.find(q).stream().map(Ir.CardProgram::id).toList());
        q.sets = java.util.Set.of("Jyhad");
        assertEquals(List.of(), search.find(q));
        assertEquals(official.clans(), search.clans());
    }
}
