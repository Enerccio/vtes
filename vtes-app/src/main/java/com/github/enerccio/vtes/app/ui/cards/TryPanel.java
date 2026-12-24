package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CardTries;
import com.github.enerccio.vtes.bots.CardCheck;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.QueryParameters;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;

/** Tries the draft: at the test table, with what came of it in words, and in a game that is watched or played. */
@Configurable(preConstruction = true)
class TryPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(TryPanel.class);

    @Autowired
    private CardTries tries;

    private String uuid;
    private final Button check = new Button("Test it", VaadinIcon.FLASK.create(), e -> check());
    private final Button watch = new Button("Watch a game", VaadinIcon.EYE.create(), e -> go("replay"));
    private final Button play = new Button("Play a game", VaadinIcon.PLAY_CIRCLE.create(), e -> go("play"));
    private final Div result = new Div();
    /** The card was changed since the result was made. */
    private final Div old = new Div("The card has changed since this test.");
    /** Counts the tests: the result of an older one is not shown. */
    private int run;

    TryPanel() {
        addClassName("try-panel");
        check.setTooltipText("Puts the card on a test table, uses it in every way there is, and says what it did");
        watch.setTooltipText("Bots play a game with the card in the first hand; it opens where the card is used");
        play.setTooltipText("You play a game against bots and have the card from the start");
        check.addThemeVariants(ButtonVariant.PRIMARY);
        Div buttons = new Div(check, watch, play);
        buttons.addClassName("try-buttons");
        old.addClassName("deck-facts");
        old.setVisible(false);
        result.addClassName("try-result");
        add(buttons, old, result);
    }

    void show(String card) {
        uuid = card;
        run++;
        old.setVisible(false);
        result.removeAll();
    }

    /** The draft is another one now. */
    void changed(boolean ok) {
        for (Button b : List.of(check, watch, play)) {
            b.setEnabled(ok);
        }
        old.setVisible(result.getChildren().findAny().isPresent());
    }

    private void go(String page) {
        getUI().ifPresent(ui -> ui.navigate(page, QueryParameters.of("card", uuid)));
    }

    private void check() {
        CardEditView.run("tested", () -> {
            Ir.CardProgram card = tries.draft(uuid);
            old.setVisible(false);
            result.removeAll();
            result.add(new Span("Testing\u2026"));
            check.setEnabled(false);
            int mine = ++run;
            inBackground(tries, card, UI.getCurrent(), r -> {
                if (mine == run) {
                    check.setEnabled(true);
                    result.removeAll();
                    if (r == null) {
                        result.add(new Span("The test failed. Why is in the app's log."));
                    } else {
                        fill(result, r, card.traits().crypt());
                    }
                }
            });
        });
    }

    /** Tests the card in a thread of its own. */
    static void inBackground(CardTries tries, Ir.CardProgram card, UI ui, java.util.function.Consumer<CardCheck.Report> done) {
        Thread.ofVirtual().name("card test").start(() -> {
            CardCheck.Report r = null;
            try {
                r = tries.check(card);
            } catch (RuntimeException e) {
                log.error("The test of {} failed", card.name(), e);
            }
            CardCheck.Report found = r;
            ui.access(() -> done.accept(found));
        });
    }

    /** What the test found, in words. */
    static void fill(Div into, CardCheck.Report r, boolean crypt) {
        Div head = new Div(r.stopped() != null ? "It stopped the test: " + r.stopped() : r.cut() ? "The test took too long and was cut off. What was found until then:"
                : r.passed() ? "It works at the test table." : r.offered() && !crypt || r.works() ? "It works in part." : crypt ? "Not all of it was seen at work." : "It could not be used.");
        head.addClassNames("try-head", r.passed() ? "good" : "bad");
        into.add(head);
        for (String m : r.missing()) {
            Div d = new Div(m);
            d.addClassName("try-missing");
            into.add(d);
        }
        for (CardCheck.Use u : r.uses()) {
            Div d = new Div(new Span(u.what() + ", " + u.when() + (u.by() == null || u.by().equals("Your vampire") ? "" : " with " + u.by())));
            d.addClassName("try-use");
            if (u.changes().isEmpty()) {
                d.add(new Div("Nothing came of it."));
            }
            u.changes().forEach(c -> d.add(new Div(c)));
            if (!u.log().isEmpty()) {
                Div lines = new Div();
                u.log().forEach(l -> lines.add(new Div(l)));
                lines.addClassName("try-log");
                d.add(new Details("What the game said", lines));
            }
            into.add(d);
        }
        if (!r.always().isEmpty()) {
            Div d = new Div(new Span("As long as it is in play"));
            d.addClassName("try-use");
            r.always().forEach(a -> d.add(new Div(a)));
            into.add(d);
        }
        Div what = new Div("The test table has four players, with a minion of yours that can use the card and something of most things to aim it at. What needs a rare situation may not be seen there: "
                + "try it in a game too.");
        what.addClassName("deck-facts");
        into.add(what);
    }
}
