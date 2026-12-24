package com.github.enerccio.vtes.app.ui.cards;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.util.ArrayList;
import java.util.List;

/** What one script has that another hasn't, line by line, with a few lines around each change. */
class ScriptDiff extends Div {

    enum Kind { SAME, IN, OUT, GAP }

    /** @param text the line; of a gap, how many lines are left out */
    record Line(Kind kind, String text) {
    }

    private static final int AROUND = 3;
    /** Above this many pairs of lines the changed part is shown as replaced whole. */
    private static final int MOST = 4_000_000;

    ScriptDiff(String from, String to) {
        addClassName("script-diff");
        for (Line l : shown(lines(from, to))) {
            Div d = new Div(new Span(switch (l.kind()) {
                case IN -> "+";
                case OUT -> "\u2212";
                default -> " ";
            }), new Span(l.kind() == Kind.GAP ? "\u22ef " + l.text() + " lines as before" : l.text()));
            d.addClassName("diff-" + l.kind().name().toLowerCase(java.util.Locale.ROOT));
            add(d);
        }
    }

    /** Every line of both. */
    static List<Line> lines(String from, String to) {
        List<String> a = from.stripTrailing().lines().toList();
        List<String> b = to.stripTrailing().lines().toList();
        int start = 0;
        while (start < a.size() && start < b.size() && a.get(start).equals(b.get(start))) {
            start++;
        }
        int end = 0;
        while (end < a.size() - start && end < b.size() - start && a.get(a.size() - 1 - end).equals(b.get(b.size() - 1 - end))) {
            end++;
        }
        List<Line> out = new ArrayList<>();
        a.subList(0, start).forEach(l -> out.add(new Line(Kind.SAME, l)));
        middle(a.subList(start, a.size() - end), b.subList(start, b.size() - end), out);
        a.subList(a.size() - end, a.size()).forEach(l -> out.add(new Line(Kind.SAME, l)));
        return out;
    }

    private static void middle(List<String> a, List<String> b, List<Line> out) {
        int n = a.size();
        int m = b.size();
        if ((long) n * m > MOST) {
            a.forEach(l -> out.add(new Line(Kind.OUT, l)));
            b.forEach(l -> out.add(new Line(Kind.IN, l)));
            return;
        }
        int[][] common = new int[n + 1][m + 1]; // the lines both have from here on, in order
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                common[i][j] = a.get(i).equals(b.get(j)) ? common[i + 1][j + 1] + 1 : Math.max(common[i + 1][j], common[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        while (i < n || j < m) {
            if (i < n && j < m && a.get(i).equals(b.get(j))) {
                out.add(new Line(Kind.SAME, a.get(i++)));
                j++;
            } else if (i < n && (j == m || common[i + 1][j] >= common[i][j + 1])) {
                out.add(new Line(Kind.OUT, a.get(i++)));
            } else {
                out.add(new Line(Kind.IN, b.get(j++)));
            }
        }
    }

    /** Without the lines far from any change. */
    static List<Line> shown(List<Line> all) {
        boolean[] near = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).kind() != Kind.SAME) {
                for (int k = Math.max(0, i - AROUND); k <= Math.min(all.size() - 1, i + AROUND); k++) {
                    near[k] = true;
                }
            }
        }
        List<Line> out = new ArrayList<>();
        for (int i = 0; i < all.size(); ) {
            int k = i;
            while (k < all.size() && !near[k]) {
                k++;
            }
            if (k - i > 1) {
                out.add(new Line(Kind.GAP, String.valueOf(k - i)));
                i = k;
            } else {
                out.add(all.get(i++));
            }
        }
        return out;
    }
}
