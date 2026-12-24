package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CardWorks;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.progressbar.ProgressBar;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** How far a work on many cards is, with a button that stops it. */
class WorkBar extends Div {

    private final CardWorks.Work<?> work;
    private final Consumer<CardWorks.Work<?>> ended;
    private final Span text = new Span();
    private final ProgressBar bar = new ProgressBar();
    /** One update at a time waits for the page, however fast the work is. */
    private final AtomicBoolean waiting = new AtomicBoolean();
    private Runnable quiet;
    private boolean told;

    /** @param ended told once on the page's thread when the work is at its end */
    WorkBar(CardWorks.Work<?> work, Consumer<CardWorks.Work<?>> ended) {
        this.work = work;
        this.ended = ended;
        addClassName("work-bar");
        Button stop = new Button("Stop", e -> {
            work.stop();
            e.getSource().setEnabled(false);
        });
        stop.setTooltipText("What is done already stays");
        add(text, bar, stop);
    }

    @Override
    protected void onAttach(AttachEvent event) {
        UI ui = event.getUI();
        quiet = work.listen(() -> {
            if (waiting.compareAndSet(false, true)) {
                ui.access(this::show);
            }
        });
        show();
    }

    @Override
    protected void onDetach(DetachEvent event) {
        quiet.run();
    }

    private void show() {
        waiting.set(false);
        text.setText(work.label() + ": " + work.done() + " of " + work.total());
        bar.setMax(Math.max(1, work.total()));
        bar.setValue(Math.min(work.done(), Math.max(1, work.total())));
        if (work.ended() && !told) {
            told = true;
            ended.accept(work);
        }
    }
}
