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
import com.github.enerccio.vtes.engine.DeckGenerator;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Several people in one game: what each is sent, who may answer, one who leaves, and the saves. */
class SeveralPeopleTest {

    private static final CardLibrary LIBRARY = LiveGameTest.LIBRARY;

    /** Looks at everything the people of a game are sent for the cards hidden from them. */
    static final class Watch {
        final LiveGame live;
        final Map<Integer, Set<String>> seen = new HashMap<>();
        final Map<Integer, Set<String>> mine = new HashMap<>();
        final Map<Integer, Integer> lines = new HashMap<>();
        final Set<String> found = new TreeSet<>();
        int looked;
        int looks;
        /** All people may have a question before them at the same time ({@link SharedGame}). */
        boolean together;

        Watch(LiveGame live) {
            this.live = live;
        }

        void look() {
            Game g = live.game();
            for (int seat : live.people()) {
                PlayerView v = g.view(seat);
                Set<String> known = seen.computeIfAbsent(seat, x -> new HashSet<>());
                Set<String> others = new HashSet<>(), own = new HashSet<>();
                for (int iid = 0; iid < v.cards(); iid++) {
                    if (v.sees(iid)) {
                        known.add(g.name(iid));
                    }
                }
                Set<Integer> faces = new HashSet<>();
                g.looks(0).stream().filter(k -> k.seat() == seat).forEach(k -> faces.addAll(k.cards()));
                for (var p : g.players()) {
                    if (v.openHand(p.seat())) {
                        p.cards(com.github.enerccio.vtes.engine.Zone.HAND).forEach(iid -> faces.add(g.card(iid).cardId()));
                    }
                }
                faces.forEach(c -> known.add(g.registry().get(c).name()));
                for (int iid = 0; iid < v.cards(); iid++) {
                    if (!known.contains(g.name(iid))) {
                        (g.card(iid).owner() == seat ? own : others).add(g.name(iid));
                    }
                }
                others.removeAll(own);
                List.of("Red List", "Mark").forEach(word -> { // cards, and words of the rules
                    others.remove(word);
                    own.remove(word);
                });
                mine.put(seat, own);
                if (live.asked() < 0 && !live.over() && !together) {
                    continue; // the frames are those of the last question
                }
                LiveGame.Frame f = live.frame(seat);
                looked++;
                f.looks().forEach(k -> k.cards().forEach(c -> check(known.contains(c.name()), seat, "look", k.toString())));
                f.sights().forEach(k -> k.cards().forEach(c -> check(known.contains(c.name()), seat, "sight", k.toString())));
                looks += f.looks().size();
                for (int iid : f.table().iids()) {
                    check(v.sees(iid) || v.openHand(g.card(iid).owner()), seat, "table", "card " + g.name(iid) + " of " + g.card(iid).owner() + " to " + seat + " " + g.card(iid).zone() + " host " + (g.card(iid).host() < 0 ? "" : g.name(g.card(iid).host())));
                }
                if (f.table().stack() != null) {
                    f.table().stack().entries().forEach(e -> check(e.card().back() || v.sees(e.card().iid()), seat, "stack", e.toString()));
                    f.table().stack().aims().forEach(a -> check(a.iid() < 0 || v.sees(a.iid()), seat, "aim", a.toString()));
                }
                for (TableSnapshot.Seat s : f.table().seats()) {
                    check(s.seat() == seat || java.util.stream.Stream.concat(v.openHand(s.seat()) ? java.util.stream.Stream.of() : s.hand().stream(), s.uncontrolled().stream()).allMatch(TableSnapshot.Card::back), seat, "table", "hand of " + s.seat());
                }
                all(own, seat, "action", f.table().action());
                all(others, seat, "table", f.table().toJson());
                for (String line : f.log().subList(lines.getOrDefault(seat, 0), f.log().size())) {
                    var open = Pattern.compile(" reveals | follow the |'s library: ").matcher(line);
                    if (open.find()) {
                        String shown = line.substring(open.end()); // to everybody, though the card may be out of sight again; drawn face up (Agaitas); a Path, which is also a card
                        others.removeIf(n -> shown.startsWith(n) && known.add(n));
                        own.removeIf(n -> shown.startsWith(n) && known.add(n));
                        continue;
                    }
                    all(others, seat, "log", line);
                    all(own, seat, "own in log", line);
                }
                lines.put(seat, f.log().size());
                all(others, seat, "notice", f.notice());
                all(others, seat, "warning", f.warning());
                all(others, seat, "result", f.result());
                check(f.prompt() == null || together || live.asked() == seat, seat, "prompt", "of another seat");
                if (f.prompt() != null) {
                    all(others, seat, "prompt", f.prompt().toJson());
                    for (Prompt.Choice c : f.prompt().choices()) {
                        if (c.later() || live.asked() != seat) {
                            all(own, seat, "later", c.label());
                        }
                        for (String p : c.id().split(":")) {
                            if (!c.id().matches("(int|bid|hidden|redmark|redlist):.*") && !c.label().contains("(X = ") && p.matches("\\d+") && Integer.parseInt(p) > 12 && Integer.parseInt(p) < v.cards() && !v.sees(Integer.parseInt(p))) {
                                check(g.card(Integer.parseInt(p)).owner() == seat && c.label().contains(g.name(Integer.parseInt(p))), seat, "id", c.id().replaceAll("\\d+", "n") + " \"" + c.label() + "\" of " + f.prompt().text() + " " + g.card(Integer.parseInt(p)).zone() + " of " + g.card(Integer.parseInt(p)).owner() + " to " + seat);
                            }
                        }
                    }
                }
            }
        }

        private void all(Set<String> names, int seat, String where, String text) {
            if (text != null && names.stream().anyMatch(text::contains)) {
                for (String k : java.util.stream.Stream.concat(seen.get(seat).stream(), names == mine.get(seat) ? java.util.stream.Stream.of() : mine.get(seat).stream()).sorted(java.util.Comparator.comparing(String::length).reversed()).toList()) { // "Misdirection" is in "Telepathic Misdirection"
                    text = text.replace(k, "#");
                }
                for (String n : names) {
                    if (text.contains(n) && Pattern.compile("(?<![\\w'])" + Pattern.quote(n) + "(?![\\w'])").matcher(text).find()) {
                        found.add(where + ": " + n + " in " + (where.equals("table") || where.equals("prompt") ? "..." + text.substring(Math.max(0, text.indexOf(n) - 80), Math.min(text.length(), text.indexOf(n) + 80)) : text));
                    }
                }
            }
        }

        private void check(boolean ok, int seat, String where, String what) {
            if (!ok) {
                found.add(where + ": " + what);
            }
        }
    }

    static void answer(LiveGame live, Random rnd) {
        int seat = live.asked();
        Prompt p = live.frame(seat).prompt();
        String id = p.passId() != null && (p.choices().isEmpty() || rnd.nextInt(3) == 0) ? p.passId() : p.choices().get(rnd.nextInt(p.choices().size())).id();
        live.accept(seat, p.seq(), id);
    }

    /** A deck of cards of all sets that fit each other. */
    static Deck generated(Random rnd) {
        Map<Integer, Double> crypt = new LinkedHashMap<>(), library = new LinkedHashMap<>();
        for (var c : LIBRARY.registry().cards()) {
            (c.traits().crypt() ? crypt : library).put(c.id(), 1.0);
        }
        return new DeckGenerator(LIBRARY.registry()).generate(new DeckGenerator.Pool(crypt, library), DeckGenerator.Mode.COHERENT, rnd.nextLong());
    }

    /** A game of these seats, played to its end or for so many decisions, everything that is sent looked through. */
    private static Watch played(long seed, List<Deck> decks, List<Bot> bots, int decisions) {
        Map<Integer, String> people = new TreeMap<>();
        for (int i = 0; i < bots.size(); i++) {
            if (bots.get(i) == null) {
                people.put(i, "person " + i);
            }
        }
        Random rnd = new Random(seed);
        LiveGame live = LiveGame.prepare(LIBRARY, GameCards.official(LIBRARY.registry()), decks, bots, people, seed, Map.of(), false, List.of());
        Watch w = new Watch(live);
        for (int n = 0; n < decisions && !live.over(); n++) {
            if (live.asked() >= 0) {
                answer(live, rnd);
            } else {
                live.step(() -> true);
            }
            w.look();
        }
        return w;
    }

    /**
     * Whole games of two and three people at random, with decks from every set: no frame, log line, notice or option has the name or the number of a card that its seat can't see.
     * More of them by hand: {@code -Dpeople.games=300}.
     */
    @Test
    void nobodyIsSentWhatIsHiddenFromThem() {
        List<Deck> all = LIBRARY.decks().stream().filter(d -> d.playable()).map(d -> d.deck()).toList();
        Set<String> found = new TreeSet<>();
        int looked = 0, over = 0, ownLines = 0, looks = 0;
        for (int game = 0; game < Integer.getInteger("people.games", 12); game++) {
            Random rnd = new Random(game);
            List<Deck> decks = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                Deck d = game % 4 == 0 ? all.get(rnd.nextInt(all.size())) : generated(rnd);
                decks.add(new Deck("Zz" + i, d.crypt(), d.library())); // a deck's name may have that of a card
            }
            Watch w = played(game, decks, java.util.Arrays.asList(null, game % 2 == 0 ? null : Bot.RULES, game % 4 == 1 && game < 12 ? Bot.SEARCH : Bot.RULES, null), 6000);
            looked += w.looked;
            looks += w.looks;
            over += w.live.over() ? 1 : 0;
            ownLines += w.live.log().equals(w.live.frame(0).log()) ? 0 : 1;
            found.addAll(w.found);
        }
        assertEquals("", String.join("\n", found));
        assertTrue(looked > 5000 && over > 3, looked + " frames, " + over + " games to their end");
        assertTrue(looks > 0, "somebody looked at hidden cards");
        assertTrue(ownLines > 0, "some lines are not the same for everybody");
    }

    /** The only person at a table is shown what they look at too, and reads it in the log. */
    @Test
    void onePersonIsShownTheCards() {
        for (int game = 0; game < 200; game++) {
            Random rnd = new Random(game);
            List<Deck> decks = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                Deck d = generated(rnd);
                decks.add(new Deck("Zz" + i, d.crypt(), d.library()));
            }
            Watch w = played(game, decks, java.util.Arrays.asList(null, Bot.RULES, Bot.RULES, Bot.RULES), 3000);
            assertEquals(Set.of(), w.found);
            LiveGame.Look hand = w.live.frame(0).looks().stream().filter(l -> l.where().endsWith("'s hand") && !l.cards().isEmpty()).findFirst().orElse(null);
            if (hand != null) {
                String line = "Zz0 looks at " + hand.where() + ": " + String.join(", ", hand.cards().stream().map(LiveGame.Shown::name).toList());
                assertTrue(w.live.frame(0).log().stream().anyMatch(l -> l.contains(" looks at " + hand.where() + ": ") && l.endsWith(line.substring(line.indexOf(": ")))), line + " in " + w.live.frame(0).log());
                return;
            }
        }
        throw new AssertionError("nobody looked at a hand");
    }

    private static final List<Deck> TABLE = List.of(LiveGameTest.deck("v5-toreador"), LiveGameTest.deck("v5-tremere"), LiveGameTest.deck("Arika Turbo"), LiveGameTest.deck("v5-ventrue"));

    private static LiveGame game(List<Bot> bots, Map<Integer, String> people, long seed) {
        return LiveGame.prepare(LIBRARY, GameCards.official(LIBRARY.registry()), TABLE, bots, people, seed, Map.of(), false, List.of()).playOn();
    }

    private static LiveGame two(long seed) {
        return game(java.util.Arrays.asList(null, Bot.RULES, null, Bot.LOOKAHEAD), Map.of(0, "anna", 2, "ben"), seed);
    }

    /** Plays on until somebody is asked at such a moment; false when the game ends before. */
    private static boolean until(LiveGame live, Random rnd, java.util.function.Predicate<Game> moment) {
        while (live.asked() >= 0 && !moment.test(live.game())) {
            answer(live, rnd);
            live.playOn();
        }
        return live.asked() >= 0;
    }

    private static List<String> options(LiveGame live) {
        return live.prompt() == null ? List.of() : live.prompt().choices().stream().map(Prompt.Choice::id).toList();
    }

    /** Only the seat that is asked can answer, and only the question it was asked. */
    @Test
    void anAnswerIsForItsSeatAndQuestion() {
        LiveGame live = two(3);
        Random rnd = new Random(3);
        Set<Integer> asked = new HashSet<>();
        for (int n = 0; n < 200 && live.asked() >= 0; n++) {
            int seat = live.asked(), other = seat == 0 ? 2 : 0;
            asked.add(seat);
            Prompt p = live.frame(seat).prompt();
            assertNotNull(p);
            assertNull(live.frame(other).prompt());
            assertNull(live.frame(seat).waiting());
            assertNotNull(live.frame(other).waiting());
            String id = p.passId() != null ? p.passId() : p.choices().getFirst().id();
            List<String> before = live.answers();
            assertFalse(live.accept(other, p.seq(), id), "not theirs");
            assertFalse(live.accept(1, p.seq(), id), "a bot's seat");
            assertFalse(live.accept(seat, p.seq() - 1, id), "an older question");
            assertFalse(live.accept(seat, p.seq(), "nonsense"));
            assertEquals(before, live.answers());
            assertSame(p, live.frame(seat).prompt());
            answer(live, rnd);
            int now = live.answers().size();
            assertFalse(live.accept(seat, p.seq(), id), "given twice");
            assertEquals(now, live.answers().size());
            live.playOn();
        }
        assertEquals(Set.of(0, 2), asked);
        assertThrows(IllegalStateException.class, live::human);
        assertThrows(IllegalStateException.class, live::frame);
        assertThrows(IllegalArgumentException.class, () -> live.frame(1));
    }

    /** Whom the game waits for is told in their own phases, for what has to be decided, a block or a strike; never when they are asked because of a card they hold. */
    @Test
    void nobodyIsToldWhoCouldPlayACard() {
        Map<Prompt.Mode, Set<Boolean>> told = new java.util.EnumMap<>(Prompt.Mode.class);
        LiveGame live = two(8);
        Random rnd = new Random(8);
        for (int n = 0; n < 2000; n++) {
            if (live.asked() < 0) {
                live = two(100 + n);
            }
            int seat = live.asked();
            int waiting = live.frame(seat == 0 ? 2 : 0).waiting().seat();
            assertTrue(waiting == -1 || waiting == seat);
            told.computeIfAbsent(live.prompt().mode(), x -> new HashSet<>()).add(waiting == seat);
            answer(live, rnd);
            live.playOn();
        }
        assertEquals(Set.of(false), told.get(Prompt.Mode.WINDOW));
        assertEquals(Set.of(true), told.get(Prompt.Mode.TURN));
        assertEquals(Set.of(true), told.get(Prompt.Mode.MANDATORY));
        assertTrue(told.get(Prompt.Mode.DECISION).contains(true));
    }

    /** The time a window waits is each seat's own. */
    @Test
    void everySeatHasItsOwnWait() {
        LiveGame live = two(8);
        live.graceMs(0, 0);
        live.graceMs(2, 9000);
        live.graceMs(1, 1); // nobody sits there
        Random rnd = new Random(8);
        Map<Integer, Set<Integer>> waits = new HashMap<>();
        for (int n = 0; n < 400 && live.asked() >= 0; n++) {
            if (live.prompt().mode() == Prompt.Mode.WINDOW) {
                waits.computeIfAbsent(live.asked(), x -> new HashSet<>()).add(live.prompt().graceMs());
            }
            answer(live, rnd);
            live.playOn();
        }
        assertEquals(Map.of(0, Set.of(0), 2, Set.of(9000)), waits);
    }

    /** The game goes on when one is ousted, who watches it from their seat, and ends when all are; then it can be replayed, and not before. */
    @Test
    void theOustedOneWatches() throws Exception {
        boolean one = false, all = false;
        for (long seed = 1; seed < 40 && !(one && all); seed++) {
            LiveGame live = game(java.util.Arrays.asList(null, Bot.RULES, null, Bot.RULES), Map.of(0, "anna", 2, "ben"), seed);
            int out = -1;
            SavedGame running = live.toSave("r", "t", LIBRARY.registry().version());
            assertTrue(running.withheld());
            assertThrows(IllegalStateException.class, () -> new ReplayService(LIBRARY).replay(running));
            while (live.asked() >= 0) { // they only pass, and are ousted
                Prompt p = live.prompt();
                live.answer(live.asked(), p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
                if (out < 0 && live.asked() >= 0 && (live.frame(0).out() || live.frame(2).out())) {
                    out = live.frame(0).out() ? 0 : 2;
                    one = true;
                    int seat = out;
                    assertEquals(2 - out, live.asked());
                    assertNull(live.frame(out).result());
                    assertFalse(live.frame(out).over());
                    assertFalse(live.leave(out, Bot.RULES), "nothing to play for them");
                    assertFalse(live.leave(2 - out, Bot.RULES), "nobody else would be left");
                    assertTrue(live.frame(out).table().seats().stream().filter(s -> s.seat() != seat).allMatch(s -> s.hand().stream().allMatch(TableSnapshot.Card::back)));
                }
            }
            assertTrue(live.over());
            SavedGame save = live.toSave("x", "t", LIBRARY.registry().version());
            assertFalse(save.withheld());
            Replay replay = new ReplayService(LIBRARY).replay(save);
            assertEquals(live.log(), replay.log());
            assertEquals(live.result(), replay.result());
            if (live.out()) {
                all = true;
                assertTrue(live.result().startsWith("The last person was ousted on turn "), live.result());
            }
        }
        assertTrue(one && all);
    }

    /**
     * A person leaves in the middle of an action, and in that of a combat: a bot plays on from there, the table is told, and the game saved later is carried on the same way, the bot
     * remembering the same.
     */
    @Test
    void aBotTakesTheSeatOfOneWhoLeaves(@TempDir Path dir) throws Exception {
        SavedGames saves = new SavedGames(dir.toString(), null);
        List<java.util.function.Predicate<Game>> moments = List.of(g -> g.action() != null && g.combat() == null, g -> g.combat() != null);
        for (int m = 0; m < moments.size(); m++) {
            Bot bot = m == 0 ? Bot.RULES : Bot.LOOKAHEAD;
            Random rnd = new Random(m);
            LiveGame live;
            long seed = 12;
            do {
                live = game(java.util.Arrays.asList(null, null, Bot.RULES, null), Map.of(0, "anna", 1, "ben", 3, "cleo"), seed++);
            } while (!until(live, rnd, moments.get(m)));
            LiveGame played = live;
            int seat = live.asked(), at = live.answers().size();
            Prompt gone = live.prompt();
            assertThrows(IllegalArgumentException.class, () -> played.leave(seat, Bot.CLAUDE));
            assertTrue(live.leave(seat, bot));
            assertEquals(-1, live.asked());
            assertFalse(live.people().contains(seat));
            assertFalse(live.leave(seat, bot), "once");
            assertFalse(live.accept(seat, gone.seq(), gone.passId()), "it is the bot's now");
            assertTrue(live.frame(seat == 0 ? 1 : 0).log().getLast().contains("the person has left the game, the " + bot.label().toLowerCase()));
            live.playOn();
            assertNotEquals(seat, live.asked());
            until(live, rnd, g -> played.answers().size() > at + 150);

            String id = "left" + m;
            saves.save(live.toSave(id, "t", LIBRARY.registry().version()));
            SavedGame save = saves.list().stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
            assertEquals(List.of(0, 1, 3), save.humans());
            assertEquals(List.of(new SavedGame.Left(seat, at, bot)), save.left());
            assertEquals(live.people(), save.people());
            assertEquals("a person, then " + bot.label(), save.who(seat));
            LiveGame again = LiveGame.resume(LIBRARY, save);
            assertEquals(live.log(), again.log());
            assertEquals(live.people(), again.people());
            Random a = new Random(5), b = new Random(5);
            for (int n = 0; n < 250 && live.asked() >= 0; n++) {
                assertEquals(live.asked(), again.asked());
                assertEquals(options(live), options(again));
                answer(live, a);
                live.playOn();
                answer(again, b);
                again.playOn();
                assertEquals(live.log(), again.log(), "after " + n + " answers past the save");
            }
            for (int i : live.people()) {
                assertEquals(live.frame(i).log(), again.frame(i).log());
                assertEquals(live.frame(i).table(), again.frame(i).table());
            }
        }
    }

    /** One who leaves right before the save, not being asked, has left in the game carried on too; another's question stays as it is. */
    @Test
    void leavingLeavesTheQuestionOfAnother() {
        LiveGame live = two(5);
        until(live, new Random(5), g -> g.turnNumber() > 3);
        int seat = live.asked();
        Prompt p = live.prompt();
        assertTrue(live.leave(2 - seat, Bot.RULES));
        assertFalse(live.step(() -> true));
        assertSame(p, live.frame(seat).prompt());
        LiveGame again = LiveGame.resume(LIBRARY, live.toSave("x", "t", LIBRARY.registry().version()));
        assertEquals(live.log(), again.log());
        assertEquals(List.of(seat), again.people());
        assertEquals(options(live), options(again));
    }

    /** Everything the people do goes through the runner, one after the other, whatever thread it comes from. */
    @Test
    void peopleAnswerFromTheirPages() throws Exception {
        LiveGame live = LiveGame.prepare(LIBRARY, GameCards.official(LIBRARY.registry()), TABLE, java.util.Arrays.asList(null, Bot.RULES, null, null), new TreeMap<>(Map.of(0, "a", 2, "b", 3, "c")), 9,
                Map.of(), false, List.of());
        try (GameRunner r = new GameRunner(live, LIBRARY, () -> { })) {
            r.start();
            List<Thread> pages = new ArrayList<>();
            java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
            for (int seat : List.of(0, 2, 3)) {
                pages.add(Thread.startVirtualThread(() -> {
                    Random rnd = new Random(seat);
                    int last = -1;
                    while (!done.get()) {
                        LiveGame.Frame f = live.frame(seat);
                        Prompt p = f.prompt();
                        if (p != null && p.seq() != last) {
                            last = p.seq();
                            String id = p.passId() != null && rnd.nextBoolean() || p.choices().isEmpty() ? p.passId() : p.choices().get(rnd.nextInt(p.choices().size())).id();
                            r.answer(seat, p.seq(), id);
                            r.answer(seat, p.seq(), id); // a double click
                            if (seat == 3 && f.turn() > 6) {
                                r.leave(3, Bot.RULES);
                            }
                        } else {
                            Thread.onSpinWait();
                        }
                    }
                }));
            }
            long end = System.nanoTime() + 60_000_000_000L;
            while (System.nanoTime() < end && !live.frame(0).over() && r.failure() == null && (live.frame(0).turn() < 14 || live.people().size() > 2)) {
                Thread.sleep(20);
            }
            done.set(true);
            for (Thread t : pages) {
                t.join();
            }
            assertNull(r.failure());
        }
        assertEquals(List.of(0, 2), live.people());
        SavedGame save = live.toSave("x", "t", LIBRARY.registry().version());
        assertEquals(1, save.left().size());
        assertEquals(save.answers(), LiveGame.resume(LIBRARY, save).answers().subList(0, save.answers().size())); // of the save: a step may still have ended after the runner was closed
    }

    /** Saves written before there could be several people: read as they were meant, and written again to the letter. */
    @Test
    void olderSavesAreAsTheyWere(@TempDir Path dir) throws Exception {
        Map<String, List<Integer>> people = Map.of("one", List.of(1), "ancient", List.of(0), "watched", List.of(), "traitor", List.of(0), "timed", List.of(1));
        SavedGames saves = new SavedGames(dir.toString(), null);
        for (String id : people.keySet()) {
            Files.copy(Path.of(getClass().getResource("/saves/" + id + ".vtes-game").toURI()), dir.resolve(id + ".vtes-game"));
        }
        assertEquals(people.size(), saves.list().size());
        for (SavedGame g : saves.list()) {
            assertEquals(people.get(g.id()), g.humans());
            assertEquals(List.of(), g.left());
            assertFalse(g.withheld());
            Path file = dir.resolve(g.id() + ".vtes-game");
            String text = Files.readString(file);
            Files.delete(file);
            saves.save(g);
            assertEquals(text, Files.readString(file));
        }
    }
}
