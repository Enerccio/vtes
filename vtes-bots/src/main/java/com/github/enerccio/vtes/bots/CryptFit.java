package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Who of a crypt can play a deck's library cards, read from the compiled scripts with no game going on: the Disciplines, clan and
 * Path of a card and of each of its modes, and what its {@code requires} and {@code when ... if} say of the minion (title, sect,
 * capacity, Black Hand ...). What such a condition says of the game (a range, a locked minion, the Edge) is no question to the
 * crypt and passes. Whom a card can be put on is not looked at.
 * <p>
 * A card nobody can play as printed is looked at again with what the deck itself can give: a Discipline from a master, a title from a
 * referendum, an ally that plays it, and the Anarch sect, which any untitled vampire can take (Rulebook p. 24).
 */
final class CryptFit {

    enum Status {
        /** Asks nothing of the minion, or needs none. */
        ANYONE,
        /** Some of the crypt can play it. */
        SOME,
        /** Nobody as printed, but something in the deck may give what is missing. */
        HELPED,
        /** Nobody, and nothing in the deck gives what is missing. */
        NOBODY,
        /** Nobody as printed, by a requirement this class can't follow to its end. */
        UNJUDGED
    }

    /**
     * @param players  the crypt cards that can play it, each with the modes it can use ("dom", "DOM"; "basic" for a card without)
     * @param missing  what the others lack; empty for a card that anyone can play
     * @param later    the crypt cards that can't, but could with what the deck can give them
     * @param helpers  what may give it to them
     */
    record Fit(Ir.CardProgram card, Status status, Map<Ir.CardProgram, List<String>> players, String missing, Set<Ir.CardProgram> later,
               List<String> helpers) {

        static Fit anyone(Ir.CardProgram card, Map<Ir.CardProgram, List<String>> players) {
            return new Fit(card, Status.ANYONE, players, "", Set.of(), List.of());
        }
    }

    private enum Kind { DISCIPLINE, CLAN, SECT, TITLE, TRAIT, CAPACITY, PATH, OTHER }

    /** Something a minion lacks. {@code any}: one of these is enough, none named for "any at all" (a title). */
    private record Need(Kind kind, Set<String> any, DisciplineLevel level, String text) {
    }

    /**
     * What a condition comes to for one minion: met, unmet with the ways to meet it (each way needs all of its parts; no way: it
     * can't be met), or a matter of the game ({@code met} null).
     */
    private record Verdict(Boolean met, List<Set<Need>> ways) {
        static final Verdict MET = new Verdict(true, List.of());
        static final Verdict GAME = new Verdict(null, List.of());

        static Verdict of(boolean met, Need need) {
            return met ? MET : new Verdict(false, List.of(Set.of(need)));
        }

        boolean unmet() {
            return Boolean.FALSE.equals(met);
        }

        Verdict and(Verdict o) {
            if (!unmet() || !o.unmet()) {
                return unmet() ? this : o.unmet() ? o : met == null ? this : o;
            }
            List<Set<Need>> all = new ArrayList<>();
            for (Set<Need> a : ways) {
                for (Set<Need> b : o.ways) {
                    Set<Need> both = new LinkedHashSet<>(a);
                    both.addAll(b);
                    all.add(both);
                }
            }
            return new Verdict(false, all.stream().distinct().toList());
        }

        Verdict or(Verdict o) {
            if (!unmet() || !o.unmet()) {
                return Boolean.TRUE.equals(met) || o.unmet() ? this : o;
            }
            List<Set<Need>> all = new ArrayList<>(ways);
            all.addAll(o.ways);
            return new Verdict(false, all.stream().distinct().toList());
        }
    }

    /** A minion as the requirements see it. */
    private record Minion(Ir.CardProgram card, boolean vampire, Map<Discipline, Boolean> disciplines, boolean anyBasic, Set<String> clans,
                          Set<String> sects, boolean anyClanAndSect, Set<String> titles, Set<String> traits, int capacity, String path,
                          List<String> recruits) {

        /** A vampire with nothing but its blood: what it can play, everybody can. */
        static final Minion PLAIN = new Minion(null, true, Map.of(), false, Set.of(), Set.of(), false, Set.of(), Set.of("unique"), 0, null, List.of());

        boolean has(DisciplineLevel d) {
            Boolean superior = disciplines.get(d.discipline());
            return superior != null && (superior || !d.superior());
        }
    }

    /** What one minion lacks to play a card in one of its modes. */
    private record Way(Minion who, Set<Need> needs) {
    }

    /** What a card in the deck can give a minion. {@code only}: that crypt card alone. {@code any} empty: whatever is asked. */
    private record Gift(Kind kind, Set<String> any, boolean superior, boolean inferior, Integer only, Ir.CardProgram from) {
    }

    private final Map<Ir.CardProgram, Integer> crypt;
    private final List<Minion> minions = new ArrayList<>();
    private final Collection<Ir.CardProgram> library;

    private CryptFit(Map<Ir.CardProgram, Integer> crypt, Collection<Ir.CardProgram> library) {
        this.crypt = crypt;
        this.library = library;
        crypt.keySet().forEach(p -> minions.add(minion(p)));
    }

    /** Every library card with who can play it, in the order given. */
    static List<Fit> of(Map<Ir.CardProgram, Integer> crypt, Collection<Ir.CardProgram> library) {
        return new CryptFit(crypt, library).all();
    }

    /** Every library card with who can play it as printed, nothing looked for that may give what is missing. */
    static List<Fit> asPrinted(Map<Ir.CardProgram, Integer> crypt, Collection<Ir.CardProgram> library) {
        CryptFit fit = new CryptFit(crypt, library);
        return library.stream().map(c -> fit.printed(c, new LinkedHashMap<>())).toList();
    }

    private List<Fit> all() {
        Map<Ir.CardProgram, Fit> out = new LinkedHashMap<>();
        Map<Ir.CardProgram, List<Way>> open = new LinkedHashMap<>();
        for (Ir.CardProgram c : library) {
            out.put(c, printed(c, open));
        }
        if (!open.isEmpty()) {
            List<Gift> gifts = new ArrayList<>();
            crypt.keySet().forEach(p -> gifts(p, gifts));
            library.forEach(p -> gifts(p, gifts));
            // a gift counts when its own card can be played, which another gift may make possible
            boolean more = true;
            while (more) {
                more = false;
                List<Gift> now = gifts.stream().filter(g -> g.from().traits().crypt() || out.get(g.from()).status() != Status.NOBODY).toList();
                for (Ir.CardProgram c : open.keySet()) {
                    Fit before = out.get(c);
                    Fit after = helped(before, open.get(c), now);
                    out.put(c, after);
                    more |= before.status() == Status.NOBODY && after.status() != Status.NOBODY;
                }
            }
        }
        return List.copyOf(out.values());
    }

    /** With the crypt as printed; what those who can't play it lack goes into {@code open}. */
    private Fit printed(Ir.CardProgram c, Map<Ir.CardProgram, List<Way>> open) {
        Map<Ir.CardProgram, List<String>> players = new LinkedHashMap<>();
        List<Way> ways = new ArrayList<>();
        boolean anyone = false;
        for (Ir.ModeProgram m : modes(c)) {
            boolean minionless = traits(c, m).types().stream().allMatch(t -> t == CardType.MASTER || t == CardType.EVENT);
            anyone |= !verdict(c, m, Minion.PLAIN).unmet() && (minionless || minions.stream().anyMatch(Minion::vampire));
            for (Minion v : minions) {
                Verdict r = verdict(c, m, v);
                if (r.unmet()) {
                    r.ways().forEach(w -> ways.add(new Way(v, w)));
                } else {
                    List<String> of = players.computeIfAbsent(v.card(), k -> new ArrayList<>());
                    if (!of.contains(name(m))) {
                        of.add(name(m));
                    }
                }
            }
        }
        if (anyone) {
            return Fit.anyone(c, players);
        }
        if (crypt.isEmpty()) {
            return new Fit(c, Status.UNJUDGED, players, "a crypt", Set.of(), List.of());
        }
        ways.removeIf(w -> players.containsKey(w.who().card()));
        List<Way> lacking = ways.stream().distinct().toList();
        if (!lacking.isEmpty()) {
            open.put(c, lacking);
        }
        return new Fit(c, players.isEmpty() ? Status.NOBODY : Status.SOME, players, words(lacking), Set.of(), List.of());
    }

    /** The same card with the gifts there are. */
    private static Fit helped(Fit fit, List<Way> ways, List<Gift> gifts) {
        Map<Way, Set<String>> met = new LinkedHashMap<>();
        List<Way> unknown = new ArrayList<>();
        for (Way way : ways) {
            Set<String> by = new LinkedHashSet<>();
            boolean all = true;
            boolean judged = true;
            for (Need n : way.needs()) {
                if (n.kind() == Kind.OTHER) {
                    judged = false;
                    continue;
                }
                List<Gift> giving = gifts.stream().filter(g -> g.from() != fit.card() && gives(g, n, way.who())).toList();
                // one that gives just this is named before one that gives what is chosen in the game
                List<Gift> just = giving.stream().filter(g -> !g.any().isEmpty()).toList();
                List<String> givers = (just.isEmpty() ? giving : just).stream().map(g -> g.from().name()).distinct().toList();
                if (n.kind() == Kind.SECT && n.any().contains("Anarch") && way.who().vampire() && way.who().titles().isEmpty()) {
                    by.add(BECOMING_ANARCH);
                    givers = just.stream().map(g -> g.from().name()).distinct().toList();
                } else if (givers.isEmpty()) {
                    all = false;
                    break;
                }
                by.addAll(givers);
            }
            if (all && judged) {
                met.put(way, by);
            } else if (all) {
                unknown.add(way);
            }
        }
        if (!met.isEmpty()) {
            int least = met.keySet().stream().mapToInt(w -> w.needs().size()).min().orElse(0);
            return new Fit(fit.card(), fit.players().isEmpty() ? Status.HELPED : Status.SOME, fit.players(), words(met.keySet()),
                    met.keySet().stream().map(w -> w.who().card()).collect(Collectors.toCollection(LinkedHashSet::new)),
                    met.entrySet().stream().filter(e -> e.getKey().needs().size() == least).flatMap(e -> e.getValue().stream()).distinct().toList());
        }
        return unknown.isEmpty() || !fit.players().isEmpty() ? fit : new Fit(fit.card(), Status.UNJUDGED, Map.of(), words(unknown), Set.of(), List.of());
    }

    private static boolean gives(Gift g, Need n, Minion who) {
        if (g.kind() != n.kind() || g.only() != null && g.only() != who.card().id()) {
            return false;
        }
        if (n.kind() == Kind.DISCIPLINE && (n.level().superior() ? !g.superior() : !g.inferior() && !g.superior())) {
            return false;
        }
        return g.any().isEmpty() || n.any().isEmpty() || g.any().stream().anyMatch(n.any()::contains);
    }

    /** The shortest ways to meet it, in words. */
    private static String words(Collection<Way> ways) {
        int least = ways.stream().mapToInt(w -> w.needs().size()).min().orElse(0);
        List<String> all = ways.stream().filter(w -> w.needs().size() == least).map(w -> w.needs().stream().map(Need::text).distinct()
                .collect(Collectors.joining(" and "))).distinct().toList();
        // "Dominate" says it all beside "Dominate at superior"
        return all.stream().filter(t -> !t.endsWith(SUPERIOR) || !all.contains(t.substring(0, t.length() - SUPERIOR.length()))).limit(3)
                .collect(Collectors.joining(" or "));
    }

    // ---- one mode, one minion -----------------------------------------------------------------------------------

    /** What helps a vampire that has to be an Anarch. */
    static final String BECOMING_ANARCH = "becoming Anarch";
    private static final String SUPERIOR = " at superior";

    private static List<Ir.ModeProgram> modes(Ir.CardProgram c) {
        return c.modes().isEmpty() ? List.of(new Ir.ModeProgram(Ir.Selector.BASIC, List.of(), null, List.of(), List.of(), List.of(), List.of(), null)) : c.modes();
    }

    /** The card as it is in this mode: a draft effect may ask for something else, or be of another type. */
    private static Ir.Traits traits(Ir.CardProgram c, Ir.ModeProgram m) {
        return m.traits() == null ? c.traits() : m.traits();
    }

    private static String name(Ir.ModeProgram m) {
        return m.selector().disciplines().isEmpty() ? "basic" : m.selector().disciplines().stream().map(DisciplineLevel::toString)
                .map(s -> s.replaceAll("[\\[\\]]", "")).collect(Collectors.joining("+"));
    }

    private Verdict verdict(Ir.CardProgram c, Ir.ModeProgram m, Minion v) {
        Ir.Traits t = traits(c, m);
        if (t.types().contains(CardType.ALLY)) {
            String first = t.text().split("\\.", 2)[0].toLowerCase(Locale.ROOT);
            if (v.recruits().stream().anyMatch(first::contains)) {
                return Verdict.MET;
            }
        }
        Verdict out = Verdict.MET;
        if (t.types().stream().allMatch(x -> x == CardType.POWER || x == CardType.CONVICTION)) {
            out = Verdict.of(!v.vampire(), new Need(Kind.PATH, Set.of("imbued"), null, "an imbued"));
        } else if (t.types().equals(List.of(CardType.POLITICAL_ACTION))) {
            // "Only vampires can play political action cards" (Rulebook p. 12)
            out = Verdict.of(v.vampire(), new Need(Kind.PATH, Set.of("vampire"), null, "a vampire"));
        }
        List<List<DisciplineLevel>> groups = m.selector().disciplines().isEmpty() ? t.disciplines() : List.of(m.selector().disciplines());
        if (!groups.isEmpty()) {
            Verdict any = null;
            for (List<DisciplineLevel> g : groups) {
                Verdict all = Verdict.MET;
                List<DisciplineLevel> lacks = g.stream().filter(d -> !v.has(d)).toList();
                if (!(v.anyBasic() && lacks.size() == 1 && !lacks.getFirst().superior())) {
                    for (DisciplineLevel d : lacks) {
                        all = all.and(Verdict.of(false, discipline(d)));
                    }
                }
                any = any == null ? all : any.or(all);
            }
            out = out.and(any);
        }
        if (!t.clans().isEmpty()) {
            out = out.and(Verdict.of(v.anyClanAndSect() || t.clans().stream().anyMatch(v.clans()::contains), clan(t.clans())));
        }
        if (t.path() != null) {
            out = out.and(path(t.path(), v));
        }
        if (m.play() != null) {
            out = out.and(conditions(m.play(), v));
        }
        if (t.types().contains(CardType.COMBAT) && !m.strikes().isEmpty()) {
            Verdict any = null;
            for (Ir.Strike s : m.strikes()) {
                Verdict one = s.play() == null ? Verdict.MET : conditions(s.play(), v);
                any = any == null ? one : any.or(one);
            }
            out = out.and(any);
        }
        return out;
    }

    private Verdict conditions(Ir.Play p, Minion v) {
        return bool(p.requires(), v, false).and(bool(p.condition(), v, false));
    }

    private static Need discipline(DisciplineLevel d) {
        return new Need(Kind.DISCIPLINE, Set.of(d.discipline().name()), d, d.discipline().names().getLast() + (d.superior() ? SUPERIOR : ""));
    }

    private static Need clan(List<String> clans) {
        return new Need(Kind.CLAN, Set.copyOf(clans), null, clans.stream().map(CryptFit::clanName).collect(Collectors.joining(" or ")));
    }

    static String clanName(String clan) {
        return switch (clan) {
            case "Assamite" -> "Banu Haqim";
            case "Follower of Set" -> "Ministry";
            default -> clan;
        };
    }

    /** A Sabbat vampire with no path printed on it may take one for 1 blood in the influence phase (VEKN rulebook 1.1, Vampire Sects). */
    private static Verdict path(String path, Minion v) {
        return Verdict.of(path.equals(v.path()) || v != Minion.PLAIN && v.vampire() && v.path() == null, new Need(Kind.PATH, Set.of(path), null, "the Path of " + path)).and(Verdict.of(v.sects().contains("Sabbat"),
                new Need(Kind.SECT, Set.of("Sabbat"), null, "Sabbat")));
    }

    /** @param not the condition is asked for the other way round */
    private Verdict bool(Ir.Expr e, Minion v, boolean not) {
        return switch (e) {
            case null -> Verdict.MET;
            case Ir.Unary u when u.op().equals("not") -> bool(u.operand(), v, !not);
            case Ir.Binary b when b.op().equals("and") || b.op().equals("or") -> {
                Verdict l = bool(b.left(), v, not);
                Verdict r = bool(b.right(), v, not);
                yield b.op().equals("and") != not ? l.and(r) : l.or(r);
            }
            case Ir.Binary b when mine(b.left()) != null -> compare(mine(b.left()), b.op(), b.right(), v, not);
            case Ir.Binary b when (b.op().equals(">=") || b.op().equals(">")) && !not && b.right() instanceof Ir.Const c && c.value() instanceof Integer n ->
                    count(b.left(), b.op().equals(">") ? n + 1 : n, v);
            case Ir.In in when mine(in.value()) != null && in.options().stream().allMatch(Ir.Const.class::isInstance) ->
                    one(mine(in.value()), in.options().stream().map(CryptFit::text).collect(Collectors.toCollection(LinkedHashSet::new)), v, not);
            case Ir.Prop p when mine(p) != null -> trait(p, v, not);
            default -> Verdict.GAME;
        };
    }

    /** A property of the minion that plays the card; null for anything else. */
    private static Ir.Prop mine(Ir.Expr e) {
        return e instanceof Ir.Prop p && p.target() instanceof Ir.Var x && x.name().equals("this") ? p : null;
    }

    private static String text(Ir.Expr e) {
        return e instanceof Ir.Const c ? String.valueOf(c.value()) : null;
    }

    private Verdict compare(Ir.Prop p, String op, Ir.Expr right, Minion v, boolean not) {
        if (p.property().name().equals("capacity") && right instanceof Ir.Const c && c.value() instanceof Integer n) {
            boolean met = switch (op) {
                case ">=" -> v.capacity() >= n;
                case ">" -> v.capacity() > n;
                case "<=" -> v.capacity() <= n;
                case "<" -> v.capacity() < n;
                case "==" -> v.capacity() == n;
                default -> v.capacity() != n;
            };
            boolean more = op.startsWith(">") && !not;
            int least = op.equals(">") ? n + 1 : n;
            return Verdict.of(met != not, new Need(more ? Kind.CAPACITY : Kind.OTHER, Set.of(), null,
                    more ? "capacity " + least + " or more" : "another capacity"));
        }
        if (!(right instanceof Ir.Const) || !op.equals("==") && !op.equals("!=")) {
            return Verdict.GAME;
        }
        return one(p, Set.of(text(right)), v, op.equals("!=") != not);
    }

    /** The minion's clan, sect or title is one of these. */
    private Verdict one(Ir.Prop p, Set<String> of, Minion v, boolean not) {
        String or = String.join(" or ", of);
        return switch (p.property().name()) {
            case "clan" -> not ? Verdict.of(v.clans().stream().noneMatch(of::contains), other("not " + clanName(or)))
                    : Verdict.of(v.anyClanAndSect() || v.clans().stream().anyMatch(of::contains), clan(List.copyOf(of)));
            case "sect" -> not ? Verdict.of(v.sects().stream().anyMatch(s -> !of.contains(s)) || v.sects().isEmpty(), other("not " + or))
                    : Verdict.of(v.anyClanAndSect() || v.sects().stream().anyMatch(of::contains), new Need(Kind.SECT, of, null, or));
            case "title" -> not ? Verdict.of(v.titles().stream().noneMatch(of::contains), other("no " + title(or)))
                    : Verdict.of(v.titles().stream().anyMatch(of::contains), new Need(Kind.TITLE, of, null, title(or)));
            default -> Verdict.GAME;
        };
    }

    private Verdict trait(Ir.Prop p, Minion v, boolean not) {
        String name = p.property().name();
        return switch (name) {
            case "titled" -> Verdict.of(v.titles().isEmpty() == not, not ? other("no title") : new Need(Kind.TITLE, Set.of(), null, "a title"));
            case "is_vampire" -> Verdict.of(v.vampire() != not, new Need(Kind.PATH, Set.of(name), null, not ? "no vampire" : "a vampire"));
            case "is_imbued" -> Verdict.of(v.vampire() == not, new Need(Kind.PATH, Set.of(name), null, not ? "no imbued" : "an imbued"));
            case "black_hand", "seraph", "infernal", "red_list", "sterile" -> Verdict.of(v.traits().contains(name) != not,
                    not || name.equals("sterile") ? other("not " + title(name)) : new Need(Kind.TRAIT, Set.of(name), null, switch (name) {
                        case "black_hand" -> "Black Hand";
                        case "red_list" -> "Red List";
                        case "seraph" -> "a Seraph";
                        default -> name;
                    }));
            case "has" -> p.args().size() == 1 && p.args().getFirst() instanceof Ir.Const c && c.value() instanceof DisciplineLevel d
                    ? Verdict.of(v.has(d) != not, not ? other("no " + d.discipline().names().getLast()) : discipline(d)) : Verdict.GAME;
            case "has_tag" -> !not && v.card() != null && p.args().getFirst() instanceof Ir.Const c
                    ? Verdict.of(v.traits().contains(String.valueOf(c.value())), other("a " + title(String.valueOf(c.value())))) : Verdict.GAME;
            default -> Verdict.GAME;
        };
    }

    private static Need other(String text) {
        return new Need(Kind.OTHER, Set.of(), null, text);
    }

    /** {@code inner_circle} in words. */
    static String title(String title) {
        return title.replace('_', ' ');
    }

    /** At least {@code least} of the player's ready vampires are such: every one of the crypt is taken as ready. */
    private Verdict count(Ir.Expr e, int least, Minion v) {
        List<Ir.Prop> parts = new ArrayList<>();
        if (!sum(e, parts) || least < 1) {
            return Verdict.GAME;
        }
        if (v == Minion.PLAIN) { // no vampire at all is "ready_vampires() >= 1" without a condition on them
            return parts.stream().anyMatch(p -> p.args().stream().allMatch(a -> a == null)) ? Verdict.MET : Verdict.of(false, other(vampires(parts)));
        }
        Verdict mine = ready(parts, v);
        if (least == 1) {
            return mine; // each of the crypt that is such makes the card playable
        }
        int n = 0;
        for (Minion x : minions) {
            if (!ready(parts, x).unmet()) {
                n += x.traits().contains("unique") ? 1 : crypt.get(x.card());
            }
        }
        if (n >= least) {
            return Verdict.MET;
        }
        // one more would do: this minion may become it. More than one is not followed.
        return mine.unmet() && n + 1 >= least ? mine : Verdict.of(false, other(least + " of " + vampires(parts)));
    }

    private static boolean sum(Ir.Expr e, List<Ir.Prop> parts) {
        if (e instanceof Ir.Binary b && b.op().equals("+")) {
            return sum(b.left(), parts) && sum(b.right(), parts);
        }
        if (e instanceof Ir.Prop p && p.target() instanceof Ir.Var x && x.name().equals("you")
                && (p.property().name().equals("ready_vampires") || p.property().name().equals("ready_imbued") || p.property().name().equals("imbued_in_play"))) {
            parts.add(p);
            return true;
        }
        return false;
    }

    private static String vampires(List<Ir.Prop> parts) {
        return parts.stream().map(p -> p.property().name().contains("imbued") ? "an imbued" : p.args().stream().filter(a -> a instanceof Ir.Const c && !(c.value() instanceof Boolean))
                .map(CryptFit::text).map(CryptFit::title).map(CryptFit::clanName).collect(Collectors.joining(" "))).collect(Collectors.joining(" or "));
    }

    private static Verdict ready(List<Ir.Prop> parts, Minion x) {
        Verdict out = null;
        for (Ir.Prop p : parts) {
            Verdict one = ready(p, x);
            out = out == null ? one : out.or(one);
        }
        return out;
    }

    private static Verdict ready(Ir.Prop p, Minion x) {
        if (p.property().name().contains("imbued")) {
            return Verdict.of(!x.vampire(), new Need(Kind.PATH, Set.of("imbued"), null, "an imbued"));
        }
        Verdict out = Verdict.of(x.vampire(), new Need(Kind.PATH, Set.of("vampire"), null, "a vampire"));
        for (int i = 0; i < p.args().size(); i++) {
            Ir.Expr a = p.args().get(i);
            if (a == null) {
                continue;
            }
            String param = p.property().params().get(i).name();
            if (!(a instanceof Ir.Const c)) {
                return Verdict.GAME;
            }
            String s = String.valueOf(c.value());
            out = out.and(switch (param) {
                case "clan" -> Verdict.of(x.clans().contains(s), clan(List.of(s)));
                case "sect" -> Verdict.of(x.sects().contains(s), new Need(Kind.SECT, Set.of(s), null, s));
                case "title" -> Verdict.of(x.titles().contains(s), new Need(Kind.TITLE, Set.of(s), null, title(s)));
                case "titled" -> Verdict.of(!x.titles().isEmpty(), new Need(Kind.TITLE, Set.of(), null, "a title"));
                case "black_hand" -> Verdict.of(x.traits().contains(param), new Need(Kind.TRAIT, Set.of(param), null, "Black Hand"));
                case "seraph" -> Verdict.of(x.traits().contains(param), new Need(Kind.TRAIT, Set.of(param), null, "a Seraph"));
                case "infernal" -> Verdict.of(x.traits().contains(param), new Need(Kind.TRAIT, Set.of(param), null, param));
                case "min_capacity" -> Verdict.of(x.capacity() >= (Integer) c.value(), new Need(Kind.CAPACITY, Set.of(), null, "capacity " + s + " or more"));
                case "path" -> path(s, x);
                default -> Verdict.GAME;
            });
        }
        return out;
    }

    // ---- what a crypt card is -----------------------------------------------------------------------------------

    private static Minion minion(Ir.CardProgram p) {
        Ir.Traits t = p.traits();
        Map<Discipline, Boolean> disciplines = new LinkedHashMap<>();
        t.disciplines().forEach(g -> g.forEach(d -> disciplines.merge(d.discipline(), d.superior(), Boolean::logicalOr)));
        Set<String> clans = new LinkedHashSet<>(t.clans());
        Set<String> sects = new LinkedHashSet<>(t.sect() == null ? List.of() : List.of(t.sect()));
        Set<String> titles = new LinkedHashSet<>(t.title() == null ? List.of() : List.of(t.title()));
        Set<String> traits = new LinkedHashSet<>(p.tags());
        // "Non-unique", "Tupdogs are not unique": every other crypt card is unique
        if (!t.text().contains("Non-unique") && !t.text().contains("are not unique")) {
            traits.add("unique");
        }
        List<String> recruits = new ArrayList<>();
        boolean anyBasic = false;
        boolean anyClanAndSect = false;
        for (Ir.Invoke i : always(p)) {
            String value = i.args().size() < 2 ? null : text(i.args().get(1));
            boolean plain = i.args().stream().skip(2).allMatch(a -> a == null);
            switch (i.primitive().name()) {
                case "discipline" -> {
                    if (((Ir.Const) i.args().get(1)).value() instanceof DisciplineLevel d) {
                        disciplines.merge(d.discipline(), d.superior(), Boolean::logicalOr);
                    }
                }
                case "any_discipline_basic" -> anyBasic = true;
                case "as_any_clan_and_sect" -> anyClanAndSect = true;
                case "play_as_clan" -> clans.add(value);
                case "play_as_sect" -> sects.add(value);
                case "recruit_as_if" -> recruits.add(value.toLowerCase(Locale.ROOT));
                case "play_as_title", "title" -> {
                    if (plain || i.primitive().name().equals("title")) {
                        titles.add(value);
                    }
                }
                case "sterile" -> traits.add("sterile");
                default -> {
                }
            }
        }
        int capacity = t.capacity() != null ? t.capacity() : t.life() == null ? 0 : t.life();
        return new Minion(p, t.types().contains(CardType.VAMPIRE), disciplines, anyBasic, clans, sects, anyClanAndSect, titles, traits, capacity,
                t.path(), recruits);
    }

    /** What a crypt card says of itself with no condition. */
    private static List<Ir.Invoke> always(Ir.CardProgram p) {
        List<Ir.Invoke> out = new ArrayList<>();
        for (Ir.ModeProgram m : p.modes()) {
            for (Ir.StaticEffect s : m.statics()) {
                if (s.during() == null && s.condition() == null) {
                    top(s.body(), out);
                }
            }
        }
        out.removeIf(i -> i.args().isEmpty() || !(i.args().getFirst() instanceof Ir.Var v && v.name().equals("self"))
                || i.primitive().name().equals("discipline") && !(i.args().get(1) instanceof Ir.Const));
        return out;
    }

    private static void top(Ir.Effect e, List<Ir.Invoke> out) {
        switch (e) {
            case Ir.Seq s -> s.steps().forEach(x -> top(x, out));
            case Ir.Together t -> t.parts().forEach(x -> top(x, out));
            case Ir.Invoke i -> out.add(i);
            case null, default -> {
            }
        }
    }

    // ---- what the deck can give ---------------------------------------------------------------------------------

    private static void gifts(Ir.CardProgram p, List<Gift> out) {
        if (p.tags().contains("play_stored_combat")) {
            out.add(new Gift(Kind.DISCIPLINE, Set.of(), false, true, null, p));
        }
        CardSense.invokes(p, i -> {
            Integer only = p.traits().crypt() && !i.args().isEmpty() && i.args().getFirst() instanceof Ir.Var v && v.name().equals("self") ? p.id() : null;
            List<Object> values = i.args().stream().filter(Ir.Const.class::isInstance).map(a -> ((Ir.Const) a).value()).toList();
            Consumer<Kind> give = k -> out.add(new Gift(k, Set.of(), true, true, only, p));
            switch (i.primitive().name()) {
                case "discipline", "discipline_level", "master_discipline", "gain_discipline_level", "discipline_basic_for", "play_as_vampire",
                     "clan_discipline", "linked_discipline", "chosen_discipline_level", "copy_disciplines", "disciplines_of", "choose_discipline",
                     "gain_discipline_of_victim", "gain_superior_discipline_of", "chosen_disciplines_superior", "stored_names_as_superior",
                     "unmet_power", "mirror" -> {
                    // the last one named: linked_discipline gives the second
                    List<DisciplineLevel> named = values.stream().filter(DisciplineLevel.class::isInstance).map(DisciplineLevel.class::cast).toList();
                    boolean adds = i.primitive().name().contains("level") || i.primitive().name().startsWith("master") || i.primitive().name().startsWith("linked");
                    if (named.isEmpty()) {
                        give.accept(Kind.DISCIPLINE);
                    } else {
                        DisciplineLevel d = named.getLast();
                        out.add(new Gift(Kind.DISCIPLINE, Set.of(d.discipline().name()), adds || d.superior(), true, only, p));
                    }
                    if (i.primitive().name().equals("master_discipline")) {
                        give.accept(Kind.CAPACITY);
                    }
                }
                case "any_discipline_basic" -> out.add(new Gift(Kind.DISCIPLINE, Set.of(), false, true, only, p));
                case "master_discipline_superior", "raise_inferior_discipline", "discipline_as_superior", "combat_cards_as_superior", "combat_disciplines_superior" ->
                        out.add(new Gift(Kind.DISCIPLINE, Set.of(), true, false, only, p));
                case "title", "play_as_title" -> out.add(new Gift(Kind.TITLE, named(i, 1), true, true, only, p));
                case "make_liaison" -> out.add(new Gift(Kind.TITLE, Set.of("liaison"), true, true, only, p));
                case "set_sect", "imprint_sect", "play_as_sect", "sect_rewrite", "merged_sect" -> out.add(new Gift(Kind.SECT, named(i, 1), true, true, only, p));
                case "counter_sect" -> out.add(new Gift(Kind.SECT, named(i, 2), true, true, only, p));
                case "become_vampire" -> give.accept(Kind.SECT);
                case "play_as_clan", "choose_clan" -> out.add(new Gift(Kind.CLAN, named(i, 1), true, true, only, p));
                case "clan_and_sect_from", "imprint" -> {
                    give.accept(Kind.CLAN);
                    give.accept(Kind.SECT);
                }
                case "as_any_clan_and_sect" -> {
                    give.accept(Kind.CLAN);
                    give.accept(Kind.SECT);
                    give.accept(Kind.TITLE);
                    give.accept(Kind.TRAIT);
                }
                case "gains_black_hand" -> out.add(new Gift(Kind.TRAIT, Set.of("black_hand"), true, true, only, p));
                case "gains_seraph" -> out.add(new Gift(Kind.TRAIT, Set.of("seraph"), true, true, only, p));
                case "gains_infernal" -> out.add(new Gift(Kind.TRAIT, Set.of("infernal"), true, true, only, p));
                case "becomes_red_list" -> out.add(new Gift(Kind.TRAIT, Set.of("red_list"), true, true, only, p));
                case "capacity" -> {
                    if (!(values.stream().anyMatch(x -> x instanceof Integer n && n < 0))) {
                        give.accept(Kind.CAPACITY);
                    }
                }
                default -> {
                }
            }
        });
    }

    /** The constant an argument is, or none: whatever is chosen in the game. */
    private static Set<String> named(Ir.Invoke i, int arg) {
        String s = i.args().size() > arg ? text(i.args().get(arg)) : null;
        return s == null ? Set.of() : Set.of(s);
    }

    // ---- what a card asks for -----------------------------------------------------------------------------------

    /** The clan, title, sect or other requirement a card has in every mode, its Disciplines left out; empty for none. */
    static String asks(Ir.CardProgram c) {
        CryptFit none = new CryptFit(Map.of(), List.of());
        String least = null;
        for (Ir.ModeProgram m : modes(c)) {
            Verdict v = none.verdict(c, m, Minion.PLAIN);
            String text = v.ways().stream().map(w -> w.stream().filter(n -> n.kind() != Kind.DISCIPLINE).sorted(Comparator.comparing(Need::kind)).map(Need::text).distinct()
                    .collect(Collectors.joining(", "))).filter(s -> !s.isEmpty()).distinct().collect(Collectors.joining(" or "));
            least = least == null || text.length() < least.length() ? text : least;
        }
        return least == null ? "" : least;
    }

    /** The crypt cards that meet {@link #asks}, whatever their Disciplines. */
    static Set<Ir.CardProgram> meet(Ir.CardProgram c, Map<Ir.CardProgram, Integer> crypt) {
        CryptFit f = new CryptFit(crypt, List.of());
        Set<Ir.CardProgram> out = new LinkedHashSet<>();
        for (Minion v : f.minions) {
            if (modes(c).stream().map(m -> f.verdict(c, m, v)).anyMatch(r -> !r.unmet()
                    || r.ways().stream().anyMatch(w -> w.stream().allMatch(n -> n.kind() == Kind.DISCIPLINE)))) {
                out.add(v.card());
            }
        }
        return out;
    }
}
