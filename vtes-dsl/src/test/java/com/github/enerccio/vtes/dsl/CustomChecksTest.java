package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.compile.ScriptTraits;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a user's card may not be ({@link CustomChecks}): each a message at its place, never an exception, and soon. */
class CustomChecksTest {

    private static final int ID = 1_000_000;

    private static String script(String traits, String body) {
        return "card " + ID + " \"Blood Tithe\" {\n  traits { " + traits + " }\n" + body + "\n}";
    }

    private static String master(String body) {
        return script("type: [MASTER] text: \"Trifle.\"", "tags trifle\n" + body);
    }

    private static String effect(String body) {
        return master("effect { " + body + " }");
    }

    private static String errors(String source) {
        return assertTimeout(Duration.ofSeconds(2), () -> CardScripts.compileCustom(ID, source, null)).errors().stream()
                .map(Diagnostic::toString).collect(Collectors.joining("\n"));
    }

    private static void refused(String source, String expected) {
        String errors = errors(source);
        assertTrue(errors.contains(expected), "expected \"" + expected + "\", got:\n" + errors);
    }

    @Test
    void anOrdinaryCardPasses() {
        assertEquals("", errors(effect("gain_pool(you, 1)")));
        assertEquals("", errors(script("type: [VAMPIRE] clan: Caitiff capacity: 11 group: 5 sect: Camarilla text: \"Camarilla: +1 bleed.\"",
                "static { bleed(self, +1) }")));
    }

    /** What an effect does too late is told: a modifier of the action, a question for its hunt, the maneuver of a strike. */
    @Test
    void effectsThatComeTooLate() {
        String action = "type: [ACTION] text: \"Odd.\"";
        String combat = "type: [COMBAT] text: \"Odd.\"";
        for (String[] c : new String[][] {
                {action, "act bleed directed effect { cannot_be_blocked(this, by: allies) }", "cannot_be_blocked in an action's effect"},
                {action, "act other undirected effect { lasting action { stealth(+1) } }", "stealth in an action's effect"},
                {action, "act hunt undirected effect { gain_blood(this, 1) if action.hunt_successful { unlock(this) } }", "action.hunt_successful is not known yet"},
                {combat, "strike { effect { dodge() grant_optional_maneuver(this, 1) } }", "in a strike's effect comes after range"},
                {action, "act bleed directed { bleed(+1) cannot_be_blocked(this, by: allies) on action_resolved if action.hunt_successful { unlock(this) } }", null},
                {action, "act other directed at m: methuselah where m != you { cannot_block(t) } target t: minion where t.controller == m effect { lasting turn { stealth(+1) } }", null},
                {combat, "strike { effect { dodge() } ability { when maneuver effect { maneuver() } } }", null}}) {
            CardScripts.Result r = CardScripts.compileCustom(ID, script(c[0], c[1]), null);
            assertTrue(r.ok(), c[1] + r.errors());
            assertEquals(c[2] != null, r.diagnostics().stream().anyMatch(d -> c[2] == null || d.message().contains(c[2])), c[1] + r.diagnostics());
        }
    }

    /** The engine lets X be chosen for cards that are played and for allies. */
    @Test
    void costsOfX() {
        String gun = "type: [EQUIPMENT] pool_cost: %s text: \"\"";
        CardScripts.Result r = CardScripts.compileCustom(ID, script(gun.formatted("X"), "static { bleed(bearer, +1) }"), null);
        assertTrue(r.ok() && r.diagnostics().size() == 1 && r.diagnostics().getFirst().message().contains("a cost of X"), r.diagnostics().toString());
        assertEquals(java.util.List.of(), CardScripts.compileCustom(ID, script(gun.formatted("2"), "static { bleed(bearer, +1) }"), null).diagnostics());
    }

    /** A card changed into an action whose type was left as it was. */
    @Test
    void anActionThatIsNoActionCard() {
        String act = "act bleed directed { bleed(+1) }";
        CardScripts.Result r = CardScripts.compileCustom(ID, script("type: [MASTER] text: \"(D) Bleed with +1 bleed.\"", act), null);
        assertTrue(r.ok() && r.diagnostics().size() == 1 && r.diagnostics().getFirst().message().contains("its type is [MASTER]"), r.diagnostics().toString());
        assertEquals(java.util.List.of(), CardScripts.compileCustom(ID, script("type: [ACTION] text: \"(D) Bleed with +1 bleed.\"", act), null).diagnostics());
    }

    @Test
    void whatWouldOverflowTheParser() {
        refused(effect("gain_pool(you, " + "(".repeat(9000) + "1" + ")".repeat(9000) + ")"), "brackets are nested more than 40 deep");
        refused(effect("gain_pool(you, 1" + "+1".repeat(9000) + ")"), "at most 200 operators");
        refused(effect("gain_pool(you, " + "-".repeat(9000) + "1)"), "at most 200 operators");
        refused(effect("if you.pool > 1 { ".repeat(900) + "}".repeat(900)), "brackets are nested");
        refused(effect("if you.pool > 1 { }" + " else if you.pool > 1 { }".repeat(100)), "more than 40 'else if'");
        refused("x".repeat(20_001), "at most 20000 are allowed");
        assertEquals("", errors(effect("gain_pool(you, 1" + "+1".repeat(200) + ")")));
    }

    /** The form beside the script reads the traits without {@link CustomChecks#before}. */
    @Test
    void traitsThatWouldOverflowTheParser() {
        for (String value : new String[] {"(".repeat(9000) + "1" + ")".repeat(9000), "-".repeat(9000) + "1", "not ".repeat(4500) + "1", "1" + "+1".repeat(9000)}) {
            assertNotNull(ScriptTraits.read(script("type: [MASTER] capacity: " + value, "")).problem());
        }
        assertEquals("5000", ScriptTraits.read(script("type: [MASTER] pool_cost: 5000", "")).traits().poolCost(), "what is only too much can be mended in the form");
    }

    /** The version tells two scripts from each other also behind characters that take two places in a Java text. */
    @Test
    void theVersionIsOfTheWholeScript() {
        String s = script("type: [MASTER] text: \"\"\"" + "\ud83d\ude00".repeat(30) + "\"\"\"", "tags trifle effect { gain_pool(you, 1) }");
        CardScripts.Result one = CardScripts.compileCustom(ID, s, null);
        CardScripts.Result nine = CardScripts.compileCustom(ID, s.replace("(you, 1)", "(you, 9)"), null);
        assertTrue(one.ok() && nine.ok(), one.diagnostics().toString());
        assertNotEquals(one.scripts().cards().getFirst().version(), nine.scripts().cards().getFirst().version());
    }

    /** The engine keeps no trigger in a lasting effect: it stands beside it. */
    @Test
    void noTriggerInALasting() {
        refused(effect("lasting turn { on discard_phase(you) { gain_pool(you, 1) } }"), "'on' is not allowed in a lasting block");
        assertEquals("", errors(effect("on discard_phase(you) { gain_pool(you, 1) }")));
    }

    @Test
    void onlyTheCardsTextStandsInThreeQuotes() {
        refused(effect("add_counter(self, \"\"\"a@b|c\"\"\", 1)"), "only the card's text stands in three quotes");
        refused(effect("choose(text: \"\"\"a|b\"\"\")"), "only the card's text stands in three quotes");
        assertEquals("", errors(script("type: [MASTER] text: \"\"\"Say \"a|b\".\"\"\"", "tags trifle effect { gain_pool(you, 1) }")));
    }

    @Test
    void garbageGetsAFewMessages() {
        for (String s : new String[] {"", "\"".repeat(19_999), "\u0001%$".repeat(6000), "card ".repeat(3900), "}".repeat(19_999), "\"@\" ".repeat(4000)}) {
            CardScripts.Result r = assertTimeout(Duration.ofSeconds(2), () -> CardScripts.compileCustom(ID, s, null));
            assertTrue(!r.ok() && r.errors().size() <= 60, r.errors().size() + " messages");
        }
    }

    @Test
    void numbers() {
        refused(effect("gain_pool(you, 1000)"), "the number 1000 is too large: at most 999");
        refused(effect("gain_pool(you, 99999999999999)"), ".vtes:4:25: error: the number 99999999999999 is too large");
        assertEquals("", errors(effect("gain_pool(you, 999)")));
    }

    /** For every script, not only a custom one: a message instead of a NumberFormatException. */
    @Test
    void aNumberTooLargeForAnyScript() {
        String s = CardScripts.compile(java.util.Map.of("t.vtes", effect("gain_pool(you, 99999999999999)")), null).errors().toString();
        assertTrue(s.contains("99999999999999"), s);
    }

    @Test
    void oneCardWithItsOwnNumberAndNoInternals() {
        refused("// nothing", "exactly one card, this one has 0");
        refused(effect("gain_pool(you, 1)") + "\n" + effect("gain_pool(you, 1)"), "exactly one card, this one has 2");
        refused(effect("gain_pool(you, 1)").replace("" + ID, "100001"), "the card's number is 1000000, not 100001");
        refused(master("native \"x\""), "'native' is not for custom cards");
        assertThrows(IllegalArgumentException.class, () -> CardScripts.compileCustom(100_001, "", null));
        assertThrows(IllegalArgumentException.class, () -> CardScripts.compileCustom(CustomChecks.LAST_ID + 1, "", null));
    }

    @Test
    void aCardStaysOnItsSideOfTheDeck() {
        assertTrue(CardScripts.compileCustom(ID, effect("gain_pool(you, 1)"), false).ok());
        assertTrue(!CardScripts.compileCustom(ID, effect("gain_pool(you, 1)"), true).ok());
    }

    @Test
    void howMuchACardHolds() {
        String each = "for each %s: card in library(you) { ";
        refused(effect(each.formatted("a") + each.formatted("b") + each.formatted("c") + each.formatted("d") + "gain_pool(you, 1) } } } }"),
                "'for each' stands at most 3 deep in itself");
        refused(effect("gain_pool(you, 1) ".repeat(301)), "300");
        refused(master("on unlock_phase { gain_pool(you, 1) }\n".repeat(21)), "20");
        refused(effect("add_counters(self, 1, \"" + "x".repeat(201) + "\")"), "at most 200 characters");
        refused(effect("add_counters(self, 1, \"corruption@1\")"), "'@' and '|' are not allowed");
    }

    @Test
    void printedValues() {
        String v = "type: [VAMPIRE] clan: Caitiff group: 5 sect: Camarilla text: \"Camarilla.\" ";
        refused(script(v + "capacity: 12", ""), "capacity");
        refused(script(v + "capacity: 0", ""), "capacity");
        refused(script("type: [MASTER] pool_cost: 21 text: \"Trifle.\"", "tags trifle"), "cost");
        refused(script("type: [ALLY] life: 0 strength: 1 bleed: 1 text: \"\"", ""), "life");
    }

    @Test
    void names() {
        for (String bad : new String[] {"", " Tithe", "a\u202eb", "a\u0007b", "a|b", "a@b", "x".repeat(61)}) {
            assertTrue(CustomChecks.nameProblem(bad).isPresent(), bad);
        }
        assertTrue(CustomChecks.nameProblem("Bolesław's Tithe, The (2nd)").isEmpty());
    }
}
