package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.dsl.Diagnostic;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

import java.util.List;
import java.util.function.Consumer;

/** The text of a script with line numbers, the compiler's messages marked at their lines ({@code vtes-script.js}). */
@Tag("vtes-script")
@JsModule("./vtes-script.js")
class ScriptField extends Component implements HasSize {

    private String value = "";

    /** @param typed told the whole text a moment after the last key */
    ScriptField(Consumer<String> typed) {
        getElement().addEventListener("script-change", e -> {
            value = e.getEventData().get("event.detail.value").asString();
            typed.accept(value);
        }).addEventData("event.detail.value");
    }

    /** The text as the page last knew it. */
    String value() {
        return value;
    }

    void value(String text) {
        value = text;
        // not a property: it would not be sent again when the page has typed over it since
        getElement().executeJs("this.value = $0", text);
    }

    void marks(List<Diagnostic> of) {
        ArrayNode all = JsonMapper.shared().createArrayNode();
        of.forEach(d -> all.addObject().put("line", d.pos().line()).put("error", d.severity() == Diagnostic.Severity.ERROR).put("text", d.message()));
        getElement().setProperty("marks", all.toString());
    }

    void readonly(boolean on) {
        getElement().setProperty("readonly", on);
    }

    void goTo(int line, int column) {
        getElement().callJsFunction("goTo", line, column);
    }
}
