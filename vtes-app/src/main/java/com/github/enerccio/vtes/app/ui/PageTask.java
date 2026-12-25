package com.github.enerccio.vtes.app.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;

/**
 * What a page does when something it shows was changed by somebody else. The task runs on whatever thread has the page's session at hand, also on one that answers a request of another
 * user; the platform's session scope sees to it that the current user is the page's own there.
 */
public final class PageTask {

    private PageTask() {
    }

    /** Has the page do it soon, as its own user; nothing when the page is gone. */
    public static void access(UI ui, Runnable task) {
        try {
            ui.access(task::run);
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }
}
