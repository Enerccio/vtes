package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.llm.ClaudeCli;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Games with seats played by a model through {@code claude -p}, run by hand: they take minutes and use the login's
 * allowance.
 * <pre>
 * mvn test -pl vtes-bots -am -Dtest=LlmGameTest -Dsurefire.failIfNoSpecifiedTests=false -Dllm=llm,rules,rules,rules,rules
 * </pre>
 * {@code llm} names who plays each seat ({@code llm}, or any bot of {@link TournamentTest#bot}); {@code llm.decks} the
 * decks, separated by commas (the first of {@link TournamentTest#DECKS} by default); {@code llm.seed} (1), {@code llm.rounds}
 * (12), {@code llm.model} (sonnet), {@code llm.effort} (low). Every decision and the log go to {@code llm.out}
 * ({@code target/llm-game.txt}).
 */
class LlmGameTest {

    @Test
    @EnabledIfSystemProperty(named = "llm", matches = ".+")
    void play() throws IOException {
        String[] who = System.getProperty("llm").split(",");
        String files = System.getProperty("llm.decks", "");
        List<Deck> decks = TournamentTest.decks(files.isEmpty() ? TournamentTest.DECKS.subList(0, who.length)
                : Arrays.stream(files.split(",")).map(f -> f.endsWith(".txt") ? f : f + ".txt").toList());
        long seed = Long.getLong("llm.seed", 1);
        ClaudeCli.Config config = new ClaudeCli.Config("claude", System.getProperty("llm.model", ClaudeCli.Config.SONNET.model()),
                System.getProperty("llm.effort", "low"), Duration.ofMinutes(4), Duration.ofSeconds(45));
        Path out = Path.of(System.getProperty("llm.out", "target/llm-game.txt"));
        Game g = Game.start(BotGamesTest.REGISTRY, decks, seed);
        g.turnLimit(Integer.getInteger("llm.rounds", 12) * who.length);
        g.bargains(true);
        DeckPlan.Library plans = TournamentTest.plans();
        Agent[] agents = new Agent[who.length];
        List<LlmAgent> models = new ArrayList<>();
        long begun = System.nanoTime();
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out), true)) {
            for (int i = 0; i < who.length; i++) {
                if (who[i].equals("llm")) {
                    String name = decks.get(i).name();
                    LlmAgent a = new LlmAgent(LlmAgent.Config.DEFAULT, (system, tools) -> new ClaudeCli(config, system, tools),
                            LlmGameTest::plan, new RuleBot(seed * 31 + i, RuleBot.Params.DEFAULT, plans))
                            .listener(d -> w.println("    [" + name + "] " + d.kind() + " -> " + d.option() + " (" + d.by()
                                    + (d.reason().isEmpty() ? "" : ": " + d.reason()) + ")"));
                    agents[i] = a;
                    models.add(a);
                } else {
                    agents[i] = TournamentTest.bot(who[i]).make().apply(seed * 31 + i);
                }
            }
            int[] logged = {0};
            g.play(s -> (PlayerView v, Question q) -> {
                List<String> log = g.log();
                log.subList(logged[0], log.size()).forEach(w::println);
                logged[0] = log.size();
                return agents[s].choose(v, q);
            }, 200_000);
            g.log().subList(logged[0], g.log().size()).forEach(w::println);
            StringBuilder b = new StringBuilder("\nturn " + g.turnNumber() + (g.over() ? ", over" : ", time limit") + ", "
                    + (System.nanoTime() - begun) / 1_000_000_000 + " s\n");
            for (PlayerState p : g.players()) {
                b.append(who[p.seat()]).append(' ').append(p.name()).append(": pool ").append(p.pool()).append(", VP ").append(p.vp())
                        .append(p.ousted() ? ", ousted" : "").append('\n');
            }
            models.forEach(a -> b.append(a.stats()).append('\n'));
            w.println(b);
            System.out.println(b);
        } finally {
            models.forEach(LlmAgent::close);
        }
    }

    static String plan(String deck) {
        Path p = Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks/plans")
                .resolve(deck.replaceFirst("\\.txt$", "") + ".yaml");
        try {
            return Files.exists(p) ? Files.readString(p) : null;
        } catch (IOException e) {
            return null;
        }
    }
}
