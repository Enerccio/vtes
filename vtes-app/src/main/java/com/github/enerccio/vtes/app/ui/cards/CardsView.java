package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.ui.main.CardGuidePage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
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
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.RouterLink;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.Locale;

/** The cards the users made: one's own, whatever state they are in, and those that others share. */
@Configurable(preConstruction = true)
public class CardsView extends VerticalLayout {

    @Autowired
    private CustomCardService service;

    @Autowired
    private CustomCardImages images;

    @Autowired
    private ReplayService replays;

    @Autowired
    private DeckService decks;

    private final TextField search = new TextField();
    private final Div all = new Div();
    private List<Own> own = List.of();
    private List<Published> shared = List.of();

    public CardsView() {
        setSizeFull();
        search.setPlaceholder("Name or designer");
        search.setClearButtonVisible(true);
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> fill());
        Button create = new Button("New card", VaadinIcon.PLUS.create(), e -> new NewCardDialog(service).open());
        create.addThemeVariants(ButtonVariant.PRIMARY);
        Button copy = new Button("Copy an official card", VaadinIcon.COPY.create(), e -> new CopyCardDialog(images, replays.library().registry()).open());
        Button read = new Button("Import a card", VaadinIcon.UPLOAD.create(), e -> new CardImportDialog(images).open());
        Button trash = new Button("Trash", VaadinIcon.TRASH.create(), e -> new CardTrashDialog(service, decks, this::load).open());
        trash.addThemeVariants(ButtonVariant.TERTIARY);
        trash.setTooltipText("Your deleted cards: bring them back, or delete them for good");
        HorizontalLayout top = new HorizontalLayout(search, create, copy, read, trash, new RouterLink("How cards are written", CardGuidePage.class));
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
        });
        fill();
    }

    private void fill() {
        all.removeAll();
        String q = search.getValue().strip().toLowerCase(Locale.ROOT);
        List<Own> mine = own.stream().filter(o -> o.card().getName().toLowerCase(Locale.ROOT).contains(q)).toList();
        List<Published> theirs = shared.stream().filter(p -> (p.name() + " " + p.owner()).toLowerCase(Locale.ROOT).contains(q)).toList();
        all.add(new H3("Your cards"));
        Div yours = tiles();
        mine.forEach(o -> yours.add(tile(o.card().getUuid(), o.card().getName(), CardEditView.state(o), address(o))));
        if (mine.isEmpty()) {
            yours.add(new Span(own.isEmpty() ? "You have made none yet. \u201cNew card\u201d begins with a small card of a type you choose, which already works; \u201cCopy an official card\u201d with one that is printed."
                    : "None of your cards has that in its name."));
        }
        all.add(yours);
        if (!shared.isEmpty()) {
            all.add(new H3("Shared by others"));
            Div others = tiles();
            theirs.forEach(p -> others.add(tile(p.uuid(), p.name(), "by " + p.owner(), "card-image/" + p.number() + ".jpg")));
            all.add(others);
        }
    }

    private static Div tiles() {
        Div d = new Div();
        d.addClassName("card-tiles");
        return d;
    }

    /** The picture of the draft, or of the version when they are the same: that one is kept drawn. */
    private String address(Own o) {
        if (!o.changed()) {
            return "card-image/" + o.card().getNumber() + ".jpg";
        }
        try {
            return "card-image/draft/" + o.card().getUuid() + ".jpg?v=" + images.draftKey(o.card().getUuid());
        } catch (Exception e) {
            return "card-image/draft/" + o.card().getUuid() + ".jpg";
        }
    }

    private static Anchor tile(String uuid, String name, String state, String picture) {
        Image image = new Image(picture, "");
        image.getElement().setAttribute("loading", "lazy");
        image.addClassName("card-image");
        // a card whose script can't be read has no picture
        image.getElement().executeJs("this.addEventListener('error', () => { this.style.visibility = 'hidden'; })");
        Span what = new Span(name);
        what.addClassName("tile-name");
        Span facts = new Span(state);
        facts.addClassName("deck-facts");
        Div frame = new Div(image);
        frame.addClassName("tile-picture");
        Anchor a = new Anchor("cards/" + uuid, frame, what, facts);
        a.getElement().setAttribute("router-link", true);
        a.addClassName("card-tile");
        return a;
    }
}
