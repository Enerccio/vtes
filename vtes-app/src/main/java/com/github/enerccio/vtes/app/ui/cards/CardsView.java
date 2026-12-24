package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.app.cards.CustomSet;
import com.github.enerccio.vtes.app.cards.CustomSetService;
import com.github.enerccio.vtes.app.cards.CustomSetService.Counted;
import com.github.enerccio.vtes.app.cards.CustomSetService.Shown;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.ui.main.CardGuidePage;
import com.github.enerccio.vtes.app.ui.main.CardImportPage;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.RouterLink;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The cards the users made: one's own, whatever state they are in, and those that others share. */
@Configurable(preConstruction = true)
public class CardsView extends VerticalLayout {

    @Autowired
    private CustomCardService service;

    @Autowired
    private CustomSetService sets;

    @Autowired
    private CustomCardImages images;

    @Autowired
    private ReplayService replays;

    @Autowired
    private DeckService decks;

    private final TextField search = new TextField();
    private final Select<Within> within = new Select<>();
    private final Div all = new Div();
    private List<Own> own = List.of();
    private List<Published> shared = List.of();
    private List<Counted> ownSets = List.of();
    private List<Shown> sharedSets = List.of();

    /** Which of one's cards are shown: those of a set, those in none (null), or all of them. */
    private record Within(boolean all, CustomSet set) {
        static final Within ALL = new Within(true, null);

        boolean has(Own o) {
            return all || (set == null ? o.place() == null : o.place() != null && o.place().set().equals(set.getUuid()));
        }

        String label() {
            return all ? "All your cards" : set == null ? "In no set" : set.getName();
        }
    }

    public CardsView() {
        setSizeFull();
        search.setPlaceholder("Name or designer");
        search.setClearButtonVisible(true);
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> fill());
        within.setAriaLabel("Your cards of a set");
        within.setItemLabelGenerator(Within::label);
        within.setItems(Within.ALL);
        within.setValue(Within.ALL);
        within.addValueChangeListener(e -> fill());
        Button create = new Button("New card", VaadinIcon.PLUS.create(), e -> new NewCardDialog(service).open());
        create.addThemeVariants(ButtonVariant.PRIMARY);
        Button copy = new Button("Copy an official card", VaadinIcon.COPY.create(), e -> new CopyCardDialog(images, replays.library().registry()).open());
        Button read = new Button("Import", VaadinIcon.UPLOAD.create(), e -> UI.getCurrent().navigate(CardImportPage.class));
        read.setTooltipText("Cards and sets that were exported here, and the files of the card maker");
        Button newSet = new Button("New set", VaadinIcon.FOLDER_ADD.create(), e -> newSet());
        Button into = new Button("Put cards into a set", VaadinIcon.FOLDER.create(), e -> into());
        Button trash = new Button("Trash", VaadinIcon.TRASH.create(), e -> new CardTrashDialog(service, sets, decks, this::load).open());
        trash.addThemeVariants(ButtonVariant.TERTIARY);
        trash.setTooltipText("Your deleted cards and sets: bring them back, or delete them for good");
        HorizontalLayout top = new HorizontalLayout(search, within, create, copy, read, newSet, into, trash, new RouterLink("How cards are written", CardGuidePage.class));
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        H2 title = new H2("Card designer");
        title.addClassName("deck-name");
        all.addClassName("card-shelf");
        add(title, top, all);
        expand(all);
        load();
    }

    private void load() {
        CardEditView.run("read", () -> {
            own = service.own();
            shared = service.shared();
            ownSets = sets.own();
            sharedSets = sets.shared();
        });
        Within was = within.getValue();
        List<Within> choices = new ArrayList<>(List.of(Within.ALL, new Within(false, null)));
        ownSets.forEach(s -> choices.add(new Within(false, s.set())));
        within.setItems(choices);
        within.setValue(choices.stream().filter(w -> was != null && w.label().equals(was.label())).findFirst().orElse(Within.ALL));
        within.setVisible(!ownSets.isEmpty());
        fill();
    }

    private void newSet() {
        TextField name = new TextField("Name");
        name.setWidthFull();
        name.setMaxLength(60);
        ConfirmDialog d = new ConfirmDialog("New set", "", "Create", e -> CardEditView.run("created", () -> {
            String uuid = sets.create(name.getValue()).getUuid();
            getUI().ifPresent(ui -> ui.navigate("card-sets/" + uuid));
        }));
        d.setText(name);
        d.setCancelable(true);
        d.open();
        name.focus();
    }

    /** Many cards at once: first which set, then which cards. */
    private void into() {
        if (ownSets.isEmpty()) {
            Notification.show("You have no set yet: make one with \u201cNew set\u201d.");
            return;
        }
        Select<Counted> set = new Select<>();
        set.setLabel("Set");
        set.setItems(ownSets);
        set.setItemLabelGenerator(s -> s.set().getName());
        set.setValue(ownSets.stream().filter(s -> within.getValue() != null && s.set().equals(within.getValue().set())).findFirst().orElse(ownSets.getFirst()));
        set.setWidthFull();
        ConfirmDialog d = new ConfirmDialog("Put cards into a set", "", "Choose cards", e -> new PickCardsDialog(set.getValue().set().getName(), own.stream()
                .filter(o -> o.place() == null || !o.place().set().equals(set.getValue().set().getUuid())).toList(), which -> CardEditView.run("put into the set", () -> {
            sets.add(set.getValue().set().getUuid(), which);
            load();
        })).open());
        d.setText(set);
        d.setCancelable(true);
        d.open();
    }

    private void fill() {
        all.removeAll();
        if (within.getValue() == null) {
            return;
        }
        String q = search.getValue().strip().toLowerCase(Locale.ROOT);
        if (!ownSets.isEmpty()) {
            Div mySets = new Div();
            mySets.addClassName("set-list");
            ownSets.forEach(s -> mySets.add(set(s.set().getUuid(), s.set().getName(), s.set().getSymbol(), s.cards() + (s.cards() == 1 ? " card" : " cards") + (s.set().isShared() ? ", shared" : ""))));
            all.add(new H3("Your sets"), mySets);
        }
        List<Own> mine = own.stream().filter(within.getValue()::has).filter(o -> o.card().getName().toLowerCase(Locale.ROOT).contains(q)).toList();
        List<Published> theirs = shared.stream().filter(p -> (p.name() + " " + p.owner()).toLowerCase(Locale.ROOT).contains(q)).toList();
        all.add(new H3("Your cards"));
        Div yours = tiles();
        mine.forEach(o -> yours.add(tile("cards/" + o.card().getUuid(), o.card().getName(), CardEditView.state(o), address(images, o))));
        if (mine.isEmpty()) {
            yours.add(new Span(own.isEmpty() ? "You have made none yet. \u201cNew card\u201d begins with a small card of a type you choose, which already works; \u201cCopy an official card\u201d with one that is printed."
                    : "There is none of your cards here."));
        }
        all.add(yours);
        if (!sharedSets.isEmpty()) {
            Div others = new Div();
            others.addClassName("set-list");
            sharedSets.forEach(s -> others.add(set(s.uuid(), s.name(), s.symbol(), s.cards().size() + (s.cards().size() == 1 ? " card" : " cards") + " by " + s.owner())));
            all.add(new H3("Sets shared by others"), others);
        }
        if (!shared.isEmpty()) {
            all.add(new H3("Shared by others"));
            Div others = tiles();
            theirs.forEach(p -> others.add(tile("cards/" + p.uuid(), p.name(), "by " + p.owner(), "card-image/" + p.number() + ".jpg")));
            all.add(others);
        }
    }

    private static Anchor set(String uuid, String name, String symbol, String facts) {
        Span f = new Span(facts);
        f.addClassName("deck-facts");
        Anchor a = new Anchor("card-sets/" + uuid, new Div(new Span(name), f));
        if (symbol != null) {
            Image i = new Image("card-image/symbol/" + uuid + ".png?v=" + symbol, "");
            i.addClassName("set-symbol");
            a.addComponentAsFirst(i);
        }
        a.getElement().setAttribute("router-link", true);
        a.addClassName("set-link");
        return a;
    }

    static Div tiles() {
        Div d = new Div();
        d.addClassName("card-tiles");
        return d;
    }

    /** The picture of the draft, or of the version when they are the same: that one is kept drawn. */
    static String address(CustomCardImages images, Own o) {
        if (!o.changed()) {
            return "card-image/" + o.card().getNumber() + ".jpg";
        }
        try {
            return "card-image/draft/" + o.card().getUuid() + ".jpg?v=" + images.draftKey(o);
        } catch (Exception e) {
            return "card-image/draft/" + o.card().getUuid() + ".jpg";
        }
    }

    static Anchor tile(String address, String name, String state, String picture) {
        Image image = new Image(picture, "");
        image.getElement().setAttribute("loading", "lazy");
        image.addClassName("card-image");
        // a card whose script can't be read has no picture
        image.getElement().executeJs("this.addEventListener('error', () => { this.style.visibility = 'hidden'; })");
        Span what = new Span(name);
        what.addClassName("tile-name");
        Div frame = new Div(image);
        frame.addClassName("tile-picture");
        Anchor a = new Anchor(address, frame, what);
        if (state != null) {
            Span facts = new Span(state);
            facts.addClassName("deck-facts");
            a.add(facts);
        }
        a.getElement().setAttribute("router-link", true);
        a.addClassName("card-tile");
        return a;
    }
}
