package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A deck list as it is written down: its name, author and description, and every card line with the card it names, or with the
 * near ones when it names none (or several). Read from the text exports of VDB (Text, TWD, JOL, Lackey) and Amaranth, the
 * tournament winning deck archive, and the precon format of {@code data/decks}; written as VDB's text ({@link #write}).
 */
public record DeckList(String name, String author, String description, List<Line> lines) {

    /**
     * A card line.
     *
     * @param crypt   in the crypt, as far as the list tells
     * @param written the name as the list has it
     * @param card    the card's id, null when the name fits none or several, or a card without a script
     * @param near    the cards it may mean, when it names none
     * @param unscripted the id of the official card it names when that has no script, else null
     */
    public record Line(boolean crypt, int count, String written, Integer card, List<Integer> near, Integer unscripted) {
        public Line {
            near = List.copyOf(near);
        }

        public Line(boolean crypt, int count, String written, Integer card, List<Integer> near) {
            this(crypt, count, written, card, near, null);
        }

        /** Whether it names no card there is, or several. */
        public boolean unknown() {
            return card == null && unscripted == null;
        }
    }

    /** More copies than any deck has: a line with more is a misread one. */
    private static final int MOST = 500;
    private static final int NEAR = 6;

    private static final Pattern PRECON = Pattern.compile("^\\s*(\\d+)\\t(\\d+)\\t(.*)$");
    private static final Pattern WITH_X = Pattern.compile("^\\s*(\\d{1,4})(?:[xX×]\\s*|\\s+[x×]\\s+)(\\S.*?)\\s*$");
    private static final Pattern PLAIN = Pattern.compile("^\\s*(\\d{1,4})\\s+(\\S.*?)\\s*$");
    private static final Pattern CRYPT = Pattern.compile("(?i)^\\s*\\[?crypt\\]?\\s*(?:[(:\\[].*)?$");
    private static final Pattern LIBRARY = Pattern.compile("(?i)^\\s*\\[?library\\]?\\s*(?:[(:\\[].*)?$");
    /** A crypt line goes on with capacity, disciplines, title and clan:group ("Erlik  10 AUS CEL ...  Harbinger of Skulls:3"). */
    private static final Pattern CRYPT_CARD = Pattern.compile("^(.+?)\\s+\\d+(?:\\s.*?)?(?::(\\S+))?$");
    private static final Pattern FIELD = Pattern.compile("(?i)^\\s*(deck name|author|created by|description)\\s*:\\s*(.*)$");

    public DeckList {
        lines = List.copyOf(lines);
    }

    /** Every line names one card that has a script. */
    public boolean resolved() {
        return lines.stream().allMatch(l -> l.card() != null);
    }

    /** The deck of the lines that name a card with a script. */
    public Deck deck() {
        List<Integer> crypt = new ArrayList<>();
        List<Integer> library = new ArrayList<>();
        for (Line l : lines) {
            for (int i = 0; l.card() != null && i < l.count(); i++) {
                (l.crypt() ? crypt : library).add(l.card());
            }
        }
        return new Deck(name, crypt, library);
    }

    /** Reads the one deck of a text; the first when it holds several, an empty one when it holds none. */
    public static DeckList read(String name, List<String> lines, CardRegistry registry) {
        List<DeckList> all = readAll(name, lines, registry);
        return all.isEmpty() ? new DeckList(name, "", "", List.of()) : all.getFirst();
    }

    /**
     * Reads every deck of a text, in order. A deck begins with its name or its crypt; what is around the decks (the
     * tournament in the archive of winning decks) is skipped.
     *
     * @param name what a deck is called that doesn't say
     */
    public static List<DeckList> readAll(String name, List<String> lines, CardRegistry registry) {
        List<List<String>> parts = new ArrayList<>();
        List<String> part = new ArrayList<>();
        boolean headers = lines.stream().anyMatch(l -> CRYPT.matcher(l).matches());
        boolean cards = false;
        boolean crypt = false;
        for (String line : lines) {
            Matcher f = FIELD.matcher(line);
            boolean names = f.matches() && f.group(1).equalsIgnoreCase("deck name");
            boolean opens = CRYPT.matcher(line).matches();
            if (cards && (names || opens && crypt)) {
                parts.add(part);
                part = new ArrayList<>();
                cards = false;
                crypt = false;
            }
            crypt |= opens;
            cards |= WITH_X.matcher(line).matches() || PRECON.matcher(line).matches() || !headers && PLAIN.matcher(line).matches();
            part.add(line);
        }
        parts.add(part);
        List<DeckList> out = new ArrayList<>();
        for (List<String> p : parts) {
            DeckList d = one(name, p, registry);
            if (!d.lines().isEmpty()) {
                out.add(d);
            }
        }
        return out;
    }

    private static DeckList one(String fallback, List<String> lines, CardRegistry registry) {
        String name = "";
        String author = "";
        StringBuilder description = new StringBuilder();
        boolean describing = false;
        boolean cryptHeader = lines.stream().anyMatch(l -> CRYPT.matcher(l).matches());
        boolean libraryHeader = lines.stream().anyMatch(l -> LIBRARY.matcher(l).matches());
        Boolean inCrypt = cryptHeader && !libraryHeader ? Boolean.FALSE : null; // Lackey: the library, then "Crypt:"
        boolean lackey = inCrypt != null;
        boolean libraryBegun = false;
        List<Line> out = new ArrayList<>();
        List<String> groups = new ArrayList<>();
        for (String line : lines) {
            if (CRYPT.matcher(line).matches() || LIBRARY.matcher(line).matches()) {
                inCrypt = CRYPT.matcher(line).matches();
                describing = false;
                continue;
            }
            Matcher f = FIELD.matcher(line);
            if (out.isEmpty() && f.matches()) {
                String value = f.group(2).strip();
                switch (f.group(1).toLowerCase(Locale.ROOT)) {
                    case "deck name" -> name = value;
                    case "description" -> description.append(value).append('\n');
                    default -> author = value;
                }
                describing = f.group(1).equalsIgnoreCase("description");
                continue;
            }
            if (describing) {
                description.append(line.stripTrailing()).append('\n');
                continue;
            }
            Matcher p = PRECON.matcher(line);
            if (p.matches()) {
                int id = number(p.group(2));
                Ir.CardProgram card = registry.find(id).orElse(null);
                if (card == null && CardSets.card(id) != null) {
                    unscripted(out, number(p.group(1)), CardSets.card(id));
                    continue;
                }
                boolean crypt = card != null ? card.traits().crypt() : inCrypt == null || inCrypt;
                add(out, crypt, number(p.group(1)), card == null ? p.group(2) : card.name(), card == null ? null : id, List.of());
                continue;
            }
            if (inCrypt == null && libraryHeader) {
                continue; // before the first section
            }
            Matcher m = WITH_X.matcher(line);
            if (!m.matches() && (libraryHeader || !(m = PLAIN.matcher(line)).matches())) {
                continue;
            }
            int count = number(m.group(1));
            String written = m.group(2).replaceFirst("\\s+--\\s.*$", ""); // a remark of the archive
            Found found = find(registry.names(), written, inCrypt == null ? !libraryBegun : inCrypt);
            if (found.cards().size() == 1) {
                boolean crypt = found.crypt();
                libraryBegun |= !crypt;
                if (crypt) {
                    groups.add(found.cards().getFirst().traits().group());
                }
                add(out, crypt, count, found.written(), found.cards().getFirst().id(), List.of());
            } else if (found.cards().isEmpty() && official(written) != null) {
                libraryBegun |= !official(written).crypt();
                unscripted(out, count, official(written));
            } else {
                boolean crypt = !found.cards().isEmpty() ? found.crypt() : inCrypt == null ? !libraryBegun && !lackey : inCrypt;
                List<Ir.CardProgram> near = !found.cards().isEmpty() ? found.cards() : near(registry.names(), found.written(), crypt, inCrypt == null);
                add(out, crypt, count, found.written(), null, near.stream().map(Ir.CardProgram::id).toList());
            }
        }
        return new DeckList(name.isBlank() ? fallback : name, author, description.toString().strip(), byGroup(out, groups, registry));
    }

    private record Found(boolean crypt, String written, List<Ir.CardProgram> cards) {
    }

    /** The cards of a written name, in the section it stands in, else in the other one. */
    private static Found find(CardNames names, String written, boolean cryptFirst) {
        Matcher c = CRYPT_CARD.matcher(written);
        boolean row = c.matches();
        Found none = null;
        for (boolean crypt : new boolean[]{cryptFirst, !cryptFirst}) {
            List<Ir.CardProgram> found = names.find(written, null, crypt);
            if (!found.isEmpty()) {
                return new Found(crypt, written, found);
            }
            if (crypt && row) {
                found = names.find(c.group(1), c.group(2), true);
                if (!found.isEmpty()) {
                    return new Found(true, c.group(1).strip(), found);
                }
            }
            if (none == null) {
                none = new Found(crypt, crypt && row ? c.group(1).strip() : written, List.of());
            }
        }
        return none;
    }

    /** The official card of a written name that no scripted one has. */
    private static CardSets.Official official(String written) {
        CardSets.Official o = CardNames.official(written);
        Matcher c = CRYPT_CARD.matcher(written);
        if (o == null && c.matches()) {
            o = CardNames.official(c.group(1) + (c.group(2) == null ? "" : " (G" + c.group(2) + ")"));
            return o != null && o.crypt() ? o : null;
        }
        return o;
    }

    private static List<Ir.CardProgram> near(CardNames names, String written, boolean crypt, boolean either) {
        List<Ir.CardProgram> near = new ArrayList<>(names.near(written, crypt, NEAR));
        if (either || near.isEmpty()) {
            names.near(written, !crypt, NEAR).stream().limit(NEAR / 2).forEach(near::add);
        }
        return near;
    }

    /** Vampires of several groups named without one: the version that the rest of the crypt can be played with, when it is the only one. */
    private static List<Line> byGroup(List<Line> lines, List<String> groups, CardRegistry registry) {
        TreeSet<Integer> sure = groups.stream().filter(g -> g != null && g.matches("\\d+")).map(Integer::valueOf)
                .collect(Collectors.toCollection(TreeSet::new));
        if (sure.isEmpty() || sure.last() - sure.first() > 1) {
            return lines;
        }
        List<Line> out = new ArrayList<>();
        for (Line l : lines) {
            List<Integer> fit = l.card() != null || !l.crypt() || l.near().size() < 2 ? List.of() : l.near().stream().filter(id -> {
                Ir.CardProgram p = registry.get(id);
                String g = p.traits().group();
                return CardNames.key(p.name()).equals(CardNames.key(l.written())) && g != null && g.matches("\\d+")
                        && Math.max(sure.last(), Integer.parseInt(g)) - Math.min(sure.first(), Integer.parseInt(g)) <= 1;
            }).toList();
            out.add(fit.size() == 1 ? new Line(true, l.count(), l.written(), fit.getFirst(), List.of()) : l);
        }
        return out;
    }

    private static int number(String s) {
        return s.length() > 9 ? MOST + 1 : Integer.parseInt(s);
    }

    private static void add(List<Line> out, boolean crypt, int count, String written, Integer card, List<Integer> near) {
        if (count > 0 && count <= MOST) {
            out.add(new Line(crypt, count, written, card, near));
        }
    }

    private static void unscripted(List<Line> out, int count, CardSets.Official card) {
        if (count > 0 && count <= MOST) {
            out.add(new Line(card.crypt(), count, card.name(), null, List.of(), card.id()));
        }
    }

    // ---- writing ------------------------------------------------------------------------------------------------

    /** The cards of these ids that have a script. */
    private static List<Integer> scripted(List<Integer> cards, CardRegistry registry) {
        return cards.stream().filter(id -> registry.find(id).isPresent()).toList();
    }

    /** The order of the sections of a library. */
    private static final List<String> TYPES = List.of("Master", "Conviction", "Power", "Action", "Action/Reaction", "Action/Combat",
            "Political Action", "Ally", "Equipment", "Retainer", "Action Modifier", "Action Modifier/Combat", "Action Modifier/Reaction",
            "Reaction", "Combat", "Combat/Reaction", "Event");

    /** The type of a library card as the lists write it ("Action Modifier/Combat"). */
    public static String type(Ir.CardProgram p) {
        return p.traits().types().stream().map(CardType::csvName).sorted().collect(Collectors.joining("/"));
    }

    /** The library's cards by type, in the usual order, each with its count, by name. */
    public static Map<String, Map<Ir.CardProgram, Integer>> library(Deck deck, CardRegistry registry) {
        Map<Integer, Integer> counts = counts(deck.library());
        Map<String, Map<Ir.CardProgram, Integer>> out = new LinkedHashMap<>();
        counts.keySet().stream().map(registry::get).sorted(Comparator.comparing((Ir.CardProgram p) -> order(type(p))).thenComparing(DeckList::type)
                .thenComparing(p -> CardNames.key(p.name()))).forEach(p -> out.computeIfAbsent(type(p), k -> new LinkedHashMap<>()).put(p, counts.get(p.id())));
        return out;
    }

    /** The types of a library's cards in the usual order, with those of its cards without a script. */
    public static List<String> types(Deck deck, CardRegistry registry) {
        return deck.library().stream().distinct().map(id -> registry.find(id).map(DeckList::type)
                        .orElseGet(() -> CardSets.card(id) == null ? null : CardSets.card(id).type())).filter(Objects::nonNull).distinct()
                .sorted(Comparator.comparing(DeckList::order).thenComparing(Comparator.naturalOrder())).toList();
    }

    private static int order(String type) {
        int i = TYPES.indexOf(type);
        return i < 0 ? TYPES.size() : i;
    }

    /** The crypt's cards with their counts, the most copies first, then the largest. */
    public static Map<Ir.CardProgram, Integer> crypt(Deck deck, CardRegistry registry) {
        Map<Integer, Integer> counts = counts(deck.crypt());
        Map<Ir.CardProgram, Integer> out = new LinkedHashMap<>();
        counts.keySet().stream().map(registry::get).sorted(Comparator.comparing((Ir.CardProgram p) -> -counts.get(p.id()))
                .thenComparing(p -> -capacity(p)).thenComparing(p -> CardNames.key(p.name()))).forEach(p -> out.put(p, counts.get(p.id())));
        return out;
    }

    private static Map<Integer, Integer> counts(List<Integer> cards) {
        Map<Integer, Integer> n = new LinkedHashMap<>();
        cards.forEach(c -> n.merge(c, 1, Integer::sum));
        return n;
    }

    private static int capacity(Ir.CardProgram p) {
        return p.traits().capacity() != null ? p.traits().capacity() : p.traits().life() != null ? p.traits().life() : 0;
    }

    /** The Disciplines of a crypt card as VDB writes them: superior ones first, in capitals. */
    public static String disciplines(Ir.CardProgram p) {
        return p.traits().disciplines().stream().flatMap(List::stream).distinct()
                .sorted(Comparator.comparing((DisciplineLevel d) -> !d.superior()).thenComparing(d -> d.discipline().abbreviation()))
                .map(d -> d.superior() ? d.discipline().abbreviation().toUpperCase(Locale.ROOT) : d.discipline().abbreviation())
                .collect(Collectors.joining(" "));
    }

    /** As {@link #write(Deck, String, String, CardRegistry, IntFunction)}, for a deck whose custom cards are all in the registry. */
    public static String write(Deck whole, String author, String description, CardRegistry registry) {
        return write(whole, author, description, registry, id -> null);
    }

    /**
     * The deck in VDB's text format, which VDB, Amaranth and {@link #read} take. The official cards without a script are in it too: those
     * of the crypt with only what tells them apart. A custom card has its number behind its name; only this server knows it by that.
     *
     * @param gone the name of a custom card that is not in the registry, null when it can't be told
     */
    public static String write(Deck whole, String author, String description, CardRegistry registry, IntFunction<String> gone) {
        Deck deck = new Deck(whole.name(), scripted(whole.crypt(), registry), scripted(whole.library(), registry));
        Map<Integer, Integer> others = counts(Stream.concat(whole.crypt().stream(), whole.library().stream())
                .filter(id -> registry.find(id).isEmpty() && CardSets.card(id) != null).toList());
        StringBuilder b = new StringBuilder();
        b.append("Deck Name: ").append(line(deck.name())).append('\n');
        b.append("Author: ").append(line(author)).append('\n');
        b.append("Description: ").append(description == null ? "" : description.strip()).append("\n\n");
        Map<Ir.CardProgram, Integer> crypt = crypt(deck, registry);
        List<Integer> sizes = deck.crypt().stream().map(id -> capacity(registry.get(id))).sorted().toList();
        int four = Math.min(4, sizes.size());
        double average = sizes.stream().mapToInt(x -> x).average().orElse(0);
        head(b, "Crypt (" + whole.crypt().size() + " cards, min=" + sizes.subList(0, four).stream().mapToInt(x -> x).sum() + " max="
                + sizes.subList(sizes.size() - four, sizes.size()).stream().mapToInt(x -> x).sum() + " avg="
                + java.math.BigDecimal.valueOf(Math.round(average * 100), 2).stripTrailingZeros().toPlainString() + ")", '=');
        Function<Ir.CardProgram, String> name = p -> p.name() + (p.traits().advanced() ? " (ADV)" : "") + CardNames.number(p);
        IntFunction<String> lost = id -> Objects.requireNonNullElse(gone.apply(id), "Custom card") + CardNames.number(id);
        int count = width(crypt.values().stream().map(String::valueOf).toList());
        int names = width(crypt.keySet().stream().map(name).toList());
        int caps = width(crypt.keySet().stream().map(p -> String.valueOf(capacity(p))).toList());
        int disciplines = width(crypt.keySet().stream().map(DeckList::disciplines).toList());
        int titles = width(crypt.keySet().stream().map(DeckList::title).toList());
        crypt.forEach((p, n) -> b.append(pad(n + "x", count + 1)).append(' ').append(pad(name.apply(p), names + 3))
                .append(" ".repeat(caps - String.valueOf(capacity(p)).length())).append(capacity(p)).append(' ')
                .append(pad(disciplines(p), disciplines + 3)).append(pad(title(p), titles + 3))
                .append(clan(p)).append(':').append(p.traits().group() == null ? "ANY" : p.traits().group()).append('\n'));
        others.forEach((id, n) -> {
            CardSets.Official o = CardSets.card(id);
            if (o.crypt()) {
                b.append(n).append("x ").append(o.name()).append(o.group().isEmpty() ? "" : " (G" + o.group() + ")").append('\n');
            }
        });
        missing(whole.crypt(), registry).forEach((id, n) -> b.append(n).append("x ").append(lost.apply(id)).append('\n'));
        b.append('\n');
        head(b, "Library (" + whole.library().size() + " cards)", '=');
        Map<String, Map<Ir.CardProgram, Integer>> library = library(deck, registry);
        for (String type : types(whole, registry)) {
            Map<Ir.CardProgram, Integer> cards = library.getOrDefault(type, Map.of());
            int trifles = type.equals("Master") ? cards.entrySet().stream()
                    .filter(e -> e.getKey().traits().text().toLowerCase(Locale.ROOT).contains("trifle")).mapToInt(Map.Entry::getValue).sum() : 0;
            Map<Integer, Integer> also = new LinkedHashMap<>(others);
            also.keySet().removeIf(id -> !CardSets.card(id).type().equals(type));
            int n = cards.values().stream().mapToInt(x -> x).sum() + also.values().stream().mapToInt(x -> x).sum();
            head(b, type + " (" + n + (trifles > 0 ? "; " + trifles + " trifle" : "") + ")", '-');
            cards.forEach((p, k) -> b.append(k).append("x ").append(p.name()).append(CardNames.number(p)).append('\n'));
            also.forEach((id, k) -> b.append(k).append("x ").append(CardSets.card(id).name()).append('\n'));
            b.append('\n');
        }
        Map<Integer, Integer> missing = missing(whole.library(), registry);
        if (!missing.isEmpty()) {
            head(b, "Other (" + missing.values().stream().mapToInt(n -> n).sum() + ")", '-');
            missing.forEach((id, n) -> b.append(n).append("x ").append(lost.apply(id)).append('\n'));
        }
        return b.toString().stripTrailing() + "\n";
    }

    /** The custom cards the registry doesn't have, with their counts. */
    private static Map<Integer, Integer> missing(List<Integer> cards, CardRegistry registry) {
        return counts(cards.stream().filter(id -> CardRegistry.custom(id) && registry.find(id).isEmpty()).toList());
    }

    /** The clan as VDB and today's cards write it, where the CSV keeps the old name. */
    public static String clan(Ir.CardProgram p) {
        return p.traits().clans().stream().map(c -> switch (c) {
            case "Assamite" -> "Banu Haqim";
            case "Follower of Set" -> "Ministry";
            default -> c;
        }).collect(Collectors.joining("/"));
    }

    private static String title(Ir.CardProgram p) {
        return p.traits().title() == null ? "" : p.traits().title();
    }

    private static void head(StringBuilder b, String title, char under) {
        b.append(title).append('\n').append(String.valueOf(under).repeat(title.length())).append('\n');
    }

    private static int width(List<String> all) {
        return all.stream().mapToInt(String::length).max().orElse(0);
    }

    private static String pad(String s, int to) {
        return s + " ".repeat(Math.max(0, to - s.length()));
    }

    private static String line(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").strip();
    }
}
