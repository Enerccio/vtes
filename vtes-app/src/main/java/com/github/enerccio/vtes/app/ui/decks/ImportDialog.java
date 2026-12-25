package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckImport;
import com.github.enerccio.vtes.app.decks.DeckLink;
import com.github.enerccio.vtes.app.products.CardLines;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reads deck lists from pasted text or files and shows what was read before anything is kept: each deck with its counts, and
 * each line that names no card with the cards it may mean.
 */
class ImportDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(ImportDialog.class);

    /** What the lists are for. */
    enum For {
        DECKS("Import decks"),
        /** One list: the cards of a deck there is. */
        VERSION("New version from a list"),
        /** Every list's cards together: what the user owns. */
        COLLECTION("Import into my collection"),
        /** Every list's cards together, in a cube or beside a booster's sets; a name on a line is a card too. */
        PRODUCT("Add cards from a list");

        final String title;

        For(String title) {
            this.title = title;
        }
    }

    private static final String REPLACE = "Replace what is there";
    private static final String ADD = "Add to what is there";

    private final RadioButtonGroup<String> how = new RadioButtonGroup<>();
    private final CardRegistry registry;
    private final boolean one;
    private final For what;
    private final Consumer<List<DeckList>> keep;

    private final TextArea text = new TextArea("Deck list");
    private final Div problem = new Div();
    private final VerticalLayout preview = new VerticalLayout();
    final Button read = new Button("Read", e -> readText());
    final Button save = new Button("Import", e -> save());
    private final Button back = new Button("Back", e -> begin());
    private final VerticalLayout input;

    private final List<Ir.CardProgram> byName;
    private final List<Entry> entries = new ArrayList<>();

    /** One deck of the preview, with the choices made for it. */
    private final class Entry {
        DeckList list;
        final Checkbox chosen = new Checkbox(true);
        final TextField name = new TextField();
        final Span counts = new Span();
        final Div component = new Div();

        Entry(DeckList list) {
            this.list = list;
            component.addClassName("import-deck");
            name.setValue(list.name());
            name.setWidth("min(24em, 100%)");
            chosen.setVisible(!one);
            name.setVisible(!one && what != For.PRODUCT);
            HorizontalLayout head = new HorizontalLayout(chosen, name, counts);
            head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
            head.setWrap(true);
            component.add(head);
            for (int i = 0; i < list.lines().size(); i++) {
                DeckList.Line l = list.lines().get(i);
                if (l.unknown()) {
                    component.add(unknown(i));
                } else if (l.unscripted() != null) {
                    Span why = new Span(CardPanel.NO_SCRIPT);
                    why.addClassName("deck-lacking");
                    component.add(new Div(new Span(l.count() + "x " + l.written()), why));
                }
            }
            chosen.addValueChangeListener(e -> refresh());
            count();
        }

        private HorizontalLayout unknown(int line) {
            DeckList.Line l = list.lines().get(line);
            Span what = new Span(l.count() + "x " + l.written());
            what.addClassName("deck-problem");
            ComboBox<Ir.CardProgram> cards = new ComboBox<>();
            List<Ir.CardProgram> items = new ArrayList<>(l.near().stream().map(registry::get).toList());
            byName.stream().filter(p -> !l.near().contains(p.id())).forEach(items::add);
            cards.setItems(items);
            cards.setItemLabelGenerator(ImportDialog::label);
            boolean several = items.size() > 1 && l.near().size() > 1 && items.get(0).name().equals(items.get(1).name());
            cards.setPlaceholder(several ? "there are several: which one?" : "keep as an unknown card");
            cards.setClearButtonVisible(true);
            cards.setWidth("min(24em, 100%)");
            cards.addValueChangeListener(e -> {
                list = DeckImport.choose(list, line, e.getValue());
                count();
                refresh();
            });
            HorizontalLayout row = new HorizontalLayout(what, cards);
            row.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
            row.setWrap(true);
            return row;
        }

        private void count() {
            long unknown = list.lines().stream().filter(DeckList.Line::unknown).count();
            Deck whole = Cards.of(list).whole(list.name());
            List<DeckRules.Problem> rules = what == For.COLLECTION || what == For.PRODUCT ? List.of() : DeckRules.check(whole, registry);
            counts.setText(whole.crypt().size() + " crypt, " + whole.library().size() + " library"
                    + (unknown > 0 ? ", " + unknown + (unknown == 1 ? " line names" : " lines name") + " no card" : "")
                    + (rules.isEmpty() || unknown > 0 ? "" : ", not legal: " + rules.getFirst().text()));
            counts.setClassName("deck-problem", unknown > 0 || !rules.isEmpty());
        }
    }

    ImportDialog(CardRegistry registry, For what, Consumer<List<DeckList>> keep) {
        this.registry = registry;
        this.byName = registry.cards().stream().sorted(java.util.Comparator.comparing(Ir.CardProgram::name)).toList();
        this.what = what;
        this.one = what == For.VERSION;
        this.keep = keep;
        setHeaderTitle(what.title);
        how.setItems(REPLACE, ADD);
        how.setValue(ADD);
        how.setVisible(what == For.COLLECTION || what == For.PRODUCT);
        setWidth("min(56em, 95vw)");
        text.setWidthFull();
        text.setHeight("18em");
        text.setPlaceholder("2x Name\n...");
        if (what == For.PRODUCT) {
            text.setLabel("Cards");
            text.setPlaceholder("Name\n2x Another name\n...");
        }
        text.setHelperText(what == For.PRODUCT ? "A card on each line, with a number in front when there are several; or any deck list" : what == For.COLLECTION
                ? "The text export of VDB's inventory, or any deck list" : "The text export of VDB, Amaranth, Lackey or JOL, or a deck of the tournament winning deck archive; or a link of VDB's \"Deck-in-URL\"");
        Upload upload = new Upload(UploadHandler.inMemory((metadata, bytes) -> readFile(metadata.fileName(), bytes)));
        upload.setMaxFiles(one ? 1 : 200);
        upload.setMaxFileSize(20_000_000);
        upload.setAcceptedFileTypes(one || what == For.PRODUCT ? new String[]{".txt"} : new String[]{".txt", ".zip"});
        upload.setDropAllowed(true);
        upload.setWidthFull();
        upload.addFileRejectedListener(e -> problem(e.getErrorMessage()));
        problem.addClassName("deck-problem");
        input = new VerticalLayout(text, upload);
        input.setPadding(false);
        preview.setPadding(false);
        preview.setSpacing(false);
        add(problem, how, input, preview);
        read.addThemeVariants(ButtonVariant.PRIMARY);
        save.addThemeVariants(ButtonVariant.PRIMARY);
        getFooter().add(new Button("Cancel", e -> close()), back, read, save);
        begin();
    }

    /** The cards read take the place of those there are; else they are added to them. */
    boolean replaces() {
        return REPLACE.equals(how.getValue());
    }

    static String label(Ir.CardProgram p) {
        return CardPanel.name(p) + (p.traits().crypt() ? " (vampire, group " + p.traits().group() + ")" : "") + CardNames.number(p);
    }

    private void begin() {
        entries.clear();
        preview.removeAll();
        input.setVisible(true);
        problem("");
        refresh();
    }

    private void problem(String s) {
        problem.setText(s);
        problem.setVisible(!s.isEmpty());
    }

    private void readText() {
        if (text.isEmpty()) {
            problem("Paste a deck list, or choose a file.");
            return;
        }
        try {
            DeckList linked = DeckLink.read(text.getValue(), registry);
            show(linked != null ? List.of(linked) : DeckImport.read("Unnamed deck", what == For.PRODUCT ? CardLines.list(text.getValue(), registry) : text.getValue(), registry), "the text");
        } catch (IOException e) {
            problem(e.getMessage());
        }
    }

    private void readFile(String name, byte[] bytes) {
        try {
            show(what == For.PRODUCT ? DeckImport.read(name, CardLines.list(DeckImport.text(bytes), registry), registry) : DeckImport.read(name, bytes, registry), name);
        } catch (IOException e) {
            problem(e.getMessage());
        } catch (RuntimeException e) {
            log.warn("{} could not be read as deck lists", name, e);
            problem(name + " could not be read.");
        }
    }

    /** Adds to the preview: the files of one upload come one after another. */
    private void show(List<DeckList> decks, String from) {
        if (decks.isEmpty()) {
            problem("There is no deck list in " + from + ".");
            return;
        }
        if (one) {
            entries.clear();
            preview.removeAll();
        }
        for (DeckList d : one ? decks.subList(0, 1) : decks) {
            if (entries.size() < DeckImport.MAX_DECKS) {
                Entry e = new Entry(d);
                entries.add(e);
                preview.add(e.component);
            }
        }
        input.setVisible(false);
        problem("");
        refresh();
    }

    private void refresh() {
        boolean read = !entries.isEmpty();
        long chosen = entries.stream().filter(e -> e.chosen.getValue()).count();
        this.read.setVisible(!read);
        back.setVisible(read);
        save.setVisible(read);
        save.setEnabled(chosen > 0);
        save.setText(one ? "Save as a new version" : what == For.PRODUCT ? "Put them in" : what == For.COLLECTION ? "Import the cards" : chosen == 1 ? "Import the deck" : "Import " + chosen + " decks");
    }

    private void save() {
        List<DeckList> out = entries.stream().filter(e -> e.chosen.getValue())
                .map(e -> new DeckList(e.name.isEmpty() ? e.list.name() : e.name.getValue(), e.list.author(), e.list.description(), e.list.lines())).toList();
        close();
        keep.accept(out);
    }
}
