package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.CardMarkup.Mark;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Buttons over a card's text for its look: bold, italic, neither, and the icons. */
class TextTools extends Div {

    /** Where the text is written: the script, or the form's field. */
    interface Text {

        /**
         * Has the button put the mark around what is selected in the card's text, or take it off; a pair at the caret when nothing is selected. The page
         * does it by itself: until an answer of the server came, something else could be selected.
         */
        void marksWith(Component button, Mark mark);

        /** Puts an icon's marker at the caret in the card's text. */
        void icon(String marker);
    }

    /**
     * An icon of the text.
     *
     * @param group the menu it is in, null for none of its own
     */
    record Icon(String group, String name, String marker) {
    }

    /** Every icon there is, in the order of the menu. */
    static final List<Icon> ICONS = icons();

    private final Text text;

    TextTools(Text text) {
        this.text = text;
        addClassName("text-tools");
        Button normal = mark(new Button("N"), "Neither bold nor italic in the card's text: for words that would be so by themselves", Mark.NORMAL);
        add(mark(new Button(VaadinIcon.BOLD.create()), "Bold in the card's text (Ctrl or Cmd with B)", Mark.BOLD),
                mark(new Button(VaadinIcon.ITALIC.create()), "Italic in the card's text (Ctrl or Cmd with I)", Mark.ITALIC), normal, menu());
    }

    private Button mark(Button b, String tooltip, Mark mark) {
        text.marksWith(b, mark);
        b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        b.setTooltipText(tooltip);
        b.setAriaLabel(tooltip);
        return b;
    }

    private static List<Icon> icons() {
        List<Icon> out = new ArrayList<>();
        out.add(new Icon(null, "Directed action", "(D)"));
        for (Discipline d : Discipline.values()) {
            String name = d.names().getFirst();
            switch (d.kind()) {
                case VIRTUE -> out.add(new Icon("Virtues", name, new DisciplineLevel(d, false).toString()));
                case TRAIT -> out.add(new Icon(null, name, "[FLIGHT]"));
                case DISCIPLINE, NOT_A_DISCIPLINE -> {
                    out.add(new Icon("Disciplines", name, new DisciplineLevel(d, false).toString()));
                    out.add(new Icon("Superior Disciplines", name, new DisciplineLevel(d, true).toString()));
                }
            }
        }
        Arrays.stream(CardType.values()).filter(t -> !t.crypt()).forEach(t -> out.add(new Icon("Card types", t.csvName(), "[" + t + "]")));
        for (String m : List.of("[MERGED]", "[REFLEX]", "[1 CONVICTION]")) {
            out.add(new Icon(null, m.substring(1, 2) + m.substring(2, m.length() - 1).toLowerCase(Locale.ROOT).replaceFirst("^ c", " C"), m));
        }
        return List.copyOf(out);
    }

    private MenuBar menu() {
        MenuBar bar = new MenuBar();
        bar.addThemeVariants(MenuBarVariant.LUMO_TERTIARY, MenuBarVariant.LUMO_SMALL);
        var icons = bar.addItem("Icons");
        bar.setTooltipText(icons, "Puts an icon into the card's text");
        SubMenu all = icons.getSubMenu();
        Map<String, SubMenu> groups = new HashMap<>();
        for (Icon i : ICONS) {
            SubMenu to = i.group() == null ? all : groups.computeIfAbsent(i.group(), g -> all.addItem(g).getSubMenu());
            to.addItem(i.name() + "  " + i.marker(), e -> text.icon(i.marker()));
        }
        return bar;
    }
}
