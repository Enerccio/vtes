package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.GameStopped;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.TableSetup;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Custom cards in the bots' games (docs/custom-cards.md). By hand, more scripts written at random:
 * {@code -Dtest=CustomCardGamesTest#scriptsWrittenAtRandom -Dcustom.scripts=20000}.
 */
class CustomCardGamesTest {

    private static final int ID = 1_000_000;

    private static Ir.CardProgram card(String body) {
        CardScripts.Result r = CardScripts.compileCustom(ID, "card " + ID + " \"Blood Tithe\" {\n traits { type: [MASTER] text: \"Trifle.\" }\n tags trifle\n"
                + body + "\n}", null);
        assertTrue(r.ok(), () -> r.errors().toString());
        return r.scripts().cards().getFirst();
    }

    /** The decks with the card in place of every {@code nth} card of the side it belongs to. */
    private static List<Deck> decks(int nth, boolean crypt) {
        List<Deck> out = new ArrayList<>();
        for (Deck d : TournamentTest.decks(List.of("v5-tremere.txt", "v5-toreador.txt", "v5-ventrue.txt", "v5-nosferatu.txt"))) {
            List<Integer> c = new ArrayList<>(d.crypt());
            List<Integer> l = new ArrayList<>(d.library());
            List<Integer> side = crypt ? c : l;
            for (int i = 0; i < side.size(); i += nth) {
                side.set(i, ID);
            }
            out.add(new Deck(d.name(), c, l));
        }
        return out;
    }

    @Test
    void theFactsOfACardAreThoseOfItsScript() {
        assertTrue(CardSense.calls(card("effect { gain_pool(you, 1) }")).contains("gain_pool"));
        assertTrue(CardSense.calls(card("effect { draw(you, 1) }")).contains("draw"));
        assertNotEquals(CardSense.calls(card("effect { gain_pool(you, 1) }")), CardSense.calls(card("effect { draw(you, 1) }")));
    }

    @Test
    void botsPlayACustomCard() {
        CardRegistry r = BotGamesTest.REGISTRY.with(List.of(card("effect { gain_pool(you, 1) }")));
        Game g = Game.start(r, decks(8, false), 3);
        g.turnLimit(20);
        List<RuleBot> bots = List.of(new RuleBot(1), new RuleBot(2), new RuleBot(3), new RuleBot(4));
        assertTrue(g.play(bots::get, 20_000));
        assertTrue(g.log().stream().anyMatch(l -> l.contains("Blood Tithe")), "somebody plays it");
        assertEquals(List.of(), g.skipped());
    }

    /**
     * Each sample of the game takes all the work it may: the bot leaves that line, and soon stops looking ahead at all. Then it plays by
     * its rules, which don't know what the card does.
     */
    @Test
    void theSearchBotTakesAStoppedSampleAsWorthNothing() {
        CardRegistry r = BotGamesTest.REGISTRY.with(List.of(card(
                "effect { for each a: card in library(you) { for each b: card in library(you) { for each c: card in library(you) { if you.pool"
                        + " + you.pool".repeat(90) + " < 0 { gain_pool(you, 1) } } } } }")));
        Game g = Game.start(r, decks(3, false), 5);
        g.turnLimit(8);
        SearchBot bot = new SearchBot(1, 4);
        for (int i = 0; i < 3000; i++) {
            Question q;
            try {
                q = g.next();
            } catch (GameStopped e) {
                break; // somebody else played it
            }
            if (q == null) {
                break;
            }
            boolean searches = bot.stopped < SearchBot.STOPPED;
            String a = q.seat() == 0 ? bot.choose(g.view(0), q) : q.options().stream().filter(o -> !o.label().contains("Blood Tithe"))
                    .findFirst().orElse(q.options().getFirst()).id();
            assertTrue(q.seat() != 0 || !searches || !q.option(a).label().contains("Blood Tithe") || !q.main(), () -> "it doesn't end its own game while it looks ahead: " + q.option(a).label() + " of " + q + ", stopped " + bot.stopped);
            g.answer(a);
        }
        assertTrue(bot.stopped > 0 && bot.stopped < 100, bot.stopped + " samples stopped");
    }

    /**
     * Cards that nobody would write ({@link RandomScript}): whatever they do, each game ends, stops with a reason or goes on, soon, and
     * its answers lead to the same place again.
     */
    @Test
    void scriptsWrittenAtRandom() {
        int n = Integer.getInteger("custom.scripts", 400);
        long compiled = LongStream.range(1, n + 1).parallel().filter(seed -> {
            CardScripts.Result r = CardScripts.compileCustom(ID, RandomScript.write(ID, seed), null);
            if (!r.ok()) {
                return false;
            }
            Ir.CardProgram p = r.scripts().cards().getFirst();
            assertEquals(Optional.empty(), TableSetup.unsupported(p), "seed " + seed + ": it compiles, but can't be run");
            CardRegistry registry = BotGamesTest.REGISTRY.with(List.of(p));
            List<Deck> decks = decks(2, p.traits().crypt());
            Game g = Game.start(registry, decks, seed);
            g.turnLimit(16);
            String end = null;
            Random random = new Random(seed);
            try {
                for (int i = 0; i < 1500; i++) {
                    long begun = System.nanoTime();
                    Question q = g.next();
                    if (q == null) {
                        break;
                    }
                    g.answer(q.options().get(random.nextInt(q.options().size())).id());
                    assertTrue(System.nanoTime() - begun < 20_000_000_000L, "seed " + seed + ": too slow");
                }
                g.next();
            } catch (GameStopped e) {
                end = e.getMessage();
            } catch (RuntimeException e) {
                throw new AssertionError("seed " + seed, e);
            }
            Game again = Game.start(registry, decks, seed);
            again.turnLimit(16);
            String other = null;
            try {
                again.next();
                for (String a : g.answers()) {
                    again.answer(a);
                    again.next();
                }
            } catch (GameStopped e) {
                other = e.getMessage();
            }
            assertEquals(end, other, "seed " + seed);
            assertEquals(g.log(), again.log(), "seed " + seed);
            return true;
        }).count();
        assertTrue(compiled > n / 2, compiled + " of " + n + " compile");
    }
}
