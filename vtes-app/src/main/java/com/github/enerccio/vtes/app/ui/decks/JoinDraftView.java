package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Table;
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

/** What the link to a draft of several people shows until the user sits in it. */
@Configurable(preConstruction = true)
public class JoinDraftView extends VerticalLayout {

    @Autowired
    private Drafts drafts;

    private String token;
    private DraftTable table;
    private Registration following;

    public JoinDraftView() {
        setSizeFull();
        addClassName("draft-page");
    }

    public void show(String token) {
        unfollow();
        this.token = token;
        table = null;
        again();
        getUI().ifPresent(this::follow);
    }

    /** The draft of the link as it is now. */
    private void again() {
        if (token == null) {
            return;
        }
        DraftsView.run("read", () -> {
            Table t = drafts.invited(token);
            if (t == null) {
                removeAll();
                table = null;
                Anchor all = new Anchor("drafts", "All drafts");
                all.getElement().setAttribute("router-link", true);
                add(new H2("This link leads to no draft"), new Span("It was withdrawn, or the draft has begun. If you sit in it, it is among your drafts; else ask who gave you the link."), all);
                return;
            }
            if (table == null) {
                removeAll();
                table = new DraftTable(drafts);
                add(table);
            }
            table.show(t, token, () -> { });
        });
    }

    private void follow(UI ui) {
        if (following == null && token != null) {
            DraftsView.run("followed", () -> following = drafts.call(token, () -> PageTask.access(ui, this::again)));
        }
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
        again();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        unfollow();
        super.onDetach(event);
    }
}
