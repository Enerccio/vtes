package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One card: its image, what its frame says, its text, and its rulings. */
class CardPanel extends Div {

    private Map<Integer, String> pictures = Map.of();

    CardPanel() {
        addClassName("card-panel");
        show((Ir.CardProgram) null);
    }

    /** @param of the addresses of pictures that are not at the usual one, by the cards' numbers */
    void pictures(Map<Integer, String> of) {
        pictures = of;
    }

    void show(Ir.CardProgram p) {
        removeAll();
        if (p == null) {
            add(new Span("Point at a card to see it."));
            return;
        }
        H3 name = new H3(name(p));
        Div facts = new Div(facts(p));
        facts.addClassName("card-facts");
        Div picture = new Div(image(p, pictures));
        picture.addClassName("card-picture");
        add(picture, name, facts);
        if (DeckRules.banned(p.id())) {
            Div banned = new Div("Banned in tournaments");
            banned.addClassName("deck-problem");
            add(banned);
        }
        if (CardRegistry.custom(p.id())) {
            Div custom = new Div("Custom card " + p.id() + ": it counts here, not in tournaments");
            custom.addClassName("deck-owned");
            add(custom);
        }
        Div text = new Div(p.says());
        text.addClassName("card-text");
        add(text);
        printed(p.id());
        List<Ir.RulingNote> rulings = p.rulings().stream().filter(r -> r.note() != null && !r.note().isBlank()).toList();
        if (!rulings.isEmpty()) {
            Div all = new Div(new Span("Rulings"));
            all.addClassName("card-rulings");
            rulings.forEach(r -> all.add(new Div(r.note() + " [" + r.reference() + "]")));
            add(all);
        }
    }

    /** What the page says of a card that is no typing error but can't be played. */
    static final String NO_SCRIPT = "no script yet: it can't be played";

    /** A card without a script: its image, and why it can't be played. */
    void show(CardSets.Official o) {
        removeAll();
        Div picture = new Div(image(o.id(), o.name()));
        picture.addClassName("card-picture");
        Div facts = new Div(o.type() + (o.group().isEmpty() ? "" : " · group " + o.group()));
        facts.addClassName("card-facts");
        add(picture, new H3(o.name()), facts);
        if (DeckRules.banned(o.id())) {
            Div banned = new Div("Banned in tournaments");
            banned.addClassName("deck-problem");
            add(banned);
        }
        add(new Div("This app has no script for the card yet. It counts in decks and in your collection, but a deck with it can't be played here."));
        printed(o.id());
    }

    /** The sets of an official card, with its rarity in each. */
    private void printed(int id) {
        String sets = CardSets.printed(id);
        if (!sets.isEmpty()) {
            Div printed = new Div(sets);
            printed.addClassName("card-printed");
            add(printed);
        }
    }

    /** The mark of a custom card in a list. */
    static Span custom() {
        Span s = new Span("custom");
        s.addClassName("card-custom");
        return s;
    }

    static Image image(Ir.CardProgram p) {
        return image(p.id(), name(p));
    }

    static Image image(Ir.CardProgram p, Map<Integer, String> pictures) {
        Image image = image(p);
        if (pictures.containsKey(p.id())) {
            image.setSrc(pictures.get(p.id()));
        }
        return image;
    }

    static Image image(int id, String name) {
        Image image = new Image("card-image/" + id + ".jpg", name);
        image.addClassName("card-image");
        return image;
    }

    static String name(Ir.CardProgram p) {
        return p.name() + (p.traits().advanced() ? " (ADV)" : "");
    }

    private static String facts(Ir.CardProgram p) {
        Ir.Traits t = p.traits();
        List<String> out = new ArrayList<>();
        if (t.crypt()) {
            out.add((t.capacity() != null ? "Capacity " + t.capacity() : "Life " + t.life()));
            out.add(DeckList.disciplines(p));
            out.add(t.title());
            out.add(DeckList.clan(p));
            out.add(t.group() == null ? null : "group " + t.group());
        } else {
            out.add(DeckList.type(p));
            out.add(DeckList.clan(p));
            out.add(t.disciplines().stream().map(o -> String.join(" + ", o.stream().map(d -> d.discipline().toString().charAt(0)
                    + d.discipline().toString().substring(1).toLowerCase(java.util.Locale.ROOT)).toList())).distinct().reduce((a, b) -> a + " / " + b).orElse(null));
            out.add(t.poolCost() == null ? null : t.poolCost() + " pool");
            out.add(t.bloodCost() == null ? null : t.bloodCost() + " blood");
            out.add(t.convictionCost() == null ? null : t.convictionCost() + " conviction");
        }
        return String.join(" · ", out.stream().filter(s -> s != null && !s.isBlank()).toList());
    }
}
