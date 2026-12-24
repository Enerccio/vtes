package com.github.enerccio.vtes.app.ui.players;

import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.ui.AiPicker;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** A new computer player, or a change to one of the user's. */
@Configurable(preConstruction = true)
class PlayerDialog extends Dialog {

    @Autowired
    private PlayerService players;

    @Autowired
    private ClaudeAccess claude;

    private final TextField name = new TextField("Name");
    private final Select<Bot> bot = new Select<>();
    private final AiPicker ai = new AiPicker("AI");
    private final TextArea manner = new TextArea("How it likes to play (optional)");
    private final Checkbox shared = new Checkbox("Share with every user");

    /** @param player null for a new one */
    PlayerDialog(ComputerPlayer player, Runnable saved) {
        setHeaderTitle(player == null ? "New computer player" : player.getName());
        setWidth("min(40em, 95vw)");
        name.setMaxLength(PlayerService.NAME);
        name.setWidthFull();
        name.setHelperText("Everybody who replays a game of yours sees it");
        boolean admin = claude.allowed();
        bot.setLabel("Played by");
        bot.setItems(Bot.values());
        bot.setItemLabelGenerator(b -> b == Bot.LOCAL ? "One of my AIs" : b == Bot.CLAUDE && !admin ? b.label() + " (administrators only)" : b.label());
        bot.setItemEnabledProvider(b -> b != Bot.CLAUDE || admin);
        bot.setWidthFull();
        manner.setMaxLength(PlayerService.MANNER);
        manner.setValueChangeMode(ValueChangeMode.EAGER);
        manner.setPlaceholder("For example: patient, keeps every deal, loves votes and never bleeds without a plan.");
        manner.setWidthFull();
        manner.addValueChangeListener(e -> count());
        ai.setWrap(true);
        shared.setHelperText("Others can play with it, and it remembers apart for each of them: they don't see what it notes at your table, nor you what it notes at theirs.");
        bot.addValueChangeListener(e -> {
            ai.needed(e.getValue() == Bot.LOCAL);
            boolean model = e.getValue() != null && e.getValue().model();
            manner.setVisible(model);
            bot.setHelperText(model ? "A model writes down what it learned after each game" : "A bot has no memory and plays every game afresh");
        });
        if (player == null) {
            bot.setValue(admin ? Bot.CLAUDE : Bot.LOCAL);
        } else {
            name.setValue(player.getName());
            bot.setValue(player.getBot());
            ai.choose(player.getAi());
            manner.setValue(player.getManner() == null ? "" : player.getManner());
            shared.setValue(player.isShared());
        }
        count();
        VerticalLayout form = new VerticalLayout(name, bot, ai, manner, shared);
        form.setPadding(false);
        add(form);
        Button save = new Button("Save", e -> {
            PlayerService.Sheet sheet = new PlayerService.Sheet(name.getValue(), bot.getValue(), ai.value() == null ? null : ai.value().getUuid(),
                    bot.getValue() != null && bot.getValue().model() ? manner.getValue() : player == null ? null : player.getManner(), shared.getValue());
            if (PlayersView.run("saved", () -> {
                if (player == null) {
                    players.create(sheet);
                } else {
                    players.change(player.getUuid(), sheet);
                }
            })) {
                close();
                saved.run();
            }
        });
        save.setDisableOnClick(true); // a double click makes one player
        save.addClickListener(e -> save.setEnabled(true));
        save.addThemeVariants(ButtonVariant.PRIMARY);
        getFooter().add(new Button("Cancel", e -> close()), save);
        name.focus();
    }

    private void count() {
        manner.setHelperText(manner.getValue().length() + " of " + PlayerService.MANNER + " characters");
    }
}
