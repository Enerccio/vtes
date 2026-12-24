package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.app.cards.ScriptHelp.Word;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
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

    private static final int WORDS = 20;
    private static final int CARDS = 8;

    @Autowired
    private ScriptHelp help;

    /** Puts text at the caret; null when there is no script to write in. */
    private final Consumer<String> insert;
    private final TextField asked = new TextField();
    private final Div found = new Div();

    HelpPanel(Consumer<String> insert) {
        this.insert = insert;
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
        add(guide, asked, found);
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
        all.stream().limit(6).forEach(w -> found.add(entry(w, false)));
        cards("Official cards that use it, the simplest first", help.cards(word));
    }

    private void find() {
        String q = asked.getValue().strip();
        if (q.isEmpty()) {
            begin();
            return;
        }
        found.removeAll();
        String plain = q.replace("\"", "");
        List<Ir.CardProgram> saying = help.saying(plain);
        if (plain.matches(".*\\s.*\\s.*|.*\\d.*")) { // a sentence of a card's text
            says(saying);
            words(plain);
        } else {
            words(plain);
            says(saying);
        }
    }

    private void says(List<Ir.CardProgram> saying) {
        cards(saying.isEmpty() ? "No official card's text says that." : "Official cards whose text says that", saying);
    }

    private void words(String asked) {
        List<Word> words = help.find(asked);
        if (words.isEmpty()) {
            found.add(line("No word of the language is called or explained so. Try another word, or one alone."));
            return;
        }
        found.add(new H4("Words"));
        words.stream().limit(WORDS).forEach(w -> found.add(entry(w, true)));
        if (words.size() > WORDS) {
            found.add(line("And " + (words.size() - WORDS) + " more: ask for something narrower."));
        }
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
        if (insert != null && w.kind() != ScriptHelp.Kind.PROPERTY) {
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

    private void cards(String title, List<Ir.CardProgram> of) {
        if (of.isEmpty()) {
            found.add(line(title.startsWith("No") ? title : "No official card uses it."));
            return;
        }
        found.add(new H4(title));
        for (Ir.CardProgram p : of.stream().limit(CARDS).toList()) {
            Button open = small(p.name(), VaadinIcon.FILE_TEXT_O, () -> open(p));
            Div d = new Div(open, line(p.traits().text().length() > 220 ? p.traits().text().substring(0, 217) + "\u2026" : p.traits().text()));
            d.addClassName("help-card");
            found.add(d);
        }
        if (of.size() > CARDS) {
            found.add(line("And " + (of.size() - CARDS) + (of.size() >= 200 ? " or more" : "") + " others."));
        }
    }

    /** An official card with its script. */
    private void open(Ir.CardProgram p) {
        Dialog d = new Dialog();
        d.setHeaderTitle(p.name());
        d.setWidth("min(64em, 95vw)");
        Image image = new Image("card-image/" + p.id() + ".jpg", p.name());
        image.addClassName("card-image");
        String script = help.script(p);
        Pre text = new Pre(script);
        text.addClassName("card-script");
        Div both = new Div(new Div(image), text);
        both.addClassName("card-read");
        d.add(both);
        if (insert != null) {
            Button in = new Button("Insert its rules", VaadinIcon.ARROW_LEFT.create(), e -> {
                d.close();
                insert.accept(help.rules(script));
            });
            in.addThemeVariants(ButtonVariant.PRIMARY);
            in.setTooltipText("What it does, without its traits, at the caret in your script");
            d.getFooter().add(in);
        }
        d.getFooter().add(new Button("Close", e -> d.close()));
        d.open();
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
