package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Listed;
import com.github.enerccio.vtes.app.drafts.StoredDraft;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The drafts the user sits in: those that go on, and those that are over with their decks and games. */
@Configurable(preConstruction = true)
public class DraftsView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(DraftsView.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Autowired
    private Drafts drafts;

    public DraftsView() {
        setSizeFull();
        H2 title = new H2("Drafts");
        title.addClassName("deck-name");
        Button make = new Button("New draft", VaadinIcon.PLUS.create(), e -> UI.getCurrent().navigate("drafts/new"));
        make.addThemeVariants(ButtonVariant.PRIMARY);
        Span about = new Span("You open boosters with 3 to 19 other people and computer players, pick a card and pass the rest on, build a deck of what you took and play it against theirs. To draft with others make one and send them its link.");
        about.addClassName("deck-facts");
        Anchor products = new Anchor("products", "Cubes and boosters");
        products.getElement().setAttribute("router-link", true);
        HorizontalLayout top = new HorizontalLayout(make, products, about);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        Div all = new Div();
        all.addClassName("card-shelf");
        add(title, top, all);
        expand(all);
        run("read", () -> {
            List<Listed> own = drafts.own();
            shelf(all, "To be carried on", own.stream().filter(d -> picking(d) && !gathering(d)).toList());
            shelf(all, "People are sitting down", own.stream().filter(DraftsView::gathering).toList());
            shelf(all, "Drafted: decks and games", own.stream().filter(d -> !picking(d)).toList());
            if (own.isEmpty()) {
                all.add(new Span("You have made none yet."));
            }
        });
    }

    interface Work {
        void run() throws Exception;
    }

    /** Does what the user asked for, or says why it can't be done. */
    static void run(String what, Work work) {
        try {
            work.run();
        } catch (IllegalArgumentException | SecurityException e) {
            Notification.show(e.getMessage(), 8000, Notification.Position.MIDDLE);
        } catch (Exception e) {
            log.error("A draft could not be {}", what, e);
            Notification.show("The draft could not be " + what + ": " + e.getMessage(), 8000, Notification.Position.MIDDLE);
        }
    }

    /** It is not over yet. */
    static boolean picking(Listed d) {
        return d.stored().getState() != StoredDraft.State.DRAFTED;
    }

    private static boolean gathering(Listed d) {
        return d.stored().getState() == StoredDraft.State.GATHERING;
    }

    static void shelf(Div all, String title, List<Listed> of) {
        if (of.isEmpty()) {
            return;
        }
        Div list = new Div();
        list.addClassNames("set-list", "product-list");
        of.forEach(d -> list.add(link(d)));
        all.add(new H3(title), list);
    }

    private static Anchor link(Listed d) {
        Span facts = new Span(d.opened() + " \u00b7 " + d.players() + " players" + (d.people() > 1 || gathering(d) ? ", " + (d.people() == 1 ? "1 person" : d.people() + " people") : "") + (d.host() == null ? "" : " \u00b7 made by " + d.host()) + (gathering(d) ? "" : picking(d) ? " \u00b7 " + d.picked() + " of " + d.cards() + " cards taken" : "") + " \u00b7 "
                + d.stored().getCreation().toInstant().atZone(ZoneId.systemDefault()).format(TIME));
        facts.addClassName("deck-facts");
        Anchor a = new Anchor("drafts/" + d.stored().getUuid(), new Div(new Span(d.stored().getName()), facts));
        a.getElement().setAttribute("router-link", true);
        a.addClassName("set-link");
        return a;
    }
}
