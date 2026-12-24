package com.github.enerccio.vtes.app.ui.players;

import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.Memory;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.bots.llm.PlayerMind;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** What a computer player remembers of its games with the user: to read, change, clear and forget, with its earlier versions. */
@Configurable(preConstruction = true)
class MemoryDialog extends Dialog {

    @Autowired
    private PlayerService players;

    private final String player;
    private final Runnable changed;
    private final Checkbox learning = new Checkbox("It writes down what it learned after each game");
    private final Select<Memory.Version> version = new Select<>();
    private final TextArea text = new TextArea();
    private final Span none = new Span("It remembers nothing yet. You can write something for it to begin with.");
    private final Button save = new Button("Save", e -> save());
    private final Button clear = new Button("Clear", e -> clear());
    private final Button forget = new Button("Forget everything", e -> forget());
    private Memory memory;

    MemoryDialog(ComputerPlayer p, Runnable changed) {
        this.player = p.getUuid();
        this.changed = changed;
        setHeaderTitle("What " + p.getName() + " remembers");
        setWidth("min(52em, 95vw)");
        Paragraph about = new Paragraph("Of its games with you: playing, the decks it met, and how you and other players play. Only you see it. It reads it before each game, whatever deck it plays,"
                + " and it doesn't change during a game. What it knows about a deck of its own is on the Strategy page.");
        about.addClassName("deck-facts");
        version.setLabel("Version");
        version.setItemLabelGenerator(v -> v.number() + " \u00b7 " + PlayersView.from(v) + (v.about() == null ? "" : " \u00b7 " + v.about()));
        version.setWidthFull();
        version.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                text.setValue(e.getValue().text());
                refresh();
            }
        });
        text.setWidthFull();
        text.setMinHeight("12em");
        text.setMaxHeight("50vh");
        text.setMaxLength(PlayerMind.BUDGET);
        text.setValueChangeMode(ValueChangeMode.LAZY);
        text.setAriaLabel("The memory");
        text.addValueChangeListener(e -> refresh());
        learning.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                PlayersView.run("changed", () -> players.learning(player, e.getValue()));
                changed.run();
            }
        });
        save.addThemeVariants(ButtonVariant.PRIMARY);
        clear.setTooltipText("It begins with nothing again; the versions stay here");
        forget.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR);
        forget.setTooltipText("Removes the memory with every version");
        VerticalLayout all = new VerticalLayout(about, learning, none, version, text);
        all.setPadding(false);
        all.setSpacing(false);
        add(all);
        getFooter().add(forget, clear, new Button("Close", e -> close()), save);
        load();
    }

    private void load() {
        PlayersView.run("read", () -> {
            PlayerService.Remembered r = players.memory(player);
            memory = r.memory();
            learning.setValue(r.learning());
            version.setItems(memory.versions());
            version.setVisible(!memory.versions().isEmpty());
            none.setVisible(memory.versions().isEmpty());
            if (memory.versions().isEmpty()) {
                text.setValue("");
            } else {
                version.setValue(memory.versions().getFirst());
                text.setValue(memory.text());
            }
            refresh();
        });
    }

    private void refresh() {
        boolean same = text.getValue().strip().equals(memory.text());
        boolean old = version.getValue() != null && version.getValue().number() != memory.last() && text.getValue().equals(version.getValue().text());
        text.setHelperText(text.getValue().length() + " of " + PlayerMind.BUDGET + " characters"
                + (same ? ", as it is now" : old ? ", an earlier version: save it to bring it back" : ", not saved"));
        save.setEnabled(!same);
        clear.setEnabled(!memory.text().isEmpty());
        forget.setEnabled(!memory.versions().isEmpty());
    }

    private void save() {
        keep(text.getValue(), "Saved: it is used from the next game on.");
    }

    private void clear() {
        keep("", "Cleared. The earlier versions are still here.");
    }

    private void keep(String now, String said) {
        if (PlayersView.run("changed", () -> players.write(player, memory.last(), now))) {
            Notification.show(said);
            load();
            changed.run();
        }
    }

    private void forget() {
        ConfirmDialog d = new ConfirmDialog("Forget everything?", "The memory and all its versions are removed. This can't be undone.", "Forget everything", e -> {
            if (PlayersView.run("changed", () -> players.forget(player))) {
                load();
                changed.run();
            }
        });
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }
}
