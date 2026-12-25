package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.drafts.Drafts.Entry;
import com.github.enerccio.vtes.app.drafts.Drafts.Request;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.products.Products.Shown;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.bots.event.Seatings;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.github.enerccio.vtes.engine.draft.Product;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Begins a draft, or makes one for several people: what is opened, how many players, and who the others are. */
@Configurable(preConstruction = true)
public class NewDraftView extends VerticalLayout {

    @Autowired
    private Drafts drafts;

    @Autowired
    private Products products;

    @Autowired
    private PlayerService computerPlayers;

    @Autowired
    private ClaudeAccess claude;

    private final TextField name = new TextField("Name");
    private final ComboBox<Shown> product = new ComboBox<>("Cube or boosters");
    private final Select<Integer> players = new Select<>();
    private final Select<Integer> people = new Select<>();
    private final Details more = new Details("More settings");
    private final Button start = new Button("", e -> start());
    private final IntegerField each = new IntegerField("Boosters each");
    private final Select<Integer> seconds = new Select<>();
    private final Select<Bot> bots = new Select<>();
    private final MultiSelectComboBox<ComputerPlayer> named = new MultiSelectComboBox<>("With these computer players");
    private final Checkbox effects = new Checkbox("Draft effects", true);
    private final IntegerField seed = new IntegerField("Number of the boosters");
    private final Div facts = new Div();

    public NewDraftView() {
        setWidthFull();
        addClassName("tournament-page");
        H2 title = new H2("New draft");
        title.addClassName("deck-name");
        name.setMaxLength(60);
        name.setValue("Draft of " + LocalDate.now());
        name.setWidth("18em");
        product.setWidth("22em");
        product.setItemLabelGenerator(s -> s.name() + (s.official() != null ? " (" + s.official().set().year() + ")" : s.mine() ? " \u00b7 yours" : " \u00b7 by " + s.owner()));
        DraftsView.run("prepared", () -> {
            List<Shown> all = Stream.of(products.own(), products.shared(), products.official()).flatMap(List::stream).toList();
            product.setItems(all);
            product.setValue(all.getFirst());
            boolean may = claude.allowed();
            named.setItems(Stream.concat(computerPlayers.own().stream(), computerPlayers.shared().stream()).filter(p -> may || p.getBot() != Bot.CLAUDE).toList());
        });
        players.setLabel("Players");
        players.setItems(Drafts.players());
        players.setValue(5);
        players.setWidth("7em");
        people.setLabel("People");
        people.setItemLabelGenerator(n -> n == 1 ? "You alone" : "You and " + (n - 1) + (n == 2 ? " other" : " others"));
        people.setWidth("11em");
        people.setTooltipText("The others need a login here: you get a link to send them. The boosters are opened when you begin.");
        people();
        people.addValueChangeListener(e -> show());
        each.setMin(1);
        each.setMax(Drafts.MOST_BOOSTERS);
        each.setValue(7);
        each.setStepButtonsVisible(true);
        each.setWidth("8em");
        seconds.setLabel("Time for a pick");
        seconds.setItems(0, 120, 90, 60, 40, 25, 15);
        seconds.setItemLabelGenerator(s -> s == 0 ? "No limit" : s + " seconds");
        seconds.setValue(0);
        seconds.setWidth("9em");
        seconds.setTooltipText("When it is up the card you have chosen is taken, or one a bot would take. It stands still while nobody has the page open; with several people it runs for all of them while one has.");
        bots.setLabel("The others are");
        bots.setItems(Bot.RULES, Bot.SEARCH, Bot.LOOKAHEAD);
        bots.setItemLabelGenerator(Bot::label);
        bots.setValue(Bot.RULES);
        bots.setWidth("11em");
        bots.setTooltipText("Who plays their decks. All computer players pick and build in the same way.");
        named.setItemLabelGenerator(p -> p.getName() + " \u00b7 " + p.getBot().label());
        named.setWidth("22em");
        named.setTooltipText("They play their decks themselves; a bot picks and builds for them, also for a model");
        named.setVisible(named.getListDataView().getItemCount() > 0);
        effects.setTooltipText("The effects printed for limited play can be used");
        seed.setPlaceholder("Any");
        seed.setMin(1);
        seed.setWidth("12em");
        seed.setTooltipText("The same number opens the same boosters of the same product again");
        product.addValueChangeListener(e -> show());
        players.addValueChangeListener(e -> {
            people();
            show();
        });
        each.addValueChangeListener(e -> show());
        more.add(row(seed));
        facts.addClassName("draft-facts");
        start.addThemeVariants(ButtonVariant.PRIMARY);
        Anchor back = new Anchor("drafts", "All drafts");
        back.getElement().setAttribute("router-link", true);
        add(title, row(product, players, people, each, seconds), row(bots, named), row(name, effects), facts, more, row(start, back));
        show();
    }

    /** @param id of the product to open, or null */
    public void choose(String id) {
        product.getListDataView().getItems().filter(s -> s.id().equals(id)).findFirst().ifPresent(product::setValue);
    }

    /** As many as there are players, and as many as there were before if that can be. */
    private void people() {
        int n = players.getValue();
        int was = people.getValue() == null ? 1 : people.getValue();
        people.setItems(IntStream.rangeClosed(1, n).boxed().toList());
        people.setValue(Math.min(was, n));
    }

    private static HorizontalLayout row(Component... of) {
        HorizontalLayout h = new HorizontalLayout(of);
        h.setWrap(true);
        h.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        return h;
    }

    private void show() {
        boolean several = people.getValue() != null && people.getValue() > 1;
        start.setText(several ? "Make the draft and its link" : "Open the boosters");
        start.setIcon((several ? VaadinIcon.USERS : VaadinIcon.PLAY_CIRCLE).create());
        more.setVisible(!several); // nobody may know the boosters before
        bots.setLabel(several ? "Bots on the other seats" : "The others are");
        facts.setText("");
        if (product.getValue() == null || each.getValue() == null || each.isInvalid()) {
            return;
        }
        try {
            Product p = products.product(product.getValue().id());
            int n = players.getValue();
            LimitedRules r = LimitedRules.of(each.getValue() * p.size());
            List<Integer> tables = Seatings.tables(n);
            facts.setText((n <= 5 ? "" : "You draft at " + tables.size() + " tables of " + tables.stream().distinct().map(String::valueOf).collect(Collectors.joining(" and ")) + ". ")
                    + "Each takes " + each.getValue() * p.size() + " cards and builds a deck of at least " + r.crypt() + " crypt and " + r.library() + " library cards"
                    + (r.recursions() == 0 ? "." : "; " + (r.recursions() == 1 ? "once" : r.recursions() + " times") + " in a game the ash heap can be shuffled into the library.")
                    + (n * each.getValue() > p.most() ? " There are cards for " + p.most() + " boosters only, and " + n * each.getValue() + " are needed." : ""));
        } catch (Exception e) {
            facts.setText(e.getMessage());
        }
    }

    private void start() {
        if (product.getValue() == null || each.getValue() == null || each.isInvalid() || seed.isInvalid()) {
            Notification.show("Choose what is opened, and how many boosters each opens.", 5000, Notification.Position.MIDDLE);
            return;
        }
        int persons = people.getValue();
        if (named.getValue().size() > players.getValue() - persons) {
            Notification.show("There are places for " + (players.getValue() - persons) + " computer players.", 5000, Notification.Position.MIDDLE);
            return;
        }
        DraftsView.run("begun", () -> {
            List<Entry> others = new ArrayList<>();
            named.getValue().forEach(p -> others.add(new Entry(null, p.getUuid())));
            while (others.size() < players.getValue() - persons) {
                others.add(new Entry(bots.getValue(), null));
            }
            long number = seed.getValue() == null ? ThreadLocalRandom.current().nextLong(1, 1_000_000_000) : seed.getValue();
            Request r = new Request(name.getValue(), product.getValue().id(), others, each.getValue(), seconds.getValue(), effects.getValue(), number);
            String id = (persons > 1 ? drafts.gather(r, persons, bots.getValue()) : drafts.start(r)).getUuid();
            UI.getCurrent().navigate("drafts/" + id);
        });
    }
}
