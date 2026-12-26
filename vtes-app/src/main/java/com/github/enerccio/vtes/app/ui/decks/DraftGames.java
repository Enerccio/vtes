package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.app.tournaments.StoredTournament;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Shown;
import com.github.enerccio.vtes.app.ui.play.TimeFields;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Stage;
import com.github.enerccio.vtes.bots.event.Event;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.router.QueryParameters;

import java.util.List;
import java.util.stream.IntStream;

/** What the decks of a draft play: a game or a tournament to begin, and those there are with their standings. */
class DraftGames extends Div {

    private final Drafts drafts;
    private final Tournaments tournaments;
    private final Select<Integer> rounds = new Select<>();
    private final IntegerField limit = new IntegerField("A game ends after");
    private final Checkbox agreed = new Checkbox();
    private final Select<Boolean> together = new Select<>();
    private final TimeFields times = new TimeFields(false);
    private final Button play = new Button("Play", VaadinIcon.PLAY_CIRCLE.create(), e -> play());
    private final Div problem = new Div();
    private final Div list = new Div();
    private final Div yours = new Div();
    private Seen seen;

    DraftGames(Drafts drafts, Tournaments tournaments, int players) {
        this.drafts = drafts;
        this.tournaments = tournaments;
        addClassNames("draft-games", "tournament-page");
        rounds.setLabel("What is played");
        rounds.setItems(IntStream.rangeClosed(players <= Event.FINALISTS ? 1 : Event.LEAST_ROUNDS, players < Event.FINALISTS ? 1 : Event.MOST_ROUNDS).boxed().toList());
        rounds.setItemLabelGenerator(r -> r == 1 ? "One game" : r + " rounds" + (players >= Event.FINAL_FROM ? " and a final" : ""));
        rounds.setValue(players <= Event.FINALISTS ? 1 : Event.ROUNDS);
        rounds.setWidth("13em");
        limit.setMin(Tournaments.LEAST_LIMIT);
        limit.setMax(Tournaments.MOST_LIMIT);
        limit.setValue(Event.LIMIT);
        limit.setStepButtonsVisible(true);
        limit.setSuffixComponent(new Span("rounds"));
        limit.setWidth("11em");
        limit.setTooltipText("Rounds of the table: whoever is still in then gets half a victory point");
        together.setLabel("Who plays");
        together.setItems(true, false);
        together.setItemLabelGenerator(t -> t ? "All of you, together" : "You, against bots");
        together.setValue(true);
        together.setWidth("13em");
        together.addValueChangeListener(e -> who());
        play.addThemeVariants(ButtonVariant.PRIMARY);
        HorizontalLayout top = new HorizontalLayout(together, rounds, limit, times, agreed, play);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        problem.addClassName("deck-problem");
        Span about = new Span(players <= Event.FINALISTS ? "The first time you sit as you drafted; after that the seats are drawn."
                : "The first time the tables of the first round are those you drafted at.");
        about.addClassName("deck-facts");
        yours.addClassName("deck-facts");
        add(top, about, yours, problem, list);
        agreed.setVisible(false);
    }

    void show(Seen s) {
        seen = s;
        List<String> not = s.people().stream().filter(Drafts.Person::waited).map(p -> p.you() ? "you" : p.name()).toList();
        String why = !s.people().isEmpty() ? not.isEmpty() ? "" : "The games can begin when everybody\u2019s deck is ready. Not ready yet: " + String.join(", ", not) + "."
                : s.problems().isEmpty() ? "" : "Your deck is not ready. " + String.join(" ", s.problems());
        problem.setText(why);
        problem.setVisible(!why.isEmpty());
        play.setEnabled(why.isEmpty());
        together.setVisible(s.host() && s.people().size() > 1);
        yours.setVisible(!s.people().isEmpty());
        who();
        list.removeAll();
        DraftsView.run("read", () -> {
            List<String> models = drafts.models(s.uuid());
            agreed.setVisible(!models.isEmpty());
            agreed.setLabel(String.join(", ", models) + (models.size() == 1 ? " is" : " are") + " played by a language model: about 200 questions a game, against your allowance");
            List<Shown> games = drafts.games(s.uuid());
            if (!games.isEmpty()) {
                list.add(new H3("Played with these decks"));
                games.forEach(g -> list.add(game(g)));
            }
        });
    }

    /** Whether the game to begin is one of all people. */
    private boolean all() {
        return together.isVisible() && together.getValue();
    }

    private void who() {
        times.setVisible(all());
        yours.setText(all() ? "Each of you plays the own deck, at tables where you sit with each other or with bots. Your tables wait five minutes for who is not there; then their clocks run."
                : "This game is yours alone: you play your deck, and bots play everybody else\u2019s. " + (together.isVisible() ? "The others can begin their own." : seen != null && seen.people().size() > 1
                ? "The host can begin one that all of you play together." : ""));
    }

    private Div game(Shown g) {
        String id = g.stored().getUuid();
        Anchor name = new Anchor("tournaments/" + id, g.stored().getName());
        name.getElement().setAttribute("router-link", true);
        Div all = new Div(name);
        all.addClassName("draft-game");
        if (g.table() != null) {
            Button on = new Button("Go to your table", VaadinIcon.PLAY_CIRCLE.create(), e -> UI.getCurrent().navigate("tables/" + g.table()));
            on.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.SMALL);
            all.add(on);
        } else if (g.yours() != null && !g.sheet().several() && g.stage() != Stage.STOPPED && g.progress().out() != g.yours().round()) {
            Button on = new Button(g.sheet().single() ? "Play it" : "Play your game", VaadinIcon.PLAY_CIRCLE.create(), e -> open(id, true));
            on.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.SMALL);
            all.add(on);
        }
        boolean over = g.stage() == Stage.FINISHED;
        Span stage = new Span(over ? "" : g.stage() == Stage.STOPPED ? "stopped" : g.event().results().size() + " of " + g.sheet().plan().games() + (g.sheet().plan().games() == 1 ? " game over" : " games over"));
        stage.addClassName("deck-facts");
        all.add(stage);
        if (!g.event().results().isEmpty()) {
            Div standings = new Div();
            standings.addClassName("draft-standings");
            for (Event.Standing s : g.event().standings()) {
                Span who = new Span(s.rank() + ". " + g.sheet().name(s.player()));
                if (s.player() == g.you()) {
                    who.addClassName("tournament-you");
                }
                Span what = new Span((s.last() == null ? "" : "final " + TestDrafts.number(s.last()) + " VP, ") + s.wins() + " GW, " + TestDrafts.number(s.vp()) + " VP");
                what.addClassName("deck-facts");
                standings.add(new Div(who, what));
            }
            all.add(standings);
        }
        return all;
    }

    private void play() {
        if (limit.getValue() == null || limit.isInvalid()) {
            Notification.show("A game ends after " + Tournaments.LEAST_LIMIT + " to " + Tournaments.MOST_LIMIT + " rounds of its table.", 5000, Notification.Position.MIDDLE);
            return;
        }
        if (agreed.isVisible() && !agreed.getValue()) {
            Notification.show("A model takes part: tick the box beside \u201cPlay\u201d first.", 6000, Notification.Position.MIDDLE);
            return;
        }
        DraftsView.run("played", () -> {
            StoredTournament t = drafts.play(seen.uuid(), rounds.getValue(), limit.getValue(), all() ? times.value() : null);
            if (all()) {
                String table = tournaments.look(t.getUuid()).table();
                UI.getCurrent().navigate(rounds.getValue() == 1 && table != null ? "tables/" + table : "tournaments/" + t.getUuid());
                return;
            }
            open(t.getUuid(), rounds.getValue() == 1);
        });
    }

    private static void open(String id, boolean table) {
        if (table) {
            UI.getCurrent().navigate("play", QueryParameters.of("tournament", id));
        } else {
            UI.getCurrent().navigate("tournaments/" + id);
        }
    }
}
