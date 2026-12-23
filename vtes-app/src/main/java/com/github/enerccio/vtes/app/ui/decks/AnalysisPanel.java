package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.bots.CardRoles;
import com.github.enerccio.vtes.bots.DeckAnalysis;
import com.github.enerccio.vtes.bots.DeckAnalysis.Playable;
import com.github.enerccio.vtes.bots.DeckAnalysis.Who;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** The numbers of a deck ({@link DeckAnalysis}) in small tables. A card named in them is pointed at and opened like one of the deck. */
class AnalysisPanel extends Div {

    private final CardFinder.Host host;
    /** The roles whose cards are unfolded; they stay so when the deck changes. */
    private final Set<CardRoles> unfolded = EnumSet.noneOf(CardRoles.class);

    AnalysisPanel(CardFinder.Host host) {
        this.host = host;
        addClassName("analysis");
    }

    void show(Deck deck, CardRegistry registry) {
        DeckAnalysis a = DeckAnalysis.of(deck, registry);
        removeAll();
        if (deck.crypt().isEmpty() && deck.library().isEmpty()) {
            add(new Span("Nothing to count yet."));
            return;
        }
        if (a.crypt().size() > 0) {
            crypt(a.crypt());
        }
        disciplines(a);
        playable(a);
        if (a.library().size() > 0) {
            library(a.library());
            roles(a);
        }
        openings(a);
    }

    // ---- the crypt ------------------------------------------------------------------------------------------------

    private void crypt(DeckAnalysis.Crypt c) {
        title("Crypt", null);
        line("Average capacity " + number(c.average()) + "; four of them cost " + (c.least() == c.most() ? c.least() : c.least() + " to " + c.most()) + ".");
        int least = c.capacities().keySet().stream().min(Integer::compare).orElse(1);
        int largest = c.capacities().keySet().stream().max(Integer::compare).orElse(1);
        int most = c.capacities().values().stream().max(Integer::compare).orElse(1);
        Div chart = new Div();
        chart.addClassName("analysis-capacities");
        for (int i = Math.min(least, 1); i <= Math.max(largest, 10); i++) {
            int n = c.capacities().getOrDefault(i, 0);
            Span count = new Span(n == 0 ? "" : String.valueOf(n));
            Div bar = new Div();
            bar.addClassName("analysis-column");
            bar.getStyle().set("height", 3.0 * n / most + "em");
            Span capacity = new Span(String.valueOf(i));
            capacity.addClassName("analysis-axis");
            Div column = new Div(count, bar, capacity);
            tip(column, n + " of capacity " + i + ". One of capacity " + i + " or less among the first four: " + percent(c.openingUpTo(i)));
            chart.add(column);
        }
        add(chart);
        List<String> upTo = new ArrayList<>();
        for (int i : c.capacities().keySet()) {
            double p = c.openingUpTo(i);
            upTo.add(i + ": " + percent(p));
            if (p > 0.995) {
                break;
            }
        }
        line("Among the first four, one of this capacity or less: " + String.join(", ", upTo) + ".");
        line(counted(c.clans()) + (c.groups().isEmpty() ? "" : " · group " + String.join(", ", c.groups())));
        line(counted(c.sects()) + (c.titles().isEmpty() ? " · no titles" : " · " + counted(c.titles()) + " (" + votes(c.votes()) + ")"));
    }

    private static String votes(int n) {
        return n == 1 ? "1 vote in all" : n + " votes in all";
    }

    private static String counted(Map<String, Integer> of) {
        return of.entrySet().stream().map(e -> e.getValue() + " " + e.getKey()).collect(Collectors.joining(", "));
    }

    // ---- what the library needs of it -----------------------------------------------------------------------------

    private void disciplines(DeckAnalysis a) {
        List<DeckAnalysis.DisciplineUse> used = a.disciplines().stream().filter(d -> d.cards() > 0).toList();
        int size = a.crypt().size();
        if (!used.isEmpty()) {
            title("Disciplines", "Library cards with a use for it, the vampires who have it (at the superior level), and the chance that one of the first four does");
            Div t = table("Discipline", "Cards", "Vampires", "First 4");
            int most = used.getFirst().cards();
            used.forEach(d -> {
                Div who = new Div(new Span(d.vampires() + " of " + size));
                if (d.superior() > 0) {
                    Span superior = new Span(d.superior() + " sup.");
                    superior.addClassName("analysis-less");
                    who.add(superior);
                }
                Span chance = new Span(percent(d.opening()));
                tip(chance, "At the superior level: " + percent(d.openingSuperior()));
                row(t, d.vampires() == 0 && size > 0, new Span(name(d.discipline())), bar(d.cards(), most), who, chance);
            });
            add(t);
        }
        String unused = a.disciplines().stream().filter(d -> d.cards() == 0).map(d -> name(d.discipline()) + " (" + d.vampires() + ")").collect(Collectors.joining(", "));
        if (!unused.isEmpty() && a.library().size() > 0) {
            line("No card uses " + unused + ".");
        }
        if (!a.asks().isEmpty()) {
            title("Also required", "Library cards that require a clan, title, sect or the like, and the vampires who are it as printed");
            Div t = table("Requires", "Cards", "Vampires", "First 4");
            int most = a.asks().getFirst().cards();
            a.asks().forEach(x -> row(t, x.vampires() == 0 && size > 0, new Span(x.what()), bar(x.cards(), most), new Div(new Span(x.vampires() + " of " + size)),
                    new Span(percent(x.opening()))));
            add(t);
        }
    }

    private static String name(Discipline d) {
        return d.names().getLast();
    }

    private void playable(DeckAnalysis a) {
        if (a.library().size() == 0 || a.crypt().size() == 0) {
            return;
        }
        title("Who can play it", "By Discipline, clan, title, sect and capacity, as printed. Whom a card can be put on is not checked.");
        boolean all = true;
        all &= !cards("Nobody", a.cards(Who.NOBODY), p -> "needs " + p.missing(), true);
        all &= !cards("Nobody as printed", a.cards(Who.HELPED), p -> "needs " + p.missing() + "; " + p.later() + " could " + by(p), false);
        all &= !cards("Few", a.cards(Who.FEW), p -> p.vampires() + " of " + a.crypt().size()
                + (p.later() == 0 ? "" : ", " + p.later() + " more " + by(p)), false);
        all &= !cards("Not judged", a.cards(Who.UNJUDGED), p -> "needs " + p.missing(), false);
        if (all) {
            line("More than a quarter of the crypt can play each card.");
        }
    }

    /** "with Anarch Convert, by becoming Anarch". */
    private static String by(Playable p) {
        List<String> cards = p.helpers().stream().filter(h -> !h.startsWith("becoming ")).toList();
        List<String> out = new ArrayList<>(p.helpers().stream().filter(h -> h.startsWith("becoming ")).map(h -> "by " + h).toList());
        if (!cards.isEmpty()) {
            out.add("with " + String.join(", ", cards.subList(0, Math.min(3, cards.size()))) + (cards.size() > 3 ? " and " + (cards.size() - 3) + " more" : ""));
        }
        return String.join(" or ", out);
    }

    /** @return whether there is any */
    private boolean cards(String title, List<Playable> of, java.util.function.Function<Playable, String> why, boolean wrong) {
        if (of.isEmpty()) {
            return false;
        }
        Div list = new Div(new Span(title));
        list.addClassNames("analysis-cards", wrong ? "analysis-wrong" : "analysis-hard");
        of.forEach(p -> {
            Span reason = new Span(why.apply(p));
            reason.addClassName("analysis-less");
            list.add(new Div(card(p.card(), p.copies()), reason));
        });
        add(list);
        return true;
    }

    private Span card(Ir.CardProgram p, int copies) {
        Span s = new Span(copies + "x " + CardPanel.name(p));
        s.addClassName("analysis-card");
        s.getElement().addEventListener("mouseenter", e -> host.point(p));
        s.getElement().addEventListener("click", e -> host.open(p));
        return s;
    }

    // ---- the library ----------------------------------------------------------------------------------------------

    private void library(DeckAnalysis.Library l) {
        title("Library", "The cards of each type, their share, and the chance to have one in the starting hand of " + DeckAnalysis.HAND);
        Div t = table("Type", "Cards", "Share", "In hand");
        int most = l.types().stream().mapToInt(DeckAnalysis.OfType::cards).max().orElse(1);
        l.types().forEach(x -> row(t, false, new Span(x.type()), bar(x.cards(), most), new Div(new Span(percent(x.share()))), new Span(percent(x.opening()))));
        add(t);
        List<String> costs = new ArrayList<>();
        cost(costs, l.pool(), "pool");
        cost(costs, l.blood(), "blood");
        cost(costs, l.conviction(), "conviction");
        line((costs.isEmpty() ? "No card has a cost." : String.join(" ", costs)) + (l.trifles() == 0 ? "" : l.trifles() == 1 ? " 1 master is a trifle."
                : " " + l.trifles() + " masters are trifles."));
    }

    private static void cost(List<String> out, DeckAnalysis.Cost c, String of) {
        if (c.cards() > 0) {
            out.add((c.cards() == 1 ? "1 card costs " : c.cards() + " cards cost ") + of + (c.total() > 0 ? ", " + c.total() + " in all" : "")
                    + (c.x() > 0 ? " (" + c.x() + " cost X)" : "") + ".");
        }
    }

    private void roles(DeckAnalysis a) {
        title("What the cards do", "Read from what the engine does with a card. A card can do several things. Open a line to see its cards");
        int most = a.roles().keySet().stream().mapToInt(a::count).max().orElse(1);
        for (CardRoles r : CardRoles.values()) {
            int n = a.count(r);
            Div head = new Div(new Span(r.text()), bar(n, most), new Span(percent(a.library().opening(n))));
            head.addClassName("analysis-role");
            if (n == 0) {
                head.addClassName("analysis-less");
                add(head);
                continue;
            }
            Div cards = new Div();
            cards.addClassName("analysis-role-cards");
            a.roles().get(r).forEach((p, copies) -> cards.add(new Div(card(p, copies))));
            NativeDetails d = new NativeDetails(head, cards);
            d.setOpen(unfolded.contains(r));
            d.addToggleListener(e -> {
                if (e.isOpened()) {
                    unfolded.add(r);
                } else {
                    unfolded.remove(r);
                }
            });
            add(d);
        }
    }

    /** The chance to begin with a card, by how many copies there are. */
    private void openings(DeckAnalysis a) {
        title("To begin with a card", "The chance to have at least one copy among the first four of the crypt, or in the starting hand of " + DeckAnalysis.HAND);
        Div t = table("Copies", "First 4", "In hand");
        t.addClassName("analysis-three");
        Set<Integer> copies = new TreeSet<>(a.crypt().cards().values());
        a.cards().forEach(p -> copies.add(p.copies()));
        for (int n : copies) {
            boolean crypt = a.crypt().cards().containsValue(n);
            boolean library = a.cards().stream().anyMatch(p -> p.copies() == n);
            row(t, false, new Span(String.valueOf(n)), new Span(crypt ? percent(a.crypt().openingWith(n)) : ""),
                    new Span(library ? percent(a.library().opening(n)) : ""));
        }
        add(t);
    }

    // ---- the parts ------------------------------------------------------------------------------------------------

    private void title(String text, String about) {
        H4 h = new H4(text);
        if (about != null) {
            tip(h, about);
        }
        add(h);
    }

    private void line(String text) {
        Div d = new Div(text);
        d.addClassName("analysis-line");
        add(d);
    }

    private static Div table(String... heads) {
        Div t = new Div();
        t.addClassName("analysis-table");
        for (String h : heads) {
            Span s = new Span(h);
            s.addClassName("analysis-head");
            t.add(s);
        }
        return t;
    }

    /** @param weak nobody has it: shown fainter. Whether that matters is said card by card, for a card can have other ways. */
    private static void row(Div table, boolean weak, Component... cells) {
        for (Component c : cells) {
            if (weak) {
                c.getElement().getClassList().add("analysis-less");
            }
            table.add(c);
        }
    }

    /** A number with a bar of its length beside it. */
    private static Div bar(int n, int most) {
        Div fill = new Div();
        fill.getStyle().set("width", 100.0 * n / Math.max(1, most) + "%");
        Div track = new Div(fill);
        track.addClassName("analysis-track");
        Div d = new Div(new Span(String.valueOf(n)), track);
        d.addClassName("analysis-bar");
        return d;
    }

    private static void tip(Component c, String text) {
        c.getElement().setAttribute("title", text);
    }

    private static String number(double x) {
        return java.math.BigDecimal.valueOf(Math.round(x * 100), 2).stripTrailingZeros().toPlainString();
    }

    /** Whole percent; what is not certain is never written as 0% or 100%. */
    static String percent(double p) {
        long n = Math.round(100 * p);
        return n == 0 && p > 0 ? "<1%" : n == 100 && p < 1 - 1e-12 ? ">99%" : String.format(Locale.ROOT, "%d%%", n);
    }
}
