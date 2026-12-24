package com.github.enerccio.vtes.app.cards.draw;

import com.github.enerccio.vtes.app.cards.Look;
import com.github.enerccio.vtes.app.cards.draw.CardText.Piece;
import com.github.enerccio.vtes.app.cards.draw.CardText.Style;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a card, 752 by 1050 pixels, from what its script says and its {@link Look}, in the frame of today's cards (docs/custom-cards.md,
 * Drawing). What {@link CardAssets} has no file for is drawn plainly: a coloured frame, a font of the JDK, a box with a word for an icon. Any
 * thread may draw.
 */
public class CardPainter {

    public static final int WIDTH = 752;
    public static final int HEIGHT = 1050;
    /** Changes when cards are drawn differently, so that pictures drawn before are drawn again. */
    static final int VERSION = 3;

    static final int ART_WIDTH = 572;
    static final int ART_HEIGHT = 495;
    static final int PORTRAIT_WIDTH = 542;
    static final int PORTRAIT_HEIGHT = 710;

    /** The size of the text where there is room for it, and the smallest. */
    static final double LIBRARY_TEXT = 38;
    static final double CRYPT_TEXT = 37;

    private static final String LEGAL = "NOT FOR LEGAL PLAY";
    /** The side of the square for a clan's symbol of the designer's. */
    private static final int CLAN = 90;

    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    private static final Color EDGE_OF_COLUMN = new Color(150, 150, 150);

    private final CardAssets assets;

    public CardPainter(CardAssets assets) {
        this.assets = assets;
    }

    /**
     * What is drawn.
     *
     * @param art   the picture on it, null for none
     * @param extra what is printed beside
     */
    public record Face(String name, Ir.Traits traits, Look look, BufferedImage art, Extra extra) {
        public Face(String name, Ir.Traits traits, Look look, BufferedImage art) {
            this(name, traits, look, art, Extra.NONE);
        }
    }

    /**
     * What is printed on a card that neither its script nor its look has. Each may be null.
     *
     * @param by     the designer's name, for the line that says the card is custom
     * @param number of the card in its set, as it is printed
     * @param symbol of its set
     * @param clan   in the place of the clan's symbol
     */
    public record Extra(String by, String number, BufferedImage symbol, BufferedImage clan) {
        public static final Extra NONE = new Extra(null, null, null, null);
    }

    /**
     * @param problems what is wrong with the picture, for its designer: a text that doesn't fit
     */
    public record Drawn(BufferedImage image, List<String> problems) {
    }

    /** The width of the window for the art by its height. */
    public static double ratio(boolean crypt) {
        return crypt ? (double) PORTRAIT_WIDTH / PORTRAIT_HEIGHT : (double) ART_WIDTH / ART_HEIGHT;
    }

    /** The part of a picture that fills the card's window: that of the look, else its middle, never distorted. */
    public static BufferedImage window(BufferedImage art, Look.Crop crop, boolean crypt) {
        int w = crypt ? PORTRAIT_WIDTH : ART_WIDTH;
        int h = crypt ? PORTRAIT_HEIGHT : ART_HEIGHT;
        double x = crop == null ? 0 : crop.x() * art.getWidth();
        double y = crop == null ? 0 : crop.y() * art.getHeight();
        double cw = crop == null ? art.getWidth() : crop.width() * art.getWidth();
        double ch = crop == null ? art.getHeight() : crop.height() * art.getHeight();
        double wide = (double) w / h;
        if (cw / ch > wide) {
            x += (cw - ch * wide) / 2;
            cw = ch * wide;
        } else {
            y += (ch - cw / wide) / 2;
            ch = cw / wide;
        }
        int iw = Math.clamp(Math.round(cw), 1, art.getWidth());
        int ih = Math.clamp(Math.round(ch), 1, art.getHeight());
        int ix = Math.clamp(Math.round(x), 0, art.getWidth() - iw);
        int iy = Math.clamp(Math.round(y), 0, art.getHeight() - ih);
        return Pictures.scaled(art.getSubimage(ix, iy, iw, ih), w, h);
    }

    /** What changes the picture of a card beside the card itself. */
    public String stamp() {
        return VERSION + "-" + assets.stamp();
    }

    /** @param face its art as {@link #window} makes it */
    public Drawn draw(Face face) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            return new Drawn(image, new Work(g, face).draw());
        } finally {
            g.dispose();
        }
    }

    // ---- fonts --------------------------------------------------------------------------------------------------

    private Font font(String file, int plainStyle, double size) {
        Font f = assets.font(file);
        return (f == null ? new Font(Font.SANS_SERIF, plainStyle, 1) : f).deriveFont((float) size)
                .deriveFont(Map.of(TextAttribute.KERNING, TextAttribute.KERNING_ON));
    }

    private Font font(Style style, double size) {
        return switch (style) {
            case PLAIN -> font(Frames.TEXT, Font.PLAIN, size);
            case BOLD -> font(Frames.TEXT_BOLD, Font.BOLD, size);
            case ITALIC -> font(Frames.TEXT_ITALIC, Font.ITALIC, size);
            case BOLD_ITALIC -> font(Frames.TEXT_BOLD_ITALIC, Font.BOLD | Font.ITALIC, size);
        };
    }

    /** The font, or one of the JDK in its place when it lacks a letter of the text. */
    private static Font able(Font font, String text, int plainStyle) {
        return font.canDisplayUpTo(text) < 0 ? font : new Font(Font.SANS_SERIF, plainStyle, 1).deriveFont(font.getSize2D());
    }

    /** The font of a name: all of it in the bold of the text when the name's own font lacks one of its letters. */
    private Font nameFont(String name, double size) {
        Font own = font(Frames.NAME, Font.BOLD, size);
        return own.canDisplayUpTo(name) < 0 ? own : able(font(Style.BOLD, size), name, Font.BOLD);
    }

    private static double width(String s, Font f) {
        return s.isEmpty() ? 0 : f.layoutGlyphVector(FRC, s.toCharArray(), 0, s.length(), Font.LAYOUT_LEFT_TO_RIGHT).getLogicalBounds().getWidth();
    }

    /** How high the font's capital letters are; what stands in a line is placed by their middle, whatever font it is. */
    private static double capital(Font f) {
        return -outline("H", 0, 0, f).getBounds2D().getMinY();
    }

    /** Letters as outlines, which look the same on every system. */
    private static Shape outline(String s, double x, double baseline, Font f) {
        return f.layoutGlyphVector(FRC, s.toCharArray(), 0, s.length(), Font.LAYOUT_LEFT_TO_RIGHT).getOutline((float) x, (float) baseline);
    }

    private static final int[] PLAIN_OF = {Font.PLAIN, Font.BOLD, Font.ITALIC, Font.BOLD | Font.ITALIC};

    /** How wide the text's pieces are, at a size of one. */
    private final class Measured implements TextLayout.Measure {
        private static final double AT = 100;
        private final Map<Style, Font> fonts = new HashMap<>();
        private final Map<String, Double> widths = new HashMap<>();

        private Font of(Style s) {
            return fonts.computeIfAbsent(s, k -> font(k, AT));
        }

        @Override
        public double width(Piece p) {
            if (p.icon() != null) {
                return iconWidth(p.icon());
            }
            return widths.computeIfAbsent(p.style().ordinal() + p.text(),
                    k -> CardPainter.width(p.text(), able(of(p.style()), p.text(), PLAIN_OF[p.style().ordinal()])) / AT);
        }

        @Override
        public double space(Style style) {
            return widths.computeIfAbsent(style.ordinal() + " ", k -> CardPainter.width(" ", of(style)) / AT);
        }

        @Override
        public double capital() {
            return -outline("H", 0, 0, of(Style.PLAIN)).getBounds2D().getMinY() / AT;
        }

        @Override
        public double descent() {
            return outline("p", 0, 0, of(Style.PLAIN)).getBounds2D().getMaxY() / AT;
        }
    }

    // ---- icons in the text --------------------------------------------------------------------------------------

    /** The height of an icon in the text, of the text's size. */
    private static double iconHeight(CardText.Icon icon) {
        return switch (icon) {
            case CardText.DisciplineIcon d when d.level().superior() -> 0.98;
            case CardText.DisciplineIcon d when d.level().discipline() == Discipline.FLIGHT -> 0.7;
            default -> 0.84;
        };
    }

    private static double iconWidth(CardText.Icon icon) {
        return switch (icon) {
            case CardText.DisciplineIcon d when d.level().discipline() == Discipline.FLIGHT -> 0.7 * 300 / 195;
            case CardText.DisciplineIcon d when Frames.discipline(d.level()) == null -> 0.84 * BOX;
            case CardText.Sign s when s.file().equals(Frames.MERGED) -> 0.84 * 212 / 284;
            case CardText.Conviction c -> 0.84 + (c.count() - 1) * 0.55;
            default -> iconHeight(icon);
        };
    }

    /** A box for the abbreviation of a discipline without a picture is wider than high. */
    private static final double BOX = 1.45;

    /** Between the box of the text and its letters, at the sides, and above and below. */
    private static final double PAD = 9;
    private static final double LIBRARY_PAD = 9;
    private static final double CRYPT_PAD = 5;
    /** From one line to the next, of the size. */
    private static final double LIBRARY_STEP = 1.0;
    private static final double CRYPT_STEP = 1.05;

    private static TextLayout.Box textBox(Ir.Traits t) {
        double width = (t.crypt() ? 548 : 532) - 2 * PAD;
        double pad = t.crypt() ? CRYPT_PAD : LIBRARY_PAD;
        double height = (t.crypt() ? 150 : 325) - 2 * pad;
        if (!t.crypt() && t.playsAsCapacity() == null) {
            return new TextLayout.Box(width, height);
        }
        // beside the drop of the capacity
        return new TextLayout.Box(width, height, 636 - (t.crypt() ? 155 : 163) - PAD, 924 - (980 - pad - height));
    }

    private static boolean centered(Ir.Traits t, Look look) {
        return look.align() == null ? !t.crypt() : look.align() == Look.Align.CENTER;
    }

    /** The text in its lines, as large as it can be. */
    TextLayout.Fitted fitted(Ir.Traits t, Look look) {
        double most = look.textSize() != null ? look.textSize() : t.crypt() ? CRYPT_TEXT : LIBRARY_TEXT;
        double least = look.textSize() != null ? look.textSize() : Look.LEAST_TEXT;
        return new TextLayout(new Measured(), t.crypt() ? CRYPT_STEP : LIBRARY_STEP, centered(t, look)).fit(CardText.of(t.written(), t.crypt()), look.flavor() == null ? null : CardText.flavor(look.flavor()),
                textBox(t), most, least);
    }

    // ---- one card -----------------------------------------------------------------------------------------------

    private final class Work {
        private final Graphics2D g;
        private final Face face;
        private final Ir.Traits t;
        private final Look look;
        private final boolean crypt;
        private final List<String> problems = new ArrayList<>();

        Work(Graphics2D g, Face face) {
            this.g = g;
            this.face = face;
            this.t = face.traits();
            this.look = face.look() == null ? Look.DEFAULT : face.look();
            this.crypt = t.crypt();
        }

        List<String> draw() {
            g.setColor(border());
            g.fillRect(0, 0, WIDTH, HEIGHT);
            picture(Frames.BACKGROUND, 0, 0, WIDTH, HEIGHT);
            art();
            frame();
            if (crypt) {
                clan(clanOf());
            }
            name();
            setSymbol();
            if (crypt) {
                capacity(t.capacity() == null ? "" : Integer.toString(t.capacity()));
                if (!on(Look.Print::noGroup)) {
                    group();
                }
                int top = 260;
                if (t.advanced()) {
                    if (!picture(Frames.ADVANCED, 67, 255, 30, 50)) {
                        word("ADV", 82, 280, 22);
                    }
                    top = 312;
                }
                Frames.Path path = t.path() == null ? null : Frames.path(t.path());
                if (path != null) {
                    int y = Math.max(top, path.y());
                    if (!picture(path.icon(), path.x(), y, path.width(), path.height())) {
                        box(pathWord(t.path()), 40, y, 84, 40, false);
                    }
                    top = y + path.height() + 6;
                }
                cryptDisciplines(top);
            } else {
                int below = types();
                costs();
                requirements(below);
                if (t.playsAsCapacity() != null) {
                    if (!picture(Frames.CAPACITY, 645, 932, 64, 64)) {
                        drop();
                    }
                    capacity(Integer.toString(t.playsAsCapacity()));
                }
            }
            text();
            legal();
            footer();
            edge();
            return List.copyOf(problems);
        }

        /** Whether the look switches something on. */
        private boolean on(java.util.function.Function<Look.Print, Boolean> what) {
            return look.print() != null && Boolean.TRUE.equals(what.apply(look.print()));
        }

        /** A symbol in the middle of a square, null for none. */
        private void symbol(BufferedImage symbol, double x, double y, int side) {
            if (symbol != null) {
                BufferedImage i = Pictures.within(symbol, side);
                g.drawImage(i, (int) Math.round(x + (side - i.getWidth()) / 2.0), (int) Math.round(y + (side - i.getHeight()) / 2.0), null);
            }
        }

        private void setSymbol() {
            symbol(face.extra().symbol(), crypt ? 620 : 630, crypt ? 100 : 35, 75);
        }

        /** "NOT FOR LEGAL PLAY", over the box of the text. */
        private void legal() {
            if (on(Look.Print::legal)) {
                Font f = able(font(Frames.TEXT_BOLD, Font.BOLD, 20), LEGAL, Font.BOLD);
                letters(LEGAL, (crypt ? 703 : 695) - width(LEGAL, f) - 8, crypt ? 824 : 648, f, Color.WHITE, 1, Color.BLACK);
            }
        }

        private String clanOf() {
            return t.clans().isEmpty() ? "" : t.clans().getFirst();
        }

        /** Draws a file of the assets, false when it isn't there. */
        private boolean picture(String file, int x, int y, int w, int h) {
            BufferedImage i = assets.picture(file, w, h);
            if (i != null) {
                g.drawImage(i, x, y, null);
            }
            return i != null;
        }

        private void art() {
            int x = crypt ? 155 : 150;
            int y = crypt ? 110 : 100;
            int w = crypt ? PORTRAIT_WIDTH : ART_WIDTH;
            int h = crypt ? PORTRAIT_HEIGHT : ART_HEIGHT;
            if (face.art() != null) {
                g.drawImage(face.art(), x, y, w, h, null);
            } else {
                g.setPaint(new GradientPaint(x, y, new Color(74, 74, 80), x, y + h, new Color(26, 26, 30)));
                g.fillRect(x, y, w, h);
            }
        }

        private void frame() {
            boolean ownSymbol = crypt && face.extra().clan() != null;
            String name = look.frame() != null && Frames.fits(look.frame(), crypt) ? look.frame()
                    : ownSymbol && Frames.clan(clanOf()).inFrame() ? "" : Frames.name(t); // a frame without another clan's symbol in it
            if (picture(Frames.frame(name, crypt), 30, 30, 692, 990)) {
                BufferedImage column = crypt && Frames.clan(name).frame().equals(Frames.ANY_CLAN) && (ownSymbol || !clanOf().equals("Caitiff"))
                        ? assets.picture(Frames.EMPTY_COLUMN, 692, 990) : null;
                if (column != null) {
                    g.drawImage(column.getSubimage(0, 70, 100, 200), 30, 100, null);
                }
                return;
            }
            // the window with its rim, the column of the icons, and the box of the text
            Shape window = crypt ? new Ellipse2D.Double(157, 112, 536, 704) : new Rectangle2D.Double(152, 102, 566, 490);
            Area around = new Area(new Rectangle2D.Double(30, 30, 692, 990));
            around.subtract(new Area(window));
            Color color = plain(name);
            g.setPaint(new GradientPaint(30, 30, color, 722, 1020, color.darker().darker()));
            g.fill(around);
            g.setPaint(new GradientPaint(30, 30, new Color(30, 74, 54), 30, 1020, new Color(8, 14, 12)));
            g.fillRect(30, 30, 104, 990);
            g.setColor(EDGE_OF_COLUMN);
            g.fillRect(134, 30, 3, 990);
            g.setStroke(new BasicStroke(3));
            g.draw(window);
            g.setColor(new Color(236, 234, 230, 226));
            g.fill(crypt ? new Rectangle2D.Double(155, 830, 548, 150) : new Rectangle2D.Double(163, 655, 532, 325));
            if (crypt) {
                drop();
            }
        }

        private void drop() {
            g.setColor(new Color(176, 26, 30));
            g.fill(new Ellipse2D.Double(645, 932, 64, 64));
        }

        /** The colour of a plain frame: by its type, or one of its own for each clan. */
        private Color plain(String name) {
            return switch (name) {
                case "Action", "ActionCombat", "ActionReaction" -> new Color(44, 82, 104);
                case "Modifier", "ModifierCombat", "ModifierReaction", "ModifierAlly" -> new Color(104, 96, 44);
                case "Reaction", "ReactionRetainer" -> new Color(70, 88, 128);
                case "Combat", "CombatReaction", "CombatEquipment", "CombatRetainer" -> new Color(122, 34, 34);
                case "Political" -> new Color(122, 78, 40);
                case "Equipment" -> new Color(84, 84, 70);
                case "Ally" -> new Color(92, 80, 120);
                case "Retainer" -> new Color(150, 104, 44);
                case "Master" -> new Color(38, 112, 84);
                case "Event" -> new Color(160, 40, 32);
                default -> Color.getHSBColor(Math.floorMod(name.hashCode() * 31, 360) / 360f, 0.45f, 0.45f);
            };
        }

        /** Letters with a black outline, y the middle of their capitals. */
        private void outlined(String s, double x, double y, Font f) {
            letters(s, x, y + capital(f) / 2, f, Color.WHITE, 1, Color.BLACK);
        }

        private void letters(String s, double x, double baseline, Font f, Color fill, float stroke, Color outline) {
            Shape shape = outline(s, x, baseline, f);
            if (stroke > 0) {
                g.setColor(outline);
                g.setStroke(new BasicStroke(stroke * 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(shape);
            }
            g.setColor(fill);
            g.fill(shape);
        }

        private void name() {
            String name = face.name().endsWith(", The") ? "The " + face.name().substring(0, face.name().length() - 5) : face.name();
            double size = look.nameSize() == null ? Look.MOST_NAME : look.nameSize();
            double wide = width(name, nameFont(name, size));
            double room = !crypt && face.extra().symbol() != null ? 572 : 646; // the set's symbol stands behind the name
            if (wide > room) {
                size = Math.max(12, size * room / wide);
            }
            Font f = nameFont(name, size);
            outlined(name, 50, 84 - 0.16 * size, f);
        }

        // ---- the column of icons ----

        /** A word in white, as under the icons of the types; smaller when it is too long for the column. */
        private void word(String s, double center, double middle, double size) {
            Font f = able(font(Frames.TEXT_BOLD, Font.BOLD, size), s, Font.BOLD);
            double w = width(s, f);
            if (w > 86) {
                f = f.deriveFont((float) (size * 86 / w));
                w = 86;
            }
            letters(s, center - w / 2, middle + 0.35 * f.getSize2D(), f, Color.WHITE, 1, Color.BLACK);
        }

        /** What has no picture: a black box with a white edge and an abbreviation, on its tip for a superior discipline. */
        private void box(String s, double x, double y, double w, double h, boolean diamond) {
            double edge = Math.max(1.2, h * 0.07);
            Shape outer = diamond ? diamond(x, y, w, h) : new Rectangle2D.Double(x, y, w, h);
            Shape inner = diamond ? diamond(x + edge * 1.5, y + edge * 1.5, w - edge * 3, h - edge * 3)
                    : new Rectangle2D.Double(x + edge, y + edge, w - edge * 2, h - edge * 2);
            g.setColor(Color.WHITE);
            g.fill(outer);
            g.setColor(Color.BLACK);
            g.fill(inner);
            Font f = able(font(Frames.TEXT_BOLD, Font.BOLD, h * 0.6), s, Font.BOLD);
            double room = (w - edge * 3) * (diamond ? 0.66 : 0.92);
            double wide = width(s, f);
            if (wide > room) {
                f = f.deriveFont((float) (h * 0.6 * room / wide));
                wide = room;
            }
            letters(s, x + (w - wide) / 2, y + h / 2 + 0.35 * f.getSize2D(), f, Color.WHITE, 0, null);
        }

        private Shape diamond(double x, double y, double w, double h) {
            Path2D p = new Path2D.Double();
            p.moveTo(x + w / 2, y);
            p.lineTo(x + w, y + h / 2);
            p.lineTo(x + w / 2, y + h);
            p.lineTo(x, y + h / 2);
            p.closePath();
            return p;
        }

        /** The burst of light that stands for conviction. */
        private void burst(double cx, double cy, double radius) {
            Path2D p = new Path2D.Double();
            for (int i = 0; i < 24; i++) {
                double r = i % 2 == 0 ? radius : radius * 0.62;
                double a = Math.PI * i / 12;
                if (i == 0) {
                    p.moveTo(cx + r * Math.cos(a), cy + r * Math.sin(a));
                } else {
                    p.lineTo(cx + r * Math.cos(a), cy + r * Math.sin(a));
                }
            }
            p.closePath();
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke((float) Math.max(1, radius * 0.16), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(p);
            g.setColor(Color.WHITE);
            g.fill(p);
        }

        /** The clan of a crypt card, unless the frame shows it. */
        private void clan(String clan) {
            if (face.extra().clan() != null) {
                symbol(face.extra().clan(), 38, 144, CLAN);
                return;
            }
            Frames.Clan c = Frames.clan(clan);
            String frame = look.frame() != null && Frames.fits(look.frame(), true) ? look.frame() : clan;
            if (!clan.isEmpty() && !(c.inFrame() && frame.equals(clan) && assets.picture(c.frame(), 692, 990) != null)
                    && !picture(c.icon(), c.x(), 144, c.width(), c.height())) {
                clanWord(clan, 184);
            }
        }

        private void clanWord(String clan, double middle) {
            String[] words = clan.toUpperCase(java.util.Locale.ROOT).split(" ");
            for (int i = 0; i < words.length; i++) {
                word(words[i], 84, middle + (i - (words.length - 1) / 2.0) * 22, 19);
            }
        }

        private void type(CardType type, int x, int y) {
            int h = type == CardType.EVENT ? 96 : 64;
            int w = 64;
            if (picture(Frames.type(type), type == CardType.EVENT ? x - 3 : x, y, w, h)) {
                return;
            }
            if (type == CardType.CONVICTION) {
                burst(x + 32, y + 32, 34);
            } else {
                box(switch (type) {
                    case ACTION_MODIFIER -> "MOD";
                    case REACTION -> "RE";
                    case POLITICAL_ACTION -> "POL";
                    case EQUIPMENT -> "EQ";
                    case RETAINER -> "RET";
                    case EVENT -> "EV";
                    case POWER -> "POW";
                    case ALLY -> "ALLY";
                    case COMBAT -> "COM";
                    default -> "ACT";
                }, x, y, 64, 64, false);
            }
        }

        private void typeWord(String file, String word, int y) {
            boolean wide = word.equals("MODIFIER") || word.equals("REACTION") || word.equals("POLITICAL");
            if (!picture(file == null ? null : Frames.word(file), wide ? 43 : 48, y, wide ? 80 : 70, 20)) {
                word(word, 83, y + 10, 16);
            }
        }

        private void typeWord(CardType type, int y) {
            switch (type) {
                case ACTION -> typeWord("Action", "ACTION", y);
                case ACTION_MODIFIER -> typeWord("Modifier", "MODIFIER", y);
                case REACTION -> typeWord("Reaction", "REACTION", y);
                case COMBAT -> typeWord("Combat", "COMBAT", y);
                case POLITICAL_ACTION -> typeWord("Political", "POLITICAL", y);
                case EQUIPMENT -> typeWord("Equip", "EQUIP", y);
                case ALLY -> typeWord("Recruit", "RECRUIT", y);
                case RETAINER -> typeWord("Employ", "EMPLOY", y);
                case EVENT -> typeWord("Event", "EVENT", y);
                case MASTER -> typeWord("Master", "MASTER", y);
                case POWER, CONVICTION, VAMPIRE, IMBUED -> typeWord(null, type.csvName().toUpperCase(java.util.Locale.ROOT), y);
            }
        }

        /** The types' icons and words; returns where the column goes on. */
        private int types() {
            List<CardType> types = t.types();
            if (types.size() == 1) {
                CardType type = types.getFirst();
                switch (type) {
                    case MASTER -> typeWord(type, 205);
                    case EVENT -> {
                        type(type, 51, 138);
                        typeWord(type, 237);
                        return 262;
                    }
                    case ALLY, RETAINER, EQUIPMENT, POLITICAL_ACTION -> {
                        type(CardType.ACTION, 51, 138);
                        type(type, 51, 212);
                        typeWord(type, 279);
                        typeWord(CardType.ACTION, 299);
                        if (type == CardType.POLITICAL_ACTION && !picture(Frames.word("1Vote"), 48, 319, 70, 20)) {
                            word("1 VOTE", 83, 329, 16);
                        }
                        return type == CardType.POLITICAL_ACTION ? 344 : 324;
                    }
                    default -> {
                        type(type, 51, 138);
                        typeWord(type, 205);
                    }
                }
                return 230;
            }
            int y = 138;
            for (CardType type : types) {
                if (type != CardType.MASTER) {
                    type(type, 51, y);
                }
                typeWord(type, y + 67);
                y += 90;
            }
            return y;
        }

        private void costs() {
            if (t.bloodCost() != null) {
                if (!picture(Frames.BLOOD, 52, 858, 51, 96)) {
                    g.setColor(Color.WHITE);
                    g.fill(tear(49, 855, 57, 102));
                    g.setColor(new Color(166, 24, 30));
                    g.fill(tear(53, 862, 49, 92));
                }
                number(t.bloodCost(), 78, 923.5, 44, Color.WHITE, 0, null);
            }
            if (t.poolCost() != null) {
                int x = t.bloodCost() == null ? 0 : 2;
                int up = t.bloodCost() == null ? 0 : 150; // no official card costs both
                if (!picture(Frames.POOL, 36 + x, 818 - up, 84, 162)) {
                    g.setColor(Color.BLACK);
                    g.fill(diamond(36, 818 - up, 84, 162));
                    g.setColor(Color.WHITE);
                    g.fill(diamond(41, 828 - up, 74, 142));
                }
                number(t.poolCost(), 78, 928.5 - up, 36, Color.BLACK, 2, Color.WHITE);
            }
            if (t.convictionCost() != null) {
                burst(78, 912, 42);
                number(t.convictionCost(), 78, 912, 40, Color.BLACK, 0, null);
            }
        }

        private Shape tear(double x, double y, double w, double h) {
            Path2D p = new Path2D.Double();
            p.moveTo(x + w / 2, y);
            p.curveTo(x + w * 0.55, y + h * 0.3, x + w, y + h * 0.5, x + w, y + h * 0.72);
            p.curveTo(x + w, y + h * 1.09, x, y + h * 1.09, x, y + h * 0.72);
            p.curveTo(x, y + h * 0.5, x + w * 0.45, y + h * 0.3, x + w / 2, y);
            p.closePath();
            return p;
        }

        /** A number with its middle there. */
        private void number(String s, double x, double y, double size, Color fill, float stroke, Color outline) {
            Font f = able(font(Frames.NUMBER, Font.BOLD, size), s, Font.BOLD);
            Rectangle2D b = outline(s, 0, 0, f).getBounds2D();
            letters(s, x - b.getCenterX(), y - b.getCenterY(), f, fill, stroke, outline);
        }

        private void capacity(String capacity) {
            number(capacity, 677, 963.5, capacity.length() > 1 ? 40 : 44, Color.WHITE, 0, null);
        }

        private void group() {
            if (t.group() != null) {
                outlined(t.group(), 152, 812.5, font(Style.BOLD, 36));
            }
        }

        private String pathWord(String path) {
            return switch (path) {
                case "Death and the Soul" -> "Death";
                case "Power and the Inner Voice" -> "Power";
                default -> path;
            };
        }

        /**
         * Clans, path, disciplines and the burn option of a library card, from the top down. The first two stand higher than the disciplines
         * alone; when there are too many for the room above the costs, all are smaller.
         */
        private void requirements(int from) {
            Frames.Path path = t.path() == null ? null : Frames.path(t.path());
            List<Discipline> disciplines = t.disciplines().stream().flatMap(List::stream).map(DisciplineLevel::discipline).distinct()
                    .sorted(Comparator.comparing((Discipline d) -> d == Discipline.FLIGHT).thenComparing(d -> d)).toList();
            BufferedImage own = face.extra().clan();
            List<String> clans = own == null || t.clans().isEmpty() ? t.clans() : t.clans().subList(1, t.clans().size()); // the designer's stands for the first
            double above = (own == null ? 0 : CLAN + 8) + clans.stream().mapToInt(c -> Frames.clan(c).height() + 8).sum() + (path == null ? 0 : path.libraryHeight() + 8);
            int icons = disciplines.size() + (t.burnOption() ? 1 : 0);
            int bottom = t.poolCost() != null ? t.bloodCost() != null ? 665 : 814 : t.bloodCost() != null || t.convictionCost() != null ? 854 : 980;
            int top = Math.max(from, own != null || !t.clans().isEmpty() || path == null ? 366 : path.libraryY());
            double f = Math.min(1, (bottom - top) / Math.max(1, above + icons * 74));
            double y = top;
            if (own != null) {
                int side = (int) Math.round(CLAN * f);
                symbol(own, 83 - side / 2.0, y, side);
                y += (CLAN + 8) * f;
            }
            for (String clan : clans) {
                Frames.Clan c = Frames.clan(clan);
                if (!small(c.icon(), c.libraryX(), y, c.width(), c.height(), f)) {
                    clanWord(clan, y + 40 * f);
                }
                y += (c.height() + 8) * f;
            }
            if (path != null) {
                if (!small(path.icon(), path.libraryX(), y, path.libraryWidth(), path.libraryHeight(), f)) {
                    box(pathWord(t.path()), 41, y, 84, 40, false);
                }
                y += (path.libraryHeight() + 8) * f;
            }
            if (471 + icons * 74 * f <= bottom) {
                y = Math.max(471, y);
            }
            int size = (int) Math.round(64 * f);
            for (int i = 0; i < icons; i++) {
                int at = (int) Math.round(y + i * 74 * f);
                if (i < disciplines.size()) {
                    discipline(new DisciplineLevel(disciplines.get(i), false), 82 - size / 2, at, size);
                } else if (!picture(Frames.BURN_OPTION, 82 - size / 2, at, size, size)) {
                    box("BURN", 82 - size / 2.0, at, size, size, false);
                }
            }
        }

        /** A picture of the column, smaller by that factor and still in the column's middle. */
        private boolean small(String file, int x, double y, int w, int h, double f) {
            return picture(file, (int) Math.round(x + w * (1 - f) / 2), (int) Math.round(y), (int) Math.round(w * f), (int) Math.round(h * f));
        }

        private void discipline(DisciplineLevel level, int x, int y, int size) {
            boolean flight = level.discipline() == Discipline.FLIGHT;
            int h = flight ? size * 195 / 300 : size;
            if (!picture(Frames.discipline(level), x, y + (size - h) / 2, size, h)) {
                box(abbreviation(level), x, y, size, size, level.superior());
            }
        }

        private String abbreviation(DisciplineLevel level) {
            String a = level.discipline().abbreviation();
            return level.superior() || level.discipline().kind() == Discipline.Kind.VIRTUE ? a.toUpperCase(java.util.Locale.ROOT) : a;
        }

        /** A crypt card's disciplines from the bottom up: the superior ones below, each kind by name; closer together when there are many. */
        private void cryptDisciplines(int top) {
            List<DisciplineLevel> all = t.disciplines().stream().flatMap(List::stream)
                    .sorted(Comparator.comparing(DisciplineLevel::superior).thenComparing(DisciplineLevel::discipline)).toList();
            double height = 0;
            for (DisciplineLevel d : all) {
                height += d.superior() ? 74 : 67;
            }
            double f = Math.min(1, (928 - top) / Math.max(1, height + 10));
            double bottom = 928;
            for (int i = all.size() - 1; i >= 0; i--) {
                DisciplineLevel d = all.get(i);
                int size = (int) Math.round((d.superior() ? 70 : 56) * f);
                if (i == all.size() - 1 && !d.superior()) {
                    bottom += 2;
                }
                discipline(d, 82 - size / 2, (int) Math.round(bottom - size), size);
                bottom -= size + (d.superior() ? 4 : 11) * f;
            }
        }

        // ---- the text ----

        private void text() {
            TextLayout.Box box = textBox(t);
            double left = (crypt ? 155 : 163) + PAD;
            double pad = crypt ? CRYPT_PAD : LIBRARY_PAD;
            double top = (crypt ? 830 : 655) + pad;
            TextLayout.Fitted fitted = fitted(t, look);
            if (!fitted.fits()) {
                problems.add(look.textSize() != null ? "The text does not fit at this size." : "The text is too long for the card.");
            }
            boolean centered = centered(t, look);
            Shape clip = g.getClip();
            g.clip(new Rectangle2D.Double(left - PAD, top - pad, box.width() + 2 * PAD, box.height() + 2 * pad));
            for (TextLayout.Line l : fitted.lines()) {
                double x = left + (centered || l.flavor() ? (box.width() - l.width()) / 2 : 0);
                for (TextLayout.Placed p : l.pieces()) {
                    if (p.piece().icon() != null) {
                        icon(p.piece().icon(), x + p.x(), top + l.baseline(), l.size());
                    } else {
                        letters(p.piece().text(), x + p.x(), top + l.baseline(),
                                able(font(p.piece().style(), l.size()), p.piece().text(), PLAIN_OF[p.piece().style().ordinal()]), Color.BLACK, 0, null);
                    }
                }
            }
            g.setClip(clip);
        }

        /** An icon in a line: its middle at that of the capital letters. */
        private void icon(CardText.Icon icon, double x, double baseline, double size) {
            int h = (int) Math.round(iconHeight(icon) * size);
            int w = (int) Math.round(iconWidth(icon) * size);
            int left = (int) Math.round(x);
            int top = (int) Math.round(baseline - 0.34 * size - h / 2.0);
            switch (icon) {
                case CardText.DisciplineIcon d -> {
                    if (!picture(Frames.discipline(d.level()), left, top, w, h)) {
                        box(abbreviation(d.level()), x, top, w, h, false);
                    }
                }
                case CardText.TypeIcon type -> {
                    if (!picture(Frames.type(type.type()), left, top, w, h)) {
                        box(switch (type.type()) {
                            case ACTION_MODIFIER -> "MOD";
                            case POLITICAL_ACTION -> "POL";
                            default -> type.type().csvName().substring(0, 3).toUpperCase(java.util.Locale.ROOT);
                        }, x, top, w, h, false);
                    }
                }
                case CardText.Sign s -> {
                    if (!picture(s.file(), left, top, w, h)) {
                        box(s.name(), x, top, w, h, false);
                    }
                }
                case CardText.Conviction c -> {
                    for (int i = 0; i < c.count(); i++) {
                        burst(x + h / 2.0 + i * 0.55 * size, top + h / 2.0, h * 0.46);
                    }
                }
            }
        }

        private void footer() {
            String artist = look.artist() == null ? "" : on(Look.Print::plainArtist) ? look.artist() : "Illus: " + look.artist();
            String left = (face.extra().number() == null ? "" : face.extra().number() + " ") + artist;
            if (!left.isBlank()) {
                smallLine(left.strip(), 137, 1014, 23);
            }
            String by = face.extra().by();
            String custom = Look.COPYRIGHT + (by == null || by.isBlank() || by.length() > 40 ? "" : ", by " + by);
            String line = look.copyright();
            if (line == null) {
                right(custom, 1014, 23);
            } else { // whatever the designer writes, the card says that it is custom
                right(line, 997, 18);
                right(custom, 1014, 18);
            }
        }

        private void right(String s, double baseline, double size) {
            smallLine(s, 700 - Math.min(290, width(s, able(font(Frames.SMALL, Font.PLAIN, size), s, Font.PLAIN))), baseline, size);
        }

        private void smallLine(String s, double x, double baseline, double size) {
            double most = 290;
            Font f = able(font(Frames.SMALL, Font.PLAIN, size), s, Font.PLAIN);
            double w = width(s, f);
            letters(s, x, baseline, w > most ? f.deriveFont(AffineTransform.getScaleInstance(most / w, 1)) : f, Color.WHITE, 1, Color.BLACK);
        }

        private Color border() {
            return look.border() == null ? Color.BLACK : Color.decode(look.border());
        }

        private void edge() {
            Color color = border();
            BufferedImage edge = assets.picture(Frames.EDGE, WIDTH, HEIGHT);
            if (edge == null) {
                Area a = new Area(new Rectangle2D.Double(0, 0, WIDTH, HEIGHT));
                a.subtract(new Area(new RoundRectangle2D.Double(32, 32, 688, 986, 44, 44)));
                g.setColor(color);
                g.fill(a);
                return;
            }
            if (color.equals(Color.BLACK)) {
                g.drawImage(edge, 0, 0, null);
            } else {
                BufferedImage tinted = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB_PRE);
                Graphics2D h = tinted.createGraphics();
                h.drawImage(edge, 0, 0, null);
                h.setComposite(java.awt.AlphaComposite.SrcIn);
                h.setColor(color);
                h.fillRect(0, 0, WIDTH, HEIGHT);
                h.dispose();
                g.drawImage(tinted, 0, 0, null);
            }
        }
    }
}
