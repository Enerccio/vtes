package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.trials.StoredTrial;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.bots.TrialReport.Round;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** What a test of a deck found ({@link TrialReport}), in a few numbers, two small charts by round and tables of the cards. */
class TrialResult extends Div {

    /** The library cards shown before the rest is unfolded. */
    private static final int SHOWN = 10;
    /** The charts' measures: the columns of the rounds begin after the numbers of the axis. */
    private static final int LEFT = 24;
    private static final int COLUMN = 28;

    private final CardFinder.Host host;
    /** What the user knows of the cards in the result shown. */
    private Known known;
    /** What is unfolded; it stays so while a test goes on and is shown again and again. */
    private final Set<String> unfolded = new HashSet<>();

    TrialResult(CardFinder.Host host) {
        this.host = host;
    }

    void clear() {
        removeAll();
    }

    /** @param open whether its games still go on, so that every judgement is one of the moment */
    void show(Known known, StoredTrial t, TrialReport r, boolean open) {
        this.known = known;
        removeAll();
        if (r.failed() > 0) {
            Div failed = line((r.failed() == 1 ? "One game" : r.failed() + " games") + " broke off with an error and " + (r.failed() == 1 ? "is" : "are") + " in no number here.");
            failed.getElement().setAttribute("title", String.join("\n", r.errors()));
            add(failed);
        }
        if (r.games() == 0) {
            return;
        }
        if (r.difference() != null) {
            compared(t, r, open);
        }
        TrialReport.Result a = r.tested();
        title(r.difference() == null ? "Result" : tested(t), null);
        points(a, r.games(), open);
        line("Against: " + t.getField() + ". Played by the " + TrialPanel.name(t.getBot()).toLowerCase(Locale.ROOT) + ", " + r.games() + " games.").addClassName("analysis-less");
        endings(a.endings(), r.games());
        pool(a.rounds(), r.games());
        ousts(a.rounds(), r.games());
        crypt(a, r.games());
        library(a);
    }

    // ---- the numbers ------------------------------------------------------------------------------------------------

    private void points(TrialReport.Result a, int games, boolean open) {
        Div tiles = new Div(tile(number(a.vp().value(), 2), "± " + number(a.vp().margin(), 2), "victory points a game", "an average seat here: " + number(a.averageVp(), 2)),
                tile(percent(a.wins().value()), "± " + percent(a.wins().margin()), "of the games won", "an average seat here: " + percent(a.averageWins())));
        tiles.addClassName("trial-tiles");
        tiles.getElement().setAttribute("title", "A game is won with at least 2 victory points and more than anyone else; being in at the time limit is worth half a point. "
                + "The true value lies within the ± in 19 of 20 tests.");
        add(tiles);
        double d = a.vp().value() - a.averageVp();
        line(games < 30 ? "Too few games to say more."
                : (open ? "So far: " : "") + (Math.abs(d) <= a.vp().margin() ? "About as good as an average deck at these tables."
                : d > 0 ? "Better than an average deck at these tables." : "Worse than an average deck at these tables."));
    }

    private static Div tile(String value, String margin, String what, String than) {
        Span v = new Span(value);
        v.addClassName("trial-value");
        Span m = new Span(margin);
        m.addClassName("analysis-less");
        Div w = new Div(what);
        Div t = new Div(than);
        t.addClassName("analysis-less");
        return new Div(new Div(v, m), w, t);
    }

    private void compared(StoredTrial t, TrialReport r, boolean open) {
        TrialReport.Difference d = r.difference();
        String tested = tested(t);
        title(t.getProposal() != null ? "The change against " + (t.getVersion() == 0 ? "the deck" : "version " + t.getVersion()) + " as it is"
                : tested + " against version " + t.getAgainst(), "Both played every game at the same table, in the same seat, against the same decks in the same order");
        if (t.getProposal() != null) {
            line(t.getProposal());
        }
        Div verdict = line((open ? "So far: " : "") + verdict(d, tested));
        verdict.addClassName("trial-verdict");
        Div table = table("trial-compare", "", t.getProposal() != null ? "Changed" : "v" + t.getVersion(), t.getProposal() != null ? "As it is" : "v" + t.getAgainst(), "Difference");
        cells(table, "Victory points", number(r.tested().vp().value(), 2), number(r.other().vp().value(), 2), points(d));
        cells(table, "Games won", percent(r.tested().wins().value()), percent(r.other().wins().value()),
                signed(100 * d.wins().value(), 0) + " ± " + number(100 * d.wins().margin(), 0) + " points");
        add(table);
        StringBuilder more = new StringBuilder(d.same() + " of " + r.games() + " games went the same way for both.");
        int needed = d.needed(0.2);
        if (d.verdict() == TrialReport.Verdict.TOO_SMALL) {
            more.append(needed > r.games() ? " A difference of 0.2 victory points needs about " + rounded(needed) + " games to show."
                    : " A difference of 0.2 victory points would most likely have shown.");
        }
        line(more.toString()).addClassName("analysis-less");
    }

    private static String tested(StoredTrial t) {
        return t.getProposal() != null ? "The changed deck" : "Version " + t.getVersion();
    }

    /** What the difference allows to say of the first of the two. */
    static String verdict(TrialReport.Difference d, String tested) {
        return switch (d.verdict()) {
            case SAME -> "No difference: every game went the same way.";
            case BETTER -> tested + " does better: chance alone rarely makes so large a difference.";
            case WORSE -> tested + " does worse: chance alone rarely makes so large a difference.";
            case TOO_SMALL -> "Too small to tell: chance alone makes differences of this size.";
            case TOO_FEW -> "Too few games that went differently to tell.";
        };
    }

    /** "+0.12 ± 0.20". */
    static String points(TrialReport.Difference d) {
        return signed(d.vp().value(), 2) + " ± " + number(d.vp().margin(), 2);
    }

    /** To two figures: it is an estimate. */
    private static int rounded(int n) {
        int unit = (int) Math.pow(10, Math.max(0, (int) Math.log10(n) - 1));
        return (n + unit - 1) / unit * unit;
    }

    private void endings(TrialReport.Endings e, int games) {
        List<String> out = new ArrayList<>();
        ending(out, "ousted", e.ousted(), games);
        ending(out, "in at the time limit", e.time(), games);
        ending(out, "the last one in", e.last(), games);
        ending(out, "withdrew", e.withdrawn(), games);
        ending(out, "the game got stuck", e.stuck(), games);
        line("How its games ended: " + String.join(", ", out) + ".");
    }

    private static void ending(List<String> out, String what, int n, int games) {
        if (n > 0) {
            out.add(what + " " + AnalysisPanel.percent((double) n / games));
        }
    }

    // ---- by round ---------------------------------------------------------------------------------------------------

    /** Its pool at the end of each round, the mean and the middle half of the games, and the others'. */
    private void pool(List<Round> rounds, int games) {
        List<Round> in = rounds.stream().filter(r -> r.in() > 0).toList();
        if (in.isEmpty()) {
            return;
        }
        title("Pool", "At the end of each round, in the games the deck was still playing then. A round is five turns");
        int top = (int) Math.ceil(in.stream().mapToDouble(r -> Math.max(r.high(), r.others())).max().orElse(30) / 10) * 10;
        int height = 110;
        StringBuilder s = open(height + 22);
        for (int y = 0; y <= top; y += top > 40 ? 20 : 10) {
            grid(s, y(y, top, height), String.valueOf(y), y == 0);
        }
        StringBuilder band = new StringBuilder();
        in.forEach(r -> band.append(point(r.round(), y(r.high(), top, height))));
        in.reversed().forEach(r -> band.append(point(r.round(), y(r.low(), top, height))));
        s.append("<polygon class='trial-band' points='").append(band).append("'/>");
        path(s, "trial-others", in.stream().map(r -> point(r.round(), y(r.others(), top, height))).toList());
        path(s, "trial-own", in.stream().map(r -> point(r.round(), y(r.pool(), top, height))).toList());
        for (Round r : in) {
            hover(s, r.round(), height, "Round " + r.round() + ": " + number(r.pool(), 1) + " pool, in half of the games " + number(r.low(), 0) + " to " + number(r.high(), 0)
                    + "; the others " + number(r.others(), 1) + ". Still in: " + r.in() + " of " + games + " games");
        }
        add(legend("trial-own", "this deck, with the middle half of its games", "trial-others", "the others still in"), close(s, height));
    }

    /** The ousts it made above the line, the games it was ousted in below. */
    private void ousts(List<Round> rounds, int games) {
        title("Ousts", "In each round: how often it ousted someone, and how often it was ousted, for every 100 games");
        double up = Math.max(0.01, rounds.stream().mapToInt(Round::made).max().orElse(0) / (double) games);
        double down = Math.max(0.01, rounds.stream().mapToInt(Round::ousted).max().orElse(0) / (double) games);
        int height = 96;
        double scale = (height - 24) / (up + down);
        double zero = 12 + up * scale;
        StringBuilder s = open(height + 22);
        for (Round r : rounds) {
            double made = (double) r.made() / games;
            double lost = (double) r.ousted() / games;
            double x = x(r.round()) - 8;
            bar(s, "trial-made", x, zero - made * scale - 1, made * scale, made == up ? zero - made * scale - 4 : -1, made);
            bar(s, "trial-lost", x, zero + 1, lost * scale, lost == down ? zero + lost * scale + 11 : -1, lost);
        }
        grid(s, zero, "", true);
        for (Round r : rounds) {
            hover(s, r.round(), height, "Round " + r.round() + ": it ousted " + r.made() + (r.made() == 1 ? " Methuselah" : " Methuselahs") + " and was ousted in " + r.ousted()
                    + " of " + games + " games");
        }
        add(legend("trial-made", "it ousted someone (above)", "trial-lost", "it was ousted (below)"), close(s, height));
    }

    private static StringBuilder open(int height) {
        int width = LEFT + 12 * COLUMN;
        return new StringBuilder("<svg class='trial-chart' role='img' aria-label='By round; the numbers are in the tooltips' viewBox='0 0 " + width + " " + height + "'>");
    }

    private static Div close(StringBuilder s, int height) {
        for (int r = 1; r <= 12; r++) {
            s.append("<text class='trial-axis' text-anchor='middle' x='").append(x(r)).append("' y='").append(height + 14).append("'>").append(r).append("</text>");
        }
        Div d = new Div();
        d.getElement().setProperty("innerHTML", s.append("</svg>").toString()); // the browser keeps the case of the names, which Html does not
        return d;
    }

    private static double x(int round) {
        return LEFT + (round - 0.5) * COLUMN;
    }

    private static double y(double pool, int top, int height) {
        return height - pool / top * (height - 6);
    }

    private static String point(int round, double y) {
        return number(x(round), 1) + "," + number(y, 1) + " ";
    }

    private static void path(StringBuilder s, String style, List<String> points) {
        s.append("<polyline class='").append(style).append("' points='").append(String.join("", points)).append("'/>");
        if (points.size() == 1) {
            String[] at = points.getFirst().strip().split(",");
            s.append("<circle class='").append(style).append("' r='2' cx='").append(at[0]).append("' cy='").append(at[1]).append("'/>");
        }
    }

    private static void grid(StringBuilder s, double y, String label, boolean base) {
        s.append("<line class='").append(base ? "trial-base" : "trial-grid").append("' x1='").append(LEFT).append("' x2='").append(LEFT + 12 * COLUMN)
                .append("' y1='").append(number(y, 1)).append("' y2='").append(number(y, 1)).append("'/>");
        s.append("<text class='trial-axis' text-anchor='end' x='").append(LEFT - 5).append("' y='").append(number(y + 3, 1)).append("'>").append(label).append("</text>");
    }

    /** @param label where the number stands, -1 for none */
    private static void bar(StringBuilder s, String style, double x, double y, double height, double label, double value) {
        if (height > 0) {
            s.append("<rect class='").append(style).append("' rx='2' width='16' x='").append(x).append("' y='").append(number(y, 1)).append("' height='").append(number(height, 1)).append("'/>");
            if (label > 0) {
                s.append("<text class='trial-axis' text-anchor='middle' x='").append(x + 8).append("' y='").append(number(label, 1)).append("'>")
                        .append(number(100 * value, 0)).append("</text>");
            }
        }
    }

    private static void hover(StringBuilder s, int round, int height, String text) {
        s.append("<rect class='trial-hover' x='").append(x(round) - COLUMN / 2.0).append("' y='0' width='").append(COLUMN).append("' height='").append(height)
                .append("'><title>").append(text).append("</title></rect>");
    }

    private static Div legend(String... of) {
        Div d = new Div();
        d.addClassNames("trial-legend", "analysis-less");
        for (int i = 0; i < of.length; i += 2) {
            Span mark = new Span();
            mark.addClassNames("trial-key", of[i]);
            d.add(new Span(mark, new Span(of[i + 1])));
        }
        return d;
    }

    // ---- the cards --------------------------------------------------------------------------------------------------

    private void crypt(TrialReport.Result a, int games) {
        title("The crypt", "In how many of the games a crypt card came into play, and in which round on average");
        line(a.firstMinion() == 0 ? "No minion came into play." : "The first minion came into play in round " + number(a.firstMinion(), 1) + " on average.");
        Div t = table("trial-crypt", "Card", "Copies", "In play", "Round");
        a.crypt().forEach(c -> {
            t.add(card(c.card()), new Span(String.valueOf(c.copies())), new Span(AnalysisPanel.percent((double) c.played() / games)),
                    new Span(c.played() == 0 ? "" : number(c.round(), 1)));
        });
        add(t);
    }

    private void library(TrialReport.Result a) {
        title("Cards stuck in hand", "Of the copies that were drawn: how many were played, and how many rounds one lay in the hand. The rest were discarded or still held at the end");
        line("It drew " + number(a.drawn(), 1) + " library cards a game and played " + number(a.played(), 1) + " of them.");
        // a card seen a few times says little
        int least = Math.max(5, a.library().stream().mapToInt(TrialReport.LibraryUse::drawn).max().orElse(0) / 20);
        List<TrialReport.LibraryUse> often = a.library().stream().filter(c -> c.drawn() >= least).toList();
        add(library(often.subList(0, Math.min(SHOWN, often.size()))));
        List<TrialReport.LibraryUse> rest = new ArrayList<>(often.subList(Math.min(SHOWN, often.size()), often.size()));
        a.library().stream().filter(c -> c.drawn() < least).forEach(rest::add);
        if (!rest.isEmpty()) {
            NativeDetails d = new NativeDetails("The other " + rest.size() + " cards", library(rest));
            d.setOpen(unfolded.contains("library"));
            d.addToggleListener(e -> {
                if (e.isOpened()) {
                    unfolded.add("library");
                } else {
                    unfolded.remove("library");
                }
            });
            add(d);
        }
    }

    private Div library(List<TrialReport.LibraryUse> of) {
        Div t = table("trial-library", "Card", "Drawn", "Played", "Rounds held");
        of.forEach(c -> {
            Span played = new Span(c.drawn() == 0 ? "" : AnalysisPanel.percent((double) c.played() / c.drawn()));
            played.getElement().setAttribute("title", c.played() + " played, " + c.discarded() + " discarded or lost, " + c.kept() + " still held at the end");
            t.add(card(c.card()), new Span(String.valueOf(c.drawn())), played, new Span(c.drawn() == 0 ? "" : number(c.held(), 1)));
        });
        return t;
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

    // ---- the parts --------------------------------------------------------------------------------------------------

    private void title(String text, String about) {
        H4 h = new H4(text);
        if (about != null) {
            h.getElement().setAttribute("title", about);
        }
        add(h);
    }

    private Div line(String text) {
        Div d = new Div(text);
        d.addClassName("analysis-line");
        add(d);
        return d;
    }

    private static Div table(String style, String... heads) {
        Div t = new Div();
        t.addClassNames("trial-table", style);
        for (String h : heads) {
            Span s = new Span(h);
            s.addClassName("analysis-head");
            t.add(s);
        }
        return t;
    }

    private static void cells(Div table, String... of) {
        for (String s : of) {
            table.add(new Span(s));
        }
    }

    static String number(double x, int places) {
        return String.format(Locale.ROOT, "%." + places + "f", x);
    }

    private static String signed(double x, int places) {
        String s = number(Math.abs(x), places);
        return Double.parseDouble(s) == 0 ? s : (x > 0 ? "+" : "\u2212") + s;
    }

    private static String percent(double p) {
        return number(100 * p, 0) + "%";
    }
}
