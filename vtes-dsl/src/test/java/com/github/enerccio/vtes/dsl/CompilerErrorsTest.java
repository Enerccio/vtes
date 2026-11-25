package com.github.enerccio.vtes.dsl;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The checker has to reject a wrong script with a message that points at the problem. */
class CompilerErrorsTest {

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
    void unknownPrimitive() {
        assertError("card 101225 \"Misdirection\" { target m: minion effect { lock_up(m) } }", "unknown primitive 'lock_up'");
    }

    @Test
    void argumentTypes() {
        assertError("card 101225 \"Misdirection\" { target m: minion effect { gain_blood(you, 1) } }",
                "gain_blood minion: expected minion, found methuselah");
    }

    @Test
    void missingAndUnknownArguments() {
        assertError("card 101225 \"Misdirection\" { effect { burn_pool(you) } }", "burn_pool: missing 'amount'");
        assertError("card 101225 \"Misdirection\" { effect { burn_pool(you, 1, speed: 2) } }", "burn_pool has no parameter 'speed'");
    }

    @Test
    void oneShotEffectsAreNotModifiers() {
        assertError("card 101856 \"Sport Bike\" { tags vehicle holding_limit 1 tag vehicle static { lock(bearer) } }",
                "'lock' is a one-shot effect; only modifiers are allowed here");
    }

    @Test
    void onlyCostablePrimitivesInCosts() {
        assertError("card 101225 \"Misdirection\" { cost { gain_pool(you, 1) } }", "'gain_pool' cannot be a cost");
    }

    @Test
    void namesMustBeBound() {
        // a master card has no acting minion and no current action
        assertError("card 101225 \"Misdirection\" { effect { lock(this) } }", "unknown name 'this'");
        assertError("card 101225 \"Misdirection\" { requires action.kind == bleed }", "unknown name 'action'");
    }

    @Test
    void propertiesAreTyped() {
        assertError("card 101225 \"Misdirection\" { target m: minion where m.pool > 2 }", "minion has no property 'pool'");
        assertError("card 101225 \"Misdirection\" { target m: minion where m.clan == prince }",
                "'==': clan cannot be compared with title");
    }

    @Test
    void windowsAndEventsAreNotInterchangeable() {
        assertError("card 101225 \"Misdirection\" { on during_action { burn(self) } }", "is a window, not an event");
        assertError("card 101225 \"Misdirection\" { when combat_ends }", "is an event, not a window");
    }

    @Test
    void cardNameMustMatchTheCsv() {
        assertError("card 101225 \"Misdirect\" { target m: minion effect { lock(m) } }", "is named \"Misdirection\" in the CSV");
    }

    @Test
    void modesMustMatchTheTextMarkers() {
        assertError("card 100236 \"Bonding\" { tags limited when during_action mode [dom] { effect { bleed(+1) } } }",
                "do not match the card text's markers");
    }

    @Test
    void modeDisciplinesMustBeTheCards() {
        assertError("card 100236 \"Bonding\" { tags limited mode [dom] { } mode [POT] { } }", "the card requires");
    }

    @Test
    void keywordTagsFollowTheText() {
        assertError("card 101856 \"Sport Bike\" { static { intercept(bearer, +1) } }", "add tag vehicle");
    }

    @Test
    void delayedReplacementFollowsTheText() {
        assertError("card 101223 \"Mirror Walk\" { mode [tha] { effect { stealth(+1) } } mode [THA] { effect { stealth(+1) } } }",
                "the card text delays replacement");
    }

    @Test
    void citedRulingsMustBelongToTheCard() {
        assertError("card 101225 \"Misdirection\" { ruling \"LSJ 19980302-2\" }", "is not a ruling of this card");
        assertError("card 101225 \"Misdirection\" { ruling \"XYZ 20000101\" }", "is not in references.yaml");
    }

    @Test
    void choosingAnIntNeedsBounds() {
        assertError("card 101225 \"Misdirection\" { effect { choose n: int { burn_pool(you, n) } } }",
                "choosing an int needs a 'where'");
    }

    @Test
    void cardsAreScriptedOnce() {
        String one = "card 101225 \"Misdirection\" { target m: minion effect { lock(m) } }";
        String errors = CardScripts.compile(Map.of("a.vtes", one, "b.vtes", one), TestData.CARDS, null).errors().stream()
                .map(Diagnostic::toString).collect(Collectors.joining("\n"));
        assertTrue(errors.contains("is already scripted at"), errors);
    }

    @Test
    void aCorrectScriptHasNoErrors() {
        assertEquals("", errors("card 101225 \"Misdirection\" { target m: minion effect { lock(m) } }"));
    }
}
