package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.tables.StoredTable;
import com.github.enerccio.vtes.app.tables.StoredTable.State;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.Tables.Listed;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The tables at which the user plays with other people, and the games they have finished there. */
@Configurable(preConstruction = true)
public class TablesView extends VerticalLayout {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Autowired
    private Tables tables;

    private final Div all = new Div();

    public TablesView() {
        setSizeFull();
        H2 title = new H2("Tables");
        title.addClassName("deck-name");
        Button make = new Button("New table", VaadinIcon.PLUS.create(), e -> UI.getCurrent().navigate("tables/new"));
        make.addThemeVariants(ButtonVariant.PRIMARY);
        Span about = new Span("One game with other people, each at their own computer, and with computer players on the other seats. Set up a table and send the others its link. Your tables in tournaments are here while they are being played.");
        about.addClassName("deck-facts");
        Anchor alone = new Anchor("play", "Play against computer players alone");
        alone.getElement().setAttribute("router-link", true);
        HorizontalLayout top = new HorizontalLayout(make, alone, about);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        all.addClassName("card-shelf");
        add(title, top, all);
        expand(all);
        fill();
    }

    private void fill() {
        TablesWork.run("read", () -> {
            all.removeAll();
            List<Listed> own = tables.own();
            shelf("Being played", own, State.PLAYING);
            shelf("People are sitting down", own, State.GATHERING);
            shelf("Finished", own, State.OVER);
            if (own.isEmpty()) {
                all.add(new Span("You sit at none."));
            }
        });
    }

    private void shelf(String title, List<Listed> own, State state) {
        List<Listed> of = own.stream().filter(t -> t.stored().getState() == state).toList();
        if (!of.isEmpty()) {
            Div list = new Div();
            list.addClassNames("set-list", "product-list");
            of.forEach(t -> list.add(row(t)));
            all.add(new H3(title), list);
        }
    }

    private Div row(Listed t) {
        StoredTable s = t.stored();
        boolean over = s.getState() == State.OVER;
        Span facts = new Span(String.join(", ", t.people()) + " \u00b7 " + t.seats() + " seats" + (t.host() == null ? "" : " \u00b7 table of " + t.host()) + " \u00b7 "
                + (over ? s.getEnded() : s.getCreation()).toInstant().atZone(ZoneId.systemDefault()).format(TIME) + (over ? " \u00b7 " + s.getResult() : ""));
        facts.addClassName("deck-facts");
        Anchor a = new Anchor(over ? "replay?game=" + SavedGames.ofTable(s.getUuid()) : "tables/" + s.getUuid(), new Div(new Span(s.getName()), facts));
        a.getElement().setAttribute("router-link", true);
        a.addClassName("set-link");
        Div row = new Div(a);
        row.addClassName("table-row");
        if (over) {
            Button away = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> TablesWork.run("removed", () -> {
                tables.forget(s.getUuid());
                fill();
            }));
            away.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
            away.setAriaLabel("Remove " + s.getName() + " from your list");
            away.setTooltipText("Remove it from your list, with its replay; the others keep it");
            row.add(away);
        }
        return row;
    }
}
