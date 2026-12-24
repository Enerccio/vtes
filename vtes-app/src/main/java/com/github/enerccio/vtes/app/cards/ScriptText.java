package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.cards.CardType;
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

    private static final Pattern HEADER = Pattern.compile("(?m)^\\s*card\\s+\\d+\\s+\"((?:[^\"\\\\\\n]|\\\\.)*)\"");
    private static final String COPY = "A copy of ";
    private static final int NAME = 60;

    private ScriptText() {
    }

    /** A card with a name and a type, which can be published once it has a text and rules. */
    static String fresh(int number, String name, boolean crypt) {
        String traits = crypt ? """
                    type: [%s]
                    clan: Caitiff
                    capacity: 1
                    group: ANY
                    sect: Camarilla
                    text: \"""Camarilla.\"""
                """.formatted(CardType.VAMPIRE.name()) : """
                    type: [%s]
                    text: \"""\"""
                """.formatted(CardType.MASTER.name());
        return "card " + number + " " + quoted(name) + " {\n  traits {\n" + traits + "  }\n}\n";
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

    /** The name in the script's first line, null when it has none that a card can have. */
    static String name(String script) {
        Matcher m = HEADER.matcher(script);
        String name = m.find() ? m.group(1).replaceAll("\\\\(.)", "$1") : null;
        return name == null || CustomChecks.nameProblem(name).isPresent() ? null : name;
    }

    private static String quoted(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
