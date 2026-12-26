package com.github.enerccio.vtes.app.ui.tournaments;

import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.tournaments.Signups;
import com.github.enerccio.vtes.app.tournaments.StoredTournament;
import com.github.enerccio.vtes.app.tournaments.TournamentService;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Entry;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Request;
import com.github.enerccio.vtes.app.ui.play.TimeFields;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.Seatings;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Makes a tournament: how many players, with which decks, and who plays each of them. */
@Configurable(preConstruction = true)
public class NewTournamentView extends VerticalLayout {

    /**
     * Who can take part.
     *
     * @param bot   null for the user
     * @param named a computer player with a name, else null
     * @param other somebody else who comes with the link
     */
    private record Who(String label, Bot bot, ComputerPlayer named, boolean other) {

        private Who(String label, Bot bot, ComputerPlayer named) {
            this(label, bot, named, false);
        }

        boolean once() {
            return bot == null && !other || named != null;
        }

        String id() {
            return named == null ? null : named.getUuid();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Who w && w.bot == bot && w.other == other && Objects.equals(w.id(), id());
        }

        @Override
        public int hashCode() {
            return Objects.hash(bot, other, id());
        }
    }

    private static final Who YOU = new Who("You", null, null);
    private static final Who OTHER = new Who("Another person", null, null, true);
    private static final Who RULES = new Who(Bot.RULES.label(), Bot.RULES, null);

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private Signups signups;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private PlayerService players;

    @Autowired
    private ClaudeAccess claude;

    private final TextField name = new TextField("Name");
    private final IntegerField number = number("Players", Seatings.LEAST, Seatings.MOST, 10);
    private final IntegerField rounds = number("Rounds before the final", Event.LEAST_ROUNDS, Event.MOST_ROUNDS, Event.ROUNDS);
    private final IntegerField limit = number("A game ends after", Tournaments.LEAST_LIMIT, Tournaments.MOST_LIMIT, Event.LIMIT);
    private final Checkbox draft = new Checkbox("Draft effects");
    private final Span size = new Span();
    private final MultiSelectComboBox<DeckOption> field = new MultiSelectComboBox<>("Decks of the tournament");
    private final Select<Who> bots = new Select<>();
    private final List<ComboBox<DeckOption>> decks = new ArrayList<>();
    private final List<ComboBox<Who>> who = new ArrayList<>();
    private final Div rows = new Div();
    private final TimeFields times = new TimeFields(false);
    private final Span invited = new Span("You get a link for the others when you go on. Each of them brings a deck of their own, and the tournament begins when you begin it.");
    private final Div others = new Div(invited, times);
    private final Button start = new Button("Start", VaadinIcon.PLAY_CIRCLE.create(), e -> start());
    private final Div cost = new Div();
    private final Span costs = new Span();
    private final Checkbox agreed = new Checkbox("Let them play these games");

    public NewTournamentView() {
        setWidthFull();
        addClassName("tournament-page");
        List<DeckOption> options = shelf.options().stream().filter(DeckOption::playable).toList();
        List<Who> all = new ArrayList<>(List.of(YOU, OTHER, RULES, new Who(Bot.SEARCH.label(), Bot.SEARCH, null), new Who(Bot.LOOKAHEAD.label(), Bot.LOOKAHEAD, null)));
        TournamentsView.run("made", () -> {
            boolean may = claude.allowed();
            Stream.concat(players.own().stream(), players.shared().stream()).filter(p -> may || p.getBot() != Bot.CLAUDE)
                    .forEach(p -> all.add(new Who(p.getName() + " \u00b7 " + p.getBot().label(), p.getBot(), p)));
        });

        H2 title = new H2("New tournament");
        title.addClassName("deck-name");
        name.setMaxLength(TournamentService.NAME);
        name.setValue("Tournament of " + LocalDate.now());
        name.setWidth("22em");
        name.setMaxWidth("100%");
        limit.setSuffixComponent(new Span("rounds"));
        limit.setTooltipText("Rounds of the table, as the time limit of a tournament round: whoever is still in then gets half a victory point");
        draft.setTooltipText("The effects printed for limited play can be used");
        number.addValueChangeListener(e -> showRows());
        rounds.addValueChangeListener(e -> showSize());
        HorizontalLayout first = row(name, number, rounds, limit, draft);
        size.addClassName("deck-facts");

        field.setItems(options);
        field.setItemLabelGenerator(DeckOption::name);
        field.setWidth("28em");
        field.setMaxWidth("100%");
        field.setPlaceholder("For players who share the same few decks");
        bots.setLabel("Played by");
        bots.setItems(all.stream().filter(w -> !w.once() && !w.other).toList());
        bots.setItemLabelGenerator(Who::label);
        bots.setValue(RULES);
        bots.setWidth("11em");
        Button deal = new Button("Deal them out", VaadinIcon.RANDOM.create(), e -> deal());
        deal.setTooltipText("Gives every player one of these decks in turn, again from the first when there are fewer decks than players");
        HorizontalLayout second = row(field, bots, deal);

        List<DeckOption> begin = options.stream().filter(d -> CardLibrary.precon(d.name()) && d.name().indexOf('(') < 0).toList();
        for (int i = 0; i < Seatings.MOST; i++) {
            ComboBox<DeckOption> d = new ComboBox<>();
            d.setItems(options);
            d.setItemLabelGenerator(DeckOption::name);
            d.setPlaceholder("Deck");
            d.setAriaLabel("Deck of player " + (i + 1));
            if (!begin.isEmpty()) {
                d.setValue(begin.get(i % begin.size()));
            }
            ComboBox<Who> w = new ComboBox<>();
            w.setItems(all);
            w.setItemLabelGenerator(Who::label);
            w.setAriaLabel("Who is player " + (i + 1));
            w.setValue(RULES);
            int at = i;
            w.addValueChangeListener(e -> {
                if (e.getValue() == null) {
                    w.setValue(RULES);
                } else if (e.getValue().once()) { // you, and a player with a name, take part once
                    for (int k = 0; k < who.size(); k++) {
                        if (k != at && e.getValue().equals(who.get(k).getValue())) {
                            who.get(k).setValue(RULES);
                        }
                    }
                }
                showRows();
            });
            decks.add(d);
            who.add(w);
        }
        rows.addClassName("tournament-players");
        cost.addClassName("tournament-cost");
        cost.add(costs, agreed);

        invited.addClassName("deck-facts");
        others.addClassName("tournament-others");
        start.addThemeVariants(ButtonVariant.PRIMARY);
        Anchor back = new Anchor("tournaments", "All tournaments");
        back.getElement().setAttribute("router-link", true);
        add(title, first, size, second, new H3("Players"), rows, others, cost, row(start, back));
        showRows();
    }

    private static IntegerField number(String label, int least, int most, int value) {
        IntegerField f = new IntegerField(label);
        f.setMin(least);
        f.setMax(most);
        f.setValue(value);
        f.setStepButtonsVisible(true);
        f.setWidth("11em");
        return f;
    }

    private static HorizontalLayout row(com.vaadin.flow.component.Component... of) {
        HorizontalLayout h = new HorizontalLayout(of);
        h.setWrap(true);
        h.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        return h;
    }

    private int count() {
        return Seatings.players(number.getValue() == null ? Seatings.LEAST : number.getValue());
    }

    private void showRows() {
        rows.removeAll();
        for (int i = 0; i < count(); i++) {
            Span n = new Span(String.valueOf(i + 1));
            n.addClassName("tournament-number");
            boolean other = OTHER.equals(who.get(i).getValue());
            Span own = new Span("chooses a deck");
            own.addClassName("deck-facts");
            Div row = new Div(n, other ? own : decks.get(i), who.get(i));
            row.addClassName("tournament-player");
            rows.add(row);
        }
        others.setVisible(together());
        start.setText(together() ? "Make the link" : "Start");
        showSize();
        showCost();
    }

    private boolean together() {
        return who.stream().limit(count()).anyMatch(w -> OTHER.equals(w.getValue()));
    }

    private void showSize() {
        int n = count();
        int r = rounds.getValue() == null ? Event.ROUNDS : Math.clamp(rounds.getValue(), Event.LEAST_ROUNDS, Event.MOST_ROUNDS);
        List<Integer> tables = Seatings.tables(n);
        String at = Stream.of(5, 4).filter(tables::contains).map(s -> tables.stream().filter(s::equals).count() + " of " + (s == 5 ? "five" : "four")).collect(Collectors.joining(" and "));
        Event.Plan plan = new Event.Plan(n, r, Event.LIMIT, 1);
        size.setText((number.getValue() != null && number.getValue() != n ? number.getValue() + " can\u2019t be divided into tables of five and four, so " + n + " take part. " : "")
                + "Tables: " + at + ". " + plan.games() + " games" + (plan.hasFinal() ? " with the final." : "; with fewer than " + Event.FINAL_FROM + " players there is no final, the rounds decide."));
    }

    /** A tournament with models costs their user something: how much, before it starts. */
    private void showCost() {
        List<Who> models = who.stream().limit(count()).map(ComboBox::getValue).filter(w -> w != null && w.bot != null && w.bot.model()).toList();
        cost.setVisible(!models.isEmpty());
        agreed.setValue(false);
        if (models.isEmpty()) {
            return;
        }
        int r = rounds.getValue() == null ? Event.ROUNDS : rounds.getValue();
        boolean last = count() >= Event.FINAL_FROM;
        String names = models.stream().map(w -> w.named.getName()).collect(Collectors.joining(", "));
        costs.setText(names + (models.size() == 1 ? " is played by a language model, in " : " are played by language models, each in ") + r + " games" + (last ? " and perhaps the final" : "")
                + ": " + models.size() * r + (last ? " to " + (models.size() * r + Math.min(models.size(), Event.FINALISTS)) : "") + " seats in all. In a game a model is asked about 200 times for each of its seats, which takes "
                + "ten minutes or more, and all of it counts against your allowance. The games with models are played one after the other.");
    }

    private void deal() {
        List<DeckOption> of = new ArrayList<>(field.getValue());
        if (of.isEmpty()) {
            Notification.show("Choose the decks of the tournament first.", 5000, Notification.Position.MIDDLE);
            return;
        }
        for (int i = 0; i < count(); i++) {
            decks.get(i).setValue(of.get(i % of.size()));
            if (!who.get(i).getValue().once() && !OTHER.equals(who.get(i).getValue())) {
                who.get(i).setValue(bots.getValue());
            }
        }
    }

    private void start() {
        if (Stream.of(number, rounds, limit).anyMatch(f -> f.getValue() == null || f.isInvalid())) {
            Notification.show("Look at the numbers above: one of them is missing or too large.", 5000, Notification.Position.MIDDLE);
            return;
        }
        if (cost.isVisible() && !agreed.getValue()) {
            Notification.show("Models take part: tick \u201c" + agreed.getLabel() + "\u201d first.", 6000, Notification.Position.MIDDLE);
            return;
        }
        TournamentsView.run("started", () -> {
            List<Entry> all = new ArrayList<>();
            if (together()) {
                String mine = null;
                int places = 0;
                for (int i = 0; i < count(); i++) {
                    Who w = who.get(i).getValue();
                    String d = decks.get(i).getValue() == null ? null : shelf.origin(decks.get(i).getValue()).deck();
                    if (YOU.equals(w)) {
                        mine = d;
                        places++;
                    } else if (w.other) {
                        places++;
                    } else {
                        all.add(new Entry(d, w.bot, w.id()));
                    }
                }
                if (who.stream().limit(count()).noneMatch(w -> YOU.equals(w.getValue()))) {
                    throw new IllegalArgumentException("Take one of the seats yourself.");
                }
                UI.getCurrent().navigate("tournaments/" + signups.open(new Signups.Request(name.getValue(), mine, places, all, rounds.getValue(), limit.getValue(), draft.getValue(), times.value())));
                return;
            }
            for (int i = 0; i < count(); i++) {
                DeckOption d = decks.get(i).getValue();
                Who w = who.get(i).getValue();
                all.add(new Entry(d == null ? null : shelf.origin(d).deck(), w.bot, w.id()));
            }
            StoredTournament t = tournaments.start(new Request(name.getValue(), all, rounds.getValue(), limit.getValue(), draft.getValue(), ThreadLocalRandom.current().nextLong(1, 1_000_000_000)));
            UI.getCurrent().navigate("tournaments/" + t.getUuid());
        });
    }
}
