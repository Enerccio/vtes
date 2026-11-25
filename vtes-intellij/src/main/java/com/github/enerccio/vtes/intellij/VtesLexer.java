package com.github.enerccio.vtes.intellij;

import com.intellij.lexer.LexerBase;
import com.intellij.psi.tree.IElementType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Hand-written lexer for the grammar's tokens. Every multi-line token (block comment, {@code """text"""}) is a single
 * token, so the lexer has no state and can restart anywhere.
 */
public final class VtesLexer extends LexerBase {
    private CharSequence buffer = "";
    private int endOffset;
    private int tokenStart;
    private int tokenEnd;
    private IElementType tokenType;

    @Override
    public void start(@NotNull CharSequence buffer, int startOffset, int endOffset, int initialState) {
        this.buffer = buffer;
        this.endOffset = endOffset;
        this.tokenEnd = startOffset;
        advance();
    }

    @Override
    public int getState() {
        return 0;
    }

    @Override
    public @Nullable IElementType getTokenType() {
        return tokenType;
    }

    @Override
    public int getTokenStart() {
        return tokenStart;
    }

    @Override
    public int getTokenEnd() {
        return tokenEnd;
    }

    @Override
    public @NotNull CharSequence getBufferSequence() {
        return buffer;
    }

    @Override
    public int getBufferEnd() {
        return endOffset;
    }

    @Override
    public void advance() {
        tokenStart = tokenEnd;
        if (tokenStart >= endOffset) {
            tokenType = null;
            return;
        }
        char c = buffer.charAt(tokenStart);
        int i = tokenStart + 1;
        if (Character.isWhitespace(c)) {
            while (i < endOffset && Character.isWhitespace(buffer.charAt(i))) {
                i++;
            }
            set(com.intellij.psi.TokenType.WHITE_SPACE, i);
        } else if (c == '/' && at(i) == '/') {
            while (i < endOffset && buffer.charAt(i) != '\n' && buffer.charAt(i) != '\r') {
                i++;
            }
            set(VtesTokens.LINE_COMMENT, i);
        } else if (c == '/' && at(i) == '*') {
            i++;
            while (i < endOffset && !(buffer.charAt(i) == '*' && at(i + 1) == '/')) {
                i++;
            }
            set(VtesTokens.BLOCK_COMMENT, Math.min(endOffset, i + 2));
        } else if (c == '"' && at(i) == '"' && at(i + 1) == '"') {
            i += 2;
            while (i < endOffset && !(buffer.charAt(i) == '"' && at(i + 1) == '"' && at(i + 2) == '"')) {
                i++;
            }
            set(VtesTokens.TEXT, Math.min(endOffset, i + 3));
        } else if (c == '"') {
            while (i < endOffset && buffer.charAt(i) != '"' && buffer.charAt(i) != '\n' && buffer.charAt(i) != '\r') {
                if (buffer.charAt(i) == '\\' && i + 1 < endOffset) {
                    i++;
                }
                i++;
            }
            set(VtesTokens.STRING, i < endOffset && buffer.charAt(i) == '"' ? i + 1 : i);
        } else if (c == '[') {
            int j = i;
            if (j < endOffset && isLetter(buffer.charAt(j))) {
                while (j < endOffset && (isLetter(buffer.charAt(j)) || buffer.charAt(j) == ' ')) {
                    j++;
                }
                if (j < endOffset && buffer.charAt(j) == ']') {
                    boolean lower = Character.isLowerCase(buffer.charAt(i));
                    set(lower ? VtesTokens.BRACKET_LOWER : VtesTokens.BRACKET_UPPER, j + 1);
                    return;
                }
            }
            set(VtesTokens.BAD, i);
        } else if (c >= '0' && c <= '9') {
            while (i < endOffset && Character.isDigit(buffer.charAt(i))) {
                i++;
            }
            set(VtesTokens.NUMBER, i);
        } else if (isLetter(c) || c == '_') {
            while (i < endOffset && (isLetter(buffer.charAt(i)) || buffer.charAt(i) == '_' || Character.isDigit(buffer.charAt(i)))) {
                i++;
            }
            String word = buffer.subSequence(tokenStart, i).toString();
            set(VtesTokens.KEYWORDS.contains(word) && !isMemberName(i) ? VtesTokens.KEYWORD : VtesTokens.IDENT, i);
        } else {
            switch (c) {
                case '{' -> set(VtesTokens.LBRACE, i);
                case '}' -> set(VtesTokens.RBRACE, i);
                case '(' -> set(VtesTokens.LPAREN, i);
                case ')' -> set(VtesTokens.RPAREN, i);
                case ',' -> set(VtesTokens.COMMA, i);
                case ':' -> set(VtesTokens.COLON, i);
                case ';' -> set(VtesTokens.SEMI, i);
                case '.' -> set(VtesTokens.DOT, i);
                case '#' -> set(VtesTokens.HASH, i);
                case '+', '-', '*', '/' -> set(VtesTokens.OPERATOR, i);
                case '=' -> set(VtesTokens.OPERATOR, at(i) == '=' ? i + 1 : i);
                case '!' -> set(at(i) == '=' ? VtesTokens.OPERATOR : VtesTokens.BAD, at(i) == '=' ? i + 1 : i);
                case '<', '>' -> set(VtesTokens.OPERATOR, at(i) == '=' ? i + 1 : i);
                default -> set(VtesTokens.BAD, i);
            }
        }
    }

    /** A keyword used as a property ({@code x.range}) or a named argument / trait name ({@code by: ...}) is a plain name. */
    private boolean isMemberName(int wordEnd) {
        int p = tokenStart - 1;
        while (p >= 0 && Character.isWhitespace(buffer.charAt(p))) {
            p--;
        }
        if (p >= 0 && buffer.charAt(p) == '.') {
            return true;
        }
        int n = wordEnd;
        while (n < endOffset && (buffer.charAt(n) == ' ' || buffer.charAt(n) == '\t')) {
            n++;
        }
        return n < endOffset && buffer.charAt(n) == ':';
    }

    private static boolean isLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private char at(int i) {
        return i < endOffset ? buffer.charAt(i) : '\0';
    }

    private void set(IElementType type, int end) {
        tokenType = type;
        tokenEnd = end;
    }
}
