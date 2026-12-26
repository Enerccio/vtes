package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.app.drafts.Drafts.Table;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.ui.PageTask;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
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

/** A draft the user sits in: the table while people sit down, the packs while cards are picked, then the deck, its games, and what everybody took. */
@Configurable(preConstruction = true)
public class DraftView extends VerticalLayout {

    @Autowired
    private Drafts drafts;

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private DeckService decks;

    private String id;
    private DraftTable table;
    private DraftPicking picking;
    private DraftPeople people;
    private DraftDeck deck;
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
        clear();
        again();
        follow();
    }

    private void clear() {
        removeAll();
        table = null;
        picking = null;
        people = null;
        deck = null;
        games = null;
        others = null;
    }

    private void show(Seen s) {
        if (s != null && !s.over() && picking != null) {
            picking.show(s);
            return;
        }
        if (s != null && s.over() && games != null) {
            people.show(s);
            deck.show(s);
            games.show(s);
            others.show(s);
            return;
        }
        clear();
        if (s == null) {
            unfollow();
            add(new H2("There is no such draft"), new Span("It was deleted, or you don\u2019t sit in it."), link("drafts", "All drafts"));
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
        delete.setVisible(s.host());
        people = new DraftPeople(drafts);
        people.show(s);
        TabSheet tabs = new TabSheet();
        tabs.addClassName("draft-tabs");
        tabs.addThemeVariants(TabSheetVariant.NO_PADDING);
        tabs.setSizeFull();
        games = new DraftGames(drafts, tournaments, s.players());
        others = new DraftOthers(drafts);
        Tab[] play = new Tab[1];
        deck = new DraftDeck(drafts, decks, s, () -> tabs.setSelectedTab(play[0]));
        Tab building = tabs.add("Your deck", deck);
        play[0] = tabs.add("Games", games);
        tabs.add("Everybody\u2019s picks", others);
        tabs.addSelectedChangeListener(e -> {
            if (e.getSelectedTab() != building) {
                again();
            }
        });
        add(head, people, tabs);
        expand(tabs);
        games.show(s);
        others.show(s);
        if (s.played()) {
            tabs.setSelectedTab(play[0]);
        }
    }

    /** The draft as it is now: somebody sat down, a pack came, a card was taken when the time was up, a deck is ready, a game is over. */
    private void again() {
        if (id == null) {
            return;
        }
        DraftsView.run("read", () -> {
            Table t = drafts.table(id);
            if (t == null) {
                show(drafts.look(id));
                return;
            }
            if (table == null) {
                clear();
                table = new DraftTable(drafts);
                add(table);
            }
            table.show(t, null, this::delete);
        });
    }

    private void delete() {
        ConfirmDialog d = new ConfirmDialog("Delete the draft?", (table != null || people != null && people.isVisible() ? "It is gone for everybody in it, with the games you have begun for all of you. Games that others have begun stay theirs. " : "")
                + "Its picks, its decks and your games of it are removed for good. A deck you saved to your decks stays.", "Delete",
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
        if (ui == null || id == null || following != null || table == null && picking == null && games == null) {
            return;
        }
        Runnable told = () -> PageTask.access(ui, this::again);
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
