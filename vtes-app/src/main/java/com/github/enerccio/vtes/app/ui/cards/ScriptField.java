package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.dsl.CardMarkup;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.dependency.NpmPackage;
import com.vaadin.flow.dom.DisabledUpdateMode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The text of a script in CodeMirror ({@code vtes-script.js}): coloured, with the compiler's messages marked in it, and and what fits at
 * the caret offered while one types ({@link com.github.enerccio.vtes.app.cards.ScriptHints}). Ctrl or Cmd with B and I mark the card's text ({@link TextTools}). It keeps
 * its undo history and its place when it is taken off the page and put back.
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
class ScriptField extends Component implements HasSize, TextTools.Text {

    private String value = "";
    private String key = "";
    /** The text was changed here while the field was off the page. */
    private boolean unsent;

    /** @param typed told the whole text a moment after the last key */
    ScriptField(Consumer<String> typed) {
        getElement().addEventListener("script-change", e -> {
            value = e.getEventData().get("event.detail.value").asString();
            typed.accept(value);
        }).addEventData("event.detail.value").setDisabledUpdateMode(DisabledUpdateMode.ALWAYS); // a tab sheet disables it behind another tab
        addAttachListener(e -> restore());
    }

    /** The text as the page last knew it. */
    String value() {
        return value;
    }

    void value(String text) {
        value = text;
        unsent = true;
        if (isAttached()) {
            // not a property: it would not be sent again when the page has typed over it since
            restore();
        }
    }

    /** What the text is called: under its key its undo history and its place are kept. To be given before the text. */
    void keep(String key) {
        this.key = key;
    }

    private void restore() {
        getElement().executeJs("this.restore($0, $1, $2)", key, value, unsent);
        unsent = false;
    }

    void marks(List<Diagnostic> of) {
        ArrayNode all = JsonMapper.shared().createArrayNode();
        of.forEach(d -> all.addObject().put("line", d.pos().line()).put("column", d.pos().column()).put("error", d.severity() == Diagnostic.Severity.ERROR).put("text", d.message()));
        getElement().setProperty("marks", all.toString());
    }

    /** The words that are coloured and offered, in every script on the page. */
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
        ArrayNode icons = all.putArray("icons");
        TextTools.ICONS.stream().filter(i -> i.marker().startsWith("[")).forEach(i -> icons.addObject().put("name", i.name()).put("marker", i.marker()));
        getElement().setProperty("words", all.toString());
    }

    /** Puts text in the place of what is selected. */
    void insert(String text) {
        getElement().callJsFunction("insert", text);
    }

    @Override
    public void marksWith(Component button, CardMarkup.Mark mark) {
        button.addAttachListener(e -> button.getElement().executeJs("this.onclick = () => $0.mark($1, $2)", getElement(), mark.open(), mark.close()));
    }

    @Override
    public void icon(String marker) {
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

    /** Has the button copy what is selected, or everything; the page does it by itself, as only a click may. */
    void copiesWith(Component button) {
        button.addAttachListener(e -> button.getElement().executeJs("this.onclick = () => $0.copy()", getElement()));
    }

    /** @param on told that something was copied: true for the whole script */
    void onCopied(Consumer<Boolean> on) {
        getElement().addEventListener("script-copied", e -> on.accept(e.getEventData().get("event.detail.all").asBoolean())).addEventData("event.detail.all");
    }

    void readonly(boolean on) {
        getElement().setProperty("readonly", on);
    }

    void goTo(int line, int column) {
        getElement().callJsFunction("goTo", line, column);
    }
}
