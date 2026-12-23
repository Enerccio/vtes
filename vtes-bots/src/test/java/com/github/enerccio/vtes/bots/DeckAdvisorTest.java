package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.Suggestions.Add;
import com.github.enerccio.vtes.bots.Suggestions.Against;
import com.github.enerccio.vtes.bots.Suggestions.Gap;
import com.github.enerccio.vtes.bots.Suggestions.Kind;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The archive of winning decks ({@link WinningDecks}) on small made-up ones, and what {@link DeckAdvisor} suggests from it. */
class DeckAdvisorTest {

    private static final CardRegistry REGISTRY = BotGamesTest.REGISTRY;
    private static final Deck TOREADOR = deck("v5-toreador.txt");
    private static final Deck TREMERE = deck("v5-tremere.txt");

    private static Deck deck(String file) {
        return TournamentTest.decks(List.of(file)).getFirst();
    }

    private static int id(String name) {
        return REGISTRY.byName(name).id();
    }

    /** The deck with other copies of some cards ("6 Telepathic Misdirection"). */
    private static Deck with(Deck deck, String... lines) {
        List<Integer> crypt = new ArrayList<>(deck.crypt());
        List<Integer> library = new ArrayList<>(deck.library());
        for (String l : lines) {
            String[] f = l.split(" ", 2);
            Ir.CardProgram p = REGISTRY.byName(f[1]);
            List<Integer> to = p.traits().crypt() ? crypt : library;
            to.removeIf(c -> c == p.id());
            to.addAll(Collections.nCopies(Integer.parseInt(f[0]), p.id()));
        }
        return new Deck(deck.name(), crypt, library);
    }

    /** An entry as the archive writes it. */
    private static String entry(Deck d, String name, String date) {
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        Stream.concat(d.crypt().stream(), d.library().stream()).forEach(c -> counts.merge(c, 1, Integer::sum));
        return "{\"id\":\"x\",\"name\":\"" + name + "\",\"cards\":[" + counts.entrySet().stream().map(e -> "{\"id\":" + e.getKey()
                + ",\"printed_name\":\"n\",\"count\":" + e.getValue() + ",\"kind\":\"Library\",\"types\":[\"Master\"]}").collect(Collectors.joining(","))
                + "],\"event\":{\"name\":\"An event\",\"date\":\"" + date + "\",\"country\":{\"code\":\"CZ\"}},\"player\":\"Somebody\",\"score\":null}";
    }

    private static WinningDecks read(String json) throws IOException {
        return WinningDecks.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), REGISTRY);
    }

    private static WinningDecks archive(Deck... decks) {
        try {
            List<String> entries = new ArrayList<>();
            for (Deck d : decks) {
                entries.add("\"" + entries.size() + "\":" + entry(d, "deck " + entries.size(), (2010 + entries.size()) + "-05-01"));
            }
            return read("{" + String.join(",", entries) + "}");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Deck[] times(int n, Deck d) {
        return Collections.nCopies(n, d).toArray(Deck[]::new);
    }

    private static Suggestions suggest(WinningDecks archive, Deck deck) {
        return new DeckAdvisor(REGISTRY, archive, List.of()).suggest(deck, null);
    }

    private static Add find(List<Add> of, String name) {
        return of.stream().filter(a -> a.card().name().equals(name)).findFirst().orElse(null);
    }

    private static Gap gap(Suggestions s, String what) {
        return s.gaps().stream().filter(g -> g.what().equals(what)).findFirst().orElse(null);
    }

    // ---- the archive --------------------------------------------------------------------------------------------------

    @Test
    void readsTheArchive() throws IOException {
        WinningDecks w = archive(TOREADOR, TREMERE);
        assertEquals(2, w.decks().size());
        assertEquals(0, w.passedOver());
        WinningDecks.Won d = w.decks().getFirst();
        assertEquals("deck 0", d.name());
        assertEquals("An event", d.event());
        assertEquals("2010-05-01", d.date());
        assertEquals(12, d.cryptCards().values().stream().mapToInt(x -> x).sum());
        assertEquals(TOREADOR.library().size(), d.librarySize());
        TOREADOR.library().forEach(c -> assertEquals(Collections.frequency(TOREADOR.library(), c), d.libraryCards().get(c)));
        assertEquals(1, w.playing(id("Art Museum")));
        assertEquals(0, w.playing(id("Raven Spy")));
    }

    /** The file is somebody else's: what doesn't read as a deck is passed over, and the rest is kept. */
    @Test
    void oddEntriesArePassedOver() throws IOException {
        String good = entry(TOREADOR, "good", "2020-01-01");
        WinningDecks w = read("{\"a\":null,\"b\":7,\"c\":[1,{\"cards\":[]}],\"d\":{},\"e\":{\"cards\":\"none\",\"event\":[]},\"f\":" + good
                + ",\"g\":{\"cards\":[{\"id\":100001,\"count\":4}],\"name\":{\"x\":1}}}");
        assertEquals(1, w.decks().size());
        assertEquals(6, w.passedOver());
        // cards nobody knows, odd counts and entries that are no card
        String odd = good.replace("\"cards\":[", "\"cards\":[null,5,[3],{},{\"id\":\"what\",\"count\":2},{\"id\":999999,\"count\":3},{\"id\":100001,\"count\":-2},"
                + "{\"id\":100001,\"count\":100000},{\"id\":{\"a\":1},\"count\":[2]},");
        w = read("[" + odd.replace("2020-01-01", "soon") + "]");
        assertEquals(TOREADOR.library().size(), w.decks().getFirst().librarySize());
        assertEquals("", w.decks().getFirst().date());
        assertThrows(IOException.class, () -> read("\"nothing\""));
        assertThrows(IOException.class, () -> read(""));
        assertThrows(IOException.class, () -> read("{\"a\":" + good));
        assertThrows(IOException.class, () -> read("<html>"));
    }

    @Test
    void likeness() {
        Map<Ir.CardProgram, Integer> toreador = DeckList.crypt(TOREADOR, REGISTRY);
        WinningDecks.Likeness same = WinningDecks.likeness(toreador, toreador);
        assertEquals(1, same.all(), 1e-9);
        WinningDecks.Likeness other = WinningDecks.likeness(toreador, DeckList.crypt(TREMERE, REGISTRY));
        assertEquals(0, other.cards());
        assertEquals(0, other.clans());
        assertTrue(other.disciplines() > 0 && other.disciplines() < 0.5, "both have Auspex: " + other);
        // the same clan with other vampires
        WinningDecks.Likeness clan = WinningDecks.likeness(toreador, DeckList.crypt(deck("nb-toreador.txt"), REGISTRY));
        assertEquals(1, clan.clans(), 1e-9);
        assertTrue(clan.all() > DeckAdvisor.SIMILAR && clan.all() < 1, "" + clan);
    }

    @Test
    void theMostAlikeComeFirst() {
        Deck near = with(TOREADOR, "0 Art Museum");
        WinningDecks w = archive(TREMERE, with(TOREADOR, "50 Villein"), near);
        List<WinningDecks.Similar> s = w.similar(DeckList.crypt(TOREADOR, REGISTRY), w.decks().getLast().libraryCards(), DeckAdvisor.SIMILAR, 40);
        assertEquals(List.of("deck 2", "deck 1"), s.stream().map(x -> x.deck().name()).toList(), "the same crypt, by the library");
        assertEquals(1, s.getFirst().library(), 1e-9);
    }

    // ---- the suggestions ----------------------------------------------------------------------------------------------

    /** Winners with the crypt of the deck that redirect bleeds, where the deck doesn't at all. */
    @Test
    void aGapAndWhatFillsIt() {
        Deck winner = with(TOREADOR, "6 Telepathic Misdirection", "3 Deflection", "0 Change of Target", "0 Art Museum");
        Suggestions s = suggest(archive(times(10, winner)), TOREADOR);
        assertEquals(Against.SIMILAR, s.compared().against());
        assertEquals(10, s.compared().decks());
        assertEquals(2010, s.compared().from());
        assertEquals(2019, s.compared().to());
        Gap g = gap(s, CardRoles.BOUNCE.text());
        assertNotNull(g, "" + s.gaps());
        assertEquals(Kind.ROLE, g.kind());
        assertEquals(0, g.has());
        assertTrue(g.reason().startsWith("None here; half of the 10 winning decks with a similar crypt have "), g.reason());
        Add a = find(g.cards(), "Telepathic Misdirection");
        assertEquals(10, a.decks());
        assertEquals(6, a.usual());
        assertTrue(a.vampires() > 3 && a.vampires() <= 12);
        assertTrue(a.reason().startsWith("in 10 of 10 decks, usually 6; "), a.reason());
        assertNotNull(a.out(), "the library is full enough for a swap");
        assertTrue(a.copies() <= Collections.frequency(TOREADOR.library(), a.out().id()));
        assertNull(find(g.cards(), "Deflection"), "no Toreador has Dominate");
        assertNull(find(s.together(), "Deflection"));
        assertEquals(10, find(s.together(), "Telepathic Misdirection").decks());
        assertTrue(s.cuts().stream().anyMatch(c -> c.card().name().equals("Change of Target") && c.everywhere() == 0), "" + s.cuts());
    }

    /** Only cards that could be put in: none that is banned, nobody can play, or breaks the group rule. */
    @Test
    void onlyWhatMayBePlayed() {
        Ir.CardProgram banned = REGISTRY.cards().stream().filter(p -> !p.traits().crypt() && DeckRules.banned(p.id())).findFirst().orElseThrow();
        List<Integer> library = new ArrayList<>(TOREADOR.library());
        library.add(banned.id());
        library.add(id("Academic Hunting Ground"));
        List<Integer> crypt = new ArrayList<>(TOREADOR.crypt());
        crypt.add(id("Anson")); // group 1
        Ir.CardProgram fits = REGISTRY.get(deck("nb-toreador.txt").crypt().getFirst()); // group 5 or 6
        crypt.add(fits.id());
        Suggestions s = suggest(archive(times(10, new Deck("winner", crypt, library))), TOREADOR);
        List<String> names = s.together().stream().map(a -> a.card().name()).toList();
        assertFalse(names.contains(banned.name()), "banned");
        assertFalse(names.contains("Academic Hunting Ground"), "for nobody");
        assertTrue(names.contains(fits.name()), "" + names);
        assertFalse(names.contains("Anson"), "group 1 beside 5 and 6");
    }

    /** What is said of the bundled decks holds for each of them, with and without an archive. */
    @Test
    void everySuggestionCanBePutIn() {
        List<Deck> all = TournamentTest.decks(List.of("Arika Turbo.txt", "Stanislava.txt", "Banu.txt", "Carna with Guns.txt", "Clown Car.txt", "Magebabes.txt",
                "Only Barons.txt", "John Wick multiact.txt", "v5-toreador.txt", "v5a-gangrel.txt", "nb-toreador.txt", "nb-ventrue.txt", "sw-lasombra.txt"));
        List<Deck> won = new ArrayList<>();
        all.forEach(d -> won.addAll(Collections.nCopies(3, d)));
        for (DeckAdvisor advisor : List.of(new DeckAdvisor(REGISTRY, archive(won.toArray(Deck[]::new)), List.of()), new DeckAdvisor(REGISTRY, null, all))) {
            for (Deck d : all) {
                Suggestions s = advisor.suggest(d, null);
                assertEquals(advisor.archive() ? Against.WINNERS : Against.BUNDLED, s.compared().against());
                assertEquals(List.of(), s.together(), "nothing is played together with a crypt when too few are like it");
                Stream.concat(s.gaps().stream().flatMap(g -> g.cards().stream()), s.together().stream()).forEach(a -> fits(d, a));
            }
        }
    }

    private static void fits(Deck d, Add a) {
        String what = d.name() + ": " + a;
        assertFalse(DeckRules.banned(a.card().id()), what);
        assertTrue(a.copies() > 0, what);
        List<Integer> library = new ArrayList<>(d.library());
        library.addAll(Collections.nCopies(a.copies(), a.card().id()));
        if (a.out() != null) {
            for (int i = 0; i < a.copies(); i++) {
                assertTrue(library.remove((Integer) a.out().id()), what);
            }
        }
        Deck after = new Deck(d.name(), d.crypt(), library);
        assertEquals(DeckRules.check(d, REGISTRY).size(), DeckRules.check(after, REGISTRY).size(), what);
        DeckAnalysis.Playable p = DeckAnalysis.of(after, REGISTRY).cards().stream().filter(x -> x.card() == a.card()).findFirst().orElseThrow();
        assertTrue(p.who() == DeckAnalysis.Who.ANYONE || p.vampires() > 0, what);
        assertEquals(a.vampires(), p.who() == DeckAnalysis.Who.ANYONE ? -1 : p.vampires(), what);
    }

    @Test
    void aCardForNobodyAndADisciplineForNothing() {
        Deck d = with(TOREADOR, "2 Deflection");
        Deck winner = with(TOREADOR, "6 Telepathic Misdirection", "2 Villein");
        Suggestions s = suggest(archive(times(10, winner)), d);
        Gap g = s.gaps().getFirst();
        assertEquals(Kind.UNPLAYABLE, g.kind());
        assertEquals("Deflection", g.out().name());
        assertTrue(g.reason().contains("Dominate"), g.reason());
        assertEquals("Telepathic Misdirection", g.cards().getFirst().card().name(), "it redirects bleeds too");
        assertEquals("Deflection", g.cards().getFirst().out().name());
        assertEquals(2, g.cards().getFirst().copies());
        Gap bounce = gap(s, CardRoles.BOUNCE.text());
        assertEquals(0, bounce.has(), "what nobody can play doesn't count");
        assertTrue(s.gaps().stream().noneMatch(x -> x.what().equals(Discipline.FORTITUDE.names().getLast())), "nobody uses Fortitude: nothing to miss");
    }

    @Test
    void onlyFreeCards() {
        Deck winner = with(TOREADOR, "6 Telepathic Misdirection", "3 Eyes of Argus");
        DeckAdvisor a = new DeckAdvisor(REGISTRY, archive(times(10, winner)), List.of());
        int argus = id("Eyes of Argus");
        Suggestions s = a.suggest(TOREADOR, c -> c == argus ? 1 : 0);
        assertEquals(List.of("Eyes of Argus"), s.together().stream().map(x -> x.card().name()).toList());
        assertEquals(1, s.together().getFirst().copies());
        s.gaps().forEach(g -> g.cards().forEach(x -> assertEquals(argus, x.card().id())));
    }

    /** The deck itself, and copies of it, say nothing about it; too few others say nothing at all. */
    @Test
    void theSameDeckAndTooFewOthers() {
        Suggestions s = suggest(archive(times(10, TOREADOR)), TOREADOR);
        assertEquals(Against.WINNERS, s.compared().against());
        s = suggest(archive(times(3, TREMERE)), TOREADOR);
        assertEquals(Against.BUNDLED, s.compared().against());
        assertEquals(List.of(), s.gaps());
        Deck empty = new Deck("empty", List.of(), List.of());
        s = suggest(archive(times(10, TREMERE)), empty);
        assertEquals(List.of(), s.cuts());
    }

    /** An unfinished deck gets cards without giving any. */
    @Test
    void roomInTheLibrary() {
        Deck begun = new Deck("begun", TOREADOR.crypt(), TOREADOR.library().subList(0, 30));
        Suggestions s = suggest(archive(times(10, with(TOREADOR, "6 Telepathic Misdirection"))), begun);
        assertNull(find(s.together(), "Telepathic Misdirection").out());
        assertEquals(6, find(s.together(), "Telepathic Misdirection").copies());
        assertTrue(s.gaps().stream().allMatch(g -> g.has() < g.low()), "not finished is not too much of anything");
    }
}
