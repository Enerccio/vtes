package com.github.enerccio.vtes.app.ui.replay;

import com.github.enerccio.vtes.bots.llm.Chat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * What the models of a game were sent, looked up and answered, beside its replay: a row for each decision, a click opens
 * the whole text. The rows of the step shown are marked.
 */
class ChatPanel extends VerticalLayout {

    private static final int ALL = -1;

    private final Select<Integer> seat = new Select<>();
    private final Grid<Chat.Entry> grid = new Grid<>();
    private List<String> names = List.of();
    private List<Chat.Entry> entries = List.of();
    private List<Chat.Entry> shown = List.of();
    /** The answers of the step shown: {@code [from, to)}. */
    private int from;
    private int to;

    /** @param jump goes to the step of an answer, by the answer's number */
    ChatPanel(IntConsumer jump) {
        setSizeFull();
        setPadding(false);
        setSpacing(false);
        seat.setItemLabelGenerator(i -> i == ALL ? "Every model" : names.get(i));
        seat.addValueChangeListener(e -> filter());
        seat.setWidthFull();
        grid.addThemeVariants(GridVariant.NO_BORDER, GridVariant.LUMO_COMPACT, GridVariant.WRAP_CELL_CONTENT);
        grid.addComponentColumn(ChatPanel::row).setHeader("Turn, question and answer").setFlexGrow(1);
        grid.setSelectionMode(Grid.SelectionMode.NONE);
        grid.addItemClickListener(e -> open(e.getItem(), jump));
        grid.setPartNameGenerator(e -> e.answer() >= from && e.answer() < to ? "current-step" : null);
        grid.setSizeFull();
        add(seat, grid);
        expand(grid);
    }

    void show(List<Chat.Entry> entries, List<String> names) {
        this.names = names;
        this.entries = entries;
        List<Integer> seats = new java.util.ArrayList<>(List.of(ALL));
        entries.stream().map(Chat.Entry::seat).distinct().sorted().forEach(seats::add);
        seat.setItems(seats);
        seat.setValue(ALL);
        filter();
    }

    private void filter() {
        int s = seat.getValue() == null ? ALL : seat.getValue();
        shown = entries.stream().filter(e -> s == ALL || e.seat() == s).toList();
        grid.setItems(shown);
        reveal();
    }

    /** Marks the decisions of a step, and scrolls to the first of them (or the last one before it). */
    void step(int from, int to) {
        this.from = from;
        this.to = to;
        grid.getDataProvider().refreshAll();
        reveal();
    }

    private void reveal() {
        int at = -1;
        for (int i = 0; i < shown.size(); i++) {
            int answer = shown.get(i).answer();
            if (answer >= to) {
                break;
            }
            at = i;
            if (answer >= from) {
                break;
            }
        }
        if (at >= 0) {
            grid.scrollToIndex(at);
        }
    }

    private static Component row(Chat.Entry e) {
        Span what = new Span(title(e));
        Span why = new Span(e.kind() == Chat.Kind.QUESTION ? e.reason() : e.kind() == Chat.Kind.SYSTEM ? "" : e.reply());
        why.addClassName("chat-reason");
        Div row = new Div(what, why);
        row.addClassName("chat-row");
        return row;
    }

    private static String title(Chat.Entry e) {
        return "Turn " + e.turn() + " · " + switch (e.kind()) {
            case SYSTEM -> "system prompt";
            case QUESTION -> e.question() + " → " + e.reply();
            case SUMMARY -> "summary of the round";
            case LESSONS -> "lessons of the game";
            case FAILURE -> e.question() + ": no answer (" + e.reply() + ")";
        };
    }

    /** The whole text of an entry, in a window of its own. */
    private void open(Chat.Entry e, IntConsumer jump) {
        Dialog d = new Dialog(names.get(e.seat()) + " · " + title(e));
        d.setWidth("min(60em, 95vw)");
        d.setHeight("90vh");
        d.setResizable(true);
        d.setDraggable(true);
        VerticalLayout v = new VerticalLayout();
        v.setPadding(false);
        v.setSpacing(false);
        if (e.kind() != Chat.Kind.SYSTEM) {
            v.add(text(e.millis() > 0 ? String.format(java.util.Locale.ROOT, "Answered in %.1f s", e.millis() / 1000.0) : "Answered",
                    e.reason() == null || e.reason().isEmpty() ? e.reply() : e.reply() + "\n" + e.reason(), true));
        }
        for (Chat.Lookup l : e.lookups()) {
            v.add(text("Looked up: " + l.tool() + " " + l.input(), l.output(), false));
        }
        v.add(text("What it was sent", e.sent(), true));
        d.add(v);
        if (e.answer() >= 0) {
            d.getFooter().add(new Button("Show this moment", x -> {
                d.close();
                jump.accept(e.answer());
            }));
        }
        d.getFooter().add(new Button("Close", x -> d.close()));
        d.open();
    }

    private static Details text(String title, String text, boolean open) {
        Pre pre = new Pre(text);
        pre.addClassName("chat-text");
        Details d = new Details(title, pre);
        d.setOpened(open);
        d.setWidthFull();
        return d;
    }
}
