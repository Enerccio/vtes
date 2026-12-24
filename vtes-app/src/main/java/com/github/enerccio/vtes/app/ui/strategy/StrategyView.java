package com.github.enerccio.vtes.app.ui.strategy;

import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.ui.widgets.MarkdownEditor;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.play.PlatformModels;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.ui.AiPicker;
import com.github.enerccio.vtes.app.ui.PageWidth;
import com.github.enerccio.vtes.app.ui.Panels;
import com.github.enerccio.vtes.bots.llm.DeckNotes;
import com.github.enerccio.vtes.bots.llm.DeckStudy;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.TextArea;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The strategy a model plays a deck by: have one worked out ({@link DeckStudy}: the model reads the cards, asks who can play
 * what, counts the chances), with what you tell it about the deck, watch it work, and read, change and keep the result. A new
 * strategy is a draft until you keep it. The lessons the model drew from its games with the deck are beside it. Claude and the
 * local models each have their own. On a small window the text has the page, and the choice of the deck and the model's work open over it
 * ({@link Panels}).
 */
@Configurable(preConstruction = true)
public class StrategyView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(StrategyView.class);

    /** Whose notes they are: the models that write and play by them. */
    enum Writer {
        CLAUDE("Claude Sonnet", ""), LOCAL("Local model", PlatformModels.NOTES);

        final String label;
        final String folder;

        Writer(String label, String folder) {
            this.label = label;
            this.folder = folder;
        }
    }

    @Autowired
    private ReplayService replays;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private InferenceServices inference;

    @Autowired
    private ClaudeAccess claude;

    private final ComboBox<DeckOption> deck = new ComboBox<>("Deck");
    private final Select<Writer> writer = new Select<>();
    private final AiPicker model = new AiPicker("AI of the local model");
    private final TextArea wish = new TextArea("What it should know about the deck (the author's comments, if the list has any)");
    private final Checkbox improve = new Checkbox("Improve the strategy there is");
    private final Button write = new Button("Work out a strategy", VaadinIcon.LIGHTBULB.create(), e -> write());
    private final Button stop = new Button("Stop", VaadinIcon.STOP.create(), e -> stop());
    private final Button keep = new Button("Keep", VaadinIcon.CHECK.create(), e -> keep());
    private final Button discard = new Button("Discard", VaadinIcon.CLOSE_SMALL.create(), e -> load());
    private final Span status = new Span();
    private final MarkdownEditor strategy = new MarkdownEditor();
    private final TextArea lessons = new TextArea();
    private final Div work = new Div();
    private final TabSheet tabs = new TabSheet();
    private final Panels panels = new Panels(this);
    /** Whose strategy it is, on a small window, where the choice of the deck is on a panel. */
    private final Span whose = Panels.small(new Span());
    private final Button edit = Panels.small(new Button("Edit", VaadinIcon.EDIT.create(), e -> turn()));
    /** Beside the work on a small window, where the other one is on another panel. */
    private final Button stopWork = Panels.small(new Button("Stop", VaadinIcon.STOP.create(), e -> stop()));

    /** The work under way; null when there is none. A work that is not this one any more has been stopped. */
    private Work running;

    /** One strategy being worked out. */
    private static final class Work {
        final AtomicReference<LlmClient> client = new AtomicReference<>();
        volatile boolean stopped;

        void stop() {
            stopped = true;
            LlmClient c = client.get();
            if (c != null) {
                c.close();
            }
        }
    }

    public StrategyView() {
        setSizeFull();
        addClassNames("page-fill", "strategy-page");
        List<DeckOption> playable = shelf.options().stream().filter(DeckOption::playable).toList();
        deck.setItems(playable);
        deck.setItemLabelGenerator(DeckOption::name);
        deck.setWidth("26em");
        writer.setLabel("Model");
        writer.setItems(Writer.values());
        writer.setItemLabelGenerator(w -> w.label);
        writer.setValue(claude.allowed() ? Writer.CLAUDE : Writer.LOCAL);
        model.needed(writer.getValue() == Writer.LOCAL);
        writer.setWidth("11em");
        wish.setPlaceholder("For example: it wins with this vampire and that card together. What should it think of?");
        wish.setWidthFull();
        wish.setMaxHeight("8em");
        write.addThemeVariants(ButtonVariant.PRIMARY);
        keep.setTooltipText("The model plays the deck by this text from its next game on");
        strategy.setSizeFull();
        lessons.setSizeFull();
        lessons.setHelperText("One line each, beginning with \"- \"; the model rewrites them after every finished game");
        work.addClassName("replay-log");
        work.setSizeFull();
        work.addClassName("panel-side");
        PageWidth.compact(this, () -> strategy.setMode(MarkdownEditor.Mode.PREVIEW)); // no room for the text and how it looks side by side

        HorizontalLayout top = new HorizontalLayout(deck, writer, model, write, stop, improve);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        HorizontalLayout keeping = new HorizontalLayout(keep, discard, status);
        keeping.setWrap(true);
        whose.addClassName("strategy-whose");
        keeping.addComponentAsFirst(whose);
        keeping.addComponentAtIndex(1, edit);
        strategy.addModeChangeListener(this::mode);
        keeping.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        top.addClassNames("panel-choose", "strategy-choose");
        wish.addClassName("panel-choose");
        keeping.addClassName("strategy-keep");
        Div bar = Panels.small(new Div(panels.button("choose", "Deck", VaadinIcon.COG, () -> {
        }), panels.button("side", "Work", VaadinIcon.LINES, () -> {
        }), stopWork));
        bar.addClassName("compact-bar");
        tabs.add("Strategy", strategy);
        tabs.add("Lessons", lessons);
        tabs.setSizeFull();
        VerticalLayout text = new VerticalLayout(tabs, keeping);
        text.setSizeFull();
        text.setPadding(false);
        text.expand(tabs);
        SplitLayout split = new SplitLayout(text, work);
        split.setSizeFull();
        split.addClassName("compact-split");
        split.setSplitterPosition(72);
        add(top, wish, split, bar);
        expand(split);

        deck.addValueChangeListener(e -> {
            String comments = e.getValue() == null ? null : replays.library().comments(e.getValue().deck().name());
            wish.setValue(comments == null ? "" : comments);
            load();
        });
        writer.addValueChangeListener(e -> {
            model.needed(e.getValue() == Writer.LOCAL);
            load();
        });
        if (!playable.isEmpty()) {
            deck.setValue(playable.getFirst());
        }
        load();
    }

    /** From reading the strategy to writing it, and back. */
    private void turn() {
        MarkdownEditor.Mode to = strategy.getMode() == MarkdownEditor.Mode.PREVIEW ? MarkdownEditor.Mode.EDIT : MarkdownEditor.Mode.PREVIEW;
        strategy.setMode(to);
        mode(to);
    }

    private void mode(MarkdownEditor.Mode mode) {
        boolean reading = mode == MarkdownEditor.Mode.PREVIEW;
        edit.setText(reading ? "Edit" : "Read");
        edit.setIcon((reading ? VaadinIcon.EDIT : VaadinIcon.EYE).create());
    }

    private DeckNotes notes() {
        return replays.library().notes(writer.getValue().folder);
    }

    /** Shows what is kept for the deck, in place of a draft. */
    private void load() {
        DeckOption d = deck.getValue();
        String plan = d == null ? null : notes().plan(d.deck().name());
        String learnt = d == null ? null : notes().lessons(d.deck().name());
        strategy.setValue(plan == null ? "" : plan);
        lessons.setValue(learnt == null ? "" : learnt);
        whose.setText(d == null ? "" : d.name() + " \u00b7 " + writer.getValue().label);
        improve.setValue(plan != null);
        improve.setEnabled(plan != null);
        status.setText(plan == null ? "No strategy yet: it is worked out when the model first plays the deck, or now." : "This is the strategy kept.");
        refresh();
    }

    private void refresh() {
        boolean busy = running != null;
        deck.setEnabled(!busy);
        writer.setEnabled(!busy);
        boolean may = writer.getValue() == Writer.LOCAL || claude.allowed();
        write.setEnabled(!busy && deck.getValue() != null && may);
        write.setTooltipText(may ? null : ClaudeAccess.WHY);
        writer.setHelperText(may ? "" : "Only administrators can have Claude work; what it wrote can be read");
        stop.setVisible(busy);
        stopWork.setVisible(busy);
        keep.setEnabled(!busy && deck.getValue() != null);
        discard.setEnabled(!busy && deck.getValue() != null);
    }

    private void write() {
        DeckOption d = deck.getValue();
        CardLibrary library = replays.library();
        Models from;
        if (writer.getValue() == Writer.LOCAL) {
            if (model.value() == null) {
                Notification.show("Choose the AI that works it out, or add one.");
                return;
            }
            from = new PlatformModels(inference, model.value()); // made here, for the user of the page
        } else {
            try {
                from = claude.models();
            } catch (SecurityException e) {
                Notification.show(e.getMessage());
                return;
            }
        }
        CardRegistry cards = shelf.game(List.of(d.deck())).registry(); // as the user of the page may use them
        DeckStudy.Given given = new DeckStudy.Given(library.plan(d.deck().name()), improve.getValue() ? strategy.getValue() : null,
                lessons.getValue(), wish.getValue());
        Work mine = new Work();
        running = mine;
        work.removeAll();
        status.setText("Working it out; this takes some minutes.");
        refresh();
        panels.open("side");
        UI ui = UI.getCurrent();
        Thread.ofVirtual().name("vtes-strategy").start(() -> {
            DeckStudy.Result result = null;
            String failure = null;
            try {
                result = DeckStudy.write(cards, d.deck(), given, (system, tools) -> {
                    LlmClient c = from.strategist(Models.Seat.study(d.deck()), system, tools);
                    mine.client.set(c);
                    if (mine.stopped) {
                        c.close();
                    }
                    return c;
                }, step -> ui.access(() -> step(mine, step)));
            } catch (RuntimeException e) {
                if (!mine.stopped) {
                    log.warn("No strategy for {}", d.name(), e);
                }
                failure = e.getMessage();
            }
            DeckStudy.Result r = result;
            String f = failure;
            if (!mine.stopped) { // the page may be gone
                ui.access(() -> done(mine, r, f));
            }
        });
    }

    private void step(Work of, String step) {
        if (running == of) {
            Div line = new Div(step);
            line.addClassName("log-line");
            work.add(line);
            line.scrollIntoView();
        }
    }

    private void done(Work of, DeckStudy.Result result, String failure) {
        if (running != of) {
            return;
        }
        running = null;
        panels.close();
        if (result == null) {
            status.setText("No strategy: " + failure);
        } else {
            strategy.setValue(result.strategy());
            tabs.setSelectedIndex(0);
            improve.setEnabled(true); // the draft too
            status.setText("A draft: read it, change what you like, and keep it. (" + result.usage().calls() + " calls of the model, "
                    + result.calls().values().stream().mapToInt(Integer::intValue).sum() + " tools used)");
        }
        refresh();
    }

    private void stop() {
        Work w = running;
        running = null;
        if (w != null) {
            w.stop();
            status.setText("Stopped.");
        }
        refresh();
    }

    private void keep() {
        try {
            String name = deck.getValue().deck().name();
            notes().keep(name, strategy.getValue());
            notes().keepLessons(name, lessons.getValue());
            load();
            Notification.show("Kept.");
        } catch (RuntimeException e) {
            log.error("The strategy could not be kept", e);
            Notification.show("It could not be kept: " + e.getMessage());
        }
    }

    @Override
    protected void onDetach(DetachEvent event) {
        stop();
        super.onDetach(event);
    }
}
