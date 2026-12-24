package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static com.github.enerccio.vtes.dsl.TestData.card;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The checker has to reject a wrong script with a message that points at the problem. */
class CompilerErrorsTest {

    static final int MISDIRECTION = 101225;

    private static String errors(String source) {
        return TestData.compile(source).errors().stream().map(Diagnostic::toString).collect(Collectors.joining("\n"));
    }

    private static void assertError(String source, String expected) {
        String errors = errors(source);
        assertTrue(errors.contains(expected), "expected an error containing \"" + expected + "\", got:\n" + errors);
    }

    @Test
    void syntaxErrorsHavePositions() {
        assertError("card 101225 \"Misdirection\" {\n  target m minion\n}", "test.vtes:2:");
    }

    @Test
    void syntaxErrorsAreToldInWords() {
        assertError("card 101225 \"Misdirection\" {\n  traits {\n    requires: 1\n  }\n}", "'requires' does not belong here");
        assertError("card 101225 \"Misdirection\" {\n  traits {\n    type: [ACTION\n  }\n}", "something begins here that has no end");
        assertError("card 101225 \"Misdirection\" {", "the script ends too early");
        String all = errors("card 101225 \"Misdirection\" {\n  traits {\n    requires: 1\n");
        assertFalse(all.contains("extraneous") || all.contains("mismatched") || all.contains("token recognition"), all);
    }

    @Test
    void aCorrectScriptHasNoErrors() {
        assertEquals("", errors(card(MISDIRECTION, "target m: minion effect { lock(m) }")));
    }

    @Test
    void actionTargetsAreDirectedAtAMethuselah() {
        String ok = "mode [dem] { act bleed directed at m: methuselah where m != you }\n"
                + "mode [DEM] { act bleed directed at m: methuselah where m != you { bleed(+1) } }";
        assertEquals("", errors(card(101055, ok)));
        assertError(card(101055, "mode [dem] { act bleed undirected at m: methuselah } mode [DEM] { act bleed directed }"),
                "only a directed action has a target Methuselah");
        assertError(card(101055, "mode [dem] { act bleed directed at v: vampire } mode [DEM] { act bleed directed }"),
                "an action is directed at a methuselah, not a vampire");
    }

    @Test
    void abilitiesInsideAStrikeComeBeforeStrikesAreChosen() {
        assertError(card(100001, "tags weapon, gun strike { range ranged effect { damage(opponent, 2) }\n"
                        + "ability { when combat effect { maneuver() } } }"),
                "an ability inside a strike chooses the strike");
    }

    @Test
    void alliesPlayBasicDisciplineCardsAsAVampire() {
        int thug = 100821; // Ghouled Street Thug: basic Potence as a 2-capacity vampire
        assertEquals("", errors(card(thug, "tags unique static { play_as_vampire(this, [pot], capacity: 2) }")));
        assertEquals("", errors(card(102128, // Vivienne Géroux: Celerity and/or Fortitude as an Anarch vampire
                "tags unique static { play_as_vampire(this, [cel], sect: Anarch); play_as_vampire(this, [for], sect: Anarch) }")));
        assertError(card(thug, "tags unique static { play_as_vampire(this, [POT], capacity: 2) }"), "plays cards requiring the basic level");
    }

    @Test
    void anotherMethuselahDecides() {
        int awakening = 100073; // Antediluvian Awakening: "that Methuselah burns 1 pool unless they burn a vampire"
        assertEquals("", errors(card(awakening, "tags unique on unlock_phase(any: true) { either by turn_player "
                + "{ burn_pool(turn_player, 1) } or { burn(self) } may by turn_player { gain_pool(turn_player, 1) } }")));
        assertError(card(awakening, "tags unique on unlock_phase(any: true) { may by 3 { gain_pool(you, 1) } }"),
                "by: expected methuselah");
    }

    @Test
    void aCostOfXBindsX() {
        int wrench = 101239; // Monkey Wrench: blood cost X, "+X bleed (limited). X must be 1, 2 or 3."
        assertEquals("", errors(card(wrench, "tags limited requires X >= 1 and X <= 3 effect { bleed(X) }")));
        assertError(card(MISDIRECTION, "effect { bleed(X) }"), "X");
    }

    @Test
    void unknownPrimitive() {
        assertError(card(MISDIRECTION, "target m: minion effect { lock_up(m) }"), "unknown primitive 'lock_up'");
    }

    @Test
    void argumentTypes() {
        assertError(card(MISDIRECTION, "target m: minion effect { gain_blood(you, 1) }"),
                "gain_blood minion: expected minion, found methuselah");
    }

    @Test
    void missingAndUnknownArguments() {
        assertError(card(MISDIRECTION, "effect { burn_pool(you) }"), "burn_pool: missing 'amount'");
        assertError(card(MISDIRECTION, "effect { burn_pool(you, 1, speed: 2) }"), "burn_pool has no parameter 'speed'");
    }

    @Test
    void oneShotEffectsAreNotModifiers() {
        assertError(card(101856, "tags vehicle holding_limit 1 tag vehicle static { lock(bearer) }"),
                "'lock' is a one-shot effect; only modifiers are allowed here");
    }

    @Test
    void onlyCostablePrimitivesInCosts() {
        assertError(card(MISDIRECTION, "cost { gain_pool(you, 1) } effect { }"), "'gain_pool' cannot be a cost");
    }

    @Test
    void namesMustBeBound() {
        // a master card has no acting minion and no current action
        assertError(card(MISDIRECTION, "effect { lock(this) }"), "unknown name 'this'");
        assertError(card(MISDIRECTION, "requires action.kind == bleed"), "unknown name 'action'");
    }

    @Test
    void propertiesAreTyped() {
        assertError(card(MISDIRECTION, "target m: minion where m.pool > 2"), "minion has no property 'pool'");
        assertError(card(MISDIRECTION, "target m: minion where m.clan == prince"), "'==': clan cannot be compared with title");
    }

    @Test
    void windowsAndEventsAreNotInterchangeable() {
        assertError(card(MISDIRECTION, "on during_action { burn(self) }"), "is a window, not an event");
        assertError(card(MISDIRECTION, "when combat_ends"), "is an event, not a window");
    }

    @Test
    void modesMustMatchTheTextMarkers() {
        assertError(card(100236, "tags limited when during_action mode [dom] { effect { bleed(+1) } }"),
                "do not match the card text's markers");
    }

    @Test
    void modeDisciplinesMustBeInTheDisciplinesTrait() {
        assertError(card(100236, "tags limited mode [dom] { effect { bleed(+1) } } mode [POT] { effect { bleed(+1) } }"),
                "the card's disciplines trait does not include POTENCE");
    }

    @Test
    void keywordTagsFollowTheText() {
        assertError(card(101856, "static { intercept(bearer, +1) }"), "add tag vehicle");
    }

    @Test
    void delayedReplacementFollowsTheText() {
        assertError(card(101223, "mode [tha] { effect { stealth(+1) } } mode [THA] { effect { stealth(+1) } }"),
                "the card text delays replacement");
    }

    @Test
    void citedRulingsMustBelongToTheCard() {
        assertError(card(MISDIRECTION, "effect { } ruling \"LSJ 19980302-2\""), "is not a ruling of this card");
        assertError(card(MISDIRECTION, "effect { } ruling \"XYZ 20000101\""), "is not in references.yaml");
    }

    @Test
    void choosingAnIntNeedsBounds() {
        assertError(card(MISDIRECTION, "effect { choose n: int { burn_pool(you, n) } }"), "choosing an int needs a 'where'");
    }

    @Test
    void scriptsWithoutRulesOnlyForVanillaVampires() {
        assertEquals("", errors(card(201535, ""))); // Ayelech: "Camarilla Prince of Addis Ababa."
        assertError(card(201540, ""), "the script has no rules, but the card text has"); // Catalina Vega: "+1 bleed"
        assertError(card(MISDIRECTION, ""), "the script has no rules, but the card text has");
        // a requirement alone, as the importer writes it from "Requires a ...", is not a rule (Deploy the Hand)
        assertError(card(100525, "requires this.title in {archbishop, cardinal, regent}"),
                "the script has no rules, but the card text has");
        assertError(card(100525, "requires this.title in {archbishop, cardinal, regent}\nlimit 1 per turn"),
                "the script has no rules, but the card text has");
    }

    @Test
    void aPoliticalActionHasItsStealthAlready() {
        assertError(card(100285, "ability \"burn\" {\n act political undirected { stealth(+1) }\n requires this.is_vampire\n"
                + " passes { burn(self) }\n}\npasses { put_in_play(self) }"), "a political action has +1 stealth by default");
    }

    @Test
    void aPoliticalActionNeedsPassesOrTerms() {
        assertError(card(100525, "requires this.title in {archbishop, cardinal, regent}\ncost { burn_blood(this, 1) }"),
                "a political action with no passes or terms");
    }

    @Test
    void traitsAreRequiredAndTyped() {
        assertError("card 101225 \"Misdirection\" { target m: minion effect { lock(m) } }", "needs a traits block");
        assertError("card 101225 \"Misdirection\" { traits { text: \"Lock a minion.\" } effect { } }", "'type' is missing");
        assertError("card 101225 \"Misdirection\" { traits { type: [MASTER] text: \"Lock a minion.\" capacity: 3 } effect { } }",
                "trait 'capacity' is for crypt cards");
        assertError("card 201535 \"Ayelech\" { traits { type: [VAMPIRE] text: \"x\" clan: Tremere } }", "a crypt card needs 'capacity'");
        assertError("card 201535 \"Ayelech\" { traits { type: [VAMPIRE] text: \"x\" capacity: 7 clan: Tremer } }", "not a clan name");
        assertError("card 201535 \"Ayelech\" { traits { type: [VAMPIRE] text: \"x\" capacity: 7 clan: Tremere disciplines: [aus], [dom] } }",
                "alternatives (commas) are only for a library card's requirement");
        assertError("card 101225 \"Misdirection\" { traits { type: [MASTER] text: \"x\" colour: 3 } effect { } }", "unknown trait 'colour'");
    }

    @Test
    void driftAgainstTheCsvIsReportedSeparately() {
        String wrong = card(201535, "").replace("capacity: 7", "capacity: 8").replace("\"Ayelech\"", "\"Ayelek\"");
        CardScripts.Result r = TestData.compile(wrong);
        assertTrue(r.ok(), r.diagnostics().toString());
        String drift = CardScripts.drift(r.scripts(), TestData.CARDS).toString();
        assertTrue(drift.contains("capacity: the CSV has 7, the script 8"), drift);
        assertTrue(drift.contains("name: the CSV says \"Ayelech\""), drift);
        CardScripts.Result right = TestData.compile(card(201535, ""));
        assertEquals("[]", CardScripts.drift(right.scripts(), TestData.CARDS).toString());
    }

    @Test
    void traitsReachTheIr() {
        Ir.Traits t = TestData.compile(card(201540, "static { bleed(this, +1) }")).scripts().cards().getFirst().traits();
        assertEquals(8, t.capacity());
        assertEquals(java.util.List.of("Toreador"), t.clans());
        assertEquals("Camarilla", t.sect());
        assertEquals("prince", t.title());
        assertEquals("Buenos Aires", t.city());
        assertEquals(4, t.disciplines().getFirst().size());
    }

    @Test
    void cardsAreScriptedOnce() {
        String one = card(MISDIRECTION, "target m: minion effect { lock(m) }");
        String errors = CardScripts.compile(Map.of("a.vtes", one, "b.vtes", one), null).errors().stream()
                .map(Diagnostic::toString).collect(Collectors.joining("\n"));
        assertTrue(errors.contains("is already scripted at"), errors);
    }

    @Test
    void cardFilesAreOneCardEachUnderTheirIdAndKind(@TempDir Path dir) throws Exception {
        String misdirection = card(MISDIRECTION, "target m: minion effect { lock(m) }");
        Files.createDirectories(dir.resolve("library"));
        Files.createDirectories(dir.resolve("crypt"));
        Files.writeString(dir.resolve("library/101225-misdirection.vtes"), misdirection);
        assertTrue(CardScripts.compileDirectory(dir, null).ok());

        Files.writeString(dir.resolve("library/101225-misdirection.vtes"),
                misdirection + card(101321, "tags wake requires this.locked effect { wake(this) }"));
        assertTrue(directoryErrors(dir).contains("a card file holds exactly one card"));

        Files.delete(dir.resolve("library/101225-misdirection.vtes"));
        Files.writeString(dir.resolve("crypt/101225-misdirection.vtes"), misdirection);
        assertTrue(directoryErrors(dir).contains("card 101225 belongs in library/101225-<name>.vtes"));

        Files.delete(dir.resolve("crypt/101225-misdirection.vtes"));
        Files.writeString(dir.resolve("library/101321-on-the-qui-vive.vtes"), misdirection);
        assertTrue(directoryErrors(dir).contains("card 101225 belongs in library/101225-<name>.vtes"));
    }

    private static String directoryErrors(Path dir) {
        return CardScripts.compileDirectory(dir, null).errors().stream().map(Diagnostic::toString)
                .collect(Collectors.joining("\n"));
    }
}
