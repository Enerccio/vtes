package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.Tables.Entry;
import com.github.enerccio.vtes.app.tables.Tables.Request;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Sets up a table for a game with other people. */
@Configurable(preConstruction = true)
public class NewTableView extends VerticalLayout {

    /** Who gets a seat. */
    private record Who(String label, boolean you, boolean person, Bot bot, String named) {
    }

    private record Pace(String label, long millis) {
    }

    private record Clocks(String label, long decision, long reserve) {
    }

    private static final Who YOU = new Who("You", true, true, null, null);
    private static final Who OTHER = new Who("Another person", false, true, null, null);

    @Autowired
    private Tables tables;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private PlayerService players;

    @Autowired
    private ClaudeAccess claude;

    @Autowired
    private User user;

    private final TextField name = new TextField("Name");
    private final Select<Integer> seats = new Select<>();
    private final Select<Pace> pace = new Select<>();
    private final Select<Clocks> clock = new Select<>();
    private final Checkbox drawn = new Checkbox("Draw the order of the seats when the game begins", true);
    private final Checkbox effects = new Checkbox("Draft effects");
    private final Div rows = new Div();
    private final List<Select<Who>> who = new ArrayList<>();
    private final List<ComboBox<DeckOption>> decks = new ArrayList<>();

    public NewTableView() {
        setWidthFull();
        addClassName("tournament-page");
        H2 title = new H2("New table");
        title.addClassName("deck-name");
        name.setValue(user.getLogin() + "\u2019s table");
        name.setMaxLength(60);
        seats.setLabel("Seats");
        seats.setItems(2, 3, 4, 5);
        seats.setValue(5);
        seats.setWidth("6em");
        pace.setLabel("Time to react");
        pace.setItems(new Pace("short (2 s)", 2000), new Pace("normal (4 s)", 4000), new Pace("long (7 s)", 7000), new Pace("very long (12 s)", 12_000));
        pace.setItemLabelGenerator(Pace::label);
        pace.setValue(pace.getListDataView().getItem(1));
        pace.setTooltipText("After everything that happens the table rests so long, and who has a card for it can play it. It rests as long when nobody has one, so nobody learns anything from it; when all go on it is shorter");
        clock.setLabel("Time for a decision");
        clock.setItems(new Clocks("30 s, and 5 min in reserve", 30_000, 300_000), new Clocks("1 min, and 10 min in reserve", 60_000, 600_000), new Clocks("2 min, and 20 min in reserve", 120_000, 1_200_000),
                new Clocks("as long as one likes", 0, 0));
        clock.setItemLabelGenerator(Clocks::label);
        clock.setValue(clock.getListDataView().getItem(1));
        clock.setWidth("17em");
        clock.setTooltipText("The reserve is for the whole game. When both are used up the person passes, or a rule bot chooses what has to be chosen. The clock stands while nobody has the table open");
        effects.setTooltipText("The effects printed for limited play, on the cards from Third Edition to Heirs to the Blood");
        HorizontalLayout top = new HorizontalLayout(name, seats, pace, clock);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        List<Who> all = who();
        for (int i = 0; i < Tables.MOST; i++) {
            Select<Who> w = new Select<>();
            w.setItems(all);
            w.setItemLabelGenerator(Who::label);
            w.setAriaLabel("Who gets seat " + (i + 1));
            w.setValue(i == 0 ? YOU : i == 1 ? OTHER : all.get(2));
            w.setWidth("15em");
            ComboBox<DeckOption> d = TableSetup.decks(shelf);
            d.setAriaLabel("The deck of seat " + (i + 1));
            d.setPlaceholder("Choose a deck");
            int seat = i;
            w.addValueChangeListener(e -> {
                if (e.getValue() != null && (e.getValue().you || e.getValue().named != null)) { // they sit once
                    for (int k = 0; k < who.size(); k++) {
                        if (k != seat && e.getValue().equals(who.get(k).getValue())) {
                            who.get(k).setValue(e.getValue().you ? e.getOldValue() : all.get(2));
                        }
                    }
                }
                rows();
            });
            who.add(w);
            decks.add(d);
        }
        List<DeckOption> playable = decks.getFirst().getListDataView().getItems().toList();
        for (int i = 2; i < Tables.MOST && !playable.isEmpty(); i++) {
            decks.get(i).setValue(playable.get(Math.floorMod(playable.size() - i, playable.size())));
        }
        seats.addValueChangeListener(e -> rows());
        rows();
        Button open = new Button("Set up the table", VaadinIcon.CHECK.create(), e -> open());
        open.addThemeVariants(ButtonVariant.PRIMARY);
        Span then = new Span("Then you get the link for the others.");
        then.addClassName("deck-facts");
        HorizontalLayout end = new HorizontalLayout(open, then);
        end.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        end.setWrap(true);
        rows.addClassName("table-seats");
        add(title, top, new H3("Seats"), rows, drawn, effects, end);
    }

    private List<Who> who() {
        List<Who> out = new ArrayList<>(List.of(YOU, OTHER));
        for (Bot b : List.of(Bot.RULES, Bot.SEARCH, Bot.LOOKAHEAD)) {
            out.add(new Who(b.label(), false, false, b, null));
        }
        TablesWork.run("read", () -> {
            for (ComputerPlayer p : players.own()) {
                named(out, p, p.getName());
            }
            for (ComputerPlayer p : players.shared()) {
                named(out, p, p.getName() + " of " + p.getOwner().getLogin());
            }
        });
        return out;
    }

    private void named(List<Who> out, ComputerPlayer p, String label) {
        if (p.getBot() != Bot.CLAUDE || claude.allowed()) {
            out.add(new Who(label + " \u00b7 " + p.getBot().label(), false, false, p.getBot(), p.getUuid()));
        }
    }

    private void rows() {
        rows.removeAll();
        for (int i = 0; i < seats.getValue() && i < who.size(); i++) {
            Who w = who.get(i).getValue();
            Div row = new Div(new Span((i + 1) + "."), who.get(i));
            if (Objects.equals(w, OTHER)) {
                Span own = new Span("chooses a deck");
                own.addClassName("deck-facts");
                row.add(own);
            } else {
                row.add(decks.get(i));
            }
            rows.add(row);
        }
    }

    private void open() {
        List<Entry> all = new ArrayList<>();
        for (int i = 0; i < seats.getValue(); i++) {
            Who w = who.get(i).getValue();
            String deck = decks.get(i).getValue() == null ? null : TableSetup.id(decks.get(i).getValue());
            all.add(w.you ? Entry.mine(deck) : w.person ? Entry.free() : w.named != null ? Entry.named(w.named, deck) : Entry.bot(w.bot, deck));
        }
        TablesWork.run("set up", () -> UI.getCurrent().navigate("tables/" + tables.open(new Request(name.getValue(), all, drawn.getValue(), effects.getValue(),
                new Times(pace.getValue().millis, clock.getValue().decision, clock.getValue().reserve)))));
    }
}
