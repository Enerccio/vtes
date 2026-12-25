package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.engine.Rarity;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;

import java.util.function.Consumer;

/** The rarities as one button each, of which one is pressed. */
public class Rarities extends Div {

    /** @param now the one that is pressed; {@code chosen} is told null for none */
    public Rarities(Rarity now, boolean pressed, Consumer<Rarity> chosen) {
        addClassName("rarities");
        for (Rarity r : Rarity.values()) {
            add(button(String.valueOf(r.code()), r.word(), pressed && r == now, () -> chosen.accept(r)));
        }
        add(button("\u2013", "no rarity", pressed && now == null, () -> chosen.accept(null)));
    }

    private static Button button(String text, String tooltip, boolean on, Runnable todo) {
        Button b = new Button(text, e -> todo.run());
        b.addThemeVariants(ButtonVariant.SMALL, on ? ButtonVariant.PRIMARY : ButtonVariant.TERTIARY);
        b.setTooltipText(Character.toUpperCase(tooltip.charAt(0)) + tooltip.substring(1));
        b.setAriaLabel(tooltip);
        b.getElement().setAttribute("aria-pressed", String.valueOf(on));
        return b;
    }

    /** The rarity of a key, for the keys C, U, R, V and N. */
    public static Rarity of(String key) {
        for (Rarity r : Rarity.values()) {
            if (key.equalsIgnoreCase(String.valueOf(r.code()))) {
                return r;
            }
        }
        return null;
    }
}
