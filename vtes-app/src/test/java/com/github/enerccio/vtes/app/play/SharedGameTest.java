package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.app.play.SharedGame.Skip;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.play.SharedGame.View;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.bots.RuleBot;
import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The times of a table with several people: what waits for whom, and what can be read from it. */
class SharedGameTest {

    private static final CardLibrary LIBRARY = LiveGameTest.LIBRARY;
    private static final Times TIMES = new Times(4000, 60_000, 300_000);

    /** A table of four, the people at 0 and 2 unless said otherwise. */
    private static final class Table implements SharedGame.Keeper {
        final TestStage stage = new TestStage();
        final LiveGame live;
        final SharedGame game;
        final Map<Integer, List<View>> told = new HashMap<>();
        int kept;
        int over;
        int answers = -1;

        Table(long seed, Times times, List<Bot> bots, List<Deck> decks) {
            Map<Integer, String> people = new TreeMap<>();
            for (int i = 0; i < bots.size(); i++) {
                if (bots.get(i) == null) {
                    people.put(i, "p" + i);
                    told.put(i, new ArrayList<>());
                }
            }
            live = LiveGame.prepare(LIBRARY, GameCards.official(LIBRARY.registry()), decks, bots, people, seed, Map.of(), false, List.of());
            SharedGame[] g = new SharedGame[1];
            g[0] = game = new SharedGame(live, times, Map.of(), stage, this, s -> {
                assertEquals(live.answers().size(), answers, "kept before it is told");
                told.get(s).add(g[0].view(s));
            });
        }

        @Override
        public void keep(LiveGame g) {
            kept++;
            answers = g.answers().size();
        }

        @Override
        public void over(LiveGame g) {
            over++;
        }

        View v(int seat) {
            return game.view(seat);
        }

        Prompt prompt(int seat) {
            return v(seat).frame().prompt();
        }

        void answer(int seat, String id) {
            game.answer(seat, prompt(seat).seq(), id);
        }

        void pass(int seat) {
            answer(seat, prompt(seat).passId());
        }

        /** What the game asks all know of, answered as a rule bot would; windows are left alone. */
        boolean open(int seat, RuleBot bot) {
            Prompt p = prompt(seat);
            if (p == null || p.mode() == Prompt.Mode.WINDOW || live.asked() != seat || v(seat).resting()) {
                return false;
            }
            String id = bot.choose(live.game().view(seat), live.game().next());
            boolean there = id.equals(p.passId()) || p.choices().stream().anyMatch(c -> c.id().equals(id));
            answer(seat, there ? id : p.passId() != null ? p.passId() : p.choices().getFirst().id());
            return true;
        }
    }

    private static List<Deck> decks(int game) {
        List<Deck> all = LIBRARY.decks().stream().filter(d -> d.playable()).map(d -> d.deck()).toList();
        Random rnd = new Random(game);
        List<Deck> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            out.add(all.get(rnd.nextInt(all.size())));
        }
        return out;
    }

    private static Table table(int game, Times times) {
        return new Table(game, times, Arrays.asList(null, Bot.RULES, null, Bot.RULES), decks(game));
    }

    /**
     * What a person sees, and how long they wait for it, is the same whether the other has a card to play or not: every rest that nobody shortens or lengthens takes as long as any other, and in it
     * nobody is told anything of anybody.
     */
    @Test
    void theWaitTellsNothing() {
        int with = 0, without = 0, lone = 0, rests = 0, turns = 0;
        long time = 0;
        for (int n = 0; n < 8; n++) {
            Table t = table(n, TIMES);
            RuleBot[] bots = {new RuleBot(1), null, new RuleBot(3), null};
            t.game.start();
            long began = 0;
            boolean offered = false;
            while (t.over == 0) {
                for (int seat : List.of(0, 2)) {
                    View v = t.v(seat);
                    if (v.resting()) {
                        assertNull(v.frame().waiting());
                        assertNull(v.thinking());
                        assertFalse(v.held());
                        assertEquals(t.v(2 - seat).ends(), v.ends());
                    }
                }
                if (t.open(0, bots[0]) || t.open(2, bots[2])) {
                    continue;
                }
                View v = t.v(0);
                if (v.resting()) {
                    began = t.stage.now();
                    Prompt his = t.prompt(2);
                    offered = his != null && his.mode() == Prompt.Mode.WINDOW;
                }
                long end = v.ends();
                if (!v.resting()) {
                    assertTrue(t.stage.next(), "something is waited for");
                } else {
                    assertEquals(4000, end - began);
                    int told = t.told.get(0).size() + t.told.get(2).size();
                    t.stage.pass(end - 1 - t.stage.now());
                    assertEquals(told, t.told.get(0).size() + t.told.get(2).size(), "nothing happens before");
                    t.stage.pass(1);
                    if (offered) {
                        with++;
                    } else {
                        without++;
                    }
                }
            }
            lone += t.game.lone;
            rests += t.game.rests;
            turns += t.live.game().turnNumber();
            time += t.stage.now();
        }
        System.out.println("rests " + rests + " in " + turns + " turns, " + time / turns + " ms a turn; the other could play in " + with + " and not in " + without + "; unforeseen " + lone);
        assertTrue(with > 50 && without > 50, with + " " + without);
        assertTrue(lone * 200 < rests, lone + " of " + rests + " rests began because of a card in a hand");
    }

    /** Plays on until that is so for a page; false when the game ends before. The people decide as rule bots would, and leave their windows alone. */
    private static boolean until(Table t, java.util.function.BooleanSupplier so) {
        RuleBot[] bots = {new RuleBot(1), null, new RuleBot(3), null};
        while (t.over == 0) {
            if (so.getAsBoolean()) {
                return true;
            }
            if (!t.open(0, bots[0]) && !t.open(2, bots[2])) {
                assertTrue(t.stage.next());
            }
        }
        return false;
    }

    private static boolean window(Table t, int seat) {
        Prompt p = t.prompt(seat);
        return t.v(seat).resting() && p != null && p.mode() == Prompt.Mode.WINDOW;
    }

    /** Go on from all people ends the rest, but never before its shortest time; from one alone it changes nothing for the other. Wait has it go on until its person is done. */
    @Test
    void goingOnAndWaiting() {
        int early = 0, held = 0;
        for (int n = 0; n < 6; n++) {
            Table t = table(20 + n, TIMES);
            t.game.start();
            while (until(t, () -> t.v(0).resting() && t.v(0).ends() - t.stage.now() == 4000)) {
                long began = t.stage.now();
                View other = t.v(2);
                t.game.goOn(0);
                assertEquals(other, t.v(2), "nobody is told");
                assertTrue(t.v(0).ready());
                assertNull(t.prompt(0) != null && t.prompt(0).mode() == Prompt.Mode.WINDOW ? "a window" : null);
                if (early < 40) {
                    t.game.goOn(2);
                    assertTrue(t.v(0).resting() && t.stage.now() == began, "not at once");
                    t.stage.pass(SharedGame.SHORTEST - 1);
                    assertTrue(t.v(0).resting());
                    t.stage.pass(1);
                    assertTrue(!t.v(0).resting() || t.v(0).ends() > began + 4000, "it went on");
                    early++;
                } else {
                    t.game.hold(2);
                    assertFalse(t.v(0).held(), "nothing to be seen of it before the time is up");
                    t.stage.pass(30_000);
                    assertTrue(t.v(0).resting() && t.v(0).held() && t.v(2).waiting() && !t.v(0).waiting());
                    assertEquals(-1, t.v(0).ends() > t.stage.now() ? 0 : -1);
                    t.game.goOn(2);
                    assertTrue(!t.v(0).resting() || t.v(0).ends() > began + 30_000);
                    if (++held > 10) {
                        break;
                    }
                }
            }
        }
        assertTrue(early == 40 && held > 5, early + " " + held);
    }

    /** Several people choose in the same rest, and each may change their mind before the game comes to them. */
    @Test
    void allChooseAtOnce() {
        int both = 0, taken = 0;
        for (int n = 0; n < 30 && both < 3; n++) {
            Table t = table(40 + n, TIMES);
            t.game.start();
            while (until(t, () -> window(t, 0) || window(t, 2))) {
                for (int seat : List.of(0, 2)) {
                    if (window(t, seat) && !t.prompt(seat).choices().isEmpty()) {
                        int seq = t.prompt(seat).seq();
                        String id = t.prompt(seat).choices().getFirst().id();
                        both += seat == 2 && t.v(0).chosen() != null ? 1 : 0;
                        t.game.answer(2 - seat, seq + 1000, id);
                        t.game.answer(1, seq, id);
                        t.game.answer(seat, seq, "nonsense");
                        assertNotNull(t.prompt(seat));
                        t.game.answer(seat, seq, id);
                        if (t.v(seat).chosen() != null) {
                            assertNull(t.prompt(seat));
                            assertNull(t.v(2 - seat).chosen() != null && t.v(2 - seat).chosen().equals(t.v(seat).chosen()) && !window(t, 2 - seat) ? "told" : null);
                            t.game.takeBack(seat, seq);
                            assertEquals(seq, t.prompt(seat).seq());
                            t.game.answer(seat, seq, id);
                        }
                        taken++;
                    }
                }
                t.stage.pass(1);
                if (window(t, 0) || window(t, 2)) {
                    t.stage.next();
                }
            }
        }
        assertTrue(both > 0 && taken > 50, both + " " + taken);
    }

    /** The time for a decision and then the reserve; when both are used up they pass, and who is away is not waited for so long again. */
    @Test
    void theClock() {
        Table t = table(3, new Times(2000, 20_000, 30_000));
        t.game.start();
        RuleBot bot = new RuleBot(5);
        while (!(t.live.asked() == 0 && !t.v(0).resting())) {
            if (!t.open(2, bot)) {
                assertTrue(t.stage.next());
            }
        }
        assertEquals(0, t.game.waited());
        View v = t.v(0);
        assertEquals(t.stage.now() + 20_000, v.ends());
        assertEquals(t.stage.now() + 50_000, v.reserve());
        assertEquals(v.ends(), t.v(2).ends());
        assertNull(t.v(2).frame().prompt() != null && t.v(2).frame().prompt().mode() != Prompt.Mode.WINDOW && t.live.asked() == 2 ? "asked" : null);
        // the clock stands while nobody is there, and while it is paused
        t.stage.pass(5000);
        t.game.present(false);
        assertFalse(t.stage.next(), "nothing goes on");
        t.stage.pass(1_000_000);
        t.game.present(true);
        assertEquals(t.stage.now() + 15_000, t.v(0).ends());
        t.game.pause(true);
        assertTrue(t.v(2).paused());
        assertEquals(-1, t.v(0).ends());
        t.stage.pass(1_000_000);
        t.game.pause(false);
        assertEquals(t.stage.now() + 15_000, t.v(0).ends());
        int answers = t.live.answers().size();
        t.stage.pass(25_000);
        assertEquals(answers, t.live.answers().size());
        t.pass(0);
        assertTrue(t.live.answers().size() > answers);
        assertEquals(20_000, t.game.reserves().get(0), "ten seconds of the reserve");
        assertEquals(30_000, t.game.reserves().get(2));
        // then they are away: the reserve is used up, and the game goes on without them
        List<Long> waits = new ArrayList<>();
        while (waits.size() < 6 && t.over == 0) {
            if (t.open(2, bot)) {
                continue;
            }
            if (!t.v(0).resting() && t.live.asked() == 0) {
                long began = t.stage.now();
                int then = t.live.answers().size();
                while (t.live.answers().size() == then) {
                    assertTrue(t.stage.next());
                }
                waits.add(t.stage.now() - began);
            } else {
                assertTrue(t.stage.next());
            }
        }
        assertEquals(List.of(40_000L, 20_000L, 8_000L, 8_000L, 8_000L, 8_000L), waits);
        assertEquals(0, t.game.reserves().get(0));
    }

    /** What somebody does not want to be asked about is known to nobody else. */
    @Test
    void askedNoMore() {
        Table t = null;
        for (int n = 60; t == null || !window(t, 0); n++) {
            Table x = table(n, TIMES);
            x.game.start();
            until(x, () -> window(x, 0) && x.live.game().action() != null && !x.prompt(0).choices().getFirst().cards().isEmpty());
            t = x;
        }
        Table x = t;
        View other = t.v(2);
        int card = t.live.game().card(t.prompt(0).choices().getFirst().cards().getFirst()).cardId();
        t.game.mute(0, card, true);
        assertEquals(java.util.Set.of(card), t.v(0).muted());
        assertTrue(t.prompt(0) == null || t.prompt(0).choices().stream().noneMatch(c -> !c.cards().isEmpty() && x.live.game().card(c.cards().getFirst()).cardId() == card));
        t.game.mute(0, card, false);
        assertTrue(window(t, 0));
        t.game.skip(0, Skip.ACTION);
        assertNull(t.prompt(0));
        assertEquals(Skip.ACTION, t.v(0).skip());
        assertEquals(other, t.v(2));
        int action = t.live.game().action().id();
        while (t.over == 0 && t.live.game().action() != null && t.live.game().action().id() == action) {
            assertTrue(t.prompt(0) == null || t.prompt(0).passId() == null || t.prompt(0).mode() == Prompt.Mode.TURN, "asked in the action after all: " + t.prompt(0));
            if (!t.open(0, new RuleBot(1)) && !t.open(2, new RuleBot(3))) {
                assertTrue(t.stage.next());
            }
        }
        assertEquals(Skip.NOTHING, t.v(0).skip());
    }

    /** One leaves and a bot plays on; with the last one it ends. */
    @Test
    void leaving() {
        Table t = table(3, TIMES);
        t.game.start();
        t.stage.pass(20_000);
        boolean[] last = new boolean[1];
        t.game.leave(2, Bot.RULES, () -> last[0] = true);
        assertEquals(List.of(0), t.live.people());
        assertFalse(last[0]);
        until(t, () -> t.live.game().turnNumber() > 6);
        t.game.leave(0, Bot.RULES, () -> t.game.end("nobody is left"));
        assertEquals(1, t.over);
        assertEquals("nobody is left", t.live.result());
    }

    /** Whole games at a shared table with people who play at random: nothing hidden is on any of the pages at any moment. More by hand: {@code -Dtable.games=200}. */
    @Test
    void nothingHiddenOnAnyPage() {
        java.util.Set<String> found = new java.util.TreeSet<>();
        int looked = 0, looks = 0, over = 0;
        for (int n = 0; n < Integer.getInteger("table.games", 8); n++) {
            Random rnd = new Random(n);
            List<Deck> decks = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                Deck d = SeveralPeopleTest.generated(rnd);
                decks.add(new Deck("Zz" + i, d.crypt(), d.library()));
            }
            Table t = new Table(n, TIMES, Arrays.asList(null, n % 2 == 0 ? null : Bot.RULES, null, Bot.RULES), decks);
            SeveralPeopleTest.Watch w = new SeveralPeopleTest.Watch(t.live);
            w.together = true;
            t.game.start();
            for (int step = 0; step < 4000 && t.over == 0; step++) {
                boolean did = false;
                for (int seat : t.live.people()) {
                    Prompt p = t.prompt(seat);
                    if (p != null && rnd.nextInt(4) > 0) {
                        t.answer(seat, p.passId() != null && (p.choices().isEmpty() || rnd.nextInt(3) == 0) ? p.passId() : p.choices().get(rnd.nextInt(p.choices().size())).id());
                        w.look();
                        did = true;
                    }
                }
                if (!did) {
                    assertTrue(t.stage.next() || t.over > 0);
                    w.look();
                }
            }
            looked += w.looked;
            looks += w.looks;
            over += t.over;
            found.addAll(w.found);
        }
        assertEquals("", String.join("\n", found));
        assertTrue(looked > 5000 && looks > 0 && over > 2, looked + " " + looks + " " + over);
    }
}
