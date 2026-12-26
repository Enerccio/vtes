package com.github.enerccio.vtes.app.ui.tournaments;

import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.tournaments.Sheet;
import com.github.enerccio.vtes.app.tournaments.Signups;
import com.github.enerccio.vtes.app.tournaments.TournamentService;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.ui.Clocks;
import com.github.enerccio.vtes.app.ui.play.TimeFields;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Shown;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Stage;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.Scores;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.NativeTable;
import com.vaadin.flow.component.html.NativeTableCell;
import com.vaadin.flow.component.html.NativeTableHeaderCell;
import com.vaadin.flow.component.html.NativeTableRow;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** A tournament as it goes on: what is being played, the standings, and the tables of every round with their games. */
@Configurable(preConstruction = true)
public class TournamentView extends VerticalLayout {

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private TournamentService service;

    @Autowired
    private Signups signups;

    @Autowired
    private DeckShelf shelf;

    private final H2 title = new H2();
    private final Span facts = new Span();
    private final Span now = new Span();
    private final Span problem = new Span();
    private final ProgressBar bar = new ProgressBar();
    private final HorizontalLayout todo = new HorizontalLayout();
    private final Button stop = new Button("Stop", VaadinIcon.STOP.create(), e -> run("stopped", () -> tournaments.stop(this.id)));
    private final Button carryOn = new Button("Carry on", VaadinIcon.FORWARD.create(), e -> carryOn());
    private final Button delete = new Button("Delete", VaadinIcon.TRASH.create(), e -> delete());
    private final Button leave = new Button("Leave", VaadinIcon.EXIT.create(), e -> leave());
    private final Button forget = new Button("Remove from my list", VaadinIcon.CLOSE_SMALL.create(), e -> TournamentsView.run("removed", () -> {
        tournaments.forget(this.id);
        UI.getCurrent().navigate("tournaments");
    }));
    /** Before it begins. */
    private SignupPanel signup;
    private final Checkbox shared = new Checkbox("Share with every user");
    /** To the draft its decks are from. */
    private final Anchor draft = new Anchor("drafts", "The draft of these decks");
    private final Div standings = new Div();
    private final Div rounds = new Div();
    private String id;
    private Shown shown;
    private Registration listening;

    public TournamentView() {
        setWidthFull();
        addClassName("tournament-page");
        title.addClassName("deck-name");
        facts.addClassName("deck-facts");
        problem.addClassName("tournament-problem");
        bar.setMaxWidth("40em");
        delete.addThemeVariants(ButtonVariant.TERTIARY);
        leave.addThemeVariants(ButtonVariant.TERTIARY);
        leave.setTooltipText("For good: a bot plays for you, now and in the rounds to come");
        forget.addThemeVariants(ButtonVariant.TERTIARY);
        stop.setTooltipText("The games being played are given up, those that are over stay; it can be carried on");
        shared.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                run("shared", () -> {
                    service.share(id, e.getValue());
                    List<String> secret = e.getValue() ? tournaments.unshared(shown.sheet()) : List.of();
                    if (!secret.isEmpty()) {
                        Notification.show("Other users will see " + String.join(", ", secret) + " in its games, which you don\u2019t share.", 10_000, Notification.Position.MIDDLE);
                    }
                });
            }
        });
        Anchor back = new Anchor("tournaments", "All tournaments");
        back.getElement().setAttribute("router-link", true);
        draft.getElement().setAttribute("router-link", true);
        todo.setWrap(true);
        todo.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        HorizontalLayout buttons = new HorizontalLayout(stop, carryOn, shared, leave, forget, delete, draft, back);
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        standings.addClassName("tournament-standings");
        rounds.addClassName("tournament-rounds");
        Div main = new Div(standings, rounds);
        main.addClassName("tournament-main");
        add(title, facts, buttons, now, bar, problem, todo, main);
    }

    public void show(String id) {
        this.id = id;
        again();
    }

    private void run(String what, TournamentsView.Work work) {
        TournamentsView.run(what, work);
        again();
    }

    private void again() {
        if (id == null) {
            return;
        }
        Signups.Gathering[] before = new Signups.Gathering[1];
        TournamentsView.run("read", () -> before[0] = signups.gathering(id));
        if (before[0] != null) {
            if (signup == null) {
                signup = new SignupPanel(signups, shelf);
                add(signup);
            }
            getChildren().filter(c -> c != signup).forEach(c -> c.setVisible(false));
            signup.show(before[0], null, this::delete);
            return;
        }
        if (signup != null) { // it has begun
            remove(signup);
            signup = null;
            title.setVisible(true);
            now.setVisible(true);
        }
        Shown[] found = new Shown[1];
        TournamentsView.run("read", () -> found[0] = tournaments.look(id));
        shown = found[0];
        getChildren().filter(c -> c != title && c != now).forEach(c -> c.setVisible(shown != null));
        if (shown == null) {
            title.setText("No such tournament");
            now.setText("It is not there any more, or it is not shared with you.");
            return;
        }
        fill();
    }

    private void fill() {
        Shown s = shown;
        Event.Plan plan = s.sheet().plan();
        title.setText(s.stored().getName());
        boolean single = s.sheet().single();
        facts.setText(plan.players() + " players \u00b7 " + (single ? "one game" : plan.rounds() + " rounds" + (plan.hasFinal() ? " and a final" : "")) + " \u00b7 a game ends after " + plan.limit() + " rounds of its table"
                + (s.sheet().several() ? " \u00b7 " + TimeFields.words(s.sheet().together()) : "") + (s.sheet().draft() ? " \u00b7 draft effects" : "") + (s.mine() ? "" : " \u00b7 by " + s.stored().getOwner().getLogin()));
        draft.setVisible((s.mine() || s.you() >= 0) && s.sheet().drafted() != null);
        leave.setVisible(s.sheet().several() && s.plays() && s.stage() != Stage.FINISHED);
        forget.setVisible(s.sheet().several() && s.you() >= 0 && !s.mine() && (!s.plays() || s.stage() == Stage.FINISHED));
        draft.setHref("drafts/" + s.sheet().drafted());
        String stage = TournamentsView.stage(s);
        now.setText(Character.toUpperCase(stage.charAt(0)) + stage.substring(1) + ".");
        bar.setVisible(s.stage() != Stage.FINISHED);
        bar.setValue((double) s.event().results().size() / plan.games());
        problem.setText(s.progress().problem() == null ? "" : s.progress().problem());
        problem.setVisible(s.progress().problem() != null);
        stop.setVisible(s.mine() && s.stage() != Stage.FINISHED && s.stage() != Stage.STOPPED);
        carryOn.setVisible(s.mine() && s.stage() == Stage.STOPPED);
        delete.setVisible(s.mine());
        shared.setVisible(s.mine());
        shared.setValue(s.stored().isShared());
        todo();
        standings.removeAll();
        standings.add(new H3(s.stage() == Stage.FINISHED ? "Standings" : "Standings so far"), standingsTable());
        rounds.removeAll();
        for (int r = s.event().round(); r >= 1; r--) {
            rounds.add(round(r));
        }
    }

    /** What the person has to do. */
    private void todo() {
        todo.removeAll();
        if (shown.sheet().several()) {
            together();
            todo.setVisible(todo.getComponentCount() > 0);
            return;
        }
        boolean running = shown.mine() && shown.stage() != Stage.STOPPED && shown.stage() != Stage.FINISHED;
        List<Integer> places = running ? shown.event().places() : List.of();
        if (!places.isEmpty()) {
            places(places);
        } else if (running && shown.yours() != null) {
            if (shown.progress().out() == shown.yours().round()) {
                todo.add(new Span("You are out of your game: the bots finish it."));
            } else {
                Button play = new Button(shown.sheet().single() ? "Play the game" : shown.event().last(shown.yours().round()) ? "Play the final" : "Play your game of round " + shown.yours().round(), VaadinIcon.PLAY_CIRCLE.create(),
                        e -> UI.getCurrent().navigate("play", com.vaadin.flow.router.QueryParameters.of("tournament", id)));
                play.addThemeVariants(ButtonVariant.PRIMARY);
                todo.add(play);
            }
        }
        todo.setVisible(todo.getComponentCount() > 0);
    }

    private void places(List<Integer> places) {
        todo.add(new Span("You are in the final. Where do you sit down?"));
        for (int i = 0; i < places.size(); i++) {
            int predator = places.get(i);
            int prey = places.get((i + 1) % places.size());
            String label = places.size() == 1 ? "Beside " + player(predator) : "Between " + player(predator) + " (your predator) and " + player(prey) + " (your prey)";
            todo.add(new Button(label, e -> run("seated", () -> tournaments.choose(id, predator))));
        }
    }

    /** What there is to do for one of several people, and whom the others wait for. */
    private void together() {
        if (shown.stage() == Stage.STOPPED || shown.stage() == Stage.FINISHED) {
            return;
        }
        int chooser = shown.event().chooser();
        if (chooser >= 0) {
            List<Integer> row = shown.event().places();
            if (chooser == shown.you()) {
                places(row);
            } else {
                todo.add(new Span(shown.sheet().name(chooser) + " chooses a place in the final."));
            }
            if (shown.left() >= 0) {
                Span until = new Span();
                until.addClassName("draft-clock");
                Clocks.down(until, shown.left());
                todo.add(new Span("It is drawn in"), until);
            }
            if (chooser != shown.you()) {
                todo.add(new Span("They sit so far, each the predator of the next: " + String.join(", ", row.stream().map(this::player).toList()) + "."));
            }
        } else if (shown.table() != null) {
            Button play = new Button(shown.sheet().single() ? "Go to the table" : shown.event().last(shown.yours().round()) ? "Go to the final" : "Go to your table in round " + shown.yours().round(), VaadinIcon.PLAY_CIRCLE.create(),
                    e -> UI.getCurrent().navigate("tables/" + shown.table()));
            play.addThemeVariants(ButtonVariant.PRIMARY);
            todo.add(play);
        } else if (shown.yours() != null) {
            todo.add(new Span("Your game is being laid out, or finished by the bots."));
        } else if (shown.plays() && !shown.sheet().single()) {
            todo.add(new Span(shown.event().last(shown.event().round()) ? "You are not in the final." : "Your game is over. The next round begins when the others are."));
        } else if (shown.you() >= 0 && !shown.plays()) {
            todo.add(new Span("You have left: a bot plays for you."));
        }
    }

    /** A player with their deck. */
    private String player(int p) {
        return shown.sheet().name(p) + (deck(p) == null ? "" : " with " + deck(p));
    }

    /** Null when it is called like its player, or not to be told yet. */
    private String deck(int p) {
        Sheet.Player of = shown.sheet().players().get(p);
        return shown.sheet().drafted() != null || of.user() != null && shown.stage() != Stage.FINISHED && p != shown.you() ? null : of.deck().name();
    }

    /** The name over the deck. */
    private Component who(int p) {
        Span deck = new Span(deck(p) == null ? "" : deck(p));
        deck.addClassName("deck-facts");
        deck.setVisible(deck(p) != null);
        Span name = new Span(shown.sheet().name(p));
        if (shown.sheet().several() ? p == shown.you() : shown.sheet().players().get(p).bot() == null) {
            name.addClassName("tournament-you");
        }
        Div d = new Div(name, deck);
        if (shown.progress().gone().contains(p)) {
            Span bot = new Span("a bot plays on");
            bot.addClassName("deck-facts");
            d.add(bot);
        }
        d.addClassName("tournament-who");
        return d;
    }

    static String number(double n) {
        return n == Math.rint(n) ? String.valueOf((long) n) : String.valueOf(n);
    }

    private static NativeTableRow head(String... names) {
        NativeTableRow row = new NativeTableRow();
        Stream.of(names).forEach(n -> row.add(new NativeTableHeaderCell(n)));
        return row;
    }

    private static NativeTableRow line(Component who, String... cells) {
        NativeTableRow row = new NativeTableRow();
        row.add(new NativeTableCell(cells[0]), new NativeTableCell(who));
        Stream.of(cells).skip(1).forEach(c -> row.add(new NativeTableCell(c)));
        return row;
    }

    private NativeTable standingsTable() {
        List<Event.Standing> all = shown.event().standings();
        boolean last = shown.sheet().plan().hasFinal() && all.stream().anyMatch(x -> x.last() != null);
        NativeTable t = new NativeTable();
        NativeTableRow head = last ? head("", "Player", "Final", "GW", "VP", "TP") : head("", "Player", "GW", "VP", "TP");
        titles(head, last ? 3 : 2);
        t.add(head);
        for (Event.Standing s : all) {
            String place = s.rank() + ".";
            String points = s.points() + (s.drawn() ? " *" : "");
            t.add(last ? line(who(s.player()), place, s.last() == null ? "" : number(s.last()) + " VP", String.valueOf(s.wins()), number(s.vp()), points)
                    : line(who(s.player()), place, String.valueOf(s.wins()), number(s.vp()), points));
        }
        if (all.stream().anyMatch(Event.Standing::drawn)) {
            NativeTableRow note = new NativeTableRow();
            NativeTableCell c = new NativeTableCell("* Tied in everything: a lot decides.");
            c.getElement().setAttribute("colspan", "6");
            c.addClassName("deck-facts");
            note.add(c);
            t.add(note);
        }
        return t;
    }

    private static void titles(NativeTableRow head, int from) {
        List<Component> cells = head.getChildren().toList();
        List<String> of = List.of("Game wins: at least 2 victory points and more than anyone else at the table", "Victory points of the rounds", "Tournament points by the place at the table");
        IntStream.range(0, 3).forEach(i -> cells.get(from + i).getElement().setAttribute("title", of.get(i)));
    }

    private Component round(int r) {
        Event e = shown.event();
        Div tables = new Div();
        tables.addClassName("tournament-tables");
        List<Event.Table> all = e.tables(r);
        all.forEach(t -> tables.add(table(t)));
        if (all.isEmpty()) {
            tables.add(new Span("In the final: " + String.join(", ", e.finalists().stream().map(this::player).toList()) + "."));
        }
        return new Div(new H3(shown.sheet().single() ? "The game" : e.last(r) ? "Final" : "Round " + r), tables);
    }

    private Component table(Event.Table t) {
        Event.Result r = shown.event().result(t.round(), t.table());
        List<Scores.Score> scores = r == null ? null : Scores.of(r.vps());
        boolean last = shown.event().last(t.round());
        NativeTable of = new NativeTable();
        of.add(scores == null ? head("", "Seat") : last ? head("", "Seat", "VP") : head("", "Seat", "VP", "TP"));
        for (int s = 0; s < t.seats().size(); s++) {
            String seat = String.valueOf(s + 1);
            Component who = who(t.seats().get(s));
            if (scores == null) {
                of.add(line(who, seat));
            } else {
                Scores.Score x = scores.get(s);
                String vp = number(x.vp()) + (x.win() && !last ? " GW" : "");
                of.add(last ? line(who, seat, vp) : line(who, seat, vp, String.valueOf(x.points())));
            }
        }
        Div foot = new Div(new Span(ended(t, r)));
        foot.addClassName("deck-facts");
        if (r != null && !shown.progress().cleared()) {
            Anchor replay = new Anchor("replay?game=" + Tournaments.id(shown.stored().getUuid(), t.round(), t.table()), "Replay");
            replay.getElement().setAttribute("router-link", true);
            foot.add(replay);
        } else if (r != null) {
            foot.add(new Span("The game is not kept any more."));
        }
        Div d = new Div(of, foot);
        if (!last) {
            Span n = new Span("Table " + t.table());
            n.addClassName("tournament-table-name");
            d.addComponentAsFirst(n);
        }
        d.addClassName("tournament-table");
        return d;
    }

    private String ended(Event.Table t, Event.Result r) {
        if (r == null && shown.sheet().several()) {
            return shown.yours() != null && shown.yours().equals(t) ? "Your game." : "Not over yet.";
        }
        if (r == null) {
            boolean person = t.seats().contains(shown.sheet().person());
            return shown.stage() == Stage.PLAYING && !(person && shown.progress().out() != t.round()) ? "Not over yet." : person && shown.yours() != null ? "Your game." : "To be played.";
        }
        int round = (Math.max(1, r.turns()) - 1) / t.seats().size() + 1;
        return switch (r.end()) {
            case OVER -> "Over in round " + round + ".";
            case TIME -> "Ended by the time limit.";
            case BROKEN -> "Broke off in round " + round + ": it counts as it stood.";
        };
    }

    private void carryOn() {
        long games = IntStream.range(0, shown.sheet().players().size()).filter(p -> shown.sheet().players().get(p).model() && !shown.progress().gone().contains(p)).count();
        if (games == 0) {
            run("carried on", () -> tournaments.carryOn(id));
            return;
        }
        ConfirmDialog d = new ConfirmDialog("Carry it on?", games == 1 ? "A player of it is played by a language model, which counts against your allowance."
                : games + " players of it are played by language models, which counts against your allowance.", "Carry on", e -> run("carried on", () -> tournaments.carryOn(id)));
        d.setCancelable(true);
        d.open();
    }

    private void leave() {
        ConfirmDialog d = new ConfirmDialog("Leave the tournament?", "It is for good: a rule bot plays for you, now and in the rounds to come. You can still look at it."
                + (shown.mine() ? " The next person becomes the host." : ""), "Leave for good", e -> run("left", () -> tournaments.leave(id)));
        d.setCancelable(true);
        d.setCancelText("Stay");
        d.setConfirmButtonTheme("error primary");
        d.open();
    }

    private void delete() {
        boolean several = signup != null || shown != null && shown.sheet().several();
        ConfirmDialog d = new ConfirmDialog("Delete the tournament?", signup != null ? "It is gone for everybody who takes part." : "Its results and its games are removed for good" + (several ? ", for everybody who takes part." : "."), "Delete", e -> TournamentsView.run("deleted", () -> {
            tournaments.remove(id);
            UI.getCurrent().navigate("tournaments");
        }));
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        listening = TournamentsView.follow(tournaments, event.getUI(), this::again);
        again();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }
}
