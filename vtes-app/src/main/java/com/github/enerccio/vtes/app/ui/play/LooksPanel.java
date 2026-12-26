package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.vtes.app.play.LiveGame.Frame;
import com.github.enerccio.vtes.app.play.LiveGame.Look;
import com.github.enerccio.vtes.app.play.LiveGame.Shown;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The hidden cards a person was shown in a game, for them only: a hand or a library they looked at opens over the table and can be closed; the button brings all of them back, with what they may look at now.
 */
class LooksPanel extends Button {

    private final Dialog dialog = new Dialog();
    private final Div cards = new Div();
    private Map<Integer, String> pictures = Map.of();
    private List<Look> looks = List.of();
    private List<Look> sights = List.of();
    /** Whether the first frame was there: what was shown before is not shown again by itself. */
    private boolean begun;

    LooksPanel() {
        super("Cards you saw", VaadinIcon.EYE.create());
        setTooltipText("The hidden cards you were shown in this game; nobody else sees them here");
        setVisible(false);
        addClickListener(e -> open(looks, true));
        cards.addClassName("play-looks");
        dialog.add(cards);
        dialog.setHeaderTitle("For your eyes only");
        dialog.setDraggable(true);
        dialog.setResizable(true);
        dialog.setModality(com.vaadin.flow.component.ModalityMode.MODELESS);
        dialog.addClassName("play-looks-dialog");
        Button close = new Button("Close", e -> dialog.close());
        close.addThemeVariants(ButtonVariant.PRIMARY);
        dialog.getFooter().add(close);
    }

    void pictures(Map<Integer, String> addresses) {
        pictures = addresses;
    }

    /** Another game. */
    void clear() {
        begun = false;
        looks = sights = List.of();
        dialog.close();
        setVisible(false);
    }

    void show(Frame f) {
        List<Look> before = looks;
        looks = f.looks();
        sights = f.sights();
        setVisible(!looks.isEmpty() || !sights.isEmpty());
        if (begun && !looks.equals(before)) {
            int same = 0;
            while (same < before.size() && same < looks.size() && before.get(same).equals(looks.get(same))) {
                same++;
            }
            if (same < looks.size()) {
                open(looks.subList(same, looks.size()), false);
            }
        }
        begun = true;
    }

    private void open(List<Look> of, boolean all) {
        cards.removeAll();
        if (all) {
            sights.forEach(l -> add(l, "Now: " + l.where()));
        }
        of.reversed().forEach(l -> add(l, "Turn " + l.turn() + ": " + l.where()));
        dialog.open();
    }

    private void add(Look l, String title) {
        Div row = new Div();
        row.addClassName("play-looks-cards");
        for (Shown c : l.cards()) {
            Image i = new Image(pictures.getOrDefault(c.card(), "card-image/" + c.card() + ".jpg"), c.name());
            i.setTitle(c.name());
            Div card = new Div(i, new Span(c.name()));
            row.add(card);
        }
        Span head = new Span(title);
        head.addClassName("play-looks-title");
        cards.add(new Div(head, row));
    }

    /** What it shows, for tests: the names of the cards. */
    List<String> shown() {
        return dialog.isOpened() ? cards.getChildren().flatMap(d -> d.getChildren()).filter(d -> d instanceof Div).flatMap(d -> d.getChildren()).flatMap(d -> d.getChildren())
                .filter(Span.class::isInstance).map(s -> ((Span) s).getText()).toList() : new ArrayList<>();
    }
}
