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

    /** The table is what the page is there for: on a small window a finger moves the table, not the page. */
    public void fills(boolean fills) {
        getElement().setProperty("fills", fills);
    }

    /** On a small window that the table fills, the seats lie one by one instead of around the middle; a wide window always has them around it. */
    public void seatBySeat(boolean seatBySeat) {
        getElement().setProperty("seatBySeat", seatBySeat);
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

    /** Where the images of cards are that are not under their number: a draft's. */
    public void pictures(java.util.Map<Integer, String> addresses) {
        com.fasterxml.jackson.databind.node.ObjectNode all = com.fasterxml.jackson.databind.json.JsonMapper.builder().build().createObjectNode();
        addresses.forEach((id, address) -> all.put(String.valueOf(id), address));
        getElement().setProperty("pictures", all.toString());
    }

    /** What the cards' draft effects say, by the card's number, shown with the card large; empty for a game without them. */
    public void drafts(java.util.Map<Integer, String> texts) {
        com.fasterxml.jackson.databind.node.ObjectNode all = com.fasterxml.jackson.databind.json.JsonMapper.builder().build().createObjectNode();
        texts.forEach((id, text) -> all.put(String.valueOf(id), text));
        getElement().setProperty("drafts", all.toString());
    }

    /** The names of the computer players, by seat, written beside the seats' own names; null for a seat without one. */
    public void players(java.util.List<String> names) {
        com.fasterxml.jackson.databind.node.ArrayNode all = com.fasterxml.jackson.databind.json.JsonMapper.builder().build().createArrayNode();
        names.forEach(all::add);
        getElement().setProperty("players", all.toString());
    }

    public void show(TableSnapshot table) {
        getElement().setProperty("state", table == null ? null : table.toJson());
    }
}
