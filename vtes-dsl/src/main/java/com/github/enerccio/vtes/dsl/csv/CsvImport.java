package com.github.enerccio.vtes.dsl.csv;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Clans;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The VEKN CSVs are an import source only: this maps a CSV card to the traits its script should have, renders them as
 * script text (for the importer), and lists where a compiled script differs from the CSV (drift, e.g. after errata).
 */
public final class CsvImport {

    private static final Pattern SECT = Pattern.compile("^(?:Advanced, )?(Camarilla|Sabbat|Anarch|Independent|Laibon)\\b");
    private static final Pattern CITY = Pattern.compile("\\b(?:Prince|Baron|Archbishop) of ([^:.]+)");
    private static final Set<String> TITLES = Set.of("primogen", "prince", "justicar", "inner_circle", "baron", "bishop",
            "archbishop", "priscus", "cardinal", "regent", "magaji");
    private static final Set<String> SECTS = Set.of("camarilla", "sabbat", "anarch", "independent", "laibon");

    private CsvImport() {
    }

    /** One requirement from vteslibmeta.csv: as a {@code requires} expression, or kept raw when it can't be translated. */
    public record Requirement(String requires, String raw) {
    }

    // ---- CSV → expected traits ----------------------------------------------------------------------------------

    public static Ir.Traits expectedTraits(Card card) {
        return switch (card) {
            case Card.Library l -> new Ir.Traits(l.types(), l.text(), blankToNull(l.poolCost()), blankToNull(l.bloodCost()),
                    blankToNull(l.convictionCost()), l.burnOption(), libraryClans(l.clan()), libraryDisciplines(l), requirement(l).raw(),
                    null, null, null, null, null, false, null, null, null, null, blankToNull(l.path()));
            case Card.Crypt c -> new Ir.Traits(c.types(), c.text(), null, null, null, false,
                    Clans.canonical(c.clan()).map(List::of).orElse(List.of()), cryptDisciplines(c), null,
                    c.capacity(), sect(c), title(c.title()), city(c), c.group().isBlank() ? null : c.group(), c.advanced(),
                    null, null, null, null, blankToNull(c.path()));
        };
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static List<String> libraryClans(String clan) {
        if (clan.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String c : clan.split("/")) {
            out.add(Clans.canonical(c).orElse(c.trim()));
        }
        return List.copyOf(out);
    }

    /** A library card requires disciplines at any level: they are inferior levels here. */
    private static List<List<DisciplineLevel>> libraryDisciplines(Card.Library l) {
        List<List<DisciplineLevel>> out = new ArrayList<>();
        for (List<Discipline> group : l.disciplines()) {
            out.add(group.stream().map(d -> new DisciplineLevel(d, false)).toList());
        }
        return List.copyOf(out);
    }

    private static List<List<DisciplineLevel>> cryptDisciplines(Card.Crypt c) {
        if (c.disciplines().isEmpty()) {
            return List.of();
        }
        List<DisciplineLevel> out = new ArrayList<>();
        for (Map.Entry<Discipline, Boolean> e : c.disciplines().entrySet()) {
            out.add(new DisciplineLevel(e.getKey(), e.getValue()));
        }
        return List.of(List.copyOf(out));
    }

    private static String sect(Card.Crypt c) {
        Matcher m = SECT.matcher(c.text());
        return m.find() ? m.group(1) : null;
    }

    private static String city(Card.Crypt c) {
        String head = c.text().split("[:.]", 2)[0] + ".";
        Matcher m = CITY.matcher(head);
        return m.find() ? m.group(1).trim() : null;
    }

    /** The CSV Title column → title constant ("inner circle" → inner_circle, "2 votes" → two_votes). */
    static String title(String csv) {
        String t = csv.trim().toLowerCase(Locale.ROOT);
        return switch (t) {
            case "" -> null;
            case "1 vote" -> "one_vote";
            case "2 votes" -> "two_votes";
            default -> t.replace(' ', '_');
        };
    }

    /**
     * Translates the vteslibmeta requirement when it is a list of titles ("prince,justicar"), "titled", or one sect,
     * on a card a minion plays. Anything else stays raw in a {@code requirement} trait, to be scripted by hand.
     */
    public static Requirement requirement(Card.Library l) {
        String raw = l.requirement().trim();
        if (raw.isEmpty()) {
            return new Requirement(null, null);
        }
        boolean minion = l.types().stream().anyMatch(CardType::playedByMinion);
        List<String> parts = new ArrayList<>();
        for (String p : raw.split(",")) {
            parts.add(p.trim().toLowerCase(Locale.ROOT).replace(' ', '_'));
        }
        if (minion && TITLES.containsAll(parts)) {
            return new Requirement(parts.size() == 1 ? "this.title == " + parts.getFirst()
                    : "this.title in {" + String.join(", ", parts) + "}", null);
        }
        if (minion && parts.equals(List.of("titled"))) {
            return new Requirement("this.titled", null);
        }
        if (minion && parts.size() == 1 && SECTS.contains(parts.getFirst())) {
            String sect = parts.getFirst();
            return new Requirement("this.sect == " + Character.toUpperCase(sect.charAt(0)) + sect.substring(1), null);
        }
        return new Requirement(null, raw);
    }

    // ---- rendering ----------------------------------------------------------------------------------------------

    /** The file name of a card's script: {@code library/<id>-<slug>.vtes} or {@code crypt/<id>-<slug>.vtes}. */
    public static String fileName(Card card) {
        String slug = Normalizer.normalize(card.name(), Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return (card instanceof Card.Crypt ? "crypt/" : "library/") + card.id() + "-" + slug + ".vtes";
    }

    /** The traits block for the card, each line starting with {@code indent}. */
    public static String traitsBlock(Card card, String indent) {
        Ir.Traits t = expectedTraits(card);
        StringBuilder b = new StringBuilder(indent).append("traits {\n");
        String in = indent + "  ";
        b.append(in).append("type: ").append(String.join(" ", t.types().stream().map(x -> "[" + x + "]").toList())).append('\n');
        if (t.poolCost() != null) {
            b.append(in).append("pool_cost: ").append(t.poolCost()).append('\n');
        }
        if (t.bloodCost() != null) {
            b.append(in).append("blood_cost: ").append(t.bloodCost()).append('\n');
        }
        if (t.convictionCost() != null) {
            b.append(in).append("conviction_cost: ").append(t.convictionCost()).append('\n');
        }
        if (t.burnOption()) {
            b.append(in).append("burn_option: true\n");
        }
        if (!t.clans().isEmpty()) {
            b.append(in).append("clan: ").append(String.join(", ", t.clans().stream().map(c -> c.replace(' ', '_')).toList())).append('\n');
        }
        if (t.capacity() != null) {
            b.append(in).append("capacity: ").append(t.capacity()).append('\n');
        }
        if (!t.disciplines().isEmpty()) {
            b.append(in).append("disciplines: ").append(String.join(", ", t.disciplines().stream()
                    .map(g -> String.join(" ", g.stream().map(DisciplineLevel::toString).toList())).toList())).append('\n');
        } else if (t.crypt()) {
            b.append(in).append("disciplines: none\n");
        }
        if (t.sect() != null) {
            b.append(in).append("sect: ").append(t.sect()).append('\n');
        }
        if (t.title() != null) {
            b.append(in).append("title: ").append(t.title()).append('\n');
        }
        if (t.city() != null) {
            b.append(in).append("city: ").append(quote(t.city())).append('\n');
        }
        if (t.path() != null) {
            b.append(in).append("path: ").append(quote(t.path())).append('\n');
        }
        if (t.group() != null) {
            b.append(in).append("group: ").append(t.group()).append('\n');
        }
        if (t.advanced()) {
            b.append(in).append("advanced: true\n");
        }
        if (t.requirement() != null) {
            b.append(in).append("requirement: ").append(quote(t.requirement())).append('\n');
        }
        b.append(in).append("text: \"\"\"").append(t.text()).append("\"\"\"\n");
        return b.append(indent).append("}\n").toString();
    }

    /** A script string literal: names like {@code Felix "Fix" Hessian} need escaped quotes. */
    public static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    // ---- drift --------------------------------------------------------------------------------------------------

    /** Where the compiled script differs from the CSV card; empty when they agree. */
    public static List<String> drift(Ir.CardProgram program, Card card) {
        List<String> out = new ArrayList<>();
        if (!program.name().equals(card.name())) {
            out.add("name: the CSV says \"" + card.name() + "\"");
        }
        Ir.Traits want = expectedTraits(card);
        Ir.Traits have = program.traits();
        compare(out, "type", want.types(), have.types());
        compare(out, "text", want.text(), have.text());
        compare(out, "pool_cost", want.poolCost(), have.poolCost());
        compare(out, "blood_cost", want.bloodCost(), have.bloodCost());
        compare(out, "conviction_cost", want.convictionCost(), have.convictionCost());
        compare(out, "burn_option", want.burnOption(), have.burnOption());
        compare(out, "clan", want.clans(), have.clans());
        compare(out, "disciplines", sets(want.disciplines()), sets(have.disciplines()));
        compare(out, "requirement", want.requirement(), have.requirement());
        compare(out, "capacity", want.capacity(), have.capacity());
        compare(out, "sect", want.sect(), have.sect());
        compare(out, "title", want.title(), have.title());
        compare(out, "city", want.city(), have.city());
        compare(out, "path", want.path(), have.path());
        compare(out, "group", want.group(), have.group());
        compare(out, "advanced", want.advanced(), have.advanced());
        return out;
    }

    private static List<Set<DisciplineLevel>> sets(List<List<DisciplineLevel>> groups) {
        return groups.stream().map(g -> (Set<DisciplineLevel>) new HashSet<>(g)).toList();
    }

    private static void compare(List<String> out, String what, Object want, Object have) {
        if (!Objects.equals(want, have)) {
            out.add(what + ": the CSV has " + render(want) + ", the script " + render(have));
        }
    }

    private static String render(Object o) {
        String s = String.valueOf(o);
        return s.length() > 80 ? "\"" + s.substring(0, 77).replace("\n", "\\n") + "...\"" : s.replace("\n", "\\n");
    }
}
