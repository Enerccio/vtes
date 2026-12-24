package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomSet;
import com.github.enerccio.vtes.app.cards.CustomSetService;
import com.github.enerccio.vtes.engine.Rarity;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.Objects;

/** Which set a card is in, and how rare it is there. */
@Configurable(preConstruction = true)
class PlacePanel extends Div {

    @Autowired
    private CustomSetService sets;

    private final ComboBox<CustomSet> set = new ComboBox<>("Set");
    private final Select<Rarity> rarity = new Select<>();
    private final Anchor open = new Anchor("", "Open the set");
    private String uuid;
    private boolean filling;

    /** @param changed told when the card has another place */
    PlacePanel(Runnable changed) {
        addClassNames("trait-fields", "card-place");
        set.setItemLabelGenerator(CustomSet::getName);
        set.setPlaceholder("in none");
        set.setClearButtonVisible(true);
        rarity.setLabel("Rarity");
        rarity.setItems(Rarity.values());
        rarity.setEmptySelectionAllowed(true);
        rarity.setEmptySelectionCaption("none");
        rarity.setItemLabelGenerator(r -> r == null ? "none" : r.word());
        set.addValueChangeListener(e -> {
            if (!filling) {
                CardEditView.run("put into the set", () -> {
                    if (e.getValue() == null) {
                        sets.takeOut(List.of(uuid));
                        rarity(null);
                    } else {
                        sets.add(e.getValue().getUuid(), List.of(uuid));
                    }
                    link();
                    changed.run();
                });
            }
        });
        rarity.addValueChangeListener(e -> {
            if (!filling) {
                CardEditView.run("changed", () -> sets.rarity(List.of(uuid), e.getValue()));
            }
        });
        add(set, rarity, open);
    }

    void show(Own o) {
        CardEditView.run("read", () -> {
            uuid = o.card().getUuid();
            List<CustomSet> all = sets.own().stream().map(CustomSetService.Counted::set).toList();
            filling = true;
            set.setItems(all);
            set.setValue(o.place() == null ? null : all.stream().filter(s -> Objects.equals(s.getUuid(), o.place().set())).findFirst().orElse(null));
            filling = false;
            rarity(o.card().getRarity());
            link();
        });
    }

    private void rarity(Rarity r) {
        filling = true;
        rarity.setValue(r);
        filling = false;
    }

    private void link() {
        open.setVisible(set.getValue() != null);
        rarity.setEnabled(set.getValue() != null);
        if (set.getValue() != null) {
            open.setHref("card-sets/" + set.getValue().getUuid());
        }
    }
}
