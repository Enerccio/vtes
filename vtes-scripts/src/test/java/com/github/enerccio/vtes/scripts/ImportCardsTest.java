package com.github.enerccio.vtes.scripts;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.dsl.CardScripts;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImportCardsTest {

    @Test
    void skeletonHasTraitsRequirementAndModes() {
        Card parity = TestData.CARDS.find(101353).orElseThrow();
        String s = ImportCards.skeleton(parity);
        assertTrue(s.startsWith("card 101353 \"Parity Shift\" {\n  traits {\n    type: [POLITICAL ACTION]\n"), s);
        assertTrue(s.contains("  requires this.title in {prince, justicar}\n"), s);

        String scalpel = ImportCards.skeleton(TestData.CARDS.find(101686).orElseThrow());
        assertTrue(scalpel.contains("  mode [cel][pre] {\n  }\n  mode [CEL][PRE] {\n  }\n"), scalpel);
        assertTrue(scalpel.contains("    disciplines: [cel] [pre]\n"), scalpel);
    }

    /** A skeleton compiles except for the rules nobody has written yet. */
    @Test
    void skeletonCompilesUpToTheMissingRules() {
        String s = ImportCards.skeleton(TestData.CARDS.find(101225).orElseThrow()); // Misdirection
        CardScripts.Result r = CardScripts.compile(Map.of("s.vtes", s), null);
        assertEquals(1, r.errors().size(), r.errors().toString());
        assertTrue(r.errors().getFirst().message().contains("the script has no rules"));
    }

    /** 33 card names contain quotes (Felix "Fix" Hessian): the skeleton escapes them, and the name survives a compile. */
    @Test
    void namesWithQuotesAreEscaped() {
        Card felix = TestData.CARDS.find(100719).orElseThrow();
        String s = ImportCards.skeleton(felix);
        assertTrue(s.startsWith("card 100719 \"Felix \\\"Fix\\\" Hessian\" {\n"), s);
        CardScripts.Result r = CardScripts.compile(Map.of("s.vtes", s), null);
        assertTrue(r.errors().stream().noneMatch(d -> d.message().startsWith("syntax")), r.errors().toString());
        assertEquals(felix.name(), r.scripts().cards().getFirst().name());
        assertEquals(s, ImportCards.withTraits(s, felix));
    }

    @Test
    void updateReplacesOnlyTheTraits() {
        Card misdirection = TestData.CARDS.find(101225).orElseThrow();
        String script = "card 101225 \"Misdirection\" {\n  traits {\n    type: [MASTER]\n    text: \"\"\"old\"\"\"\n  }\n"
                + "  target m: minion\n  effect { lock(m) }\n}\n";
        String updated = ImportCards.withTraits(script, misdirection);
        assertTrue(updated.contains("text: \"\"\"Lock a minion.\"\"\""), updated);
        assertTrue(updated.endsWith("  target m: minion\n  effect { lock(m) }\n}\n"), updated);
        assertEquals(updated, ImportCards.withTraits(updated, misdirection));
        // a script without traits gets them under its header
        String bare = "card 101225 \"Misdirection\" {\n  target m: minion\n  effect { lock(m) }\n}\n";
        assertEquals(updated, ImportCards.withTraits(bare, misdirection));
    }
}
