package com.github.enerccio.vtes.bots.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.engine.CardSets;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.github.enerccio.vtes.bots.llm.PlayerTools.opt;

/** The search over every card ({@link CardSearch}) as a tool of a model: its filters by the names people use, the cards a line each. */
public final class SearchTool {

    private static final int SHOWN = 20;
    private static final int MOST = 40;
    private static final int TEXT = 220;

    /** What a search is asked for; whoever knows what the user owns adds a filter of its own ({@link PlayerTools#tool}). */
    public static final List<PlayerTools.Arg> ARGS = List.of(
            opt("name", "string", "Words of the card's name"),
            opt("text", "string", "Words that must all stand in the card's text (plain words, not a pattern)"),
            opt("crypt", "boolean", "true: only crypt cards; false: only library cards; left out: both"),
            opt("type", "strings", "Any of these types: master, action, action modifier, reaction, combat, political action, ally, equipment, retainer, event"),
            opt("clan", "strings", "Any of these clans"),
            opt("discipline", "strings", "Disciplines, as \"dominate\", \"dom\" or \"DOM\" (capitals: superior). A crypt card must have all of them, a library card use one"),
            opt("group", "strings", "Crypt cards of any of these groups"),
            opt("title", "strings", "Crypt cards with any of these titles"),
            opt("capacity_min", "integer", "Crypt cards of at least this capacity"),
            opt("capacity_max", "integer", "Crypt cards of at most this capacity"),
            opt("pool_cost_max", "integer", "Library cards that cost at most this much pool"),
            opt("blood_cost_max", "integer", "Library cards that cost at most this much blood"),
            opt("keyword", "strings", "All of these keywords, such as unique, trifle, location, hunting_ground, wake, weapon, out_of_turn, title"),
            opt("set", "strings", "Printed in any of these sets, by code or name"),
            opt("custom", "boolean", "true: only custom cards, which users of this server made; left out: only official cards"),
            opt("limit", "integer", "How many to show (default " + SHOWN + ", at most " + MOST + ")"));

    private SearchTool() {
    }

    /**
     * Runs a search.
     *
     * @param only  what else a card has to be
     * @param about what else to say of a card, such as how many the deck has; empty for nothing
     * @throws IllegalArgumentException naming what there is, when a filter asks for something that doesn't exist
     */
    public static String find(CardSearch search, JsonNode in, Predicate<Ir.CardProgram> only, Function<Ir.CardProgram, String> about) {
        CardSearch.Query q = query(search, in);
        List<Ir.CardProgram> found = search.find(q).stream().filter(only).toList();
        int limit = Math.clamp(in.path("limit").asInt(SHOWN), 1, MOST);
        if (found.isEmpty()) {
            return "No card fits. Ask for less: fewer words of the text, or fewer filters.";
        }
        StringBuilder b = new StringBuilder(found.size() == 1 ? "1 card fits" : found.size() + " cards fit");
        if (found.size() > limit) {
            b.append(", the first ").append(limit).append(" by name are shown; narrow the search to see others");
        }
        b.append(". Texts may be cut: read_cards has them whole.");
        for (Ir.CardProgram p : found.subList(0, Math.min(limit, found.size()))) {
            String more = about.apply(p);
            b.append("\n- ").append(DeckWords.line(p, TEXT)).append(more.isEmpty() ? "" : " [" + more + "]");
        }
        return b.toString();
    }

    private static CardSearch.Query query(CardSearch search, JsonNode in) {
        CardSearch.Query q = new CardSearch.Query();
        q.custom = in.path("custom").asBoolean(false);
        q.name = in.path("name").asText("");
        q.text = in.path("text").asText("");
        q.crypt = in.hasNonNull("crypt") ? in.path("crypt").asBoolean() : null;
        q.types = DeckTools.strings(in.path("type")).stream().map(t -> CardType.find(t).orElseThrow(() -> unknown("type", t,
                List.of(CardType.values()).stream().map(CardType::csvName).toList()))).collect(Collectors.toSet());
        q.clans = known("clan", DeckTools.strings(in.path("clan")), search.clans());
        q.titles = known("title", DeckTools.strings(in.path("title")), search.titles());
        q.groups = Set.copyOf(DeckTools.strings(in.path("group")).stream().map(g -> g.toUpperCase(Locale.ROOT).replaceFirst("^(GROUP\\s*|G)(?=\\d)", "")).toList());
        q.tags = known("keyword", DeckTools.strings(in.path("keyword")).stream().map(k -> k.strip().replaceAll("[ -]", "_")).toList(), search.tags());
        q.sets = sets(DeckTools.strings(in.path("set")));
        Set<Discipline> disciplines = new LinkedHashSet<>();
        for (String d : DeckTools.strings(in.path("discipline"))) {
            DisciplineLevel l = DisciplineLevel.parse(d).orElse(null);
            disciplines.add(l != null ? l.discipline() : Discipline.find(d.replaceFirst("(?i)^superior ", ""))
                    .orElseThrow(() -> unknown("Discipline", d, List.of(Discipline.values()).stream().map(x -> x.names().getFirst()).toList())));
            q.superior |= l != null && l.superior() || d.toLowerCase(Locale.ROOT).startsWith("superior ");
        }
        q.disciplines = disciplines;
        q.capacityFrom = number(in, "capacity_min");
        q.capacityTo = number(in, "capacity_max");
        q.poolTo = number(in, "pool_cost_max");
        q.bloodTo = number(in, "blood_cost_max");
        q.legal = true;
        return q;
    }

    private static Integer number(JsonNode in, String name) {
        return in.hasNonNull(name) && in.path(name).asText().strip().matches("\\d+") ? Integer.valueOf(in.path(name).asText().strip()) : null;
    }

    /** The values as the cards have them, whatever the capitals. */
    private static Set<String> known(String what, List<String> asked, List<String> there) {
        Set<String> out = new LinkedHashSet<>();
        for (String a : asked) {
            List<String> same = there.stream().filter(t -> t.equalsIgnoreCase(a)).toList();
            List<String> hits = same.isEmpty() ? there.stream().filter(t -> t.toLowerCase(Locale.ROOT).contains(a.toLowerCase(Locale.ROOT))).toList() : same;
            if (hits.isEmpty()) {
                throw unknown(what, a, there);
            }
            out.addAll(hits);
        }
        return out;
    }

    private static Set<String> sets(List<String> asked) {
        Set<String> out = new LinkedHashSet<>();
        for (String a : asked) {
            List<String> hits = CardSets.all().stream().filter(s -> s.code().equalsIgnoreCase(a) || s.name().equalsIgnoreCase(a)).map(CardSets.CardSet::code).toList();
            if (hits.isEmpty()) {
                hits = CardSets.all().stream().filter(s -> s.name().toLowerCase(Locale.ROOT).contains(a.toLowerCase(Locale.ROOT))).map(CardSets.CardSet::code).toList();
            }
            if (hits.isEmpty()) {
                throw unknown("set", a, new ArrayList<>(CardSets.all().stream().map(CardSets.CardSet::name).toList()));
            }
            out.addAll(hits);
        }
        return out;
    }

    private static IllegalArgumentException unknown(String what, String asked, List<String> there) {
        return new IllegalArgumentException("there is no " + what + " \"" + asked + "\"; there are: " + String.join(", ", there));
    }
}
