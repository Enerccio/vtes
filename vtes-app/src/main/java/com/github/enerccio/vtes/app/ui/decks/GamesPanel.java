package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.statistics.DeckRecord;
import com.github.enerccio.vtes.app.statistics.DeckRecord.CardUse;
import com.github.enerccio.vtes.app.statistics.DeckRecord.Group;
import com.github.enerccio.vtes.app.statistics.DeckRecord.Opponent;
import com.github.enerccio.vtes.app.statistics.GameFacts;
import com.github.enerccio.vtes.app.statistics.GameFacts.End;
import com.github.enerccio.vtes.app.statistics.PlayedGames;
import com.github.enerccio.vtes.app.statistics.PlayedGames.Found;
import com.github.enerccio.vtes.app.statistics.Sitting;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.select.Select;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** How the deck did in the saved games ({@link PlayedGames}): few and mixed games, so every figure says how many it is of, and nothing is concluded. */
@Configurable(preConstruction = true)
class GamesPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(GamesPanel.class);

    /** Under so many results there is no ±, no share in percent and no chart: only counts. */
    static final int FEW = 10;
    /** The rows of a table before the rest is unfolded. */
    private static final int SHOWN = 10;
    /** The rounds the chart has room for. */
    private static final int ROUNDS = 12;
    /** In the choice of a version: all of them, and the cards of no version that is kept. */
    private static final int ALL = -1;
    private static final int UNKNOWN = 0;

    @Autowired
    private PlayedGames games;

    private final CardFinder.Host host;
    private final Div about = new Div("The games saved on the Play page in which this deck sat, whoever played it. Every user can replay a saved game, so all of them are here.");
    private final Div waiting = new Div();
    private final ProgressBar bar = new ProgressBar();
    private final Span how = new Span();
    private final Select<Integer> version = new Select<>();
    private final Div result = new Div();
    /** What is unfolded; it stays so while more games come in. */
    private final Set<String> unfolded = new HashSet<>();

    private String deck;
    private Known known;
    private List<StoredDeckVersion> versions = List.of();
    private Found found;
    private Runnable stop;
    /** Counts the searches: an answer to an older one is not shown. */
    private int asked;
    private boolean filling;

    GamesPanel(CardFinder.Host host) {
        this.host = host;
        addClassNames("analysis", "trial");
        about.addClassNames("analysis-line", "analysis-less");
        waiting.add(bar, how);
        waiting.addClassName("trial-state");
        version.setLabel("Version");
        version.setWidthFull();
        version.setItemLabelGenerator(this::label);
        version.addValueChangeListener(e -> {
            if (!filling && e.getValue() != null) {
                fill();
            }
        });
        waiting.setVisible(false);
        version.setVisible(false);
        add(about, version, waiting, result);
    }

    /** @param versions of the deck, the last one first; none for a bundled one */
    void show(String deck, Known known, List<StoredDeckVersion> versions) {
        boolean other = !deck.equals(this.deck);
        this.deck = deck;
        this.known = known;
        this.versions = versions;
        if (other) {
            found = null;
            result.removeAll();
            version.setVisible(false);
        }
        search();
    }

    private void search() {
        stop();
        UI ui = UI.getCurrent();
        if (deck == null || ui == null) {
            return;
        }
        int mine = ++asked;
        try {
            stop = games.look(deck, f -> {
                try {
                    ui.access(() -> {
                        if (mine == asked) {
                            found(f);
                        }
                    });
                } catch (UIDetachedException e) {
                    // the page is gone, and with it the search
                }
            });
            waiting(new Found(List.of(), 0, 0, 0, false));
        } catch (Exception e) {
            log.error("The saved games of the deck {} could not be looked for", deck, e);
            found(null);
        }
    }

    private void stop() {
        asked++;
        if (stop != null) {
            stop.run();
            stop = null;
        }
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        if (deck != null && stop == null) {
            search();
        }
    }

    @Override
    protected void onDetach(DetachEvent event) {
        stop();
        super.onDetach(event);
    }

    // ---- what comes in ------------------------------------------------------------------------------------------------

    private void waiting(Found f) {
        waiting.setVisible(!f.over());
        bar.setIndeterminate(f.all() == 0);
        if (f.all() > 0) {
            bar.setMax(f.all());
            bar.setValue(f.done());
        }
        how.setText(f.all() == 0 ? "Looking through the saved games" : "Playing them through: " + f.done() + " of " + f.all() + ". What is found is kept, so the next time is quick.");
    }

    private void found(Found f) {
        if (f == null) {
            waiting.setVisible(false);
            result.removeAll();
            result.add(new Div("The saved games could not be read."));
            return;
        }
        boolean less = !f.over() && found != null && found.over(); // what is shown is of more games
        waiting(f);
        if (less) {
            return;
        }
        found = f;
        List<Integer> items = new ArrayList<>(List.of(ALL));
        f.sittings().stream().map(Sitting::version).distinct().sorted(Comparator.reverseOrder()).forEach(items::add);
        Integer was = version.getValue();
        filling = true;
        version.setItems(items);
        version.setValue(was != null && items.contains(was) ? was : ALL);
        version.setVisible(items.size() > 2 || items.contains(UNKNOWN));
        filling = false;
        fill();
    }

    private String label(Integer v) {
        long n = found == null ? 0 : found.sittings().stream().filter(s -> v == ALL || s.version() == v).map(Sitting::game).distinct().count();
        String of = versions.stream().filter(x -> x.getNumber() == v && x.getLabel() != null).map(x -> ": " + x.getLabel()).findFirst().orElse("");
        return (v == ALL ? "Every version" : v == UNKNOWN ? (versions.isEmpty() ? "The list as it was before" : "Cards of no version that is kept")
                : versions.isEmpty() ? "The list as it is" : "Version " + v + of) + " \u00b7 " + games(n);
    }

    // ---- what it says -------------------------------------------------------------------------------------------------

    private void fill() {
        result.removeAll();
        int v = version.getValue() == null ? ALL : version.getValue();
        DeckRecord r = DeckRecord.of(found.sittings().stream().filter(s -> v == ALL || s.version() == v).toList());
        if (r.games() == 0) {
            if (found.over()) {
                line("No saved game has this deck yet. A game on the Play page is saved when it ends, and when you leave it.");
                doubt();
            }
            return;
        }
        int n = r.counted().size();
        if (n > 0) {
            points(r, n);
        } else {
            line(games(r.games()) + " with this deck, and the result of none is known.");
        }
        missing(r, n);
        if (n > 0) {
            endings(r, n);
            players(r);
            positions(r);
            opponents(r);
            pool(r, n);
            library(r, n);
            crypt(r, n);
        }
        list(r, v);
    }

    private void title(String text, String about) {
        H4 h = new H4(text);
        if (about != null) {
            h.getElement().setAttribute("title", about);
        }
        result.add(h);
    }

    private Div line(String text) {
        Div d = new Div(text);
        d.addClassName("analysis-line");
        result.add(d);
        return d;
    }

    private static String games(long n) {
        return n == 1 ? "1 game" : n + " games";
    }

    private void points(DeckRecord r, int n) {
        Div tiles = new Div(TrialResult.tile(TrialResult.number(r.vp().value(), 2), n < FEW ? "" : "\u00b1 " + TrialResult.number(r.vp().margin(), 2), "victory points a game, " + games(n),
                        r.averageOf() == 0 ? "" : "an average seat: " + TrialResult.number(r.average(), 2) + (r.averageOf() == n ? "" : " (" + games(r.averageOf()) + " played to the end)")),
                TrialResult.tile(r.wins() + " of " + r.winsOf(), "", "games won", ""));
        tiles.addClassName("trial-tiles");
        tiles.getElement().setAttribute("title", "Counted as in a tournament round: a game is won with at least 2 victory points and more than anyone else, and being in at the time limit is worth half a point.");
        result.add(tiles);
        if (n < FEW) {
            Div few = line(n == 1 ? "One game says nothing about the deck." : n + " games are too few to say anything about the deck. The numbers only tell what happened in them.");
            few.addClassName("trial-stale");
        } else {
            line("Different players, tables and versions are mixed here, so the numbers tell what happened, not how good the deck is. The Test tab measures that.").addClassName("analysis-less");
        }
        line("Victory points: " + String.join(", ", r.spread().entrySet().stream().map(e -> points(e.getKey()) + " in " + games(e.getValue())).toList()) + ".");
        long at = r.counted().stream().map(Sitting::game).distinct().count();
        if (at < n) {
            line("It sat more than once at a table: " + n + " results from " + games(at) + ", each counted as a game here.").addClassName("analysis-less");
        }
    }

    private static String points(double vp) {
        return vp == Math.rint(vp) ? String.valueOf((int) vp) : vp == 0.5 ? "\u00bd" : TrialResult.number(vp, 1);
    }

    /** The games that are in no number, and why. */
    private void missing(DeckRecord r, int n) {
        List<String> out = new ArrayList<>();
        note(out, r.unfinished(), "saved in the middle");
        note(out, r.left(), "left when the person was ousted, with this deck played by a bot");
        note(out, r.stopped(), "stopped by a card's text");
        note(out, r.lost().size(), "can't be played through any more (see the list)");
        note(out, r.twice(), "the same as another one, to the last decision");
        if (!out.isEmpty()) {
            line("Not counted: " + String.join("; ", out) + ".").addClassName("analysis-less");
        }
        long renamed = r.counted().stream().filter(Sitting::renamed).map(Sitting::game).distinct().count();
        if (renamed > 0) {
            line(games(renamed) + " under another name: known by the cards, which are those of a version of this deck.").addClassName("analysis-less");
        }
        long other = r.counted().stream().filter(s -> !s.facts().scripts()).map(Sitting::game).distinct().count();
        if (other > 0) {
            line(games(other) + (other == 1 ? " was" : " were") + " played before the last change to the cards. " + (other == 1 ? "It still comes" : "They still come") + " to the same end.").addClassName("analysis-less");
        }
        doubt();
    }

    private void doubt() {
        if (found.doubt() > 0) {
            line(games(found.doubt()) + " under this deck's name " + (found.doubt() == 1 ? "has" : "have") + " cards of no version that is kept. It may have been another deck, so "
                    + (found.doubt() == 1 ? "it is" : "they are") + " left out.").addClassName("analysis-less");
        }
    }

    private static void note(List<String> out, int n, String what) {
        if (n > 0) {
            out.add(games(n) + " " + what);
        }
    }

    private void endings(DeckRecord r, int n) {
        title("How the games went", null);
        List<String> out = new ArrayList<>();
        r.endings().forEach((e, k) -> out.add((switch (e) {
            case LAST -> "the last one in";
            case IN -> "in at the time limit";
            case OUSTED -> "ousted";
            case WITHDREW -> "withdrew";
        }) + " " + k + "\u00d7"));
        line("For this deck: " + String.join(", ", out) + ".");
        line("It ousted " + r.made() + (r.made() == 1 ? " Methuselah" : " Methuselahs") + " and was ousted " + r.endings().getOrDefault(End.OUSTED, 0) + "\u00d7, in " + games(n) + ".");
        DeckRecord.Length l = r.length();
        line("Until it was out or the game over: " + (l.least() == l.most() ? l.least() + (l.least() == 1 ? " round" : " rounds")
                : TrialResult.number(l.mean(), 1) + " rounds on average, " + l.least() + " to " + l.most()) + ".");
    }

    private void players(DeckRecord r) {
        title("Played by", "A computer player by its name, a bot without one by its kind. The save doesn't say which person played");
        groups(r.players(), "Player", Function.identity());
    }

    private void positions(DeckRecord r) {
        title("Place at the table", "In the order of the first turns. Tables of all sizes are together");
        groups(r.positions(), "Turn", p -> switch (p) {
            case "1" -> "first";
            case "2" -> "second";
            case "3" -> "third";
            case "4" -> "fourth";
            case "5" -> "fifth";
            default -> p;
        });
    }

    private void groups(List<Group> of, String what, Function<String, String> name) {
        Div t = TrialResult.table("games-table", what, "Games", "VP a game", "Won");
        of.forEach(g -> cells(t, g.results(), new Span(name.apply(g.name())), new Span(String.valueOf(g.results())), new Span(TrialResult.number(g.vp(), 2)),
                new Span(g.wins() + (g.winsOf() == g.results() ? "" : " of " + g.winsOf()))));
        result.add(t);
    }

    /** @param of the games of the row: a few are written fainter */
    private static void cells(Div table, int of, Component... cells) {
        for (Component c : cells) {
            if (of < 3) {
                c.getElement().getClassList().add("analysis-less");
            }
            table.add(c);
        }
    }

    private void opponents(DeckRecord r) {
        title("Decks it met", "Counted for each seat of the other deck. As prey: it sat to the left of this deck when the game began. In brackets this deck's victory points a game then. Ousts: how often this deck ousted it, and how often it was ousted by it");
        fold("decks", r.opponents(), "decks", of -> {
            Div t = TrialResult.table("games-met", "Deck", "Met", "As prey", "As predator", "Ousts");
            of.forEach(o -> cells(t, o.met(), new Span(o.name()), new Span(String.valueOf(o.met())), met(o.prey(), o.preyVp()), met(o.predator(), o.predatorVp()), ousts(o)));
            return t;
        });
    }

    private static Span ousts(Opponent o) {
        Span s = new Span(o.ousted() + " : " + o.by());
        s.getElement().setAttribute("title", "This deck ousted it " + o.ousted() + "\u00d7 and was ousted by it " + o.by() + "\u00d7");
        return s;
    }

    private static Span met(int n, double vp) {
        return new Span(n == 0 ? "" : n + " (" + TrialResult.number(vp, 1) + ")");
    }

    /** Its pool at the end of each round. With few games as a table: a line would look like more than it is. */
    private void pool(DeckRecord r, int n) {
        List<TrialReport.Round> in = r.rounds().stream().filter(x -> x.in() > 0 && x.round() <= ROUNDS).toList();
        if (in.isEmpty()) {
            return;
        }
        title("Pool", "At the end of each round, in the games the deck was still in then. A round is as many turns as the table had seats");
        if (n < FEW) {
            Div t = TrialResult.table("games-table", "Round", "Games", "Its pool", "The others'");
            in.forEach(x -> cells(t, x.in(), new Span(String.valueOf(x.round())), new Span(String.valueOf(x.in())),
                    new Span(TrialResult.number(x.pool(), 1)), new Span(TrialResult.number(x.others(), 1))));
            result.add(t);
            return;
        }
        int top = (int) Math.ceil(in.stream().mapToDouble(x -> Math.max(x.high(), x.others())).max().orElse(30) / 10) * 10;
        int height = 110;
        StringBuilder s = TrialResult.open(height + 34);
        for (int y = 0; y <= top; y += top > 40 ? 20 : 10) {
            TrialResult.grid(s, TrialResult.y(y, top, height), String.valueOf(y), y == 0);
        }
        List<TrialReport.Round> wide = in.stream().filter(x -> x.in() >= 4).toList(); // half of fewer games is no half
        StringBuilder band = new StringBuilder();
        wide.forEach(x -> band.append(TrialResult.point(x.round(), TrialResult.y(x.high(), top, height))));
        wide.reversed().forEach(x -> band.append(TrialResult.point(x.round(), TrialResult.y(x.low(), top, height))));
        s.append("<polygon class='trial-band' points='").append(band).append("'/>");
        TrialResult.path(s, "trial-others", in.stream().map(x -> TrialResult.point(x.round(), TrialResult.y(x.others(), top, height))).toList());
        TrialResult.path(s, "trial-own", in.stream().map(x -> TrialResult.point(x.round(), TrialResult.y(x.pool(), top, height))).toList());
        for (TrialReport.Round x : in) {
            s.append("<text class='trial-axis' text-anchor='middle' x='").append(TrialResult.x(x.round())).append("' y='").append(height + 26).append("'>").append(x.in()).append("</text>");
            TrialResult.hover(s, x.round(), height, "Round " + x.round() + ": " + TrialResult.number(x.pool(), 1) + " pool, in half of the games " + TrialResult.number(x.low(), 0) + " to "
                    + TrialResult.number(x.high(), 0) + "; the others " + TrialResult.number(x.others(), 1) + ". Still in: " + x.in() + " of " + n);
        }
        s.append("<text class='trial-axis' text-anchor='end' x='19' y='").append(height + 26).append("'>n</text>");
        result.add(TrialResult.legend("trial-own", "this deck, with the middle half of its games", "trial-others", "the others still in"), TrialResult.close(s, height));
        line("Under each round (n): the games it was still in at its end." + (r.rounds().size() > ROUNDS ? " The rounds after the twelfth are left out." : "")).addClassName("analysis-less");
    }

    private void library(DeckRecord r, int n) {
        title("Library cards", "Copies in the deck, and over all these games: the copies seen, how many one would expect to see by chance (their part of the deck, of the cards it drew), those played, and those held in hand at the end");
        line("A game: " + TrialResult.number(r.drawn(), 1) + " cards seen, " + TrialResult.number(r.played(), 1) + " played, " + TrialResult.number(r.kept(), 1) + " left in hand at the end (" + games(n) + ").");
        uses("library", r.library(), n, "Held");
    }

    private void crypt(DeckRecord r, int n) {
        title("Crypt cards", "Copies in the deck, and over all these games: the copies drawn, how many one would expect by chance, those that came into play, and those that didn't");
        line("Over " + games(n) + ", with 4 drawn at the start of each.");
        uses("crypt", r.crypt(), n, "Not out");
    }

    private void uses(String part, List<CardUse> all, int n, String kept) {
        fold(part, all, "cards", of -> {
            Div t = TrialResult.table("games-cards", "Card", "Copies", "Seen", "Chance", "Played", kept);
            of.forEach(c -> {
                Span played = new Span(String.valueOf(c.played()));
                played.getElement().setAttribute("title", c.played() + " played, " + c.lost() + " discarded or lost, " + c.kept() + " left at the end; seen in " + games(c.games()));
                Span copies = new Span(TrialResult.number((double) c.copies() / n, c.copies() % n == 0 ? 0 : 1));
                copies.getElement().setAttribute("title", "In the deck, on average over the games");
                cells(t, Math.max(3, c.drawn()), card(c.card()), copies, new Span(String.valueOf(c.drawn())), new Span(TrialResult.number(c.expected(), 1)), played, new Span(String.valueOf(c.kept())));
            });
            return t;
        });
    }

    /** The first rows, and the others to be unfolded. */
    private <T> void fold(String id, List<T> of, String what, Function<List<T>, Component> table) {
        int first = of.size() <= SHOWN + 3 ? of.size() : SHOWN;
        result.add(table.apply(of.subList(0, first)));
        if (first < of.size()) {
            NativeDetails d = new NativeDetails("The other " + (of.size() - first) + " " + what, table.apply(of.subList(first, of.size())));
            d.setOpen(unfolded.contains(id));
            d.addToggleListener(e -> {
                if (e.isOpened()) {
                    unfolded.add(id);
                } else {
                    unfolded.remove(id);
                }
            });
            result.add(d);
        }
    }

    private Component card(int id) {
        Ir.CardProgram p = known.registry().find(id).orElse(null);
        if (p == null) {
            return new Span(known.name(id));
        }
        Span s = new Span(CardPanel.name(p));
        s.addClassName("analysis-card");
        s.getElement().addEventListener("mouseenter", e -> host.point(p));
        s.getElement().addEventListener("click", e -> host.open(p));
        return s;
    }

    /** Every game with what became of the deck in it, the last one first, to be replayed. */
    private void list(DeckRecord r, int v) {
        title("The games", null);
        Map<String, List<Sitting>> of = new java.util.LinkedHashMap<>();
        found.sittings().stream().filter(s -> v == ALL || s.version() == v).forEach(s -> of.computeIfAbsent(s.game(), k -> new ArrayList<>()).add(s));
        fold("games", List.copyOf(of.values()), "games", all -> {
            Div rows = new Div();
            all.forEach(g -> rows.add(game(g)));
            return rows;
        });
    }

    private Div game(List<Sitting> of) {
        Sitting s = of.getFirst();
        Anchor when = new Anchor("replay?game=" + s.game(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(s.saved()));
        when.getElement().setAttribute("title", "Replay it");
        Div head = new Div(when, new Span(" " + (s.facts().state() == GameFacts.State.LOST ? "can't be played through any more"
                : String.join("; ", of.stream().map(GamesPanel::outcome).toList()))));
        Div row = new Div(head);
        row.addClassName("games-game");
        List<String> others = new ArrayList<>(s.decks());
        others.remove(s.seat());
        Div with = new Div((s.facts().state() == GameFacts.State.LOST ? s.facts().why() + " " : "") + "With " + String.join(", ", others));
        with.addClassName("analysis-less");
        row.add(with);
        return row;
    }

    private static String outcome(Sitting s) {
        return switch (s.facts().state()) {
            case UNFINISHED -> "saved in the middle, on turn " + s.facts().turns();
            case STOPPED -> "stopped by a card's text on turn " + s.facts().turns();
            case LOST -> "";
            case LEFT, ENDED, LIMIT -> !s.counts() ? "left on turn " + s.facts().turns() + ", when the person was ousted"
                    : points(s.vp(s.seat())) + " VP, " + (switch (s.own().end()) {
                case LAST -> "the last one in";
                case IN -> "in at the time limit";
                case OUSTED -> "ousted in round " + s.own().out();
                case WITHDREW -> "withdrew in round " + s.own().out();
            }) + (Boolean.TRUE.equals(s.won()) ? ", won" : "");
        };
    }
}
