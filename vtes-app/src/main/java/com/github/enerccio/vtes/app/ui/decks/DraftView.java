package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.tabs.TabSheetVariant;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** A draft of the user: the packs while cards are picked, then the deck, its games, and what everybody took. */
@Configurable(preConstruction = true)
public class DraftView extends VerticalLayout {

    @Autowired
    private Drafts drafts;

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private DeckService decks;

    private String id;
    private DraftPicking picking;
    private DraftGames games;
    private DraftOthers others;
    private Registration following;
    private Registration listening;

    public DraftView() {
        setSizeFull();
        addClassName("draft-page");
    }

    public void show(String id) {
        unfollow();
        this.id = id;
        picking = null;
        DraftsView.run("read", () -> show(drafts.look(id)));
        follow();
    }

    private void show(Seen s) {
        if (s != null && !s.over() && picking != null) {
            picking.show(s);
            return;
        }
        removeAll();
        picking = null;
        games = null;
        if (s == null) {
            add(new H2("There is no such draft"), new Span("It was deleted, or it isn\u2019t yours."), link("drafts", "All drafts"));
        } else if (s.over()) {
            built(s);
        } else {
            picking = new DraftPicking(drafts, s, this::show, this::delete);
            add(picking);
        }
    }

    private static Anchor link(String to, String text) {
        Anchor a = new Anchor(to, text);
        a.getElement().setAttribute("router-link", true);
        return a;
    }

    private void built(Seen s) {
        H2 title = new H2(s.name());
        title.addClassName("deck-name");
        Span facts = new Span(s.opened() + " \u00b7 " + s.players() + " players \u00b7 " + s.cards() + " cards each" + (s.effects() ? " \u00b7 draft effects" : ""));
        facts.addClassName("deck-facts");
        Button delete = new Button("Delete", VaadinIcon.TRASH.create(), e -> delete());
        delete.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        HorizontalLayout head = new HorizontalLayout(title, facts, link("drafts", "All drafts"), delete);
        head.setWrap(true);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        TabSheet tabs = new TabSheet();
        tabs.addClassName("draft-tabs");
        tabs.addThemeVariants(TabSheetVariant.NO_PADDING);
        tabs.setSizeFull();
        games = new DraftGames(drafts, tournaments, s.players());
        others = new DraftOthers(drafts);
        Tab[] play = new Tab[1];
        Tab deck = tabs.add("Your deck", new DraftDeck(drafts, decks, s, () -> tabs.setSelectedTab(play[0])));
        play[0] = tabs.add("Games", games);
        tabs.add("Everybody\u2019s picks", others);
        tabs.addSelectedChangeListener(e -> {
            if (e.getSelectedTab() != deck) {
                again();
            }
        });
        add(head, tabs);
        expand(tabs);
        games.show(s);
        others.show(s);
        if (s.played()) {
            tabs.setSelectedTab(play[0]);
        }
    }

    /** What may have changed since: a card taken when the time was up, a game that is over. */
    private void again() {
        DraftsView.run("read", () -> {
            Seen s = id == null ? null : drafts.look(id);
            if (picking != null) {
                if (s == null || s.over() || s.picks().size() != picking.picked()) {
                    show(s);
                }
            } else if (s != null && games != null) {
                games.show(s);
                others.show(s);
            }
        });
    }

    private void delete() {
        ConfirmDialog d = new ConfirmDialog("Delete the draft?", "Its picks, its decks and its games are removed for good. A deck you saved to your decks stays.", "Delete",
                e -> DraftsView.run("deleted", () -> {
                    unfollow();
                    drafts.remove(id);
                    UI.getCurrent().navigate("drafts");
                }));
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }

    private void follow() {
        UI ui = getUI().orElse(null);
        if (ui == null || id == null || following != null || getComponentCount() == 0 || picking == null && games == null) {
            return;
        }
        Runnable told = () -> {
            try {
                ui.access(this::again);
            } catch (UIDetachedException e) {
                // the page is gone
            }
        };
        DraftsView.run("followed", () -> following = drafts.follow(id, told));
        listening = tournaments.listen(told);
    }

    private void unfollow() {
        if (following != null) {
            following.remove();
            following = null;
        }
        if (listening != null) {
            listening.remove();
            listening = null;
        }
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        follow();
        again();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        unfollow();
        super.onDetach(event);
    }
}
