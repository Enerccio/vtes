package com.github.enerccio.vtes.app.play;

import com.github.enerccio.llm.commons.domain.model.impl.OpenAICompatible;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.InferenceSession;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMToolCall;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.bots.llm.Chat;
import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Seats played by an AI of the app, with a stand-in for the platform's inference service. */
class PlatformModelsTest {

    private static final CardLibrary LIBRARY = new CardLibrary(
            Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks").toString());

    private record Request(InferenceSession.Scope session, List<LLMChatMessage> messages, boolean tools) {
    }

    /** Answers with what {@code model} says; every request is written down with the session it was started in. */
    private interface Model {
        LLMToolCall answer(Request r);
    }

    private static InferenceServices services(List<Request> requests, Model model) {
        InferenceService service = (InferenceService) Proxy.newProxyInstance(InferenceService.class.getClassLoader(),
                new Class<?>[]{InferenceService.class}, (p, m, args) -> {
                    if (!m.getName().equals("round")) {
                        throw new UnsupportedOperationException(m.getName());
                    }
                    @SuppressWarnings("unchecked")
                    Request r = new Request(InferenceSession.current(), List.copyOf((List<LLMChatMessage>) args[0]),
                            !((FunctionSet) args[2]).isEmpty());
                    requests.add(r);
                    LLMToolCall call = r.tools() ? model.answer(r) : null;
                    ((InferenceService.InferenceRoundCallback) args[3]).onRound(call == null ? "a summary" : "", call == null ? List.of()
                            : List.of(call), new InferenceService.RoundUsage(100, 10));
                    return new CancellationToken();
                });
        return (InferenceServices) Proxy.newProxyInstance(InferenceServices.class.getClassLoader(), new Class<?>[]{InferenceServices.class},
                (p, m, args) -> m.getName().startsWith("forAI") ? service : null);
    }

    private static LLMToolCall call(String name, String arguments) {
        LLMToolCall c = new LLMToolCall();
        c.setId("c1");
        c.setName(name);
        c.setArguments(arguments);
        return c;
    }

    private static PlatformModels models(InferenceServices services) {
        OpenAICompatible ai = new OpenAICompatible();
        ai.setUuid("ai-1");
        return new PlatformModels(services, ai, null);
    }

    private static Map<Bot, Models> of(InferenceServices services) {
        return Map.of(Bot.LOCAL, models(services));
    }

    private static Deck deck(String name) {
        return LIBRARY.decks().stream().filter(d -> d.name().contains(name)).findFirst().orElseThrow().deck();
    }

    /** Each seat keeps one cache key for its questions through the whole game, unlike any other's, and what it writes has another. */
    @Test
    void everySeatHasACacheOfItsOwn() {
        List<Request> requests = new ArrayList<>();
        InferenceServices services = services(requests, r -> call("answer", "{\"option_id\":\"?\"}")); // no option: the rule bot plays on
        List<Deck> decks = List.of(deck("v5-toreador"), deck("v5-tremere"), deck("v5-toreador"));
        LiveGame live = LiveGame.prepare(LIBRARY, decks, List.of(Bot.LOCAL, Bot.LOCAL, Bot.LOCAL), -1, 7, of(services));
        for (int i = 0; i < 400 && live.step(() -> true); i++) {
            // on it goes
        }
        Map<String, Set<String>> prompts = new HashMap<>(); // the system prompts sent under each key
        for (Request r : requests) {
            if (r.session().kind().equals(PlatformModels.PLAYING)) {
                prompts.computeIfAbsent(r.session().scope(), k -> new HashSet<>()).add(r.messages().getFirst().getContent());
            }
        }
        assertEquals(3, prompts.size(), "one key for each seat, also for two with the same deck: " + prompts.keySet());
        prompts.values().forEach(p -> assertEquals(1, p.size(), "a seat's key always carries the same system prompt"));
        assertTrue(requests.stream().anyMatch(r -> r.session().kind().equals(PlatformModels.WRITING)), "the studies or summaries");
        assertNull(InferenceSession.current());
        live.close();

        List<Request> again = new ArrayList<>();
        LiveGame other = LiveGame.prepare(LIBRARY, decks, List.of(Bot.LOCAL, Bot.LOCAL, Bot.LOCAL), -1, 8, of(services(again,
                r -> call("answer", "{\"option_id\":\"?\"}"))));
        for (int i = 0; i < 60 && other.step(() -> true); i++) {
            // another game
        }
        assertTrue(again.stream().noneMatch(r -> prompts.containsKey(r.session().scope())), "another game has other keys");
        other.close();
    }

    /** What a seat is sent grows at its end while its round of the table lasts, so that the server finds the beginning in its cache. */
    @Test
    void theToolsAnswerAndTheAnswerEndsTheQuestion() {
        List<Request> requests = new ArrayList<>();
        InferenceServices services = services(requests, r -> {
            if (r.messages().size() == 2) {
                return call("get_table", "{}");
            }
            assertTrue(r.messages().getLast().getContent().contains("pool"), "the table: " + r.messages().getLast().getContent());
            String id = firstOption(r.messages().get(1).getContent());
            return call("answer", "{\"option_id\":\"" + id + "\",\"reason\":\"a test\"}");
        });
        LiveGame live = LiveGame.prepare(LIBRARY, List.of(deck("v5-toreador"), deck("v5-tremere")), List.of(Bot.LOCAL, Bot.RULES), -1, 7,
                of(services));
        for (int i = 0; i < 40 && live.step(() -> true); i++) {
            // on it goes
        }
        List<Chat.Entry> asked = live.chat().stream().filter(e -> e.kind() == Chat.Kind.QUESTION).toList();
        assertTrue(!asked.isEmpty(), "the model answered: " + live.chat());
        assertTrue(asked.stream().allMatch(e -> e.lookups().size() == 1 && e.reason().equals("a test")));
        assertEquals(2L * asked.size(), requests.stream().filter(Request::tools).count(), "two requests a question, none after its answer");
        live.close();
    }

    private static String firstOption(String message) {
        String q = message.substring(message.lastIndexOf("QUESTION"));
        Matcher m = Pattern.compile("(?m)^- (\\S+) = ").matcher(q);
        assertTrue(m.find(), q);
        return m.group(1);
    }

    /** The models of a game with traitors are told they may break their word, also once it is saved and carried on. */
    @Test
    void traitorsStayTraitors(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        List<Deck> decks = List.of(deck("v5-toreador"), deck("v5-tremere"));
        for (boolean traitors : new boolean[]{true, false}) {
            List<Request> requests = new ArrayList<>();
            InferenceServices services = services(requests, r -> call("answer", "{\"option_id\":\"?\"}"));
            LiveGame live = LiveGame.prepare(LIBRARY, decks, List.of(Bot.LOCAL, Bot.RULES), -1, 7, of(services), traitors);
            for (int i = 0; i < 30 && live.step(() -> true); i++) {
                // on it goes
            }
            SavedGames saves = new SavedGames(dir.resolve(String.valueOf(traitors)).toString(), null);
            saves.save(live.toSave(saves.newId(), "t", LIBRARY.registry().version()));
            live.close();
            assertEquals(traitors, told(requests), "a new game");
            SavedGame saved = saves.list().getFirst();
            assertEquals(traitors, saved.traitors());
            requests.clear();
            LiveGame again = LiveGame.restore(LIBRARY, saved, List.of(), of(services));
            for (int i = 0; i < 60 && again.step(() -> true); i++) {
                // carried on
            }
            again.close();
            assertEquals(traitors, told(requests), "carried on");
        }
    }

    private static boolean told(List<Request> requests) {
        List<String> systems = requests.stream().filter(r -> r.session().kind().equals(PlatformModels.PLAYING))
                .map(r -> r.messages().getFirst().getContent()).toList();
        assertTrue(!systems.isEmpty(), "the model was asked");
        return systems.stream().allMatch(x -> x.contains("## Breaking your word"));
    }

    @Test
    void aLocalSeatNeedsAnAi() {
        assertThrows(IllegalArgumentException.class, () -> LiveGame.prepare(LIBRARY, List.of(deck("v5-toreador"), deck("v5-tremere")),
                List.of(Bot.LOCAL, Bot.RULES), -1, 7));
    }
}
