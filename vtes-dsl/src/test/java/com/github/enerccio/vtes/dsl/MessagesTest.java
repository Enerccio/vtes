package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Type;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the compiler says of a word that is wrong where it stands: it names what to write instead. */
class MessagesTest {

    private static String said(String rules) {
        CardScripts.Result r = CardScripts.compileCustom(1_000_000, "card 1000000 \"T\" { traits { type: [MASTER] text: \"\"\"Unique.\"\"\" }\ntags unique\n" + rules + "\n}", null);
        return r.diagnostics().stream().map(Diagnostic::toString).collect(Collectors.joining("\n"));
    }

    private static void says(String rules, String expected) {
        String s = said(rules);
        assertTrue(s.contains(expected), rules + "\n" + s);
    }

    private static String when(String condition) {
        return "ability \"a\" { when paying_cost if " + condition + " cost { lock(self) } effect { reduce_cost(played, 1) } }";
    }

    @Test
    void aMomentIsNoCondition() {
        says(when("played.pool_cost >= 1 and master_phase(you)"), "'master_phase' is a moment, for 'when' and 'on'. Whether it is that phase is asked with in_phase(\"master\", you)");
        says(when("unlock_phase"), "in_phase(\"unlock\", you)");
        says(when("during_action"), "'during_action' is a moment, not something that is true or false: it stands after 'when'");
        says(when("successful_bleed"), "it stands after 'on'");
        says("ability \"a\" { when in_phase(\"master\", you) effect { gain_pool(you, 1) } }", "'in_phase' is a condition, not a moment: it stands after 'if'");
        says("effect { master_phase(you) }", "'master_phase' is a moment, not an effect");
        assertEquals("", said(when("in_phase(\"master\", you)")));
    }

    @Test
    void wordsInQuotesAndWithout() {
        says(when("in_phase(master, you)"), "in_phase phase: the phase goes in quotes: \"master\"");
        says(when("in_phase(master_phase, you)"), "the phase goes in quotes: \"master\"");
        says(when("in_phase(Master, you)"), "the phase goes in quotes: \"master\"");
        says(when("in_phase(combat, you)"), "in quotes, one of \"unlock\", \"master\", \"minion\", \"influence\", \"discard\"");
        says(when("in_phase(\"maste\", you)"), "in_phase phase: \"maste\" is not a phase of the turn: one of \"unlock\", \"master\"");
        says("effect { add_counters(self, 1, kind: rush) }", "goes in quotes: \"rush\"");
        says("static { cannot_be_blocked(self, by: \"allies\") }", "cannot_be_blocked by: without quotes: allies");
        says("static { cannot_be_blocked(self, by: \"ally\") }", "takes a kind of minion without quotes");
        says("static { cannot_be_blocked(self, by: alies) }", "unknown name 'alies': did you mean 'allies'?");
        says("static during during_action if action.kind == \"bleed\" { bleed(action.acting, +1) }", "write bleed, without quotes");
        says("static { kind_cost(self, \"mage\", 1, of: \"poll\") }", "\"poll\" is not one of the costs: one of \"pool\", \"blood\"");
        says("static if you.ready_vampires(path: \"Cain\") >= 1 { hand_size(you, +1) }", "one of \"Caine\", \"Cathari\"");
    }

    /** A kind of one's own is right; one that is a letter away from a known one is asked about. */
    @Test
    void openWordsAreOnlyAskedAbout() {
        says("static { kind_starting_life(\"zombies\", 1) }", "warning: kind_starting_life kind: \"zombies\" is not a kind of ally or retainer");
        says("static { kind_starting_life(\"zombies\", 1) }", "did you mean \"zombie\"?");
        assertEquals("", said("static { kind_starting_life(\"dragon\", 1) }"));
        assertEquals("", said("static { hand_size(you, self.counters_of(\"corupption\")) }"), "the name of a counter is free");
    }

    @Test
    void nearNames() {
        says("effect { gain_poll(you, 1) }", "unknown primitive 'gain_poll': did you mean 'gain_pool'?");
        says("effect { gain_pool(yuo, 1) }", "did you mean 'you'?");
        says(when("plaid.pool_cost >= 1"), "did you mean 'played'?");
        says("on master_fase(you) { gain_pool(you, 1) }", "unknown timing 'master_fase': did you mean 'master_phase'?");
        says("target v: vampire where v.redy effect { lock(v) }", "vampire has no property 'redy': did you mean 'ready'?");
        says("target v: vampire where ready effect { lock(v) }", "'ready' alone says nothing: it belongs to something, as in this.ready");
        says("target v: vampire where v.clan == Torreador effect { lock(v) }", "did you mean 'Toreador'?");
        says("target v: vampire where v.has_tag(#infernl) effect { lock(v) }", "unknown tag '#infernl': did you mean 'infernal'?");
        says("target v: vampire where coin_flip effect { lock(v) }", "'coin_flip' needs its brackets");
        says("effect { gain_pool(you, xyzzyplugh) }", "unknown name 'xyzzyplugh'");
        assertEquals(List.of(), Near.of("xyzzyplugh", Catalog.primitives().keySet()));
    }

    /** Every text in quotes says what it is; what isn't free names its words. */
    @Test
    void everyTextOfAParameterIsExplained() {
        Stream.of(Catalog.primitives().values().stream().map(p -> p.params()), Catalog.timings().values().stream().map(t -> t.params()),
                Catalog.properties().stream().filter(p -> p.callable()).map(p -> p.params())).flatMap(s -> s).flatMap(List::stream).filter(p -> p.type() == Type.STRING).forEach(p -> {
                    assertNotNull(Catalog.values(p), p.toString());
                    assertTrue(!Catalog.values(p).closed() || Catalog.values(p).words().size() > 1, p.toString());
                });
        assertEquals(Catalog.constants().values().stream().filter(c -> c.type() == Type.ACTION_KIND).map(Catalog.Const::name).collect(Collectors.toSet()),
                Catalog.values(Param.req("x", Type.ACTION_KIND)).names());
        assertEquals(Catalog.constants().values().stream().filter(c -> c.type() == Type.RANGE).map(Catalog.Const::name).collect(Collectors.toSet()),
                Catalog.values(Param.req("x", Type.RANGE)).names());
    }

    /** What compiles can be run: a modifier, an event or a statement stands only where the engine looks for it. */
    @Test
    void whatDoesNotWorkThere() {
        String still = "'no_action_lock' holds as long as a card is in play, not for a time: write static { no_action_lock(\u2026) } on the card itself";
        says("target v: vampire effect { no_action_lock(v, kind: recruit) }", still);
        says("target v: vampire effect { lasting turn { no_action_lock(v, kind: recruit) } }", still);
        assertEquals("", said("static { for each m: minion in ready_region(you) { no_action_lock(m, kind: recruit) } }"));
        says("static { votes(you, 1) }", "'votes' is for what is under way: write it straight in the effect (or in act), votes(\u2026), not in static");
        says("target v: vampire effect { lasting turn { votes(you, 1) } }", "not in lasting");
        assertEquals("", said("target v: vampire effect { lasting referendum { votes(v, 1) } }"));
        says("static { player_cannot_repeat_action(you, kind: bleed) }", "'player_cannot_repeat_action' is given by an effect: write effect { player_cannot_repeat_action(\u2026) } for the action under way, or lasting turn");
        says("effect { on leaves_play { gain_pool(you, 1) } }", "an effect can't wait for 'leaves_play', only for action_resolved, ");
        assertEquals("", said("on leaves_play { gain_pool(you, 1) }"));
        says("on action_resolving { gain_pool(you, 1) }", "'action_resolving' is told inside an effect only");
        says("replace until edge_lost", "'replace until' can't wait for 'edge_lost', only for action_resolved, ");
        says("static during master_phase(you) { hand_size(you, +1) }", "only at combat, during_action or polling; for the phase write static if in_phase(\"master\", you) { \u2026 }");
        says("static { let n = you.pool hand_size(you, n) }", "'let' is for effects");
        says("effect { grant \"g\" { when unlock_phase(you) effect { gain_pool(you, 1) } } }", "'grant' needs a time: write lasting action { grant \u2026 }");
        says("effect { lasting turn { grant \"g\" { act other undirected effect { gain_pool(you, 1) } } } }", "'grant' can't give an action");
        says("effect { choose t: title }", "'title' is not a type that can be chosen (vampire, minion, card, methuselah, clan, int); let the player take one of several ways");
    }

    /** An ability that needs the card in play, on a card that never stays there. */
    @Test
    void whatIsNeverUsedIsSaid() {
        String action = "card 1000000 \"T\" { traits { type: [ACTION] text: \"\"\"Gain 1 pool.\"\"\" } act other undirected\n effect { %s }\n %s }";
        String ability = "ability \"later\" { when unlock_phase(you) limit 1 per turn effect { gain_pool(you, 1) } }";
        for (String c : List.of(ability, "static { bleed(bearer, +1) }", "ability \"act\" { act other undirected effect { gain_pool(you, 1) } }", "on unlock_phase(you) { gain_pool(you, 1) }")) {
            String gone = CardScripts.compileCustom(1_000_000, action.formatted("gain_pool(you, 1)", c), null).diagnostics().toString();
            assertTrue(gone.contains("never does anything: put_in_play(self)"), gone);
            assertEquals(List.of(), CardScripts.compileCustom(1_000_000, action.formatted("put_on(self, this)", c), null).diagnostics());
        }
        assertEquals(List.of(), CardScripts.compileCustom(1_000_000, action.formatted("gain_pool(you, 1)", "static during during_action if action.card == self { stealth(action.acting, +1) }"), null).diagnostics());
        // a master card stays by itself as long as it has something to do
        assertEquals("", said(ability));
    }
}
