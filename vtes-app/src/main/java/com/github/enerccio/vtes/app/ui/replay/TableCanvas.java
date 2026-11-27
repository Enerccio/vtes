package com.github.enerccio.vtes.app.ui.replay;

import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.replay.TableSnapshot;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.shared.Registration;

import java.util.function.BiConsumer;

/** The table drawn on a canvas in the browser ({@code frontend/vtes-table.js}); the server sends only the snapshot. */
@Tag("vtes-table")
@JsModule("./vtes-table.js")
public class TableCanvas extends Component implements HasSize {

    /** The seat drawn at the bottom, read straight; the others sit around the table. */
    public void viewSeat(int seat) {
        getElement().setProperty("viewSeat", seat);
    }

    /** Lay the seats out upright, each in its place around the table, instead of turned toward its Methuselah. */
    public void upright(boolean upright) {
        getElement().setProperty("upright", upright);
    }

    /** In the turned (polygon) layout, draw the cards of seats that face away from the viewer turned 180 degrees. */
    public void flip(boolean flip) {
        getElement().setProperty("flip", flip);
    }

    /** What the game asks the player: its options are written on the cards (null: nothing is asked). */
    public void prompt(Prompt prompt) {
        getElement().setProperty("prompt", prompt == null ? null : prompt.toJson());
    }

    /** A line shown with the question: what happened to what the player asked. */
    public void notice(String notice) {
        getElement().setProperty("notice", notice == null ? "" : notice);
    }

    /** The player answered: the question's number and the option's id. */
    public Registration onAnswer(BiConsumer<Integer, String> listener) {
        return getElement().addEventListener("vtes-answer",
                e -> listener.accept((int) e.getEventData().get("event.detail.seq").asDouble(),
                        e.getEventData().get("event.detail.id").asString()))
                .addEventData("event.detail.seq").addEventData("event.detail.id");
    }

    /** Declines the question as the pass button would (next phase, no block, done). */
    public void pass() {
        getElement().callJsFunction("passNow");
    }

    public void show(TableSnapshot table) {
        getElement().setProperty("state", table == null ? null : table.toJson());
    }
}
