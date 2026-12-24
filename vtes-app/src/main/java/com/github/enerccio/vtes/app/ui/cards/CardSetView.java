package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CardWorks;
import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomSet;
import com.github.enerccio.vtes.app.cards.CustomSetService;
import com.github.enerccio.vtes.app.cards.CustomSetService.Shown;
import com.github.enerccio.vtes.app.cards.SetFile;
import com.github.enerccio.vtes.app.cards.SetPublisher;
import com.github.enerccio.vtes.app.cards.SetPublisher.Held;
import com.github.enerccio.vtes.app.cards.SetPublisher.Plan;
import com.github.enerccio.vtes.app.cards.SetPublisher.Result;
import com.github.enerccio.vtes.engine.Rarity;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.dnd.GridDropLocation;
import com.vaadin.flow.component.grid.dnd.GridDropMode;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.streams.DownloadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A set of custom cards. For its designer: what it is called, how it numbers its cards, and the cards in their order, which are dragged, moved with the
 * keyboard or given a number, and get their rarities. For others: those of its cards that they may see.
 */
@Configurable(preConstruction = true)
public class CardSetView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(CardSetView.class);

    @Autowired
    private CustomSetService sets;

    @Autowired
    private CustomCardService service;

    @Autowired
    private CustomCardImages images;

    @Autowired
    private SetPublisher publisher;

    @Autowired
    private SetFile files;

    @Autowired
    private CardWorks works;

    @Autowired
    private User currentUser;

    private final H2 title = new H2();
    private final Span facts = new Span();
    private final Grid<Own> grid = new Grid<>();
    private final Div chosen = new Div();
    private final Div news = new Div();
    private String uuid;
    private CustomSet set;
    private List<Own> cards = List.of();
    private Own focused;
    private List<Own> dragged = List.of();

    public CardSetView() {
        setSizeFull();
        addClassName("card-set");
        title.addClassName("deck-name");
        facts.addClassName("deck-facts");
        news.addClassName("set-news");
        chosen.addClassName("set-chosen");
        grid();
    }

    private String page() {
        return "card-sets/" + uuid;
    }

    public void show(String id) {
        uuid = id;
        removeAll();
        CardEditView.run("read", () -> {
            set = sets.own(uuid);
            if (set != null) {
                edit();
                return;
            }
            Shown s = sets.visible(uuid);
            if (s == null) {
                add(new H2("There is no such set"), new Span("It was deleted, or it isn't shared with you."), new Anchor("cards", "All custom cards"));
            } else {
                read(s);
            }
        });
    }

    // ---- somebody else's ----------------------------------------------------------------------------------------

    private void read(Shown s) {
        title.setText(s.name());
        HorizontalLayout head = new HorizontalLayout(title, new Span("by " + s.owner()), new Anchor("cards", "All custom cards"));
        if (s.symbol() != null) {
            head.addComponentAsFirst(symbol(s.symbol()));
        }
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        head.setWrap(true);
        Div tiles = CardsView.tiles();
        s.cards().forEach(p -> tiles.add(CardsView.tile("cards/" + p.uuid(), p.name(), null, "card-image/" + p.number() + ".jpg")));
        if (s.cards().isEmpty()) {
            tiles.add(new Span("None of its cards is shared with you."));
        }
        Div shelf = new Div(tiles);
        shelf.addClassName("card-shelf");
        add(head, shelf);
        expand(shelf);
    }

    private Image symbol(String hash) {
        Image i = new Image("card-image/symbol/" + uuid + ".png?v=" + hash, "");
        i.addClassName("set-symbol");
        return i;
    }

    // ---- the designer's -----------------------------------------------------------------------------------------

    private void edit() {
        HorizontalLayout head = new HorizontalLayout(title, facts);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        head.setWrap(true);
        Button add = new Button("Add cards", VaadinIcon.PLUS.create(), e -> pick());
        add.addThemeVariants(ButtonVariant.PRIMARY);
        Button publish = new Button("Publish all", VaadinIcon.CHECK.create(), e -> plan());
        publish.setTooltipText("Publishes every card of the set that has changed and has no errors, or whose picture shows an old number");
        Checkbox share = new Checkbox("Shared with everybody", set.isShared());
        Tooltip.forComponent(share).setText("Every user of this app can see the set, with those of its cards that you share");
        share.addValueChangeListener(e -> CardEditView.run("shared", () -> sets.share(uuid, e.getValue())));
        Anchor export = new Anchor((DownloadHandler) event -> {
            event.setFileName(set.getName().replaceAll("[^\\p{L}\\p{N} .,&()'_-]", "_") + ".zip");
            event.setContentType("application/zip");
            try {
                files.write(uuid, event.getOutputStream());
            } catch (Exception x) {
                log.error("The set {} could not be exported", uuid, x);
                event.getResponse().setStatus(500);
            }
        }, "");
        Button file = new Button("Export", VaadinIcon.DOWNLOAD.create());
        file.addThemeVariants(ButtonVariant.TERTIARY);
        file.setTooltipText("The set with its cards as they are now, as a file that \u201cImport\u201d reads in any copy of this app");
        export.add(file);
        Button delete = new Button("Delete", VaadinIcon.TRASH.create(), e -> delete());
        delete.addThemeVariants(ButtonVariant.TERTIARY);
        HorizontalLayout buttons = new HorizontalLayout(add, publish, share, export, delete, new Anchor("cards", "All custom cards"));
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        news.removeAll();
        load();
        add(head, buttons, news, about(), chosen, grid);
        expand(grid);
        CardWorks.Work<?> work = works.of(currentUser.getId(), page());
        if (work != null) {
            follow(work);
        }
    }

    private void load() {
        CardEditView.run("read", () -> {
            Set<String> selected = grid.getSelectedItems().stream().map(o -> o.card().getUuid()).collect(Collectors.toSet());
            set = sets.own(uuid);
            cards = sets.cards(uuid);
            grid.setItems(cards);
            focused = focused == null ? null : cards.stream().filter(o -> o.card().getUuid().equals(focused.card().getUuid())).findFirst().orElse(null);
            grid.asMultiSelect().setValue(cards.stream().filter(o -> selected.contains(o.card().getUuid())).collect(Collectors.toSet()));
            title.setText(set.getName());
            long published = cards.stream().filter(o -> o.published() != null).count();
            long renumbered = cards.stream().filter(Own::renumbered).count();
            facts.setText(cards.size() + (cards.size() == 1 ? " card" : " cards") + ", " + published + " published"
                    + (renumbered == 0 ? "" : " \u00b7 " + renumbered + " of them printed with another number or symbol than now"));
            chosen();
        });
    }

    /** What the set is called and how it is printed. */
    private Details about() {
        TextField name = new TextField("Name", set.getName(), "");
        name.setMaxLength(60);
        TextField abbreviation = new TextField("Abbreviation", text(set.getAbbreviation()), "");
        abbreviation.setMaxLength(12);
        TextField format = new TextField("Printed number", text(set.getFormat()), CustomSet.FORMAT);
        format.setPlaceholder(CustomSet.FORMAT);
        format.setMaxLength(40);
        format.setTooltipText("{position} is the card's number and {total} how many cards the set has. A card shows it when that is switched on in its look");
        for (TextField f : List.of(name, abbreviation, format)) {
            f.setValueChangeMode(ValueChangeMode.ON_CHANGE);
            f.addValueChangeListener(e -> CardEditView.run("changed", () -> {
                sets.change(uuid, name.getValue(), abbreviation.getValue(), format.getValue());
                load();
            }));
        }
        Div symbol = new Div();
        symbol.addClassName("set-symbol-field");
        symbol(symbol);
        Button print = new Button("Print number and symbol on all cards", e -> CardEditView.run("changed", () -> {
            for (Own o : cards) {
                var l = o.card().look();
                var p = l.print();
                service.draft(o.card().getUuid(), o.card().getDraft(), l.print(new com.github.enerccio.vtes.app.cards.Look.Print(true, true, p == null ? null : p.plainArtist(),
                        p == null ? null : p.legal(), p == null ? null : p.noGroup(), p == null ? null : p.clan())));
            }
            load();
        }));
        print.addThemeVariants(ButtonVariant.SMALL);
        print.setTooltipText("Switches both on in the look of every card of the set. Published cards keep their pictures until they are published again");
        Div fields = new Div(name, abbreviation, format, symbol, print);
        fields.addClassName("set-about");
        Details d = new Details("Name, number and symbol", fields);
        d.setWidthFull();
        d.setOpened(cards.isEmpty() && set.getSymbol() == null);
        return d;
    }

    private void symbol(Div in) {
        in.removeAll();
        if (set.getSymbol() != null) {
            in.add(symbol(set.getSymbol()));
            Button none = new Button("Remove", VaadinIcon.TRASH.create(), e -> symbol(in, null));
            none.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
            in.add(none);
        }
        Upload u = LookPanel.picture("Symbol of the set", bytes -> symbol(in, bytes));
        in.add(u);
    }

    private void symbol(Div in, byte[] file) {
        CardEditView.run("given the symbol", () -> {
            images.symbol(uuid, file);
            load();
            symbol(in);
        });
    }

    private static String text(String s) {
        return s == null ? "" : s;
    }

    // ---- the cards ----------------------------------------------------------------------------------------------

    private void grid() {
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        grid.setSizeFull();
        grid.addComponentColumn(this::number).setHeader("No.").setWidth("7em").setFlexGrow(0);
        grid.addComponentColumn(o -> {
            Image i = new Image(CardsView.address(images, o), "");
            i.getElement().setAttribute("loading", "lazy");
            i.getElement().executeJs("this.addEventListener('error', () => { this.style.visibility = 'hidden'; })");
            i.addClassName("set-thumb");
            return i;
        }).setHeader("").setWidth("4em").setFlexGrow(0);
        grid.addComponentColumn(o -> new Anchor("cards/" + o.card().getUuid(), o.card().getName())).setHeader("Card").setFlexGrow(3);
        grid.addComponentColumn(o -> new Rarities(o.card().getRarity(), true, r -> rarity(List.of(o), r))).setHeader("Rarity").setWidth("13em").setFlexGrow(0);
        grid.addColumn(CardEditView::state).setHeader("State").setFlexGrow(2);
        grid.addComponentColumn(o -> {
            Button up = small(VaadinIcon.ARROW_UP, "Move up", () -> move(List.of(o), o.place().number() - 1));
            Button down = small(VaadinIcon.ARROW_DOWN, "Move down", () -> move(List.of(o), o.place().number() + 1));
            up.setEnabled(o.place().number() > 1);
            down.setEnabled(o.place().number() < cards.size());
            return new HorizontalLayout(up, down);
        }).setHeader("Move").setWidth("8em").setFlexGrow(0);
        grid.addSelectionListener(e -> chosen());
        grid.addCellFocusListener(e -> focused = e.getItem().orElse(null));
        grid.setRowsDraggable(true);
        grid.addDragStartListener(e -> {
            dragged = e.getDraggedItems();
            grid.setDropMode(GridDropMode.BETWEEN);
        });
        grid.addDragEndListener(e -> {
            dragged = List.of();
            grid.setDropMode(null);
        });
        grid.addDropListener(e -> e.getDropTargetItem().ifPresent(target -> drop(target, e.getDropLocation())));
        grid.getElement().addEventListener("keydown", e -> key(e.getEventData().get("event.key").asString(), e.getEventData().get("event.altKey").asBoolean()))
                .setFilter("!event.ctrlKey && !event.metaKey && !['input', 'vaadin-integer-field'].includes(event.composedPath()[0].localName)"
                        + " && (event.altKey ? ['ArrowUp', 'ArrowDown'] : ['c', 'u', 'r', 'v', 'n']).includes(event.altKey ? event.key : event.key.toLowerCase())"
                        + " && (event.preventDefault() || true)")
                .addEventData("event.key").addEventData("event.altKey");
    }

    private static Button small(VaadinIcon icon, String what, Runnable todo) {
        Button b = new Button(icon.create(), e -> todo.run());
        b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        b.setAriaLabel(what);
        b.setTooltipText(what);
        return b;
    }

    private IntegerField number(Own o) {
        IntegerField f = new IntegerField();
        f.setValue(o.place().number());
        f.setMin(1);
        f.setAriaLabel("Number of " + o.card().getName());
        f.addClassName("set-number");
        f.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                if (e.getValue() == null || e.getValue() < 1) {
                    f.setValue(o.place().number());
                } else {
                    move(List.of(o), e.getValue());
                }
            }
        });
        return f;
    }

    /** A key on a row: a rarity, or up and down. It means the selected cards when the row is one of them. */
    private void key(String key, boolean alt) {
        if (focused == null) {
            return;
        }
        Collection<Own> which = grid.getSelectedItems().contains(focused) ? grid.getSelectedItems() : List.of(focused);
        if (alt) {
            int first = which.stream().mapToInt(o -> o.place().number()).min().orElse(1);
            move(which, Math.max(1, key.equals("ArrowUp") ? first - 1 : first + 1));
        } else {
            rarity(which, Rarities.of(key));
        }
    }

    private void drop(Own target, GridDropLocation where) {
        Set<String> which = uuids(dragged);
        if (which.isEmpty() || which.contains(target.card().getUuid())) {
            return;
        }
        long before = cards.stream().filter(o -> !which.contains(o.card().getUuid()) && o.place().number() < target.place().number()).count();
        move(dragged, (int) before + (where == GridDropLocation.BELOW ? 2 : 1));
    }

    private static Set<String> uuids(Collection<Own> which) {
        return which.stream().map(o -> o.card().getUuid()).collect(Collectors.toSet());
    }

    private void move(Collection<Own> which, int number) {
        CardEditView.run("moved", () -> {
            sets.move(uuid, uuids(which), number);
            load();
        });
    }

    private void rarity(Collection<Own> which, Rarity r) {
        CardEditView.run("changed", () -> {
            sets.rarity(uuids(which), r);
            load();
        });
    }

    /** What can be done with the selected cards, or how to do without. */
    private void chosen() {
        chosen.removeAll();
        Set<Own> which = grid.getSelectedItems();
        if (which.isEmpty()) {
            Span hint = new Span(cards.isEmpty() ? "The set is empty: put cards into it with \u201cAdd cards\u201d."
                    : "Drag a card to its place, or type its number. In the table the keys C, U, R, V and N give the card its rarity, Alt with the arrows moves it.");
            hint.addClassName("deck-facts");
            chosen.add(hint);
            return;
        }
        IntegerField to = new IntegerField();
        to.setPlaceholder("Number");
        to.setAriaLabel("Number for the first of them");
        to.setMin(1);
        to.addClassName("set-number");
        Button move = new Button("Move there", e -> {
            if (to.getValue() != null && to.getValue() > 0) {
                move(grid.getSelectedItems(), to.getValue());
            }
        });
        Button out = new Button("Take out of the set", e -> CardEditView.run("taken out", () -> {
            sets.takeOut(uuids(grid.getSelectedItems()));
            load();
        }));
        out.setTooltipText("The cards stay among your cards, without their rarity");
        chosen.add(new Span(which.size() + " selected:"), new Rarities(null, false, r -> rarity(grid.getSelectedItems(), r)), to, move, out);
    }

    private void pick() {
        CardEditView.run("read", () -> {
            List<Own> others = service.own().stream().filter(o -> o.place() == null || !Objects.equals(o.place().set(), uuid)).toList();
            new PickCardsDialog(set.getName(), others, which -> CardEditView.run("put into the set", () -> {
                sets.add(uuid, which);
                load();
            })).open();
        });
    }

    private void delete() {
        ConfirmDialog d = new ConfirmDialog("Delete " + set.getName() + "?", "Its cards stay among your cards, in no set. The set goes to the trash of the card designer; when you restore it, they are in it again.",
                "Delete", e -> CardEditView.run("deleted", () -> {
            sets.trash(uuid, true);
            getUI().ifPresent(ui -> ui.navigate("cards"));
        }));
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }

    // ---- publishing ---------------------------------------------------------------------------------------------

    /** Looks at every card first, which takes a moment in a large set. */
    private void plan() {
        CardEditView.run("looked at", () -> follow(works.start(currentUser.getId(), page(), "Looking at the cards of " + set.getName(), cards.size(),
                w -> publisher.plan(uuid, w::done), null)));
    }

    private void publish(Collection<Own> which) {
        CardEditView.run("published", () -> follow(works.start(currentUser.getId(), page(), "Publishing " + set.getName(), which.size(),
                w -> publisher.publish(which, null, w::stopped, w::done), null)));
    }

    private void follow(CardWorks.Work<?> work) {
        news.removeAll();
        news.add(new WorkBar(work, w -> {
            news.removeAll();
            works.seen(w);
            if (w.failure() != null) {
                news.add(problem(w.failure()));
            } else if (w.result() instanceof Plan p) {
                ask(p);
            } else if (w.result() instanceof Result r) {
                load();
                Notification.show(r.published() + (r.published() == 1 ? " card is" : " cards are") + " published" + (w.stopped() ? ", then it was stopped." : "."));
                held(news, r.held());
            }
        }));
    }

    private static Div problem(String text) {
        Div d = new Div(text);
        d.addClassName("deck-problem");
        return d;
    }

    private void ask(Plan p) {
        com.vaadin.flow.component.dialog.Dialog d = new com.vaadin.flow.component.dialog.Dialog("Publish " + set.getName());
        d.setWidth("min(46em, 95vw)");
        if (p.published() > 0) {
            d.add(new Div(p.published() + (p.published() == 1 ? " card is" : " cards are") + " published as they are now."));
        }
        Checkbox ready = new Checkbox(count(p.ready().size()) + " new or changed, without errors", !p.ready().isEmpty());
        Checkbox again = new Checkbox(count(p.renumbered().size()) + " published, but with another number or symbol on the picture than the set gives now: publish again with the new ones",
                !p.renumbered().isEmpty());
        if (!p.ready().isEmpty()) {
            d.add(new Div(ready));
        }
        if (!p.renumbered().isEmpty()) {
            d.add(new Div(again));
        }
        Div not = new Div();
        d.add(not);
        held(not, p.held());
        d.getFooter().add(new Button("Cancel", e -> d.close()));
        if (!p.ready().isEmpty() || !p.renumbered().isEmpty()) {
            Button go = new Button("Publish", e -> {
                List<Own> which = new ArrayList<>(ready.getValue() ? p.ready() : List.of());
                which.addAll(again.getValue() ? p.renumbered() : List.of());
                d.close();
                if (!which.isEmpty()) {
                    publish(which);
                }
            });
            go.addThemeVariants(ButtonVariant.PRIMARY);
            d.getFooter().add(go);
        }
        d.open();
    }

    private static String count(int n) {
        return n + (n == 1 ? " card" : " cards");
    }

    /** The cards that can't be published, each with what is in the way. */
    private static void held(Div in, List<Held> held) {
        if (held.isEmpty()) {
            return;
        }
        Div list = new Div();
        list.addClassName("set-held");
        for (Held h : held) {
            Div d = new Div(new Anchor("cards/" + h.card().card().getUuid(), h.card().card().getName()));
            h.why().stream().limit(3).forEach(w -> d.add(new Div(w)));
            if (h.why().size() > 3) {
                d.add(new Div("and " + (h.why().size() - 3) + " more"));
            }
            list.add(d);
        }
        Details all = new Details(count(held.size()) + " can't be published yet", list);
        all.setOpened(held.size() <= 5);
        all.setWidthFull();
        in.add(all);
    }
}
