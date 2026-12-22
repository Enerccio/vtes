package com.github.enerccio.vtes.bots;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.bots.llm.DeckNotes;
import com.github.enerccio.vtes.bots.llm.DeckStudy;
import com.github.enerccio.vtes.bots.llm.DeckTools;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A deck's strategy worked out with tools: what they say, and what is refused when it is handed in. */
class DeckStudyTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Deck ARIKA = deck("Arika Turbo.txt");

    private static Deck deck(String file) {
        return TournamentTest.decks(List.of(file)).getFirst();
    }

    private static JsonNode in(String json) {
        try {
            return JSON.readTree(json.replace('\'', '"'));
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static DeckTools tools(Deck d) {
        return new DeckTools(BotGamesTest.REGISTRY, d, s -> { });
    }

    private static String strategy(String keyCards, String combos) {
        return "{'how_it_wins':'Bleeds of 8.','crypt':'Arika first.','turn_by_turn':'Dig, then loop.','key_cards':'" + keyCards
                + "','missing_piece':'Dig with Distraction.','defence':'Little.','table':'Fear Archon Investigation.','combos':[" + combos + "]}";
    }

    @Test
    void theDeckIsCountedAndItsCardsMatchedToItsVampires() {
        DeckTools t = tools(ARIKA);
        assertTrue(t.call("list_cards", in("{}")).startsWith("Library: "));
        assertTrue(t.call("list_cards", in("{'crypt':true}")).contains("Arika"));
        assertTrue(t.call("list_cards", in("{'filter':'master'}")).contains("at least one in the first 7"));
        String who = t.call("who_can_play", in("{'card':'Conditioning'}"));
        assertTrue(who.contains("Arika") && who.contains("[DOM]"), who);
        assertTrue(t.call("get_card", in("{'name':'Archon Investigation'}")).contains("engine:"), "cards from outside the deck too");
        assertTrue(t.call("get_card", in("{'name':'The Rack'}")).startsWith("Rack, The"));
        assertTrue(t.call("who_can_play", in("{'card':'Archon Investigation'}")).startsWith("That didn't work"));
        assertTrue(tools(deck("Carna with Guns.txt")).call("who_can_play", in("{'card':'The Rack'}")).startsWith("Rack, The"));
        assertTrue(t.call("deal_openings", in("{'count':2}")).contains("Opening 2"));
        assertEquals(1, t.calls().get("deal_openings"));
    }

    /** The joint chance agrees with counting all the hands of a small deck. */
    @Test
    void cardsAreDrawnTogether() {
        DeckTools t = tools(new Deck("small", ARIKA.crypt(), ARIKA.library().subList(0, 0)));
        assertTrue(t.call("draw_chances", in("{'cards':['Awe'],'draws':3}")).startsWith("That didn't work"));
        List<Integer> names = ARIKA.library().stream().distinct().limit(3).toList();
        // 2 of A, 2 of B, 3 of C: in 3 cards, one of each in 2*2*3 of 35 hands
        List<Integer> library = List.of(names.get(0), names.get(0), names.get(1), names.get(1), names.get(2), names.get(2), names.get(2));
        String said = tools(new Deck("small", ARIKA.crypt(), library)).call("draw_chances", in("{'cards':['" + name(names.get(0)) + "','"
                + name(names.get(1)) + "','" + name(names.get(2)) + "'],'draws':3}"));
        assertTrue(said.contains("At least one of each: 34.3%"), said);
    }

    private static String name(int id) {
        return BotGamesTest.REGISTRY.get(id).name();
    }

    @Test
    void aStrategyIsCheckedAsItIsHandedIn() {
        DeckTools t = tools(ARIKA);
        String loop = "{'name':'the loop','cards':['Soul Gem of Etrius','Freak Drive','Conditioning'],'by':['Arika'],'how':'In that order.'}";
        String first = t.call("submit_strategy", in(strategy("", loop)));
        assertTrue(first.contains("\"key_cards\" is empty") && first.contains("You say nothing of") && !first.contains("x Freak Drive"), first);
        assertTrue(t.call("submit_strategy", in(strategy("Hold one.", loop.replace("Freak Drive", "Blood Doll")))).contains("the deck has no \"Blood Doll\""));
        assertTrue(t.call("submit_strategy", in(strategy("Hold one.", loop.replace("'Arika'", "'Nobody'")))).contains("the crypt has no \"Nobody\""));
        assertTrue(t.call("submit_strategy", in(strategy("word ".repeat(1000), loop))).contains("words"));
        String foreign = strategy("Hold Minion Tap for her.", loop);
        assertTrue(t.call("submit_strategy", in(foreign)).contains("not in the deck: Minion Tap"));
        assertFalse(t.answered());
        assertTrue(t.call("submit_strategy", in(foreign)).startsWith("Taken"), "meant, when it says so again");
        assertTrue(t.answered() && t.strategy().contains("- **the loop** (Soul Gem of Etrius + Freak Drive + Conditioning; Arika): In that order."),
                t.strategy());
        assertTrue(t.takeFresh());
        assertFalse(t.takeFresh());
    }

    /** A vampire who hasn't the Discipline can't be said to play the combination. */
    @Test
    void whoCantPlayItIsRefused() {
        Deck toreador = deck("v5-toreador.txt");
        DeckTools t = tools(new Deck("mixed", toreador.crypt(), ARIKA.library()));
        String said = t.call("submit_strategy", in(strategy("Hold one.", "{'name':'x','cards':['Conditioning'],'by':['"
                + name(toreador.crypt().getFirst()) + "'],'how':'y'}")));
        assertTrue(said.contains("can't play Conditioning"), said);
    }

    @Test
    void theModelIsRemindedToHandItIn(@TempDir Path dir) {
        List<String> said = new ArrayList<>();
        List<String> progress = new ArrayList<>();
        DeckNotes notes = new DeckNotes(dir);
        DeckStudy.Given given = new DeckStudy.Given("bots do X", "the old one", null, "it is a combo deck");
        DeckStudy.Result r = notes.study(BotGamesTest.REGISTRY, ARIKA, given, (system, tools) -> client(said, (message, n) -> {
            assertTrue(system.contains("YOUR DECK") && system.contains("submit_strategy"));
            if (n == 2) {
                tools.call("list_cards", in("{}"));
                assertTrue(tools.call("submit_strategy", in(strategy("Hold one.", ""))).contains("You say nothing of"));
                tools.call("submit_strategy", in(strategy("Hold one.", "")));
            }
        }), progress::add);
        assertTrue(said.getFirst().contains("bots do X") && said.getFirst().contains("the old one") && said.getFirst().contains("combo deck")
                && !said.getFirst().contains("LESSONS"));
        assertEquals(2, said.size());
        assertEquals(List.of("Counts the library", "Hands the strategy in"), progress.subList(0, 2));
        assertTrue(progress.get(2).startsWith("Not taken: "));
        assertEquals(r.strategy(), notes.plan(ARIKA.name()));
        assertThrows(LlmClient.LlmException.class, () -> notes.study(BotGamesTest.REGISTRY, ARIKA, DeckStudy.Given.NOTHING,
                (system, tools) -> client(new ArrayList<>(), (m, n) -> { }), s -> { }));
        assertEquals(r.strategy(), notes.plan(ARIKA.name()), "the one there was stays");
        notes.keep(ARIKA.name(), " ");
        assertEquals(null, notes.plan(ARIKA.name()));
    }

    @Test
    void theAuthorsCommentsAreRead() throws Exception {
        Path decks = Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks");
        String arika = DeckNotes.comments(java.nio.file.Files.readAllLines(decks.resolve("Arika Turbo.txt")));
        assertTrue(arika.startsWith("Well the run is you get Arika out") && arika.contains("Awe it so you burn the blood") && !arika.contains("Players"), arika);
        assertEquals(null, DeckNotes.comments(java.nio.file.Files.readAllLines(decks.resolve("Magebabes.txt"))), "only dates");
        assertEquals(null, DeckNotes.comments(java.nio.file.Files.readAllLines(decks.resolve("v5-toreador.txt"))));
    }

    private static LlmClient client(List<String> said, BiConsumer<String, Integer> asked) {
        return new LlmClient() {
            @Override
            public void ask(String message) {
                said.add(message);
                asked.accept(message, said.size());
            }

            @Override
            public void reset() {
            }

            @Override
            public Usage usage() {
                return Usage.NONE;
            }

            @Override
            public void close() {
            }
        };
    }
}
