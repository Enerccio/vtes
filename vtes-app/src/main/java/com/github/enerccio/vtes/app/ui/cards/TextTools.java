package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.CardMarkup.Mark;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.notification.Notification;

import java.util.Arrays;
import java.util.List;

/** Buttons over the script for the look of the card's text: bold, italic, and the icons. */
class TextTools extends Div {

    private final ScriptField script;

    TextTools(ScriptField script) {
        this.script = script;
        addClassName("text-tools");
        script.onNoText(() -> Notification.show("Put the caret into the card's text first: between the quotes after \u201ctext:\u201d."));
        add(mark(VaadinIcon.BOLD, "Bold in the card's text (Ctrl or Cmd with B)", Mark.BOLD), mark(VaadinIcon.ITALIC, "Italic in the card's text (Ctrl or Cmd with I)", Mark.ITALIC), icons());
    }

    private Button mark(VaadinIcon icon, String tooltip, Mark mark) {
        Button b = new Button(icon.create());
        script.marksWith(b, mark);
        b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        b.setTooltipText(tooltip);
        b.setAriaLabel(tooltip);
        return b;
    }

    private MenuBar icons() {
        MenuBar bar = new MenuBar();
        bar.addThemeVariants(MenuBarVariant.LUMO_TERTIARY, MenuBarVariant.LUMO_SMALL);
        MenuItem icons = bar.addItem("Icons");
        bar.setTooltipText(icons, "Puts an icon into the card's text");
        SubMenu all = icons.getSubMenu();
        item(all, "Directed action", "(D)");
        SubMenu inferior = all.addItem("Disciplines").getSubMenu();
        SubMenu superior = all.addItem("Superior Disciplines").getSubMenu();
        SubMenu virtues = all.addItem("Virtues").getSubMenu();
        SubMenu types = all.addItem("Card types").getSubMenu();
        for (Discipline d : Discipline.values()) {
            String name = d.names().getFirst();
            switch (d.kind()) {
                case VIRTUE -> item(virtues, name, new DisciplineLevel(d, false).toString());
                case TRAIT -> item(all, name, "[FLIGHT]");
                case DISCIPLINE, NOT_A_DISCIPLINE -> {
                    item(inferior, name, new DisciplineLevel(d, false).toString());
                    item(superior, name, new DisciplineLevel(d, true).toString());
                }
            }
        }
        Arrays.stream(CardType.values()).filter(t -> !t.crypt()).forEach(t -> item(types, t.csvName(), "[" + t + "]"));
        for (String m : List.of("[MERGED]", "[REFLEX]", "[1 CONVICTION]")) {
            item(all, m.substring(1, 2) + m.substring(2, m.length() - 1).toLowerCase(java.util.Locale.ROOT).replaceFirst("^ c", " C"), m);
        }
        return bar;
    }

    private void item(SubMenu to, String name, String marker) {
        to.addItem(name + "  " + marker, e -> script.icon(marker));
    }
}
