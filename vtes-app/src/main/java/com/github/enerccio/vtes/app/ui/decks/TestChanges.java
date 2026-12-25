package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.producttests.ProductTests;
import com.github.enerccio.vtes.app.producttests.ProductTests.Shown;
import com.github.enerccio.vtes.app.producttests.TestSheet;
import com.github.enerccio.vtes.bots.draft.ProductReport;
import com.github.enerccio.vtes.bots.draft.ProductReport.CardChange;
import com.github.enerccio.vtes.bots.draft.ProductReport.Change;
import com.github.enerccio.vtes.bots.draft.ProductReport.Comparison;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** A test beside another one of the user's: another version of the product, or another product altogether. */
@Configurable(preConstruction = true)
class TestChanges extends Div {

    private static final int SHOWN = 30;

    @Autowired
    private ProductTests tests;

    private final Select<Shown> other = new Select<>();
    private final Div result = new Div();
    private Shown shown;
    private CardRegistry registry;

    TestChanges() {
        addClassName("test-changes");
        other.setLabel("Against the test");
        other.setWidth("min(34em, 100%)");
        other.setItemLabelGenerator(s -> s.stored().getName() + ", " + TestsPanel.date(s.stored()) + ", " + TestsPanel.state(s));
        other.addValueChangeListener(e -> compare());
        add(other, result);
    }

    void show(Shown shown, CardRegistry registry) {
        String before = other.getValue() == null ? null : other.getValue().stored().getUuid();
        boolean same = this.shown != null && this.shown.stored().getUuid().equals(shown.stored().getUuid()) && this.shown.done() == shown.done();
        this.shown = shown;
        this.registry = registry;
        if (same && before != null) {
            return;
        }
        ProductsView.run("read", () -> {
            List<Shown> all = tests.of(null).stream().filter(s -> s.report() != null && !s.stored().getUuid().equals(shown.stored().getUuid()))
                    .sorted(Comparator.comparing(s -> !s.stored().getProduct().equals(shown.stored().getProduct()))).toList();
            other.setItems(all);
            other.setVisible(!all.isEmpty());
            result.removeAll();
            if (all.isEmpty()) {
                result.add(new Div("There is no other test yet. Change the product, test it again with the same settings, and see here what became of it."));
            } else {
                other.setValue(all.stream().filter(s -> s.stored().getUuid().equals(before)).findFirst().orElse(all.getFirst()));
            }
        });
    }

    private void compare() {
        Shown o = other.getValue();
        if (o == null || shown.report() == null) {
            return;
        }
        result.removeAll();
        // the older one is what was before
        boolean older = o.stored().getId() < shown.stored().getId();
        Shown a = older ? o : shown;
        Shown b = older ? shown : o;
        TestSheet x = a.stored().sheet();
        TestSheet y = b.stored().sheet();
        Comparison c = ProductReport.compare(a.report(), b.report(), x.setup().equals(y.setup()));
        result.add(note((older ? "This test against the older one" : "The newer test against this one") + ". " + (c.paired() ? "Both opened their boosters from the same numbers, so they are compared draft by draft."
                : "They had other settings or numbers of drafts, so chance plays a larger part than with the same ones.")));
        different(x, y);
        Div t = new Div();
        t.addClassNames("test-table", "test-compare");
        List.of("", "Before", "After", "Change").forEach(h -> t.add(head(h)));
        row(t, "Decks short of cards they can play", c.few(), true);
        row(t, "Cards of a deck nobody in it can play", c.unusable(), false);
        row(t, "Rounds in a game", c.rounds(), false);
        row(t, "Ousted in a game", c.ousts(), false);
        row(t, "Games ended by the time limit", c.time(), true);
        result.add(new H3("The product"), t);
        cards(c);
    }

    private static Span head(String text) {
        Span s = new Span(text);
        s.addClassName("test-head");
        return s;
    }

    private static Div note(String text) {
        Div d = new Div(text);
        d.addClassName("test-note");
        return d;
    }

    private static String number(double x, boolean percent) {
        return percent ? ProductTestView.percent(x) : String.format(Locale.ROOT, "%.1f", x);
    }

    private static void row(Div t, String what, Change c, boolean percent) {
        String by = percent ? String.format(Locale.ROOT, "%+.0f \u00b1 %.0f points", 100 * c.change(), 100 * c.margin()) : String.format(Locale.ROOT, "%+.1f \u00b1 %.1f", c.change(), c.margin());
        Span change = new Span(c.change() == 0 && c.margin() == 0 ? "none" : by.replace('-', '\u2212') + (c.clear() ? "" : ", may be luck"));
        if (c.clear()) {
            change.addClassName("trial-verdict");
        }
        t.add(new Span(what), new Span(number(c.before(), percent)), new Span(number(c.after(), percent)), change);
    }

    /** Which cards the two products don't share. */
    private void different(TestSheet x, TestSheet y) {
        Map<Integer, Double> a = x.product().expected(1);
        Map<Integer, Double> b = y.product().expected(1);
        names("Only before", a, b);
        names("Only after", b, a);
    }

    private void names(String what, Map<Integer, Double> of, Map<Integer, Double> others) {
        List<Integer> only = new TreeMap<>(of).keySet().stream().filter(c -> !others.containsKey(c)).toList();
        if (!only.isEmpty()) {
            Div d = new Div(new Span(what + " (" + only.size() + "): "));
            d.addClassName("test-names");
            only.stream().limit(SHOWN).forEach(c -> d.add(ProductTestView.card(c, registry)));
            if (only.size() > SHOWN) {
                d.add(new Span("\u2026"));
            }
            result.add(d);
        }
    }

    private void cards(Comparison c) {
        List<CardChange> known = c.cards().stream().filter(x -> x.score() != null).toList();
        List<CardChange> clear = known.stream().filter(x -> x.score().clear()).sorted(Comparator.comparingDouble(x -> -Math.abs(x.score().change()))).toList();
        List<CardChange> picked = c.cards().stream().filter(x -> x.before() != null && x.after() != null && x.before().opened() >= ProductReport.LEAST && x.after().opened() >= ProductReport.LEAST)
                .sorted(Comparator.comparingDouble(x -> -Math.abs(decked(x.after()) - decked(x.before())))).limit(10).toList();
        result.add(new H3("Cards whose score changed"));
        if (clear.isEmpty()) {
            result.add(new Div(known.isEmpty() ? "No card was in decks often enough in both." : "None clearly: of the " + known.size() + " cards with games enough in both, all changed no more than luck makes them."));
        } else {
            Div t = new Div();
            t.addClassNames("test-table", "test-compare");
            List.of("Card", "Before", "After", "Change").forEach(h -> t.add(head(h)));
            clear.forEach(x -> t.add(ProductTestView.card(x.card(), registry), new Span(ProductTestView.signed(x.score().before())), new Span(ProductTestView.signed(x.score().after())),
                    new Span(ProductTestView.signed(x.score().change()) + String.format(Locale.ROOT, " \u00b1 %.2f", x.score().margin()))));
            result.add(t);
        }
        if (!picked.isEmpty()) {
            Div t = new Div();
            t.addClassNames("test-table", "test-compare");
            List.of("Card", "Before", "After", "Change").forEach(h -> t.add(head(h)));
            picked.forEach(x -> t.add((Component) ProductTestView.card(x.card(), registry), new Span(ProductTestView.percent(decked(x.before()))), new Span(ProductTestView.percent(decked(x.after()))),
                    new Span(String.format(Locale.ROOT, "%+.0f points", 100 * (decked(x.after()) - decked(x.before()))).replace('-', '\u2212'))));
            result.add(new H3("Cards that got into decks more often, or less"), t);
        }
    }

    private static double decked(ProductReport.CardLine c) {
        return (double) c.decked() / c.opened();
    }
}
