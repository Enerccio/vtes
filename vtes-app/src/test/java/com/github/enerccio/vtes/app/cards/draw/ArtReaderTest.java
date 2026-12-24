package com.github.enerccio.vtes.app.cards.draw;

import org.junit.jupiter.api.Test;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.WritableRaster;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The art users send: every kind of picture comes out right, and what is no picture is refused without harm. */
public class ArtReaderTest {

    /** Red left, blue right, green below. */
    private static BufferedImage picture(int w, int h, int type) {
        BufferedImage i = new BufferedImage(w, h, type);
        Graphics2D g = i.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, w / 2, h);
        g.setColor(Color.BLUE);
        g.fillRect(w / 2, 0, w - w / 2, h);
        g.setColor(Color.GREEN);
        g.fillRect(0, h * 3 / 4, w, h);
        g.dispose();
        return i;
    }

    public static byte[] png(int w, int h, int type) throws IOException {
        return written(picture(w, h, type), "png");
    }

    private static byte[] written(BufferedImage i, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(i, format, out));
        return out.toByteArray();
    }

    private static void near(int rgb, BufferedImage i, int x, int y) {
        int is = i.getRGB(x, y);
        for (int s = 0; s <= 16; s += 8) {
            assertTrue(Math.abs((is >> s & 255) - (rgb >> s & 255)) < 14, "at " + x + "," + y + " " + Integer.toHexString(is) + ", not " + Integer.toHexString(rgb));
        }
    }

    private static String refused(byte[] file) {
        return assertThrows(IllegalArgumentException.class, () -> ArtReader.read(file)).getMessage();
    }

    @Test
    void ordinaryPictures() throws IOException {
        for (byte[] file : new byte[][]{png(300, 200, BufferedImage.TYPE_INT_RGB), written(picture(300, 200, BufferedImage.TYPE_INT_RGB), "jpeg")}) {
            BufferedImage i = ArtReader.read(file);
            assertEquals(300, i.getWidth());
            assertEquals(200, i.getHeight());
            assertEquals(BufferedImage.TYPE_INT_RGB, i.getType());
            near(0xff0000, i, 40, 40);
            near(0x0000ff, i, 260, 40);
            near(0x00ff00, i, 150, 190);
        }
    }

    @Test
    void largeOnesAreMadeSmaller() throws IOException {
        BufferedImage i = ArtReader.read(png(4600, 2300, BufferedImage.TYPE_INT_RGB));
        assertEquals(2000, i.getWidth());
        assertEquals(1000, i.getHeight());
        near(0xff0000, i, 100, 100);
        near(0x0000ff, i, 1900, 100);
        i = ArtReader.read(png(5000, 4000, BufferedImage.TYPE_INT_RGB)); // read at half the size
        assertEquals(2000, i.getWidth());
        near(0x00ff00, i, 1000, 1590);
    }

    @Test
    void transparencyIsWhite() throws IOException {
        BufferedImage t = new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 200; y++) {
            for (int x = 0; x < 200; x++) {
                t.setRGB(x, y, x < 100 ? 0x00ff0000 : 0x80000000);
            }
        }
        BufferedImage i = ArtReader.read(written(t, "png"));
        near(0xffffff, i, 50, 100);
        near(0x7f7f7f, i, 150, 100);
    }

    @Test
    void sixteenBitsAndGrey() throws IOException {
        ColorSpace rgb = ColorSpace.getInstance(ColorSpace.CS_sRGB);
        ComponentColorModel deep = new ComponentColorModel(rgb, false, false, java.awt.Transparency.OPAQUE, DataBuffer.TYPE_USHORT);
        WritableRaster r = deep.createCompatibleWritableRaster(100, 100);
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 100; x++) {
                r.setPixel(x, y, new int[]{0xffff, 0x8000, 0});
            }
        }
        near(0xff8000, ArtReader.read(written(new BufferedImage(deep, r, false, null), "png")), 50, 50);
        for (int type : new int[]{BufferedImage.TYPE_BYTE_GRAY, BufferedImage.TYPE_USHORT_GRAY}) {
            BufferedImage grey = new BufferedImage(100, 100, type);
            int half = type == BufferedImage.TYPE_BYTE_GRAY ? 0x80 : 0x8000;
            for (int y = 0; y < 100; y++) {
                for (int x = 0; x < 100; x++) {
                    grey.getRaster().setSample(x, y, 0, half);
                }
            }
            near(0x808080, ArtReader.read(written(grey, "png")), 50, 50);
        }
        near(0xff0000, ArtReader.read(png(100, 100, BufferedImage.TYPE_BYTE_INDEXED)), 10, 10);
    }

    /** A JPEG of four colours, as programs for print write it (Adobe's, inverted). */
    @Test
    void cmyk() throws IOException {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        WritableRaster r = java.awt.image.Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, 100, 100, 4, null);
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 100; x++) {
                r.setPixel(x, y, new int[]{255, 0, 0, 255}); // inverted: no cyan, all magenta and yellow, no black
            }
        }
        try (MemoryCacheImageOutputStream to = new MemoryCacheImageOutputStream(out)) {
            w.setOutput(to);
            w.write(null, new IIOImage(r, null, null), null);
        }
        byte[] plain = out.toByteArray();
        // the mark that says the four are inverted CMYK, not YCCK
        byte[] adobe = {(byte) 0xFF, (byte) 0xEE, 0, 14, 'A', 'd', 'o', 'b', 'e', 0, 100, 0, 0, 0, 0, 0};
        near(0xff0000, ArtReader.read(after(plain, adobe)), 50, 50);
    }

    /** With a segment behind the JPEG's first two bytes. */
    private static byte[] after(byte[] jpeg, byte[] segment) {
        byte[] out = new byte[jpeg.length + segment.length];
        System.arraycopy(jpeg, 0, out, 0, 2);
        System.arraycopy(segment, 0, out, 2, segment.length);
        System.arraycopy(jpeg, 2, out, 2 + segment.length, jpeg.length - 2);
        return out;
    }

    private static byte[] exif(int orientation) {
        byte[] tiff = {'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0};
        byte[] out = new byte[10 + tiff.length];
        out[0] = (byte) 0xFF;
        out[1] = (byte) 0xE1;
        out[3] = (byte) (8 + tiff.length);
        System.arraycopy(new byte[]{'E', 'x', 'i', 'f', 0, 0}, 0, out, 4, 6);
        System.arraycopy(tiff, 0, out, 10, tiff.length);
        return out;
    }

    /** A camera held upright writes the picture lying, and says so. */
    @Test
    void turnedPicturesStandUpright() throws IOException {
        byte[] jpeg = written(picture(400, 200, BufferedImage.TYPE_INT_RGB), "jpeg");
        BufferedImage right = ArtReader.read(after(jpeg, exif(6)));
        assertEquals(200, right.getWidth());
        assertEquals(400, right.getHeight());
        near(0xff0000, right, 150, 50); // left becomes top
        near(0x0000ff, right, 150, 350);
        near(0x00ff00, right, 10, 200); // below becomes left
        BufferedImage around = ArtReader.read(after(jpeg, exif(3)));
        near(0x00ff00, around, 200, 10);
        near(0x0000ff, around, 50, 150);
        BufferedImage left = ArtReader.read(after(jpeg, exif(8)));
        near(0x0000ff, left, 50, 50);
        near(0x00ff00, left, 190, 200);
        near(0xff0000, ArtReader.read(after(jpeg, exif(99))), 40, 40);
    }

    /** Few bytes that say they are a huge picture are refused by what they say, before a pixel is read. */
    @Test
    void aBombIsNotDecoded() throws IOException {
        byte[] bomb = bomb(50_000, 50_000);
        assertTrue(bomb.length < 1_000_000);
        long before = System.nanoTime();
        assertTrue(refused(bomb).contains("too large"));
        assertTrue(System.nanoTime() - before < 1_000_000_000L);
        assertTrue(refused(bomb(100_000, 10)).contains("too s") || refused(bomb(100_000, 10)).contains("too large"));
        // as large as it may be, with far fewer rows than it says
        refused(Arrays.copyOf(bomb(4_000, 4_000), 300));
        // a text that unpacks to 200 MB is not unpacked
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        text.write("Comment\0\0".getBytes());
        try (DeflaterOutputStream d = new DeflaterOutputStream(text, new Deflater(9))) {
            byte[] zeros = new byte[1 << 20];
            for (int i = 0; i < 200; i++) {
                d.write(zeros);
            }
        }
        byte[] png = png(100, 100, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(png, 0, 33);
        chunk(new DataOutputStream(out), "zTXt", text.toByteArray());
        out.write(png, 33, png.length - 33);
        near(0xff0000, ArtReader.read(out.toByteArray()), 10, 10);
    }

    private static byte[] bomb(int w, int h) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(head);
        d.writeInt(w);
        d.writeInt(h);
        d.write(new byte[]{1, 0, 0, 0, 0}); // one bit, grey
        chunk(out, "IHDR", head.toByteArray());
        ByteArrayOutputStream rows = new ByteArrayOutputStream();
        try (DeflaterOutputStream z = new DeflaterOutputStream(rows, new Deflater(9))) {
            byte[] row = new byte[1 + (w + 7) / 8];
            for (int y = 0; y < h; y++) {
                z.write(row);
            }
        }
        chunk(out, "IDAT", rows.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return bytes.toByteArray();
    }

    private static void chunk(DataOutputStream out, String type, byte[] data) throws IOException {
        byte[] name = type.getBytes();
        out.writeInt(data.length);
        out.write(name);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        out.writeInt((int) crc.getValue());
    }

    @Test
    void whatIsNoPictureIsRefused() throws IOException {
        assertTrue(refused(new byte[0]).contains("no JPEG"));
        assertTrue(refused("<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes()).contains("no JPEG"));
        assertTrue(refused(written(picture(100, 100, BufferedImage.TYPE_INT_RGB), "gif")).contains("no JPEG"));
        assertTrue(refused(new byte[ArtReader.BYTES + 1]).contains("10 MB"));
        assertTrue(refused(png(50, 500, BufferedImage.TYPE_INT_RGB)).contains("too small"));
        byte[] png = png(300, 200, BufferedImage.TYPE_INT_RGB);
        byte[] jpeg = written(picture(300, 200, BufferedImage.TYPE_INT_RGB), "jpeg");
        refused(Arrays.copyOf(png, 20));
        refused(Arrays.copyOf(jpeg, 20));
        // damaged anywhere: a picture or a refusal, nothing else
        java.util.Random random = new java.util.Random(7);
        for (byte[] file : new byte[][]{png, jpeg}) {
            for (int n = 0; n < 300; n++) {
                byte[] d = file.clone();
                for (int i = 0; i < 3; i++) {
                    d[8 + random.nextInt(d.length - 8)] = (byte) random.nextInt();
                }
                try {
                    ArtReader.read(n % 3 == 0 ? Arrays.copyOf(d, 8 + random.nextInt(d.length - 8)) : d);
                } catch (IllegalArgumentException e) {
                    assertTrue(e.getMessage().startsWith("The "), e.getMessage());
                }
            }
        }
    }

    @Test
    void aSymbolKeepsItsTransparency() throws IOException {
        BufferedImage i = new BufferedImage(600, 300, BufferedImage.TYPE_INT_ARGB);
        i.setRGB(0, 0, 0xffff0000);
        BufferedImage read = ArtReader.symbol(written(i, "png"));
        assertEquals(ArtReader.SYMBOL, read.getWidth());
        assertEquals(0, read.getRGB(200, 100) >>> 24);
        assertEquals(0, ImageIO.read(new java.io.ByteArrayInputStream(Pictures.png(read))).getRGB(200, 100) >>> 24);
        assertEquals(20, ArtReader.symbol(png(20, 20, BufferedImage.TYPE_INT_RGB)).getWidth());
        assertThrows(IllegalArgumentException.class, () -> ArtReader.symbol(png(8, 8, BufferedImage.TYPE_INT_RGB)));
        assertThrows(IllegalArgumentException.class, () -> ArtReader.symbol("<svg/>".getBytes()));
        assertEquals(new java.awt.Dimension(20, 30), ArtReader.size(png(20, 30, BufferedImage.TYPE_INT_RGB)));
    }
}
