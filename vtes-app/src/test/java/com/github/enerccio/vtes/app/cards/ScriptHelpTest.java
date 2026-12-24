package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.cards.ScriptHelp.Kind;
import com.github.enerccio.vtes.app.cards.ScriptHelp.Word;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.bots.CardCheck;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The help of the card designer: every example of the guide is a card that works, and the words are found by what one would ask. */
class ScriptHelpTest {

    private static final CardLibrary LIBRARY = new CardLibrary(null);
    private static final ScriptHelp HELP = new ScriptHelp(LIBRARY);

    /** Each example compiles without a message, and does something at the test table. */
    @Test
    void theExamplesOfTheGuideWork() {
        List<CardGuide.Part> examples = CardGuide.parts().stream().filter(CardGuide.Part::script).toList();
        assertTrue(examples.size() >= 12);
        List<String> wrong = new ArrayList<>();
        for (CardGuide.Part p : examples) {
            CardScripts.Result r = CardScripts.compileCustom(CustomChecks.FIRST_ID, p.text(), null);
            if (!r.ok()) {
                wrong.add(p.text() + r.diagnostics());
                continue;
            }
            CardCheck.Report c = CardCheck.run(LIBRARY.registry().with(r.scripts().cards()), CustomChecks.FIRST_ID, 60_000);
            if (!c.passed() || !r.diagnostics().isEmpty()) {
                wrong.add(p.text() + r.diagnostics() + c);
            }
        }
        assertEquals(List.of(), wrong);
        assertTrue(CardGuide.parts().stream().filter(p -> !p.script()).noneMatch(p -> p.text().contains("```")));
    }

    /** Every official script reads as without its draft block when only what is printed matters. */
    @Test
    void anOfficialScriptWithoutItsDraftEffect() {
        LIBRARY.registry().cards().forEach(p -> {
            CardScripts.Result r = CardScripts.compile(java.util.Map.of(p.file(), ScriptText.printed(p)), null);
            assertEquals(1, r.scripts().cards().size(), p.name() + r.diagnostics());
            assertEquals(null, r.scripts().cards().getFirst().draft(), p.name());
        });
        assertEquals("draft", HELP.named("draft").getFirst().name());
    }

    private static String first(String asked) {
        return HELP.find(asked).getFirst().name();
    }

    @Test
    void wordsAreFoundInPlainWords() {
        assertEquals("bleed", first("bleed"));
        assertEquals("gain_blood", first("gain blood"));
        assertEquals("bleed", first("Bleed with +1 bleed"));
        assertEquals("Computer Hacking", HELP.saying("bleed with +1 bleed").getFirst().name());
        assertEquals("burn_pool", first("pool burn"));
        assertEquals("damage_prevention", HELP.find("damage prevention").getFirst().name());
        assertEquals(List.of(), HELP.find("  "));
        assertEquals(List.of(), HELP.find("xyzzy"));
        assertTrue(HELP.named("mode").stream().anyMatch(w -> w.kind() == Kind.PART));
        assertTrue(HELP.named("stealth").size() >= 2, "a modifier, and a property of a minion");
        assertTrue(HELP.named("during_action").getFirst().doc().contains("Names it gives: action"));
        for (String p : Catalog.primitives().keySet()) {
            assertFalse(HELP.named(p).isEmpty(), p);
        }
        for (Word w : HELP.all()) {
            assertFalse(w.sign().isBlank(), w.toString());
        }
    }

    /** A parameter that takes only certain words names them, and its words are found by them. */
    @Test
    void theWordsOfParametersAreShown() {
        assertTrue(HELP.find("master phase").stream().limit(2).anyMatch(w -> w.name().equals("in_phase")), HELP.find("master phase").stream().map(Word::name).toList().toString());
        Word phase = HELP.named("in_phase").getFirst();
        assertEquals(List.of("phase: a phase of the turn, one of \"unlock\", \"master\", \"minion\", \"influence\", \"discard\""), phase.values(false));
        assertTrue(HELP.named("cannot_be_blocked").getFirst().values(true).stream().anyMatch(v -> v.startsWith("by: a kind of minion, one of vampires")));
        assertEquals("phase", HELP.signature("in_phase").getFirst().params().getFirst().name());
        String script = "card 1000000 \"X\" { static if in_phase(";
        assertEquals(List.of("\"unlock\"", "\"master\"", "\"minion\"", "\"influence\"", "\"discard\""), HELP.at(script, script.length()).fits().stream().map(f -> f.text()).toList());
    }

    /** What fits nothing whole is found by its rarer words; a card's text finds the cards most like it, whatever their Discipline. */
    @Test
    void whatIsNearIsFound() {
        assertTrue(HELP.near("no more boons can be put in play").stream().limit(10).anyMatch(w -> w.name().equals("no_more")), HELP.near("no more boons can be put in play").toString());
        assertEquals(List.of(), HELP.near("xyzzy"));
        assertTrue(HELP.like("Cards that require Dominate [dom] cost Miller 1 less blood.").getFirst().name().startsWith("Miller Delmardigan"));
        assertTrue(HELP.like("Vampires can call a referendum to burn this card.").stream().limit(5).allMatch(p -> p.traits().text().contains("call a referendum to burn")));
        assertEquals(10, HELP.common(Kind.EFFECT, 10).size());
        assertTrue(HELP.common(Kind.EFFECT, 10).stream().anyMatch(w -> w.name().equals("burn")));
    }

    /** The official cards are the examples: those that use a word, and those whose text says something, the simplest first. */
    @Test
    void officialCardsAreExamples() {
        List<Ir.CardProgram> bleed = HELP.cards("burn_pool");
        assertFalse(bleed.isEmpty());
        assertTrue(HELP.script(bleed.getFirst()).contains("burn_pool("));
        assertTrue(HELP.cards("unique").stream().anyMatch(p -> p.tags().contains("unique")));
        assertEquals(List.of(), HELP.cards("no_such_word"));
        List<Ir.CardProgram> more = HELP.saying("+1 bleed");
        assertTrue(more.stream().allMatch(p -> p.traits().text().contains("+1") && p.traits().text().toLowerCase().contains("bleed")));
        assertTrue(more.size() > 200 && HELP.cards("burn").size() > 200, "all there are, however many");

        Ir.CardProgram govern = LIBRARY.registry().byName("Govern the Unaligned");
        String rules = HELP.rules(HELP.script(govern));
        assertTrue(rules.contains("mode [dom]") && !rules.contains("traits") && !rules.contains("ruling \""), rules);
        String card = "card 1000000 \"Mine\" {\n  traits { type: [ACTION] disciplines: [dom] text: \"\"\"" + govern.traits().text() + "\"\"\" }\n" + rules + "}\n";
        assertEquals(List.of(), CardScripts.compileCustom(CustomChecks.FIRST_ID, card, null).errors(), card);
    }
}
