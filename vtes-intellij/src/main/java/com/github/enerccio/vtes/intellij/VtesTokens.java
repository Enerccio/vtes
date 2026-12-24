package com.github.enerccio.vtes.intellij;

import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.tree.IFileElementType;
import com.intellij.psi.tree.TokenSet;

import java.util.Set;

public interface VtesTokens {
    final class T extends IElementType {
        T(String name) {
            super(name, VtesLanguage.INSTANCE);
        }
    }

    IElementType LINE_COMMENT = new T("LINE_COMMENT");
    IElementType BLOCK_COMMENT = new T("BLOCK_COMMENT");
    /** {@code """..."""}: card text, kept exactly. */
    IElementType TEXT = new T("TEXT");
    IElementType STRING = new T("STRING");
    /** {@code [pre]}: an inferior discipline (lowercase). */
    IElementType BRACKET_LOWER = new T("BRACKET_LOWER");
    /** {@code [PRE]}, {@code [ACTION MODIFIER]}: a superior discipline or a card type (uppercase). */
    IElementType BRACKET_UPPER = new T("BRACKET_UPPER");
    IElementType NUMBER = new T("NUMBER");
    IElementType KEYWORD = new T("KEYWORD");
    IElementType IDENT = new T("IDENT");
    IElementType LBRACE = new T("LBRACE");
    IElementType RBRACE = new T("RBRACE");
    IElementType LPAREN = new T("LPAREN");
    IElementType RPAREN = new T("RPAREN");
    IElementType COMMA = new T("COMMA");
    IElementType COLON = new T("COLON");
    IElementType SEMI = new T("SEMI");
    IElementType DOT = new T("DOT");
    IElementType HASH = new T("HASH");
    IElementType OPERATOR = new T("OPERATOR");
    IElementType BAD = TokenType.BAD_CHARACTER;

    /** A {@code { ... }} block, the unit folding works on. */
    IElementType BLOCK = new IElementType("BLOCK", VtesLanguage.INSTANCE);
    IFileElementType FILE = new IFileElementType(VtesLanguage.INSTANCE);

    TokenSet COMMENTS = TokenSet.create(LINE_COMMENT, BLOCK_COMMENT);
    TokenSet STRINGS = TokenSet.create(STRING, TEXT);

    /** Words that start a member or a statement, or join a clause. Used as keywords unless after a dot or before a colon. */
    Set<String> KEYWORDS = Set.of(
            "card", "traits", "tags", "mode", "requires", "when", "if", "else", "target", "in", "where", "hidden", "cost",
            "effect", "terms", "passes", "act", "at", "replace", "until", "limit", "per", "shared", "holding_limit", "tag",
            "static", "during", "on", "ability", "strike", "range", "by", "ruling", "native", "together", "choose", "for",
            "each", "let", "may", "either", "or", "and", "not", "lasting", "grant", "draft", "as", "true", "false");
}
