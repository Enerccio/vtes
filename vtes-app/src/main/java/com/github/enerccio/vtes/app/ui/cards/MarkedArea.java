package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.dsl.CardMarkup.Mark;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.textfield.TextArea;

/** A field for a card's text that takes marks and icons ({@code vtes-marks.js}), also with Ctrl or Cmd and B or I. */
@JsModule("./vtes-marks.js")
class MarkedArea extends TextArea implements TextTools.Text {

    MarkedArea(String label) {
        super(label);
        addAttachListener(e -> getElement().executeJs("window.vtesMarks.keys(this, {b: [$0, $1], i: [$2, $3]})",
                Mark.BOLD.open(), Mark.BOLD.close(), Mark.ITALIC.open(), Mark.ITALIC.close()));
    }

    @Override
    public void marksWith(Component button, Mark mark) {
        button.addAttachListener(e -> button.getElement().executeJs("this.onclick = () => window.vtesMarks.mark($0, $1, $2)", getElement(), mark.open(), mark.close()));
    }

    @Override
    public void icon(String marker) {
        getElement().executeJs("window.vtesMarks.icon(this, $0)", marker);
    }
}
