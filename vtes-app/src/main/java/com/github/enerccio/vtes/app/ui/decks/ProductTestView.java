package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.producttests.ProductTests;
import com.github.enerccio.vtes.app.producttests.ProductTests.Shown;
import com.github.enerccio.vtes.app.producttests.StoredProductTest;
import com.github.enerccio.vtes.app.producttests.StoredProductTest.State;
import com.github.enerccio.vtes.bots.draft.ProductReport;
import com.github.enerccio.vtes.bots.draft.ProductReport.CardLine;
import com.github.enerccio.vtes.bots.draft.ProductReport.Difference;
import com.github.enerccio.vtes.bots.draft.ProductReport.Group;
import com.github.enerccio.vtes.bots.draft.ProductReport.Verdict;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.tabs.TabSheetVariant;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.function.ValueProvider;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

/** The test of a cube or of boosters: how far it is, what it found, the drafts themselves, and the comparison with another test. */
@Configurable(preConstruction = true)
public class ProductTestView extends VerticalLayout {

    /** How many names a sentence has at most. */
    private static final int NAMES = 10;

    /** Which cards are shown. */
    private enum Which {
        ALL("All cards", c -> true),
        CLEAR("Clearly better or worse", c -> c.score().verdict() == Verdict.BETTER || c.score().verdict() == Verdict.WORSE),
        LEFT("Hardly ever in a deck", c -> c.decked() * 10 < c.opened()),
        IDLE("In decks, but seldom played", c -> c.score().with() >= ProductReport.LEAST && c.played() < 0.2);

        private final String label;
        private final Predicate<CardLine> has;

        Which(String label, Predicate<CardLine> has) {
            this.label = label;
            this.has = has;
        }
    }

    @Autowired
    private ProductTests tests;

    @Autowired
    private CustomCards customs;

    private final H2 title = new H2();
    private final Span facts = new Span();
    private final Span now = new Span();
    private final Span problem = new Span();
    private final ProgressBar bar = new ProgressBar();
    private final Anchor back = new Anchor("products", "The product");
    private final Button stop = new Button("Stop", VaadinIcon.STOP.create(), e -> run("stopped", () -> tests.stop(this.id)));
    private final Button carryOn = new Button("Carry on", VaadinIcon.FORWARD.create(), e -> run("carried on", () -> tests.carryOn(this.id, 0)));
    private final Button more = new Button("More drafts", VaadinIcon.PLUS.create(), e -> more());
    private final Button delete = new Button("Delete", VaadinIcon.TRASH.create(), e -> delete());
    private final Div summary = new Div();
    private final Div groups = new Div();
    private final Grid<CardLine> cards = new Grid<>();
    private final Div explained = new Div();
    private final Select<Which> which = new Select<>();
    private final TextField search = new TextField();
    private final TestDrafts drafts = new TestDrafts();
    private final TestChanges changes = new TestChanges();
    private TabSheet tabs;
    private String id;
    private Shown shown;
    private ProductReport report;
    private CardRegistry registry;
    private Registration listening;

    public ProductTestView() {
        setSizeFull();
        addClassNames("product-page", "test-page");
        title.addClassName("deck-name");
        facts.addClassName("deck-facts");
        problem.addClassName("deck-problem");
        bar.setMaxWidth("40em");
        back.getElement().setAttribute("router-link", true);
        stop.setTooltipText("The drafts being played are given up, those that are over stay; it can be carried on");
        more.setTooltipText("Goes on with further drafts: the more there are, the smaller the differences that show");
        delete.addThemeVariants(ButtonVariant.TERTIARY);
        HorizontalLayout buttons = new HorizontalLayout(stop, carryOn, more, delete, back);
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        summary.addClassNames("test-summary");
        groups.addClassNames("test-groups");
        grid();
        which.setItems(Which.values());
        which.setItemLabelGenerator(w -> w.label);
        which.setValue(Which.ALL);
        which.setAriaLabel("Which cards");
        which.addValueChangeListener(e -> filter());
        search.setPlaceholder("Name");
        search.setClearButtonVisible(true);
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> filter());
        explained.addClassName("deck-facts");
        Div tools = new Div(search, which, new Button("What the numbers mean", VaadinIcon.QUESTION_CIRCLE.create(), e -> explain()));
        tools.addClassName("set-about");
        Div all = new Div(tools, explained, cards);
        all.addClassName("test-cards");
        tabs = new TabSheet();
        tabs.addClassName("product-tabs");
        tabs.addThemeVariants(TabSheetVariant.NO_PADDING);
        tabs.setSizeFull();
        tabs.add("In short", summary);
        tabs.add("Cards", all);
        tabs.add("Clans and Disciplines", groups);
        tabs.add("Drafts", drafts);
        tabs.add("Compare", changes);
        tabs.addSelectedChangeListener(e -> refreshShown());
        add(title, facts, buttons, now, bar, problem, tabs);
        expand(tabs);
    }

    public void show(String id) {
        this.id = id;
        report = null;
        again();
    }

    private void run(String what, ProductsView.Work work) {
        ProductsView.run(what, work);
        again();
    }

    private void again() {
        if (id == null) {
            return;
        }
        Shown[] found = new Shown[1];
        ProductsView.run("read", () -> found[0] = tests.look(id));
        shown = found[0];
        getChildren().filter(c -> c != title && c != now).forEach(c -> c.setVisible(shown != null));
        if (shown == null) {
            title.setText("No such test");
            now.setText("It is not there any more, or it is another user's.");
            return;
        }
        StoredProductTest t = shown.stored();
        if (registry == null) {
            registry = customs.of(t.sheet().cards()).withDraft();
        }
        title.setText("Test of " + t.getName());
        var setup = t.sheet().setup();
        facts.setText(TestsPanel.facts(setup) + " \u00b7 " + setup.rounds() + " rounds" + (setup.players() >= 8 ? " and a final" : "") + ", at most " + setup.limit() + " rounds a game \u00b7 begun " + TestsPanel.date(t));
        String state = TestsPanel.state(shown);
        now.setText(Character.toUpperCase(state.charAt(0)) + state.substring(1) + ".");
        boolean running = t.getState() == State.RUNNING;
        bar.setVisible(running);
        bar.setValue(Math.min(1, (double) shown.done() / t.getRuns()));
        problem.setText(t.getProblem() == null || running ? "" : t.getProblem());
        problem.setVisible(!problem.getText().isEmpty());
        stop.setVisible(running);
        carryOn.setVisible(t.getState() == State.STOPPED);
        more.setVisible(t.getState() == State.FINISHED && t.getRuns() < ProductTests.MOST_RUNS);
        back.setHref(ProductsView.address(t.getProduct()));
        if (report == null || shown.report() == null || report.runs() != shown.report().runs()) {
            report = shown.report();
            fill();
        }
        refreshShown();
    }

    private void refreshShown() {
        if (shown == null) {
            return;
        }
        Component c = tabs.getComponent(tabs.getSelectedTab());
        if (c == drafts) {
            drafts.show(shown, registry);
        } else if (c == changes) {
            changes.show(shown, registry);
        }
    }

    // ---- in short ---------------------------------------------------------------------------------------------------

    private void fill() {
        summary.removeAll();
        groups.removeAll();
        if (report == null) {
            summary.add(new Div("Nothing to tell yet: the report begins with the first draft that is over."));
            cards.setItems(List.of());
            explained.setText("");
            return;
        }
        inShort();
        groups.add(new Div("A deck counts for a clan when at least a third of its crypt is of that clan, for a Discipline when at least half of its crypt has it. "
                + "The score is that of these decks against all others, in victory points a game."), table("Clan", report.clans()), table("Discipline", report.disciplines()));
        filter();
    }

    private void inShort() {
        ProductReport.Whole w = report.whole();
        Div tiles = new Div(TrialResult.tile(percent(w.few().value()), points(w.few()), "of the decks are short of cards they can play",
                        String.format(Locale.ROOT, "%.1f cards nobody in the deck can play, of %d", w.unusable().value(), w.library())),
                TrialResult.tile(number(w.rounds()), margin(w.rounds()), "rounds of the table in a game", w.recursions() == 0 ? "" : "each could shuffle the ash heap back " + (w.recursions() == 1 ? "once" : w.recursions() + " times")),
                TrialResult.tile(number(w.ousts()), margin(w.ousts()), "Methuselahs ousted in a game", ""),
                TrialResult.tile(percent(w.time().value()), points(w.time()), "of the games ended by the time limit", ""));
        tiles.addClassName("trial-tiles");
        summary.add(tiles);
        if (w.vampires().value() > 0) {
            summary.add(problem(percent(w.vampires().value()) + " of the decks had fewer than the " + w.crypt() + " crypt cards they need."));
        }
        if (w.broken() > 0) {
            summary.add(problem(w.broken() + (w.broken() == 1 ? " game was" : " games were") + " stopped by an error and counted as it stood."));
        }
        names("Cards that clearly helped their decks", report.cards(), c -> c.score().verdict() == Verdict.BETTER, Comparator.comparingDouble((CardLine c) -> -c.score().low()));
        names("Cards that clearly did their decks no good", report.cards(), c -> c.score().verdict() == Verdict.WORSE, Comparator.comparingDouble((CardLine c) -> c.score().high()));
        names("Cards that nearly nobody put in a deck", report.cards(), c -> c.opened() >= ProductReport.LEAST && c.decked() * 20 < c.opened(), Comparator.comparingDouble((CardLine c) -> -c.place()));
        List<String> few = report.disciplines().stream().filter(g -> g.few() && g.decks() >= ProductReport.LEAST)
                .map(g -> g.name() + String.format(Locale.ROOT, " (%.1f cards)", g.cards())).toList();
        if (!few.isEmpty()) {
            sentence("Disciplines whose decks find too few cards for them", String.join(", ", few));
        }
        boolean none = report.cards().stream().noneMatch(Which.CLEAR.has);
        summary.add(note((none ? "No card stands out clearly yet. " : "") + report.tested() + " of " + report.cards().size() + " cards were in decks often enough to be judged. "
                + "With so many cards some look good or bad by luck alone; \u201cclearly\u201d is said only of differences that are too large for that, and about one in twenty of these is luck all the same."));
        summary.add(note("This is how the cards fare in the hands of the bots. They are good at telling cards nobody can use, clans without support and cards that are far too strong. A card that needs a plan, a deal at the table "
                + "or a combination of cards is worth more to a person than it is here."));
    }

    private void names(String what, List<CardLine> of, Predicate<CardLine> which, Comparator<CardLine> order) {
        List<CardLine> all = of.stream().filter(which).sorted(order).toList();
        if (all.isEmpty()) {
            return;
        }
        Div list = new Div();
        list.addClassName("test-names");
        all.stream().limit(NAMES).forEach(c -> list.add(card(c.card(), registry)));
        if (all.size() > NAMES) {
            list.add(new Span("and " + (all.size() - NAMES) + " more"));
        }
        summary.add(new H3(what), list);
    }

    private void sentence(String what, String text) {
        summary.add(new H3(what), new Div(text));
    }

    private static Div note(String text) {
        Div d = new Div(text);
        d.addClassName("test-note");
        return d;
    }

    private static Div problem(String text) {
        Div d = new Div(text);
        d.addClassName("deck-problem");
        return d;
    }

    /** A card's name that shows the card. */
    static Button card(int id, CardRegistry registry) {
        Button b = new Button(name(id, registry), e -> look(id, registry));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        b.addClassName("test-card");
        return b;
    }

    static String name(int id, CardRegistry registry) {
        return registry.find(id).map(CardPanel::name).orElse("Card " + id);
    }

    private static void look(int id, CardRegistry registry) {
        registry.find(id).ifPresent(p -> {
            CardPanel card = new CardPanel();
            card.show(p);
            Dialog look = new Dialog();
            look.setHeaderTitle(CardPanel.name(p));
            look.setWidth("min(26em, 95vw)");
            look.add(card);
            look.getFooter().add(new Button("Close", x -> look.close()));
            look.open();
        });
    }

    static String percent(double part) {
        return Math.round(100 * part) + "%";
    }

    private static String number(ProductReport.Average a) {
        return String.format(Locale.ROOT, "%.1f", a.value());
    }

    /** How far off it may be; nothing when that is too little to show, or for a single draft. */
    private static String points(ProductReport.Average a) {
        return a.margin() < 0.005 ? "" : "\u00b1 " + percent(a.margin());
    }

    private static String margin(ProductReport.Average a) {
        if (a.margin() < 0.05) {
            return "";
        }
        return String.format(Locale.ROOT, "\u00b1 %.1f", a.margin());
    }

    static String signed(double x) {
        return String.format(Locale.ROOT, "%+.2f", x).replace('-', '\u2212');
    }

    // ---- the cards --------------------------------------------------------------------------------------------------

    private void grid() {
        cards.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.WRAP_CELL_CONTENT, GridVariant.NO_BORDER);
        cards.addComponentColumn(c -> card(c.card(), registry)).setHeader("Card").setComparator(Comparator.comparing(c -> name(c.card(), registry))).setWidth("8.5em").setFlexGrow(1).setFrozen(true);
        Grid.Column<CardLine> score = cards.addComponentColumn(c -> score(c.score())).setHeader("Score with it").setComparator(BY_SCORE).setWidth("12em").setFlexGrow(0);
        column("Picked", c -> String.format(Locale.ROOT, "%.1f", c.place()), CardLine::place, "As which card of its booster it was taken on average: 1 is the first pick", "6.5em");
        column("In decks", c -> percent((double) c.decked() / c.opened()), c -> (double) c.decked() / c.opened(), "How many of the copies that were opened got into a deck", "7em");
        column("Played", c -> c.score().with() == 0 ? "" : percent(c.played()), CardLine::played, "In how many of their games those who had it in the deck played it; for a vampire: brought it out", "6.5em");
        cards.sort(List.of(new GridSortOrder<>(score, SortDirection.DESCENDING)));
        cards.setSizeFull();
    }

    /** What is unknown last; the others by what is at least likely, so that a wild guess is not at the top. */
    private static final Comparator<CardLine> BY_SCORE = Comparator.comparingDouble(c -> c.score().verdict() == Verdict.UNKNOWN ? -1000
            : c.score().value() > 0 ? Math.max(0, c.score().low()) + c.score().value() / 1000 : Math.min(0, c.score().high()) + c.score().value() / 1000);

    private void column(String name, Function<CardLine, String> text, ValueProvider<CardLine, Double> by, String tip, String width) {
        Span head = new Span(name);
        head.setTitle(tip);
        cards.addColumn(text::apply).setHeader(head).setComparator(by).setTextAlign(ColumnTextAlign.END).setWidth(width).setFlexGrow(0);
    }

    /** A difference in words and as a line from its lowest likely value to the highest, against the middle, which is none. */
    static Component score(Difference d) {
        Div all = new Div();
        all.addClassNames("test-score", "test-" + d.verdict().name().toLowerCase(Locale.ROOT));
        if (d.verdict() == Verdict.UNKNOWN) {
            all.add(new Span("too few games"));
            return all;
        }
        all.add(new Span(signed(d.value())), line(d.low(), d.value(), d.high()), new Span(switch (d.verdict()) {
            case BETTER -> "better";
            case WORSE -> "worse";
            default -> "";
        }));
        all.setTitle("Most likely " + signed(d.low()) + " to " + signed(d.high()) + " victory points a game: " + d.with() + " decks with it, " + d.without() + " players without it"
                + (d.verdict() == Verdict.UNCLEAR ? ". May well be luck" : ""));
        return all;
    }

    /** The line ends at this many points to either side. */
    private static final double WIDE = 0.6;

    static Div line(double low, double value, double high) {
        Div range = new Div();
        range.addClassName("test-range");
        range.getStyle().setLeft(at(low)).setWidth((part(high) - part(low)) + "%");
        Div dot = new Div();
        dot.addClassName("test-dot");
        dot.getStyle().setLeft(at(value));
        Div line = new Div(range, dot);
        line.addClassName("test-line");
        return line;
    }

    private static double part(double x) {
        return (Math.clamp(x / WIDE, -1, 1) + 1) * 50;
    }

    private static String at(double x) {
        return part(x) + "%";
    }

    private void filter() {
        if (report == null) {
            return;
        }
        String part = search.getValue().strip().toLowerCase(Locale.ROOT);
        cards.setItems(report.cards().stream().filter(which.getValue().has).filter(c -> name(c.card(), registry).toLowerCase(Locale.ROOT).contains(part)).toList());
        explained.setText("Victory points a game of the decks with the card, against players who saw it and don\u2019t have it in theirs. The line shows where the true value most likely lies; where it crosses the middle, it may be luck.");
    }

    private static void explain() {
        Dialog d = new Dialog("What the numbers mean");
        d.setWidth("min(40em, 95vw)");
        for (String[] s : new String[][]{
                {"Picked", "As which card of its booster it was taken on average. 1 would be: always the first. A low number says that the bots wanted it, not that it is good."},
                {"In decks", "How many of the copies that were opened got into a deck. A card that is seldom in one asks for something few have, or the bots think little of it."},
                {"Played", "In how many of their games those who had it in the deck played it. For a crypt card: in how many it came out."},
                {"Score with it", "The victory points a game of the decks that have it, against those of players who saw it in the draft and don\u2019t have it in their deck. +0.20 means that these decks did better by a fifth of a victory point "
                        + "a game; an average seat gets a little less than one. Good decks lift all of their cards, so a card also profits from the company it is in."},
                {"The line", "The dot is what was measured, the line where the true value lies in 19 of 20 cases. A long line means few games: \u201cMore drafts\u201d makes it shorter."},
                {"Better, worse", "Said only when the difference is too large for luck, taking into account how many cards were looked at. About one in twenty of these is luck all the same."},
                {"Too few games", "Fewer than " + ProductReport.LEAST + " players had it in a deck, or fewer than " + ProductReport.LEAST + " saw it and went without."},
                {"Fancy", "In each draft some players take cards more by fancy than by judgement, so that every card gets into a deck now and then. They are compared with each other, not with the rest."}}) {
            d.add(new H3(s[0]), new Div(s[1]));
        }
        d.getFooter().add(new Button("Close", e -> d.close()));
        d.open();
    }

    // ---- clans and Disciplines --------------------------------------------------------------------------------------

    private static Div table(String what, List<Group> of) {
        Div t = new Div();
        t.addClassName("test-table");
        for (String h : List.of(what, "Decks", "Cards for it", "Score")) {
            Span s = new Span(h);
            s.addClassName("test-head");
            t.add(s);
        }
        for (Group g : of) {
            Span cards = new Span(String.format(Locale.ROOT, "%.1f", g.cards()));
            if (g.few() && g.decks() >= ProductReport.LEAST) {
                cards.addClassName("deck-problem");
                cards.setTitle("Too few: less than one card in ten of these decks is for it");
                cards.setText(cards.getText() + " \u2013 few");
            } else {
                cards.setTitle("Library cards in such a deck that ask for it and can be played");
            }
            Span decks = new Span(percent(g.part()));
            decks.setTitle(g.decks() + (g.decks() == 1 ? " deck" : " decks"));
            t.add(new Span(g.name()), decks, cards, score(g.score()));
        }
        return t;
    }

    // ---- what its user does -----------------------------------------------------------------------------------------

    private void more() {
        IntegerField n = new IntegerField("Drafts in all");
        n.setMin(shown.stored().getRuns() + 1);
        n.setMax(ProductTests.MOST_RUNS);
        n.setValue(Math.min(ProductTests.MOST_RUNS, shown.stored().getRuns() * 2));
        n.setStepButtonsVisible(true);
        Dialog d = new Dialog("More drafts");
        d.add(n);
        Button ok = new Button("Go on", e -> {
            if (!n.isEmpty() && !n.isInvalid()) {
                d.close();
                run("carried on", () -> tests.carryOn(id, n.getValue()));
            }
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }

    private void delete() {
        ConfirmDialog d = new ConfirmDialog("Delete the test?", "Its report and its drafts are removed for good.", "Delete", e -> ProductsView.run("deleted", () -> {
            String product = shown.stored().getProduct();
            tests.remove(id);
            UI.getCurrent().navigate(ProductsView.address(product));
        }));
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        listening = TestsPanel.follow(tests, event.getUI(), this::again);
        again();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }
}
