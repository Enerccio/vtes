package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.grammar.VtesLexer;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The scripts in a page of the manual. A block that begins with {@code card} is a whole card. Before one that is a part of a card stands a comment which says
 * in what it stands, and which readers don't see:
 * <pre>
 * &lt;!-- in MASTER --&gt;            parts of a master card
 * &lt;!-- in MASTER ability --&gt;    parts of an ability of one
 * &lt;!-- in ACTION effect --&gt;     statements: also act, static, cost, passes
 * &lt;!-- in COMBAT if --&gt;         a condition, or a value
 * </pre>
 * Before a table it speaks of the first code in each row's second column. {@code wrong} in front of the {@code in}, or alone before a whole card, says that the script
 * has a fault, and the block after it is the message. {@code part}: the test table doesn't see everything the card does.
 */
final class ManualExamples {

    /** @param wrong the message that belongs to it, null when it has to be right */
    record Example(String page, int line, String written, String card, boolean whole, boolean part, String wrong) {

        /** What the compiler says of it. */
        CardScripts.Result compile() {
            return CardScripts.compileCustom(CustomChecks.FIRST_ID, card, null);
        }

        @Override
        public String toString() {
            return page + ":" + line + "\n" + written;
        }
    }

    private static final Pattern MARKER = Pattern.compile("<!-- (wrong|part|in)\\b ?(.*?) ?-->");
    private static final Pattern IN = Pattern.compile("(?:in )?([A-Z][A-Z ]*[A-Z])(?: ([a-z]+))?");
    private static final Pattern SELECTOR = Pattern.compile("mode((?: ?\\[[A-Za-z ]+])+)");
    private static final Pattern CODE = Pattern.compile("(?<!`)`([^`]+)`(?!`)");

    private ManualExamples() {
    }

    static List<Example> of(String page, String text) {
        List<Example> out = new ArrayList<>();
        List<String> lines = text.lines().toList();
        String marker = "";
        String said = "";
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            Matcher m = MARKER.matcher(line);
            if (m.matches()) {
                marker = m.group(1);
                said = m.group(2);
            } else if (line.startsWith("```kotlin")) {
                int from = ++i;
                while (!lines.get(i).equals("```")) {
                    i++;
                }
                String script = String.join("\n", lines.subList(from, i)) + "\n";
                String wrong = null;
                if (marker.equals("wrong")) {
                    int at = i + 1;
                    while (!lines.get(at).startsWith("```")) {
                        at++;
                    }
                    int end = at + 1;
                    while (!lines.get(end).equals("```")) {
                        end++;
                    }
                    wrong = String.join("\n", lines.subList(at + 1, end));
                }
                boolean whole = script.startsWith("card ");
                if (!whole && !said.isEmpty() || whole) {
                    out.add(new Example(page, from + 1, script, whole ? script : wrapped(said, script), whole, marker.equals("part"), wrong));
                } else {
                    throw new IllegalStateException(page + ":" + (from + 1) + ": a part of a card needs a comment that says what it is a part of");
                }
                marker = "";
                said = "";
            } else if (line.startsWith("|") && marker.equals("in")) {
                for (i += 2; i < lines.size() && lines.get(i).startsWith("|"); i++) {
                    Matcher code = CODE.matcher(lines.get(i).split("(?<!\\\\)\\|")[2]);
                    if (code.find()) {
                        out.add(new Example(page, i + 1, code.group(1), wrapped(said, code.group(1)), false, false, null));
                    }
                }
                marker = "";
                said = "";
            } else if (!line.isBlank() && !marker.isEmpty()) {
                throw new IllegalStateException(page + ":" + (i + 1) + ": the comment before it belongs to a script");
            }
        }
        return out;
    }

    // ---- a card around a part -----------------------------------------------------------------------------------------

    private static String wrapped(String in, String script) {
        Matcher m = IN.matcher(in);
        if (!m.matches()) {
            throw new IllegalStateException("What is this in? " + in);
        }
        String type = m.group(1);
        String part = m.group(2) == null ? "card" : m.group(2);
        String targets = targets(script);
        String body = switch (part) {
            case "card" -> script;
            case "ability" -> ability(targets + (script.contains("limit ") || script.contains("lock(self)") || script.contains("act ") ? "" : "limit 1 per turn ") + script);
            case "strike" -> "strike { " + script + (script.contains("effect") ? "" : " effect { damage(opponent, 1) }") + " }";
            case "act" -> "act other undirected { " + script + " }" + targets + " effect { gain_pool(you, 1) }";
            case "static" -> "static { " + script + " }";
            case "passes" -> "passes { " + script + " }";
            case "cost" -> ability(targets + "limit 1 per turn when any_time cost { " + script + " } effect { draw(you, 1) }");
            case "effect" -> targets + (type.equals("POLITICAL ACTION") ? "passes" : "effect") + " { " + script + " }";
            case "if" -> ability(targets + "limit 1 per turn " + when(script) + " effect { if (" + script + ") == (" + script + ") { draw(you, 1) } }");
            default -> throw new IllegalStateException("What is this in? " + in);
        };
        if (type.equals("ACTION") && !body.contains("act ")) {
            body = "act other undirected\n" + body;
        }
        if (type.equals("POLITICAL ACTION") && !body.contains("passes") && !body.contains("terms")) {
            body += "\npasses { draw(you, 1) }";
        }
        Set<String> markers = new LinkedHashSet<>();
        for (Matcher s = SELECTOR.matcher(body); s.find(); ) {
            markers.add(s.group(1).strip());
        }
        String disciplines = markers.stream().flatMap(x -> Pattern.compile("\\[([A-Za-z]{3})]").matcher(x).results()).map(r -> "[" + r.group(1).toLowerCase(Locale.ROOT) + "]").distinct()
                .collect(Collectors.joining(", "));
        String text = "An example." + (body.contains("replace until") ? " Do not replace until then." : "") + (Pattern.compile("mode \"").matcher(body).find() ? " Alternatively, another." : "")
                + markers.stream().map(x -> "\n" + x + " More.").collect(Collectors.joining());
        return "card 1000000 \"Example\" {\ntraits { type: [" + type + "] " + switch (type) {
            case "VAMPIRE" -> "clan: Caitiff capacity: 5 disciplines: [aus] sect: Camarilla group: ANY";
            case "ALLY" -> "pool_cost: 1 life: 1 strength: 1 bleed: 1";
            default -> (disciplines.isEmpty() ? "" : "disciplines: " + disciplines) + (Pattern.compile("\\bX\\b").matcher(body).find() ? " blood_cost: X" : "");
        } + " text: \"\"\"" + text + "\"\"\" }\n" + body + "\n}";
    }

    private static String ability(String members) {
        return "ability \"example\" { " + members + (members.contains("effect ") || members.contains("passes ") ? "" : " effect { draw(you, 1) }") + (members.contains("when ") || members.contains("act ") ? "" : " when any_time") + " }";
    }

    /** The moment at which what a condition speaks of is there. */
    private static String when(String condition) {
        return "when " + Map.of("action", "during_action", "blocker", "block_attempted", "combat", "before_range", "opponent", "before_range", "referendum", "polling", "played", "as_played",
                "damage", "damage_prevention").entrySet().stream().filter(e -> Pattern.compile("\\b" + e.getKey() + "\\b(?!\\()").matcher(condition).find()).map(Map.Entry::getValue).sorted().findFirst().orElse("any_time");
    }

    /** Names that stand for something the reader has chosen: v is a vampire, m a minion, c a card, p a player. */
    private static String targets(String script) {
        StringBuilder out = new StringBuilder();
        Set<String> seen = new LinkedHashSet<>();
        VtesLexer lexer = new VtesLexer(CharStreams.fromString(script));
        lexer.removeErrorListeners();
        List<? extends Token> tokens = lexer.getAllTokens();
        tokens.stream().filter(t -> t.getType() == VtesLexer.ID).forEach(t -> seen.add(t.getText()));
        Map.of("v", "vampire", "m", "minion", "c", "card", "p", "methuselah").entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            if (seen.contains(e.getKey()) && !Pattern.compile("\\b" + e.getKey() + ": [a-z]|let " + e.getKey() + " ").matcher(script).find()) {
                out.append("target ").append(e.getKey()).append(": ").append(e.getValue()).append(' ');
            }
        });
        return out.toString();
    }

    // ---- words in the text --------------------------------------------------------------------------------------------

    private static final Pattern WORD = Pattern.compile("(?<!\\w)(?:[a-z]+(?:_[a-z]+)+|[a-z]+(?=\\())");
    private static final Set<String> TRAITS = Set.of("pool_cost", "blood_cost", "conviction_cost", "burn_option", "plays_as_capacity");

    /** Words of the language that a page names between its scripts, and that don't exist. */
    static List<String> unknown(String page, String text, Set<String> known) {
        List<String> out = new ArrayList<>();
        boolean block = false;
        for (String line : text.lines().toList()) {
            if (line.startsWith("```")) {
                block = !block;
            } else if (!block) {
                for (Matcher m = CODE.matcher(line); m.find(); ) {
                    WORD.matcher(m.group(1).replaceAll("\"[^\"]*\"", "")).results().map(r -> r.group()).filter(w -> !known.contains(w) && !TRAITS.contains(w) && Catalog.constant(w).isEmpty()
                            && !Catalog.TAGS.contains(w)).forEach(w -> out.add(page + ": " + w + " in " + m.group()));
                }
            }
        }
        return out;
    }
}
