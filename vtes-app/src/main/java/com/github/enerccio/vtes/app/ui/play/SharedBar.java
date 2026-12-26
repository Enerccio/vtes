package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.play.SharedGame.Skip;
import com.github.enerccio.vtes.app.play.SharedGame.View;
import com.github.enerccio.vtes.app.replay.TableSnapshot;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.Tables.At;
import com.github.enerccio.vtes.app.tables.Tables.Person;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.TextField;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What stands over the table of a game of several people: who is waited for and how long, and what its user can say to the table without playing a card. */
class SharedBar extends Div {

    private Tables tables;
    private final Runnable log;
    private At shown;
    /** The number of the last question that was shown. */
    private int seq;
    private final Div people = new Div();
    private final Span state = new Span();
    private final Clock clock = new Clock();
    private final Button on = new Button("Go on", VaadinIcon.FORWARD.create(), e -> run(() -> tables.goOn(shown.uuid())));
    private final Button wait = new Button("Wait", VaadinIcon.HAND.create(), e -> run(() -> tables.hold(shown.uuid())));
    private final Button back = new Button("Choose again", VaadinIcon.ARROW_BACKWARD.create(), e -> run(() -> tables.takeBack(shown.uuid(), seq)));
    private final Button skip = new Button("Don\u2019t ask me", VaadinIcon.BELL_SLASH.create(), e -> skip());
    private final Button pause = new Button("Pause", VaadinIcon.PAUSE.create(), e -> run(() -> tables.pause(shown.uuid(), shown.pausedBy() == null)));
    private final Button talk = new Button("Talk", VaadinIcon.COMMENT.create(), e -> talk());
    private final Dialog talking = new Dialog();
    private final Div said = new Div();
    private final Button leave = new Button("Leave", VaadinIcon.EXIT.create(), e -> leave());
    private int read;

    /** @param log shows or hides the log, on a small window */
    SharedBar(Tables tables, LooksPanel looks, Runnable log) {
        this.tables = tables;
        this.log = log;
        addClassName("shared-bar");
        people.addClassName("shared-people");
        state.addClassName("shared-state");
        on.addThemeVariants(ButtonVariant.PRIMARY);
        on.setTooltipText("You need no more time: nothing optional is asked of you until something happens. The others don\u2019t see who has said so");
        wait.setTooltipText("The table does not go on before you say so, on your own time. The others see only that somebody needs it");
        skip.setTooltipText("What you don\u2019t want to be asked about, for now; the others don\u2019t see it");
        pause.setTooltipText("The clock stands for all, until somebody goes on");
        Button lines = new Button("Log", VaadinIcon.LIST.create(), e -> this.log.run());
        lines.addClassName("shared-log");
        leave.setTooltipText("For good: a bot plays on for you. Closing the page is not leaving");
        for (Button b : List.of(on, wait, back, skip, pause, talk, looks, lines, leave)) {
            b.addThemeVariants(ButtonVariant.SMALL);
        }
        Div now = new Div(state, clock);
        now.addClassName("shared-now");
        Div buttons = new Div(on, wait, back, skip, looks, talk, pause, lines, leave);
        buttons.addClassName("shared-buttons");
        add(people, now, buttons);
        TextField line = new TextField();
        line.setPlaceholder("Say something to all");
        line.setMaxLength(300);
        line.setWidthFull();
        line.addKeyPressListener(Key.ENTER, e -> {
            run(() -> tables.say(shown.uuid(), line.getValue()));
            line.clear();
        });
        said.addClassName("shared-said");
        talking.setHeaderTitle("The people at the table");
        talking.setModality(com.vaadin.flow.component.ModalityMode.MODELESS);
        talking.setDraggable(true);
        talking.add(said, line);
        talking.getFooter().add(new Button("Close", e -> talking.close()));
        talking.addClassName("shared-talk");
    }

    static void run(TablesWork work) {
        TablesWork.run("changed", work);
    }

    void show(At a) {
        boolean first = shown == null;
        shown = a;
        View v = a.view();
        LiveGame.Frame f = v.frame();
        Prompt p = f.prompt();
        if (p != null) {
            seq = p.seq();
        }
        people.removeAll();
        for (Person x : a.people()) {
            Span s = new Span(x.name() + (x.you() ? " (you)" : ""));
            s.addClassName("shared-person");
            boolean out = f.table().seats().get(x.seat()).ousted();
            StringBuilder about = new StringBuilder();
            if (x.host()) {
                about.append("host");
            }
            if (x.left() || out || !x.here()) {
                about.append(about.isEmpty() ? "" : ", ").append(x.left() ? "left, a bot plays" : out ? "ousted" : "away");
            }
            Long reserve = v.reserves().get(x.seat());
            if (reserve != null && !x.left() && !out) {
                about.append(about.isEmpty() ? "" : ", ").append(time(reserve));
            }
            Span less = new Span(about.toString());
            less.addClassName("deck-facts");
            Div chip = new Div(s, less);
            chip.setClassName("waited", a.waited() == x.seat());
            if (a.host() && !x.you() && a.waited() == x.seat() && x.warned() < 0 && a.times().decision() == 0) {
                Button warn = new Button("Hurry them", e -> run(() -> tables.warn(a.uuid(), x.seat())));
                warn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.LUMO_TERTIARY_INLINE);
                warn.setTooltipText("When they don\u2019t answer within two minutes a bot plays on for them, for good");
                chip.add(warn);
            }
            people.add(chip);
        }
        Person me = a.people().stream().filter(Person::you).findFirst().orElse(null);
        boolean watching = f.out() || f.over();
        boolean held = a.of() != null;
        if (held) {
            Anchor to = new Anchor(owner(a), "Overview");
            to.getElement().setAttribute("router-link", true);
            people.add(new Div(to));
        }
        long now = a.now();
        clock.none();
        if (f.over()) {
            state.setText(f.result() == null ? "The game is over." : f.result());
        } else if (v.failure() != null) {
            state.setText("The game can\u2019t go on: " + v.failure());
        } else if (a.stopped()) {
            state.setText("The host has stopped it.");
        } else if (a.begins() >= 0) {
            state.setText("The game begins when all are here, or in");
            clock.run(a.begins(), 0);
        } else if (a.pausedBy() != null) {
            state.setText("Paused by " + a.pausedBy() + ".");
        } else if (me != null && me.warned() >= 0) {
            state.setText("The host asks you to go on; a bot takes your seat in");
            clock.run(me.warned(), 0);
        } else if (v.resting()) {
            if (v.waiting()) {
                state.setText("The table waits for you");
                time(v, now);
            } else if (v.held()) {
                state.setText("Somebody needs more time.");
            } else {
                state.setText(v.chosen() != null ? "You have chosen: " + v.chosen() + "." : v.ready() ? "You are ready." : watching ? "The table goes on in a moment." : "Play something, or let the table go on.");
                if (v.ends() >= 0) {
                    clock.bar(v.ends() - now, a.times().rest());
                }
            }
        } else if (v.thinking() != null) {
            state.setText(v.thinking() + " is thinking\u2026");
        } else if (a.waited() == a.seat()) {
            state.setText("Your turn to decide.");
            time(v, now);
        } else if (a.waited() >= 0) {
            state.setText("Waiting for " + a.people().stream().filter(x -> x.seat() == a.waited()).map(Person::name).findFirst().orElse("somebody") + ".");
            time(v, now);
        } else {
            state.setText("");
        }
        if (f.out() && !f.over()) {
            state.setText("You are ousted and can watch on. " + state.getText());
        }
        if (a.rounds() > 0 && !f.over()) {
            state.setText("Round " + ((Math.max(1, f.turn()) - 1) / f.table().seats().size() + 1) + " of " + a.rounds() + ". " + state.getText());
        }
        if (f.warning() != null) {
            state.setText(state.getText() + " " + f.warning());
        }
        on.setVisible(!watching);
        on.setEnabled(v.waiting() || v.resting() && !v.ready());
        wait.setVisible(!watching);
        wait.setEnabled(!v.waiting());
        back.setVisible(v.chosen() != null && !watching);
        skip.setVisible(!watching);
        skip.setText(switch (v.skip()) {
            case NOTHING -> "Don\u2019t ask me";
            case ACTION -> "Not asked: this action";
            case TURN -> "Not asked: this turn";
        });
        pause.setText(a.pausedBy() == null ? "Pause" : "Go on after the pause");
        pause.setVisible(!f.over() && !held);
        leave.setVisible(!f.over());
        if (first) {
            read = a.said().size();
        }
        said(a);
    }

    private void time(View v, long now) {
        if (v.ends() >= 0) {
            clock.run(v.ends() - now, v.reserve() < 0 ? 0 : v.reserve() - v.ends());
        }
    }

    private static String time(long millis) {
        long s = millis / 1000;
        return s / 60 + ":" + String.format("%02d", s % 60);
    }

    private void said(At a) {
        said.removeAll();
        a.said().forEach(l -> {
            Span who = new Span(l.name() + ": ");
            who.addClassName("shared-person");
            said.add(l.name().isEmpty() ? new Div(new Span(l.text())) : new Div(who, new Span(l.text())));
        });
        if (talking.isOpened()) {
            read = a.said().size();
            said.getElement().executeJs("this.scrollTop = this.scrollHeight");
        }
        int fresh = Math.max(0, a.said().size() - read);
        talk.setText(fresh == 0 ? "Talk" : "Talk (" + fresh + ")");
    }

    private void talk() {
        talking.open();
        said(shown);
    }

    /** What the user is not to be asked about. */
    private void skip() {
        Dialog d = new Dialog();
        d.setHeaderTitle("Don\u2019t ask me about\u2026");
        RadioButtonGroup<Skip> what = new RadioButtonGroup<>();
        what.setItems(Skip.values());
        what.setItemLabelGenerator(s -> switch (s) {
            case NOTHING -> "nothing: ask me everything";
            case ACTION -> "the action that goes on: I don\u2019t block it, and play nothing in it";
            case TURN -> "anything in the turn that goes on, when it isn\u2019t mine";
        });
        what.setValue(shown.view().skip());
        what.addValueChangeListener(e -> run(() -> tables.skip(shown.uuid(), e.getValue())));
        Div cards = new Div();
        cards.addClassName("shared-muted");
        Checkbox deals = new Checkbox("deals I could offer", shown.view().muted().contains(LiveGame.DEALS));
        deals.addValueChangeListener(e -> run(() -> tables.mute(shown.uuid(), LiveGame.DEALS, e.getValue())));
        cards.add(deals);
        Map<String, Integer> mine = new TreeMap<>();
        TableSnapshot.Seat seat = shown.view().frame().table().seats().get(shown.seat());
        for (List<TableSnapshot.Card> zone : List.of(seat.hand(), seat.ready(), seat.inPlay())) {
            zone.forEach(c -> {
                mine.put(c.name(), c.cardId());
                c.attached().forEach(x -> mine.put(x.name(), x.cardId()));
            });
        }
        mine.forEach((name, card) -> {
            Checkbox c = new Checkbox(name, shown.view().muted().contains(card));
            c.addValueChangeListener(e -> run(() -> tables.mute(shown.uuid(), card, e.getValue())));
            cards.add(c);
        });
        Div how = new Div("These are never offered to you while the table rests, for the whole game, until you change it here. In your own phases they are.");
        how.addClassName("deck-facts");
        d.add(what, how, cards);
        d.setWidth("32em");
        d.setMaxWidth("100%");
        Button done = new Button("Done", e -> d.close());
        done.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(done);
        d.open();
    }

    /** The page of what a held game belongs to. */
    static String owner(At a) {
        return "tournaments/" + a.of().substring(a.of().indexOf(':') + 1, a.of().indexOf('/'));
    }

    private void leave() {
        ConfirmDialog d = new ConfirmDialog();
        if (shown.of() != null) {
            d.setHeader("Leave for good?");
            d.setText("You can close the page and come back at any time, also when you are ousted. If you leave, a rule bot plays for you in this game and in the rest of its tournament.");
            d.setConfirmText("Leave for good");
            d.addConfirmListener(e -> run(() -> {
                tables.leave(shown.uuid());
                UI.getCurrent().navigate(owner(shown));
            }));
            d.setCancelable(true);
            d.setCancelText("Stay");
            d.open();
            return;
        }
        d.setHeader("Leave the game?");
        d.setText("You can close the page and come back at any time. If you leave, it is for good: a rule bot plays on for you, and you can see the game again when it is over."
                + (shown.host() ? " The next person becomes the host. You can also end the game for all: then it counts as not finished." : ""));
        d.setConfirmText("Leave for good");
        d.addConfirmListener(e -> run(() -> {
            tables.leave(shown.uuid());
            UI.getCurrent().navigate("tables");
        }));
        if (shown.host()) {
            d.setRejectable(true);
            d.setRejectText("End it for all");
            d.addRejectListener(e -> run(() -> tables.close(shown.uuid())));
        }
        d.setCancelable(true);
        d.setCancelText("Stay");
        d.open();
    }
}
