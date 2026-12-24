package com.github.enerccio.vtes.app.cards.draw;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/** What is done to pictures: scaling and writing. */
public final class Pictures {

    private Pictures() {
    }

    /** The picture at another size (Lanczos with three lobes, premultiplied alpha), as {@code TYPE_INT_ARGB_PRE}. */
    public static BufferedImage scaled(BufferedImage in, int w, int h) {
        int sw = in.getWidth();
        int sh = in.getHeight();
        int[] px = in.getRGB(0, 0, sw, sh, null, 0, sw);
        float[] a = new float[px.length * 4];
        for (int i = 0, d = 0; i < px.length; i++, d += 4) {
            int p = px[i];
            int alpha = p >>> 24;
            float f = alpha / 255f;
            a[d] = alpha;
            a[d + 1] = (p >> 16 & 255) * f;
            a[d + 2] = (p >> 8 & 255) * f;
            a[d + 3] = (p & 255) * f;
        }
        if (sw != w) {
            a = across(a, sw, sh, w);
        }
        if (sh != h) {
            a = down(a, w, sh, h);
        }
        int[] out = new int[w * h];
        for (int i = 0, s = 0; i < out.length; i++, s += 4) {
            int alpha = Math.clamp(Math.round(a[s]), 0, 255);
            out[i] = alpha << 24 | Math.clamp(Math.round(a[s + 1]), 0, alpha) << 16 | Math.clamp(Math.round(a[s + 2]), 0, alpha) << 8
                    | Math.clamp(Math.round(a[s + 3]), 0, alpha);
        }
        BufferedImage r = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        r.getRaster().setDataElements(0, 0, w, h, out);
        return r;
    }

    /** The pixels a new one is made from, with their weights. */
    private record Kernel(int from, float[] weights) {
    }

    private static Kernel[] kernels(int from, int to) {
        double scale = (double) from / to;
        double stretch = Math.max(1, scale);
        double support = 3 * stretch;
        Kernel[] out = new Kernel[to];
        for (int i = 0; i < to; i++) {
            double center = (i + 0.5) * scale;
            int lo = Math.max(0, (int) (center - support + 0.5));
            int hi = Math.min(from, (int) (center + support + 0.5));
            double[] k = new double[hi - lo];
            double sum = 0;
            for (int j = lo; j < hi; j++) {
                double x = Math.PI * (j + 0.5 - center) / stretch;
                k[j - lo] = x == 0 ? 1 : Math.abs(x) >= 3 * Math.PI ? 0 : 3 * Math.sin(x) * Math.sin(x / 3) / (x * x);
                sum += k[j - lo];
            }
            float[] weights = new float[k.length];
            for (int j = 0; j < k.length; j++) {
                weights[j] = (float) (k[j] / sum);
            }
            out[i] = new Kernel(lo, weights);
        }
        return out;
    }

    private static float[] across(float[] a, int sw, int h, int w) {
        Kernel[] kernels = kernels(sw, w);
        float[] out = new float[w * h * 4];
        for (int y = 0, d = 0; y < h; y++) {
            for (Kernel k : kernels) {
                float c0 = 0, c1 = 0, c2 = 0, c3 = 0;
                int s = (y * sw + k.from) * 4;
                for (float f : k.weights) {
                    c0 += f * a[s];
                    c1 += f * a[s + 1];
                    c2 += f * a[s + 2];
                    c3 += f * a[s + 3];
                    s += 4;
                }
                out[d] = c0;
                out[d + 1] = c1;
                out[d + 2] = c2;
                out[d + 3] = c3;
                d += 4;
            }
        }
        return out;
    }

    private static float[] down(float[] a, int w, int sh, int h) {
        Kernel[] kernels = kernels(sh, h);
        int row = w * 4;
        float[] out = new float[row * h];
        for (int y = 0; y < h; y++) {
            Kernel k = kernels[y];
            for (int j = 0; j < k.weights.length; j++) {
                float f = k.weights[j];
                int s = (k.from + j) * row;
                int d = y * row;
                for (int x = 0; x < row; x++) {
                    out[d + x] += f * a[s + x];
                }
            }
        }
        return out;
    }

    /** Without transparency, on black. */
    public static BufferedImage opaque(BufferedImage in) {
        if (in.getType() == BufferedImage.TYPE_INT_RGB) {
            return in;
        }
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(in, 0, 0, null);
        g.dispose();
        return out;
    }

    /** As a PNG file, with its transparency and without any metadata. */
    public static byte[] png(BufferedImage image) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1 << 15);
        BufferedImage plain = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = plain.createGraphics();
        g.drawImage(image, 0, 0, null);
        g.dispose();
        try {
            ImageIO.write(plain, "png", bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** A picture as large as fits into a square of that side, its proportions kept. */
    public static BufferedImage within(BufferedImage in, int side) {
        double f = (double) side / Math.max(in.getWidth(), in.getHeight());
        return scaled(in, Math.max(1, (int) Math.round(in.getWidth() * f)), Math.max(1, (int) Math.round(in.getHeight() * f)));
    }

    /** As a JPEG file, without any metadata. */
    public static byte[] jpeg(BufferedImage image, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1 << 18);
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam p = writer.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            writer.setOutput(out);
            writer.write(null, new IIOImage(opaque(image), null, null), p);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
