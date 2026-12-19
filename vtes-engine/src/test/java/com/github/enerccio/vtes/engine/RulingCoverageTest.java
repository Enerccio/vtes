package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Rulings;
import com.github.enerccio.vtes.scripts.CardScriptSources;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Every official ruling on the Milestone 1 cards (the two V5 precons) and the Milestone 2 to 5 decks has an annotation
 * in {@code rulings-coverage.yaml}
 * (docs/design.md, Rulings storage): tested by named scenarios, an engine convention, not testable (with why, and the
 * cards it needs), or still to do. An annotation is linked to its ruling by the card or group and a hash of the ruling's
 * text, so a changed upstream ruling shows up as stale.
 */
class RulingCoverageTest {

    static final List<String> DECKS = List.of("v5-toreador.txt", "v5-tremere.txt", "sw-brujah-antitribu.txt",
            "sw-lasombra.txt", "sw-tzimisce.txt", "sw-ventrue-antitribu.txt");
    /** Decks of later milestones whose rulings are annotated too (VDB lists, read against the scripts). */
    static final List<String> VDB_DECKS = List.of(DeckTest.AGAITAS, DeckTest.BARONS, DeckTest.NEPHANDO, DeckTest.ARIKA,
            DeckTest.STANISLAVA, DeckTest.GANGREL, DeckTest.MAGEBABES, DeckTest.CAINE, DeckTest.CLOWN,
            DeckTest.SNAKES, DeckTest.ROSE, DeckTest.BEDLAM, DeckTest.DERANGED, DeckTest.SAULOT,
            DeckTest.UNNAMED, DeckTest.CARNA, DeckTest.FAKIR);
    static final Set<String> STATUSES = Set.of("tested", "convention", "not-testable", "todo");
    static final Pattern SCRIPT_ID = Pattern.compile("(?:library|crypt)/(\\d+)-");

    /** One ruling to cover: on a card ({@code 100236}) or a group ({@code G00106}), once even if several cards share it. */
    record Required(String on, String hash, String text, List<String> references, String card) {
    }

    static Path root() {
        return Path.of(System.getProperty("vtes.root", ".."));
    }

    static String hash(String text) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest(text.replaceAll("\\s+", " ").trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<Integer, String> deckCards() throws IOException {
        Map<Integer, String> ids = new LinkedHashMap<>();
        for (String deck : DECKS) {
            for (String line : Files.readAllLines(root().resolve("data/decks").resolve(deck))) {
                String[] p = line.split("\t");
                if (p.length >= 3 && p[1].matches("\\d+")) {
                    ids.put(Integer.parseInt(p[1]), p[2]);
                }
            }
        }
        for (String deck : VDB_DECKS) {
            Deck d = DeckTest.read(deck).deck();
            for (int id : RunnableCardsTest.ids(d)) {
                ids.putIfAbsent(id, Scenario.REGISTRY.get(id).name());
            }
        }
        // the sets ported whole so far: the Jyhad crypt, the cards the VTES set added to Jyhad's, the Dark Sovereigns crypt
        for (com.github.enerccio.vtes.cards.Card c : JyhadCryptTest.jyhad(true)) {
            ids.putIfAbsent(c.id(), c.name());
        }
        for (com.github.enerccio.vtes.cards.Card c : DarkSovereignsTest.ds(true)) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // the Dark Sovereigns library, card by card: the cards scripted so far
        for (com.github.enerccio.vtes.cards.Card c : DarkSovereignsTest.ds(false)) {
            if (Scenario.REGISTRY.find(c.id()).isPresent()) {
                ids.putIfAbsent(c.id(), c.name());
            }
        }
        // Ancient Hearts, crypt and library
        for (boolean crypt : new boolean[] {true, false}) {
            for (com.github.enerccio.vtes.cards.Card c : AncientHeartsTest.ah(crypt)) {
                ids.putIfAbsent(c.id(), c.name());
            }
        }
        // Sabbat, crypt and library
        for (boolean crypt : new boolean[] {true, false}) {
            for (com.github.enerccio.vtes.cards.Card c : SabbatTest.sabbat(crypt)) {
                ids.putIfAbsent(c.id(), c.name());
            }
        }
        // Sabbat War, the whole set
        for (com.github.enerccio.vtes.cards.Card c : SabbatWarTest.sw()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Final Nights, the whole set
        for (com.github.enerccio.vtes.cards.Card c : FinalNightsTest.fn()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Bloodlines and its promos, the whole set
        for (com.github.enerccio.vtes.cards.Card c : BloodlinesTest.bl()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Camarilla Edition and its 2002 promos, the whole set
        for (com.github.enerccio.vtes.cards.Card c : CamarillaEditionTest.ce()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Anarchs and its promos, the whole set
        for (com.github.enerccio.vtes.cards.Card c : AnarchsTest.an()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Black Hand and its promo, the whole set
        for (com.github.enerccio.vtes.cards.Card c : BlackHandTest.bh()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Gehenna and the promos of early 2004, the whole set
        for (com.github.enerccio.vtes.cards.Card c : GehennaTest.gehenna()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Tenth Anniversary and the promos of late 2004 and January 2005, the whole set
        for (com.github.enerccio.vtes.cards.Card c : TenthAnniversaryTest.tenth()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Kindred Most Wanted, the whole set
        for (com.github.enerccio.vtes.cards.Card c : KindredMostWantedTest.kmw()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Legacies of Blood and the promos of 2005, the whole set
        for (com.github.enerccio.vtes.cards.Card c : LegaciesOfBloodTest.lob()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Nights of Reckoning and the promos of early 2006, the whole set
        for (com.github.enerccio.vtes.cards.Card c : NightsOfReckoningTest.nor()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Third Edition and the promos of 2006 after it, the whole set
        for (com.github.enerccio.vtes.cards.Card c : ThirdEditionTest.third()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Sword of Caine and the promo of January 2007, the whole set
        for (com.github.enerccio.vtes.cards.Card c : SwordOfCaineTest.soc()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Lords of the Night and the promos of June 2007, the whole set
        for (com.github.enerccio.vtes.cards.Card c : LordsOfTheNightTest.lotn()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Twilight Rebellion, Blood Shadowed Court and the promos of February 2008, the whole set
        for (com.github.enerccio.vtes.cards.Card c : TwilightRebellionTest.tr()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Keepers of Tradition and the promos of August to November 2008, the whole set
        for (com.github.enerccio.vtes.cards.Card c : KeepersOfTraditionTest.kot()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Ebony Kingdom and the promos of April 2009, the whole set
        for (com.github.enerccio.vtes.cards.Card c : EbonyKingdomTest.ek()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Heirs to the Blood and the storyline promos of May 2010, the whole set
        for (com.github.enerccio.vtes.cards.Card c : HeirsToTheBloodTest.httb()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Danse Macabre, the whole set
        for (com.github.enerccio.vtes.cards.Card c : DanseMacabreTest.dm()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // The Unaligned and its storyline promos of February 2015, Anarch Unbound and Anthology, the whole sets
        for (com.github.enerccio.vtes.cards.Card c : TheUnalignedTest.theUnaligned()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        for (com.github.enerccio.vtes.cards.Card c : AnarchUnboundTest.anarchUnbound()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        for (com.github.enerccio.vtes.cards.Card c : AnthologyTest.anthology()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Lost Kindred, the whole set
        for (com.github.enerccio.vtes.cards.Card c : LostKindredTest.lostKindred()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Sabbat Preconstructed and the promos up to the 2020 Promo Pack 2, the whole set
        for (com.github.enerccio.vtes.cards.Card c : SabbatPreconstructedTest.sabbatPreconstructed()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Fifth Edition, Fifth Edition: Anarch and New Blood, with the promos of 2020 and 2021, the whole sets
        for (com.github.enerccio.vtes.cards.Card c : FifthEditionTest.fifthEdition()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        for (com.github.enerccio.vtes.cards.Card c : FifthEditionAnarchTest.fifthEditionAnarch()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        for (com.github.enerccio.vtes.cards.Card c : NewBloodTest.newBlood()) {
            ids.putIfAbsent(c.id(), c.name());
        }
        // Fall of London, New Blood II, Fifth Edition (Companion), Thirtieth Anniversary, New Blood III, Sabbat V5 and the
        // promos ported with them (Lambach and Legion among them)
        for (String set : List.of("FoL", "NB2", "V5C", "30th", "NB3", "SV5")) {
            for (com.github.enerccio.vtes.cards.Card c : FallOfLondonTest.cards(set)) {
                ids.putIfAbsent(c.id(), c.name());
            }
        }
        for (int id : FallOfLondonTest.PROMOS) {
            ids.putIfAbsent(id, Scenario.REGISTRY.get(id).name());
        }
        for (int id : new int[]{100618, 101031, 101500, 101740}) {
            ids.putIfAbsent(id, Scenario.REGISTRY.get(id).name());
        }
        return ids;
    }

    static Map<String, Required> required() throws IOException {
        Rulings rulings = Rulings.load(root());
        Map<String, Required> out = new LinkedHashMap<>();
        for (Map.Entry<Integer, String> c : deckCards().entrySet()) {
            for (Rulings.Ruling r : rulings.forCard(c.getKey())) {
                String on = r.group() == null ? String.valueOf(c.getKey()) : r.group().substring(0, r.group().indexOf('|'));
                Required q = new Required(on, hash(r.text()), r.text().replaceAll("\\s+", " "), r.references(),
                        c.getValue());
                out.putIfAbsent(on + " " + q.hash(), q);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> annotations() throws IOException {
        try (InputStream in = RulingCoverageTest.class.getResourceAsStream("/rulings-coverage.yaml")) {
            if (in == null) {
                return List.of();
            }
            Object o = new Yaml().load(in);
            return o == null ? List.of() : (List<Map<String, Object>>) o;
        }
    }

    static Set<Integer> scripted() {
        Set<Integer> ids = new TreeSet<>();
        for (String path : CardScriptSources.load().keySet()) {
            Matcher m = SCRIPT_ID.matcher(path);
            if (m.lookingAt()) {
                ids.add(Integer.parseInt(m.group(1)));
            }
        }
        return ids;
    }

    /** {@code CombatTest.majestyEndsCombatFirst}: a test method in this package, not disabled. */
    static String scenarioProblem(String name) {
        int dot = name.indexOf('.');
        if (dot < 0) {
            return "not Class.method";
        }
        try {
            Class<?> c = Class.forName(RulingCoverageTest.class.getPackageName() + "." + name.substring(0, dot));
            Method m = c.getDeclaredMethod(name.substring(dot + 1));
            if (!m.isAnnotationPresent(Test.class)) {
                return "not a @Test";
            }
            if (m.isAnnotationPresent(Disabled.class)) {
                return "disabled";
            }
            return null;
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            return "no such test";
        }
    }

    @Test
    void everyCoveredRulingIsAnnotated() throws IOException {
        Map<String, Required> required = required();
        List<String> problems = new ArrayList<>();
        Set<String> seen = new TreeSet<>();
        Set<Integer> scripted = scripted();
        Set<String> conventions = new TreeSet<>();
        Matcher cm = Pattern.compile("### (ENGINE-CONV-\\d{3})").matcher(Files.readString(root().resolve("docs/design.md")));
        while (cm.find()) {
            conventions.add(cm.group(1));
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map<String, Object> a : annotations()) {
            String key = a.get("ruling_of") + " " + a.get("hash");
            String where = "annotation " + key + " (" + a.get("ref") + ")";
            Required r = required.get(key);
            if (r == null) {
                problems.add(where + ": no such ruling on a card of the covered decks (stale: the ruling text changed?)");
                continue;
            }
            if (!seen.add(key)) {
                problems.add(where + ": annotated twice");
            }
            if (!r.references().contains(String.valueOf(a.get("ref")))) {
                problems.add(where + ": ref is not one of " + r.references());
            }
            String status = String.valueOf(a.get("status"));
            counts.merge(status, 1, Integer::sum);
            List<?> scenarios = a.get("scenarios") instanceof List<?> l ? l : List.of();
            for (Object s : scenarios) {
                String p = scenarioProblem(String.valueOf(s));
                if (p != null) {
                    problems.add(where + ": scenario " + s + ": " + p);
                }
            }
            switch (status) {
                case "tested" -> {
                    if (scenarios.isEmpty()) {
                        problems.add(where + ": tested needs scenarios");
                    }
                }
                case "convention" -> {
                    if (!conventions.contains(String.valueOf(a.get("convention")))) {
                        problems.add(where + ": convention needs an ENGINE-CONV-NNN of docs/design.md");
                    }
                }
                case "not-testable" -> {
                    if (a.get("why") == null) {
                        problems.add(where + ": not-testable needs why");
                    }
                    List<?> needs = a.get("needs") instanceof List<?> l ? l : List.of();
                    if (!needs.isEmpty() && needs.stream().allMatch(n -> scripted.contains(((Number) n).intValue()))) {
                        problems.add(where + ": the cards it needs " + needs + " are scripted now: write the scenario");
                    }
                }
                case "todo" -> {
                    if (a.get("why") == null) {
                        problems.add(where + ": todo needs why (what it waits for)");
                    }
                }
                default -> problems.add(where + ": status must be one of " + STATUSES);
            }
        }
        StringBuilder missing = new StringBuilder();
        for (Map.Entry<String, Required> e : required.entrySet()) {
            if (!seen.contains(e.getKey())) {
                Required r = e.getValue();
                missing.append("- ruling_of: ").append(r.on())
                        .append("  # ").append(r.card()).append(": ").append(r.text()).append('\n')
                        .append("  ref: ").append(r.references().isEmpty() ? "?" : r.references().getFirst()).append('\n')
                        .append("  hash: \"").append(r.hash()).append("\"\n")
                        .append("  status: todo\n");
            }
        }
        if (!missing.isEmpty()) {
            problems.add("rulings with no annotation:\n" + missing);
        }
        System.out.println("Rulings of the covered decks: " + required.size() + " " + counts);
        if (!problems.isEmpty()) {
            fail(String.join("\n", problems));
        }
        assertTrue(seen.size() == required.size());
    }
}
