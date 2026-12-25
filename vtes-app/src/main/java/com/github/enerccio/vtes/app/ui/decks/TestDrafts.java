package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.producttests.ProductTests;
import com.github.enerccio.vtes.app.producttests.ProductTests.Kept;
import com.github.enerccio.vtes.app.producttests.ProductTests.Shown;
import com.github.enerccio.vtes.bots.draft.ProductRuns;
import com.github.enerccio.vtes.bots.draft.ProductRuns.Run;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.draft.Draft;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The drafts of a test, one at a time: who won, each player's deck and picks, and the games, which are played again to be replayed. */
@Configurable(preConstruction = true)
class TestDrafts extends Div {

    @Autowired
    private ProductTests tests;

    private final ComboBox<Integer> number = new ComboBox<>("Draft");
    private final Div one = new Div();
    private Kept kept;
    private String test;
    private int done;
    private CardRegistry registry;

    TestDrafts() {
        addClassName("test-drafts");
        number.setWidth("8em");
        number.addValueChangeListener(e -> open());
        Button before = new Button(VaadinIcon.ANGLE_LEFT.create(), e -> go(-1));
        before.setAriaLabel("The draft before");
        Button next = new Button(VaadinIcon.ANGLE_RIGHT.create(), e -> go(1));
        next.setAriaLabel("The next draft");
        Div top = new Div(number, before, next);
        top.addClassName("set-about");
        add(top, one);
    }

    void show(Shown shown, CardRegistry registry) {
        this.registry = registry;
        String uuid = shown.stored().getUuid();
        if (uuid.equals(test) && done == shown.done()) {
            return;
        }
        Integer at = uuid.equals(test) ? number.getValue() : null;
        test = uuid;
        done = shown.done();
        ProductsView.run("read", () -> kept = tests.runs(uuid));
        List<Integer> all = kept == null ? List.of() : List.copyOf(kept.runs().keySet());
        number.setItems(all);
        if (all.isEmpty()) {
            one.removeAll();
            one.add(new Div(done == 0 ? "None is over yet." : "The drafts of this test are not kept any more, only its report: those of the last " + ProductTests.KEPT + " tests are."));
        } else {
            number.setValue(at != null && all.contains(at) ? at : all.getFirst());
        }
    }

    private void go(int by) {
        List<Integer> all = kept == null ? List.of() : List.copyOf(kept.runs().keySet());
        int i = all.indexOf(number.getValue()) + by;
        if (i >= 0 && i < all.size()) {
            number.setValue(all.get(i));
        }
    }

    private void open() {
        Run r = number.getValue() == null || kept == null ? null : kept.runs().get(number.getValue());
        if (r == null) {
            return;
        }
        one.removeAll();
        Event event = kept.test().event(r.number(), r.results());
        List<Event.Standing> standings = event.standings();
        Div players = new Div();
        for (Event.Standing s : standings) {
            players.add(player(r, s, event.plan().hasFinal()));
        }
        one.add(new H3("Players"), note("GW: games won, VP: victory points in the rounds. Open a player to see their deck and picks."), players);
        for (int round = event.round(); round >= 1; round--) {
            one.add(new H3(event.last(round) ? "Final" : "Round " + round + (round == 1 ? ", at the tables that drafted together" : "")));
            for (Event.Table t : event.tables(round)) {
                one.add(game(r, event, t));
            }
        }
    }

    private static Div note(String text) {
        Div d = new Div(text);
        d.addClassName("deck-facts");
        return d;
    }

    private Component player(Run r, Event.Standing s, boolean last) {
        ProductRuns.Player p = r.players().get(s.player());
        Map<String, Integer> clans = new TreeMap<>();
        p.crypt().forEach(c -> clans.merge(registry.find(c).map(DeckList::clan).orElse("?"), 1, Integer::sum));
        String most = clans.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(3).map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
        Span name = new Span(s.rank() + ". " + ProductRuns.name(s.player()));
        name.addClassName("test-player");
        Span facts = new Span((s.last() == null ? "" : "final " + number(s.last()) + " VP \u00b7 ") + s.wins() + " GW, " + number(s.vp()) + " VP \u00b7 " + most + (p.fancy() ? " \u00b7 picked by fancy" : ""));
        facts.addClassName("deck-facts");
        Details d = new Details(new Span(name, facts));
        d.addOpenedChangeListener(e -> {
            if (e.isOpened() && d.getContent().findAny().isEmpty()) {
                d.add(deck(r, s.player()));
            }
        });
        return d;
    }

    static String number(double n) {
        return n == Math.rint(n) ? String.valueOf((long) n) : String.valueOf(n);
    }

    private Component deck(Run r, int player) {
        ProductRuns.Player p = r.players().get(player);
        Div crypt = list("Crypt", p.crypt());
        Div library = list("Library", p.library());
        Div picks = new Div(new H3("Picks"));
        picks.addClassName("test-picks");
        Draft d = kept.test().draft(r.number(), IntStream.range(0, r.players().size()).mapToObj(x -> List.<Integer>of()).toList());
        List<Integer> left = new ArrayList<>(p.crypt());
        left.addAll(p.library());
        List<Integer> rounds = new ArrayList<>(); // of which booster each pick is
        while (!d.over()) {
            for (int s = 0; s < r.players().size(); s++) {
                if (!d.pack(s).isEmpty()) {
                    if (s == player) {
                        rounds.add(d.round(s));
                    }
                    d.pick(s, r.players().get(s).picks().get(d.picks(s).size()));
                }
            }
        }
        Div now = null;
        for (int i = 0; i < p.picks().size(); i++) {
            if (i == 0 || !rounds.get(i).equals(rounds.get(i - 1))) {
                now = new Div(new Span("Booster " + rounds.get(i) + ":"));
                picks.add(now);
            }
            int card = p.picks().get(i);
            Button b = ProductTestView.card(card, registry);
            if (!left.remove((Integer) card)) {
                b.addClassName("test-out");
                b.setTooltipText("Not in the deck");
            }
            now.add(b);
        }
        Div all = new Div(crypt, library, picks);
        all.addClassName("test-deck");
        return all;
    }

    /** The cards by type, those of a type by name. */
    private Div list(String title, List<Integer> cards) {
        Map<String, Map<Integer, Integer>> types = new TreeMap<>();
        cards.forEach(c -> types.computeIfAbsent(registry.find(c).map(p -> p.traits().crypt() ? "" : DeckList.type(p)).orElse("?"), k -> new TreeMap<>()).merge(c, 1, Integer::sum));
        Div all = new Div();
        all.addClassName("test-list");
        types.forEach((type, copies) -> {
            if (!type.isEmpty()) {
                Div head = new Div(type + " (" + copies.values().stream().mapToInt(n -> n).sum() + ")");
                head.addClassName("test-head");
                all.add(head);
            }
            copies.entrySet().stream().sorted(Comparator.comparing(e -> ProductTestView.name(e.getKey(), registry)))
                    .forEach(e -> all.add(new Div(new Span(e.getValue() + "\u00d7 "), ProductTestView.card(e.getKey(), registry))));
        });
        return new Div(new H3(title + " (" + cards.size() + ")"), all);
    }

    private Component game(Run r, Event event, Event.Table t) {
        Event.Result of = event.result(t.round(), t.table());
        Span seats = new Span(IntStream.range(0, t.seats().size()).mapToObj(s -> ProductRuns.name(t.seats().get(s)) + (of == null ? "" : " " + number(of.vps().get(s)) + " VP")).collect(Collectors.joining(", ")));
        Div d = new Div(seats);
        if (of != null) {
            int round = (Math.max(1, of.turns()) - 1) / t.seats().size() + 1;
            Anchor replay = new Anchor("replay?game=" + ProductTests.id(test, r.number(), t.round(), t.table()), "Replay");
            replay.getElement().setAttribute("router-link", true);
            Span end = new Span(switch (of.end()) {
                case OVER -> "over in round " + round;
                case TIME -> "ended by the time limit";
                case BROKEN -> "broke off in round " + round;
            });
            end.addClassName("deck-facts");
            d.add(end, replay);
        }
        d.addClassName("test-game");
        return d;
    }
}
