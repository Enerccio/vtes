package com.github.enerccio.vtes.app.ui.tournaments;

import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.tournaments.Signups;
import com.github.enerccio.vtes.app.tournaments.Signups.Gathering;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** What the link to a tournament of several people shows until the user takes part in it. */
@Configurable(preConstruction = true)
public class JoinTournamentView extends VerticalLayout {

    @Autowired
    private Signups signups;

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private DeckShelf shelf;

    private String token;
    private SignupPanel panel;
    private Registration listening;

    public JoinTournamentView() {
        setWidthFull();
        addClassName("tournament-page");
    }

    public void show(String token) {
        this.token = token;
        panel = null;
        again();
    }

    private void again() {
        if (token == null) {
            return;
        }
        TournamentsView.run("read", () -> {
            Gathering g = signups.invited(token);
            if (g == null) {
                removeAll();
                panel = null;
                Anchor all = new Anchor("tournaments", "All tournaments");
                all.getElement().setAttribute("router-link", true);
                add(new H2("This link leads to no tournament"), new Span("It was withdrawn, or the tournament has begun. If you take part, it is among your tournaments; else ask who gave you the link."), all);
                return;
            }
            if (panel == null) {
                removeAll();
                panel = new SignupPanel(signups, shelf);
                add(panel);
            }
            panel.show(g, token, () -> { });
        });
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        listening = TournamentsView.follow(tournaments, event.getUI(), this::again);
        again();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }
}
