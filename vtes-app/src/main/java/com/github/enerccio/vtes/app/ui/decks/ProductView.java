package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.products.Contents;
import com.github.enerccio.vtes.app.products.ProductService;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.products.Products.Shown;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.tabs.TabSheetVariant;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.router.QueryParameters;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

/**
 * A cube, or boosters: its cards, what a booster is made of, whether it is enough for a table, boosters opened to look at, and tests by bots. Its maker changes it, and
 * every change is kept at once.
 */
@Configurable(preConstruction = true)
public class ProductView extends VerticalLayout {

    private static final int PAST = 100;

    @Autowired
    private Products products;

    @Autowired
    private ProductService service;

    private final H2 title = new H2();
    private final Span facts = new Span();
    private final Div about = new Div();
    private final Div news = new Div();
    private final Deque<Contents> past = new ArrayDeque<>();
    private Button undo;
    private Shown product;
    private Contents contents;
    private CardStock stock;
    private ProductCards cards;
    private SlotsPanel slots;
    private ProductChecks checks;
    private BoosterPanel boosters;
    private TestsPanel tests;
    private TabSheet tabs;

    public ProductView() {
        setSizeFull();
        addClassName("product-page");
        title.addClassName("deck-name");
        facts.addClassName("deck-facts");
        about.addClassName("deck-about");
        news.addClassName("deck-actions");
    }

    public void show(String id) {
        removeAll();
        past.clear();
        ProductsView.run("read", () -> {
            product = products.find(id);
            if (product == null) {
                add(new H2("There is no such cube or booster"), new Span("It was deleted, or it isn't shared with you."), new Anchor("products", "All cubes and boosters"));
                return;
            }
            contents = product.contents();
            stock = products.stock();
            build();
        });
    }

    private void build() throws Exception {
        boolean mine = product.mine();
        HorizontalLayout head = new HorizontalLayout(title, facts);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        head.setWrap(true);
        cards = new ProductCards(products, mine ? this::change : null);
        slots = new SlotsPanel(products.sets(), mine ? (plan, unknown) -> {
            List<String> lines = new java.util.ArrayList<>(contents.missing());
            lines.addAll(unknown);
            change(contents.with(plan).withMissing(lines));
        } : null);
        checks = new ProductChecks();
        boosters = new BoosterPanel();
        tests = new TestsPanel();
        tabs = new TabSheet();
        tabs.addClassName("product-tabs");
        tabs.addThemeVariants(TabSheetVariant.NO_PADDING);
        tabs.setSizeFull();
        tabs.add("Cards", cards);
        Tab booster = tabs.add("Booster", slots);
        tabs.add("Checks", checks);
        tabs.add("Open boosters", boosters);
        tabs.add("Test it", tests);
        tabs.addSelectedChangeListener(e -> refreshShown());
        add(head, buttons(), about, news, tabs);
        expand(tabs);
        refresh();
        if (mine && !contents.plan().slots().isEmpty()) {
            tabs.setSelectedTab(booster);
        }
    }

    private HorizontalLayout buttons() {
        HorizontalLayout b = new HorizontalLayout();
        Button draft = new Button("Draft it", VaadinIcon.PLAY_CIRCLE.create(),
                e -> UI.getCurrent().navigate("drafts/new", QueryParameters.of("product", product.id())));
        draft.addThemeVariants(ButtonVariant.PRIMARY);
        draft.setTooltipText("Open it with computer players, build a deck of what you take, and play it");
        b.add(draft);
        if (product.mine()) {
            undo = new Button("Undo", VaadinIcon.ARROW_BACKWARD.create(), e -> undo());
            Checkbox share = new Checkbox("Shared with everybody", product.shared());
            Tooltip.forComponent(share).setText("Every user of this app can see, copy and open it, with those of its cards that they may use");
            share.addValueChangeListener(e -> ProductsView.run("shared", () -> {
                service.share(product.id(), e.getValue());
                product = products.find(product.id());
                news();
            }));
            Button name = new Button("Name", VaadinIcon.EDIT.create(), e -> name());
            name.addThemeVariants(ButtonVariant.TERTIARY);
            b.add(undo, share, name);
        }
        Button copy = new Button(product.mine() ? "Copy" : "Copy to mine", VaadinIcon.COPY.create(), e -> ProductsView.run("copied", () -> {
            ProductsView.open(service.create(product.mine() ? product.name() + " (copy)" : product.name(), product.description(), contents).getUuid());
            Notification.show("This is the copy: it is yours to change.");
        }));
        copy.addThemeVariants(ButtonVariant.TERTIARY);
        b.add(copy, download("Export", ".json", "The whole of it, as a file that \u201cImport\u201d reads in any copy of this app",
                () -> contents.file(product.name(), product.description(), products.known(contents.named()))));
        if (!contents.plan().cards().isEmpty() || product.mine()) {
            b.add(download("As text", ".txt", "Its cards with their numbers, as a deck list",
                    () -> contents.cards(stock.registry()).text(product.name(), product.owner(), product.description(), products.known(contents.named()))));
        }
        if (product.mine()) {
            Button delete = new Button("Delete", VaadinIcon.TRASH.create(), e -> delete());
            delete.addThemeVariants(ButtonVariant.TERTIARY);
            b.add(delete);
        }
        b.add(new Anchor("products", "All cubes and boosters"));
        b.setWrap(true);
        b.addClassName("deck-buttons");
        b.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        return b;
    }

    private Anchor download(String label, String extension, String tip, Supplier<String> text) {
        Anchor a = new Anchor(DownloadHandler.fromInputStream(e -> new DownloadResponse(new ByteArrayInputStream(text.get().getBytes(StandardCharsets.UTF_8)),
                product.name().replaceAll("[^\\p{L}\\p{N} .,&()'_-]", "_") + extension, extension.equals(".txt") ? "text/plain" : "application/json", -1)), "");
        Button b = new Button(label, VaadinIcon.DOWNLOAD.create());
        b.addThemeVariants(ButtonVariant.TERTIARY);
        b.setTooltipText(tip);
        a.add(b);
        return a;
    }

    // ---- changes ------------------------------------------------------------------------------------------------

    private void change(Contents now) {
        if (now.equals(contents)) {
            return;
        }
        Contents before = contents;
        if (keep(now)) {
            past.push(before);
            while (past.size() > PAST) {
                past.removeLast();
            }
        }
        refresh();
    }

    private void undo() {
        if (!past.isEmpty() && keep(past.peek())) {
            past.pop();
            refresh();
        }
    }

    private boolean keep(Contents now) {
        boolean[] kept = new boolean[1];
        ProductsView.run("saved", () -> {
            service.fill(product.id(), now);
            contents = now;
            kept[0] = true;
        });
        return kept[0];
    }

    private void refresh() {
        title.setText(product.name());
        facts.setText(ProductsView.facts(contents.plan(), stock) + (product.mine() ? "" : product.owner() != null ? " \u00b7 by " + product.owner() : ""));
        about.setText(product.official() == null ? product.description() == null ? "" : product.description() : about());
        about.setVisible(!about.getText().isEmpty());
        if (undo != null) {
            undo.setEnabled(!past.isEmpty());
        }
        news();
        refreshShown();
    }

    private String about() {
        var b = product.official();
        List<String> missing = missing();
        return (b.sources().isEmpty() ? "A booster has " : "A booster had ") + b.inside() + "." + (b.sources().isEmpty() ? "" : " Source: " + String.join(", ", b.sources()) + ".") + (b.note().isEmpty() ? "" : " " + b.note())
                + (missing.isEmpty() ? "" : " " + (missing.size() == 1 ? "One card of the set has no script yet and is" : missing.size() + " cards of the set have no script yet and are")
                + " never in one: " + String.join("; ", missing) + ".");
    }

    /** The names of its cards that can't be opened. */
    private List<String> missing() {
        var ids = contents.plan().missing(stock);
        return ids.stream().map(products.known(ids)::name).sorted().toList();
    }

    /** What is wrong with the product as a whole. */
    private void news() {
        news.removeAll();
        List<String> missing = missing();
        if (!missing.isEmpty() && product.official() == null) {
            news.add(new Div((missing.size() == 1 ? "1 card is never in a booster, because it has no script yet or you may not use it: "
                    : missing.size() + " cards are never in a booster, because they have no script yet or you may not use them: ")
                     + String.join(", ", missing.subList(0, Math.min(12, missing.size()))) + (missing.size() > 12 ? " \u2026" : "")));
        }
        if (product.mine() && product.shared()) {
            List<String> alone = products.unshared(contents.plan().all(stock));
            if (!alone.isEmpty()) {
                news.add(new Div("Others see it without these cards, which you don't share: " + String.join(", ", alone.subList(0, Math.min(12, alone.size()))) + (alone.size() > 12 ? " \u2026" : "")));
            }
        }
        if (!contents.missing().isEmpty()) {
            Div lines = new Div();
            lines.addClassName("unknown-lines");
            for (String line : contents.missing()) {
                lines.add(product.mine() ? DeckView.unknown(line, () -> change(contents.withMissing(without(contents.missing(), line)))) : new Div("Not known: " + line));
            }
            news.add(lines);
        }
        news.setVisible(news.getComponentCount() > 0);
    }

    private static List<String> without(List<String> lines, String line) {
        List<String> left = new java.util.ArrayList<>(lines);
        left.remove(line);
        return left;
    }

    private void refreshShown() {
        Component shown = tabs.getComponent(tabs.getSelectedTab());
        if (shown == cards) {
            cards.show(contents, stock);
        } else if (shown == slots) {
            slots.show(contents.plan(), stock);
        } else if (shown == checks) {
            checks.show(contents.plan(), stock, product.name());
        } else if (shown == tests) {
            tests.show(product.id(), contents.plan(), stock);
        } else {
            boosters.show(contents.plan(), stock, product.name());
        }
    }

    private void name() {
        TextField name = new TextField("Name", product.name(), "");
        name.setMaxLength(80);
        name.setWidthFull();
        TextArea text = new TextArea("What it is for");
        text.setValue(product.description() == null ? "" : product.description());
        text.setMaxLength(4_000);
        text.setWidthFull();
        text.setMinHeight("8em");
        Dialog d = new Dialog("Name and description");
        d.setWidth("min(34em, 95vw)");
        VerticalLayout in = new VerticalLayout(name, text);
        in.setPadding(false);
        d.add(in);
        Button ok = new Button("Save", e -> ProductsView.run("saved", () -> {
            service.describe(product.id(), name.getValue(), text.getValue());
            product = products.find(product.id());
            d.close();
            refresh();
        }));
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }

    private void delete() {
        ConfirmDialog d = new ConfirmDialog("Delete " + product.name() + "?", "It goes to the trash of the cubes and boosters, where you can bring it back.", "Delete",
                e -> ProductsView.run("deleted", () -> {
                    service.trash(product.id(), true);
                    getUI().ifPresent(ui -> ui.navigate("products"));
                }));
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }
}
