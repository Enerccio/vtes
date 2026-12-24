package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.Look.Crop;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.function.Consumer;

/** Chooses the part of the art that the card shows, by dragging it under the card's window ({@code vtes-crop.js}). */
@Tag("vtes-crop")
@JsModule("./vtes-crop.js")
class CropField extends Component implements HasSize {

    /** The part that is shown now, null for the middle. */
    private Crop now;

    CropField(Consumer<Crop> chosen) {
        getElement().addEventListener("crop-change", e -> {
            JsonNode c = JsonMapper.shared().readTree(e.getEventData().get("event.detail.crop").asString());
            try {
                now = new Crop(c.path("x").asDouble(), c.path("y").asDouble(), c.path("width").asDouble(), c.path("height").asDouble());
                chosen.accept(now);
            } catch (IllegalArgumentException outside) {
                // not a part of the picture: nothing to keep
            }
        }).addEventData("event.detail.crop");
        addAttachListener(e -> send());
    }

    /**
     * @param art   the address of the whole picture
     * @param ratio the width of the card's window by its height
     * @param crop  the part that is shown now, null for the middle
     */
    void show(String art, double ratio, Crop crop) {
        getElement().setProperty("src", art);
        getElement().setProperty("ratio", ratio);
        crop(crop);
    }

    void crop(Crop c) {
        now = c;
        if (isAttached()) {
            send();
        }
    }

    private void send() {
        // not a property: it would not be sent again when the page has changed the part since
        getElement().executeJs("this.crop = $0", now == null ? null : JsonMapper.shared().createObjectNode().put("x", now.x()).put("y", now.y())
                .put("width", now.width()).put("height", now.height()).toString());
    }
}
