package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.llm.ClaudeCli;
import com.github.enerccio.vtes.bots.llm.DeckNotes;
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
import java.util.Map;

/**
 * Games with seats played by a model through {@code claude -p}, run by hand: they take minutes and use the login's
 * allowance.
 * <pre>
 * mvn test -pl vtes-bots -am -Dtest=LlmGameTest -Dsurefire.failIfNoSpecifiedTests=false -Dllm=llm,rules,rules,rules,rules
 * </pre>
 * {@code llm} names who plays each seat ({@code llm}, {@code llm:<model id>} for a seat with a model of its own, or any bot of {@link TournamentTest#bot}); {@code llm.decks} the
 * decks, separated by commas (the first of {@link TournamentTest#DECKS} by default); {@code llm.seed} (1), {@code llm.rounds}
 * (12), {@code llm.model} (sonnet), {@code llm.effort} (low), {@code llm.traitor} the seats that may break their promises
 * ({@code all}, or their numbers from 1: {@code 1,3}; none). {@code llm.betray=<turn>}
 * stages one betrayal, to see what the others make of it: from that turn on, the first seat that could bleed its prey against its
 * promise does, and the game ends three rounds later. Every decision and the log go to {@code llm.out}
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
        boolean story = Boolean.getBoolean("llm.story");
        String traitors = System.getProperty("llm.traitor", "");
        ClaudeCli.Config[] configs = Arrays.stream(who).map(x -> new ClaudeCli.Config("claude",
                x.startsWith("llm:") ? x.substring(4) : System.getProperty("llm.model", ClaudeCli.Config.SONNET.model()),
                System.getProperty("llm.effort", "low"), Duration.ofMinutes(4), Duration.ofSeconds(story ? 0 : 45))).toArray(ClaudeCli.Config[]::new);
        Path out = Path.of(System.getProperty("llm.out", "target/llm-game.txt"));
        Game g = Game.start(BotGamesTest.REGISTRY, decks, seed);
        g.turnLimit(Integer.getInteger("llm.rounds", 12) * who.length);
        g.bargains(true).pleas(true);
        DeckPlan.Library plans = TournamentTest.plans();
        Agent[] agents = new Agent[who.length];
        List<LlmAgent> models = new ArrayList<>();
        DeckNotes notes = System.getProperty("llm.notes") == null ? null : new DeckNotes(Path.of(System.getProperty("llm.notes")));
        java.util.Map<String, List<String>> said = new java.util.HashMap<>();
        List<com.github.enerccio.vtes.bots.llm.Chat.Entry> chat = java.util.Collections.synchronizedList(new ArrayList<>());
        Map<String, com.github.enerccio.vtes.bots.llm.LlmClient.Usage> written = new java.util.concurrent.ConcurrentHashMap<>();
        long begun = System.nanoTime();
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out), true)) {
            for (int i = 0; i < who.length; i++) {
                if (who[i].equals("llm") || who[i].startsWith("llm:")) {
                    ClaudeCli.Config config = configs[i];
                    String name = decks.get(i).name();
                    LlmAgent a = new LlmAgent((story ? LlmAgent.Config.STORY : LlmAgent.Config.DEFAULT)
                            .traitor(traitors.equals("all") || List.of(traitors.split(",")).contains(Integer.toString(i + 1))), (system, tools) -> new ClaudeCli(config, system, tools),
                            d -> notes == null ? plan(d) : notes.text(d, LlmGameTest::plan), new RuleBot(seed * 31 + i, RuleBot.Params.DEFAULT, plans))
                            .recorder(e -> chat.add(e.at(g.answers().size())))
                            .summaries((system, message) -> {
                                String text = ClaudeCli.write(config, system, message, u -> count(written, "summaries " + config.model(), u));
                                w.println("    [" + name + "] SUMMARY " + text.replace("\n", " / "));
                                return text;
                            })
                            .listener(d -> {
                                if (!d.reason().isEmpty()) {
                                    said.computeIfAbsent(name, x -> new ArrayList<>()).add("turn " + d.turn() + ": " + d.option() + ": " + d.reason());
                                }
                                w.println("    [" + name + "] " + d.kind() + " -> " + d.option() + " (" + d.by()
                                    + (d.reason().isEmpty() ? "" : ": " + d.reason()) + ")");
                            });
                    agents[i] = a;
                    models.add(a);
                } else {
                    agents[i] = TournamentTest.bot(who[i]).make().apply(seed * 31 + i);
                }
            }
            int[] logged = {0};
            int[] betray = {Integer.getInteger("llm.betray", -1)};
            g.play(s -> (PlayerView v, Question q) -> {
                List<String> log = g.log();
                log.subList(logged[0], log.size()).forEach(w::println);
                logged[0] = log.size();
                String staged = betray[0] < 0 || v.turnNumber() < betray[0] ? null : betrayal(v, q);
                if (staged != null) { // the seat remembers it as its own decision
                    betray[0] = -1;
                    String reason = "BETRAYAL: their pool is worth more to me now than their trust; I bleed them although I promised not to.";
                    w.println("    [" + g.seatName(s) + "] STAGED " + q.kind() + " -> " + q.option(staged).label());
                    if (agents[s] instanceof LlmAgent a) {
                        a.skip(v, q, staged, reason, turn -> null);
                    }
                    g.turnLimit(Math.min(Integer.getInteger("llm.rounds", 12) * who.length, v.turnNumber() + 3 * who.length));
                    return staged;
                }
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
            com.github.enerccio.vtes.bots.llm.Chat.write(out.resolveSibling(out.getFileName() + ".chat.gz"), chat);
            System.out.println(b);
            if (notes != null) { // what the game taught each model, for its next games with the deck
                try (var pool = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
                    for (int i = 0; i < who.length; i++) {
                        if (agents[i] instanceof LlmAgent a) {
                            Deck deck = decks.get(i);
                            ClaudeCli.Config config = configs[i];
                            pool.submit(() -> {
                                String game = DeckNotes.game(deck.name(), b.substring(0, b.indexOf("Stats")), a.notes(),
                                        said.getOrDefault(deck.name(), List.of()), g.log());
                                System.out.println("== " + deck.name() + "\n" + notes.learn(BotGamesTest.REGISTRY, deck, game,
                                        (system, message) -> ClaudeCli.write(config, system, message, u -> count(written, "lessons " + config.model(), u))));
                                return null;
                            });
                        }
                    }
                }
            }
            System.out.println("WRITTEN " + written);
        } finally {
            models.forEach(LlmAgent::close);
        }
    }

    /**
     * Has the model work out strategies for decks ({@code -Dllm.study=v5-tremere,...}) and keep them in the folder {@code llm.notes},
     * from nothing ({@code -Dllm.fresh=true}) or from the one there is and the lessons. {@code -Dllm.wish} is told to it,
     * and {@code -Dllm.blind=true} keeps the bots' plan and the author's comments from it.
     */
    @Test
    @EnabledIfSystemProperty(named = "llm.study", matches = ".+")
    void study() throws Exception {
        DeckNotes notes = new DeckNotes(Path.of(System.getProperty("llm.notes")));
        ClaudeCli.Config s = ClaudeCli.Config.STRATEGY;
        ClaudeCli.Config config = new ClaudeCli.Config(s.command(), System.getProperty("llm.model", s.model()),
                System.getProperty("llm.effort", s.effort()), s.timeout(), s.hold());
        boolean fresh = Boolean.getBoolean("llm.fresh");
        List<Deck> decks = TournamentTest.decks(Arrays.stream(System.getProperty("llm.study").split(",")).map(f -> f + ".txt").toList());
        try (var pool = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            for (var done : pool.invokeAll(decks.stream().map(d -> (java.util.concurrent.Callable<String>) () -> {
                List<String> steps = new java.util.concurrent.CopyOnWriteArrayList<>();
                var given = new com.github.enerccio.vtes.bots.llm.DeckStudy.Given(Boolean.getBoolean("llm.blind") ? null : plan(d.name()), fresh ? null : notes.plan(d.name()),
                        fresh ? null : notes.lessons(d.name()), System.getProperty("llm.wish",
                                Boolean.getBoolean("llm.blind") ? null : DeckNotes.comments(Files.readAllLines(Path.of(
                                        System.getProperty("vtes.root", "..")).resolve("data/decks").resolve(d.name())))));
                var r = notes.study(BotGamesTest.REGISTRY, d, given, (system, tools) -> new ClaudeCli(config, system, tools), steps::add);
                return "== " + d.name() + "\n" + String.join("\n", steps.stream().map(x -> "  > " + x).toList()) + "\n" + r.strategy()
                        + "\n" + r.calls() + " " + r.usage();
            }).toList())) {
                System.out.println(done.get());
            }
        }
    }

    /** A bleed of the prey that breaks the seat's promise not to, or null. */
    private static String betrayal(PlayerView v, Question q) {
        if (!q.kind().equals("minion.action") || !v.promised(v.seat(), com.github.enerccio.vtes.engine.Bargains.NO_BLEED, v.prey(v.seat()))) {
            return null;
        }
        return q.options().stream().filter(o -> o.id().startsWith("bleed:") && o.label().contains(v.name(v.prey(v.seat()))))
                .map(Question.Option::id).findFirst().orElse(null);
    }

    private static void count(Map<String, com.github.enerccio.vtes.bots.llm.LlmClient.Usage> written, String what,
                              com.github.enerccio.vtes.bots.llm.LlmClient.Usage u) {
        written.merge(what, u, com.github.enerccio.vtes.bots.llm.LlmClient.Usage::plus);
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
