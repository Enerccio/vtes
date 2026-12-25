package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.bots.ProductCheck;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.github.enerccio.vtes.engine.draft.Product;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.NativeTable;
import com.vaadin.flow.component.html.NativeTableRow;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.textfield.IntegerField;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Whether a product is enough for a table, and which of its cards go together, before anybody opens it. */
class ProductChecks extends Div {

    private final IntegerField seats = number("Players", 5, 2, 20);
    private final IntegerField each = number("Boosters each", 6, 1, 30);
    private final Checkbox draft = new Checkbox("Draft effects are used", true);
    private final Div result = new Div();
    private ProductPlan plan;
    private CardStock stock;

    ProductChecks() {
        addClassName("product-checks");
        Tooltip.forComponent(draft).setText("The additional text for limited play that some cards have. It counts as a use of the card");
        Div top = new Div(seats, each, draft);
        top.addClassName("set-about");
        seats.addValueChangeListener(e -> check());
        each.addValueChangeListener(e -> check());
        draft.addValueChangeListener(e -> check());
        add(top, result);
    }

    private static IntegerField number(String label, int value, int least, int most) {
        IntegerField f = new IntegerField(label);
        f.setMin(least);
        f.setMax(most);
        f.setValue(value);
        f.setStepButtonsVisible(true);
        return f;
    }

    void show(ProductPlan plan, CardStock stock, String name) {
        if (plan.equals(this.plan) && stock == this.stock) {
            return;
        }
        this.plan = plan;
        this.stock = stock;
        check();
    }

    private void check() {
        result.removeAll();
        if (plan == null || seats.isEmpty() || seats.isInvalid() || each.isEmpty() || each.isInvalid()) {
            return;
        }
        List<String> problems = plan.problems(stock);
        if (!problems.isEmpty()) {
            problems.forEach(p -> result.add(problem(p)));
            return;
        }
        Product product = plan.product("", stock);
        ProductCheck c = ProductCheck.of(product, stock.registry(), seats.getValue(), each.getValue(), draft.getValue());
        c.warnings().forEach(w -> result.add(problem(w)));
        if (c.warnings().isEmpty()) {
            Div good = new Div("There are cards enough for " + c.seats() + " players with " + c.each() + (c.each() == 1 ? " booster" : " boosters") + " each.");
            good.addClassName("deck-legal");
            result.add(good);
        }
        LimitedRules r = c.rules();
        result.add(new Div("The table opens " + c.needed() + " boosters" + (c.most() == Integer.MAX_VALUE ? "." : "; there are cards for " + c.most() + ".")),
                new Div("A player ends with about " + round(c.crypt()) + " crypt and " + round(c.library()) + " library cards, and sees about " + Math.round(c.seen())
                        + " crypt cards on the way."),
                new Div("A deck needs at least " + r.crypt() + " crypt and " + r.library() + " library cards, at most " + LimitedRules.MOST_LIBRARY + ". "
                        + (r.recursions() == 0 ? "" : "Each player may shuffle the ash heap back into the library " + (r.recursions() == 1 ? "once" : r.recursions() + " times") + ". ")
                        + "(VEKN tournament rules 7.2: the cards count as " + r.boosters() + (r.boosters() == 1 ? " booster" : " boosters") + " of 11.)"));
        Div tables = new Div(uses("Clans", c.clans()), uses("Disciplines", c.disciplines()));
        tables.addClassName("check-tables");
        result.add(new H3("Who can use what"), new Div("Copies at the whole table, on average: crypt cards with the clan or the Discipline, library cards that it is used for, and how many different library cards those are."), tables);
        if (c.nobody().isEmpty()) {
            result.add(new Div("Every library card has somebody in the crypt who can use it."));
        } else {
            Div list = new Div();
            c.nobody().forEach(n -> list.add(new Div(new Span(CardPanel.name(n.card())), facts("needs " + n.missing() + (n.helpers().isEmpty() ? "" : "; " + helpers(n.helpers()) + " may give it")))));
            Details d = new Details((c.nobody().size() == 1 ? "1 library card that nobody" : c.nobody().size() + " library cards that nobody") + " in the crypt can use as printed", list);
            d.setOpened(c.nobody().size() <= 12);
            d.setWidthFull();
            result.add(d);
        }
    }

    private static String helpers(List<String> all) {
        return String.join(", ", all.subList(0, Math.min(3, all.size()))) + (all.size() > 3 ? " or " + (all.size() - 3) + " more" : "");
    }

    private static String round(double n) {
        return n < 10 ? String.format(Locale.ROOT, "%.1f", n) : String.valueOf(Math.round(n));
    }

    private static Div problem(String text) {
        Div d = new Div(text);
        d.addClassName("deck-problem");
        return d;
    }

    private static Span facts(String text) {
        Span s = new Span(text);
        s.addClassName("deck-facts");
        return s;
    }

    /** How many copies are to be expected at the table. */
    private static Div uses(String title, List<ProductCheck.Use> all) {
        NativeTable t = new NativeTable();
        NativeTableRow head = t.getHead().addRow();
        Stream.of(title, "Crypt", "Library", "Different").forEach(h -> head.addHeaderCell().setText(h));
        for (ProductCheck.Use u : all) {
            NativeTableRow row = t.getBody().addRow();
            row.addDataCell().setText(u.name());
            row.addDataCell().setText(round(u.crypt()));
            row.addDataCell().setText(round(u.library()));
            row.addDataCell().setText(String.valueOf(u.different()));
            if (u.crypt() == 0 || u.library() == 0) {
                row.addClassName("check-lacking");
                row.getElement().setAttribute("title", u.crypt() == 0 ? "Nobody in the crypt has it" : "No library card is for it");
            }
        }
        Div d = new Div(t);
        d.addClassName("check-table");
        return d;
    }
}
