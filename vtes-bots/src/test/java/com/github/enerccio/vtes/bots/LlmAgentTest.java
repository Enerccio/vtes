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
        java.nio.file.Path program = dir.resolve("claude");
        java.nio.file.Files.writeString(program, "#!/bin/sh\nexec '" + System.getProperty("java.home") + "/bin/java' -cp '"
                + classpath() + "' com.github.enerccio.vtes.bots.FakeClaude \"$@\"\n");
        assertTrue(program.toFile().setExecutable(true));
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
