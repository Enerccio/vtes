package com.github.enerccio.vtes.intellij;

import com.intellij.extapi.psi.ASTWrapperPsiElement;
import com.intellij.lang.ASTNode;
import com.intellij.lang.ParserDefinition;
import com.intellij.lang.PsiBuilder;
import com.intellij.lang.PsiParser;
import com.intellij.lexer.Lexer;
import com.intellij.openapi.project.Project;
import com.intellij.psi.FileViewProvider;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.tree.IFileElementType;
import com.intellij.psi.tree.TokenSet;
import org.jetbrains.annotations.NotNull;

/**
 * A light parser: the file is a flat list of tokens with every {@code { ... }} grouped into a BLOCK. That is all folding,
 * brace matching and context-sensitive completion need; syntax errors are reported by the real compiler (the build).
 */
public final class VtesParserDefinition implements ParserDefinition {
    @Override
    public @NotNull Lexer createLexer(Project project) {
        return new VtesLexer();
    }

    @Override
    public @NotNull PsiParser createParser(Project project) {
        return (root, builder) -> {
            PsiBuilder.Marker file = builder.mark();
            while (!builder.eof()) {
                item(builder);
            }
            file.done(root);
            return builder.getTreeBuilt();
        };
    }

    private static void item(PsiBuilder b) {
        if (b.getTokenType() == VtesTokens.LBRACE) {
            PsiBuilder.Marker block = b.mark();
            b.advanceLexer();
            while (!b.eof() && b.getTokenType() != VtesTokens.RBRACE) {
                item(b);
            }
            if (b.getTokenType() == VtesTokens.RBRACE) {
                b.advanceLexer();
            }
            block.done(VtesTokens.BLOCK);
        } else {
            b.advanceLexer();
        }
    }

    @Override
    public @NotNull IFileElementType getFileNodeType() {
        return VtesTokens.FILE;
    }

    @Override
    public @NotNull TokenSet getCommentTokens() {
        return VtesTokens.COMMENTS;
    }

    @Override
    public @NotNull TokenSet getStringLiteralElements() {
        return VtesTokens.STRINGS;
    }

    @Override
    public @NotNull TokenSet getWhitespaceTokens() {
        return TokenSet.create(TokenType.WHITE_SPACE);
    }

    @Override
    public @NotNull PsiElement createElement(ASTNode node) {
        return new ASTWrapperPsiElement(node);
    }

    @Override
    public @NotNull PsiFile createFile(@NotNull FileViewProvider viewProvider) {
        return new VtesFile(viewProvider);
    }
}
