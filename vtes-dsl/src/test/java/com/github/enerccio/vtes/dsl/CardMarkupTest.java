package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.dsl.CardMarkup.Mark;
import com.github.enerccio.vtes.dsl.CardMarkup.Marked;
import com.github.enerccio.vtes.dsl.compile.ScriptTraits;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The marks that only say how a text is drawn, and the icons it may have. */
class CardMarkupTest {

    private static List<String> problems(String text) {
        return CardMarkup.problems(text).stream().map(p -> p.at() + " " + p.message()).toList();
    }

    @Test
    void theRulesSeeTheTextWithoutItsMarks() {
        assertEquals("Unique location.\n[pot] (D) Burn it.", CardMarkup.plain("[B]Unique[b] location.\n[N][pot][n] [D] [I]Burn[i] it."));
        assertEquals("Unique.", CardMarkup.plain("[B]\nUnique.[b]"), "a line of marks alone is no line");
        String none = "[aus][DOM] {as} (D) above, [MERGED] [2 CONVICTION].";
        assertEquals(none, CardMarkup.plain(none));
    }

    @Test
    void whatTheMarksCover() {
        String s = "a[B]b[I]c[b]d[i]e";
        Marked m = CardMarkup.read(s);
        assertTrue(m.covers(Mark.BOLD, s.indexOf("b[I]")) && m.covers(Mark.BOLD, s.indexOf('c')) && !m.covers(Mark.BOLD, s.indexOf("d[i]")));
        assertTrue(!m.covers(Mark.ITALIC, s.indexOf("b[I]")) && m.covers(Mark.ITALIC, s.indexOf('c')) && m.covers(Mark.ITALIC, s.indexOf("d[i]")));
        assertFalse(m.covers(Mark.BOLD, s.length() - 1));
        // over the lines when it is closed, else to the end of its own
        assertTrue(CardMarkup.read("[B]a\nb[b]").covers(Mark.BOLD, 5));
        assertTrue(CardMarkup.read("[B]a\nb").covers(Mark.BOLD, 3));
        assertFalse(CardMarkup.read("[B]a\nb").covers(Mark.BOLD, 5));
    }

    @Test
    void whatIsWrongIsSaid() {
        assertEquals(List.of(), problems("[B]Unique.[b]\n[DOM][obf] [ACTION MODIFIER] [REFLEX] [3 CONVICTION] [D] [MERGED] [FLIGHT] [N]x[n]"));
        assertTrue(problems("[B]x").getFirst().startsWith("0 [B] is not closed: [b] ends it"));
        assertTrue(problems("x[i]").getFirst().startsWith("1 [i] ends nothing"));
        assertTrue(problems("[B]a[B]b[b]").getFirst().contains("already"));
        assertTrue(problems("[B]a[I]b[b]c[i]").getFirst().contains("[b] comes before [i]"));
        assertEquals("0 [pott] is no icon, and stands on the card as it is: did you mean [pot]?", problems("[pott] x").getFirst());
        assertTrue(problems("[Potence]").getFirst().endsWith("did you mean [pot] or [POT]?"));
        assertTrue(problems("[Pot]").getFirst().endsWith("did you mean [pot] or [POT]?"));
        assertTrue(problems("[REACTON] x").getFirst().endsWith("did you mean [REACTION]?"), problems("[REACTON] x").toString());
        assertTrue(problems("[Combat]").getFirst().endsWith("did you mean [COMBAT]?"), problems("[Combat]").toString());
        assertEquals("0 [xyzzy] is no icon, and stands on the card as it is", problems("[xyzzy]").getFirst());
    }

    private static CardScripts.Result custom(String text, String rules) {
        return CardScripts.compileCustom(1_000_000, "card 1000000 \"T\" {\n  traits {\n    type: [MASTER]\n    text: \"\"\"" + text + "\"\"\"\n  }\n" + rules + "\n}\n", null);
    }

    /** The compiler compares the text without its marks with the script, and warns where a bracket is wrong. */
    @Test
    void theCompilerSeesThePlainText() {
        CardScripts.Result r = custom("[B]Unique location.[b]\nGain 1 pool.", "tags unique, location\n effect { gain_pool(you, 1) }");
        assertEquals(List.of(), r.diagnostics());
        Ir.Traits t = r.scripts().cards().getFirst().traits();
        assertEquals("Unique location.\nGain 1 pool.", t.text());
        assertEquals("[B]Unique location.[b]\nGain 1 pool.", t.written());
        assertTrue(custom("[B]Unique[b] location.", "effect { gain_pool(you, 1) }").errors().toString().contains("add tag unique"));
        List<Diagnostic> d = custom("Gain 1 pool.\nOr [blod] [B]2.", "effect { gain_pool(you, 1) }").diagnostics();
        assertEquals(2, d.size(), d.toString());
        assertFalse(d.getFirst().isError());
        assertEquals("1000000.vtes:5:4", d.getFirst().pos().toString());
        assertEquals("1000000.vtes:5:11", d.getLast().pos().toString());
        assertEquals("1000000.vtes:4:16", custom("x [blod]", "effect { gain_pool(you, 1) }").diagnostics().getFirst().pos().toString());
        // the form keeps the marks as they are written
        String s = "card 1000000 \"T\" {\n  traits {\n    type: [MASTER]\n    text: \"\"\"[B]Trifle.[b]\"\"\"\n  }\n}\n";
        assertEquals(s, ScriptTraits.write(s, "T", ScriptTraits.read(s).traits()));
        assertEquals("[B]Trifle.[b]", ScriptTraits.read(s).traits().written());
    }

    /** "[D]" is "(D)" for the text and the script alike: an action card reads the same with either. */
    @Test
    void theDirectedSignIsWrittenEitherWay() {
        for (String d : List.of("(D)", "[D]")) {
            String s = "card 1000000 \"T\" { traits { type: [ACTION] disciplines: [dom] text: \"\"\"[dom] " + d + " Bleed.\"\"\" } mode [dom] { act bleed directed } }";
            CardScripts.Result r = CardScripts.compileCustom(1_000_000, s, null);
            assertEquals(List.of(), r.diagnostics(), d);
            assertEquals("[dom] (D) Bleed.", r.scripts().cards().getFirst().traits().text());
        }
    }
}
