package com.github.enerccio.vtes.app.ui.play;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;

/** A time that runs down in the browser ({@code frontend/vtes-clock.js}); what happens when it is up is the server's. */
@Tag("vtes-clock")
@JsModule("./vtes-clock.js")
class Clock extends Component {

    /** Shows nothing. */
    void none() {
        getElement().executeJs("this.millis = -1");
    }

    /** @param more the reserve that follows, 0 for none */
    void run(long millis, long more) {
        getElement().executeJs("this.bar = 0; this.more = $0; this.millis = $1", (double) more, (double) Math.max(0, millis));
    }

    /** As a bar that empties. */
    void bar(long millis, long whole) {
        getElement().executeJs("this.bar = $0; this.millis = $1", (double) whole, (double) Math.max(0, millis));
    }
}
