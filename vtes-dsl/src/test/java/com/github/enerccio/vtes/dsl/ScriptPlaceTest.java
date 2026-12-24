package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.dsl.assist.ScriptPlace;
import com.github.enerccio.vtes.dsl.assist.ScriptPlace.Kind;
import com.github.enerccio.vtes.dsl.assist.Signature;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What an editor is told about a place in a script: the caret is the bar in the texts here. */
class ScriptPlaceTest {

    private static final String HEAD = "card 1000000 \"Test\" {\n  traits { type: [MASTER] text: \"\"\"Unique \"location\".\"\"\" }\n";

    private static ScriptPlace at(String rules) {
        return ScriptPlace.at((HEAD + rules).replace("|", ""), HEAD.length() + rules.indexOf('|'));
    }

    private static List<String> fits(ScriptPlace p) {
        return p.fits().stream().map(ScriptPlace.Fit::text).toList();
    }

    private static List<String> unused(ScriptPlace p) {
        return p.unused().stream().map(Signature.Parameter::name).toList();
    }

    @Test
    void theWordsOfAParameterFit() {
        for (String s : List.of("ability \"a\" { when paying_cost if in_phase(|", "static if in_phase(|, you) { }", "static if in_phase(\"|\", you) { }", "static if in_phase(\"ma|ster\", you) { }",
                "static if in_phase(\"ma|\n  effect { }", "effect { if x and (you.pool > 3 or in_phase(|")) {
            ScriptPlace p = at(s);
            assertEquals(Kind.ARGUMENT, p.kind(), s);
            assertEquals("in_phase", p.call().word(), s);
            assertEquals("phase", p.param().name(), s);
            assertTrue(p.param().only());
            assertEquals(List.of("\"unlock\"", "\"master\"", "\"minion\"", "\"influence\"", "\"discard\""), fits(p), s);
        }
        ScriptPlace p = at("static if in_phase(\"ma|ster\", you) { }");
        assertEquals("\"ma", p.typed());
        assertEquals("\"master\"", ((HEAD + "static if in_phase(\"master\", you) { }").substring(p.from(), p.to())), "all of it is replaced");
        assertEquals(List.of("player"), unused(at("static if in_phase(|) { }")));
        assertEquals("player", at("static if in_phase(\"master\", |) { }").param().name());
        assertTrue(fits(at("static if in_phase(\"master\", |) { }")).contains("you"));
        assertNull(at("static if in_phase(\"master\", you, |) { }").param());
    }

    @Test
    void namedParametersAndWhatIsLeft() {
        ScriptPlace p = at("ability \"steal\" { act other directed { cannot_be_blocked(this, by: |) } }");
        assertEquals("by", p.param().name());
        assertTrue(fits(p).containsAll(List.of("allies", "titled_vampires", "small_monsters")));
        assertFalse(fits(p).contains("bleed"));
        assertEquals(List.of("except"), unused(p));
        assertTrue(p.fits().stream().anyMatch(f -> f.text().equals("small_noninfernal") && !f.doc().isEmpty()));
        assertEquals("allies", at("static { cannot_be_blocked(this, by: allies|) }").typed());
        // a value too many for the required ones: all are filled in their order
        ScriptPlace more = at("static { cannot_be_blocked(this, |) }");
        assertEquals("except", more.param().name());
        assertEquals(List.of("by"), unused(more));
        assertEquals(List.of("minion", "even_if_not_needed", "against"), unused(at("static { intercept(+|1) }")), "one value alone is the required one");
        assertEquals("amount", at("static { intercept(self, +|1, against: vampires) }").param().name());
        // the names come before their values, in any order, and a call in a call counts for itself
        assertEquals("minion", at("static { kind_cost(kind: \"mage\", minion: |, amount: 1) }").param().name());
        assertEquals("count", at("effect { gain_blood(this, count(|)) }").call().word());
        assertEquals("gain_blood", at("effect { gain_blood(this, count(hand(you)) + |) }").call().word());
        assertEquals("amount", at("effect { gain_blood(this, 2 * (count(hand(you)) + |)) }").param().name());
    }

    @Test
    void namesAndTypesAreKnown() {
        assertTrue(fits(at("target v: vampire where v.ready\n effect { gain_blood(|")).containsAll(List.of("v", "this", "bearer")));
        assertFalse(fits(at("ability \"x\" { target v: vampire }\n effect { gain_blood(|")).contains("v"), "a name of another block");
        assertTrue(fits(at("ability \"x\" { when paying_cost effect { reduce_cost(|")).contains("played"));
        ScriptPlace p = at("target v: vampire where v.|");
        assertEquals(Kind.PROPERTY, p.kind());
        assertTrue(fits(p).containsAll(List.of("ready", "capacity", "blood", "name", "has(")));
        assertFalse(fits(p).contains("pool"));
        assertTrue(fits(at("effect { if self.controller.p|")).contains("pool"));
        assertEquals("of_kind", at("effect { if this.of_kind(\"|").call().word());
        assertFalse(at("effect { if this.of_kind(\"|").param().only());
        assertTrue(fits(at("static during during_action if action.kind == |")).containsAll(List.of("bleed", "diablerise")));
        assertEquals(Kind.COMPARED, at("static if combat.range == | { }").kind());
        assertTrue(fits(at("static if combat.range == | { }")).contains("close_range"));
        assertTrue(fits(at("static if self.has_tag(|")).contains("#unique"));
        assertTrue(fits(at("static if this.has(|")).contains("[AUS]"));
        assertTrue(fits(at("static if this.clan == To|")).contains("Toreador"));
    }

    @Test
    void whatIsNoCall() {
        assertEquals(Kind.MOMENT, at("ability \"x\" { when |").kind());
        assertTrue(fits(at("ability \"x\" { when mast|")).contains("master_phase"));
        assertFalse(fits(at("on |")).contains("paying_cost"));
        assertEquals("master_phase", at("ability \"x\" { when master_phase(|").call().word());
        assertEquals(Kind.TYPE, at("target v: |").kind());
        assertTrue(fits(at("effect { lasting |")).contains("turn"));
        assertTrue(fits(at("act |")).contains("bleed"));
        assertEquals(List.of("directed", "undirected"), fits(at("act bleed |")));
        assertEquals(Kind.WORD, at("tags unique, |").kind());
        assertTrue(fits(at("limit 1 per |")).contains("turn"));
        assertTrue(fits(at("limit 1 per turn per |")).contains("minion"));
        assertEquals(Kind.OTHER, at("effect { | }").kind());
        assertEquals(Kind.COMMENT, at("effect { } // in_phase(|").kind());
        assertEquals(Kind.OTHER, at("effect { } /* in_phase( */ |").kind());
        assertEquals(Kind.TEXT, ScriptPlace.at(HEAD, HEAD.indexOf("location")).kind());
        assertEquals(Kind.OTHER, ScriptPlace.at("", 7).kind());
        assertEquals(Kind.OTHER, ScriptPlace.at("(((", 3).kind());
    }

    /** Every place of official scripts has an answer that the script itself bears out, and all of it is quick. */
    @Test
    void everyPlaceOfAScriptIsRead() throws Exception {
        Path cards = TestData.ROOT.resolve("vtes-scripts/src/main/resources/cards/library");
        int places = 0;
        long begun = System.nanoTime();
        try (var files = Files.list(cards)) {
            for (Path f : files.sorted().filter(x -> x.toString().hashCode() % 97 == 0).toList()) {
                String s = Files.readString(f);
                for (int i = 0; i <= s.length(); i++) {
                    ScriptPlace p = ScriptPlace.at(s, i);
                    places++;
                    assertTrue(p.from() <= i && p.to() >= i, f + " " + i);
                    if (p.kind() == Kind.ARGUMENT && !p.call().params().isEmpty()) {
                        String around = s.substring(Math.max(0, i - 30), i);
                        assertNotNull(p.param(), f + ": " + around);
                        if (p.param().only() && p.to() > i && !s.startsWith(":", p.to())) {
                            String word = s.substring(p.from(), p.to());
                            assertTrue(p.param().values().stream().anyMatch(v -> v.text().equals(word)) || word.matches("[a-z_]+") && p.fits().stream().noneMatch(x -> x.text().equals(word)), f + ": " + around + " " + word);
                        }
                    }
                }
            }
        }
        double each = (System.nanoTime() - begun) / 1e6 / places;
        assertTrue(places > 5_000, places + " places");
        assertTrue(each < 5, each + " ms for a place");
    }

    @Test
    void aWordSaysHowItIsCalled() {
        Signature s = Signature.named("cannot_be_blocked").getFirst();
        assertEquals(List.of("minion", "except", "by"), s.params().stream().map(Signature.Parameter::name).toList());
        Signature.Parameter by = s.param("by").orElseThrow();
        assertEquals("a kind of minion", by.means());
        assertTrue(by.optional() && by.only() && by.doc().startsWith("only minions of that kind cannot block"), by.toString());
        assertEquals("a number", Signature.named("gain_pool").getFirst().param("amount").orElseThrow().means());
        assertFalse(Signature.named("add_counters").getFirst().param("kind").orElseThrow().only());
        assertEquals(List.of(), Signature.named("no_such_word"));
        for (String p : Catalog.primitives().keySet()) {
            assertFalse(Signature.named(p).isEmpty());
        }
    }
}
