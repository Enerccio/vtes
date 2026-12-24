package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.csv.CsvImport;
import com.github.enerccio.vtes.dsl.grammar.VtesLexer;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.dsl.parse.ScriptParser;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The name and the traits in a script's text, read without its rules (which may be half written) and changed in place: only the value
 * of what changed is written anew, so comments, the order, and what is not known stay as they are.
 */
public final class ScriptTraits {

    /**
     * @param name    as the first line has it
     * @param traits  null when they can't be read
     * @param problem why not, null when they can
     * @param line    where the problem is, 0 for nowhere
     */
    public record Read(String name, Ir.Traits traits, String problem, int line) {
    }

    /** Where a trait stands: from its name to the end of its value, and where the value begins. */
    private record Span(String name, int begin, int value, int end) {
    }

    private final String script;
    private int[] at;
    private Token name;
    private String problem;
    private int problemLine;
    /** Of the traits block: after its opening bracket, and at its closing one. */
    private int open = -1;
    private int close = -1;
    private int line;
    private final List<Span> spans = new ArrayList<>();
    private Ir.Traits traits;

    private ScriptTraits(String script) {
        this.script = script;
        scan();
        if (problem == null) {
            values();
        }
    }

    public static Read read(String script) {
        ScriptTraits s = new ScriptTraits(script);
        return new Read(s.name == null ? null : unquoted(s.name.getText()), s.problem == null ? s.traits : null, s.problem, s.problemLine);
    }

    /**
     * The script with this name and these traits.
     *
     * @throws IllegalArgumentException when the script's traits can't be read
     */
    public static String write(String script, String name, Ir.Traits traits) {
        ScriptTraits s = new ScriptTraits(script);
        if (s.problem != null) {
            throw new IllegalArgumentException(s.problem);
        }
        return s.written(name, traits);
    }

    /** The traits as a script writes them, in the order of the scripts, without those that are not given. */
    static Map<String, String> values(Ir.Traits t) {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("type", t.types().isEmpty() ? null : String.join(" ", t.types().stream().map(x -> "[" + x + "]").toList()));
        out.put("pool_cost", t.poolCost());
        out.put("blood_cost", t.bloodCost());
        out.put("conviction_cost", t.convictionCost());
        out.put("burn_option", t.burnOption() ? "true" : null);
        out.put("clan", t.clans().isEmpty() ? null : String.join(", ", t.clans().stream().map(c -> c.replace(' ', '_')).toList()));
        out.put("capacity", text(t.capacity()));
        out.put("disciplines", !t.disciplines().isEmpty() ? String.join(", ", t.disciplines().stream()
                .map(g -> String.join(" ", g.stream().map(DisciplineLevel::toString).toList())).toList()) : t.crypt() ? "none" : null);
        out.put("sect", t.sect());
        out.put("title", t.title());
        out.put("city", t.city() == null ? null : CsvImport.quote(t.city()));
        out.put("path", t.path() == null ? null : CsvImport.quote(t.path()));
        out.put("group", t.group());
        out.put("advanced", t.advanced() ? "true" : null);
        out.put("requirement", t.requirement() == null ? null : CsvImport.quote(t.requirement()));
        out.put("life", text(t.life()));
        out.put("strength", text(t.strength()));
        out.put("bleed", text(t.bleed()));
        out.put("plays_as_capacity", text(t.playsAsCapacity()));
        out.put("text", cardText(t.written()));
        out.values().removeIf(Objects::isNull);
        return out;
    }

    private static String text(Integer i) {
        return i == null ? null : i.toString();
    }

    /** The quotes that end a text can't be in it, nor can it end in one. */
    private static String cardText(String s) {
        String t = s.replace("\r\n", "\n").replace('\r', '\n');
        while (t.contains("\"\"\"")) {
            t = t.replace("\"\"\"", "\"\" \"");
        }
        return "\"\"\"" + t + (t.endsWith("\"") ? " " : "") + "\"\"\"";
    }

    // ---- reading ------------------------------------------------------------------------------------------------

    private void fail(String why, int line) {
        problem = why;
        problemLine = line;
    }

    /** Finds the name and where each trait stands. */
    private void scan() {
        VtesLexer lexer = new VtesLexer(CharStreams.fromString(script));
        lexer.removeErrorListeners();
        List<? extends Token> tokens = lexer.getAllTokens();
        // the lexer counts code points
        at = new int[script.codePointCount(0, script.length()) + 1];
        for (int i = 0, c = 0; c < at.length; c++) {
            at[c] = i;
            i += i < script.length() ? Character.charCount(script.codePointAt(i)) : 0;
        }
        if (tokens.size() < 4 || !tokens.get(0).getText().equals("card") || tokens.get(1).getType() != VtesLexer.INT || tokens.get(2).getType() != VtesLexer.STRING
                || !tokens.get(3).getText().equals("{")) {
            fail("the script doesn't begin with card, its number, its name in quotes and {", 1);
            return;
        }
        name = tokens.get(2);
        int depth = 1;
        int blocks = 0;
        for (int i = 4; i < tokens.size() && depth > 0; i++) {
            String t = tokens.get(i).getText();
            if (t.equals("{")) {
                depth++;
            } else if (t.equals("}")) {
                depth--;
            } else if (depth == 1 && t.equals("traits") && i + 1 < tokens.size() && tokens.get(i + 1).getText().equals("{")) {
                if (++blocks > 1) {
                    fail("the script has more than one traits block", tokens.get(i).getLine());
                    return;
                }
                i = block(tokens, i + 1);
                if (problem != null) {
                    return;
                }
            }
        }
        if (blocks == 0) {
            fail("the script has no traits block", 1);
        }
    }

    /** @return the closing bracket's place in the tokens */
    private int block(List<? extends Token> tokens, int first) {
        line = tokens.get(first).getLine();
        open = after(tokens.get(first));
        int depth = 0;
        int begun = -1;
        for (int i = first + 1; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            String s = t.getText();
            boolean end = depth == 0 && s.equals("}");
            boolean trait = depth == 0 && !end && i + 1 < tokens.size() && tokens.get(i + 1).getText().equals(":") && s.matches("[A-Za-z_]\\w*");
            if ((end || trait) && begun >= 0) {
                int value = begun + 2 < i ? before(tokens.get(begun + 2)) : after(tokens.get(begun + 1));
                spans.add(new Span(tokens.get(begun).getText(), before(tokens.get(begun)), value, after(tokens.get(i - 1))));
            }
            if (end) {
                close = before(t);
                return i;
            }
            if (trait) {
                begun = i++;
            } else if (begun < 0) {
                fail("the traits block has something that is no trait: " + s, t.getLine());
                return i;
            } else if (s.equals("(") || s.equals("{")) {
                depth++;
            } else if (s.equals(")") || s.equals("}")) {
                depth--;
            }
        }
        fail("the traits block is not closed", line);
        return tokens.size();
    }

    private int before(Token t) {
        return at[t.getStartIndex()];
    }

    private int after(Token t) {
        return at[t.getStopIndex() + 1];
    }

    /** Compiles the block on its own. */
    private void values() {
        String alone = "card 1 \"x\" { traits {" + script.substring(open, close) + "} }";
        List<Diagnostic> found = new ArrayList<>(CustomChecks.shape("traits", alone));
        ScriptParser.Result r = found.isEmpty() ? ScriptParser.parse("traits", alone) : null;
        if (r != null) {
            found.addAll(r.diagnostics());
        }
        if (found.isEmpty()) {
            traits = new TraitCompiler(found, true).compile(r.cards().getFirst());
        }
        if (!found.isEmpty()) {
            Ast.Pos p = found.getFirst().pos();
            fail(found.getFirst().message(), p == null ? line : line + p.line() - 1);
        }
    }

    // ---- writing ------------------------------------------------------------------------------------------------

    private String written(String to, Ir.Traits now) {
        Map<String, String> was = values(traits);
        Map<String, String> want = values(now);
        // from the end, so that what stands before keeps its place
        record Edit(int from, int to, String text) {
        }
        List<Edit> edits = new ArrayList<>();
        Map<Integer, List<String>> put = new LinkedHashMap<>();
        for (String t : ORDER) {
            Span has = spans.stream().filter(s -> s.name().equals(t)).findFirst().orElse(null);
            String v = want.get(t);
            if (Objects.equals(v, was.get(t)) && (has != null || v == null || t.equals("text") && now.written().isEmpty() || t.equals("disciplines") && v.equals("none"))) {
                continue;
            }
            if (has != null && v != null) {
                edits.add(new Edit(has.value(), has.end(), v));
            } else if (has != null) {
                int from = has.begin();
                int end = has.end();
                int start = script.lastIndexOf('\n', from - 1) + 1;
                int rest = script.indexOf('\n', end);
                if (start > open && rest >= 0 && rest < close && script.substring(start, from).isBlank() && script.substring(end, rest).isBlank()) {
                    from = start;
                    end = rest + 1;
                } else {
                    while (end < close && script.charAt(end) == ' ') {
                        end++;
                    }
                }
                edits.add(new Edit(from, end, ""));
            } else if (v != null) {
                Span before = spans.stream().filter(s -> ORDER.contains(s.name()) && ORDER.indexOf(s.name()) < ORDER.indexOf(t))
                        .max(Comparator.comparingInt(s -> ORDER.indexOf(s.name()))).orElse(null);
                put.computeIfAbsent(before == null ? open : before.end(), k -> new ArrayList<>()).add(t + ": " + v);
            }
        }
        put.forEach((where, lines) -> {
            // a new trait has a line of its own, unless the block is written on one line
            int rest = script.indexOf('\n', where);
            boolean own = rest >= 0 && rest < close && (script.substring(where, rest).isBlank() || script.substring(where, rest).strip().startsWith("//"));
            if (own) {
                String indent = "\n" + indent();
                edits.add(new Edit(rest, rest, indent + String.join(indent, lines)));
            } else {
                edits.add(new Edit(where, where, " " + String.join(" ", lines) + (where == open ? " " : "")));
            }
        });
        if (!unquoted(name.getText()).equals(to)) {
            edits.add(new Edit(before(name), after(name), CsvImport.quote(to)));
        }
        edits.sort(Comparator.comparingInt(Edit::from).reversed());
        StringBuilder out = new StringBuilder(script);
        edits.forEach(e -> out.replace(e.from(), e.to(), e.text()));
        return out.toString();
    }

    private static final List<String> ORDER = List.of("type", "pool_cost", "blood_cost", "conviction_cost", "burn_option", "clan", "capacity", "disciplines", "sect", "title",
            "city", "path", "group", "advanced", "requirement", "life", "strength", "bleed", "plays_as_capacity", "text");

    /** That of the first trait which begins a line. */
    private String indent() {
        for (Span s : spans) {
            String before = script.substring(script.lastIndexOf('\n', s.begin() - 1) + 1, s.begin());
            if (before.isBlank()) {
                return before;
            }
        }
        return "    ";
    }

    private static String unquoted(String s) {
        return s.substring(1, s.length() - 1).replaceAll("\\\\(.)", "$1");
    }
}
