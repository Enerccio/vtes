package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.Product;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Boosters opened to look at, by a number that opens the same ones again. */
class BoosterPanel extends Div {

    private static final int MOST = 12;

    private final TextField seed = new TextField("Seed");
    private final IntegerField count = new IntegerField("Boosters");
    private final Div opened = new Div();
    private ProductPlan plan;
    private CardStock stock;
    private String name = "";

    BoosterPanel() {
        addClassName("booster-panel");
        seed.setValue(random());
        seed.setAllowedCharPattern("[0-9]");
        seed.setMaxLength(18);
        seed.setTooltipText("The same number opens the same boosters, as long as nothing is changed");
        seed.addValueChangeListener(e -> open());
        count.setValue(1);
        count.setMin(1);
        count.setMax(MOST);
        count.setStepButtonsVisible(true);
        count.addValueChangeListener(e -> open());
        Button others = new Button("Open others", VaadinIcon.RANDOM.create(), e -> seed.setValue(random()));
        others.addThemeVariants(ButtonVariant.PRIMARY);
        Div top = new Div(count, seed, others);
        top.addClassName("set-about");
        add(top, opened);
    }

    private static String random() {
        return String.valueOf(ThreadLocalRandom.current().nextInt(1, 1_000_000));
    }

    void show(ProductPlan plan, CardStock stock, String name) {
        if (plan.equals(this.plan) && stock == this.stock) {
            return;
        }
        this.plan = plan;
        this.stock = stock;
        this.name = name;
        open();
    }

    private void open() {
        opened.removeAll();
        if (plan == null || seed.isEmpty() || count.isEmpty() || count.isInvalid()) {
            return;
        }
        try {
            Product p = plan.product(name, stock);
            List<List<Integer>> all = p.open(count.getValue(), Long.parseLong(seed.getValue()));
            for (int i = 0; i < all.size(); i++) {
                List<Integer> b = all.get(i).stream().sorted(Comparator.comparing((Integer c) -> !stock.registry().get(c).traits().crypt()).thenComparing(this::key)).toList();
                long crypt = b.stream().filter(c -> stock.registry().get(c).traits().crypt()).count();
                Div tiles = new Div();
                tiles.addClassNames("card-tiles", "booster-tiles");
                b.forEach(c -> tiles.add(tile(c)));
                Span facts = new Span(crypt + " crypt, " + (b.size() - crypt) + " library");
                facts.addClassName("deck-facts");
                opened.add(new H3(new Span("Booster " + (i + 1)), facts), tiles);
            }
        } catch (IllegalArgumentException e) {
            Div d = new Div(e.getMessage());
            d.addClassName("deck-problem");
            opened.add(d);
        }
    }

    private String key(int card) {
        return CardNames.key(stock.registry().get(card).name());
    }

    private Div tile(int id) {
        var p = stock.registry().get(id);
        Image image = CardPanel.image(p);
        image.getElement().setAttribute("loading", "lazy");
        image.getElement().executeJs("this.addEventListener('error', () => { this.style.visibility = 'hidden'; })");
        Div frame = new Div(image);
        frame.addClassName("tile-picture");
        Span name = new Span(CardPanel.name(p));
        name.addClassName("tile-name");
        var rarity = plan.rarity(id, stock);
        Div d = new Div(frame, name);
        if (plan.kind() == ProductPlan.Kind.BOOSTERS && rarity != null) {
            Span facts = new Span(rarity.word());
            facts.addClassName("deck-facts");
            d.add(facts);
        }
        d.addClassName("card-tile");
        d.addClickListener(e -> {
            CardPanel card = new CardPanel();
            card.show(p);
            Dialog look = new Dialog();
            look.setHeaderTitle(CardPanel.name(p));
            look.setWidth("min(26em, 95vw)");
            look.add(card);
            look.getFooter().add(new Button("Close", x -> look.close()));
            look.open();
        });
        return d;
    }
}
