package com.github.enerccio.vtes.app.ui;

import com.vaadin.flow.component.html.Span;

/** Times that run down in the browser as minutes and seconds; what happens when one is up is the server's. */
public final class Clocks {

    private Clocks() {
    }

    public static void down(Span in, long millis) {
        in.getElement().executeJs("const end = Date.now() + $0; const tick = () => { const s = Math.max(0, Math.ceil((end - Date.now()) / 1000));"
                + "this.textContent = Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); }; tick(); const t = setInterval(() => this.isConnected ? tick() : clearInterval(t), 500);", (double) millis);
    }
}
