package com.github.enerccio.vtes.app.ui;

import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.server.VaadinRequest;

import java.util.function.Consumer;

/** The link with which a host invites others: to copy, to withdraw, or to make anew. */
public class InviteLink extends Div {

    private final String path;
    private final Consumer<Boolean> change;
    /** Of the app in the browser, asked for once. */
    private String base;
    private String token;

    /**
     * @param path   the address of the page in the app before the token
     * @param change told true for a new link, false for none
     */
    public InviteLink(String path, Consumer<Boolean> change) {
        this.path = path;
        this.change = change;
        addClassName("draft-link");
    }

    /** @param token the hard to guess part of the link, null when there is none */
    public void show(String token) {
        this.token = token;
        fill();
    }

    private void fill() {
        removeAll();
        add(new H3("The link for the others"));
        Button fresh = new Button(token == null ? "Make a link" : "New link", VaadinIcon.REFRESH.create(), e -> change.accept(true));
        fresh.addThemeVariants(ButtonVariant.TERTIARY);
        if (token == null) {
            add(new Div(less("There is none: nobody else can sit down.")), fresh);
            return;
        }
        if (base == null) {
            return; // it comes with the page's address
        }
        String address = base + "/" + path + token;
        Span text = new Span(address);
        text.addClassName("draft-address");
        Button copy = new Button("Copy", VaadinIcon.COPY.create(), e -> {
            JavascriptLibrary.copyToClipboard(UI.getCurrent().getPage(), address);
            Notification.show("The link is in the clipboard.");
        });
        fresh.setTooltipText("The old one leads nowhere then; who sits stays");
        Button none = new Button("Withdraw", VaadinIcon.TRASH.create(), e -> change.accept(false));
        none.addThemeVariants(ButtonVariant.TERTIARY);
        none.setTooltipText("The link leads nowhere then; who sits stays");
        HorizontalLayout buttons = new HorizontalLayout(copy, fresh, none);
        buttons.setWrap(true);
        add(new Div(text), buttons, new Div(less("Send it to them yourself. Everybody with a login here who has it can take a seat.")));
    }

    private static Span less(String text) {
        Span s = new Span(text);
        s.addClassName("deck-facts");
        return s;
    }

    @Override
    protected void onAttach(AttachEvent e) {
        super.onAttach(e);
        if (base == null) {
            String context = VaadinRequest.getCurrent() == null ? "" : VaadinRequest.getCurrent().getContextPath();
            e.getUI().getPage().fetchCurrentURL(url -> {
                base = url.getProtocol() + "://" + url.getAuthority() + context;
                fill();
            });
        }
    }
}
