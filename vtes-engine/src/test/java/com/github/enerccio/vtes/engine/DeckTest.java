package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Deck lists in both formats, and games with the decks of Milestones 2 and 3 (VDB exports). */
class DeckTest {

    static final String AGAITAS = "Agaitas Takes a Learjet to the Slaughterhouse.txt";
    static final String BARONS = "Only Barons.txt";
    static final String NEPHANDO = "Nephando events V5.txt";
    static final String ARIKA = "Arika Turbo.txt";
    static final String STANISLAVA = "25th Anniversary (Stanislava).txt";
    static final String GANGREL = "Gangrel Anarch Toolbox.txt";
    static final String MAGEBABES = "Magebabes.txt";
    static final String CAINE = "Polish Caine Murderhobos.txt";
    static final String CLOWN = "Clown Car.txt";
    static final String SNAKES = "Unnamed with snakes.txt";
    static final String ROSE = "Taste of the bitter rose.txt";
    static final String BEDLAM = "Bedlam Asylum.txt";
    static final String DERANGED = "Deranged & Unchained.txt";
    static final String SAULOT = "Saulot for EC.txt";
    static final String UNNAMED = "unnamed.txt";
    static final String CARNA = "Carna with Guns.txt";
    static final String FAKIR = "fakir matador.txt";

    static Deck.Read read(String file) throws IOException {
        return Deck.read(Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks").resolve(file), Scenario.REGISTRY);
    }

    @Test
    void vdbListsReadAgainstTheScripts() throws IOException {
        for (String file : List.of(AGAITAS, BARONS, NEPHANDO, ARIKA, STANISLAVA, GANGREL, MAGEBABES, CAINE, CLOWN, SNAKES, ROSE, BEDLAM, DERANGED, SAULOT, UNNAMED)) {
            Deck.Read r = read(file);
            assertTrue(r.complete(), file + ": " + r.unknown());
            // the counts the list's own section headers give ("Library (66 cards)")
            String text = java.nio.file.Files.readString(Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks").resolve(file));
            assertEquals(count(text, "Crypt"), r.deck().crypt().size(), file);
            assertEquals(count(text, "Library"), r.deck().library().size(), file);
        }
        Deck agaitas = read(AGAITAS).deck();
        assertEquals(5, agaitas.crypt().stream().filter(id -> id == 200019).count(), "5x Agaitas");
        assertEquals(6, agaitas.library().stream().filter(id -> id == 101800).count(), "6x Slaughterhouse, The");
    }

    private static int count(String text, String section) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^" + section + " \\((\\d+) cards").matcher(text);
        assertTrue(m.find(), section);
        return Integer.parseInt(m.group(1));
    }

    @Test
    void preconListsReadTheSameEitherWay() throws IOException {
        Deck.Read r = read("v5-toreador.txt");
        assertTrue(r.complete(), r.unknown().toString());
        assertEquals(FullGameTest.deck("v5-toreador.txt"), r.deck());
    }

    @Test
    void unknownCardsAreNamed() {
        Deck.Read r = Deck.parse("x", List.of("Crypt (1 cards)", "1x Nobody At All   5 aus   Toreador:5", "Library (1 cards)",
                "1x No Such Card"), Scenario.REGISTRY);
        assertEquals(List.of("Nobody At All", "No Such Card"), r.unknown());
    }

    /**
     * The new decks' cards are scripted but mostly not run by the kernel yet: it leaves out what it can't run, so games
     * between random agents still run (to an oust, the turn limit, or the answer limit).
     */
    @Test
    void gamesWithTheNewDecksRun() throws IOException {
        List<String> files = List.of(AGAITAS, BARONS, NEPHANDO, ARIKA, "v5-toreador.txt");
        for (long seed = 1; seed <= 12; seed++) {
            String a = files.get((int) (seed % files.size()));
            String b = files.get((int) ((seed + 1) % files.size()));
            Game g = Game.start(Scenario.REGISTRY, List.of(read(a).deck(), read(b).deck()), seed);
            g.turnLimit(30);
            Agent[] agents = {FullGameTest.random(seed * 31), FullGameTest.random(seed * 37)};
            g.play(s -> agents[s], 20_000);
            assertTrue(g.over() || g.turnNumber() == 30 || g.answers().size() == 20_000, a + " vs " + b + ", seed " + seed);
        }
    }
}
