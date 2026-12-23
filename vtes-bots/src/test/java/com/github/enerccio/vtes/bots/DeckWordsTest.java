package com.github.enerccio.vtes.bots;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.bots.llm.DeckWords;
import com.github.enerccio.vtes.bots.llm.Prompts;
import com.github.enerccio.vtes.bots.llm.SearchTool;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a model is told of a deck in words, and its search over the cards. */
class DeckWordsTest {

    private static final CardRegistry CARDS = BotGamesTest.REGISTRY;
    private static final CardSearch SEARCH = new CardSearch(CARDS);

    private static String find(String json) {
        try {
            JsonNode in = new ObjectMapper().readTree(json.replace('\'', '"'));
            return SearchTool.find(SEARCH, in, p -> true, p -> p.name().equals("Villein") ? "2 in the deck" : "");
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** A card's name in the text leads back to the card, so a model can use the names it reads. */
    @Test
    void everyNameLeadsBack() {
        for (Ir.CardProgram p : CARDS.cards()) {
            List<Ir.CardProgram> found = Stream.of(true, false).flatMap(crypt -> CARDS.names().find(DeckWords.name(p), null, crypt).stream()).toList();
            assertTrue(found.contains(p), DeckWords.name(p));
            assertTrue(found.size() == 1 || !p.traits().crypt(), DeckWords.name(p) + " are " + found.size());
        }
    }

    @Test
    void theNumbersAreThoseOfTheAnalysis() {
        Deck d = TournamentTest.decks(List.of("Arika Turbo.txt")).getFirst();
        DeckAnalysis a = DeckAnalysis.of(d, CARDS);
        String text = DeckWords.analysis(a);
        assertTrue(text.contains("CRYPT: " + a.crypt().size() + " cards"), text);
        a.cards().forEach(c -> assertTrue(text.contains(c.copies() + "x " + c.card().name()), c.card().name()));
        String list = DeckWords.list(d, CARDS, p -> p.name().equals("Arika") ? "a mark" : "");
        assertTrue(list.contains("[a mark]"), list);
        assertEquals(d.crypt().stream().distinct().count() + d.library().stream().distinct().count(), list.lines().filter(l -> l.matches("\\d+x .*")).count());
        assertTrue(DeckWords.suggestions(new DeckAdvisor(CARDS, null, TournamentTest.decks(List.of("Carna with Guns.txt"))).suggest(d, null)).startsWith("Compared with "));
    }

    @Test
    void theSearchTakesTheNamesPeopleUse() {
        assertTrue(find("{'name':'villein'}").contains("Villein") && find("{'name':'villein'}").contains("[2 in the deck]"));
        String princes = find("{'crypt':true,'clan':['ventrue'],'title':['prince'],'capacity_max':8,'discipline':['DOM'],'group':['G5','6']}");
        assertTrue(princes.contains("- ") && princes.lines().skip(1).allMatch(l -> l.contains("Ventrue") && l.contains("DOM") && (l.contains("(G5)") || l.contains("(G6)"))), princes);
        assertTrue(find("{'type':'reaction','discipline':['Dominate'],'text':'bleed','limit':3}").lines().count() <= 4);
        assertTrue(find("{'text':'no card says this'}").startsWith("No card fits"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> find("{'clan':['Smurf']}")).getMessage().contains("Toreador"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> find("{'type':['spell']}")).getMessage().contains("Political Action"));
        assertThrows(IllegalArgumentException.class, () -> find("{'discipline':['magic']}"));
        assertFalse(find("{'name':'Cunctator Motion'}").contains("- Cunctator Motion"), "a banned card is not for a deck");
    }

    /** Only the test's own verdict lets a model call a change better. */
    @Test
    void aTestSaysWhatMayBeSaid() {
        List<Deck> decks = TournamentTest.decks(List.of("v5-toreador.txt", "v5-tremere.txt", "v5-ventrue.txt", "v5-malkavian.txt", "v5-nosferatu.txt"));
        Deck d = decks.getFirst();
        List<Integer> library = new java.util.ArrayList<>(d.library());
        library.removeFirst();
        library.add(d.library().getLast());
        DeckTrial.Setup pairs = new DeckTrial.Setup(new DeckTrial.Entrant(new Deck(d.name(), d.crypt(), library)), new DeckTrial.Entrant(d),
                decks.subList(1, 5).stream().map(DeckTrial.Entrant::new).toList(), 20, 5, DeckTrial.Bot.RULES);
        TrialReport r = new DeckTrial(CARDS, pairs).run(4);
        String said = DeckWords.change(r);
        assertTrue(said.startsWith("20 pairs of games"), said);
        assertTrue(said.contains("RESULT: TOO FEW GAMES") || said.contains("RESULT: NO DIFFERENCE"), said);
        assertTrue(DeckWords.test(r, CARDS).contains("Victory points a game"), said);
    }

    @Test
    void thePromptsHaveTheRulesAndNoWayToPlay() {
        for (String prompt : List.of(Prompts.assistant(), Prompts.review())) {
            assertTrue(prompt.contains("# Unique cards and titles") && prompt.contains("YOUR WORK"));
            assertFalse(prompt.contains("PART 2") || prompt.contains("====") || prompt.contains("{{"), "of the player's prompt only the rules");
        }
    }
}
