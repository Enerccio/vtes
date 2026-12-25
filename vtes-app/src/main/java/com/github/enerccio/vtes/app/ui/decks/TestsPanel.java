package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.producttests.ProductTests;
import com.github.enerccio.vtes.app.producttests.ProductTests.Shown;
import com.github.enerccio.vtes.app.producttests.StoredProductTest;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.draft.ProductRuns;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.Seatings;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.github.enerccio.vtes.engine.draft.Product;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.IntStream;

/** Lets bots draft a product and play with the decks, many times over; and the user's tests of it. */
@Configurable(preConstruction = true)
class TestsPanel extends Div {

    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final List<Integer> PLAYERS = IntStream.rangeClosed(Seatings.LEAST, Seatings.MOST).filter(n -> Seatings.players(n) == n).boxed().toList();

    @Autowired
    private ProductTests tests;

    private final Select<Integer> players = new Select<>();
    private final IntegerField each = number("Boosters each", 7, 1, 30);
    private final IntegerField runs = number("Drafts", 100, 1, ProductTests.MOST_RUNS);
    private final IntegerField rounds = number("Rounds", Event.ROUNDS, Event.LEAST_ROUNDS, Event.MOST_ROUNDS);
    private final IntegerField limit = number("Longest game, in rounds", Event.LIMIT, 3, 30);
    private final Select<DeckTrial.Bot> bot = new Select<>();
    private final Checkbox draft = new Checkbox("Draft effects are used", true);
    private final IntegerField seed = number("Number of the first boosters", 1, 1, 999_999_999);
    private final Button start = new Button("Test it", VaadinIcon.PLAY.create(), e -> start());
    private final Div says = new Div();
    private final Div earlier = new Div();
    private String product;
    private ProductPlan plan;
    private CardStock stock;
    private Registration listening;

    TestsPanel() {
        addClassNames("product-checks", "product-tests");
        players.setLabel("Players");
        players.setItems(PLAYERS);
        players.setValue(10);
        players.setWidth("6em");
        bot.setLabel("Played by");
        bot.setItems(DeckTrial.Bot.values());
        bot.setItemLabelGenerator(TrialPanel::name);
        bot.setValue(DeckTrial.Bot.RULES);
        bot.setWidth("11em");
        seed.setStepButtonsVisible(false);
        Tooltip.forComponent(seed).setText("Two tests with the same number open the same boosters as far as the product is the same, so that two versions of it can be compared with less chance in it");
        Tooltip.forComponent(draft).setText("The additional text for limited play that some cards have");
        Tooltip.forComponent(runs).setText("Each is a draft with decks and a whole tournament. The more there are, the smaller the differences that show");
        List.of(players, bot).forEach(f -> f.addValueChangeListener(e -> says()));
        List.of(each, runs, rounds, limit).forEach(f -> f.addValueChangeListener(e -> says()));
        start.addThemeVariants(ButtonVariant.PRIMARY);
        Div first = new Div(players, each, runs, start);
        first.addClassName("set-about");
        Div second = new Div(rounds, limit, bot, seed, draft);
        second.addClassName("set-about");
        Details more = new Details("More settings", second);
        says.addClassName("deck-facts");
        Span about = new Span("Computer players draft it, build decks and play a tournament with them, again and again, while you do something else. "
                + "The report says which cards are taken and played, which ones help their decks, which clans and Disciplines find too few cards, and how the games go.");
        about.addClassName("deck-facts");
        earlier.addClassName("product-tests-list");
        add(about, first, says, more, new Div(new H3("Your tests of it"), earlier));
    }

    private static IntegerField number(String label, int value, int least, int most) {
        IntegerField f = new IntegerField(label);
        f.setMin(least);
        f.setMax(most);
        f.setValue(value);
        f.setStepButtonsVisible(true);
        f.setWidth("8.5em");
        return f;
    }

    void show(String product, ProductPlan plan, CardStock stock) {
        boolean other = !product.equals(this.product);
        this.product = product;
        this.plan = plan;
        this.stock = stock;
        if (other && plan.problems(stock).isEmpty()) {
            Product p = plan.product("", stock);
            int usual = Math.max(1, Math.round(77f / p.size()));
            if (p.most() / players.getValue() < usual) {
                players.setValue(Seatings.LEAST); // a small cube: rather decks of the usual size for few
            }
            each.setValue(Math.clamp(p.most() / players.getValue(), 1, usual));
        }
        says();
        load();
    }

    /** What a test with these settings is. */
    private void says() {
        if (plan == null) {
            return;
        }
        List<String> problems = plan.problems(stock);
        String text;
        boolean good = false;
        if (!problems.isEmpty()) {
            text = String.join(" ", problems);
        } else if (List.of(each, runs, rounds, limit).stream().anyMatch(f -> f.isEmpty() || f.isInvalid())) {
            text = "";
        } else {
            Product p = plan.product("", stock);
            int needed = players.getValue() * each.getValue();
            LimitedRules r = LimitedRules.of(each.getValue() * p.size());
            good = needed <= p.most();
            int games = new Event.Plan(players.getValue(), rounds.getValue(), limit.getValue(), 1).games() * runs.getValue();
            text = good ? "Decks of " + r.crypt() + " crypt and " + r.library() + " library cards" + (r.recursions() == 0 ? "" : ", the ash heap shuffled back " + (r.recursions() == 1 ? "once" : r.recursions() + " times"))
                    + ". " + games + " games: " + time(tests.seconds(games, bot.getValue())) + " when nothing else is being played."
                    : "There are cards for " + p.most() + " boosters: " + players.getValue() + " players can open " + p.most() / players.getValue() + " each.";
        }
        says.setText(text);
        start.setEnabled(good);
    }

    static String time(double seconds) {
        return seconds < 50 ? "less than a minute" : seconds < 90 ? "about a minute" : seconds < 5400 ? "about " + Math.round(seconds / 60) + " minutes" : "about " + Math.round(seconds / 3600) + " hours";
    }

    private void start() {
        ProductsView.run("tested", () -> {
            StoredProductTest t = tests.start(new ProductTests.Request(product, runs.getValue(),
                    new ProductRuns.Setup(players.getValue(), each.getValue(), rounds.getValue(), limit.getValue(), draft.getValue(), bot.getValue(), seed.isEmpty() ? 1 : seed.getValue())));
            UI.getCurrent().navigate("product-tests/" + t.getUuid());
        });
    }

    private void load() {
        if (product == null) {
            return;
        }
        earlier.removeAll();
        ProductsView.run("read", () -> {
            List<Shown> all = tests.of(product);
            all.forEach(s -> earlier.add(line(s)));
            if (all.isEmpty()) {
                earlier.add(new Span("None yet."));
            }
        });
    }

    static Div line(Shown s) {
        StoredProductTest t = s.stored();
        Anchor a = new Anchor("product-tests/" + t.getUuid(), date(t));
        a.getElement().setAttribute("router-link", true);
        Span facts = new Span(facts(t.sheet().setup()) + " \u00b7 " + state(s));
        facts.addClassName("deck-facts");
        return new Div(a, facts);
    }

    static String date(StoredProductTest t) {
        return TIME.format(t.getCreation().toInstant().atZone(ZoneId.systemDefault()));
    }

    static String facts(ProductRuns.Setup s) {
        return s.players() + " players, " + s.each() + (s.each() == 1 ? " booster" : " boosters") + " each" + (s.draft() ? "" : ", without draft effects") + (s.bot() == DeckTrial.Bot.RULES ? "" : ", " + TrialPanel.name(s.bot()).toLowerCase(java.util.Locale.ROOT));
    }

    static String state(Shown s) {
        String of = s.done() + " of " + s.stored().getRuns() + " drafts";
        return switch (s.stored().getState()) {
            case FINISHED -> s.done() + (s.done() == 1 ? " draft" : " drafts");
            case STOPPED -> "stopped after " + of;
            case RUNNING -> (s.waiting() ? "waiting for another test, " : "") + of;
        };
    }

    static Registration follow(ProductTests tests, UI ui, Runnable again) {
        return tests.listen(() -> {
            try {
                ui.access(again::run);
            } catch (UIDetachedException e) {
                // the page is gone
            }
        });
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        listening = follow(tests, event.getUI(), this::load);
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }
}
