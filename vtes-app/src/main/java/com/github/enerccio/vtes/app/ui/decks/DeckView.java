package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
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
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/** One deck: its cards as a list or as images, the card pointed at, whether it is legal, and what can be done with it. */
@Configurable(preConstruction = true)
public class DeckView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(DeckView.class);

    @Autowired
    private ReplayService replays;

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    private final CardPanel card = new CardPanel();
    private final Div cards = new Div();

    private String id;
    /** The stored deck, null for a bundled one. */
    private DeckService.Shelved stored;
    /** The version shown, the last one at first; null for a bundled deck. */
    private StoredDeckVersion version;
    private boolean images;

    public DeckView() {
        setSizeFull();
        cards.addClassName("deck-cards");
        cards.setSizeFull();
        card.setSizeFull();
    }

    private CardRegistry registry() {
        return replays.library().registry();
    }

    public void show(String id) {
        this.id = id;
        this.version = null;
        load();
    }

    private void load() {
        removeAll();
        try {
            DeckOption bundled = shelf.bundled(id);
            stored = bundled != null ? null : decks.visible(id);
            if (bundled == null && stored == null) {
                add(new H2("There is no such deck"), new Span("It was deleted, or it isn't shared with you."), new Anchor("decks", "All decks"));
                return;
            }
            if (bundled != null) {
                String author = replays.library().author(bundled.name());
                String about = replays.library().comments(bundled.name());
                if (bundled.playable()) {
                    show(bundled.name(), author, about, "", Cards.of(bundled.deck(), List.of()));
                } else {
                    add(new H2(bundled.name()), new Span("This list can't be shown: " + bundled.problem()));
                }
                return;
            }
            List<StoredDeckVersion> versions = decks.versions(id);
            if (version == null) {
                version = versions.getFirst();
            }
            show(stored.deck().getName(), stored.deck().getAuthor(), stored.deck().getDescription(), stored.deck().getTags(), version.cards());
        } catch (Exception e) {
            log.error("The deck {} could not be shown", id, e);
            add(new Span("The deck could not be read: " + e.getMessage()));
        }
    }

    private void show(String name, String author, String about, String tags, Cards c) throws Exception {
        Deck deck = c.deck(name, registry());
        boolean mine = stored != null && decks.mine(stored.deck());

        H2 title = new H2(name);
        title.addClassName("deck-name");
        Span by = new Span((author == null || author.isBlank() ? "" : "by " + author)
                + (stored == null ? "  (bundled)" : mine ? (stored.deck().isShared() ? "  (shared with everybody)" : "") : "  (shared by " + stored.deck().getOwner().getLogin() + ")"));
        Span marks = new Span(tags == null ? "" : tags);
        marks.addClassName("deck-tags");
        HorizontalLayout head = new HorizontalLayout(title, by, marks);
        head.setWrap(true);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        add(head);
        if (about != null && !about.isBlank()) {
            Div text = new Div(about.strip());
            text.addClassName("deck-about");
            add(text);
        }
        add(buttons(deck, author, about, c, mine));

        Div problems = new Div();
        c.missing().forEach(m -> problems.add(problem("Not known: " + m)));
        if (c.problem(registry()) != null) {
            problems.addComponentAsFirst(problem("The deck can't be played here: " + c.problem(registry()) + "."));
        }
        List<DeckRules.Problem> rules = DeckRules.check(deck, registry());
        rules.forEach(p -> problems.add(problem(p.text())));
        if (rules.isEmpty() && c.missing().isEmpty()) {
            Span legal = new Span("Legal");
            legal.addClassName("deck-legal");
            problems.add(legal);
        }
        add(problems);

        cards.removeAll();
        card.show(DeckList.crypt(deck, registry()).keySet().stream().findFirst().orElse(null));
        section("Crypt (" + deck.crypt().size() + ")", DeckList.crypt(deck, registry()), rules);
        DeckList.library(deck, registry()).forEach((type, of) -> section(type + " (" + of.values().stream().mapToInt(x -> x).sum() + ")", of, rules));
        SplitLayout split = new SplitLayout(cards, card);
        split.setSizeFull();
        split.setSplitterPosition(66);
        add(split);
        expand(split);
    }

    private static Div problem(String text) {
        Div d = new Div(text);
        d.addClassName("deck-problem");
        return d;
    }

    private void section(String title, Map<Ir.CardProgram, Integer> of, List<DeckRules.Problem> rules) {
        H3 h = new H3(title);
        h.addClassName("deck-section");
        Div rows = new Div();
        rows.addClassName(images ? "deck-images" : "deck-rows");
        of.forEach((p, n) -> {
            Component c = images ? picture(p, n) : row(p, n);
            if (rules.stream().anyMatch(r -> r.card() != null && r.card() == p.id())) {
                c.addClassName("deck-problem");
            }
            c.getElement().addEventListener("mouseenter", e -> card.show(p));
            c.getElement().addEventListener("click", e -> card.show(p));
            rows.add(c);
        });
        cards.add(h, rows);
    }

    private static Component row(Ir.CardProgram p, int n) {
        Span count = new Span(n + "x");
        count.addClassName("deck-count");
        Div row = new Div(count, new Span(CardPanel.name(p)));
        row.addClassName("deck-row");
        if (p.traits().crypt()) {
            Span facts = new Span((p.traits().capacity() != null ? p.traits().capacity() : p.traits().life()) + "  " + DeckList.disciplines(p)
                    + "  " + DeckList.clan(p) + ":" + p.traits().group());
            facts.addClassName("deck-facts");
            row.add(facts);
        }
        return row;
    }

    private static Component picture(Ir.CardProgram p, int n) {
        Span count = new Span(n + "x");
        count.addClassName("deck-count");
        Div d = new Div(CardPanel.image(p), count);
        d.addClassName("deck-picture");
        return d;
    }

    // ---- what can be done ----------------------------------------------------------------------------------------

    private HorizontalLayout buttons(Deck deck, String author, String about, Cards c, boolean mine) throws Exception {
        HorizontalLayout b = new HorizontalLayout();
        b.addClassName("deck-buttons");
        b.setWrap(true);
        b.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        boolean last = stored == null || version.getNumber() == decks.versions(id).getFirst().getNumber();

        Button play = new Button("Play this deck", VaadinIcon.PLAY_CIRCLE.create(),
                e -> UI.getCurrent().getPage().setLocation("play?deck=" + URLEncoder.encode(id, StandardCharsets.UTF_8)));
        play.addThemeVariants(ButtonVariant.PRIMARY);
        play.setEnabled(last && c.problem(registry()) == null);
        play.setTooltipText(last ? "You play it, against the bots" : "Only the last version is played: restore this one first");
        Button look = new Button(images ? "As a list" : "As images", (images ? VaadinIcon.LIST : VaadinIcon.PICTURE).create(), e -> {
            images = !images;
            load();
        });
        String text = c.text(deck.name(), author, about, registry());
        Anchor export = new Anchor(DownloadHandler.fromInputStream(e -> new DownloadResponse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),
                deck.name().replaceAll("[^\\p{L}\\p{N} .,&()'_-]", "_") + ".txt", "text/plain", -1)), "");
        export.add(new Button("Export", VaadinIcon.DOWNLOAD.create()));
        Button copyText = new Button("Copy as text", VaadinIcon.COPY.create(), e -> {
            JavascriptLibrary.copyToClipboard(UI.getCurrent().getPage(), text);
            Notification.show("The list is in the clipboard.");
        });
        copyText.setTooltipText("In VDB's text format, which VDB and Amaranth read");
        b.add(play, look, export, copyText);
        if (!mine) {
            b.add(new Button("Copy to my decks", VaadinIcon.PLUS.create(), e -> run("copied", () -> DecksView.open(shelf.copy(id).deck().getUuid()))));
            return b;
        }
        b.add(new Button("Edit details", VaadinIcon.EDIT.create(), e -> details()));
        b.add(new Button("New version from a list", VaadinIcon.UPLOAD.create(), e -> new ImportDialog(registry(), true, lists -> run("saved", () -> {
            decks.addVersion(id, Cards.of(lists.getFirst()), null);
            version = null;
            load();
        })).open()));
        List<StoredDeckVersion> versions = decks.versions(id);
        if (versions.size() > 1) {
            Select<StoredDeckVersion> which = new Select<>();
            which.setItems(versions);
            which.setItemLabelGenerator(DeckView::label);
            which.setValue(versions.stream().filter(v -> v.getNumber() == version.getNumber()).findFirst().orElseThrow());
            which.setWidth("20em");
            which.addValueChangeListener(e -> {
                version = e.getValue();
                load();
            });
            b.add(which);
            b.add(new Button("Name this version", e -> name()));
        }
        if (!last) {
            Button restore = new Button("Restore this version", VaadinIcon.ROTATE_LEFT.create(), e -> run("restored", () -> {
                decks.addVersion(id, version.cards(), "version " + version.getNumber() + " again");
                version = null;
                load();
            }));
            restore.setTooltipText("Its cards become the newest version; nothing is lost");
            b.add(restore);
        }
        b.add(new Button("Delete", VaadinIcon.TRASH.create(), e -> delete()));
        return b;
    }

    private static String label(StoredDeckVersion v) {
        return "Version " + v.getNumber() + (v.getLabel() == null ? "" : ": " + v.getLabel()) + " · "
                + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(v.getCreation().toInstant());
    }

    private interface Work {
        void run() throws Exception;
    }

    private void run(String what, Work work) {
        try {
            work.run();
        } catch (Exception e) {
            log.error("The deck {} could not be {}", id, what, e);
            Notification.show("The deck could not be " + what + ": " + e.getMessage());
        }
    }

    private void change(UnaryOperator<DeckShelf.Details> change) {
        run("changed", () -> {
            shelf.describe(stored.deck(), change);
            load();
        });
    }

    private void details() {
        TextField name = new TextField("Name", stored.deck().getName(), "");
        name.setWidthFull();
        name.setRequired(true);
        TextField author = new TextField("Author", nothing(stored.deck().getAuthor()), "");
        author.setWidthFull();
        TextField tags = new TextField("Tags", nothing(stored.deck().getTags()), "stealth, votes");
        tags.setWidthFull();
        TextArea about = new TextArea("Description", nothing(stored.deck().getDescription()), "");
        about.setWidthFull();
        about.setMinHeight("8em");
        about.setHelperText("The models read it when they work out how to play the deck");
        Checkbox shared = new Checkbox("Share with every user: they can look at it, copy it and play it", stored.deck().isShared());
        Dialog d = dialog("Edit details", new VerticalLayout(name, author, tags, about, shared));
        Button ok = new Button("Save", e -> {
            if (name.isEmpty()) {
                name.setInvalid(true);
                return;
            }
            d.close();
            change(x -> new DeckShelf.Details(name.getValue(), author.getValue(), about.getValue(), tags.getValue(), shared.getValue()));
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }

    private void name() {
        TextField label = new TextField("Name of version " + version.getNumber(), nothing(version.getLabel()), "for the tournament");
        label.setWidthFull();
        label.setMaxLength(200);
        Dialog d = dialog("Name this version", new VerticalLayout(label));
        Button ok = new Button("Save", e -> {
            d.close();
            run("changed", () -> {
                decks.label(id, version.getNumber(), label.getValue());
                int n = version.getNumber();
                version = decks.versions(id).stream().filter(v -> v.getNumber() == n).findFirst().orElse(null);
                load();
            });
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }

    private static Dialog dialog(String title, VerticalLayout content) {
        content.setPadding(false);
        Dialog d = new Dialog();
        d.setHeaderTitle(title);
        d.setWidth("min(36em, 95vw)");
        d.add(content);
        return d;
    }

    private static String nothing(String s) {
        return s == null ? "" : s;
    }

    /** Deletes at once and offers to undo it. */
    private void delete() {
        String gone = id;
        String name = stored.deck().getName();
        run("deleted", () -> {
            decks.trash(gone, true);
            Notification n = new Notification();
            n.setDuration(15_000);
            Button undo = new Button("Undo", e -> {
                n.close();
                run("brought back", () -> {
                    decks.trash(gone, false);
                    DecksView.open(gone);
                });
            });
            n.add(new HorizontalLayout(FlexComponent.Alignment.CENTER, new Span(name + " is deleted."), undo));
            n.open();
            removeAll();
            add(new H2(name + " is deleted"), new Anchor("decks", "All decks"));
        });
    }
}
