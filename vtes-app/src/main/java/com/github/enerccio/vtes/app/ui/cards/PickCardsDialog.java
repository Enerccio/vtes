package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Chooses many of the user's cards at once for a set. */
class PickCardsDialog extends Dialog {

    /** @param chosen told the cards in the order they have in the list */
    PickCardsDialog(String set, List<Own> cards, Consumer<List<String>> chosen) {
        setHeaderTitle("Put cards into " + set);
        setWidth("min(52em, 95vw)");
        setHeight("85vh");
        Grid<Own> grid = new Grid<>();
        grid.setItems(cards);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        grid.addColumn(o -> o.card().getName()).setHeader("Card").setFlexGrow(3).setSortable(true).setKey("name");
        grid.addColumn(o -> o.card().isCrypt() ? "crypt" : "library").setHeader("Kind").setSortable(true);
        grid.addColumn(o -> o.place() == null ? "" : o.place().name()).setHeader("Is in").setFlexGrow(2).setSortable(true);
        grid.addColumn(CardEditView::state).setHeader("State").setFlexGrow(2);
        grid.setSizeFull();
        TextField search = new TextField();
        search.setPlaceholder("Name or set");
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setClearButtonVisible(true);
        search.setWidthFull();
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> {
            String q = e.getValue().strip().toLowerCase(Locale.ROOT);
            grid.getListDataView().setFilter(o -> (o.card().getName() + " " + (o.place() == null ? "" : o.place().name())).toLowerCase(Locale.ROOT).contains(q));
        });
        Button put = new Button("Put into the set", e -> {
            Set<Own> all = grid.getSelectedItems();
            close();
            chosen.accept(cards.stream().filter(all::contains).map(o -> o.card().getUuid()).toList());
        });
        put.addThemeVariants(ButtonVariant.PRIMARY);
        put.setEnabled(false);
        grid.addSelectionListener(e -> {
            int n = e.getAllSelectedItems().size();
            put.setEnabled(n > 0);
            put.setText(n == 0 ? "Put into the set" : "Put " + n + (n == 1 ? " card" : " cards") + " into the set");
        });
        com.vaadin.flow.component.orderedlayout.VerticalLayout in = new com.vaadin.flow.component.orderedlayout.VerticalLayout(search, grid);
        in.setPadding(false);
        in.setSizeFull();
        in.expand(grid);
        add(in);
        getFooter().add(new Button("Cancel", e -> close()), put);
    }
}
