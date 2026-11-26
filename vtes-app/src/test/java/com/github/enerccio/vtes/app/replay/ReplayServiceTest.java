package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The replay behind the view: decks from data/decks, a bot game played to the end, a table at each step. */
class ReplayServiceTest {

    /** The bundled deck lists (copied from data/decks by the build). */
    static final CardLibrary LIBRARY = new CardLibrary(null);

    static Deck deck(String name) {
        return LIBRARY.decks().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow().deck();
    }

    @Test
    void onlyDecksWithEveryCardScriptedArePlayable() {
        List<CardLibrary.DeckOption> decks = LIBRARY.decks();
        assertTrue(decks.stream().anyMatch(d -> d.name().equals("v5-toreador") && d.playable()));
        assertTrue(decks.stream().anyMatch(d -> d.name().equals("v5-tremere") && d.playable()));
        // VDB text exports read too: Milestones 2 and 3 are scripted, Arika Turbo is not yet
        for (String vdb : List.of("Agaitas Takes a Learjet to the Slaughterhouse", "Only Barons", "Nephando events V5")) {
            assertTrue(decks.stream().anyMatch(d -> d.name().equals(vdb) && d.playable()), vdb);
        }
        assertTrue(decks.stream().anyMatch(d -> d.name().equals("Arika Turbo") && !d.playable()
                && d.problem().contains("not scripted")));
        assertTrue(decks.stream().filter(d -> !d.playable()).allMatch(d -> d.problem() != null));
    }

    @Test
    void aMissingFolderFallsBackToTheBundledLists() {
        CardLibrary missing = new CardLibrary("/no/such/folder");
        assertEquals("bundled", missing.decksSource());
        assertEquals(LIBRARY.decks().stream().map(CardLibrary.DeckOption::name).toList(),
                missing.decks().stream().map(CardLibrary.DeckOption::name).toList());
    }

    @Test
    void theRepositoryFolderListsTheSameDecks() {
        CardLibrary folder = new CardLibrary(System.getProperty("vtes.root", "..") + "/data/decks");
        assertFalse(folder.decksSource().equals("bundled"));
        assertEquals(LIBRARY.decks().stream().map(CardLibrary.DeckOption::name).toList(),
                folder.decks().stream().map(CardLibrary.DeckOption::name).toList());
    }

    @Test
    void stepsCoverTheWholeLog() {
        ReplayService service = new ReplayService(LIBRARY);
        Replay r = service.play(List.of(deck("v5-toreador"), deck("v5-tremere")), List.of(Bot.RULES, Bot.RULES), 3);
        assertTrue(r.steps().size() > 10, r.result());
        assertNull(r.steps().getFirst().decision());
        // a bare answer ("5") comes with its question
        assertTrue(r.steps().stream().map(Replay.Step::decision).filter(d -> d != null)
                .noneMatch(d -> d.matches(".*: -?\\d+")), "a decision without its question");
        // a step's lines are what its decision caused: a hunt decided is logged in the same step
        for (Replay.Step s : r.steps()) {
            if (s.decision() != null && s.decision().endsWith(" hunts")) {
                String minion = s.decision().substring(s.decision().indexOf(": ") + 2);
                assertTrue(r.log().subList(s.logFrom(), s.logTo()).contains(minion), s.toString());
            }
        }
        int at = 0;
        for (Replay.Step s : r.steps()) {
            assertEquals(at, s.logFrom());
            at = s.logTo();
        }
        assertEquals(r.log().size(), at);
        assertTrue(r.steps().getLast().table().over(), r.result());
        assertTrue(r.result().contains("wins"), r.result());
        assertFalse(r.steps().get(1).table().toJson().isEmpty());

        Replay again = service.play(List.of(deck("v5-toreador"), deck("v5-tremere")), List.of(Bot.RULES, Bot.RULES), 3);
        assertEquals(r.answers(), again.answers());
    }
}
