package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.Manual;
import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.app.cards.ScriptHelp.Word;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.component.tabs.TabsVariant;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Help beside the script ({@link ScriptHelp}): the words of the language that fit what is asked, and the official cards that say it or use a word,
 * whose scripts can be read and put into one's own.
 */
@Configurable(preConstruction = true)
class HelpPanel extends Div {

    @Autowired
    private ScriptHelp help;
    @Autowired
    private Manual manual;

    /** Puts text at the caret. */
    private final Consumer<String> insert;
    /** Shows an official card with its script. */
    private final Consumer<Ir.CardProgram> open;
    private final TextField asked = new TextField();
    private final Div found = new Div();

    HelpPanel(Consumer<String> insert, Consumer<Ir.CardProgram> open) {
        this.insert = insert;
        this.open = open;
        addClassName("help-panel");
        asked.setPlaceholder("burn pool, unlock, \"when blocked\"\u2026");
        asked.setAriaLabel("What the card should do");
        asked.setPrefixComponent(VaadinIcon.SEARCH.create());
        asked.setClearButtonVisible(true);
        asked.setWidthFull();
        asked.setValueChangeMode(ValueChangeMode.LAZY);
        asked.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                find();
            }
        });
        Anchor guide = new Anchor("card-guide", "How cards are written");
        guide.setTarget(AnchorTarget.BLANK);
        Div guides = new Div(guide);
        guides.addClassName("help-guides");
        String wordings = manual.page("cards/wordings");
        if (wordings != null) {
            guides.add(new Anchor(wordings, "Manual on the web", AnchorTarget.BLANK));
        }
        add(guides, asked, found);
        begin();
    }

    private void begin() {
        found.removeAll();
        found.add(line("Ask in plain words what your card should do, or write what its text should say. Or put the caret on a word of the script to see what it means."));
        Div first = new Div();
        first.addClassName("help-words");
        for (String s : List.of("bleed", "stealth", "intercept", "burn pool", "gain blood", "unlock", "damage", "maneuver", "prevent", "draw", "votes")) {
            Button b = new Button(s, e -> {
                asked.setValue(s);
                find();
            });
            b.addThemeVariants(ButtonVariant.SMALL);
            first.add(b);
        }
        found.add(first);
    }

    /** What the word the caret stands on means. */
    void word(String word) {
        List<Word> all = help.named(word);
        if (all.isEmpty()) {
            return;
        }
        found.removeAll();
        asked.setValue("");
        found.add(new H4(word));
        all.forEach(w -> found.add(entry(w, false)));
        List<Ir.CardProgram> cards = help.cards(word);
        found.add(new H4(cards.isEmpty() ? "No official card uses it" : cards.size() == 1 ? "1 official card uses it" : cards.size() + " official cards use it, the simplest first"),
                new LongList<>(cards, this::card));
    }

    private void find() {
        String q = asked.getValue().strip();
        if (q.isEmpty()) {
            begin();
            return;
        }
        found.removeAll();
        String plain = q.replace("\"", "");
        List<Word> words = help.find(plain);
        List<Ir.CardProgram> saying = help.saying(plain);
        boolean sentence = plain.matches(".*\\s.*\\s.*|.*\\d.*"); // of a card's text
        Tab wordTab = new Tab("Words: " + words.size());
        Tab cardTab = new Tab("Cards whose text says it: " + saying.size());
        Tabs both = new Tabs(wordTab, cardTab);
        both.addThemeVariants(TabsVariant.LUMO_SMALL, TabsVariant.LUMO_HIDE_SCROLL_BUTTONS);
        both.addClassName("help-tabs");
        Div list = new Div();
        Runnable show = () -> {
            list.removeAll();
            if (both.getSelectedTab() == wordTab) {
                list.add(words.isEmpty() ? line("No word of the language is called or explained so. Try another word, or one alone.") : new LongList<>(words, w -> entry(w, true)));
            } else {
                list.add(saying.isEmpty() ? line("No official card's text says that.") : new LongList<>(saying, this::card));
            }
        };
        both.setSelectedTab(saying.isEmpty() || !words.isEmpty() && !sentence ? wordTab : cardTab);
        both.addSelectedChangeListener(e -> show.run());
        show.run();
        found.add(both, list);
    }

    private Component entry(Word w, boolean more) {
        Span sign = new Span(w.sign());
        sign.addClassName("help-sign");
        Span kind = new Span(w.kind().label());
        kind.addClassName("card-custom");
        Div head = new Div(sign, kind);
        Div d = new Div(head, new Div(w.doc()));
        d.addClassName("help-word");
        w.values(true).forEach(v -> {
            Div line = new Div(new Span(v.substring(0, v.indexOf(':'))), new Text(v.substring(v.indexOf(':'))));
            line.addClassName("help-values");
            d.add(line);
        });
        Div buttons = new Div();
        if (w.kind() != ScriptHelp.Kind.PROPERTY) {
            buttons.add(small("Insert", VaadinIcon.ARROW_LEFT, () -> insert.accept(example(w))));
        }
        if (more && !help.cards(w.name()).isEmpty()) {
            buttons.add(small("Cards that use it", VaadinIcon.FILE_TEXT_O, () -> word(w.name())));
        }
        d.add(buttons);
        return d;
    }

    /** What goes into the script: an example where there is one, else the word as it is called. */
    private static String example(Word w) {
        return switch (w.kind()) {
            case PART, STATEMENT -> w.sign().replace("{ \u2026 }", "{\n}");
            case EFFECT, MODIFIER, QUERY -> w.sign().replaceAll("\\s*,?\\s*\\w+: [\\w_]+\\?", "").replaceAll("\\w+: ([\\w_]+)", "$1").replace("(, ", "(");
            case TIMING -> w.name();
            case TAG, VALUE, PROPERTY -> w.name();
        };
    }

    private Component card(Ir.CardProgram p) {
        Div d = new Div(small(p.name(), VaadinIcon.FILE_TEXT_O, () -> open.accept(p)),
                line(p.traits().text().length() > 220 ? p.traits().text().substring(0, 217) + "\u2026" : p.traits().text()));
        d.addClassName("help-card");
        return d;
    }

    private static Button small(String text, VaadinIcon icon, Runnable todo) {
        Button b = new Button(text, icon.create(), e -> todo.run());
        b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        return b;
    }

    private static Div line(String text) {
        Div d = new Div(text);
        d.addClassName("help-line");
        return d;
    }
}
