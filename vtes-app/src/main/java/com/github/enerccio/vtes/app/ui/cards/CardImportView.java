package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CardImport;
import com.github.enerccio.vtes.app.cards.CardImport.Preview;
import com.github.enerccio.vtes.app.cards.CardImport.Result;
import com.github.enerccio.vtes.app.cards.CardImport.Row;
import com.github.enerccio.vtes.app.cards.CardWorks;
import com.github.enerccio.vtes.app.cards.ImportFile;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Imports cards: a file is sent, what is in it is shown with a choice for each card, and then it is imported while one may do something else. */
@Configurable(preConstruction = true)
public class CardImportView extends VerticalLayout {

    /** In MB: the art of some hundred cards. */
    private static final int MOST = Integer.getInteger("vtes.card-import-mb", 300);
    private static final String PAGE = "card-import";

    @Autowired
    private CardImport imports;

    @Autowired
    private CardWorks works;

    @Autowired
    private User currentUser;

    private final Div content = new Div();

    /** What the table shows of the cards. */
    private enum Which {
        ALL("All cards", _ -> true),
        READY("Without errors", Row::ready),
        DRAFTS("Come as drafts with something to do", r -> !r.ready()),
        THERE("Imported before", r -> r.status() != CardImport.Status.NEW),
        ART("Picture missing", r -> r.card().artMissing());

        private final String label;
        private final Predicate<Row> has;

        Which(String label, Predicate<Row> has) {
            this.label = label;
            this.has = has;
        }
    }

    public CardImportView() {
        setSizeFull();
        H2 title = new H2("Import cards");
        title.addClassName("deck-name");
        content.addClassName("import-content");
        add(new HorizontalLayout(title, new Anchor("cards", "All custom cards")), content);
        expand(content);
        CardWorks.Work<?> work = works.of(currentUser.getId(), PAGE);
        if (work == null) {
            ask(null);
        } else {
            follow(work);
        }
    }

    private void ask(String problem) {
        content.removeAll();
        Div help = new Div(new Div("A zip file with one of these:"),
                list("a card, or a whole set: what \u201cExport\u201d gives on their pages",
                        "the files of the card maker (pyvtesmaker): its JSON files, each beside its folder of pictures (\u201clibrary.json\u201d with \u201clibrary Arts\u201d). Each file becomes a set. "
                                + "The script tools/pack_card_maker.py of this app's source makes such a zip and puts the scripts of the cards in too"),
                new Div("You see first what is in it, and nothing is published."));
        Upload upload = new Upload();
        upload.setUploadHandler((UploadHandler) event -> {
            Path file = Files.createTempFile("vtes-import", ".zip");
            try (var in = event.getInputStream()) {
                Files.copy(in, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                if (Files.size(file) > (long) MOST << 20) {
                    throw new IOException("too large");
                }
            } catch (IOException e) {
                Files.deleteIfExists(file);
                event.getUI().access(() -> ask("The file did not arrive whole. Send it again."));
                return;
            }
            event.getUI().access(() -> look(file));
        });
        upload.setMaxFiles(1);
        upload.setMaxFileSize((int) Math.min(Integer.MAX_VALUE, (long) MOST << 20));
        upload.setAcceptedFileTypes(".zip", "application/zip");
        upload.setWidthFull();
        upload.addFileRejectedListener(e -> ask("The file is not taken: " + e.getErrorMessage() + " At most " + MOST + " MB, and a zip."));
        content.add(help, upload);
        if (problem != null) {
            Div p = new Div(problem);
            p.addClassName("deck-problem");
            content.add(p);
        }
    }

    private static com.vaadin.flow.component.html.UnorderedList list(String... items) {
        com.vaadin.flow.component.html.UnorderedList l = new com.vaadin.flow.component.html.UnorderedList();
        for (String i : items) {
            l.add(new com.vaadin.flow.component.html.ListItem(i));
        }
        return l;
    }

    private void look(Path file) {
        CardEditView.run("read", () -> follow(works.start(currentUser.getId(), PAGE, "Looking at the file", 0, w -> {
            ImportFile f = ImportFile.open(file);
            try {
                return imports.preview(f);
            } catch (Throwable e) {
                f.close();
                throw e;
            }
        }, null)));
    }

    private void follow(CardWorks.Work<?> work) {
        content.removeAll();
        content.add(new WorkBar(work, w -> {
            works.seen(w);
            if (w.failure() != null) {
                ask(w.failure());
            } else if (w.result() instanceof Preview p) {
                preview(p);
            } else if (w.result() instanceof Result r) {
                result(r, w.stopped());
            }
        }));
    }

    private void preview(Preview p) {
        content.removeAll();
        long ready = p.rows().stream().filter(Row::ready).count();
        long there = p.rows().stream().filter(r -> r.status() != CardImport.Status.NEW).count();
        long art = p.rows().stream().filter(r -> r.card().artMissing()).count();
        long clash = p.rows().stream().filter(r -> r.clash() != null).count();
        Div facts = new Div(new Div(p.rows().size() + (p.rows().size() == 1 ? " card: " : " cards: ") + ready + " with a script without errors, " + (p.rows().size() - ready)
                + " that come as drafts with something to do."));
        if (p.file().groups().stream().anyMatch(g -> g.name() != null)) {
            facts.add(new Div("Sets: " + String.join(", ", p.file().groups().stream().filter(g -> g.name() != null).map(g -> g.name() + " (" + g.cards().size() + ")").toList()) + "."));
        }
        if (there > 0) {
            facts.add(new Div(there + " of them " + (there == 1 ? "was" : "were") + " imported before. What you have changed here since is only overwritten when you tick the card."));
        }
        if (clash > 0) {
            facts.add(new Div(clash + (clash == 1 ? " has a name" : " have names") + " that another card has: " + (clash == 1 ? "it" : "they") + " can't be published before that is changed."));
        }
        if (art > 0) {
            facts.add(new Div("The picture of " + art + (art == 1 ? " card" : " cards") + " is not in the file."));
        }
        p.file().remarks().forEach(r -> facts.add(new Div(r)));
        Grid<Row> grid = new Grid<>();
        List<Row> rows = p.rows();
        grid.setItems(rows);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        ((com.vaadin.flow.component.grid.GridMultiSelectionModel<Row>) grid.getSelectionModel()).setDragSelect(true);
        grid.setItemSelectableProvider(Row::possible);
        grid.addColumn(r -> r.card().name()).setHeader("Card").setFlexGrow(2).setResizable(true);
        grid.addColumn(r -> r.group().name()).setHeader("Set").setFlexGrow(1).setResizable(true);
        grid.addComponentColumn(r -> {
            Div d = new Div(status(r));
            d.addClassName("import-remarks");
            return d;
        }).setHeader("Here").setFlexGrow(2).setResizable(true);
        grid.addComponentColumn(CardImportView::remarks).setHeader("What to know").setFlexGrow(5);
        grid.asMultiSelect().setValue(new java.util.HashSet<>(rows.stream().filter(Row::wanted).toList()));
        grid.addClassName("import-grid");
        Button go = new Button("", VaadinIcon.CHECK.create(), e -> {
            List<Row> chosen = rows.stream().filter(grid.getSelectedItems()::contains).toList();
            run(p, chosen);
        });
        go.addThemeVariants(ButtonVariant.PRIMARY);
        Runnable label = () -> {
            int n = grid.getSelectedItems().size();
            go.setText("Import " + n + (n == 1 ? " card" : " cards"));
            go.setEnabled(n > 0);
        };
        grid.addSelectionListener(e -> label.run());
        label.run();
        Button cancel = new Button("Another file", e -> {
            try {
                p.file().close();
            } catch (IOException x) {
                // it is only read
            }
            ask(null);
        });
        cancel.addThemeVariants(ButtonVariant.TERTIARY);
        Select<Which> which = new Select<>();
        which.setAriaLabel("Which cards");
        which.setItems(java.util.Arrays.stream(Which.values()).filter(w -> w == Which.ALL || rows.stream().anyMatch(w.has)).toList());
        which.setItemLabelGenerator(w -> w.label + " (" + rows.stream().filter(w.has).count() + ")");
        which.setValue(Which.ALL);
        which.addClassName("import-which");
        which.addValueChangeListener(e -> grid.getListDataView().setFilter(e.getValue().has::test));
        HorizontalLayout buttons = new HorizontalLayout(go, cancel, which);
        buttons.setWrap(true);
        content.add(facts, buttons, grid);
    }

    private static String status(Row r) {
        return switch (r.status()) {
            case NEW -> "new";
            case SAME -> "there already, as in the file";
            case UPDATED -> "there already, the file has another one";
            case CHANGED_HERE -> "changed here: importing overwrites that";
            case IN_TRASH -> "in your trash: restore it there first";
        };
    }

    private static Div remarks(Row r) {
        List<String> all = new ArrayList<>();
        if (r.clash() != null) {
            all.add(r.clash());
        }
        if (r.card().unfinished() != null) {
            all.add("Still to be done: " + r.card().unfinished());
        }
        r.errors().stream().limit(2).forEach(all::add);
        if (r.errors().size() > 2) {
            all.add("and " + (r.errors().size() - 2) + " more errors");
        }
        if (r.card().artMissing()) {
            all.add("The picture is missing.");
        }
        all.addAll(r.card().remarks());
        Div d = new Div();
        d.addClassName("import-remarks");
        all.forEach(a -> d.add(new Div(a)));
        return d;
    }

    private void run(Preview p, List<Row> chosen) {
        CardEditView.run("imported", () -> follow(works.start(currentUser.getId(), PAGE, "Importing cards", chosen.size(), w -> {
            try (ImportFile _ = p.file()) {
                return imports.run(p, chosen, w::stopped, w::done);
            }
        }, null)));
    }

    private void result(Result r, boolean stopped) {
        if (r.single() != null && r.troubles().isEmpty() && r.sets().isEmpty()) {
            getUI().ifPresent(ui -> ui.navigate("cards/" + r.single()));
            return;
        }
        content.removeAll();
        content.add(new Div((stopped ? "Stopped. " : "Done. ") + r.made() + (r.made() == 1 ? " card is new" : " cards are new") + (r.updated() == 0 ? "" : ", " + r.updated() + " updated")
                + ". None of them is published: \u201cPublish all\u201d on the page of a set does that for those without errors."));
        r.sets().forEach((name, uuid) -> content.add(new Div(new Anchor("card-sets/" + uuid, name))));
        if (!r.troubles().isEmpty()) {
            Div all = new Div(new Div("What went wrong:"));
            all.addClassName("import-remarks");
            for (CardImport.Trouble t : r.troubles()) {
                all.add(new Div(t.uuid() == null ? new Span(t.name()) : new Anchor("cards/" + t.uuid(), t.name()), new Span(": " + t.what())));
            }
            content.add(all);
        }
        content.add(new Button("Import another file", e -> ask(null)));
    }
}
