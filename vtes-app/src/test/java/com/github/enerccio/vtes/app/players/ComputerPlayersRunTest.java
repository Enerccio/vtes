package com.github.enerccio.vtes.app.players;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.play.GameRunner;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.bots.llm.Chat;
import com.github.enerccio.vtes.bots.llm.ClaudeCli;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.PlayerTools;
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.PlayerState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Games of a computer player with Claude against rule bots, by hand. They use the login's allowance; as soon as the model can't be asked any more, no further
 * game begins. {@code -Dplayer.decks=v5-tremere,v5-toreador,...}: the first one is the player's, and the seed says who sits where.
 * {@code -Dplayer.turns=60} cuts the games. The decks' lessons and strategies are not worked out.
 * <ul>
 * <li>{@code -Dplayer.learn=301,302,303}: a game for each seed, one after the other, the player writing its memory after each;
 * {@code -Dplayer.memory=<file>} is what it begins with.</li>
 * <li>{@code -Dplayer.compare=401,402}: a game twice for each seed, at the same time, with the memory of that file and with none; nothing is learned.</li>
 * </ul>
 * {@code -Dplayer.out=<folder>} gets of every game its log with the player's reasons, the chat, and a line in {@code games.txt}: how it went and what it used up.
 */
class ComputerPlayersRunTest {

    private static final String MANNER = "Patient: builds first, blocks when it pays, and keeps every deal.";

    @TempDir
    static Path data;
    static Path out;

    @BeforeAll
    static void folder() throws IOException {
        out = Files.createDirectories(Path.of(System.getProperty("player.out", "target/computer-players")).toAbsolutePath());
    }

    /** Claude as the app asks it, with what it used up and the answers it was refused counted. */
    private static final class Counted implements Models {
        final List<LlmClient> clients = new ArrayList<>();
        final List<String> refused = Collections.synchronizedList(new ArrayList<>());
        LlmClient.Usage summaries = LlmClient.Usage.NONE;
        LlmClient.Usage memory = LlmClient.Usage.NONE;

        @Override
        public LlmClient client(Seat seat, String system, Toolbox tools) {
            LlmClient c = CLAUDE.client(seat, system, new Toolbox() {
                @Override
                public List<PlayerTools.Tool> tools() {
                    return tools.tools();
                }

                @Override
                public String call(String name, JsonNode in) {
                    int before = ((PlayerTools) tools).refused();
                    String said = tools.call(name, in);
                    if (((PlayerTools) tools).refused() > before) {
                        refused.add(in + " -> " + said.lines().findFirst().orElse(""));
                    }
                    return said;
                }

                @Override
                public boolean answered() {
                    return tools.answered();
                }

                @Override
                public boolean takeFresh() {
                    return tools.takeFresh();
                }
            });
            clients.add(c);
            return c;
        }

        @Override
        public LlmClient strategist(Seat seat, String system, Toolbox tools) {
            throw new LlmClient.LlmException("no strategies here", false, null);
        }

        @Override
        public LlmClient assistant(Seat seat, boolean review, String system, Toolbox tools) {
            throw new UnsupportedOperationException();
        }

        @Override
        public synchronized String write(Seat seat, boolean careful, String system, String message) {
            if (!careful) {
                return ClaudeCli.write(ClaudeCli.Config.SONNET, system, message, u -> summaries = summaries.plus(u));
            }
            if (!system.contains("You keep a memory")) {
                throw new LlmClient.LlmException("no lessons here", false, null);
            }
            return ClaudeCli.write(ClaudeCli.Config.STUDY, system, message, u -> memory = memory.plus(u));
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "player.learn", matches = "[\\d,]+")
    void learn() throws Exception {
        try (AppContext context = new AppContext(data)) {
            User u = new User();
            u.setLogin("anna");
            u.setAdmin(true);
            context.as(context.bean(UserService.class).create(u, "a-Test-password-1"));
            PlayerService players = context.bean(PlayerService.class);
            String id = players.create(new PlayerService.Sheet("Zoe", Bot.CLAUDE, null, MANNER, false)).getUuid();
            String before = memory();
            if (!before.isEmpty()) {
                players.write(id, players.memory(id).memory().last(), before);
            }
            for (long seed : seeds("player.learn")) {
                boolean on = play(context, "learn-" + seed, seed, players.seat(id), context.bean(Learning.class));
                Files.writeString(out.resolve("memory-" + seed + ".md"), players.memory(id).memory().text());
                if (!on) {
                    break;
                }
            }
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "player.compare", matches = "[\\d,]+")
    void compare() throws Exception {
        String memory = memory();
        try (AppContext context = new AppContext(data); ExecutorService two = Executors.newFixedThreadPool(2)) {
            for (long seed : seeds("player.compare")) {
                Future<Boolean> with = two.submit(() -> play(context, "with-" + seed, seed, new Seated("zoe", "Zoe", MANNER, null, null, 0, memory), null));
                Future<Boolean> without = two.submit(() -> play(context, "without-" + seed, seed, new Seated("zoe", "Zoe", MANNER, null, null, 0, ""), null));
                if (!(with.get() & without.get())) {
                    break;
                }
            }
        }
    }

    private static String memory() throws IOException {
        String file = System.getProperty("player.memory", "");
        return file.isBlank() ? "" : Files.readString(Path.of(file)).strip();
    }

    private static List<Long> seeds(String property) {
        return Arrays.stream(System.getProperty(property).split(",")).map(Long::valueOf).toList();
    }

    /** Plays a game and writes it down; false when the model can't be asked any more. */
    private static boolean play(AppContext context, String label, long seed, Seated player, Learning learning) throws Exception {
        CardLibrary library = context.bean(CardLibrary.class);
        List<String> names = new ArrayList<>(List.of(System.getProperty("player.decks", "v5-tremere,v5-toreador,v5-ventrue,v5-malkavian,v5-nosferatu").split(",")));
        String own = names.removeFirst();
        Collections.shuffle(names, new Random(seed));
        int at = (int) (seed % (names.size() + 1));
        names.add(at, own);
        List<Deck> decks = names.stream().map(n -> library.decks().stream().filter(d -> d.name().equals(n)).findFirst().orElseThrow().deck()).toList();
        List<Bot> bots = new ArrayList<>(Collections.nCopies(decks.size(), Bot.RULES));
        bots.set(at, Bot.CLAUDE);
        List<Seated> seated = new ArrayList<>(Collections.nCopies(decks.size(), null));
        seated.set(at, player);
        Counted model = new Counted();
        long begun = System.nanoTime();
        LiveGame live = LiveGame.prepare(library, GameCards.official(library.registry()), decks, bots, -1, seed, Map.of(Bot.CLAUDE, model), false, seated, null);
        live.game().turnLimit(Integer.getInteger("player.turns", 60));
        AtomicReference<Learning.Outcome> learned = new AtomicReference<>();
        String failure;
        try (GameRunner r = new GameRunner(live, library, () -> { })) {
            if (learning != null) {
                r.learning(learning, label, label, (p, o) -> learned.set(o));
            }
            r.start();
            // without the model the rules would play on: such a game shows nothing
            while (r.failure() == null && live.frame().warning() == null && !(live.frame().result() != null && live.over() && (learning == null || learned.get() != null))) {
                Thread.sleep(200);
            }
            failure = r.failure() != null ? r.failure() : live.frame().warning();
        }
        StringBuilder b = new StringBuilder("==== ").append(label).append(": ").append(live.frame().result()).append(", turn ").append(live.frame().turn())
                .append(", ").append((System.nanoTime() - begun) / 1_000_000_000).append(" s")
                .append(learned.get() == null ? "" : ", " + learned.get()).append(failure == null ? "" : ", BROKEN OFF: " + failure).append('\n');
        for (PlayerState p : live.game().players()) {
            b.append(p.seat() == at ? "* " : "  ").append(p.name()).append(": ").append(p.ousted() ? "ousted" : "pool " + p.pool()).append(", VP ").append(p.vp()).append('\n');
        }
        List<Chat.Entry> chat = live.chat();
        b.append("questions ").append(chat.stream().filter(e -> e.kind() == Chat.Kind.QUESTION).count())
                .append(", failures ").append(chat.stream().filter(e -> e.kind() == Chat.Kind.FAILURE).count())
                .append(", refused ").append(model.refused).append('\n');
        model.clients.forEach(c -> b.append("questions used ").append(c.usage()).append('\n'));
        b.append("summaries used ").append(model.summaries).append("\nmemory used ").append(model.memory).append("\n\n");
        synchronized (ComputerPlayersRunTest.class) {
            Files.writeString(out.resolve("games.txt"), b, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        Files.write(out.resolve(label + ".log"), live.log());
        Chat.write(out.resolve(label + ".chat.gz"), chat);
        return failure == null;
    }
}
