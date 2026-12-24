package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.grammar.VtesLexer;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.scripts.CardScriptSources;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The text of scripts as far as the app writes it: a new card's, and a copy's. */
final class ScriptText {

    /** A name is far shorter than what is taken here. */
    private static final Pattern HEADER = Pattern.compile("(?m)^\\s*card\\s+\\d+\\s+\"((?:[^\"\\\\\\n]|\\\\.){0,300})\"");
    /** The block as the official scripts have it. */
    private static final Pattern DRAFT = Pattern.compile("(?ms)^  draft \\{(?: }|.*?^  })\\n");
    private static final String COPY = "A copy of ";
    private static final int NAME = 60;

    private ScriptText() {
    }

    /** The script of an official card. */
    static String official(Ir.CardProgram card) {
        try (InputStream in = CardScriptSources.class.getClassLoader().getResourceAsStream("cards/" + card.file())) {
            if (in == null) {
                throw new IllegalStateException("the script of " + card.name() + " is not there");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The script of an official card without its draft effect, which is no part of what the card does in most games. */
    static String printed(Ir.CardProgram card) {
        return card.draft() == null ? official(card) : DRAFT.matcher(official(card)).replaceFirst("");
    }

    static String copyName(String name) {
        String n = COPY + name;
        return n.codePointCount(0, n.length()) <= NAME ? n : n.substring(0, n.offsetByCodePoints(0, NAME)).strip();
    }

    /** The script under another number and name, without what is for official cards only (its rulings). */
    static String copied(String script, int number, String name) {
        VtesLexer lexer = new VtesLexer(CharStreams.fromString(script));
        lexer.removeErrorListeners();
        List<? extends Token> tokens = lexer.getAllTokens().stream().filter(t -> t.getChannel() == Token.DEFAULT_CHANNEL).toList();
        // the lexer counts code points
        int[] at = new int[script.codePointCount(0, script.length()) + 1];
        for (int i = 0, c = 0; c < at.length; c++) {
            at[c] = i;
            i += i < script.length() ? Character.charCount(script.codePointAt(i)) : 0;
        }
        StringBuilder out = new StringBuilder();
        int from = 0;
        boolean headed = false;
        for (int i = 0; i + 1 < tokens.size(); i++) {
            Token t = tokens.get(i);
            Token next = tokens.get(i + 1);
            if (!headed && t.getText().equals("card") && i + 2 < tokens.size() && next.getType() == VtesLexer.INT) {
                out.append(script, from, at[next.getStartIndex()]).append(number).append(' ').append(quoted(name));
                from = at[tokens.get(i + 2).getStopIndex() + 1];
                headed = true;
            } else if ((t.getText().equals("ruling") || t.getText().equals("native")) && next.getType() == VtesLexer.STRING) {
                int last = i + 1;
                if (last + 2 < tokens.size() && tokens.get(last + 1).getText().equals(":") && tokens.get(last + 2).getType() == VtesLexer.STRING) {
                    last += 2;
                }
                int begin = at[t.getStartIndex()];
                int end = at[tokens.get(last).getStopIndex() + 1];
                int line = script.lastIndexOf('\n', begin - 1) + 1;
                int rest = script.indexOf('\n', end);
                if (script.substring(line, begin).isBlank() && rest >= 0 && script.substring(end, rest).isBlank()) {
                    begin = line;
                    end = rest + 1;
                }
                out.append(script, from, Math.max(from, begin));
                from = end;
                i = last;
            }
        }
        return out.append(script.substring(from)).toString();
    }

    /** The script without its first line, its traits and what is for official cards only: what is left are the rules, at the margin. */
    static String rules(String script) {
        String own = copied(script, 1, "x");
        VtesLexer lexer = new VtesLexer(CharStreams.fromString(own));
        lexer.removeErrorListeners();
        List<? extends Token> tokens = lexer.getAllTokens().stream().filter(t -> t.getChannel() == Token.DEFAULT_CHANNEL).toList();
        int from = -1;
        int to = -1;
        int depth = 0;
        boolean traits = false;
        for (Token t : tokens) {
            if (t.getText().equals("{")) {
                depth++;
                from = depth == 1 ? t.getStopIndex() + 1 : from;
            } else if (t.getText().equals("}")) {
                depth--;
                if (depth == 1 && traits) {
                    from = t.getStopIndex() + 1;
                    traits = false;
                } else if (depth == 0) {
                    to = t.getStartIndex();
                }
            } else if (depth == 1 && t.getText().equals("traits")) {
                traits = true;
            }
        }
        if (from < 0 || to < from) {
            return "";
        }
        return own.substring(own.offsetByCodePoints(0, from), own.offsetByCodePoints(0, to)).stripTrailing().stripIndent().strip() + "\n";
    }

    /** The name in the script's first line, null when it has none that a card can have. */
    static String name(String script) {
        Matcher m = HEADER.matcher(script);
        String name = m.find() ? m.group(1).replaceAll("\\\\(.)", "$1") : null;
        return name == null || CustomChecks.nameProblem(name).isPresent() ? null : name;
    }

    static String quoted(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
