package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.app.cards.Look;
import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.app.cards.draw.CardPainter;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.compile.ScriptTraits;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.component.tabs.TabsVariant;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.stream.Stream;

/**
 * One card. For its designer: a form with what stands on it, its script with what the compiler says, and its picture as it is being written;
 * every change is kept as the draft, whatever state it is in, and decks have the last version that was published. The form and the script
 * are two sides of one text ({@link ScriptTraits}). For others: the published card, to look at and to copy.
 */
@Configurable(preConstruction = true)
public class CardEditView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(CardEditView.class);

    /** The decks named before the rest is only counted. */
    private static final int DECKS = 5;

    @Autowired
    private CustomCardService service;

    @Autowired
    private CustomCardImages images;

    @Autowired
    private DeckService decks;

    @Autowired
    private ScriptHelp words;

    private String uuid;
    private Own own;
    /** The draft as this page last saw it. */
    private String seen;
    /** Another window changed the card: nothing is kept until the user chose which one stays. */
    private boolean stale;
    private String script = "";
    private Look look = Look.DEFAULT;
    private CardScripts.Result compiled;

    private final H2 title = new H2();
    private final Span state = new Span();
    private final Div other = new Div();
    private final TraitForm form = new TraitForm(this::formChanged);
    private final Div locked = new Div();
    private final ScriptField editor = new ScriptField(this::scriptChanged);
    private final Div messages = new Div();
    private final Image picture = new Image();
    private final Div pictureProblems = new Div();
    private final LookPanel looks = new LookPanel(this::lookChanged, this::artChanged);
    private final TryPanel tries = new TryPanel();
    private final HelpPanel help = new HelpPanel(this::insert);
    private final WriterPanel writer = new WriterPanel(() -> script, this::written);
    private final Tabs tabs = new Tabs();
    private final Tab formTab = new Tab("Card");
    private final Tab scriptTab = new Tab("Script");
    private final Tab pictureTab = new Tab("Picture, help, assistant");

    public CardEditView() {
        setSizeFull();
        addClassName("card-edit");
        title.addClassName("deck-name");
        state.addClassName("card-state");
        other.addClassNames("deck-problem", "card-stale");
        locked.addClassNames("deck-problem", "card-locked");
        messages.addClassName("script-messages");
        pictureProblems.addClassName("deck-problem");
        picture.addClassName("card-image");
        picture.setAlt("The card as it is now");
        editor.setSizeFull();
        editor.words(words.all());
        editor.onWord(w -> {
            if (help.isVisible()) {
                help.word(w);
            }
        });
        form.addComponentAsFirst(locked);
        form.add("Picture and flavour text", looks, true);
        tabs.add(formTab, scriptTab, pictureTab);
        tabs.addClassName("card-tabs");
        tabs.addSelectedChangeListener(e -> front());
    }

    /** Puts text of the help into the script, which comes to the front to show it. */
    private void insert(String text) {
        tabs.setSelectedTab(scriptTab);
        editor.insert(text);
    }

    /** Which part is in front on a window too narrow for all: the style sheet hides the others ("card-edit"). */
    private void front() {
        Tab t = tabs.getSelectedTab();
        getElement().setAttribute("front", t == scriptTab ? "script" : t == pictureTab ? "picture" : "form");
    }

    public void show(String id) {
        uuid = id;
        load();
    }

    private void load() {
        removeAll();
        stale = false;
        other.setVisible(false);
        try {
            own = service.own(uuid);
            if (own != null) {
                edit();
                return;
            }
            Published p = service.visible(uuid);
            if (p == null) {
                add(new H2("There is no such card"), new Span("It was deleted, or it isn't shared with you."), new Anchor("cards", "All custom cards"));
            } else {
                read(p);
            }
        } catch (Exception e) {
            log.error("The custom card {} could not be shown", uuid, e);
            add(new Span("The card could not be read: " + e.getMessage()));
        }
    }

    // ---- somebody else's ----------------------------------------------------------------------------------------

    private void read(Published p) throws Exception {
        title.setText(p.name());
        Span by = new Span("by " + p.owner());
        Button copy = new Button("Copy to my cards", VaadinIcon.COPY.create(), e -> copy(p.number()));
        copy.addThemeVariants(ButtonVariant.PRIMARY);
        HorizontalLayout head = new HorizontalLayout(title, by, copy, new Anchor("cards", "All custom cards"));
        head.setWrap(true);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        Image image = new Image("card-image/" + p.number() + ".jpg", p.name());
        image.addClassName("card-image");
        Pre text = new Pre(p.version().getScript());
        text.addClassName("card-script");
        Div both = new Div(new Div(image), text);
        both.addClassName("card-read");
        add(head, both);
        expand(both);
    }

    private void copy(int number) {
        run("copied", () -> {
            Own made = images.copy(number);
            getUI().ifPresent(ui -> ui.navigate("cards/" + made.card().getUuid()));
        });
    }

    // ---- the designer's -----------------------------------------------------------------------------------------

    private void edit() {
        HorizontalLayout head = new HorizontalLayout(title, state);
        head.setWrap(true);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);

        Button publish = new Button("Publish", VaadinIcon.CHECK.create(), e -> publish());
        publish.addThemeVariants(ButtonVariant.PRIMARY);
        publish.setTooltipText("Make the card as it is now the version that is used");
        Checkbox share = new Checkbox("Shared with everybody", own.card().isShared());
        Tooltip.forComponent(share).withPosition(Tooltip.TooltipPosition.TOP).setText("Every user of this app can see, copy and use the published card");
        share.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            if (e.getValue()) {
                run("shared", () -> service.share(uuid, true));
                refreshState();
            } else {
                unshare(share);
            }
        });
        Button versions = quiet("Versions", VaadinIcon.TIME_BACKWARD, () -> new VersionsDialog(service, uuid, this::load).open());
        Button copy = quiet("Copy", VaadinIcon.COPY, () -> copy(own.card().getNumber()));
        copy.setTooltipText("A new card that begins as this one");
        Button delete = quiet("Delete", VaadinIcon.TRASH, this::delete);
        Anchor export = new Anchor(DownloadHandler.fromInputStream(e -> {
            try {
                byte[] file = images.file(own.card().getUuid());
                return new DownloadResponse(new ByteArrayInputStream(file), own.card().getName().replaceAll("[^\\p{L}\\p{N} .,&()'_-]", "_") + ".zip", "application/zip", file.length);
            } catch (Exception x) {
                log.error("The custom card {} could not be exported", uuid, x);
                return DownloadResponse.error(500);
            }
        }), "");
        Button file = quiet("Export", VaadinIcon.DOWNLOAD, () -> {
        });
        file.setTooltipText("The card as it is now with its art, as a file that \u201cImport a card\u201d reads in any copy of this app");
        export.add(file);
        HorizontalLayout buttons = new HorizontalLayout(publish, share, versions, copy, export, delete, new Anchor("cards", "All custom cards"));
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        buttons.addClassName("deck-buttons");

        Div scriptPart = new Div(new TextTools(editor), editor, messages);
        scriptPart.addClassNames("card-part", "part-script");
        Div formPart = new Div(form);
        formPart.addClassNames("card-part", "part-form");
        Div shown = new Div(picture, pictureProblems, tries, notes());
        shown.addClassName("picture-content");
        Tab pictures = new Tab("Picture and tests");
        Tab helps = new Tab("Help");
        Tab writes = new Tab("Assistant");
        Tabs beside = new Tabs(pictures, helps, writes);
        beside.addClassName("beside-tabs");
        beside.addThemeVariants(TabsVariant.LUMO_SMALL, TabsVariant.LUMO_HIDE_SCROLL_BUTTONS);
        beside.addSelectedChangeListener(e -> {
            shown.setVisible(beside.getSelectedTab() == pictures);
            help.setVisible(beside.getSelectedTab() == helps);
            writer.setVisible(beside.getSelectedTab() == writes);
        });
        help.setVisible(false);
        writer.setVisible(false);
        Div picturePart = new Div(beside, shown, help, writer);
        picturePart.addClassNames("card-part", "part-picture");
        Div parts = new Div(formPart, scriptPart, picturePart);
        parts.addClassName("card-parts");
        add(head, buttons, other, tabs, parts);
        expand(parts);
        front();

        seen = own.state();
        script = own.card().getDraft();
        look = own.card().look();
        editor.value(script);
        looks.show(look);
        tries.show(uuid);
        writer.show(uuid);
        show(true);
    }

    private static Button quiet(String text, VaadinIcon icon, Runnable todo) {
        Button b = new Button(text, icon.create(), e -> todo.run());
        b.addThemeVariants(ButtonVariant.TERTIARY);
        return b;
    }

    private void scriptChanged(String now) {
        script = now;
        keep(true);
    }

    /** Takes a script that a model wrote; false while another window's is in the way. */
    private boolean written(String now) {
        if (stale) {
            Notification.show("Choose first which of the two cards stays.");
            return false;
        }
        script = now;
        editor.value(script);
        keep(true);
        return !stale;
    }

    private void formChanged(String name, Ir.Traits traits) {
        String was = ScriptTraits.read(script).name();
        script = ScriptTraits.write(script, name.isBlank() ? was : name.replaceAll("\\s+", " ").strip(), traits);
        editor.value(script);
        keep(false);
    }

    private void lookChanged(Look now) {
        look = now;
        keep(false);
    }

    /** @param file what the user sent, null to take the art away */
    private void artChanged(byte[] file) {
        if (stale) {
            Notification.show("Choose first which of the two cards stays.");
            return;
        }
        run("given the picture", () -> {
            if (file == null) {
                images.noArt(uuid);
            } else {
                images.art(uuid, file);
            }
            look = look.crop(null);
            own = service.own(uuid);
            seen = own.state();
            keep(false);
            looks.show(look);
        });
    }

    /** Keeps the draft as it is now and shows what comes of it. */
    private void keep(boolean typed) {
        if (!stale) {
            try {
                own = service.draft(uuid, script, look, seen);
                seen = own.state();
            } catch (CustomCardService.Stale e) {
                conflict();
            } catch (Exception e) {
                log.warn("The draft of {} was not kept", uuid, e);
                messages.removeAll();
                messages.add(new Div("This is not saved: " + e.getMessage()));
                return;
            }
        }
        show(typed);
    }

    /** Two windows wrote on the card. */
    private void conflict() {
        stale = true;
        other.removeAll();
        Button theirs = new Button("Load the other one", e -> load());
        Button mine = new Button("Keep this one", e -> run("kept", () -> {
            own = service.draft(uuid, script, look);
            load();
        }));
        other.add(new Span("This card was changed in another window. What you write here is not saved until you choose: "), theirs, mine);
        other.setVisible(true);
    }

    /**
     * The page as the script is now.
     *
     * @param fill the form did not write it: it is filled from it
     */
    private void show(boolean fill) {
        compiled = CardScripts.compileCustom(own.card().getNumber(), script, own.published() == null ? null : own.card().isCrypt());
        ScriptTraits.Read r = ScriptTraits.read(script);
        locked.setVisible(r.traits() == null);
        form.lock(r.traits() == null);
        if (r.traits() == null) {
            locked.setText("The fields are locked while the script's traits can't be read" + (r.line() > 0 ? " (line " + r.line() + ")" : "") + ": " + r.problem() + ".");
        } else if (fill) {
            form.show(r.name(), r.traits());
        }
        title.setText(own.card().getName());
        showMessages();
        showPicture();
        refreshState();
        tries.changed(compiled.ok());
        writer.changed();
    }

    private void showMessages() {
        editor.marks(compiled.diagnostics());
        messages.removeAll();
        List<Diagnostic> all = compiled.diagnostics();
        if (all.isEmpty()) {
            Div fine = new Div("The script has no errors.");
            fine.addClassName("script-fine");
            messages.add(fine);
        }
        for (Diagnostic d : all) {
            Button b = new Button("Line " + d.pos().line() + ": " + d.message(), e -> {
                tabs.setSelectedTab(scriptTab);
                editor.goTo(d.pos().line(), d.pos().column());
            });
            b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            b.addClassNames("script-message", d.severity() == Diagnostic.Severity.ERROR ? "error" : "warning");
            messages.add(b);
        }
        long errors = compiled.errors().size();
        scriptTab.setLabel(errors == 0 ? "Script" : "Script (" + errors + (errors == 1 ? " error)" : " errors)"));
    }

    private void showPicture() {
        pictureProblems.removeAll();
        if (stale) {
            pictureProblems.add(new Div("The picture is the other window's."));
            return;
        }
        try {
            CustomCardImages.Picture p = images.draft(uuid);
            if (p == null) {
                pictureProblems.add(new Div(picture.getSrc().isEmpty() ? "The script can't be read, so there is no picture." : "The script can't be read: this is the last picture."));
                picture.setVisible(!picture.getSrc().isEmpty());
            } else {
                picture.setVisible(true);
                picture.setSrc("card-image/draft/" + uuid + ".jpg?v=" + p.key());
                p.problems().forEach(x -> pictureProblems.add(new Div(x)));
            }
            String art = images.artKey(uuid);
            looks.art(art == null ? null : "card-image/art/" + uuid + ".jpg?v=" + art, CardPainter.ratio(crypt()));
        } catch (Exception e) {
            log.error("The custom card {} could not be drawn", uuid, e);
            pictureProblems.add(new Div("The picture could not be drawn: " + e.getMessage()));
        }
    }

    private boolean crypt() {
        return compiled.scripts().cards().isEmpty() ? own.card().isCrypt() : compiled.scripts().cards().getFirst().traits().crypt();
    }

    private void refreshState() {
        try {
            own = stale ? own : service.own(uuid);
        } catch (Exception e) {
            log.warn("The state of {} can't be read", uuid, e);
        }
        state.setText(stale ? "Not saved" : state(own) + " \u00b7 every change is saved");
    }

    /** "Version 3, changed since", for a list too. */
    static String state(Own o) {
        return (o.published() == null ? "Not published yet" : o.changed() ? "Version " + o.published().getNumber() + ", changed since" : "Version " + o.published().getNumber())
                + (o.card().isShared() ? o.published() == null ? ", will be shared" : ", shared" : "");
    }

    private void publish() {
        if (stale) {
            Notification.show("Choose first which of the two cards stays.");
            return;
        }
        new PublishDialog(uuid, own, version -> {
            refreshState();
            Notification.show("Published as version " + version + ".");
        }).open();
    }

    /** Asks first when others use the card. */
    private void unshare(Checkbox share) {
        run("unshared", () -> {
            DeckService.Holding held = decks.holding(own.card().getNumber());
            if (held.others() == 0 && held.shared() == 0) {
                service.share(uuid, false);
                refreshState();
                return;
            }
            ConfirmDialog d = new ConfirmDialog("Stop sharing " + own.card().getName() + "?", String.join(" ", Stream.of(others(held),
                    held.shared() == 0 ? "" : (held.shared() == 1 ? "A deck of yours that you share has" : held.shared() + " decks of yours that you share have")
                            + " it: other users still see the deck, but can't play it.").filter(x -> !x.isEmpty()).toList()), "Stop sharing", e -> {
                run("unshared", () -> service.share(uuid, false));
                refreshState();
            });
            d.setCancelable(true);
            d.addCancelListener(e -> share.setValue(true));
            d.open();
        });
    }

    /** What other users lose with the card, empty when nobody else has it in a deck. */
    static String others(DeckService.Holding held) {
        return held.others() == 0 ? "" : (held.others() == 1 ? "Another user has" : held.others() + " other users have") + " it in decks, which can't be played without it.";
    }

    /** Which decks a card is in, for the question whether it may go; empty when it is in none. */
    static String held(DeckService.Holding held) {
        List<String> own = held.own();
        return (own.isEmpty() ? "" : " It is in " + (own.size() == 1 ? "a deck" : own.size() + " decks") + " of yours, which can't be played without it: "
                + String.join(", ", own.stream().limit(DECKS).toList()) + (own.size() > DECKS ? " and others." : ".")) + (held.others() == 0 ? "" : " " + others(held));
    }

    private void delete() {
        run("deleted", () -> {
            ConfirmDialog d = new ConfirmDialog("Delete " + own.card().getName() + "?", "It goes to the trash of the card designer, where you can restore it."
                    + held(decks.holding(own.card().getNumber())), "Delete", e -> run("deleted", () -> {
                service.trash(uuid, true);
                getUI().ifPresent(ui -> ui.navigate("cards"));
            }));
            d.setCancelable(true);
            d.setConfirmButtonTheme("error primary");
            d.open();
        });
    }

    private Details notes() {
        String[] last = {own.card().getNotes() == null ? "" : own.card().getNotes()};
        TextArea t = new TextArea();
        t.setAriaLabel("Notes");
        t.setPlaceholder("For yourself: ideas, what to change");
        t.setWidthFull();
        t.setMaxLength(20_000);
        t.setValue(last[0]);
        t.setValueChangeMode(ValueChangeMode.LAZY);
        t.addValueChangeListener(e -> run("given its notes", () -> {
            try {
                service.notes(uuid, e.getValue(), last[0]);
                last[0] = e.getValue();
                t.setInvalid(false);
            } catch (CustomCardService.Stale s) {
                t.setErrorMessage("The notes were changed in another window: they are not saved here. Copy what you wrote, then load the page again.");
                t.setInvalid(true);
            }
        }));
        Details d = new Details("Notes", t);
        d.setWidthFull();
        d.setOpened(!last[0].isBlank());
        return d;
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
            log.error("A custom card could not be {}", what, e);
            Notification.show("The card could not be " + what + ": " + e.getMessage(), 6000, Notification.Position.MIDDLE);
        }
    }
}
