package com.github.enerccio.vtes.intellij;

import com.intellij.codeInsight.completion.CompletionType;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class VtesPluginTest extends BasePlatformTestCase {
    private static final String CARD = """
            card 101654 "Test" {
              tags frenzy
              traits {
                type: [COMBAT]
                text: \"\"\"line one
            line two\"\"\"
              }
              when strike_declared
              effect {
                end_combat(abort: true)
                if not this.in_combat { together { lock(this); send_to_torpor(this) } }
              }
            }
            """;

    public void testFoldsBlocksAndText() {
        myFixture.configureByText("a.vtes", CARD);
        var regions = new VtesFoldingBuilder().buildFoldRegions(myFixture.getFile(), myFixture.getEditor().getDocument(), false);
        // card, traits, text, effect, if-block's body is on one line (not folded)
        assertTrue("regions: " + regions.length, regions.length >= 4);
    }

    public void testCompletesPrimitivesInEffect() {
        myFixture.configureByText("a.vtes", "card 1 \"x\" {\n  effect {\n    end_c<caret>\n  }\n}\n");
        myFixture.complete(CompletionType.BASIC);
        List<String> items = myFixture.getLookupElementStrings();
        assertTrue(String.valueOf(items), items == null || items.contains("end_combat"));
    }

    public void testTimingAfterWhen() {
        myFixture.configureByText("a.vtes", "card 1 \"x\" {\n  when <caret>\n}\n");
        myFixture.complete(CompletionType.BASIC);
        List<String> items = myFixture.getLookupElementStrings();
        assertNotNull(items);
        assertTrue(items.contains("strike_declared"));
        assertFalse(items.contains("effect"));
    }

    public void testMembersInCard() {
        myFixture.configureByText("a.vtes", "card 1 \"x\" {\n  <caret>\n}\n");
        myFixture.complete(CompletionType.BASIC);
        List<String> items = myFixture.getLookupElementStrings();
        assertNotNull(items);
        assertTrue(items.contains("effect") && items.contains("traits"));
    }

    /** Members are not separated by semicolons: a mode block after a {@code tags} line is still a mode block. */
    public void testMembersInModeAfterTagsLine() {
        myFixture.configureByText("a.vtes", "card 1 \"x\" {\n  tags frenzy\n  mode [pre] {\n    <caret>\n  }\n}\n");
        myFixture.complete(CompletionType.BASIC);
        List<String> items = myFixture.getLookupElementStrings();
        assertNotNull(items);
        assertTrue(String.valueOf(items), items.contains("effect") && !items.contains("together"));
    }

    public void testDocForPrimitive() throws Exception {
        myFixture.configureByText("a.vtes", "card 1 \"x\" {\n  effect { lo<caret>ck(this) }\n}\n");
        var el = myFixture.getFile().findElementAt(myFixture.getCaretOffset());
        String doc = new VtesDocumentationProvider().generateDoc(el, el);
        assertNotNull(doc);
        assertTrue(doc, doc.contains("Lock a minion"));
    }

    public void testRealScriptsLexWithoutBadCharacters() throws Exception {
        Path dir = Path.of(System.getProperty("vtes.scripts", "../vtes-scripts/src/main/resources/cards"));
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (var files = Files.walk(dir)) {
            for (Path f : files.filter(x -> x.toString().endsWith(".vtes")).limit(300).toList()) {
                VtesLexer lexer = new VtesLexer();
                String text = Files.readString(f);
                lexer.start(text);
                while (lexer.getTokenType() != null) {
                    assertNotSame(f + " @" + lexer.getTokenStart(), VtesTokens.BAD, lexer.getTokenType());
                    lexer.advance();
                }
            }
        }
    }
}
