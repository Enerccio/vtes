package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.DeckAnalysis.Playable;
import com.github.enerccio.vtes.bots.DeckAnalysis.Who;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckGenerator;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The numbers of a deck ({@link DeckAnalysis}): bundled decks counted by hand, and who can play what against the engine itself. */
class DeckAnalysisTest {

    private static final CardRegistry REGISTRY = BotGamesTest.REGISTRY;

    private static DeckAnalysis bundled(String file) {
        return DeckAnalysis.of(TournamentTest.decks(List.of(file)).getFirst(), REGISTRY);
    }

    /** A deck of cards named "4 Dominate"; what is a crypt card goes there. */
    private static DeckAnalysis deck(String... lines) {
        List<Integer> crypt = new ArrayList<>();
        List<Integer> library = new ArrayList<>();
        for (String l : lines) {
            String[] f = l.split(" ", 2);
            Ir.CardProgram p = REGISTRY.byName(f[1]);
            (p.traits().crypt() ? crypt : library).addAll(Collections.nCopies(Integer.parseInt(f[0]), p.id()));
        }
        return DeckAnalysis.of(new Deck("test", crypt, library), REGISTRY);
    }

    private static Playable card(DeckAnalysis a, String name) {
        return a.cards().stream().filter(p -> p.card().name().equals(name)).findFirst().orElseThrow();
    }

    private static void vampires(int n, Playable p) {
        assertEquals(n, p.vampires(), p.card().name());
    }

    private static DeckAnalysis.DisciplineUse discipline(DeckAnalysis a, Discipline d) {
        return a.disciplines().stream().filter(u -> u.discipline() == d).findFirst().orElseThrow();
    }

    /** "unnamed": 6 The unnamed (10, CEL DAI OBF PRE PRO), 6 The Horde (3, dai obf pre); both Baali, group 6, infernal. */
    @Test
    void unnamed() {
        DeckAnalysis a = bundled("unnamed.txt");
        DeckAnalysis.Crypt c = a.crypt();
        assertEquals(12, c.size());
        assertEquals(6.5, c.average());
        assertEquals(12, c.least());
        assertEquals(40, c.most());
        assertEquals(Map.of(3, 6, 10, 6), c.capacities());
        assertEquals(Set.of("6"), c.groups());
        assertEquals(Map.of("Baali", 12), c.clans());
        assertEquals(Map.of("Independent", 12), c.sects());
        assertEquals(0, c.votes());
        // one of 6 among 4 of 12: 1 - (6*5*4*3)/(12*11*10*9)
        assertEquals(1 - 360 / 11880.0, c.openingUpTo(3), 1e-12);
        assertEquals(1, c.openingUpTo(10));

        assertEquals(90, a.library().size());
        DeckAnalysis.OfType masters = a.library().types().getFirst();
        assertEquals("Master", masters.type());
        assertEquals(20, masters.cards());
        assertEquals(20 / 90.0, masters.share());
        assertEquals(10, a.library().trifles());

        DeckAnalysis.DisciplineUse pre = discipline(a, Discipline.PRESENCE);
        assertEquals(12, pre.vampires());
        assertEquals(6, pre.superior());
        DeckAnalysis.DisciplineUse pro = discipline(a, Discipline.PROTEAN);
        assertEquals(14, pro.cards()); // 8 Instantaneous Transformation, 4 Form of Mist, 2 Homunculus
        assertEquals(6, pro.vampires());
        assertEquals(1 - 360 / 11880.0, pro.opening(), 1e-12);
        assertEquals(12, discipline(a, Discipline.MALEFICIA).cards()); // 6 Evil Eye, 6 Psalm of the Damned
        assertEquals(0, discipline(a, Discipline.MALEFICIA).vampires());

        Playable flurry = card(a, "Flurry of Action"); // [cel] and [CEL]
        assertEquals(Who.SOME, flurry.who());
        vampires(6, flurry);
        assertEquals(List.of("cel", "CEL"), flurry.players().values().iterator().next());
        Playable eye = card(a, "Evil Eye"); // [mal]: only the 9 copies of Maleficia give it
        assertEquals(Who.HELPED, eye.who());
        assertEquals("Maleficia", eye.missing());
        assertEquals(List.of("Maleficia"), eye.helpers());
        assertEquals(12, eye.later());
        assertEquals(List.of(), a.cards(Who.NOBODY));
        assertEquals(List.of(), a.cards(Who.UNJUDGED));
    }

    /** New Blood Ventrue: six vampires, three of them princes, and 49 cards. */
    @Test
    void newBloodVentrue() {
        DeckAnalysis a = bundled("nb-ventrue.txt");
        assertEquals(6, a.crypt().size());
        assertEquals(Map.of("prince", 3), a.crypt().titles());
        assertEquals(6, a.crypt().votes());
        Playable second = card(a, "Second Tradition: Domain");
        vampires(3, second);
        assertEquals("prince or justicar", second.missing());
        assertEquals(1, second.opening()); // four of six vampires: one of the three is always there
        assertTrue(a.asks().stream().anyMatch(x -> x.what().equals("prince or justicar") && x.vampires() == 3));
        // 4 Deflection among 49: not in 7 cards 45*44*43*42*41*40*39 / (49*48*47*46*45*44*43)
        assertEquals(1 - 42.0 * 41 * 40 * 39 / (49.0 * 48 * 47 * 46), a.library().opening(4), 1e-12);
        assertEquals(Map.of("Deflection", 4), names(a, CardRoles.BOUNCE));
        assertEquals(Map.of("Wake with Evening's Freshness", 3, "Second Tradition: Domain", 2), names(a, CardRoles.WAKE));
        assertEquals(Who.ANYONE, card(a, "Dominate").who());
        assertEquals(Who.ANYONE, card(a, "Wake with Evening's Freshness").who());
    }

    private static Map<String, Integer> names(DeckAnalysis a, CardRoles role) {
        Map<String, Integer> out = new TreeMap<>();
        a.roles().getOrDefault(role, Map.of()).forEach((p, n) -> out.put(p.name(), n));
        return out;
    }

    /** A tournament deck of Akunanse and three Anarch Converts: only a converted vampire can use its four Deep Ecology. */
    @Test
    void anarchByConversion() {
        DeckAnalysis a = bundled("fakir matador.txt");
        assertEquals(6, a.crypt().least());
        assertEquals(39, a.crypt().most());
        assertEquals(Set.of("4", "5", "ANY"), a.crypt().groups());
        Playable deep = card(a, "Deep Ecology");
        assertEquals(Who.HELPED, deep.who());
        assertEquals("Anarch", deep.missing());
        assertEquals(List.of("becoming Anarch", "Anarch Convert"), deep.helpers());
        // Matasuntha (5 copies, Independent) is not Anarch yet; the three barons are
        Playable vigil = card(bundled("Matasunda.txt"), "Deep Ecology");
        assertEquals(Who.FEW, vigil.who());
        assertEquals(3, vigil.vampires());
        assertEquals(5, vigil.later());
    }

    /** What the deck itself gives counts, and only what it gives. */
    @Test
    void helpFromTheDeck() {
        // Madison: Camarilla Ventrue, DOM FOR PRE, no title
        DeckAnalysis a = deck("4 Madison", "2 Second Tradition: Domain", "1 Praxis Seizure: Paris", "2 Entombment", "1 Obtenebration",
                "3 Magic of the Smith", "2 Alamut", "1 Deep Ecology", "1 Make the Misere", "1 Cardinal Sin: Failure of Mission");
        Playable second = card(a, "Second Tradition: Domain");
        assertEquals(Who.HELPED, second.who());
        assertEquals(List.of("Praxis Seizure: Paris"), second.helpers());
        assertEquals(List.of("Obtenebration"), card(a, "Entombment").helpers());
        assertEquals(Who.NOBODY, card(a, "Magic of the Smith").who());
        assertEquals("Blood Sorcery", card(a, "Magic of the Smith").missing());
        assertEquals(Who.NOBODY, card(a, "Alamut").who());
        assertEquals("Banu Haqim", card(a, "Alamut").missing());
        // [for] is hers, so turning Anarch is enough; for the other one she has none of the Disciplines
        assertEquals(List.of("becoming Anarch"), card(a, "Deep Ecology").helpers());
        assertEquals(Who.NOBODY, card(a, "Make the Misere").who());
        assertEquals(Who.NOBODY, card(a, "Cardinal Sin: Failure of Mission").who());
        // a Praxis Seizure needs a Camarilla vampire: with none it helps nobody
        assertEquals(Who.NOBODY, card(deck("4 Dolie", "2 Second Tradition: Domain", "1 Praxis Seizure: Paris"), "Second Tradition: Domain").who());
    }

    /** A Sabbat vampire with no path on it takes one for 1 blood: Polish Caine Murderhobos are twelve Nosferatu antitribu. */
    @Test
    void paths() {
        DeckAnalysis a = bundled("Polish Caine Murderhobos.txt");
        vampires(12, card(a, "Soulgrinder"));
        assertEquals(List.of(), a.cards(Who.NOBODY));
        assertEquals(Who.NOBODY, card(deck("4 Madison", "4 Abuse of Power"), "Abuse of Power").who());
    }

    /** Any deck can be counted: an empty one, one with no crypt. */
    @Test
    void unfinishedDecks() {
        DeckAnalysis empty = deck();
        assertEquals(0, empty.crypt().average());
        assertEquals(0, empty.crypt().openingUpTo(11));
        DeckAnalysis a = deck("4 Govern the Unaligned");
        assertEquals(Who.UNJUDGED, a.cards().getFirst().who());
        assertEquals(1, a.library().opening(4));
    }

    /** Of the decks people play, only a collection of promos has cards for nobody; every other flag has a way out. */
    @Test
    void bundledHaveNothingUnplayable() throws IOException {
        Map<String, Set<String>> nobody = new TreeMap<>();
        for (Deck d : bundledDecks()) {
            DeckAnalysis a = DeckAnalysis.of(d, REGISTRY);
            assertEquals(List.of(), a.cards(Who.UNJUDGED), d.name());
            a.cards(Who.NOBODY).forEach(p -> nobody.computeIfAbsent(d.name(), k -> new TreeSet<>()).add(p.card().name()));
            assertEquals(d.library().size(), a.library().types().stream().mapToInt(DeckAnalysis.OfType::cards).sum(), d.name());
        }
        assertEquals(Map.of("25th Anniversary (Stanislava).txt", Set.of("Alamut", "Black Metamorphosis", "Camarilla Vitae Slave", "Entombment",
                "Femur of Toomler", "Form of Corruption", "Khobar Towers, Al-Khubar")), nobody);
    }

    private static List<Deck> bundledDecks() throws IOException {
        Path index = Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks/index.txt");
        return TournamentTest.decks(Files.readAllLines(index).stream().filter(f -> f.endsWith(".txt")).toList());
    }

    /**
     * Against the engine: whenever it offers a card from hand to a vampire of the deck's own crypt that stands as printed (no card on
     * it, its own title, sect and capacity), the analysis has that vampire among the card's players. Random decks of every card there
     * is, and the bundled ones. More by hand: {@code -Dtest=DeckAnalysisTest#theEngineAgrees -Dfit.games=150}.
     */
    @Test
    void theEngineAgrees() throws IOException {
        Map<Integer, Double> crypt = new LinkedHashMap<>();
        Map<Integer, Double> library = new LinkedHashMap<>();
        REGISTRY.cards().forEach(p -> (p.traits().crypt() ? crypt : library).put(p.id(), 1.0));
        DeckGenerator.Pool pool = new DeckGenerator.Pool(crypt, library);
        DeckGenerator generator = new DeckGenerator(REGISTRY);
        List<Deck> bundled = bundledDecks();
        Set<String> wrong = new TreeSet<>();
        int[] offers = new int[1];
        int games = Integer.getInteger("fit.games", 16);
        for (int seed = 1; seed <= games; seed++) {
            List<Deck> decks = new ArrayList<>();
            List<Map<Integer, Playable>> cards = new ArrayList<>();
            Agent[] bots = new Agent[4];
            for (int i = 0; i < bots.length; i++) {
                Deck d = seed % 2 == 0 ? bundled.get((seed * 2 + i) % bundled.size())
                        : generator.generate(pool, seed % 4 == 1 ? DeckGenerator.Mode.COHERENT : DeckGenerator.Mode.RANDOM, seed * 131L + i);
                decks.add(d);
                Map<Integer, Playable> of = new HashMap<>();
                DeckAnalysis.of(d, REGISTRY).cards().forEach(p -> of.put(p.card().id(), p));
                cards.add(of);
                RuleBot bot = new RuleBot(seed * 31L + i);
                bots[i] = (v, q) -> {
                    offers[0] += check(v, q, d, of, wrong);
                    return bot.choose(v, q);
                };
            }
            Game g = Game.start(REGISTRY, decks, seed);
            g.turnLimit(60);
            g.play(s -> bots[s], 100_000);
        }
        assertEquals(Set.of(), wrong);
        assertTrue(offers[0] > 10 * games, "only " + offers[0] + " offers");
    }

    /** @return how many offers it looked at */
    private static int check(PlayerView v, Question q, Deck deck, Map<Integer, Playable> cards, Set<String> wrong) {
        int n = 0;
        for (Question.Option o : q.options()) {
            String[] f = o.id().split(":"); // play:card:mode:minion
            if (!f[0].equals("play") || Integer.parseInt(f[3]) < 0 || !v.hand().contains(Integer.parseInt(f[1]))) {
                continue;
            }
            int minion = Integer.parseInt(f[3]);
            Ir.CardProgram vampire = v.program(minion);
            Playable card = cards.get(v.program(Integer.parseInt(f[1])).id());
            PlayerView.MinionInfo now = v.minion(minion);
            Ir.Traits t = vampire.traits();
            if (card == null || !deck.crypt().contains(vampire.id()) || !v.card(minion).attached().isEmpty() || !now.vampire()
                    || t.capacity() != now.capacity() || !String.valueOf(t.sect()).equals(now.sect()) || t.title() == null != (now.title() == null)) {
                continue;
            }
            n++;
            if (card.who() != Who.ANYONE && !card.players().containsKey(vampire)) {
                wrong.add(card.card().name() + " by " + vampire.name() + ", " + card.who() + " for want of " + card.missing());
            }
        }
        return n;
    }
}
