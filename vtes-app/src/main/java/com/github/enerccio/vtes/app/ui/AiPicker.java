package com.github.enerccio.vtes.app.ui;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.ui.dialogs.AIDialog;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.select.Select;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;

/** Chooses one of the user's AIs, with buttons to change it and to add one; read afresh each time it is shown. */
@Configurable(preConstruction = true)
public class AiPicker extends HorizontalLayout {

    private static final Logger log = LoggerFactory.getLogger(AiPicker.class);

    @Autowired
    private AIService ais;

    private final Select<AI> model = new Select<>();
    private final Button edit = new Button("Edit", VaadinIcon.EDIT.create(), e -> open(this.model.getValue()));

    public AiPicker(String label) {
        model.setLabel(label);
        model.setWidth("22em");
        model.setMaxWidth("100%");
        model.setItemLabelGenerator(AI::getName);
        model.setPlaceholder("Add one first");
        add(model, edit, new Button("New AI", VaadinIcon.PLUS.create(), e -> open(null)));
        setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        setVisible(false);
    }

    /** The AI chosen, or null when there is none. */
    public AI value() {
        return model.getValue();
    }

    /** Chooses the AI with that uuid, when it is there. */
    public void choose(String uuid) {
        model.getListDataView().getItems().filter(a -> a.getUuid().equals(uuid)).findFirst().ifPresent(model::setValue);
    }

    /** @param run after another AI is chosen */
    public void onChange(Runnable run) {
        model.addValueChangeListener(e -> run.run());
    }

    /** Shows it when an AI is needed. */
    public void needed(boolean needed) {
        if (needed && !isVisible()) {
            refresh(null);
        }
        setVisible(needed);
    }

    /** @param chosen the uuid of the AI to select, null to keep the choice */
    private void refresh(String chosen) {
        String keep = chosen != null ? chosen : model.getValue() == null ? null : model.getValue().getUuid();
        List<AI> all;
        try {
            all = ais.findAllForUser();
        } catch (Exception e) {
            log.error("The AIs could not be read", e);
            Notification.show("The AIs could not be read: " + e.getMessage());
            return;
        }
        model.setItems(all);
        all.stream().filter(a -> a.getUuid().equals(keep)).findFirst().or(() -> all.stream().findFirst()).ifPresent(model::setValue);
        edit.setEnabled(!all.isEmpty());
    }

    private void open(AI ai) {
        AIDialog d = new AIDialog(ai);
        d.setOnSave(() -> refresh(ai == null ? null : ai.getUuid()));
        d.create();
        if (!d.isOpened()) {
            d.open();
        }
    }
}
