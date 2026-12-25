package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts.Taken;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The cards a player has taken, sorted as they like. */
class DraftPool extends Div {

    private enum By {
        TYPE("Crypt and types"), CLAN("Clans"), DISCIPLINE("Disciplines"), COST("Capacity and cost"), BOOSTER("Boosters");

        private final String label;

        By(String label) {
            this.label = label;
        }
    }

    private final CardFinder.Host host;
    private final Select<By> by = new Select<>();
    private final Div rows = new Div();
    private List<Taken> picks = List.of();
    private CardRegistry registry;

    /** @param host told of the card that is pointed at or clicked */
    DraftPool(CardFinder.Host host) {
        this.host = host;
        addClassName("draft-pool");
        by.setItems(By.values());
        by.setItemLabelGenerator(b -> b.label);
        by.setValue(By.TYPE);
        by.setAriaLabel("Your cards by");
        by.setWidthFull();
        by.addValueChangeListener(e -> fill());
        add(by, rows);
    }

    void show(List<Taken> picks, CardRegistry registry) {
        this.picks = picks;
        this.registry = registry;
        fill();
    }

    /** The headings a card stands under; they are sorted, and the part before the bar is not shown. */
    private List<String> under(Taken t) {
        Ir.CardProgram p = registry.get(t.card());
        Ir.Traits x = p.traits();
        return switch (by.getValue()) {
            case TYPE -> List.of(x.crypt() ? " |Crypt" : DeckList.type(p) + "|" + DeckList.type(p));
            case CLAN -> x.clans().isEmpty() ? List.of("~|Any clan") : x.clans().stream().map(c -> c + "|" + c).toList();
            case DISCIPLINE -> {
                List<String> of = x.disciplines().stream().flatMap(List::stream).map(d -> d.discipline().names().getLast()).distinct().map(d -> d + "|" + d).toList();
                yield of.isEmpty() ? List.of("~|No Discipline") : of;
            }
            case COST -> {
                if (x.crypt()) {
                    int n = x.capacity() != null ? x.capacity() : x.life() == null ? 0 : x.life();
                    yield List.of("a%02d|Crypt: %d".formatted(n, n));
                }
                yield List.of(x.poolCost() != null ? "b" + x.poolCost() + "|" + x.poolCost() + " pool" : x.bloodCost() != null ? "c" + x.bloodCost() + "|" + x.bloodCost() + " blood"
                        : x.convictionCost() != null ? "d|" + x.convictionCost() + " conviction" : "e|Free");
            }
            case BOOSTER -> List.of("%03d|Booster %d".formatted(t.booster(), t.booster()));
        };
    }

    private void fill() {
        rows.removeAll();
        if (picks.isEmpty()) {
            Span none = new Span("What you take is listed here.");
            none.addClassName("deck-facts");
            rows.add(none);
            return;
        }
        Map<String, List<Taken>> groups = new TreeMap<>();
        for (Taken t : picks) {
            under(t).forEach(g -> groups.computeIfAbsent(g, k -> new ArrayList<>()).add(t));
        }
        groups.forEach((title, cards) -> {
            H3 h = new H3(title.substring(title.indexOf('|') + 1) + " (" + cards.size() + ")");
            h.addClassName("deck-section");
            rows.add(h);
            if (by.getValue() == By.BOOSTER) { // in their order
                cards.forEach(t -> rows.add(row(registry.get(t.card()), 1)));
                return;
            }
            Map<Integer, Integer> copies = new java.util.LinkedHashMap<>();
            cards.stream().sorted(Comparator.comparing((Taken t) -> !registry.get(t.card()).traits().crypt()).thenComparing(t -> CardNames.key(registry.get(t.card()).name())))
                    .forEach(t -> copies.merge(t.card(), 1, Integer::sum));
            copies.forEach((c, n) -> rows.add(row(registry.get(c), n)));
        });
    }

    private Div row(Ir.CardProgram p, int n) {
        Span facts = new Span(DraftPool.facts(p));
        facts.addClassName("deck-facts");
        Div row = new Div(new Span((n > 1 ? n + "x " : "") + CardPanel.name(p)), facts);
        row.addClassNames("deck-row", "draft-row");
        row.getElement().addEventListener("mouseenter", e -> host.point(p));
        row.addClickListener(e -> host.open(p));
        return row;
    }

    /** What matters of a card while it is chosen. */
    static String facts(Ir.CardProgram p) {
        Ir.Traits t = p.traits();
        if (t.crypt()) {
            return (t.capacity() != null ? t.capacity() : t.life()) + " " + DeckList.disciplines(p) + " " + DeckList.clan(p);
        }
        String of = DeckList.disciplines(p);
        return DeckList.type(p) + (of.isBlank() ? t.clans().isEmpty() ? "" : " \u00b7 " + DeckList.clan(p) : " \u00b7 " + of);
    }
}
