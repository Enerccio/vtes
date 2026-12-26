package com.github.enerccio.vtes.app.ui.play;

import com.vaadin.flow.component.notification.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Something the user asked of a table of several people. */
@FunctionalInterface
interface TablesWork {

    Logger LOG = LoggerFactory.getLogger(TablesWork.class);

    void run() throws Exception;

    /** Does it, or says why it can't be done. */
    static void run(String what, TablesWork work) {
        try {
            work.run();
        } catch (IllegalArgumentException | SecurityException e) {
            Notification.show(e.getMessage(), 8000, Notification.Position.MIDDLE);
        } catch (Exception e) {
            LOG.error("A table could not be {}", what, e);
            Notification.show("The table could not be " + what + ": " + e.getMessage(), 8000, Notification.Position.MIDDLE);
        }
    }
}
