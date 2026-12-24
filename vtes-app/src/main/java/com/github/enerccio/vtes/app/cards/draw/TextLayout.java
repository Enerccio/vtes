package com.github.enerccio.vtes.app.cards.draw;

import com.github.enerccio.vtes.app.cards.draw.CardText.Piece;
import com.github.enerccio.vtes.app.cards.draw.CardText.Style;
import com.github.enerccio.vtes.app.cards.draw.CardText.Word;

import java.util.ArrayList;
import java.util.List;

/** Breaks a card's text into lines and finds the largest size at which it fits its box. Knows nothing of fonts but what {@link Measure} says. */
final class TextLayout {

    /** Between two paragraphs, beside the step. */
    static final double GAP = 0.2;
    /** The flavour text is this much smaller than the text, within its own limits, and stands this far below it. */
    static final double FLAVOR = 0.86;
    static final double FLAVOR_GAP = 0.55;
    static final double LEAST_FLAVOR = 16;
    static final double MOST_FLAVOR = 27;
    private static final double SIZES = 0.5;

    /** The font, at a size of one. */
    interface Measure {
        double width(Piece piece);

        double space(Style style);

        /** The height of a capital letter. */
        double capital();

        /** How far letters go below the line. */
        double descent();
    }

    /**
     * Where the text goes; lines that reach below {@code notchTop} are {@code notchWidth} wide at most (the drop of a vampire's capacity
     * stands there).
     */
    record Box(double width, double height, double notchWidth, double notchTop) {
        Box(double width, double height) {
            this(width, height, width, height);
        }
    }

    record Placed(Piece piece, double x) {
    }

    /**
     * @param baseline where the line stands, from the top of the box
     * @param size     its letters
     */
    record Line(List<Placed> pieces, double width, double baseline, double size, boolean flavor) {
    }

    /** @param fits false when even the smallest size is too large: the lines then run out of the box */
    record Fitted(double size, List<Line> lines, boolean fits) {
    }

    private record Words(List<List<Measured>> paragraphs) {
    }

    /** A word with its width and that of the space behind it. */
    private record Measured(Word word, double width, double space) {
    }

    private final Measure measure;
    private final double step;
    private final boolean balanced;

    /**
     * @param step     from one line to the next, of the size
     * @param balanced whether the lines of a paragraph are made about equally long, as centered ones should be
     */
    TextLayout(Measure measure, double step, boolean balanced) {
        this.measure = measure;
        this.step = step;
        this.balanced = balanced;
    }

    /** @param flavor may be null */
    Fitted fit(CardText text, CardText flavor, Box box, double most, double least) {
        Words words = words(text);
        Words below = flavor == null ? new Words(List.of()) : words(flavor);
        for (double size = most; ; size -= SIZES) {
            boolean last = size - SIZES < least - 1e-9;
            Fitted f = at(words, below, box, size, last);
            if (f != null) {
                return f;
            }
        }
    }

    private Words words(CardText text) {
        return new Words(text.paragraphs().stream().map(p -> p.words().stream().map(this::measured).toList()).toList());
    }

    private Measured measured(Word w) {
        return new Measured(w, w.pieces().stream().mapToDouble(measure::width).sum(), measure.space(w.pieces().getLast().style()));
    }

    /** The lines at a size, null when they don't fit, unless they are wanted all the same. */
    private Fitted at(Words text, Words flavor, Box box, double size, boolean anyway) {
        double flavorSize = Math.clamp(size * FLAVOR, LEAST_FLAVOR, MOST_FLAVOR);
        // how far the text is pushed down to stand in the middle depends on its lines, and their widths on where they stand
        double top = 0;
        Fitted out = null;
        for (int round = 0; round < 4; round++) {
            List<Line> lines = new ArrayList<>();
            double[] y = {top + measure.capital() * size - step * size};
            boolean ok = lines(text, box, size, y, lines, false);
            double last = size;
            if (!flavor.paragraphs().isEmpty()) {
                if (!lines.isEmpty()) {
                    y[0] += FLAVOR_GAP * size - (size - flavorSize) * step;
                }
                ok &= lines(flavor, box, flavorSize, y, lines, true);
                last = flavorSize;
            }
            double bottom = y[0] + measure.descent() * last;
            if (bottom - top > box.height() || !ok) {
                if (!anyway) {
                    return round == 0 ? null : out != null && out.fits() ? out : null;
                }
                return new Fitted(size, lines, false);
            }
            out = new Fitted(size, lines, bottom <= box.height() + 1e-6);
            double middle = (box.height() - (bottom - top)) / 2;
            if (Math.abs(middle - top) < 0.5) {
                return out;
            }
            top = middle;
        }
        return out != null && out.fits() || anyway ? out : null;
    }

    /** False when a single word is wider than the box and had to be cut. */
    private boolean lines(Words text, Box box, double size, double[] y, List<Line> out, boolean flavor) {
        boolean ok = true;
        boolean first = true;
        for (List<Measured> paragraph : text.paragraphs()) {
            if (!first) {
                y[0] += GAP * size;
            }
            first = false;
            double most = balanced || flavor ? balanced(paragraph, box.width() / size) * size : box.width();
            int i = 0;
            while (i < paragraph.size()) {
                y[0] += step * size;
                double width = y[0] + measure.descent() * size > box.notchTop() ? box.notchWidth() : box.width();
                int end = end(paragraph, i, Math.min(width, most) / size);
                List<Placed> line = new ArrayList<>();
                double x = 0;
                double wide = 0;
                for (; i < end; i++) {
                    Measured m = paragraph.get(i);
                    ok &= m.width() * size <= width;
                    for (Piece p : m.word().pieces()) {
                        line.add(new Placed(p, x));
                        x += measure.width(p) * size;
                    }
                    wide = x;
                    x += m.space() * size;
                }
                out.add(new Line(List.copyOf(line), wide, y[0], size, flavor));
            }
        }
        return ok;
    }

    /** The word after the last one of the line that begins with a word; everything at a size of one. */
    private static int end(List<Measured> words, int from, double width) {
        double x = 0;
        int i = from;
        while (i < words.size() && (i == from || x + words.get(i).width() <= width)) {
            x += words.get(i).width() + words.get(i).space();
            i++;
        }
        return i;
    }

    private static int count(List<Measured> words, double width) {
        int n = 0;
        for (int i = 0; i < words.size(); i = end(words, i, width)) {
            n++;
        }
        return n;
    }

    /** The least width that takes no more lines than this one. */
    private static double balanced(List<Measured> words, double width) {
        int lines = count(words, width);
        double low = width * 0.5;
        double high = width;
        if (lines == 1) {
            return width;
        }
        while (high - low > width * 0.005) {
            double middle = (low + high) / 2;
            if (count(words, middle) > lines) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return high;
    }
}
