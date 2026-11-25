package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.cards.Rulings;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ast.Ast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks a script against the card data, so a script can't drift from the card it claims to be: the name, the modes
 * against the {@code [dis]} markers of the card text, the keyword tags the text implies, delayed replacement, and that
 * cited rulings exist for the card. The CSV text stays authoritative; the script must agree with it.
 */
public final class CardDataCheck {

    private static final Pattern MARKERS = Pattern.compile("^((?:\\[[^\\]]+]\\s*)+)");
    private static final Pattern ONE_MARKER = Pattern.compile("\\[([^\\]]+)]");

    /** Keyword in the card text → tag the script must carry. Checked on the first line, where keywords are printed. */
    private static final Map<Pattern, String> KEYWORDS = new LinkedHashMap<>();

    static {
        KEYWORDS.put(Pattern.compile("^Unique\\b"), "unique");
        KEYWORDS.put(Pattern.compile("\\blocation\\b", Pattern.CASE_INSENSITIVE), "location");
        KEYWORDS.put(Pattern.compile("\\bHunting ground\\b", Pattern.CASE_INSENSITIVE), "hunting_ground");
        KEYWORDS.put(Pattern.compile("^Trifle\\."), "trifle");
        KEYWORDS.put(Pattern.compile("^Boon\\."), "boon");
        KEYWORDS.put(Pattern.compile("^Title\\."), "title");
        KEYWORDS.put(Pattern.compile("^Weapon\\b"), "weapon");
        KEYWORDS.put(Pattern.compile("^Weapon: gun\\b"), "gun");
        KEYWORDS.put(Pattern.compile("^Vehicle\\."), "vehicle");
        KEYWORDS.put(Pattern.compile("\\bFrenzy\\."), "frenzy");
        KEYWORDS.put(Pattern.compile("^Master: out-of-turn\\b"), "out_of_turn");
    }

    private CardDataCheck() {
    }

    public static void check(Ast.CardDecl decl, Card card, Rulings rulings, List<Diagnostic> out) {
        if (!decl.name().equals(card.name())) {
            out.add(Diagnostic.error(decl.pos(), "card " + decl.id() + " is named \"" + card.name() + "\" in the CSV, not \""
                    + decl.name() + "\""));
        }
        List<Ast.Mode> modes = new ArrayList<>();
        Set<String> tags = new HashSet<>();
        boolean replace = false;
        List<Ast.Ruling> cited = new ArrayList<>();
        for (Ast.Member m : decl.members()) {
            collect(m, modes, tags, cited);
            replace |= m instanceof Ast.Replace;
        }
        for (Ast.Mode mode : modes) {
            for (Ast.Member m : mode.members()) {
                collect(m, new ArrayList<>(), tags, cited);
                replace |= m instanceof Ast.Replace;
            }
        }
        if (card instanceof Card.Library lib) {
            checkModes(decl, lib, modes, out);
            checkDisciplines(lib, modes, out);
        }
        String text = card.text();
        String firstLine = text.lines().findFirst().orElse("");
        for (Map.Entry<Pattern, String> k : KEYWORDS.entrySet()) {
            if (k.getKey().matcher(firstLine).find() && !tags.contains(k.getValue())) {
                out.add(Diagnostic.error(decl.pos(), "the card text says \"" + firstLine.trim() + "\": add tag " + k.getValue()));
            }
        }
        if (text.contains("(limited)") && !tags.contains("limited")) {
            out.add(Diagnostic.error(decl.pos(), "the card text says (limited): add tag limited"));
        }
        boolean textDelays = text.contains("Do not replace until");
        if (textDelays != replace) {
            out.add(Diagnostic.error(decl.pos(), textDelays ? "the card text delays replacement: add 'replace until ...'"
                    : "'replace until' but the card text has no \"Do not replace until\""));
        }
        if (rulings != null) {
            Set<String> known = rulings.referencesForCard(card.id());
            for (Ast.Ruling r : cited) {
                if (!rulings.referenceExists(r.reference())) {
                    out.add(Diagnostic.error(r.pos(), "ruling reference \"" + r.reference() + "\" is not in references.yaml"));
                } else if (!known.contains(r.reference())) {
                    out.add(Diagnostic.error(r.pos(), "ruling \"" + r.reference() + "\" is not a ruling of this card or its groups"));
                }
            }
        }
    }

    private static void collect(Ast.Member m, List<Ast.Mode> modes, Set<String> tags, List<Ast.Ruling> cited) {
        switch (m) {
            case Ast.Mode mode -> modes.add(mode);
            case Ast.Tags t -> tags.addAll(t.tags());
            case Ast.Ruling r -> cited.add(r);
            case Ast.Ability a -> a.members().forEach(x -> collect(x, modes, tags, cited));
            case Ast.Strike s -> s.members().forEach(x -> collect(x, modes, tags, cited));
            default -> {
            }
        }
    }

    /** The modes must match the text's line markers one to one ({@code [cel][pre]}, {@code [REACTION]}, ...). */
    private static void checkModes(Ast.CardDecl decl, Card.Library card, List<Ast.Mode> modes, List<Diagnostic> out) {
        Map<String, Integer> expected = new TreeMap<>();
        for (String line : card.text().lines().toList()) {
            Matcher m = MARKERS.matcher(line.trim());
            if (m.find()) {
                List<String> parts = new ArrayList<>();
                Matcher one = ONE_MARKER.matcher(m.group(1));
                while (one.find()) {
                    parts.add(one.group(1).trim());
                }
                expected.merge(String.join("", parts.stream().map(p -> "[" + p + "]").toList()), 1, Integer::sum);
            }
        }
        Map<String, Integer> actual = new TreeMap<>();
        for (Ast.Mode mode : modes) {
            actual.merge(String.join("", mode.selectors().stream().map(p -> "[" + p + "]").toList()), 1, Integer::sum);
        }
        if (!expected.equals(actual)) {
            out.add(Diagnostic.error(decl.pos(), "modes " + actual.keySet() + " do not match the card text's markers "
                    + expected.keySet()));
        }
    }

    private static void checkDisciplines(Card.Library card, List<Ast.Mode> modes, List<Diagnostic> out) {
        Set<Discipline> allowed = new HashSet<>();
        card.disciplines().forEach(allowed::addAll);
        for (Ast.Mode mode : modes) {
            for (String s : mode.selectors()) {
                DisciplineLevel.parse(s).ifPresent(l -> {
                    if (!allowed.contains(l.discipline())) {
                        out.add(Diagnostic.error(mode.pos(), "mode [" + s + "]: the card requires " + card.disciplines()
                                + ", not " + l.discipline()));
                    }
                });
            }
        }
    }
}
