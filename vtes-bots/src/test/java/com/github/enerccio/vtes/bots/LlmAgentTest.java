package com.github.enerccio.vtes.bots;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.bots.llm.CardRules;
import com.github.enerccio.vtes.bots.llm.ClaudeCli;
import com.github.enerccio.vtes.bots.llm.DeckCount;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.McpToolServer;
import com.github.enerccio.vtes.bots.llm.PlayerTools;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The LLM seat without a model: its tools, its deck counting, and the agent with a client that plays a script. */
class LlmAgentTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static Game game(int seats, long seed) {
        return Game.start(BotGamesTest.REGISTRY, TournamentTest.decks(TournamentTest.DECKS).subList(0, seats), seed);
    }

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s.replace('\'', '"'));
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException(s, e);
        }
    }

    /** A model that does what the test says with the tools it was given. */
    private static final class Scripted implements LlmClient {
        final PlayerTools tools;
        final Consumer<Scripted> play;
        String message;
        int asked;
        int resets;

        Scripted(PlayerTools tools, Consumer<Scripted> play) {
            this.tools = tools;
            this.play = play;
        }

        @Override
        public void ask(String message) {
            this.message = message;
            asked++;
            play.accept(this);
        }

        void answer(String id, String more) {
            tools.call("answer", json("{'option_id':'" + id + "','reason':'test'" + more + "}"));
        }

        @Override
        public void reset() {
            resets++;
        }

        @Override
        public Usage usage() {
            return Usage.NONE;
        }

        @Override
        public void close() {
        }
    }

    private static LlmAgent agent(LlmAgent.Config config, Consumer<Scripted> play) {
        return new LlmAgent(config, (system, tools) -> new Scripted(tools, play), n -> null, new RuleBot(1));
    }

    /** What a model is told of recursions, and what the table says of them: only in a game that has them. */
    @Test
    void recursionsOnlyInLimitedPlay() {
        for (int recursions : new int[]{0, 2}) {
            Game g = game(2, 5);
            g.recursions(recursions);
            g.turnLimit(1);
            List<String> told = new ArrayList<>();
            LlmAgent a = new LlmAgent(LlmAgent.Config.DEFAULT, (system, tools) -> new Scripted(tools, s -> told.add(system + tools.call("get_table", json("{}")))), n -> null, new RuleBot(1));
            g.play(s -> s == 0 ? a : new RuleBot(2), 100_000);
            assertFalse(told.isEmpty());
            assertEquals(recursions > 0, told.getFirst().contains("RECURSIONS"));
            assertEquals(recursions > 0, told.getFirst().contains("recursions left: 2"), told.getFirst());
        }
    }

    /** The bot shuffles its ash heap back when its library runs low, not before, and a game of small decks goes on by it. */
    @Test
    void theRuleBotUsesRecursions() {
        List<Deck> small = TournamentTest.decks(TournamentTest.DECKS).subList(0, 4).stream().map(d -> new Deck(d.name(), d.crypt(), d.library().subList(0, 15))).toList();
        int[] used = {0};
        for (int seed = 1; seed <= 6; seed++) {
            Game g = Game.start(BotGamesTest.REGISTRY, small, seed);
            g.recursions(2);
            g.turnLimit(48);
            List<RuleBot> bots = List.of(new RuleBot(1), new RuleBot(2), new RuleBot(3), new RuleBot(4));
            g.play(s -> (v, q) -> {
                String o = bots.get(s).choose(v, q);
                if (o.equals("recursion")) {
                    used[0]++;
                    assertTrue(v.count(s, Zone.LIBRARY) <= 6, "too early: " + v.count(s, Zone.LIBRARY));
                    assertTrue(v.recursions(s) > 0);
                }
                return o;
            }, 100_000);
        }
        assertTrue(used[0] >= 6, used[0] + " in 6 games");
    }

    // ---- counting -----------------------------------------------------------------------------------------------

    @Test
    void chancesAreHypergeometric() {
        assertEquals(4 / 60.0, DeckCount.chance(60, 4, 1), 1e-12);
        // 1 - C(56,5)/C(60,5)
        assertEquals(1 - (56.0 * 55 * 54 * 53 * 52) / (60.0 * 59 * 58 * 57 * 56), DeckCount.chance(60, 4, 5), 1e-12);
        assertEquals(1, DeckCount.chance(5, 1, 5), 1e-12);
        assertEquals(1, DeckCount.chance(3, 2, 10), 1e-12);
        assertEquals(0, DeckCount.chance(5, 0, 5));
        assertEquals(0, DeckCount.chance(0, 0, 1));
    }

    /** At every question of a game each player's count is what is really in their library and crypt, never the order. */
    @Test
    void theCountIsWhatIsLeft() {
        Game g = game(5, 11);
        g.turnLimit(30);
        Agent[] bots = new Agent[5];
        for (int i = 0; i < 5; i++) {
            bots[i] = new RuleBot(i + 1);
        }
        int[] checked = {0};
        g.play(s -> (v, q) -> {
            for (Zone z : new Zone[]{Zone.LIBRARY, Zone.CRYPT}) {
                PlayerView.Unseen u = v.unseen(z == Zone.CRYPT);
                Map<Integer, Integer> real = new TreeMap<>();
                for (int iid : g.player(s).cards(z)) {
                    if (g.card(iid).owner() == s) {
                        real.merge(g.card(iid).cardId(), 1, Integer::sum);
                    }
                }
                assertEquals(g.player(s).cards(z).size(), u.pile());
                if (u.cards() == u.pile()) {
                    assertEquals(real, u.counts());
                } else { // some lie face down elsewhere: they are among the unseen
                    real.forEach((id, n) -> assertTrue(u.counts().getOrDefault(id, 0) >= n));
                }
                checked[0]++;
            }
            return bots[s].choose(v, q);
        }, 200_000);
        assertTrue(checked[0] > 500, "questions checked: " + checked[0]);
    }

    @Test
    void getDeckTellsCopiesAndChances() {
        Game g = game(2, 3);
        Question q = g.next();
        PlayerTools t = new PlayerTools(null);
        PlayerView v = g.view(q.seat());
        t.open(v, q);
        String all = t.call("get_deck", json("{'draws':7}"));
        assertTrue(all.startsWith("Your library: " + v.count(q.seat(), Zone.LIBRARY) + " cards left."), all);
        assertTrue(all.contains("next card") && all.contains("within 7 draws"), all);
        String none = t.call("get_deck", json("{'filter':'no such card'}"));
        assertTrue(none.contains("0 left"), none);
        String masters = t.call("get_deck", json("{'filter':'master','draws':3}"));
        assertTrue(masters.contains("Any \"master\": "), masters);
        assertTrue(t.call("get_deck", json("{'crypt':true}")).startsWith("Your crypt: 8 cards left."));
    }

    // ---- the tools ----------------------------------------------------------------------------------------------

    @Test
    void everyCardRenders() {
        for (Ir.CardProgram p : BotGamesTest.REGISTRY.cards()) {
            String s = PlayerTools.brief(p);
            assertTrue(s.startsWith(p.name()), p.name());
            assertFalse(s.contains("null") && !p.traits().text().contains("null"), p.file() + ": " + s);
            assertFalse(CardRules.engine(p).stream().anyMatch(String::isBlank), p.file());
            CardRules.glossary(p).forEach((k, d) -> assertFalse(d.isBlank(), k));
        }
        String s = PlayerTools.brief(BotGamesTest.REGISTRY.byName("Lost in Crowds"));
        assertTrue(s.contains("[obf]: effect: stealth(") && s.contains("[OBF]: effect: stealth("), s);
    }

    /** A referendum cancelled by Delaying Tactics, its card back in a hand the others can't see, can still be described. */
    @Test
    void aCancelledReferendumIsDescribed() {
        int kine = id("Kine Resources Contested");
        int delay = id("Delaying Tactics");
        List<Deck> decks = TournamentTest.decks(List.of("v5-ventrue.txt", "v5-tremere.txt", "v5-toreador.txt")).stream().map(d -> {
            List<Integer> library = new ArrayList<>();
            for (int i = 0; i < 60; i++) {
                library.add(i % 2 == 0 ? kine : delay);
            }
            return new Deck(d.name(), d.crypt(), library);
        }).toList();
        Game g = Game.start(BotGamesTest.REGISTRY, decks, 3);
        g.turnLimit(24);
        RuleBot[] bots = {new RuleBot(1), new RuleBot(2), new RuleBot(3)};
        PlayerTools t = new PlayerTools(null);
        int[] cancelled = {0};
        g.play(s -> (v, q) -> {
            for (int seat = 0; seat < v.players(); seat++) { // whoever is asked next
                t.open(g.view(seat), new Question(seat, "x", "x", List.of(Question.Option.pass("pass")), false));
                if (t.action().contains("cancelled, its card is back in hand")) {
                    cancelled[0]++;
                }
                t.close();
            }
            return q.options().stream().filter(o -> o.label().contains("Delaying Tactics") && o.id().startsWith("play:")
                    && v.referendum() != null && v.referendum().callerSeat() != v.seat()).map(Question.Option::id).findFirst()
                    .orElseGet(() -> bots[s].choose(v, q));
        }, 200_000);
        assertTrue(g.log().contains("the referendum is cancelled"));
        assertTrue(cancelled[0] > 0);
    }

    private static int id(String name) {
        return BotGamesTest.REGISTRY.cards().stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow().id();
    }

    /** Nothing a seat reads names a card it can't see: the others' hands and uncontrolled regions. */
    @Test
    void theTableHidesWhatIsHidden() {
        Game g = game(5, 5);
        g.turnLimit(16);
        Agent[] bots = new Agent[5];
        for (int i = 0; i < 5; i++) {
            bots[i] = new RuleBot(i + 1);
        }
        PlayerTools t = new PlayerTools(null);
        g.play(s -> (v, q) -> {
            t.open(v, q);
            String table = t.call("get_table", json("{}"));
            java.util.regex.Pattern.compile("#(\\d+)").matcher(table).results().map(m -> Integer.parseInt(m.group(1)))
                    .forEach(iid -> assertTrue(v.sees(iid), "#" + iid + " in\n" + table));
            t.call("get_action", json("{}"));
            t.close();
            return bots[s].choose(v, q);
        }, 200_000);
        int hidden = g.player(1).cards(Zone.LIBRARY).getFirst();
        t.open(g.view(0), new Question(0, "x", "x", List.of(Question.Option.pass("pass")), false));
        assertTrue(t.call("get_card", json("{'iid':" + hidden + "}")).contains("hidden"));
        assertTrue(t.call("get_card", json("{'iid':999999}")).contains("no card"));
        assertTrue(t.call("get_card", json("{'name':'Govern the Unaligned','rulings':true}")).contains("ruling: "));
    }

    @Test
    void theToolsAnswerOverMcp() throws Exception {
        Game g = game(2, 3);
        Question q = g.next();
        PlayerTools t = new PlayerTools("the plan");
        t.open(g.view(q.seat()), q);
        try (McpToolServer server = new McpToolServer(); HttpClient http = HttpClient.newHttpClient()) {
            String url = server.register(t, x -> x);
            assertTrue(url.startsWith("http://127.0.0.1:"), url);
            JsonNode init = post(http, url, "{'jsonrpc':'2.0','id':1,'method':'initialize','params':{'protocolVersion':'2025-06-18'}}");
            assertEquals("2025-06-18", init.at("/result/protocolVersion").asText());
            JsonNode list = post(http, url, "{'jsonrpc':'2.0','id':2,'method':'tools/list'}");
            assertEquals(PlayerTools.TOOLS.size(), list.at("/result/tools").size());
            JsonNode plan = post(http, url, "{'jsonrpc':'2.0','id':3,'method':'tools/call','params':{'name':'get_plan','arguments':{}}}");
            assertEquals("the plan", plan.at("/result/content/0/text").asText());
            String wrong = post(http, url, "{'jsonrpc':'2.0','id':4,'method':'tools/call','params':{'name':'answer','arguments':{'option_id':'nope','reason':''}}}")
                    .at("/result/content/0/text").asText();
            assertTrue(wrong.contains("not one of the options"), wrong);
            assertFalse(t.answered());
            String id = q.options().getFirst().id();
            post(http, url, "{'jsonrpc':'2.0','id':5,'method':'tools/call','params':{'name':'answer','arguments':{'option_id':'" + id + "','reason':'r'}}}");
            assertEquals(id, t.close().optionId());
            server.unregister(url);
            assertEquals(404, send(http, url, "{}").statusCode());
        }
    }

    private static JsonNode post(HttpClient http, String url, String body) throws Exception {
        HttpResponse<String> r = send(http, url, body);
        assertEquals(200, r.statusCode());
        return JSON.readTree(r.body());
    }

    private static HttpResponse<String> send(HttpClient http, String url, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url)).POST(HttpRequest.BodyPublishers.ofString(body.replace('\'', '"'))).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void claudeGetsTheSeatsToolsAndNothingElse() {
        ClaudeCli c = new ClaudeCli(ClaudeCli.Config.SONNET, "the prompt", new PlayerTools(null));
        try {
            List<String> args = CliAccess.command(c);
            assertEquals("", args.get(args.indexOf("--tools") + 1), "no built-in tools");
            assertEquals("", args.get(args.indexOf("--setting-sources") + 1), "no settings, hooks or memory");
            assertTrue(args.contains("--strict-mcp-config"), "no other MCP server");
            assertEquals("mcp__vtes", args.get(args.indexOf("--allowedTools") + 1));
        } finally {
            c.close();
        }
    }

    /**
     * The client with a program that behaves like Claude's: the next question comes as the reply to the last answer, one
     * call each; held for no time, each question is a message of its own, which takes a call more. The game is the same.
     */
    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void theNextQuestionIsTheReplyToTheAnswer(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Path program = program(dir);
        List<List<String>> logs = new ArrayList<>();
        for (long hold : new long[]{20_000, 0}) {
            Game g = game(2, 3);
            g.turnLimit(6);
            ClaudeCli.Config config = new ClaudeCli.Config(program.toString(), "sonnet", null, java.time.Duration.ofSeconds(30),
                    java.time.Duration.ofMillis(hold));
            try (LlmAgent a = new LlmAgent(LlmAgent.Config.DEFAULT, (system, tools) -> new ClaudeCli(config, system, tools), d -> null,
                    new RuleBot(1))) {
                RuleBot other = new RuleBot(2);
                g.play(s -> s == 0 ? a : other, 100_000);
                LlmAgent.Stats st = a.stats();
                assertEquals(0, st.failures(), st.toString());
                int asked = st.usage().messages();
                assertTrue(asked > 5, st.toString());
                if (hold > 0) {
                    assertTrue(st.usage().calls() <= asked, st.toString()); // the last event of a turn may come too late
                } else {
                    assertTrue(st.usage().calls() > asked, st.toString());
                }
                assertEquals(10L * st.usage().calls(), st.usage().input(), "each call counted once");
            }
            logs.add(g.log());
        }
        assertEquals(logs.get(0), logs.get(1));
    }

    private static java.nio.file.Path program(java.nio.file.Path dir) throws Exception {
        java.nio.file.Path program = dir.resolve("claude");
        java.nio.file.Files.writeString(program, "#!/bin/sh\nexec '" + System.getProperty("java.home") + "/bin/java' -cp '"
                + classpath() + "' com.github.enerccio.vtes.bots.FakeClaude \"$@\"\n");
        assertTrue(program.toFile().setExecutable(true));
        return program;
    }

    /** What the model writes in words is told as it comes, its thinking not; a closed client starts nothing any more. */
    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void theWordsAreToldAsTheyCome(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        ClaudeCli.Config config = new ClaudeCli.Config(program(dir).toString(), "sonnet", null, java.time.Duration.ofSeconds(30), java.time.Duration.ZERO);
        List<String> told = new ArrayList<>();
        ClaudeCli client = new ClaudeCli(config, "", new PlayerTools(null));
        client.listen(new LlmClient.Listener() {
            @Override
            public void begins() {
                told.add("");
            }

            @Override
            public void writes(String piece) {
                told.set(told.size() - 1, told.getLast() + piece);
            }
        });
        client.ask("SAY Hello/World");
        assertEquals(List.of("Hello", "World"), told);
        client.close();
        assertThrows(LlmClient.LlmException.class, () -> client.ask("SAY more"));
    }

    /** Where the test's classes are, however it is run. */
    private static String classpath() throws Exception {
        List<String> out = new ArrayList<>();
        for (Class<?> c : List.of(FakeClaude.class, com.fasterxml.jackson.databind.ObjectMapper.class,
                com.fasterxml.jackson.core.JsonParser.class, com.fasterxml.jackson.annotation.JsonInclude.class)) {
            out.add(java.nio.file.Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        }
        return String.join(java.io.File.pathSeparator, out);
    }

    // ---- the agent ----------------------------------------------------------------------------------------------

    /** A client that answers at random plays whole games: every option it may be offered is one the engine takes. */
    @Test
    void aRandomModelPlaysWholeGames() {
        for (long seed = 1; seed <= 3; seed++) {
            Random r = new Random(seed);
            Game g = game(5, seed);
            g.bargains(true);
            g.turnLimit(25);
            List<LlmAgent> agents = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                agents.add(agent(LlmAgent.Config.DEFAULT, s -> {
                    assertTrue(s.message.contains("QUESTION "), s.message);
                    List<String> ids = s.message.substring(s.message.lastIndexOf("QUESTION ")).lines()
                            .filter(l -> l.startsWith("- ")).map(l -> l.substring(2, l.indexOf(" = "))).toList();
                    s.answer(ids.get(r.nextInt(ids.size())), r.nextInt(4) == 0 ? ",'pass_action':true" : "");
                }));
            }
            assertTrue(g.play(agents::get, 200_000), "the game ends");
            for (LlmAgent a : agents) {
                assertEquals(0, a.stats().failures(), a.stats().toString());
                assertEquals(0, a.stats().refused());
                assertTrue(a.stats().by().get("model") > 10, a.stats().toString());
            }
        }
    }

    @Test
    void aWrongIdIsAskedAgainAndThenTheRulesAnswer() {
        LlmAgent a = agent(LlmAgent.Config.DEFAULT, s -> s.answer("nonsense", ""));
        Game g = game(2, 3);
        Question q = twoOptions(g);
        String id = a.choose(g.view(q.seat()), q);
        assertNotNull(q.option(id));
        assertEquals(1, a.stats().failures());
        assertEquals(LlmAgent.TRIES, a.stats().refused());
        assertEquals(Map.of("rules", 1), a.stats().by());
        assertEquals(null, a.gone());
    }

    @Test
    void aClientOutOfItsAllowanceIsNotAskedAgain() {
        int[] asked = {0};
        LlmAgent a = agent(LlmAgent.Config.DEFAULT, s -> {
            asked[0]++;
            throw new LlmClient.LlmException("usage limit reached", true, null);
        });
        Game g = game(2, 3);
        g.turnLimit(6);
        RuleBot other = new RuleBot(2);
        assertTrue(g.play(s -> s == 0 ? a : other, 100_000), "the rule bot plays on");
        assertEquals(1, asked[0]);
        assertEquals("usage limit reached", a.gone());
    }

    /** The transfers named in {@code then} follow without another question. */
    @Test
    void thenTakesTheNextOptions() {
        List<LlmAgent.Decision> made = new ArrayList<>();
        LlmAgent a = agent(LlmAgent.Config.DEFAULT, s -> {
            String q = s.message.substring(s.message.lastIndexOf("QUESTION "));
            String pass = "pass";
            if (q.startsWith("QUESTION influence")) {
                String t = q.lines().filter(l -> l.startsWith("- transfer:")).findFirst().map(l -> l.substring(2, l.indexOf(" = "))).orElse(pass);
                s.answer(t, ",'then':['" + t + "','" + t + "','" + t + "','pass']");
            } else {
                s.answer(q.contains("- pass = ") ? pass : q.lines().filter(l -> l.startsWith("- ")).findFirst().map(l -> l.substring(2, l.indexOf(" = "))).orElseThrow(), "");
            }
        }).listener(made::add);
        Game g = game(2, 3);
        g.turnLimit(4);
        RuleBot other = new RuleBot(2);
        g.play(s -> s == 0 ? a : other, 100_000);
        List<LlmAgent.Decision> influence = made.stream().filter(d -> d.turn() == 3 && d.kind().equals("influence")).toList();
        assertEquals(List.of("model", "then", "then"), influence.stream().map(LlmAgent.Decision::by).limit(3).toList(), made.toString());
    }

    /** What was declined in an action isn't asked again there, but a new option is, and all of it once it is bounced. */
    @Test
    void aBouncedActionIsAskedAnew() {
        Question.Option pass = Question.Option.pass("pass"), wake = Question.Option.of("play:7:0:3", "wake"),
                block = Question.Option.of("play:8:0:3", "intercept");
        Question first = new Question(0, "action.reactions", "", List.of(wake, pass), false);
        LlmAgent.Declined d = new LlmAgent.Declined();
        assertFalse(d.all(5, 2, first), "nothing declined yet");
        d.add(5, 2, first);
        assertTrue(d.all(5, 2, first));
        assertFalse(d.all(5, 2, new Question(0, "action.reactions", "", List.of(wake, block, pass), false)), "a new option");
        assertFalse(d.all(5, 0, first), "bounced to the seat");
        assertFalse(d.all(6, 2, first), "the next action");
        assertFalse(d.all(-1, 2, first), "no action");
    }

    /** Who writes a memory knows what a player is told anyway, so that it isn't written down again. */
    @Test
    void theMemoryIsWrittenBesideTheAdvice() {
        String[] system = {null};
        assertEquals("## Playing\n- (1 game) a line", com.github.enerccio.vtes.bots.llm.PlayerMind.rewrite("Zoe", "", "a game", (s, m) -> {
            system[0] = s;
            return "## Playing\n- (1 game) a line";
        }));
        assertTrue(system[0].contains("# Offense: your prey") && system[0].contains("# Counting your deck"), system[0]);
        assertFalse(system[0].contains("{{") || system[0].contains("PART 3") || system[0].contains("# The goal"), system[0]);
    }

    /** Waking a vampire after the action is over isn't put to the model, unless its hand has a card for then. */
    @Test
    void aWakeAfterTheActionNeedsACardForThen() {
        for (String late : List.of("Fast Reaction", "Vendetta", "Touch of Pain")) {
            assertTrue(LlmAgent.late(BotGamesTest.REGISTRY.get(id(late))), late);
        }
        for (String other : List.of("Eyes of Argus", "On the Qui Vive", "Deflection")) {
            assertFalse(LlmAgent.late(BotGamesTest.REGISTRY.get(id(other))), other);
        }
        int[] passed = {0};
        for (long seed = 1; seed <= 3; seed++) {
            Game g = game(2, seed);
            g.turnLimit(24);
            Agent[] seats = new Agent[2];
            for (int i = 0; i < 2; i++) {
                RuleBot rules = new RuleBot(i);
                Question[] now = {null};
                PlayerView[] view = {null};
                LlmAgent a = agent(LlmAgent.Config.DEFAULT, s -> {
                    Question q = now[0];
                    if (q.kind().startsWith("action.after")) {
                        assertFalse(q.options().stream().allMatch(o -> o.pass() || o.label().contains("Eyes of Argus [AUS]") || o.label().contains("On the Qui Vive")),
                                q.options().toString());
                    }
                    s.answer(rules.choose(view[0], q), "");
                }).listener(d -> passed[0] += d.by().equals("pass") && d.kind().startsWith("action.after") ? 1 : 0);
                seats[i] = (v, q) -> {
                    view[0] = v;
                    now[0] = q;
                    return a.choose(v, q);
                };
            }
            g.play(s -> seats[s], 100_000);
        }
        assertTrue(passed[0] > 0, "no wake was offered after an action");
    }

    /** A rule bot that promised no pool damage by votes doesn't call Parity Shift, which takes pool without burning it. */
    @Test
    void ruleBotsKeepThePoolClause() {
        int struck = 0;
        for (long seed = 1; seed <= 12; seed++) {
            Game g = Game.start(BotGamesTest.REGISTRY, TournamentTest.decks(List.of("v5-ventrue.txt", "v5-toreador.txt", "v5-tremere.txt", "v5-nosferatu.txt")), seed);
            g.bargains(true);
            g.turnLimit(40);
            RuleBot[] bots = {new RuleBot(1), new RuleBot(2), new RuleBot(3), new RuleBot(4)};
            g.play(s -> (v, q) -> {
                String id = bots[s].choose(v, q);
                String clause = "counter:" + com.github.enerccio.vtes.engine.Bargains.NO_POOL;
                return q.options().stream().anyMatch(o -> o.id().equals(clause)) ? clause : id;
            }, 100_000);
            struck += (int) g.log().stream().filter(l -> l.contains("calls no political action")).count();
            assertTrue(g.log().stream().noneMatch(l -> l.contains("breaks the bargain")), "seed " + seed);
        }
        assertTrue(struck > 10, struck + " truces with the clause");
    }

    /** Truces with a prey who has nobody to block with aren't put to the model; the others are. */
    @Test
    void aTruceNeedsABlocker() {
        int[] asked = {0};
        Game g = Game.start(BotGamesTest.REGISTRY, TournamentTest.decks(List.of("v5-ventrue.txt", "v5-tremere.txt", "v5-toreador.txt",
                "v5a-brujah.txt", "v5-nosferatu.txt")), 4);
        g.bargains(true);
        g.turnLimit(30);
        Agent[] seats = new Agent[5];
        for (int i = 0; i < 5; i++) {
            PlayerView[] view = {null};
            Question[] now = {null};
            RuleBot rules = new RuleBot(i);
            LlmAgent a = agent(LlmAgent.Config.DEFAULT, s -> {
                if (now[0].kind().startsWith("bargain.")) {
                    asked[0]++;
                    PlayerView v = view[0];
                    assertTrue(v.publicZone(v.prey(v.turnPlayer()), Zone.READY).stream().anyMatch(m -> !v.card(m).locked()));
                }
                s.answer(rules.choose(view[0], now[0]), "");
            });
            seats[i] = (v, q) -> {
                view[0] = v;
                now[0] = q;
                return a.choose(v, q);
            };
        }
        g.play(i -> seats[i], 200_000);
        assertTrue(asked[0] > 0);
    }

    /**
     * A traitor's prompt tells it when it may break its word, the others' to keep it; both are told by the question which of
     * their promises an answer would break, and a broken one stays on the table.
     */
    @Test
    void aTraitorMayBreakItsWord() {
        for (boolean traitor : new boolean[]{true, false}) {
            Game g = Game.start(BotGamesTest.REGISTRY, TournamentTest.decks(List.of("v5-ventrue.txt", "v5-tremere.txt", "v5-toreador.txt",
                    "v5a-brujah.txt", "v5-nosferatu.txt")), 4);
            g.bargains(true);
            g.turnLimit(30);
            List<String> systems = new ArrayList<>();
            int[] warned = {0};
            boolean[] remembered = {false};
            Agent[] seats = new Agent[5];
            for (int i = 0; i < 5; i++) {
                PlayerView[] view = {null};
                Question[] now = {null};
                RuleBot rules = new RuleBot(i);
                LlmAgent a = new LlmAgent(LlmAgent.Config.DEFAULT.traitor(traitor), (system, tools) -> {
                    systems.add(system);
                    return new Scripted(tools, s -> {
                        PlayerView v = view[0];
                        Question q = now[0];
                        String asked = tools.question();
                        if (asked.contains("breaks it.)")) {
                            warned[0]++;
                        }
                        remembered[0] |= tools.table().contains("BROKEN (turn ");
                        // breaks its word whenever it can: the engine lets it
                        String id = asked.contains("not to bleed them this turn") ? q.options().stream().map(Question.Option::id)
                                .filter(o -> o.startsWith("bleed:")).findFirst().orElse(null) : null;
                        s.answer(id != null ? id : rules.choose(v, q), "");
                    });
                }, d -> null, rules);
                seats[i] = (v, q) -> {
                    view[0] = v;
                    now[0] = q;
                    return a.choose(v, q);
                };
            }
            g.play(i -> seats[i], 200_000);
            assertTrue(warned[0] > 0);
            assertTrue(g.log().stream().anyMatch(l -> l.contains("breaks the bargain with")));
            assertTrue(remembered[0]);
            assertFalse(systems.isEmpty());
            for (String s : systems) {
                assertEquals(traitor, s.contains("## Breaking your word"));
                assertEquals(!traitor, s.contains("Keep every promise you make"));
                assertFalse(s.contains("{{"), "a placeholder left");
            }
        }
    }

    /** Rule bots ask for rescues across the table, do the ones they promised, and pay with their votes. */
    @Test
    void ruleBotsDealInRescues() {
        List<String> logs = new ArrayList<>();
        for (int seed = 1; seed <= 12; seed++) {
            Game g = Game.start(BotGamesTest.REGISTRY, TournamentTest.decks(List.of("v5-ventrue.txt", "v5-tremere.txt", "v5-toreador.txt",
                    "v5a-brujah.txt", "v5-nosferatu.txt")), seed);
            g.bargains(true).pleas(true);
            g.turnLimit(60);
            Agent[] seats = new Agent[5];
            for (int i = 0; i < 5; i++) {
                seats[i] = new RuleBot(seed * 10L + i);
            }
            g.play(i -> seats[i], 200_000);
            logs.addAll(g.log());
        }
        java.util.function.ToLongFunction<String> n = t -> logs.stream().filter(l -> l.contains(t)).count();
        assertTrue(n.applyAsLong("a bargain: ") > 0, "agreed");
        assertTrue(n.applyAsLong("is rescued from torpor") > 0, "rescued");
        assertTrue(n.applyAsLong("(the vote)") == 0, "every vote sold is cast");
    }

    /** A deck's study and the lessons of its games are kept as files, and stand in the prompt of the next game. */
    @Test
    void deckNotesGoFromGameToGame(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        com.github.enerccio.vtes.engine.Deck deck = TournamentTest.decks(List.of("v5-tremere.txt")).getFirst();
        com.github.enerccio.vtes.bots.llm.DeckNotes notes = new com.github.enerccio.vtes.bots.llm.DeckNotes(dir.resolve("new"));
        assertEquals("the bots' plan", notes.text(deck.name(), d -> "the bots' plan"));
        String study = "### How it wins\nIt bleeds.";
        notes.keep(deck.name(), study);
        assertEquals(study, notes.text(deck.name(), d -> "the bots' plan"), "the study is used instead");
        notes.learn(BotGamesTest.REGISTRY, deck, "the game", (system, message) -> {
            assertTrue(message.contains("(none)") && message.contains("the game"));
            return "Here:\n- (1 game) hold a wake\n" + "- more\n".repeat(20);
        });
        assertEquals(12, notes.lessons(deck.name()).lines().count(), "the list stays short");
        assertTrue(notes.text(deck.name(), d -> null).contains(study) && notes.text(deck.name(), d -> null).contains("hold a wake"));
        String before = notes.lessons(deck.name());
        notes.learn(BotGamesTest.REGISTRY, deck, "the next", (system, message) -> {
            assertTrue(message.contains("hold a wake"));
            return "I can't.";
        });
        assertEquals(before, notes.lessons(deck.name()), "an answer that is no list changes nothing");
    }

    /** The story holds the log with the seat's decisions, without empty passes, and a summary for each cycle before. */
    @Test
    void theStoryGoesFromCycleToCycle() {
        com.github.enerccio.vtes.bots.llm.Story story = new com.github.enerccio.vtes.bots.llm.Story();
        story.begin(1);
        story.log(List.of("Ann hunts"));
        story.decision("action.reactions", "pass", true, "nothing to stop");
        assertFalse(story.told(), "a pass in a window is no news");
        story.decision("action.block", "no block", true, "0 intercept against 1 stealth");
        story.log(List.of("the hunt succeeds"));
        assertTrue(story.text().contains("Ann hunts\n  > You (action.block): no block. 0 intercept against 1 stealth\nthe hunt succeeds"), story.text());
        assertFalse(story.text().contains("nothing to stop"));
        story.nextCycle(6, (system, message) -> message.contains("Ann hunts") ? "Ann hunts a lot." : "?", "");
        assertTrue(story.text().contains("Turns 1 to 5: Ann hunts a lot."), story.text());
        assertFalse(story.text().contains("the hunt succeeds"), "the log of the cycle is gone");
        for (int turn = 11; turn <= 31; turn += 5) {
            story.decision("minion.action", "bleed " + turn, false, "why not");
            story.nextCycle(turn, (system, message) -> {
                throw new com.github.enerccio.vtes.bots.llm.LlmClient.LlmException("no model", false, null);
            }, "");
        }
        assertEquals(3, story.summaries().size());
        assertTrue(story.summaries().getLast().contains("bleed 31"), "without a summary the decisions stand for it");
    }

    /** Everything sent and answered is recorded, and a seat brought back from the record remembers the same story. */
    @Test
    void theStoryComesBackFromTheChat() {
        Game g = game(2, 5);
        g.turnLimit(12);
        List<com.github.enerccio.vtes.bots.llm.Chat.Entry> chat = new ArrayList<>();
        RuleBot[] choose = {new RuleBot(1)};
        PlayerView[] view = {null};
        Question[] now = {null};
        LlmAgent model = agent(LlmAgent.Config.STORY, s -> {
            assertTrue(s.message.contains("SINCE YOUR LAST TURN BEGAN"), s.message);
            s.answer(choose[0].choose(view[0], now[0]), ",'reason':'because of turn " + view[0].turnNumber() + "'");
        }).summaries((system, message) -> "summary " + chat.size()).recorder(e -> chat.add(e.at(g.answers().size())));
        RuleBot other = new RuleBot(2);
        g.play(i -> (v, q) -> {
            if (i == 1) {
                return other.choose(v, q);
            }
            view[0] = v;
            now[0] = q;
            return model.choose(v, q);
        }, 200_000);
        assertEquals(com.github.enerccio.vtes.bots.llm.Chat.Kind.SYSTEM, chat.getFirst().kind());
        assertTrue(chat.stream().anyMatch(e -> e.kind() == com.github.enerccio.vtes.bots.llm.Chat.Kind.SUMMARY));

        Map<Integer, String> reasons = new java.util.HashMap<>();
        Map<Integer, String> summaries = new java.util.HashMap<>();
        chat.forEach(e -> {
            if (e.kind() == com.github.enerccio.vtes.bots.llm.Chat.Kind.QUESTION) {
                reasons.put(e.answer(), e.reason());
            } else if (e.kind() == com.github.enerccio.vtes.bots.llm.Chat.Kind.SUMMARY) {
                summaries.put(e.turn(), e.reply());
            }
        });
        Game again = game(2, 5);
        again.turnLimit(12);
        LlmAgent back = agent(LlmAgent.Config.STORY, s -> { });
        int n = 0;
        for (String id : g.answers()) {
            Question q = again.next();
            if (q.seat() == 0) {
                back.skip(again.view(0), q, id, reasons.getOrDefault(n, ""), summaries::get);
            }
            again.answer(id);
            n++;
        }
        assertEquals(model.story().summaries(), back.story().summaries());
        assertEquals(model.story().text(), back.story().text());
    }

    private static Question twoOptions(Game g) {
        for (Question q = g.next(); ; q = g.next()) {
            if (q.options().size() > 1 && !q.kind().equals("unlock")) {
                return q;
            }
            g.answer(q.options().getFirst().id());
        }
    }

    /** {@link ClaudeCli#command} is not public. */
    private static final class CliAccess {
        static List<String> command(ClaudeCli c) {
            try {
                var m = ClaudeCli.class.getDeclaredMethod("command");
                m.setAccessible(true);
                @SuppressWarnings("unchecked") List<String> l = (List<String>) m.invoke(c);
                return l;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }
}
