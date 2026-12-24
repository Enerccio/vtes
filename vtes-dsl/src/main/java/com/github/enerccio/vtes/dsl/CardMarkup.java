package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What stands in square brackets in a card's text. Icons ({@code [aus]}, {@code [ACTION MODIFIER]}, {@code [2 CONVICTION]}, {@code [D]}) belong to
 * the text. The marks {@code [B]…[b]} (bold), {@code [I]…[i]} (italic) and {@code [N]…[n]} (normal: without the styles that are drawn by themselves)
 * only say how it is drawn: {@link #plain} is the text without them, which is all that the rules, the search and the models see.
 */
public final class CardMarkup {

    /** Bold, italic, and what takes neither by itself. */
    public enum Mark {
        BOLD('B', "bold"), ITALIC('I', "italic"), NORMAL('N', "normal");

        private final String open;
        private final String close;
        private final String word;

        Mark(char letter, String word) {
            this.open = "[" + letter + "]";
            this.close = "[" + Character.toLowerCase(letter) + "]";
            this.word = word;
        }

        public String open() {
            return open;
        }

        public String close() {
            return close;
        }
    }

    /** Something wrong with the brackets of a text, and where in it. */
    public record Problem(int at, String message) {
    }

    /**
     * A text read with its marks. The numbers count the characters of the text as it is written.
     *
     * @param marks    the marks themselves, which are not drawn
     * @param styles   what each {@link Mark} covers, in their order
     * @param problems marks that are not closed, or closed crosswise
     */
    public record Marked(BitSet marks, List<BitSet> styles, List<Problem> problems) {

        public boolean covers(Mark mark, int at) {
            return styles.get(mark.ordinal()).get(at);
        }
    }

    private static final Pattern MARK = Pattern.compile("\\[([BbIiNn])]");
    private static final Pattern MARKS_ALONE = Pattern.compile("(?m)^(?:\\[[BbIiNn]][ \\t]*)+\\n");
    private static final Pattern BRACKETS = Pattern.compile("\\[([^\\[\\]\\n]{0,40})]");
    private static final Pattern CONVICTION = Pattern.compile("[1-9] CONVICTION");
    /** Icons that are no Discipline and no card type. */
    private static final List<String> OTHERS = List.of("MERGED", "REFLEX", "D");

    private CardMarkup() {
    }

    /** The text without the marks of its styles, and with {@code (D)} for {@code [D]}: what the card says. */
    public static String plain(String written) {
        return written.indexOf('[') < 0 ? written : MARK.matcher(MARKS_ALONE.matcher(written).replaceAll("")).replaceAll("").replace("[D]", "(D)");
    }

    /**
     * Where the marks are and what they cover. The three are apart from each other, so crossed marks still say what they say. One that is not
     * closed holds to the end of its line, one that closes nothing is only left out.
     */
    public static Marked read(String written) {
        BitSet marks = new BitSet();
        List<BitSet> styles = Stream.of(Mark.values()).map(m -> new BitSet()).toList();
        List<Problem> problems = new ArrayList<>();
        record Open(Mark mark, int at, int from) {
        }
        List<Open> open = new ArrayList<>();
        Matcher m = MARK.matcher(written);
        while (m.find()) {
            marks.set(m.start(), m.end());
            Mark mark = Arrays.stream(Mark.values()).filter(x -> x.open.equalsIgnoreCase(m.group())).findFirst().orElseThrow();
            Open last = open.stream().filter(o -> o.mark() == mark).findFirst().orElse(null);
            if (m.group().equals(mark.open)) {
                if (last != null) {
                    problems.add(new Problem(m.start(), mark.open + ": the text is " + mark.word + " here already, " + mark.close + " ends it"));
                } else {
                    open.add(new Open(mark, m.start(), m.end()));
                }
            } else if (last == null) {
                problems.add(new Problem(m.start(), mark.close + " ends nothing: " + mark.word + " text begins with " + mark.open));
            } else {
                styles.get(mark.ordinal()).set(last.from(), m.start());
                if (open.getLast() != last) {
                    problems.add(new Problem(m.start(), mark.close + " comes before " + open.getLast().mark().close + ": what begins inside " + mark.open + mark.close + " ends inside it"));
                }
                open.remove(last);
            }
        }
        for (Open o : open) {
            int end = written.indexOf('\n', o.from());
            styles.get(o.mark().ordinal()).set(o.from(), end < 0 ? written.length() : end);
            problems.add(new Problem(o.at(), o.mark().open + " is not closed: " + o.mark().close + " ends it, now it goes to the end of the line"));
        }
        problems.sort(Comparator.comparingInt(Problem::at));
        return new Marked(marks, styles, List.copyOf(problems));
    }

    /** What is wrong with the brackets of a text: marks that don't close, and markers that are no icon. */
    public static List<Problem> problems(String written) {
        List<Problem> out = new ArrayList<>(read(written).problems());
        Matcher m = BRACKETS.matcher(written);
        while (m.find()) {
            if (!known(m.group(1))) {
                List<String> near = near(m.group(1));
                out.add(new Problem(m.start(), m.group() + " is no icon, and stands on the card as it is" + (near.isEmpty() ? "" : ": did you mean " + Near.or(near) + "?")));
            }
        }
        out.sort(Comparator.comparingInt(Problem::at));
        return List.copyOf(out);
    }

    /** Whether what stands between square brackets is an icon or a mark. */
    static boolean known(String marker) {
        return MARK.matcher("[" + marker + "]").matches() || DisciplineLevel.parse(marker).isPresent() || OTHERS.contains(marker) || CONVICTION.matcher(marker).matches()
                || type(marker).isPresent();
    }

    /** The card type of an icon. */
    public static Optional<CardType> type(String marker) {
        return marker.equals(marker.toUpperCase(Locale.ROOT)) ? CardType.find(marker).filter(t -> !t.crypt()) : Optional.empty();
    }

    private static List<String> near(String marker) {
        String s = marker.strip();
        Optional<Discipline> named = Discipline.find(s);
        if (named.isPresent()) { // "[Potence]", "[Pot]"
            return List.of(new DisciplineLevel(named.get(), false).toString(), new DisciplineLevel(named.get(), true).toString());
        }
        boolean upper = !s.isEmpty() && s.equals(s.toUpperCase(Locale.ROOT));
        List<String> names = new ArrayList<>(OTHERS);
        for (CardType t : CardType.values()) {
            if (!t.crypt()) {
                names.add(t.toString());
            }
        }
        for (Discipline d : Discipline.values()) {
            names.add(upper ? d.abbreviation().toUpperCase(Locale.ROOT) : d.abbreviation());
            names.addAll(d.names());
        }
        return Near.of(s, names).stream().map(n -> known(n) || Discipline.find(n).isEmpty() ? n : new DisciplineLevel(Discipline.find(n).get(), false).toString())
                .map(n -> n.startsWith("[") ? n : "[" + n + "]").distinct().toList();
    }
}
