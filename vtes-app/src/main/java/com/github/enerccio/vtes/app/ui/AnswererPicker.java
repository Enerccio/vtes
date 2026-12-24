package com.github.enerccio.vtes.app.ui;

import com.github.enerccio.vtes.app.assistant.Assistant.Choice;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;

/** Chooses which model answers: one of the user's AIs, or Claude for administrators. Folded up, it says who it is. */
@Configurable(preConstruction = true)
public class AnswererPicker extends NativeDetails {

    @Autowired
    private ClaudeAccess access;

    private final Select<Boolean> claude = new Select<>();
    private final AiPicker ai = new AiPicker("AI");

    public AnswererPicker() {
        boolean admin = access.allowed();
        claude.setLabel("Who");
        claude.setItems(admin ? List.of(false, true) : List.of(false));
        claude.setItemLabelGenerator(c -> c ? "Claude Sonnet" : "One of my AIs");
        claude.setValue(false);
        claude.setWidth("10em");
        claude.setVisible(admin);
        claude.addValueChangeListener(e -> {
            ai.needed(!e.getValue());
            answers();
        });
        ai.onChange(this::answers);
        claude.setTooltipText(ClaudeAccess.WHY);
        ai.needed(true);
        ai.setWrap(true);
        Div who = new Div(claude, ai);
        who.addClassName("trial-form");
        setContent(who);
        answers();
        setOpen(ai.value() == null);
        addClassName("trial-setup");
    }

    private void answers() {
        boolean its = Boolean.TRUE.equals(claude.getValue());
        setSummaryText("Answered by: " + (its ? "Claude Sonnet" : ai.value() == null ? "no AI yet" : ai.value().getName()));
    }

    /** Who was chosen; when nobody is, null, and the user is told to. */
    public Choice value() {
        if (claude.isVisible() && Boolean.TRUE.equals(claude.getValue())) {
            return Choice.CLAUDE;
        }
        if (ai.value() == null) {
            setOpen(true);
            Notification.show("Choose the AI that answers, or add one.");
            return null;
        }
        return new Choice(ai.value().getUuid());
    }
}
