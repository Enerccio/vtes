package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Sitter;
import com.github.enerccio.vtes.app.drafts.Drafts.Table;
import com.vaadin.flow.component.AttachEvent;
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
import com.vaadin.flow.server.VaadinRequest;

/** A draft of several people before it begins: its settings and who has sat down, with what the user can do: take a seat, leave it, or as the host send the link, take people off and begin. */
class DraftTable extends Div {

    private final Drafts drafts;
    private final Div link = new Div();
    /** Of the app in the browser, asked for once. */
    private String base;
    private Table shown;

    DraftTable(Drafts drafts) {
        this.drafts = drafts;
        addClassNames("draft-table", "tournament-page");
    }

    /**
     * @param token  of the link it was opened with, null for who sits in it already
     * @param delete asks whether the draft is to go
     */
    void show(Table t, String token, Runnable delete) {
        if (t.equals(shown)) {
            return;
        }
        shown = t;
        removeAll();
        H2 title = new H2(t.name());
        title.addClassName("deck-name");
        Div facts = new Div((t.yours() ? "Your draft" : "A draft of " + t.host()) + ": " + t.opened() + " \u00b7 " + t.players() + " players \u00b7 " + (t.each() == 1 ? "1 booster" : t.each() + " boosters") + " each \u00b7 "
                + (t.seconds() == 0 ? "no time limit for a pick" : t.seconds() + " seconds for a pick, whether you are at the page or not") + (t.effects() ? " \u00b7 draft effects" : ""));
        facts.addClassName("deck-facts");
        add(title, facts, new H3("People: " + t.people().size() + " of " + t.places() + " seats"));
        Div seats = new Div();
        seats.addClassName("draft-seats");
        for (Sitter s : t.people()) {
            Span name = new Span(s.name() + (s.you() ? " (you)" : ""));
            name.addClassName(s.you() ? "tournament-you" : "test-player");
            Div seat = new Div(name);
            if (s.host()) {
                seat.add(less("host"));
            } else if (t.yours()) {
                Button off = new Button("Take off", e -> DraftsView.run("changed", () -> drafts.takeOff(t.uuid(), s.user())));
                off.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.SMALL);
                off.setAriaLabel("Take " + s.name() + " off their seat");
                off.setTooltipText("They can sit down again with a new link only");
                seat.add(off);
            }
            seats.add(seat);
        }
        for (int i = t.people().size(); i < t.places(); i++) {
            seats.add(new Div(less("free: a bot gets it if nobody comes")));
        }
        add(seats);
        if (!t.others().isEmpty()) {
            add(new Div(less("With the computer players " + String.join(", ", t.others()))));
        }
        HorizontalLayout buttons = new HorizontalLayout();
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        if (t.yours()) {
            add(link);
            link();
            Button begin = new Button("Open the boosters", VaadinIcon.PLAY_CIRCLE.create(), e -> DraftsView.run("begun", () -> drafts.begin(t.uuid())));
            begin.addThemeVariants(ButtonVariant.PRIMARY);
            begin.setTooltipText("Nobody can sit down any more then");
            Button away = new Button("Delete", VaadinIcon.TRASH.create(), e -> delete.run());
            away.addThemeVariants(ButtonVariant.TERTIARY);
            buttons.add(begin, away);
        } else if (t.sits()) {
            Button leave = new Button("Leave", VaadinIcon.EXIT.create(), e -> DraftsView.run("left", () -> {
                drafts.leave(t.uuid());
                UI.getCurrent().navigate("drafts");
            }));
            buttons.add(less("The draft begins when " + t.host() + " opens the boosters; this page shows it."), leave);
        } else if (t.people().size() < t.places()) {
            Button sit = new Button("Take a seat", VaadinIcon.CHECK.create(), e -> DraftsView.run("joined", () -> UI.getCurrent().navigate("drafts/" + drafts.join(token))));
            sit.addThemeVariants(ButtonVariant.PRIMARY);
            buttons.add(sit, less("The others see your login."));
        } else {
            buttons.add(less("All seats are taken."));
        }
        Anchor all = new Anchor("drafts", "All drafts");
        all.getElement().setAttribute("router-link", true);
        buttons.add(all);
        add(buttons);
    }

    private static Span less(String text) {
        Span s = new Span(text);
        s.addClassName("deck-facts");
        return s;
    }

    /** The host's link for the others. */
    private void link() {
        link.removeAll();
        link.addClassName("draft-link");
        link.add(new H3("The link for the others"));
        Button fresh = new Button(shown.token() == null ? "Make a link" : "New link", VaadinIcon.REFRESH.create(), e -> DraftsView.run("changed", () -> drafts.link(shown.uuid(), true)));
        fresh.addThemeVariants(ButtonVariant.TERTIARY);
        if (shown.token() == null) {
            link.add(new Div(less("There is none: nobody else can sit down.")), fresh);
            return;
        }
        if (base == null) {
            return; // it comes with the page's address
        }
        String address = base + "/drafts/join/" + shown.token();
        Span text = new Span(address);
        text.addClassName("draft-address");
        Button copy = new Button("Copy", VaadinIcon.COPY.create(), e -> {
            JavascriptLibrary.copyToClipboard(UI.getCurrent().getPage(), address);
            Notification.show("The link is in the clipboard.");
        });
        fresh.setTooltipText("The old one leads nowhere then; who sits stays");
        Button none = new Button("Withdraw", VaadinIcon.TRASH.create(), e -> DraftsView.run("changed", () -> drafts.link(shown.uuid(), false)));
        none.addThemeVariants(ButtonVariant.TERTIARY);
        none.setTooltipText("The link leads nowhere then; who sits stays");
        HorizontalLayout buttons = new HorizontalLayout(copy, fresh, none);
        buttons.setWrap(true);
        link.add(new Div(text), buttons, new Div(less("Send it to them yourself. Everybody with a login here who has it can take a seat.")));
    }

    @Override
    protected void onAttach(AttachEvent e) {
        super.onAttach(e);
        if (base == null) {
            String context = VaadinRequest.getCurrent() == null ? "" : VaadinRequest.getCurrent().getContextPath();
            e.getUI().getPage().fetchCurrentURL(url -> {
                base = url.getProtocol() + "://" + url.getAuthority() + context;
                if (shown != null && shown.yours()) {
                    link();
                }
            });
        }
    }
}
