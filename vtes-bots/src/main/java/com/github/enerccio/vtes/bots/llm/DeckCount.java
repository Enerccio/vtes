package com.github.enerccio.vtes.bots.llm;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.PlayerView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * What is left of a player's own deck, counted (the player knows the list and sees what has left it), and the exact
 * chances of drawing it. The order is hidden, so every card left is as likely as any other to come next.
 */
public record DeckCount(List<Line> lines, int left, int pile, String top) {

    /** One card of the deck: copies left. */
    public record Line(String name, List<String> kinds, int copies) {
    }

    public static DeckCount of(PlayerView v, boolean crypt) {
        PlayerView.Unseen u = v.unseen(crypt);
        CardRegistry r = v.registry();
        List<Line> lines = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : u.counts().entrySet()) {
            Ir.CardProgram p = r.get(e.getKey());
            lines.add(new Line(p.name() + (p.traits().advanced() ? " (advanced)" : ""), kinds(p), e.getValue()));
        }
        lines.sort(Comparator.comparingInt(Line::copies).reversed().thenComparing(Line::name));
        return new DeckCount(List.copyOf(lines), u.cards(), u.pile(), u.top() < 0 ? null : r.get(u.top()).name());
    }

    /** What a card can be searched by: its types, Disciplines and clans, in lower case. */
    private static List<String> kinds(Ir.CardProgram p) {
        List<String> out = new ArrayList<>();
        p.traits().types().forEach(t -> out.add(t.name().toLowerCase(Locale.ROOT).replace('_', ' ')));
        p.traits().disciplines().forEach(g -> g.forEach(d -> {
            String a = d.discipline().abbreviation().toLowerCase(Locale.ROOT);
            if (!out.contains(a)) {
                out.add(a);
            }
        }));
        p.traits().clans().forEach(c -> out.add(c.toLowerCase(Locale.ROOT)));
        return List.copyOf(out);
    }

    /** The chance that at least one of {@code copies} cards is among the next {@code draws} of {@code left} (0 to 1). */
    public static double chance(int left, int copies, int draws) {
        if (copies <= 0 || draws <= 0 || left <= 0) {
            return 0;
        }
        double none = 1;
        for (int i = 0; i < Math.min(draws, left); i++) {
            none *= Math.max(0, left - copies - i) / (double) (left - i);
        }
        return 1 - none;
    }

    public int copies(Predicate<Line> which) {
        return lines.stream().filter(which).mapToInt(Line::copies).sum();
    }

    /** Matches part of a card's name, or a whole kind ("reaction", "dom", "ventrue"). */
    public static Predicate<Line> matching(String filter) {
        String f = filter.toLowerCase(Locale.ROOT).strip().replaceAll("[\\[\\]]", "");
        return l -> l.name().toLowerCase(Locale.ROOT).contains(f) || l.kinds().contains(f);
    }

    /**
     * The count as text, each card with its chance to be the next one and to be among the next {@code draws}.
     *
     * @param filter only the cards it matches ({@link #matching}), with their chance together; blank for all
     */
    public String text(String what, String filter, int draws) {
        if (left == 0) {
            return "Your " + what + " is empty: nothing left to draw.";
        }
        int d = Math.max(1, Math.min(draws, Math.max(1, pile)));
        StringBuilder b = new StringBuilder("Your ").append(what).append(": ").append(pile).append(" cards left");
        if (left != pile) {
            b.append(" (").append(left).append(" of yours are unseen: ").append(left - pile).append(" lie face down elsewhere)");
        }
        b.append('.');
        if (top != null) {
            b.append(" The next card is ").append(top).append(" (you may look at it).");
        }
        Predicate<Line> which = filter == null || filter.isBlank() ? l -> true : matching(filter);
        List<Line> shown = lines.stream().filter(which).toList();
        if (filter != null && !filter.isBlank()) {
            int k = copies(which);
            b.append("\nAny \"").append(filter.strip()).append("\": ").append(k).append(" left, ").append(odds(k, d));
            if (k == 0) {
                return b.append(". None is left to draw.").toString();
            }
        } else {
            java.util.TreeMap<String, Integer> types = new java.util.TreeMap<>();
            lines.forEach(l -> types.merge(l.kinds().getFirst(), l.copies(), Integer::sum));
            b.append("\nBy type: ").append(String.join(", ", types.entrySet().stream()
                    .map(e -> e.getValue() + " " + e.getKey() + " (" + percent(chance(left, e.getValue(), 1)) + ")").toList()));
        }
        for (Line l : shown) {
            b.append("\n").append(l.copies()).append("x ").append(l.name()).append(" (").append(String.join(", ", l.kinds())).append("): ")
                    .append(odds(l.copies(), d));
        }
        return b.toString();
    }

    /** The count on one line: copies left of each card. */
    public String brief() {
        return pile + (left == pile ? "" : " (and " + (left - pile) + " of yours face down elsewhere)") + (left == 0 ? "" : ": "
                + String.join(", ", lines.stream().map(l -> l.copies() + " " + l.name()).toList()));
    }

    private String odds(int copies, int draws) {
        return percent(chance(left, copies, 1)) + " next card" + (draws > 1
                ? ", " + percent(chance(left, copies, draws)) + " within " + draws + " draws" : "");
    }

    static String percent(double p) {
        return p > 0 && p < 0.001 ? "<0.1%" : String.format(Locale.ROOT, "%.1f%%", 100 * p);
    }
}
