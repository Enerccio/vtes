package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.drafts.Drafts;
import com.github.enerccio.vtes.app.products.Contents;
import com.github.enerccio.vtes.app.products.ProductService;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.products.Products.Shown;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Kind;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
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
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.streams.UploadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What can be opened in a draft: the user's own cubes and boosters, those that others share, and the boosters of the official sets. */
@Configurable(preConstruction = true)
public class ProductsView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(ProductsView.class);

    @Autowired
    private Products products;

    @Autowired
    private ProductService service;

    @Autowired
    private Drafts drafts;

    private final TextField search = new TextField();
    private final Div all = new Div();
    private List<Shown> own = List.of();
    private List<Shown> shared = List.of();
    private List<Drafts.Listed> drafted = List.of();
    private CardStock stock;

    public ProductsView() {
        setSizeFull();
        H2 title = new H2("Cubes and boosters");
        title.addClassName("deck-name");
        search.setPlaceholder("Name or maker");
        search.setClearButtonVisible(true);
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> fill());
        Button cube = new Button("New cube", VaadinIcon.PLUS.create(), e -> create(Kind.CUBE));
        cube.setTooltipText("A list of cards, each with its number of copies, that is dealt into boosters");
        Button boosters = new Button("New boosters", VaadinIcon.PLUS.create(), e -> create(Kind.BOOSTERS));
        boosters.setTooltipText("Boosters by slots, such as 7 common, 3 uncommon and 1 rare card of a set");
        Button draft = new Button("New draft", VaadinIcon.PLAY_CIRCLE.create(), e -> UI.getCurrent().navigate("drafts/new"));
        draft.addThemeVariants(ButtonVariant.PRIMARY);
        draft.setTooltipText("Open boosters with computer players, build a deck of what you take, and play it");
        Anchor yours = new Anchor("drafts", "Your drafts");
        yours.getElement().setAttribute("router-link", true);
        Button read = new Button("Import", VaadinIcon.UPLOAD.create(), e -> read());
        read.setTooltipText("A file that \u201cExport\u201d wrote on a cube's or boosters' page");
        Button trash = new Button("Trash", VaadinIcon.TRASH.create(), e -> new ProductTrashDialog(service, this::load).open());
        trash.addThemeVariants(ButtonVariant.TERTIARY);
        HorizontalLayout top = new HorizontalLayout(draft, yours, search, cube, boosters, read, trash);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        all.addClassName("card-shelf");
        add(title, top, all);
        expand(all);
        load();
    }

    interface Work {
        void run() throws Exception;
    }

    /** Does what the user asked for, or says why it can't be done. */
    static void run(String what, Work work) {
        try {
            work.run();
        } catch (IllegalArgumentException e) {
            Notification.show(e.getMessage(), 6000, Notification.Position.MIDDLE);
        } catch (Exception e) {
            log.error("A product could not be {}", what, e);
            Notification.show("It could not be " + what + ": " + e.getMessage(), 6000, Notification.Position.MIDDLE);
        }
    }

    static void open(String id) {
        UI.getCurrent().navigate(address(id));
    }

    static String address(String id) {
        return "products/" + id.replace(":", "%3A");
    }

    private void load() {
        run("read", () -> {
            own = products.own();
            shared = products.shared();
            stock = products.stock();
            drafted = drafts.own();
        });
        fill();
    }

    private void fill() {
        all.removeAll();
        if (stock == null) {
            return;
        }
        List<Drafts.Listed> open = drafted.stream().filter(DraftsView::picking).toList();
        if (search.isEmpty()) {
            DraftsView.shelf(all, "Your drafts to be carried on", open);
        }
        shelf("Yours", own, "You have made none yet. A cube is a list of cards that is dealt into boosters; boosters are filled by slots from sets or from cards of your own.");
        shelf("Shared by others", shared, null);
        shelf("Boosters of the official sets", products.official(), null);
    }

    private void shelf(String title, List<Shown> of, String none) {
        String q = search.getValue().strip().toLowerCase(Locale.ROOT);
        List<Shown> found = of.stream().filter(s -> (s.name() + " " + (s.owner() == null ? "" : s.owner())).toLowerCase(Locale.ROOT).contains(q)).toList();
        if (found.isEmpty() && (none == null || !of.isEmpty())) {
            return;
        }
        Div list = new Div();
        list.addClassNames("set-list", "product-list");
        found.forEach(s -> list.add(link(s)));
        if (found.isEmpty()) {
            list.add(new Span(none));
        }
        all.add(new H3(title), list);
    }

    private Anchor link(Shown s) {
        Span facts = new Span(facts(s));
        facts.addClassName("deck-facts");
        Anchor a = new Anchor(address(s.id()), new Div(new Span(s.name() + (s.official() != null ? " (" + s.official().set().year() + ")" : "")), facts));
        a.getElement().setAttribute("router-link", true);
        a.addClassName("set-link");
        return a;
    }

    private String facts(Shown s) {
        if (s.official() != null) {
            return s.official().inside() + (s.official().guess() ? " \u00b7 a guess" : "");
        }
        return facts(s.contents().plan(), stock) + (s.mine() ? s.shared() ? " \u00b7 shared" : "" : " \u00b7 by " + s.owner());
    }

    /** How large it is, for people. */
    static String facts(ProductPlan plan, CardStock stock) {
        if (plan.kind() == Kind.CUBE) {
            int n = plan.cards().values().stream().mapToInt(x -> x).sum();
            return "Cube, " + cards(n) + (n == plan.cards().size() ? "" : ", " + plan.cards().size() + " different");
        }
        return "Boosters of " + cards(plan.slots().stream().mapToInt(ProductPlan.Slot::count).sum()) + " out of " + plan.all(stock).size();
    }

    static String cards(int n) {
        return n == 1 ? "1 card" : n + " cards";
    }

    /** @param fill what a slot of new boosters is filled from */
    private record Begin(String label, List<ProductPlan.Slot> slots) {
    }

    private void create(Kind kind) {
        TextField name = new TextField("Name");
        name.setWidthFull();
        name.setMaxLength(80);
        ComboBox<Begin> begin = new ComboBox<>("Filled from");
        begin.setWidthFull();
        begin.setItemLabelGenerator(Begin::label);
        begin.setVisible(kind == Kind.BOOSTERS);
        begin.setHelperText("Only to begin with: slots of other sets can be added");
        run("made", () -> {
            List<Begin> from = new ArrayList<>(List.of(new Begin("Cards I choose", SlotsPanel.slots(ProductPlan.From.PRODUCT, null, stock))));
            SlotsPanel.sources(products.sets()).stream().filter(s -> s.from() == ProductPlan.From.SET)
                    .forEach(s -> from.add(new Begin(s.label(), SlotsPanel.slots(ProductPlan.From.SET, s.set(), stock))));
            begin.setItems(from);
            begin.setValue(from.getFirst());
        });
        Dialog d = new Dialog(kind == Kind.CUBE ? "New cube" : "New boosters");
        d.setWidth("min(30em, 95vw)");
        VerticalLayout in = new VerticalLayout(name, begin);
        in.setPadding(false);
        d.add(in);
        Button ok = new Button("Create", e -> run("made", () -> {
            ProductPlan plan = kind == Kind.CUBE ? ProductPlan.cube(Map.of(), ProductPlan.BOOSTER) : ProductPlan.boosters(begin.getValue() == null ? List.of() : begin.getValue().slots());
            String uuid = service.create(name.getValue(), null, Contents.of(plan)).getUuid();
            d.close();
            open(uuid);
        }));
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
        name.focus();
    }

    private void read() {
        Dialog d = new Dialog("Import a cube or boosters");
        d.setWidth("min(30em, 95vw)");
        Upload u = new Upload(UploadHandler.inMemory((metadata, bytes) -> run("imported", () -> {
            Contents.File f = Contents.file(bytes, stock.registry());
            String uuid = service.create(f.name(), f.description(), f.contents()).getUuid();
            d.close();
            open(uuid);
        })));
        u.setMaxFiles(1);
        u.setMaxFileSize(2_000_000);
        u.setAcceptedFileTypes(".json", "application/json");
        u.setWidthFull();
        u.addFileRejectedListener(e -> Notification.show(e.getErrorMessage()));
        d.add(new Div("A file that \u201cExport\u201d wrote. A plain list of cards is pasted into a new cube instead."), u);
        d.getFooter().add(new Button("Cancel", e -> d.close()));
        d.open();
    }
}
