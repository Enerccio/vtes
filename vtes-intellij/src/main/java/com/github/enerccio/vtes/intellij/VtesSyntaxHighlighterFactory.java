package com.github.enerccio.vtes.intellij;

import com.intellij.lexer.Lexer;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase;
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.tree.IElementType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public final class VtesSyntaxHighlighterFactory extends SyntaxHighlighterFactory {
    @Override
    public @NotNull SyntaxHighlighterBase getSyntaxHighlighter(@Nullable Project project, @Nullable VirtualFile file) {
        return new Highlighter();
    }

    /** Token-level colors; the annotator adds the meaning-level ones (primitives, timings, properties). */
    static final class Highlighter extends SyntaxHighlighterBase {
        private static final Map<IElementType, TextAttributesKey> KEYS = Map.ofEntries(
                Map.entry(VtesTokens.KEYWORD, VtesColors.KEYWORD),
                Map.entry(VtesTokens.NUMBER, VtesColors.NUMBER),
                Map.entry(VtesTokens.STRING, VtesColors.STRING),
                Map.entry(VtesTokens.TEXT, VtesColors.CARD_TEXT),
                Map.entry(VtesTokens.LINE_COMMENT, VtesColors.LINE_COMMENT),
                Map.entry(VtesTokens.BLOCK_COMMENT, VtesColors.BLOCK_COMMENT),
                Map.entry(VtesTokens.BRACKET_LOWER, VtesColors.DISCIPLINE_INFERIOR),
                Map.entry(VtesTokens.BRACKET_UPPER, VtesColors.DISCIPLINE_SUPERIOR),
                Map.entry(VtesTokens.IDENT, VtesColors.IDENTIFIER),
                Map.entry(VtesTokens.LBRACE, VtesColors.BRACES),
                Map.entry(VtesTokens.RBRACE, VtesColors.BRACES),
                Map.entry(VtesTokens.LPAREN, VtesColors.PARENTHESES),
                Map.entry(VtesTokens.RPAREN, VtesColors.PARENTHESES),
                Map.entry(VtesTokens.COMMA, VtesColors.COMMA),
                Map.entry(VtesTokens.SEMI, VtesColors.SEMICOLON),
                Map.entry(VtesTokens.DOT, VtesColors.DOT),
                Map.entry(VtesTokens.OPERATOR, VtesColors.OPERATOR),
                Map.entry(VtesTokens.BAD, VtesColors.BAD));

        @Override
        public @NotNull Lexer getHighlightingLexer() {
            return new VtesLexer();
        }

        @Override
        public TextAttributesKey @NotNull [] getTokenHighlights(IElementType type) {
            return pack(KEYS.get(type));
        }
    }
}
