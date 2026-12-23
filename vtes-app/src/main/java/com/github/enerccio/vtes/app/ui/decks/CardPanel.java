package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;

import java.util.ArrayList;
import java.util.List;

/** One card: its image, what its frame says, its text, and its rulings. */
class CardPanel extends Div {

    CardPanel() {
        addClassName("card-panel");
        show(null);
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
        Div picture = new Div(image(p));
        picture.addClassName("card-picture");
        add(picture, name, facts);
        if (DeckRules.banned(p.id())) {
            Div banned = new Div("Banned in tournaments");
            banned.addClassName("deck-problem");
            add(banned);
        }
        Div text = new Div(p.traits().text());
        text.addClassName("card-text");
        add(text);
        List<Ir.RulingNote> rulings = p.rulings().stream().filter(r -> r.note() != null && !r.note().isBlank()).toList();
        if (!rulings.isEmpty()) {
            Div all = new Div(new Span("Rulings"));
            all.addClassName("card-rulings");
            rulings.forEach(r -> all.add(new Div(r.note() + " [" + r.reference() + "]")));
            add(all);
        }
    }

    static Image image(Ir.CardProgram p) {
        Image image = new Image("card-image/" + p.id() + ".jpg", name(p));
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
