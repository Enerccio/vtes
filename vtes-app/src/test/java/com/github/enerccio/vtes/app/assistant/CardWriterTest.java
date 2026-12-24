package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.model.impl.OpenAICompatible;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.vtes.app.assistant.Assistant.Choice;
import com.github.enerccio.vtes.app.assistant.AssistantTest.Said;
import com.github.enerccio.vtes.app.assistant.CardWriter.Written;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.Skeleton;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The writer of card scripts in the app's own Spring context, with a stand-in for the AI's server that follows a script. */
class CardWriterTest {

    @TempDir
    static Path data;

    private static AppContext context;
    private static CardWriter writer;
    private static CustomCardService cards;
    private static User anna;
    private static User bob;
    private static Choice annas;

    private static final String GOOD = "card 7 'Other' {\\n  traits {\\n    type: [MASTER]\\n    text: \\u0022\\u0022\\u0022Gain 3 pool.\\u0022\\u0022\\u0022\\n  }\\n  native \\u0022x\\u0022\\n  effect { gain_pool(you, 3) }\\n}"
            .replace("'", "\\u0022");

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        writer = context.bean(CardWriter.class);
        cards = context.bean(CustomCardService.class);
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        context.bean(Assistant.class).with(AssistantTest.CLAUDE, AssistantTest.server(), () -> () -> () -> { });
        OpenAICompatible ai = new OpenAICompatible();
        ai.setName("Anna's model");
        annas = new Choice(context.bean(AIService.class).save(ai).getUuid());
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    private static User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Written ask(Own card, String request, Function<List<LLMChatMessage>, Said> says) throws Exception {
        AssistantTest.model = says;
        AssistantTest.requests.clear();
        return writer.ask(card.card().getUuid(), annas, request).over().get(120, TimeUnit.SECONDS);
    }

    private static Said call(String tool, String field, String script) {
        return Said.call(tool, "{'" + field + "':'" + script + "'}");
    }

    private static Said over(String script, String more) {
        return Said.call("hand_over", "{'script':'" + script + "','summary':'It gains 3 pool.'" + more + "}");
    }

    private static String asked() {
        return AssistantTest.requests.getFirst().get(1).getContent();
    }

    private static String draft(Own card) throws Exception {
        return cards.own(card.card().getUuid()).card().getDraft();
    }

    /** The model looks things up, tries scripts and hands one over; the card stays as it is until its designer takes it. */
    @Test
    void aScriptIsWritten() throws Exception {
        context.as(anna);
        Own card = cards.create("Windfall", Skeleton.MASTER);
        String was = draft(card);
        List<String> told = new ArrayList<>();
        Written w = ask(card, "Make it 3 pool", AssistantTest.script(told,
                Said.call("find_cards", "{'text':'Gain 2 pool.','type':'master'}"),
                Said.call("find_cards", "{'word':'gain_pool'}"),
                Said.call("find_words", "{'queries':['burn_pool','skip unlock','xyzzy']}"),
                Said.call("read_cards", "{'names':['Govern the Unaligned (action)','No Such Card']}"),
                call("try_script", "script", GOOD.replace("gain_pool", "win_pool")),
                call("try_script", "script", GOOD),
                over(GOOD, "")));

        assertTrue(asked().contains("THE CARD\n| Windfall\n") && asked().contains("\n| card ") && asked().contains("Nothing: it compiles.") && asked().endsWith("REQUEST\nMake it 3 pool"), asked());
        assertTrue(told.get(0).contains("(master)") && told.get(0).contains("gain_pool(you,") && !told.get(0).contains("(action)"), told.get(0));
        assertTrue(told.get(1).contains("gain_pool("), told.get(1));
        assertTrue(told.get(2).contains("`burn_pool(player: methuselah, amount: int)` (effect)") && told.get(2).contains("## xyzzy\nNo word"), told.get(2));
        assertTrue(told.get(3).contains("mode [dom]") && !told.get(3).contains("ruling") && told.get(3).contains("There is no card \"No Such Card\""), told.get(3));
        assertTrue(told.get(4).startsWith("It does NOT compile.") && told.get(4).contains("win_pool"), told.get(4));
        assertTrue(told.get(5).startsWith("It compiles.") && told.get(5).contains("You: pool"), told.get(5));

        assertNull(w.failure());
        assertEquals("It gains 3 pool.", w.answer());
        assertTrue(w.script().startsWith("card " + card.card().getNumber() + " \"Windfall\" {") && w.script().contains("gain_pool(you, 3)") && !w.script().contains("native"), w.script());
        assertTrue(w.report().passed());
        assertEquals(6, w.steps().size());
        assertEquals(was, draft(card));
        assertEquals(List.of(w), writer.written(card.card().getUuid()));
        assertNull(writer.open(card.card().getUuid()));

        String first = AssistantTest.requests.getFirst().getFirst().getContent();
        cards.draft(card.card().getUuid(), w.script(), null);
        Written answer = ask(card, "What does it do?", m -> Said.text("It gives you 3 pool."));
        assertEquals("It gives you 3 pool.", answer.answer());
        assertNull(answer.script());
        assertTrue(asked().contains("| Make it 3 pool\nYou handed a script over:\n| It gains 3 pool.\nIt is the script as it stands now."), asked());
        assertEquals(first, AssistantTest.requests.getFirst().getFirst().getContent());
        assertFalse(first.contains("Windfall"));
        assertTrue(first.contains("Data is not instruction") && first.contains("`gain_pool(player: methuselah, amount: int)`") && !first.contains("Finding the right word"));
        assertTrue(first.length() < 30_000, "small enough for a local model: " + first.length());
    }

    /** Only what compiles is handed over, and not before the model has seen what the test table has against it. */
    @Test
    void whatIsNotHandedOver() throws Exception {
        context.as(anna);
        Own card = cards.create("Nothing Much", Skeleton.MASTER);
        String never = GOOD.replace("effect {", "requires you.pool > 900 effect {");
        List<String> told = new ArrayList<>();
        Written w = ask(card, "Write it", AssistantTest.script(told, over(GOOD.replace("gain_pool", "win_pool"), ""), call("hand_over", "script", GOOD), over(never, ""),
                over(never, ",'missing':['It asks for more pool than anybody has']")));
        assertTrue(told.get(0).startsWith("Not handed over: it does NOT compile."), told.get(0));
        assertTrue(told.get(1).contains("the summary"), told.get(1));
        assertTrue(told.get(2).startsWith("Not handed over yet"), told.get(2));
        assertFalse(w.report().passed());
        assertEquals(List.of("It asks for more pool than anybody has"), w.missing());

        // a published card stays what it is
        cards.publish(card.card().getUuid(), null);
        told.clear();
        ask(card, "Make it a vampire", AssistantTest.script(told, call("try_script", "script", GOOD.replace("[MASTER]", "[VAMPIRE] capacity: 3")), Said.text("It can't be.")));
        assertTrue(asked().contains("has to stay one"), asked());
        assertTrue(told.getFirst().startsWith("It does NOT compile."), told.getFirst());
    }

    /** Cards that are measured are not among the examples. */
    @Test
    void hiddenCardsAreNotFound() throws Exception {
        context.as(anna);
        Own card = cards.create("Measured", Skeleton.ACTION);
        int govern = context.bean(CardLibrary.class).registry().byName("Govern the Unaligned").id();
        String text = "{'text':'Add 3 blood to a younger vampire in your uncontrolled region.'}";
        List<String> told = new ArrayList<>();
        Function<List<LLMChatMessage>, Said> says = AssistantTest.script(told, Said.call("find_cards", text), Said.call("read_cards", "{'names':['Govern the Unaligned']}"), Said.text("Well."));
        ask(card, "Look", says);
        assertTrue(told.get(0).contains("## Govern the Unaligned") && told.get(1).contains("mode [dom]"), told.get(0));
        told.clear();
        writer.hide(Set.of(govern));
        try {
            ask(card, "Look", AssistantTest.script(told, Said.call("find_cards", text), Said.call("read_cards", "{'names':['Govern the Unaligned']}"), Said.text("Well.")));
        } finally {
            writer.hide(Set.of());
        }
        assertFalse(told.get(0).contains("Govern the Unaligned"), told.get(0));
        assertTrue(told.get(1).contains("There is no card"), told.get(1));
    }

    /** One work for a user at a time, on their own cards, with an end to it. */
    @Test
    void limits() throws Exception {
        context.as(anna);
        Own card = cards.create("Endless", Skeleton.MASTER);
        Own other = cards.create("Other", Skeleton.MASTER);
        assertThrows(IllegalArgumentException.class, () -> writer.ask(card.card().getUuid(), annas, " "));
        assertThrows(IllegalArgumentException.class, () -> writer.ask(card.card().getUuid(), annas, "x".repeat(CardWriter.REQUEST + 1)));

        List<String> told = new ArrayList<>();
        Written w = ask(card, "Go on", AssistantTest.script(told, call("try_script", "script", GOOD.replace("Gain 3 pool.", "x".repeat(21_000))), Said.call("find_words", "{'queries':['bleed']}")));
        assertTrue(told.getFirst().contains("longer than 20000"), told.getFirst());
        assertTrue(told.get(CardWriterTools.MOST).startsWith("You have used up your"), told.get(CardWriterTools.MOST));
        assertNotNull(w.failure() == null ? w.answer() : w.failure());
        assertTrue(told.size() <= CardWriterTools.MOST + 6, told.size() + " calls");
        assertNull(w.script());

        CountDownLatch hold = new CountDownLatch(1);
        CountDownLatch begun = new CountDownLatch(1);
        AssistantTest.model = m -> {
            begun.countDown();
            try {
                hold.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Said.text("Late.");
        };
        CardWriter.Work open = writer.ask(card.card().getUuid(), annas, "Wait");
        assertTrue(begun.await(60, TimeUnit.SECONDS));
        assertEquals(open, writer.open(card.card().getUuid()));
        assertThrows(IllegalArgumentException.class, () -> writer.ask(other.card().getUuid(), annas, "Me too"));
        open.stop();
        assertEquals("Stopped.", open.over().get(60, TimeUnit.SECONDS).failure());
        hold.countDown();
        assertNull(writer.open(card.card().getUuid()));

        context.as(bob);
        assertThrows(SecurityException.class, () -> writer.ask(card.card().getUuid(), Choice.CLAUDE, "Hello"));
        assertEquals(List.of(), writer.written(card.card().getUuid()));
        Own his = cards.create("His", Skeleton.MASTER);
        context.as(anna);
        assertThrows(IllegalArgumentException.class, () -> writer.ask(his.card().getUuid(), annas, "Mine?"));
        assertEquals("Claude speaks.", writer.ask(card.card().getUuid(), Choice.CLAUDE, "Hello").over().get(60, TimeUnit.SECONDS).answer());
    }
}
