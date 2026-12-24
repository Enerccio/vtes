package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.LinkService;
import com.github.enerccio.vtes.app.decks.StoredLink;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.server.VaadinRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The links to a deck ({@link LinkService}): its owner makes them, copies them again and revokes them. */
class LinksDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(LinksDialog.class);

    /** How long a link shows the deck. */
    private enum Until {
        ALWAYS("until I revoke it", 0), DAY("for a day", 1), WEEK("for a week", 7), MONTH("for 30 days", 30), YEAR("for a year", 365);

        final String text;
        final int days;

        Until(String text, int days) {
            this.text = text;
            this.days = days;
        }
    }

    private final LinkService links;
    private final String deck;
    private final Known known;
    private final Div list = new Div();
    /** Where the app is for the browser, "https://host/context". */
    private String base = "";

    LinksDialog(LinkService links, String deck, String login, Known known, List<Integer> customs) {
        this.links = links;
        this.deck = deck;
        this.known = known;
        setHeaderTitle("Links to this deck");
        setWidth("min(40em, 95vw)");
        Div about = new Div("Whoever has a link sees the deck as it is now, its numbers and its list as text, without a login. Nothing else of the app is open to them."
                + " A deck in the trash is not shown.");
        about.addClassName("deck-tags");

        Select<Until> until = new Select<>();
        until.setLabel("It works");
        until.setItems(Until.values());
        until.setItemLabelGenerator(u -> u.text);
        until.setValue(Until.MONTH);
        Checkbox author = new Checkbox("Name me, " + login + ", as the author");
        Checkbox description = new Checkbox("Show the description");
        CheckboxGroup<Integer> cards = new CheckboxGroup<>("Custom cards to show with name and text");
        Div form = new Div(until, author, description);
        form.addClassName("links-form");
        if (!customs.isEmpty()) {
            List<Integer> mine = mine();
            cards.setItems(mine);
            cards.setItemLabelGenerator(known::name);
            cards.setHelperText(mine.size() == customs.size() ? "The others are shown by their number only"
                    : "The others, and those that are not yours, are shown by their number only");
            form.add(cards);
        }
        Button make = new Button("Make a link", VaadinIcon.LINK.create(), e -> act("made", () -> {
            Date end = until.getValue().days == 0 ? null : Date.from(Instant.now().plus(Duration.ofDays(until.getValue().days)));
            links.create(deck, end, new LinkService.Tells(author.getValue(), description.getValue(), cards.getValue() == null ? Set.of() : cards.getValue()));
        }));
        make.addThemeVariants(ButtonVariant.PRIMARY);
        form.add(make);
        add(about, form, list);
        getFooter().add(new Button("Close", e -> close()));
        load();
    }

    private List<Integer> mine() {
        try {
            return links.ownCards(deck);
        } catch (Exception e) {
            log.error("The custom cards of the deck {} could not be read", deck, e);
            return List.of();
        }
    }

    @Override
    protected void onAttach(AttachEvent e) {
        super.onAttach(e);
        String context = VaadinRequest.getCurrent() == null ? "" : VaadinRequest.getCurrent().getContextPath();
        e.getUI().getPage().fetchCurrentURL(url -> {
            base = url.getProtocol() + "://" + url.getAuthority() + context;
            load();
        });
    }

    private void load() {
        list.removeAll();
        List<StoredLink> all;
        try {
            all = links.of(deck);
        } catch (Exception e) {
            log.error("The links of the deck {} could not be read", deck, e);
            list.add(new Span("The links could not be read: " + e.getMessage()));
            return;
        }
        if (!all.isEmpty()) {
            list.add(new H4(all.size() == 1 ? "1 link" : all.size() + " links"));
        }
        all.forEach(l -> list.add(row(l)));
    }

    private Div row(StoredLink l) {
        String address = base + "/linked/" + l.getToken();
        Anchor link = new Anchor(address, address);
        link.setTarget("_blank");
        link.getElement().setAttribute("rel", "noopener noreferrer");
        Span facts = new Span(facts(l));
        facts.addClassName("deck-facts");
        Div what = new Div(link, facts);
        what.addClassNames("trash-deck", "links-link");
        Button copy = new Button("Copy", VaadinIcon.COPY.create(), e -> {
            JavascriptLibrary.copyToClipboard(UI.getCurrent().getPage(), address);
            Notification.show("The link is in the clipboard.");
        });
        copy.setEnabled(!l.expired());
        Button revoke = new Button("Revoke", VaadinIcon.TRASH.create(), e -> act("revoked", () -> {
            links.revoke(deck, l.getUuid());
            Notification.show("The link shows nothing any more.");
        }));
        revoke.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR);
        Div row = new Div(what, copy, revoke);
        row.addClassName("trash-row");
        return row;
    }

    private String facts(StoredLink l) {
        DateTimeFormatter day = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
        List<String> out = new ArrayList<>();
        out.add("made " + day.format(l.getCreation().toInstant()));
        out.add(l.getExpires() == null ? "works until you revoke it" : (l.expired() ? "expired " : "works until ") + day.format(l.getExpires().toInstant()));
        if (l.isWithLogin()) {
            out.add("names you");
        }
        if (l.isWithAbout()) {
            out.add("with the description");
        }
        if (!l.cards().isEmpty()) {
            out.add("shows " + l.cards().stream().map(known::name).collect(Collectors.joining(", ")));
        }
        return String.join(" · ", out);
    }

    private interface Work {
        void run() throws Exception;
    }

    private void act(String what, Work work) {
        try {
            work.run();
        } catch (Exception e) {
            log.error("A link of the deck {} could not be {}", deck, what, e);
            Notification.show("The link could not be " + what + ": " + e.getMessage());
        }
        load();
    }
}
