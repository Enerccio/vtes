package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.llm.commons.domain.service.UpdateService;
import com.github.enerccio.llm.commons.domain.service.UpdateService.UpdateStatus;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.UpdatePanel;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Duration;

/**
 * The update of a Docker server from the home page (administrators only): the platform's {@link UpdatePanel} with what runs, the newest
 * commit, the button and the log of the last update. The watcher on the server ({@code tools/update-watcher}) writes files the page reads,
 * so the tile reads them again while it is open. A server on which no watcher ever ran (a developer's, one without Docker) has no such tile.
 */
@Configurable(preConstruction = true)
public class UpdateTile extends Div {

    private static final Logger log = LoggerFactory.getLogger(UpdateTile.class);
    private static final Duration LOOK = Duration.ofSeconds(10);

    @Autowired
    private UpdateService updates;

    private final UpdatePanel panel = new UpdatePanel();
    private Thread looking;

    public UpdateTile() {
        addClassNames("vtes-tile", "vtes-update");
        setWidthFull();
        try {
            add(new H3("Update"), new Paragraph("The newest version from Git is built while this one keeps running, then the app restarts with it. Games and tests "
                    + "that are being played end, saved games stay."), panel.create());
            setVisible(watched(updates.getStatus()));
        } catch (Exception e) {
            log.error("The state of the updates could not be read", e);
            setVisible(false);
        }
    }

    /** Whether a watcher has looked after this server, also one that has stopped: then the tile says so. */
    static boolean watched(UpdateStatus status) {
        return status.checked() != null;
    }

    private void look() {
        try {
            panel.refresh();
        } catch (Exception e) {
            log.warn("The state of the updates could not be read", e);
        }
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        if (!isVisible()) {
            return;
        }
        UI ui = attachEvent.getUI();
        looking = Thread.ofVirtual().name("update-tile").start(() -> {
            try {
                while (true) {
                    Thread.sleep(LOOK);
                    ui.access(this::look);
                }
            } catch (InterruptedException | UIDetachedException e) {
                // the page is gone
            }
        });
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (looking != null) {
            looking.interrupt();
            looking = null;
        }
        super.onDetach(detachEvent);
    }
}
