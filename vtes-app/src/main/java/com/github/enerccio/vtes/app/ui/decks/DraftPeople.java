package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Person;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.util.List;

/** The people of a draft of several: who is waited for, what the host can do about it, and the user's own seat. Empty in a draft of one person. */
class DraftPeople extends Div {

    private final Drafts drafts;
    private List<Person> shown;

    DraftPeople(Drafts drafts) {
        this.drafts = drafts;
        addClassName("draft-people");
    }

    void show(Seen s) {
        if (s.people().equals(shown)) {
            return;
        }
        shown = s.people();
        removeAll();
        setVisible(!shown.isEmpty());
        for (Person p : shown) {
            if (p.you() && p.warned() >= 0) {
                Span until = clock(p);
                Button here = new Button("I am here", e -> DraftsView.run("carried on", () -> drafts.here(s.uuid())));
                here.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.SMALL);
                Div warning = new Div(new Span("The others wait for you. A bot takes your seat for good in "), until, here);
                warning.addClassName("draft-warning");
                warning.getElement().setAttribute("role", "alert");
                add(warning);
            }
        }
        for (Person p : shown) {
            Span name = new Span(p.you() ? "You" : p.name());
            name.addClassName(p.you() ? "tournament-you" : "test-player");
            Div one = new Div(name, new Span(state(s, p)));
            one.addClassName("draft-person");
            if (p.waited()) {
                one.addClassName("draft-waited");
            }
            if (!p.you() && p.warned() >= 0) {
                one.add(new Span("a bot takes over in "), clock(p));
            } else if (s.host() && !p.you() && p.waited()) {
                Button ask = new Button("Warn", e -> warn(s, p));
                ask.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.SMALL);
                ask.setTooltipText("Give their seat to a bot if they don\u2019t go on");
                ask.setAriaLabel("Warn " + p.name());
                one.add(ask);
            }
            add(one);
        }
        if (shown.size() > 1) {
            Button away = new Button("Give up my seat", e -> giveUp(s));
            away.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.SMALL);
            add(away);
        }
    }

    private static String state(Seen s, Person p) {
        return (p.host() ? "(host) " : "") + (s.over() ? p.ready() ? "ready" : p.you() ? "still building your deck" : "still building" : p.waited() ? p.you() ? "have a pack" : "has a pack" : p.you() ? "wait" : "waits");
    }

    /** Counts down in the browser. */
    private static Span clock(Person p) {
        Span s = new Span();
        s.addClassName("draft-clock");
        s.getElement().executeJs("const end = Date.now() + $0; const tick = () => { const s = Math.max(0, Math.ceil((end - Date.now()) / 1000));"
                + "this.textContent = Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); }; tick(); const t = setInterval(() => this.isConnected ? tick() : clearInterval(t), 500);", (double) p.warned());
        return s;
    }

    private void warn(Seen s, Person p) {
        ConfirmDialog d = new ConfirmDialog("Warn " + p.name() + "?", "They are asked to go on. If they don\u2019t " + (s.over() ? "within 10 minutes a bot builds their deck and" : "take a card within 2 minutes a bot")
                + " takes their seat for good, also when their page is closed.", "Warn", e -> DraftsView.run("carried on", () -> drafts.warn(s.uuid(), p.seat())));
        d.setCancelable(true);
        d.open();
    }

    private void giveUp(Seen s) {
        ConfirmDialog d = new ConfirmDialog("Give up your seat?", "A bot goes on in your place, and you won\u2019t see this draft any more." + (s.host() ? " Somebody else of you becomes the host." : "")
                + (s.over() ? " Games you have begun stay yours." : ""), "Give it up", e -> DraftsView.run("left", () -> {
            drafts.giveUp(s.uuid());
            UI.getCurrent().navigate("drafts");
        }));
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }
}
