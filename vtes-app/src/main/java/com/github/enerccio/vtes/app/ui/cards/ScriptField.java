package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.dsl.CardMarkup;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.dependency.NpmPackage;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The text of a script in CodeMirror ({@code vtes-script.js}): coloured, with the compiler's messages marked in it, and the words of the language
 * offered while one types. Ctrl or Cmd with B and I mark the card's text ({@link TextTools}).
 */
@Tag("vtes-script")
@NpmPackage(value = "@codemirror/state", version = "6.7.6")
@NpmPackage(value = "@codemirror/view", version = "6.44.4")
@NpmPackage(value = "@codemirror/language", version = "6.13.1")
@NpmPackage(value = "@codemirror/commands", version = "6.11.2")
@NpmPackage(value = "@codemirror/autocomplete", version = "6.20.4")
@NpmPackage(value = "@codemirror/lint", version = "6.9.8")
@NpmPackage(value = "@lezer/highlight", version = "1.2.5")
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
        of.forEach(d -> all.addObject().put("line", d.pos().line()).put("column", d.pos().column()).put("error", d.severity() == Diagnostic.Severity.ERROR).put("text", d.message()));
        getElement().setProperty("marks", all.toString());
    }

    /** The words that are coloured and offered. */
    void words(List<ScriptHelp.Word> of) {
        ObjectNode all = JsonMapper.shared().createObjectNode();
        ArrayNode keywords = all.putArray("keywords");
        List.of("card", "hidden", "shared", "per", "until", "during", "in", "by", "at", "or", "and", "else", "true", "false", "ruling").forEach(keywords::add);
        ArrayNode words = all.putArray("words");
        Set<String> names = new HashSet<>();
        for (ScriptHelp.Word w : of) {
            switch (w.kind()) {
                case PART, STATEMENT -> keywords.add(w.name());
                default -> {
                    if (names.add(w.kind() + w.name())) {
                        words.addObject().put("name", w.name()).put("sign", w.sign().startsWith(w.name()) ? w.sign().substring(w.name().length()) : w.kind().label())
                                .put("kind", switch (w.kind()) {
                                    case PROPERTY -> "property";
                                    case TIMING -> "interface";
                                    case TAG, VALUE -> "constant";
                                    default -> "function";
                                }).put("doc", w.kind() == ScriptHelp.Kind.TAG || w.kind() == ScriptHelp.Kind.VALUE ? "" : w.doc());
                    }
                }
            }
        }
        getElement().setProperty("words", all.toString());
    }

    /** Puts text in the place of what is selected. */
    void insert(String text) {
        getElement().callJsFunction("insert", text);
    }

    /**
     * Has the button put the mark around what is selected in the card's text, or take it off; a pair at the caret when nothing is selected. The page does it
     * by itself: until an answer of the server came, something else could be selected.
     */
    void marksWith(Component button, CardMarkup.Mark mark) {
        button.addAttachListener(e -> button.getElement().executeJs("this.onclick = () => $0.mark($1, $2)", getElement(), mark.open(), mark.close()));
    }

    /** Puts an icon's marker at the caret in the card's text. */
    void icon(String marker) {
        getElement().callJsFunction("icon", marker);
    }

    /** @param on told that a mark or an icon was asked for outside of the card's text */
    void onNoText(Runnable on) {
        getElement().addEventListener("script-no-text", e -> on.run());
    }

    /** @param on told the word the caret stands on, once it rests there */
    void onWord(Consumer<String> on) {
        getElement().addEventListener("script-word", e -> on.accept(e.getEventData().get("event.detail.word").asString())).addEventData("event.detail.word");
    }

    void readonly(boolean on) {
        getElement().setProperty("readonly", on);
    }

    void goTo(int line, int column) {
        getElement().callJsFunction("goTo", line, column);
    }
}
