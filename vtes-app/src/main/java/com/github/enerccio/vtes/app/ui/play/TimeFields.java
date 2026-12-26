package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.ArrayList;
import java.util.List;

/** The times of a table of several people. */
public class TimeFields extends HorizontalLayout {

    private record Pace(String label, long millis) {
    }

    private record Clocks(String label, long decision, long reserve) {
    }

    private final Select<Pace> pace = new Select<>();
    private final Select<Clocks> clock = new Select<>();

    /** @param endless a table without a clock can be chosen */
    public TimeFields(boolean endless) {
        pace.setLabel("Time to react");
        pace.setItems(new Pace("short (2 s)", 2000), new Pace("normal (4 s)", 4000), new Pace("long (7 s)", 7000), new Pace("very long (12 s)", 12_000));
        pace.setItemLabelGenerator(Pace::label);
        pace.setValue(pace.getListDataView().getItem(1));
        pace.setTooltipText("After everything that happens the table rests so long, and who has a card for it can play it. It rests as long when nobody has one, so nobody learns anything from it; when all go on it is shorter");
        clock.setLabel("Time for a decision");
        List<Clocks> all = new ArrayList<>(List.of(new Clocks("30 s, and 5 min in reserve", 30_000, 300_000), new Clocks("1 min, and 10 min in reserve", 60_000, 600_000), new Clocks("2 min, and 20 min in reserve", 120_000, 1_200_000)));
        if (endless) {
            all.add(new Clocks("as long as one likes", 0, 0));
        }
        clock.setItems(all);
        clock.setItemLabelGenerator(Clocks::label);
        clock.setValue(all.get(1));
        clock.setWidth("17em");
        clock.setTooltipText("The reserve is for the whole game. When both are used up the person passes, or a rule bot chooses what has to be chosen. "
                + (endless ? "The clock stands while nobody has the table open" : "The clock runs whether they are there or not, so that nobody holds up the others"));
        add(pace, clock);
        setWrap(true);
        setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
    }

    public Times value() {
        return new Times(pace.getValue().millis, clock.getValue().decision, clock.getValue().reserve);
    }

    /** The times in words. */
    public static String words(Times t) {
        return t.rest() / 1000 + " s to react" + (t.decision() == 0 ? ", no clock" : ", " + time(t.decision()) + " for a decision and " + time(t.reserve()) + " in reserve for the game");
    }

    private static String time(long millis) {
        return millis % 60_000 == 0 ? millis / 60_000 + " min" : millis / 1000 + " s";
    }
}
