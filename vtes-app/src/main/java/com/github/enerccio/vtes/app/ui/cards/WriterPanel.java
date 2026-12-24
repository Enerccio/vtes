package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.ui.UIUpdateThrottle;
import com.github.enerccio.vtes.app.assistant.Assistant.Choice;
import com.github.enerccio.vtes.app.assistant.CardWriter;
import com.github.enerccio.vtes.app.assistant.CardWriter.Work;
import com.github.enerccio.vtes.app.assistant.CardWriter.Written;
import com.github.enerccio.vtes.app.ui.AnswererPicker;
import com.github.enerccio.vtes.app.ui.SafeMarkdown;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Has a model write or repair the script of the card beside it ({@link CardWriter}). What it writes is shown as a change to the script as it stands, with
 * what the test table made of it; it gets into the script only by <i>Use it</i>.
 */
@Configurable(preConstruction = true)
class WriterPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(WriterPanel.class);

    private static final String FROM_TEXT = "Write the script of this card from its text.";
    private static final String REPAIR = "This script has errors, or doesn't do what the text says. Repair it.";

    @Autowired
    private CardWriter writer;

    @Autowired
    private User user;

    private final Supplier<String> script;
    private final Predicate<String> use;
    private final AnswererPicker answerer = new AnswererPicker();
    private final TextArea request = new TextArea();
    private final Button text = small(new Button("Write it from the text", e -> ask(FROM_TEXT)));
    private final Button repair = small(new Button("Repair it", e -> ask(REPAIR)));
    private final Button send = new Button("Ask", VaadinIcon.PAPERPLANE.create(), e -> ask(request.getValue()));
    private final Button stop = new Button("Stop", VaadinIcon.STOP.create(), e -> stop());
    private final Div about = new Div("A model writes the script, looks at official cards that do the same, and tries it at the test table. You see what it would change, and nothing changes until you use it. "
            + "It can be wrong: read it, test it, watch a game.");
    private final Div earlier = new Div();
    private final Div now = new Div();
    private final Div liveSteps = new Div();
    private final SafeMarkdown liveText = new SafeMarkdown();
    private final Div live = new Div(liveSteps, liveText);

    private String card;
    /** The last proposal that was used, and the script it took the place of. */
    private String used;
    private String before;
    private Registration listening;
    /** The script was changed since the panel was filled. */
    private boolean behind;

    /**
     * @param script the script as it stands
     * @param use    puts another one in its place; false when that can't be done now
     */
    WriterPanel(Supplier<String> script, Predicate<String> use) {
        this.script = script;
        this.use = use;
        addClassName("writer-panel");
        request.setLabel("What should it do, or what is wrong?");
        request.setPlaceholder("An action that costs 1 blood: a vampire of mine in torpor goes back to the ready region");
        request.setWidthFull();
        request.setMinHeight("6em");
        request.setMaxHeight("14em");
        request.setMaxLength(CardWriter.REQUEST);
        request.setValueChangeMode(ValueChangeMode.LAZY);
        request.addValueChangeListener(e -> buttons());
        text.setTooltipText("For a card whose text is written: the text stays, the script gets the rules that it says");
        repair.setTooltipText("Finds what is wrong with the script as it is, and mends that");
        send.addThemeVariants(ButtonVariant.PRIMARY);
        Div line = new Div(text, repair, stop, send);
        line.addClassName("writer-buttons");
        about.addClassName("help-line");
        liveSteps.addClassName("help-line");
        live.addClassName("writer-live");
        add(answerer, request, line, about, live, now, earlier);
    }

    void show(String card) {
        this.card = card;
        used = null;
        before = null;
        fill();
    }

    /** The script is another one now: the change is shown against it, at once or when the panel is seen again. */
    void changed() {
        behind = true;
        seen();
    }

    /** The panel may have come to the front. */
    void seen() {
        if (behind && card != null && Part.shown(this)) {
            fill();
        }
    }

    private void buttons() {
        boolean busy = card != null && writer.open(card) != null;
        stop.setVisible(busy);
        send.setVisible(!busy);
        send.setEnabled(!request.getValue().isBlank());
        text.setEnabled(!busy);
        repair.setEnabled(!busy);
    }

    private void fill() {
        behind = false;
        now.removeAll();
        earlier.removeAll();
        List<Written> all = writer.written(card);
        Work w = writer.open(card);
        live.setVisible(w != null);
        about.setVisible(w == null && all.isEmpty());
        if (w != null) {
            live(w);
        }
        for (int i = all.size() - 1; i >= 0; i--) {
            Written x = all.get(i);
            if (i == all.size() - 1 && w == null) {
                now.add(result(x));
            } else {
                Div d = new Div(new Div(x.failure() != null ? x.failure() : x.answer()));
                d.addClassName("help-line");
                earlier.add(new NativeDetails("Before: " + (x.request().length() > 60 ? x.request().substring(0, 60) + "\u2026" : x.request()), d));
            }
        }
        buttons();
    }

    private void live(Work w) {
        List<String> steps = w.steps();
        liveSteps.setText(w.stopping() ? "Stopping" : steps.isEmpty() ? "It reads the card" : (steps.size() > 1 ? "Step " + steps.size() + ": " : "") + steps.getLast());
        liveText.setMarkdown(w.text());
    }

    private Div result(Written w) {
        Div d = new Div();
        d.addClassName("writer-result");
        Div asked = new Div(w.request());
        asked.addClassName("assistant-question");
        d.add(asked);
        if (w.failure() != null) {
            d.add(bad(w.failure()));
        }
        if (!w.answer().isEmpty()) {
            d.add(new SafeMarkdown(w.answer()));
        }
        if (w.script() != null) {
            script(d, w);
        }
        if (!w.steps().isEmpty()) {
            Div steps = new Div();
            w.steps().forEach(s -> steps.add(new Div(s)));
            NativeDetails looked = new NativeDetails(w.steps().size() + (w.steps().size() == 1 ? " step. " : " steps. ") + w.model(), steps);
            looked.getElement().setAttribute("title", w.tokens() + " tokens read and written");
            looked.addClassName("help-line");
            d.add(looked);
        }
        return d;
    }

    private void script(Div d, Written w) {
        if (!w.missing().isEmpty()) {
            Div m = new Div(new Div("The script does not do this:"));
            w.missing().forEach(x -> m.add(new Div("\u2022 " + x)));
            m.addClassName("writer-missing");
            d.add(m);
        }
        w.warnings().forEach(x -> d.add(bad("Line " + x.pos().line() + " of it: " + x.message())));
        if (w.report() == null) {
            d.add(bad("It was not tried at the test table."));
        } else {
            Div tested = new Div();
            tested.addClassName("try-result");
            TryPanel.fill(tested, w.report(), w.script().contains("capacity:"));
            Details t = new Details(w.report().passed() ? "It works at the test table" : "Not all of it was seen to work at the test table", tested);
            t.addClassName(w.report().passed() ? "good" : "bad");
            d.add(t);
        }
        String current = script.get();
        boolean stands = same(current, w.script());
        if (stands) {
            Span is = new Span("This is the script now.");
            is.addClassName("script-fine");
            d.add(new Div(is));
            if (before != null && same(w.script(), used)) {
                Button back = small(new Button("Put the old one back", VaadinIcon.ARROW_BACKWARD.create(), e -> {
                    if (use.test(before)) {
                        used = null;
                        before = null;
                        fill();
                    }
                }));
                d.add(back);
            }
            return;
        }
        if (!same(current, w.from())) {
            d.add(bad("The script has been changed since you asked. The change below is to the script as it is now."));
        }
        Button take = new Button("Use it", VaadinIcon.CHECK.create(), e -> take(w));
        take.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.SMALL);
        take.setTooltipText("Puts this script in the place of yours; you can put the old one back");
        d.add(new ScriptDiff(current, w.script()), take);
    }

    private void take(Written w) {
        String old = script.get();
        if (use.test(w.script())) {
            used = w.script();
            before = old;
            fill();
        }
    }

    private static boolean same(String a, String b) {
        return a != null && b != null && a.strip().equals(b.strip());
    }

    private void ask(String what) {
        Choice who = answerer.value();
        if (who == null) {
            return;
        }
        try {
            writer.ask(card, who, what);
            answerer.setOpen(false);
            if (what.equals(request.getValue())) {
                request.clear();
            }
            fill();
        } catch (IllegalArgumentException | SecurityException e) {
            Notification.show("That can't be done: " + e.getMessage() + ".");
        } catch (Exception e) {
            log.error("The card writer could not be asked about {}", card, e);
            Notification.show("The model could not be asked: " + e.getMessage());
        }
    }

    private void stop() {
        Work w = writer.open(card);
        if (w != null) {
            w.stop();
        }
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        UIUpdateThrottle throttle = new UIUpdateThrottle(event.getUI(), 200);
        Long me = user.getId();
        listening = writer.listen(w -> {
            if (card != null && w.about(me, card)) {
                throttle.update(w, () -> {
                    if (w.over().isDone() || !live.isVisible()) {
                        fill();
                    } else {
                        live(w);
                    }
                });
            }
        });
        if (card != null) {
            fill(); // what came while it was away
        }
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }

    private static Div bad(String text) {
        Div d = new Div(text);
        d.addClassName("try-missing");
        return d;
    }

    private static Button small(Button b) {
        b.addThemeVariants(ButtonVariant.SMALL);
        return b;
    }
}
