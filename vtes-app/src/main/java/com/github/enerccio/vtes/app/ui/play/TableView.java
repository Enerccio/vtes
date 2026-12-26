package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.Tables.Gathering;
import com.github.enerccio.vtes.app.ui.PageTask;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** A table of several people: who sits down until the game begins, and then the game ({@link PlayView#table}). */
@Configurable(preConstruction = true)
public class TableView extends VerticalLayout {

    @Autowired
    private Tables tables;

    @Autowired
    private DeckShelf shelf;

    private String id;
    /** The link it was opened with, for who doesn't sit there yet; else null. */
    private String token;
    private TableSetup setup;
    private Registration following;

    public TableView() {
        setSizeFull();
        setPadding(false);
        addClassName("table-page");
    }

    public void show(String id) {
        open(id, null);
    }

    /** What the link to a table shows until the user sits there. */
    public void invited(String token) {
        open(null, token);
    }

    private void open(String id, String token) {
        unfollow();
        removeAll();
        setup = null;
        this.id = id;
        this.token = token;
        getUI().ifPresentOrElse(this::follow, this::again);
    }

    private void again() {
        if (id == null && token == null) {
            return;
        }
        TablesWork.run("read", () -> {
            Gathering g = token != null ? tables.invited(token) : tables.gathering(id);
            if (g != null) {
                if (setup == null) {
                    removeAll();
                    setup = new TableSetup(tables, shelf);
                    add(setup);
                }
                setup.show(g, token);
                return;
            }
            removeAll();
            setup = null;
            if (token == null && tables.look(id) != null) {
                unfollow();
                PlayView game = new PlayView();
                game.table(id);
                id = null;
                add(game);
                return;
            }
            Anchor all = new Anchor("tables", "All tables");
            all.getElement().setAttribute("router-link", true);
            add(new H2(token != null ? "This link leads to no table" : "There is no such table"),
                    new Span(token != null ? "It was withdrawn, or the game has begun. If you sit there, it is among your tables; else ask who gave you the link." : "It is not there any more, or you don\u2019t sit at it."), all);
            addClassName("table-none");
        });
    }

    private void follow(UI ui) {
        if (following == null && (id != null || token != null)) {
            Runnable told = () -> PageTask.access(ui, this::again);
            try {
                following = token != null ? tables.call(token, told) : tables.gathering(id) != null ? tables.follow(id, told) : null;
            } catch (Exception e) {
                following = null; // what there is to say about it is said below
            }
        }
        again();
    }

    private void unfollow() {
        if (following != null) {
            following.remove();
            following = null;
        }
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        follow(event.getUI());
    }

    @Override
    protected void onDetach(DetachEvent event) {
        unfollow();
        super.onDetach(event);
    }
}
