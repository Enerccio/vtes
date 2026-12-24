package com.github.enerccio.vtes.bots.llm;

import com.github.enerccio.vtes.bots.DeckAnalysis;
import com.github.enerccio.vtes.bots.DeckAnalysis.Playable;
import com.github.enerccio.vtes.bots.DeckAnalysis.Who;
import com.github.enerccio.vtes.bots.Suggestions;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.github.enerccio.vtes.bots.llm.DeckCount.percent;

/**
 * What the app knows of a deck, as text for a model: its list, its numbers ({@link DeckAnalysis}), what is suggested for it
 * ({@link Suggestions}) and what a test found ({@link TrialReport}). Every number in it was counted here; none is left to the model.
 */
public final class DeckWords {

    /** The cards of the deck a test report names on each side. */
    private static final int CARDS = 8;

    private DeckWords() {
    }

    /** A card's name as {@link CardNames} finds it again: a crypt card with its group, a custom card with its number. */
    public static String name(Ir.CardProgram p) {
        return p.name() + (p.traits().crypt() && p.traits().group() != null ? " (G" + p.traits().group() + ")" : "") + (p.traits().advanced() ? " (ADV)" : "")
                + CardNames.number(p);
    }

    /** A card in a line: name, kind, cost and what it says, cut after {@code most} characters; 0 leaves the text out. */
    public static String line(Ir.CardProgram p, int most) {
        Ir.Traits t = p.traits();
        List<String> facts = new ArrayList<>();
        if (t.crypt()) {
            facts.add((t.capacity() != null ? "capacity " + t.capacity() : "life " + t.life()));
            facts.add(DeckList.clan(p));
            facts.add(DeckList.disciplines(p));
            facts.add(t.sect() == null ? "" : t.sect());
            facts.add(t.title() == null ? "" : t.title());
        } else {
            facts.add(DeckList.type(p));
            facts.add(DeckList.clan(p));
            facts.add(t.disciplines().stream().map(g -> g.stream().map(DisciplineLevel::toString).collect(Collectors.joining(" and "))).collect(Collectors.joining(" or ")));
            facts.add(t.requirement() == null ? "" : "requires " + t.requirement());
            facts.add(t.poolCost() == null ? "" : t.poolCost() + " pool");
            facts.add(t.bloodCost() == null ? "" : t.bloodCost() + " blood");
        }
        String text = t.text().replaceAll("\\s*\\n\\s*", " / ");
        return name(p) + " (" + facts.stream().filter(f -> !f.isBlank()).collect(Collectors.joining(", ")) + ")"
                + (most == 0 ? "" : ": " + (text.length() <= most ? text : text.substring(0, most) + "..."));
    }

    /** The list, a line for each card with its count. @param about what else to say of a card; empty for nothing */
    public static String list(Deck deck, CardRegistry registry, Function<Ir.CardProgram, String> about) {
        StringBuilder b = new StringBuilder("Crypt (").append(deck.crypt().size()).append(")");
        cards(b, DeckList.crypt(deck, registry), about);
        b.append("\nLibrary (").append(deck.library().size()).append(")");
        DeckList.library(deck, registry).forEach((type, of) -> cards(b, of, about));
        return b.toString();
    }

    private static void cards(StringBuilder b, Map<Ir.CardProgram, Integer> of, Function<Ir.CardProgram, String> about) {
        of.forEach((p, n) -> {
            String more = about.apply(p);
            b.append("\n").append(n).append("x ").append(line(p, 0)).append(more.isEmpty() ? "" : " [" + more + "]");
        });
    }

    // ---- the numbers --------------------------------------------------------------------------------------------------

    public static String analysis(DeckAnalysis a) {
        DeckAnalysis.Crypt c = a.crypt();
        DeckAnalysis.Library l = a.library();
        StringBuilder b = new StringBuilder("CRYPT: ").append(c.size()).append(" cards, average capacity ").append(number(c.average(), 1)).append(", four of them cost ")
                .append(c.least()).append(" to ").append(c.most()).append(" pool.\nCapacities: ").append(c.capacities().entrySet().stream()
                        .map(e -> e.getValue() + " of " + e.getKey()).collect(Collectors.joining(", ")))
                .append(".\nChance of one of this capacity or less among the first four: ").append(c.capacities().keySet().stream()
                        .map(i -> i + ": " + percent(c.openingUpTo(i))).collect(Collectors.joining(", ")))
                .append(".\nClans: ").append(counted(c.clans())).append(". Sects: ").append(counted(c.sects())).append(". Titles: ")
                .append(c.titles().isEmpty() ? "none" : counted(c.titles()) + ", " + c.votes() + " votes in all").append(".\nChance of having each among the first four: ")
                .append(c.cards().entrySet().stream().map(e -> e.getValue() + "x " + name(e.getKey()) + " " + percent(c.openingWith(e.getValue()))).collect(Collectors.joining(", ")))
                .append(".\n\nLIBRARY: ").append(l.size()).append(" cards. By type (and the chance of at least one in the starting hand of 7): ")
                .append(l.types().stream().map(t -> t.cards() + " " + t.type() + " (" + percent(t.opening()) + ")").collect(Collectors.joining(", ")))
                .append(".\n").append(l.trifles()).append(" of the master cards are trifles. Costs: ").append(cost(l.pool(), "pool")).append("; ").append(cost(l.blood(), "blood")).append('.');
        b.append("\n\nDISCIPLINES (library cards that use it; vampires who have it, at superior; chance of one who has it among the first four)");
        a.disciplines().forEach(d -> b.append("\n- ").append(d.discipline().names().getLast()).append(": ").append(d.cards()).append(" cards; ").append(d.vampires())
                .append(" of ").append(c.size()).append(" vampires, ").append(d.superior()).append(" at superior; ").append(percent(d.opening())));
        if (!a.asks().isEmpty()) {
            b.append("\n\nALSO REQUIRED (cards that require it; vampires who are it as printed; chance of one among the first four)");
            a.asks().forEach(x -> b.append("\n- ").append(x.what()).append(": ").append(x.cards()).append(" cards; ").append(x.vampires()).append(" of ").append(c.size())
                    .append("; ").append(percent(x.opening())));
        }
        b.append("\n\nWHO CAN PLAY THE CARDS (as printed; whom a card can be put on is not looked at)");
        String all = a.cards().stream().filter(p -> p.who() == Who.ANYONE || p.who() == Who.SOME && p.vampires() == c.size()).map(p -> p.copies() + "x " + p.card().name())
                .collect(Collectors.joining(", "));
        b.append("\n- everybody, or no vampire needed: ").append(all.isEmpty() ? "none" : all);
        a.cards().stream().filter(p -> p.who() != Who.ANYONE && !(p.who() == Who.SOME && p.vampires() == c.size())).forEach(p -> b.append("\n- ").append(who(p, c.size())));
        b.append("\n\nWHAT THE CARDS ARE FOR (read from what the engine does with them; a card can count more than once)");
        a.roles().forEach((role, cards) -> b.append("\n- ").append(role.text()).append(": ").append(a.count(role)).append(" (")
                .append(cards.entrySet().stream().map(e -> e.getValue() + "x " + e.getKey().name()).collect(Collectors.joining(", "))).append(')'));
        return b.toString();
    }

    private static String who(Playable p, int size) {
        String card = p.copies() + "x " + p.card().name() + ": ";
        return card + switch (p.who()) {
            case ANYONE -> "everybody";
            case SOME, FEW -> p.vampires() + " of " + size + (p.missing().isEmpty() ? "" : " (the others lack " + p.missing() + ")");
            case HELPED -> "nobody as printed (they lack " + p.missing() + "); " + p.later() + " could with " + String.join(" or ", p.helpers());
            case NOBODY -> "NOBODY in the crypt can play it (they lack " + p.missing() + ")";
            case UNJUDGED -> "nobody as printed, by a requirement that isn't judged here (" + p.missing() + "): read the card";
        };
    }

    private static String cost(DeckAnalysis.Cost c, String what) {
        return c.cards() == 0 ? "no card costs " + what : c.cards() + " cards cost " + c.total() + " " + what + " together" + (c.x() == 0 ? "" : " (" + c.x() + " more cost X)");
    }

    private static String counted(Map<String, Integer> of) {
        return of.isEmpty() ? "none" : of.entrySet().stream().map(e -> e.getValue() + " " + e.getKey()).collect(Collectors.joining(", "));
    }

    // ---- the suggestions ------------------------------------------------------------------------------------------------

    public static String suggestions(Suggestions s) {
        Suggestions.Compared c = s.compared();
        StringBuilder b = new StringBuilder("Compared with ").append(c.decks()).append(' ').append(c.against().text())
                .append(". This says what others play, not what is better: only a test can tell that.");
        if (c.unlike()) {
            b.append(" Their libraries have only ").append(percent(c.library())).append(" in common with this one: it plays the crypt in another way, and what they play may not fit it.");
        }
        if (!s.gaps().isEmpty()) {
            b.append("\n\nLITTLE OR MUCH BESIDE THEM");
            for (Suggestions.Gap g : s.gaps()) {
                b.append("\n- ").append(g.what()).append(": ").append(g.reason());
                g.cards().forEach(a -> b.append("\n    could fill it: ").append(add(a)));
            }
        }
        if (!s.together().isEmpty()) {
            b.append("\n\nTHEY OFTEN PLAY, THIS DECK DOESN'T");
            s.together().forEach(a -> b.append("\n- ").append(add(a)));
        }
        if (!s.cuts().isEmpty()) {
            b.append("\n\nONLY THIS DECK PLAYS (candidates to go out, or what makes the deck its own: the numbers don't say which)");
            s.cuts().forEach(x -> b.append("\n- ").append(x.copies()).append("x ").append(name(x.card())).append(": ").append(x.reason()));
        }
        return s.gaps().isEmpty() && s.together().isEmpty() && s.cuts().isEmpty() ? b + "\nNothing stands out." : b.toString();
    }

    private static String add(Suggestions.Add a) {
        return a.copies() + "x " + name(a.card()) + ": " + a.reason() + (a.out() == null ? "" : " (for a start, in place of " + name(a.out()) + ")");
    }

    // ---- the tests ------------------------------------------------------------------------------------------------------

    /** What a test of a deck found. */
    public static String test(TrialReport r, CardRegistry registry) {
        if (r.games() == 0) {
            return "No game was finished.";
        }
        TrialReport.Result t = r.tested();
        StringBuilder b = new StringBuilder(games(r)).append(". Five seats, twelve rounds at most, every seat played by the same simple bot.")
                .append("\nVictory points a game: ").append(mean(t.vp())).append(" (an average seat at these tables: ").append(number(t.averageVp(), 2)).append(").")
                .append("\nGames won: ").append(percent(t.wins().value())).append(" ± ").append(percent(t.wins().margin())).append(" (an average seat: ").append(percent(t.averageWins())).append(").");
        TrialReport.Endings e = t.endings();
        b.append("\nIt ended ousted in ").append(share(e.ousted(), r.games())).append(" of the games, still in at the time limit in ").append(share(e.time(), r.games()))
                .append(", the last one in in ").append(share(e.last(), r.games())).append('.');
        b.append("\nIts first minion came into play in round ").append(number(t.firstMinion(), 1)).append(" on average. It played ").append(number(t.played(), 1)).append(" of the ")
                .append(number(t.drawn(), 1)).append(" library cards it drew in a game.");
        b.append("\nBy round (its pool while in, the others' pool, games in which it was ousted, Methuselahs it ousted): ").append(t.rounds().stream().filter(x -> x.in() > 0)
                .map(x -> x.round() + ": " + number(x.pool(), 0) + ", " + number(x.others(), 0) + ", " + x.ousted() + ", " + x.made()).collect(Collectors.joining(" | ")));
        b.append("\nLibrary cards most often drawn and never played: ").append(t.library().stream().filter(u -> u.drawn() >= 10).limit(CARDS)
                .map(u -> name(registry.get(u.card())) + " " + percent(u.unplayed())).collect(Collectors.joining(", ")));
        b.append("\nCrypt cards that came into play (of the games they were drawn in): ").append(t.crypt().stream().filter(u -> u.drawn() > 0).limit(12)
                .map(u -> name(registry.get(u.card())) + " " + percent((double) u.played() / u.drawn())).collect(Collectors.joining(", ")));
        return b.append("\n").append(BOTS).toString();
    }

    private static final String BOTS = "These are facts about bots: they play by rules of thumb, make no deals and don't talk, and a combination they don't know makes a deck or a card look worse than it is.";

    /** What a test of a change found: the changed deck is the report's first, the deck as it is its other. */
    public static String change(TrialReport r) {
        if (r.games() == 0 || r.difference() == null) {
            return "No pair of games was finished.";
        }
        return games(r) + " played with and without the change, at the same tables with the same luck.\nVictory points a game: " + number(r.tested().vp().value(), 2) + " with it, "
                + number(r.other().vp().value(), 2) + " without: " + difference(r.difference()) + ".\nGames won: " + percent(r.tested().wins().value()) + " with it, "
                + percent(r.other().wins().value()) + " without.\n" + verdict(r.difference(), r.games()) + "\n" + BOTS;
    }

    /** "+0.12 ± 0.20". */
    public static String difference(TrialReport.Difference d) {
        return (d.vp().value() < 0 ? "-" : "+") + number(Math.abs(d.vp().value()), 2) + " ± " + number(d.vp().margin(), 2);
    }

    /** What may be said of it, in words that leave the model nothing to interpret. */
    private static String verdict(TrialReport.Difference d, int games) {
        int needed = d.needed(0.2);
        return switch (d.verdict()) {
            case SAME -> "RESULT: NO DIFFERENCE. Every game went the same way.";
            case BETTER -> "RESULT: BETTER for these bots, by more than chance explains (1 test in 20 says so wrongly).";
            case WORSE -> "RESULT: WORSE for these bots, by more than chance explains (1 test in 20 says so wrongly).";
            case TOO_SMALL -> "RESULT: NOT SHOWN. The difference is no larger than chance makes it: don't call the change better or worse."
                    + (needed > games ? " To find a difference of 0.2 victory points takes about " + needed + " pairs." : " A difference of 0.2 victory points would most likely have shown.");
            case TOO_FEW -> "RESULT: TOO FEW GAMES went differently to say anything.";
        };
    }

    private static String games(TrialReport r) {
        boolean pairs = r.other() != null;
        return r.games() + (pairs ? " pairs of games" : " games") + (r.games() + r.failed() < r.asked() ? " (of " + r.asked() + " asked for)" : "");
    }

    private static String mean(TrialReport.Mean m) {
        return number(m.value(), 2) + " ± " + number(m.margin(), 2);
    }

    private static String share(int n, int of) {
        return percent((double) n / of);
    }

    private static String number(double x, int places) {
        return String.format(Locale.ROOT, "%." + places + "f", x);
    }
}
