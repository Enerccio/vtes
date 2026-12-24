package com.github.enerccio.vtes.app.players;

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
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Short games of a computer player with Claude against rule bots, by hand: what it wrote after each, and what the games used up. It uses the login's
 * allowance. {@code -Dplayer.games=2 -Dplayer.turns=9 -Dplayer.out=<file>}; {@code -Dplayer.decks=v5-toreador,v5-tremere,v5-ventrue}, the first one is the player's. The
 * games are cut at the turn; the deck's lessons and strategy are not worked out.
 */
@EnabledIfSystemProperty(named = "player.games", matches = "\\d+")
class ComputerPlayersRunTest {

    @TempDir
    static Path data;

    /** Claude as the app asks it, with what it used up counted. */
    private static final class Counted implements Models {
        final List<LlmClient> clients = new ArrayList<>();
        LlmClient.Usage summaries = LlmClient.Usage.NONE;
        LlmClient.Usage memory = LlmClient.Usage.NONE;

        @Override
        public LlmClient client(Seat seat, String system, Toolbox tools) {
            LlmClient c = CLAUDE.client(seat, system, tools);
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
    void play() throws Exception {
        List<String> out = new ArrayList<>();
        try (AppContext context = new AppContext(data)) {
            User u = new User();
            u.setLogin("anna");
            u.setAdmin(true);
            context.as(context.bean(UserService.class).create(u, "a-Test-password-1"));
            PlayerService players = context.bean(PlayerService.class);
            CardLibrary library = context.bean(CardLibrary.class);
            String id = players.create(new PlayerService.Sheet("Zoe", Bot.CLAUDE, null, "Patient: builds first, blocks when it pays, and keeps every deal.", false)).getUuid();
            List<Deck> decks = Arrays.stream(System.getProperty("player.decks", "v5-toreador,v5-tremere,v5-ventrue").split(","))
                    .map(n -> library.decks().stream().filter(d -> d.name().equals(n)).findFirst().orElseThrow().deck()).toList();
            List<Bot> bots = new ArrayList<>(java.util.Collections.nCopies(decks.size(), Bot.RULES));
            bots.set(0, Bot.CLAUDE);
            for (int n = 1; n <= Integer.getInteger("player.games"); n++) {
                Counted model = new Counted();
                List<Seated> seated = new ArrayList<>(java.util.Collections.nCopies(decks.size(), null));
                seated.set(0, players.seat(id));
                LiveGame live = LiveGame.prepare(library, GameCards.official(library.registry()), decks, bots, -1, 100 + n, Map.of(Bot.CLAUDE, model), false, seated, null);
                live.game().turnLimit(Integer.getInteger("player.turns", 9));
                List<Learning.Outcome> done = java.util.Collections.synchronizedList(new ArrayList<>());
                try (GameRunner r = new GameRunner(live, library, () -> { }).learning(context.bean(Learning.class), "game-" + n, "game " + n, (p, o) -> done.add(o))) {
                    r.start();
                    while (done.isEmpty() && r.failure() == null) {
                        Thread.sleep(200);
                    }
                    out.add("==== GAME " + n + ": " + live.frame().result() + ", turn " + live.frame().turn() + ", " + done + " " + r.failure());
                }
                live.chat().stream().filter(e -> e.kind() == Chat.Kind.SYSTEM).forEach(e -> out.add("PROMPT ENDS " + e.sent().substring(e.sent().indexOf("WHO YOU ARE"))));
                live.chat().stream().filter(e -> e.kind() == Chat.Kind.QUESTION || e.kind() == Chat.Kind.FAILURE)
                        .forEach(e -> out.add("turn " + e.turn() + " " + e.question() + " -> " + e.reply() + " // " + e.reason()));
                model.clients.forEach(c -> out.add("USED BY QUESTIONS " + c.usage()));
                out.add("USED BY SUMMARIES " + model.summaries);
                out.add("USED BY THE MEMORY " + model.memory);
                out.add("---- MEMORY\n" + players.memory(id).memory().text());
            }
        }
        Files.write(Path.of(System.getProperty("player.out", "target/computer-players.txt")), out);
    }
}
