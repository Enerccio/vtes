package com.github.enerccio.vtes.app.ui.tournaments;

import com.github.enerccio.vtes.app.tournaments.Signups;
import com.github.enerccio.vtes.app.tournaments.StoredTournament;
import com.github.enerccio.vtes.app.tournaments.TournamentService;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Shown;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Stage;
import com.github.enerccio.vtes.app.ui.PageTask;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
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
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The user's tournaments and those others share. */
@Configurable(preConstruction = true)
public class TournamentsView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(TournamentsView.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Autowired
    private TournamentService service;

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private Signups signups;

    private final Div all = new Div();
    private Registration listening;

    public TournamentsView() {
        setSizeFull();
        H2 title = new H2("Tournaments");
        title.addClassName("deck-name");
        Button make = new Button("New tournament", VaadinIcon.PLUS.create(), e -> UI.getCurrent().navigate("tournaments/new"));
        make.addThemeVariants(ButtonVariant.PRIMARY);
        Span about = new Span("5 to 20 players at tables of five and four, some rounds and a final of the best five. Bots play while you do something else; you can take one of the seats, and send other people a link for more.");
        about.addClassName("deck-facts");
        HorizontalLayout top = new HorizontalLayout(make, about);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        all.addClassName("card-shelf");
        add(title, top, all);
        expand(all);
        load();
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
            log.error("A tournament could not be {}", what, e);
            Notification.show("The tournament could not be " + what + ": " + e.getMessage(), 8000, Notification.Position.MIDDLE);
        }
    }

    private void load() {
        all.removeAll();
        run("read", () -> {
            List<Signups.Gathering> before = signups.own();
            if (!before.isEmpty()) {
                Div list = new Div();
                list.addClassNames("set-list", "product-list");
                before.forEach(g -> list.add(link(g.uuid(), g.name(), g.people().size() + " of " + g.places() + " people" + (g.yours() ? "" : " \u00b7 made by " + g.host()))));
                all.add(new H3("People are taking seats"), list);
            }
            shelf("Yours", service.own().stream().filter(t -> t.getState() != StoredTournament.State.GATHERING).toList(), "You have none yet.");
            List<StoredTournament> shared = service.shared();
            if (!shared.isEmpty()) {
                shelf("Shared by others", shared, null);
            }
        });
    }

    private void shelf(String title, List<StoredTournament> of, String none) {
        Div list = new Div();
        list.addClassNames("set-list", "product-list");
        of.forEach(t -> list.add(link(tournaments.shown(t))));
        if (of.isEmpty()) {
            list.add(new Span(none));
        }
        all.add(new H3(title), list);
    }

    private static Anchor link(Shown s) {
        return link(s.stored().getUuid(), s.stored().getName(), s.sheet().players().size() + " players \u00b7 " + stage(s) + " \u00b7 "
                + s.stored().getCreation().toInstant().atZone(ZoneId.systemDefault()).format(TIME) + (s.mine() ? s.stored().isShared() ? " \u00b7 shared" : "" : " \u00b7 by " + s.stored().getOwner().getLogin()));
    }

    private static Anchor link(String uuid, String name, String about) {
        Span facts = new Span(about);
        facts.addClassName("deck-facts");
        Anchor a = new Anchor("tournaments/" + uuid, new Div(new Span(name), facts));
        a.getElement().setAttribute("router-link", true);
        a.addClassName("set-link");
        return a;
    }

    /** What it does now, for people. */
    static String stage(Shown s) {
        String games = s.event().results().size() + " of " + s.sheet().plan().games() + " games";
        boolean placing = !s.event().places().isEmpty();
        if (s.sheet().several() && s.stage() == Tournaments.Stage.PERSON) {
            return (placing ? s.event().chooser() == s.you() ? "choose your place in the final, " : "places in the final are being chosen, " : s.table() != null ? "your game is being played, " : "people play their games, ") + games;
        }
        return switch (s.stage()) {
            case FINISHED -> s.sheet().name(s.event().standings().getFirst().player()) + " won";
            case STOPPED -> "stopped after " + games;
            case WAITING -> "waiting for another tournament, " + games;
            case PLAYING -> "being played, " + games;
            case PERSON -> (s.mine() ? placing ? "choose your place in the final, " : "your game is to be played, " : "waiting for a person\u2019s game, ") + games;
        };
    }

    /** Has a page follow the tournaments as they go on. */
    static Registration follow(Tournaments tournaments, UI ui, Runnable again) {
        return tournaments.listen(() -> PageTask.access(ui, again));
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        listening = follow(tournaments, event.getUI(), this::load);
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }
}
