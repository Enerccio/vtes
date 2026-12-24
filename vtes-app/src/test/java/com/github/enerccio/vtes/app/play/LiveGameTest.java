package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.replay.Replay;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.replay.TableSnapshot;
import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The game with a person at the table, played here by a random one: prompts, options on cards, saving, replaying. */
class LiveGameTest {

    static final CardLibrary LIBRARY = new CardLibrary(null);

    static Deck deck(String name) {
        return LIBRARY.decks().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow().deck();
    }

    /** A person who picks a random option about half the time, else declines (or takes the first if they can't). */
    private static LiveGame play(long seed, int maxPrompts, Map<Prompt.Mode, Integer> modes, int[] laterUsed) {
        List<Deck> decks = List.of(deck("v5-toreador"), deck("v5-tremere"), deck("Arika Turbo"));
        LiveGame live = LiveGame.start(LIBRARY, decks, java.util.Arrays.asList(null, Bot.RULES, Bot.RULES), 0, seed);
        Random rnd = new Random(seed);
        for (int n = 0; n < maxPrompts && live.prompt() != null; n++) {
            Prompt p = live.prompt();
            modes.merge(p.mode(), 1, Integer::sum);
            var shown = live.table().iids();
            for (Prompt.Choice c : p.choices()) {
                assertTrue(shown.containsAll(c.cards()), "an option is about a card that is not on the table: " + c);
                assertEquals(c.cards().stream().sorted().toList(), c.texts().keySet().stream().sorted().toList());
            }
            Prompt.Choice pick = null;
            if (!p.choices().isEmpty() && (p.passId() == null || rnd.nextInt(3) > 0)) {
                pick = p.choices().get(rnd.nextInt(p.choices().size()));
            }
            if (pick != null && pick.later()) {
                laterUsed[0]++;
            }
            live.answer(p.seq(), pick != null ? pick.id() : p.passId());
        }
        return live;
    }

    @Test
    void aPersonPlaysAndTheOthersAreHidden() {
        Map<Prompt.Mode, Integer> modes = new EnumMap<>(Prompt.Mode.class);
        int[] later = new int[1];
        LiveGame live = play(7, 600, modes, later);
        assertFalse(live.log().isEmpty());
        assertTrue(modes.getOrDefault(Prompt.Mode.TURN, 0) > 0, modes.toString());
        assertTrue(later[0] > 0, "plays of later phases were offered and used: " + later[0]);
        TableSnapshot t = live.table();
        for (TableSnapshot.Seat s : t.seats()) {
            if (s.seat() != live.human()) {
                assertTrue(s.hand().stream().allMatch(TableSnapshot.Card::back), "hand of seat " + s.seat() + " is hidden");
                assertTrue(s.uncontrolled().stream().allMatch(TableSnapshot.Card::back));
            } else {
                assertTrue(s.hand().stream().noneMatch(TableSnapshot.Card::back));
            }
        }
    }

    @Test
    void optionsAreWrittenOnTheirCards() {
        assertEquals("Hunt", LiveGame.text("Anna hunts", "Anna"));
        assertEquals("Bleed Bob", LiveGame.text("Anna bleeds Bob", "Anna"));
        assertEquals("Leave torpor", LiveGame.text("Anna leaves torpor", "Anna"));
        assertEquals("Move 1 pool to Anna", LiveGame.text("move 1 pool to Anna", "Anna"));
        assertEquals("Play Govern with Anna", LiveGame.text("play Govern with Anna", "Govern"));
    }

    @Test
    void aSavedGameReplaysToTheSameLog(@TempDir Path dir) throws IOException {
        LiveGame live = play(11, 150, new EnumMap<>(Prompt.Mode.class), new int[1]);
        SavedGames saves = new SavedGames(dir.toString(), null);
        String id = saves.newId();
        saves.save(live.toSave(id, "test game", LIBRARY.registry().version()));
        List<SavedGame> list = saves.list();
        assertEquals(1, list.size());
        SavedGame loaded = list.getFirst();
        assertEquals(live.game().answers(), loaded.answers());
        assertEquals(3, loaded.decks().size());
        Replay replay = new ReplayService(LIBRARY).replay(loaded);
        assertEquals(live.log(), replay.log());
        assertEquals(live.game().answers(), replay.answers());
        assertTrue(replay.steps().size() > 10);
    }

    @Test
    void aSavedGameIsCarriedOnAsIfNeverStopped(@TempDir Path dir) throws IOException {
        List<Deck> decks = List.of(deck("v5-toreador"), deck("v5-tremere"), deck("Arika Turbo"));
        List<Bot> bots = java.util.Arrays.asList(Bot.LOOKAHEAD, null, Bot.RULES);
        LiveGame live = LiveGame.start(LIBRARY, decks, bots, 1, 23);
        Random rnd = new Random(23);
        while (live.prompt() != null && live.game().turnNumber() < 6) {
            answerRandomly(live, rnd);
        }
        SavedGames saves = new SavedGames(dir.toString(), null);
        saves.save(live.toSave(saves.newId(), "test game", LIBRARY.registry().version()));
        SavedGame loaded = saves.list().getFirst();
        assertTrue(loaded.resumable(), loaded.result() + " / turn " + live.game().turnNumber());
        assertEquals(bots, loaded.bots());

        LiveGame resumed = LiveGame.resume(LIBRARY, loaded);
        assertEquals(live.log(), resumed.log());
        assertEquals(live.game().answers(), resumed.game().answers());
        assertEquals(live.prompt().text(), resumed.prompt().text());
        assertEquals(live.prompt().choices().stream().map(Prompt.Choice::id).toList(),
                resumed.prompt().choices().stream().map(Prompt.Choice::id).toList());
        // the same answers from here on give the same game: the bots remember what they did before the save
        Random a = new Random(5), b = new Random(5);
        for (int n = 0; n < 150 && live.prompt() != null; n++) {
            answerRandomly(live, a);
            answerRandomly(resumed, b);
            assertEquals(live.log(), resumed.log(), "after " + n + " answers past the save");
        }
    }

    /** A game with draft effects keeps them: saved, carried on, replayed. A save that doesn't speak of them has none. */
    @Test
    void draftEffectsAreKept(@TempDir Path dir) throws IOException {
        List<Deck> decks = List.of(deck("v5-toreador"), deck("Arika Turbo"), deck("Clown Car"));
        List<Bot> bots = java.util.Arrays.asList(null, Bot.RULES, Bot.RULES);
        for (boolean draft : new boolean[]{true, false}) {
            LiveGame live = LiveGame.start(LIBRARY, GameCards.official(LIBRARY.registry()).withDraft(draft), decks, bots, 0, 31);
            assertEquals(draft, live.game().draftEffects());
            assertEquals(draft, !GameCards.draftTexts(live.game().registry(), decks).isEmpty());
            Random rnd = new Random(31);
            while (live.prompt() != null && live.game().turnNumber() < 7) {
                answerRandomly(live, rnd);
            }
            SavedGames saves = new SavedGames(dir.resolve("" + draft).toString(), null);
            String id = saves.newId();
            saves.save(live.toSave(id, "test game", LIBRARY.registry().version()));
            try (var files = java.nio.file.Files.walk(dir.resolve("" + draft))) {
                Path file = files.filter(f -> f.getFileName().toString().startsWith(id)).findFirst().orElseThrow();
                assertEquals(draft, java.nio.file.Files.readAllLines(file).contains("draft\ttrue"), "an older save has no such line and is read as off");
            }
            SavedGame loaded = saves.list().getFirst();
            assertEquals(draft, loaded.draft());
            assertEquals(draft, loaded.of(List.of()).with(List.of()).draft());
            LiveGame resumed = LiveGame.resume(LIBRARY, loaded);
            assertEquals(live.log(), resumed.log());
            assertEquals(draft, resumed.toSave("x", "t", "v").draft());
            assertEquals(live.log(), new ReplayService(LIBRARY).replay(loaded).log());
        }
    }

    /** A bot plays its deck to the deck's plan, and the game carried on has the same plans; a game saved before bots had any goes on without. */
    @Test
    void theBotsPlayToThePlansOfTheirDecks(@TempDir Path dir) throws IOException {
        List<Deck> decks = List.of(deck("Arika Turbo"), deck("Clown Car"), deck("v5-toreador"), deck("v5-ventrue"));
        assertNotNull(LIBRARY.botPlan(decks.getFirst()));
        assertNull(LIBRARY.botPlan(decks.getLast()));
        List<Bot> bots = java.util.Arrays.asList(Bot.RULES, Bot.LOOKAHEAD, null, Bot.RULES);
        LiveGame live = LiveGame.start(LIBRARY, decks, bots, 2, 23);
        Random rnd = new Random(23);
        while (live.prompt() != null && live.game().turnNumber() < 7) {
            answerRandomly(live, rnd);
        }
        SavedGames saves = new SavedGames(dir.toString(), null);
        SavedGame save = live.toSave(saves.newId(), "test game", LIBRARY.registry().version());
        assertEquals(java.util.Arrays.asList(true, true, false, false), save.plans().stream().map(p -> p != null).toList());
        saves.save(save);
        SavedGame loaded = saves.list().getFirst();
        assertEquals(save.plan(0).text().replace("\r", ""), loaded.plan(0).text());
        assertEquals(save.plan(1).cards().library(), loaded.plan(1).cards().library());
        LiveGame resumed = LiveGame.resume(LIBRARY, loaded);
        Random a = new Random(5), b = new Random(5);
        for (int n = 0; n < 100 && live.prompt() != null; n++) {
            answerRandomly(live, a);
            answerRandomly(resumed, b);
            assertEquals(live.log(), resumed.log(), "after " + n + " answers past the save");
        }
        List<String> replayed = new ReplayService(LIBRARY).replay(live.toSave("x", "t", LIBRARY.registry().version())).log();
        assertEquals(live.log(), replayed.subList(0, live.log().size()));

        // the same table played by bots without plans, as a save of an earlier version has it
        SavedGame old = new SavedGame("old", "t", java.time.Instant.now(), LIBRARY.registry().version(), 23, 2, decks, bots, List.of(), null, true, true, false, List.of(), java.util.Map.of());
        saves.save(old);
        assertFalse(java.nio.file.Files.readString(dir.resolve("old.vtes-game")).contains("\nplan\t"));
        LiveGame before = LiveGame.resume(LIBRARY, saves.list().stream().filter(g -> g.id().equals("old")).findFirst().orElseThrow());
        rnd = new Random(23);
        while (before.prompt() != null && before.game().turnNumber() < 7) {
            answerRandomly(before, rnd);
        }
        a = new Random(5);
        for (int n = 0; n < 100 && before.prompt() != null; n++) {
            answerRandomly(before, a);
        }
        assertTrue(before.toSave("x", "t", "v").plans().stream().allMatch(java.util.Objects::isNull));
        assertFalse(before.log().equals(resumed.log().subList(0, Math.min(before.log().size(), resumed.log().size()))), "with their plans they play otherwise");
    }

    /** A game with Claude at the table begins, or goes on, only with leave to ask it. */
    @Test
    void aSeatOfClaudeNeedsLeave() {
        List<Deck> decks = List.of(deck("v5-toreador"), deck("v5-tremere"));
        assertThrows(IllegalArgumentException.class, () -> LiveGame.prepare(LIBRARY, decks, List.of(Bot.CLAUDE, Bot.RULES), -1, 7));
        SavedGame save = new SavedGame("y", "t", java.time.Instant.now(), "v", 1, -1, decks, List.of(Bot.CLAUDE, Bot.RULES), List.of(), null, true, true, false, List.of(), java.util.Map.of());
        assertThrows(IllegalArgumentException.class, () -> LiveGame.restore(LIBRARY, save));
    }

    @Test
    void aFinishedGameIsNotCarriedOn() {
        SavedGame over = new SavedGame("y", "t", java.time.Instant.now(), "v", 1, 0, List.of(deck("v5-toreador"),
                deck("v5-tremere")), List.of(), List.of(), "Bob wins on turn 9", false, false, false, List.of(), java.util.Map.of());
        assertFalse(over.resumable());
        assertEquals(Bot.RULES, over.bot(1), "an old save names no bots: the rule bot");
    }

    private static void answerRandomly(LiveGame live, Random rnd) {
        Prompt p = live.prompt();
        Prompt.Choice pick = null;
        if (!p.choices().isEmpty() && (p.passId() == null || rnd.nextInt(3) > 0)) {
            pick = p.choices().get(rnd.nextInt(p.choices().size()));
        }
        live.answer(p.seq(), pick != null ? pick.id() : p.passId());
    }

    private static LiveGame automatic(long seed) {
        return LiveGame.prepare(LIBRARY, List.of(deck("v5-toreador"), deck("v5-tremere"), deck("Arika Turbo")),
                List.of(Bot.RULES, Bot.RULES, Bot.RULES), -1, seed);
    }

    private static void until(java.util.function.BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 1200 && !done.getAsBoolean(); i++) {
            Thread.sleep(50);
        }
        assertTrue(done.getAsBoolean(), "in time");
    }

    /** With nobody at the table the bots play the whole game in the background, the same game as in the replay. */
    @Test
    void anAutomaticGamePlaysItself() throws Exception {
        LiveGame live = automatic(4);
        java.util.concurrent.atomic.AtomicInteger frames = new java.util.concurrent.atomic.AtomicInteger();
        try (GameRunner r = new GameRunner(live, LIBRARY, frames::incrementAndGet)) {
            assertTrue(live.automatic());
            r.start();
            until(() -> live.frame().over() || r.failure() != null);
            assertEquals(null, r.failure());
        }
        LiveGame.Frame f = live.frame();
        assertEquals(null, f.prompt());
        assertTrue(f.result() != null && frames.get() > 50, f.result() + ", " + frames);
        assertTrue(f.table().seats().stream().allMatch(s -> s.hand().stream().noneMatch(TableSnapshot.Card::back)), "all cards face up");
        SavedGame save = live.toSave("x", "t", LIBRARY.registry().version());
        assertFalse(save.resumable());
        Replay again = new ReplayService(LIBRARY).replay(save);
        assertEquals(f.log(), again.log());
    }

    /** Paused, an automatic game stands still; saved there, it is carried on to the same end. */
    @Test
    void anAutomaticGameIsPausedAndCarriedOn() throws Exception {
        LiveGame live = automatic(4);
        SavedGame save;
        try (GameRunner r = new GameRunner(live, LIBRARY, () -> { })) {
            r.pace(20);
            r.start();
            until(() -> live.frame().log().size() > 30);
            r.pause(true);
            Thread.sleep(200);
            LiveGame.Frame at = live.frame();
            Thread.sleep(200);
            assertTrue(at == live.frame(), "nothing moves while it is paused");
            save = live.toSave("x", "t", LIBRARY.registry().version());
            assertTrue(save.resumable());
            r.pace(0);
            r.pause(false);
            until(() -> live.frame().over());
        }
        LiveGame resumed = LiveGame.restore(LIBRARY, save);
        try (GameRunner r = new GameRunner(resumed, LIBRARY, () -> { })) {
            r.start();
            until(() -> resumed.frame().over());
        }
        assertEquals(live.frame().log(), resumed.frame().log());
        assertEquals(live.frame().result(), resumed.frame().result());
    }

    /** A person's game played in the background asks the same questions as one played as they answer. */
    @Test
    void aPersonsGameInTheBackgroundIsTheSame() throws Exception {
        List<Deck> decks = List.of(deck("v5-toreador"), deck("v5-tremere"));
        List<Bot> bots = java.util.Arrays.asList(null, Bot.RULES);
        LiveGame here = LiveGame.start(LIBRARY, decks, bots, 0, 6);
        LiveGame there = LiveGame.prepare(LIBRARY, decks, bots, 0, 6);
        Random rnd = new Random(6);
        try (GameRunner r = new GameRunner(there, LIBRARY, () -> { })) {
            r.start();
            for (int n = 0; n < 60 && here.prompt() != null; n++) {
                int seq = here.prompt().seq();
                until(() -> there.frame().prompt() != null && there.frame().prompt().seq() == seq);
                assertEquals(here.prompt().choices().stream().map(Prompt.Choice::id).toList(),
                        there.frame().prompt().choices().stream().map(Prompt.Choice::id).toList());
                Prompt p = here.prompt();
                String id = p.passId() != null && rnd.nextBoolean() || p.choices().isEmpty() ? p.passId()
                        : p.choices().get(rnd.nextInt(p.choices().size())).id();
                here.answer(seq, id);
                r.answer(seq, id);
            }
            until(() -> there.frame().log().size() == here.log().size());
        }
        assertEquals(here.log(), there.frame().log());
    }

    /** The models' chat is kept beside the save, word for word; a save without one has none. */
    @Test
    void theChatIsKeptWithTheSave(@TempDir Path dir) throws IOException {
        SavedGames saves = new SavedGames(dir.toString(), null);
        var question = new com.github.enerccio.vtes.bots.llm.Chat.Entry(com.github.enerccio.vtes.bots.llm.Chat.Kind.QUESTION, 1, 7, 42,
                "action.block", "TABLE\n\u201eŘež\u201c", List.of(new com.github.enerccio.vtes.bots.llm.Chat.Lookup("get_card", "{}", "text")),
                "no block", "0 intercept", 2300);
        saves.saveChat("g", List.of(question));
        assertEquals(List.of(question), saves.chat("g"));
        assertEquals(List.of(), saves.chat("other"));
        assertEquals(List.of(), saves.list(), "it is no saved game of its own");
    }

    /** A game carried on, with a person's seat or without, still has the chat it was saved with, so the next save keeps it. */
    @Test
    void aGameCarriedOnKeepsItsChat() {
        LiveGame live = play(11, 40, new EnumMap<>(Prompt.Mode.class), new int[1]);
        SavedGame save = live.toSave("x", "t", LIBRARY.registry().version());
        var said = List.of(new com.github.enerccio.vtes.bots.llm.Chat.Entry(com.github.enerccio.vtes.bots.llm.Chat.Kind.SUMMARY, 1, 2, 5,
                "", "sent", List.of(), "we wait", "", 1));
        assertEquals(said, LiveGame.resume(LIBRARY, save, said).chat());
        assertEquals(said, LiveGame.restore(LIBRARY, save, said).chat());
    }
}
