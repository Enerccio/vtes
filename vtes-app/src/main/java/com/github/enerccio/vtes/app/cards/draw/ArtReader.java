package com.github.enerccio.vtes.app.cards.draw;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;

/**
 * Reads a picture that a user sends, as art for a card. It may be anything: only JPEG and PNG are read, its size is known before a pixel is
 * decoded, and what comes out is pixels alone, without whatever else the file held.
 */
public final class ArtReader {

    /** The largest file. */
    public static final int BYTES = 10 << 20;
    /** The most pixels. */
    static final int PIXELS = 24_000_000;
    /** The longer side of what comes out. */
    static final int SIDE = 2_000;
    static final int LEAST_SIDE = 60;
    /** Above these, every second pixel is read. */
    private static final int HALVED = 12_000_000;
    /** A JPEG of a camera has up to about ten; each is a pass over the whole picture. */
    private static final int SCANS = 60;

    /** A symbol is printed at 75 to 90 pixels. */
    static final int SYMBOL = 270;
    private static final int LEAST_SYMBOL = 16;

    /** One picture at a time: a large one takes some hundred MB while it is read. */
    private static final Semaphore TURN = new Semaphore(1);

    private ArtReader() {
    }

    /** With a reason for people. */
    private static final class Refused extends IllegalArgumentException {
        Refused(String reason) {
            super(reason);
        }
    }

    /** What the picture's file says of it, as far as it matters here. */
    private record Jpeg(int orientation, int adobeTransform, boolean adobe) {
    }

    /**
     * The picture upright, without transparency, at most 2000 pixels on its longer side.
     *
     * @throws IllegalArgumentException when it is no picture that can be used, with the reason for people
     */
    public static BufferedImage read(byte[] data) {
        return read(data, false);
    }

    private static BufferedImage read(byte[] data, boolean symbol) {
        if (data.length > BYTES) {
            throw new IllegalArgumentException("The file is too large: at most " + (BYTES >> 20) + " MB.");
        }
        String format = format(data);
        if (format == null) {
            throw new IllegalArgumentException("The file is no JPEG and no PNG.");
        }
        TURN.acquireUninterruptibly();
        try {
            return decode(data, format, symbol);
        } catch (Refused e) {
            throw e;
        } catch (IOException | IllegalArgumentException | IllegalStateException | IndexOutOfBoundsException | NegativeArraySizeException | ClassCastException
                 | NullPointerException | ArithmeticException | java.awt.color.CMMException | java.awt.color.ProfileDataException e) {
            throw new IllegalArgumentException("The picture can't be read: the file is damaged, or of a kind that is not known here.", e);
        } finally {
            TURN.release();
        }
    }

    private static String format(byte[] d) {
        if (d.length > 3 && (d[0] & 255) == 0xFF && (d[1] & 255) == 0xD8 && (d[2] & 255) == 0xFF) {
            return "jpeg";
        }
        return d.length > 8 && new String(d, 0, 8, StandardCharsets.ISO_8859_1).equals("\u0089PNG\r\n\u001a\n") ? "png" : null;
    }

    /**
     * A symbol to be printed on cards: as {@link #read}, but it keeps its transparency, and may be small.
     *
     * @return at most {@link #SYMBOL} pixels on its longer side
     * @throws IllegalArgumentException when it is no picture that can be used, with the reason for people
     */
    public static BufferedImage symbol(byte[] data) {
        return read(data, true);
    }

    /** The width and height of a JPEG or PNG as its file says, without reading the picture; null when it is none. */
    public static java.awt.Dimension size(byte[] data) {
        String format = format(data);
        if (format == null) {
            return null;
        }
        ImageReader reader = ImageIO.getImageReadersByFormatName(format).next();
        try (MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            reader.setInput(in, true, true);
            return new java.awt.Dimension(reader.getWidth(0), reader.getHeight(0));
        } catch (IOException | RuntimeException e) {
            return null;
        } finally {
            reader.dispose();
        }
    }

    private static BufferedImage decode(byte[] data, String format, boolean symbol) throws IOException {
        ImageReader reader = ImageIO.getImageReadersByFormatName(format).next();
        try (MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            // without its metadata: a compressed text in a PNG can be as large as it likes
            reader.setInput(in, true, true);
            int w = reader.getWidth(0);
            int h = reader.getHeight(0);
            if ((long) w * h > PIXELS) {
                throw new Refused("The picture is too large: " + w + " x " + h + ", at most " + PIXELS / 1_000_000 + " million pixels.");
            }
            int least = symbol ? LEAST_SYMBOL : LEAST_SIDE;
            if (w < least || h < least) {
                throw new Refused("The picture is too small: at least " + least + " pixels on each side.");
            }
            Jpeg about = format.equals("jpeg") ? about(data) : new Jpeg(1, -1, false);
            ImageReadParam param = reader.getDefaultReadParam();
            if (w * h > HALVED && Math.min(w, h) >= 2 * LEAST_SIDE) {
                param.setSourceSubsampling(2, 2, 0, 0);
            }
            BufferedImage image = null;
            Raster raw = null;
            try {
                image = reader.read(0, param);
            } catch (javax.imageio.IIOException e) {
                if (!format.equals("jpeg") || !reader.canReadRaster()) {
                    throw e;
                }
                raw = reader.readRaster(0, param); // CMYK, which the reader has no colours for
            }
            if (symbol && raw == null) {
                return shrunk(clear(image), SYMBOL);
            }
            BufferedImage rgb = raw != null ? cmyk(raw, about) : plain(image);
            return upright(shrunk(rgb, symbol ? SYMBOL : SIDE), about.orientation);
        } finally {
            reader.dispose();
        }
    }

    /** With its transparency; a grey one goes by {@link #plain}, on white, as its light would be wrong here. */
    private static BufferedImage clear(BufferedImage in) {
        if (!in.getColorModel().hasAlpha()) {
            return plain(in);
        }
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < in.getHeight(); y++) {
            for (int x = 0; x < in.getWidth(); x++) {
                out.setRGB(x, y, in.getRGB(x, y));
            }
        }
        return out;
    }

    /** On white, as RGB. */
    private static BufferedImage plain(BufferedImage in) {
        int w = in.getWidth();
        int h = in.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Raster r = in.getRaster();
        if (r.getNumBands() <= 2 && !(in.getColorModel() instanceof java.awt.image.IndexColorModel)) {
            // grey, whose colour space Java takes for a linear one, which would make it too light
            int depth = in.getColorModel().getComponentSize(0);
            int most = (1 << depth) - 1;
            int[] row = new int[w * r.getNumBands()];
            int bands = r.getNumBands();
            for (int y = 0; y < h; y++) {
                r.getPixels(0, y, w, 1, row);
                for (int x = 0; x < w; x++) {
                    int v = Math.round(row[x * bands] * 255f / most);
                    if (bands == 2) {
                        float alpha = row[x * 2 + 1] / (float) most;
                        v = Math.round(v * alpha + 255 * (1 - alpha));
                    }
                    out.setRGB(x, y, v << 16 | v << 8 | v);
                }
            }
            return out;
        }
        Graphics2D g = out.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.drawImage(in, 0, 0, null);
        g.dispose();
        return out;
    }

    private static BufferedImage cmyk(Raster r, Jpeg about) throws IOException {
        if (r.getNumBands() != 4) {
            throw new IOException("a picture of " + r.getNumBands() + " channels");
        }
        int w = r.getWidth();
        BufferedImage out = new BufferedImage(w, r.getHeight(), BufferedImage.TYPE_INT_RGB);
        int[] row = new int[w * 4];
        for (int y = 0; y < r.getHeight(); y++) {
            r.getPixels(r.getMinX(), r.getMinY() + y, w, 1, row);
            for (int x = 0; x < w; x++) {
                float c = row[x * 4];
                float m = row[x * 4 + 1];
                float ye = row[x * 4 + 2];
                float k = row[x * 4 + 3];
                if (about.adobeTransform == 2) { // YCCK
                    float cb = m - 128;
                    float cr = ye - 128;
                    float luma = c;
                    c = Math.clamp(luma + 1.402f * cr, 0, 255);
                    m = Math.clamp(luma - 0.344136f * cb - 0.714136f * cr, 0, 255);
                    ye = Math.clamp(luma + 1.772f * cb, 0, 255);
                }
                if (!about.adobe) { // Adobe writes them the other way round, as light
                    c = 255 - c;
                    m = 255 - m;
                    ye = 255 - ye;
                    k = 255 - k;
                }
                out.setRGB(x, y, Math.round(c * k / 255) << 16 | Math.round(m * k / 255) << 8 | Math.round(ye * k / 255));
            }
        }
        return out;
    }

    private static BufferedImage shrunk(BufferedImage in, int side) {
        int longer = Math.max(in.getWidth(), in.getHeight());
        if (longer <= side) {
            return in;
        }
        double f = (double) side / longer;
        BufferedImage small = Pictures.scaled(in, Math.max(1, (int) Math.round(in.getWidth() * f)), Math.max(1, (int) Math.round(in.getHeight() * f)));
        return in.getColorModel().hasAlpha() ? small : Pictures.opaque(small);
    }

    /** Turned as EXIF's orientation says (1 to 8). */
    private static BufferedImage upright(BufferedImage in, int orientation) {
        if (orientation <= 1 || orientation > 8) {
            return in;
        }
        int w = in.getWidth();
        int h = in.getHeight();
        boolean turned = orientation >= 5;
        BufferedImage out = new BufferedImage(turned ? h : w, turned ? w : h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = in.getRGB(x, y);
                switch (orientation) {
                    case 2 -> out.setRGB(w - 1 - x, y, p);
                    case 3 -> out.setRGB(w - 1 - x, h - 1 - y, p);
                    case 4 -> out.setRGB(x, h - 1 - y, p);
                    case 5 -> out.setRGB(y, x, p);
                    case 6 -> out.setRGB(h - 1 - y, x, p);
                    case 7 -> out.setRGB(h - 1 - y, w - 1 - x, p);
                    default -> out.setRGB(y, w - 1 - x, p);
                }
            }
        }
        return out;
    }

    /** Reads through the segments of a JPEG: which way up it is, how Adobe wrote its colours, and that it hasn't too many scans. */
    private static Jpeg about(byte[] d) {
        int orientation = 1;
        int transform = -1;
        boolean adobe = false;
        int scans = 0;
        int i = 2;
        while (i + 4 <= d.length) {
            if ((d[i] & 255) != 0xFF) {
                i++; // the data of a scan
                continue;
            }
            int marker = d[i + 1] & 255;
            if (marker == 0xFF) {
                i++;
                continue;
            }
            if (marker == 0 || marker >= 0xD0 && marker <= 0xD8 || marker == 1) {
                i += 2;
                continue;
            }
            if (marker == 0xD9) {
                break;
            }
            int length = two(d, i + 2, false);
            if (marker == 0xDA && ++scans > SCANS) {
                throw new Refused("The picture is drawn in too many passes: save it once more as an ordinary JPEG.");
            }
            if (marker == 0xE1 && scans == 0 && ascii(d, i + 4, "Exif\0\0")) {
                orientation = orientation(d, i + 10, Math.min(d.length, i + 2 + length));
            }
            if (marker == 0xEE && ascii(d, i + 4, "Adobe") && i + 16 <= d.length) {
                adobe = true;
                transform = d[i + 15] & 255;
            }
            i += 2 + Math.max(2, length);
        }
        return new Jpeg(orientation, transform, adobe);
    }

    private static int orientation(byte[] d, int at, int end) {
        if (at + 8 > end) {
            return 1;
        }
        boolean little = d[at] == 'I';
        long ifd = at + four(d, at + 4, little);
        if (ifd + 2 > end) {
            return 1;
        }
        int entries = two(d, (int) ifd, little);
        for (int e = 0; e < entries; e++) {
            long p = ifd + 2 + 12L * e;
            if (p + 12 > end) {
                return 1;
            }
            if (two(d, (int) p, little) == 0x0112) {
                int o = two(d, (int) p + 8, little);
                return o >= 1 && o <= 8 ? o : 1;
            }
        }
        return 1;
    }

    private static boolean ascii(byte[] d, int at, String s) {
        return at + s.length() <= d.length && new String(d, at, s.length(), StandardCharsets.ISO_8859_1).equals(s);
    }

    private static int two(byte[] d, int at, boolean little) {
        int a = d[at] & 255;
        int b = d[at + 1] & 255;
        return little ? b << 8 | a : a << 8 | b;
    }

    private static long four(byte[] d, int at, boolean little) {
        long a = two(d, at, little);
        long b = two(d, at + 2, little);
        return little ? b << 16 | a : a << 16 | b;
    }
}
