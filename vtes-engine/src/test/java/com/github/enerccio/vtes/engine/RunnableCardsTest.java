package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Which cards of the decks the kernel runs, read from the programs alone (the checks legal-move generation makes):
 * each mode of a library card, and the statics, triggers and abilities of every card. The precons and the Milestone 2,
 * 3 and 4 decks run completely; the report prints what is still missing in a deck.
 */
class RunnableCardsTest {

    /** What the kernel can't run in the card yet, empty when it runs all of it. */
    static List<String> missing(Ir.CardProgram p) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < p.modes().size(); i++) {
            Ir.ModeProgram m = p.modes().get(i);
            if (!p.traits().crypt() && m.play() != null && !CardRegistry.is(p, com.github.enerccio.vtes.cards.CardType.ALLY)) {
                try {
                    if (CardRegistry.is(p, com.github.enerccio.vtes.cards.CardType.POLITICAL_ACTION)) {
                        CardPlays.checkPolitical(p, m.play());
                    } else {
                        CardPlays.checkRunnable(p, m.play());
                    }
                } catch (Unsupported e) {
                    out.add("mode " + i + ": " + e.getMessage());
                }
            }
            for (Ir.Strike st : m.strikes()) {
                try {
                    Prims.check(st.play().effect());
                } catch (Unsupported e) {
                    out.add("strike: " + e.getMessage());
                }
            }
            for (Ir.StaticEffect s : m.statics()) {
                try {
                    Statics.check(s);
                } catch (Unsupported e) {
                    out.add(e.getMessage());
                }
            }
            for (Ir.Trigger t : m.triggers()) {
                try {
                    if (!Triggers.RAISED.contains(t.on().timing().name())) {
                        throw new Unsupported("trigger on " + t.on().timing().name());
                    }
                    Prims.check(t.body());
                } catch (Unsupported e) {
                    out.add(e.getMessage());
                }
            }
            for (Ir.Ability a : m.abilities()) {
                try {
                    Abilities.checkRunnable(a.play());
                } catch (Unsupported e) {
                    out.add("ability " + (a.label() == null ? "" : a.label()) + ": " + e.getMessage());
                }
            }
        }
        return out;
    }

    static Set<Integer> ids(Deck d) {
        Set<Integer> ids = new LinkedHashSet<>(d.crypt());
        ids.addAll(d.library());
        return ids;
    }

    @Test
    void preconsRunCompletely() throws IOException {
        for (String f : List.of("v5-toreador.txt", "v5-tremere.txt")) {
            for (int id : ids(FullGameTest.deck(f))) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                assertEquals(List.of(), missing(p), p.name());
            }
        }
    }

    @Test
    void milestoneTwoAndThreeDecksRunCompletely() throws IOException {
        for (String f : List.of(DeckTest.AGAITAS, DeckTest.BARONS, DeckTest.NEPHANDO)) {
            for (int id : ids(DeckTest.read(f).deck())) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                assertEquals(List.of(), missing(p), p.name());
            }
        }
    }

    @Test
    void milestoneFourDeckRunsCompletely() throws IOException {
        for (int id : ids(DeckTest.read(DeckTest.ARIKA).deck())) {
            Ir.CardProgram p = Scenario.REGISTRY.get(id);
            assertEquals(List.of(), missing(p), p.name());
        }
    }

    @Test
    void milestoneFiveDecksRunCompletely() throws IOException {
        for (String f : List.of(DeckTest.STANISLAVA, DeckTest.GANGREL)) {
            for (int id : ids(DeckTest.read(f).deck())) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                assertEquals(List.of(), missing(p), p.name());
            }
        }
    }

    @Test
    void milestoneSixDecksRunCompletely() throws IOException {
        for (String f : List.of(DeckTest.MAGEBABES, DeckTest.CAINE)) {
            for (int id : ids(DeckTest.read(f).deck())) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                assertEquals(List.of(), missing(p), p.name());
            }
        }
    }

    @Test
    void milestoneEightDecksRunCompletely() throws IOException {
        for (String f : List.of(DeckTest.SNAKES, DeckTest.ROSE)) {
            for (int id : ids(DeckTest.read(f).deck())) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                assertEquals(List.of(), missing(p), p.name());
            }
        }
    }

    @Test
    void milestoneNineDecksRunCompletely() throws IOException {
        for (String f : List.of(DeckTest.BEDLAM, DeckTest.DERANGED, DeckTest.SAULOT)) {
            for (int id : ids(DeckTest.read(f).deck())) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                assertEquals(List.of(), missing(p), p.name());
            }
        }
    }

    @Test
    void milestoneTenDeckRunsCompletely() throws IOException {
        for (int id : ids(DeckTest.read(DeckTest.UNNAMED).deck())) {
            Ir.CardProgram p = Scenario.REGISTRY.get(id);
            assertEquals(List.of(), missing(p), p.name());
        }
    }

    @Test
    void milestoneElevenDecksRunCompletely() throws IOException {
        for (String f : List.of(DeckTest.CARNA, DeckTest.FAKIR)) {
            for (int id : ids(DeckTest.read(f).deck())) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                assertEquals(List.of(), missing(p), p.name());
            }
        }
    }

    @Test
    void report() throws IOException {
        for (String f : List.of(DeckTest.AGAITAS, DeckTest.BARONS, DeckTest.NEPHANDO, DeckTest.ARIKA,
                DeckTest.STANISLAVA, DeckTest.GANGREL, DeckTest.MAGEBABES, DeckTest.CAINE, DeckTest.CLOWN,
                DeckTest.SNAKES, DeckTest.ROSE, DeckTest.BEDLAM, DeckTest.DERANGED, DeckTest.SAULOT, DeckTest.UNNAMED, DeckTest.CARNA, DeckTest.FAKIR)) {
            int runs = 0;
            List<String> lines = new ArrayList<>();
            Set<Integer> ids = ids(DeckTest.read(f).deck());
            for (int id : ids) {
                Ir.CardProgram p = Scenario.REGISTRY.get(id);
                List<String> m = missing(p);
                if (m.isEmpty()) {
                    runs++;
                } else {
                    lines.add("  " + p.name() + ": " + String.join("; ", m));
                }
            }
            System.out.println(f + ": " + runs + " of " + ids.size() + " cards run");
            lines.forEach(System.out::println);
        }
    }
}
