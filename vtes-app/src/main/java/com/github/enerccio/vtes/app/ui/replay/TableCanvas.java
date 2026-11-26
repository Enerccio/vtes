package com.github.enerccio.vtes.app.ui.replay;

import com.github.enerccio.vtes.app.replay.TableSnapshot;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;

/** The table drawn on a canvas in the browser ({@code frontend/vtes-table.js}); the server sends only the snapshot. */
@Tag("vtes-table")
@JsModule("./vtes-table.js")
public class TableCanvas extends Component implements HasSize {

    /** The seat drawn at the bottom, read straight; the others sit around the table. */
    public void viewSeat(int seat) {
        getElement().setProperty("viewSeat", seat);
    }

    /** Draw every seat upright, facing the viewer, instead of turned toward its Methuselah. */
    public void flip(boolean flip) {
        getElement().setProperty("flip", flip);
    }

    public void show(TableSnapshot table) {
        getElement().setProperty("state", table == null ? null : table.toJson());
    }
}
