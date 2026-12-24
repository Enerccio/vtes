package com.github.enerccio.vtes.app.cards.draw;

import com.github.enerccio.llm.commons.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The frames, icons and fonts the custom cards are drawn with: files of the card maker, copied by an administrator into a folder of the
 * server ({@code card-assets} in the app's data folder, or the setting {@code vtes.card-assets}). They belong to others: they are never
 * part of the app and never sent to a browser, but for the finished picture of a card. What is not there is drawn plainly.
 */
public class CardAssets {

    private static final Logger log = LoggerFactory.getLogger(CardAssets.class);

    private static final long LARGEST = 20L << 20;
    private static final int PIXELS = 4_000_000;
    /** The scaled pictures kept in memory, in pixels: about 25 frames with their icons. */
    private static final long KEPT = 20_000_000;

    private final String override;
    private final Configuration configuration;
    private volatile Path folder;

    private final Map<String, Optional<BufferedImage>> pictures = new LinkedHashMap<>(64, 0.75f, true);
    private long pixels;
    private final Map<String, Optional<Font>> fonts = new HashMap<>();
    private String stamp;
    private final Object importing = new Object();

    /** @param override a folder for the files; blank for {@code card-assets} in the app's data folder */
    public CardAssets(String override, Configuration configuration) {
        this.override = override;
        this.configuration = configuration;
    }

    /** The folder the files lie in, whether it exists or not. */
    public Path folder() {
        if (folder == null) {
            folder = (override == null || override.isBlank() ? configuration.getFolder().toPath().resolve("card-assets") : Path.of(override))
                    .toAbsolutePath().normalize();
        }
        return folder;
    }

    /** The files a card can need, by their names in the maker's folder. */
    public static List<String> files() {
        List<String> out = new ArrayList<>(Frames.pictures());
        out.addAll(Frames.fonts());
        return out;
    }

    /** Which of the {@link #files} are not in the folder. */
    public List<String> missing() {
        return files().stream().filter(f -> !Files.isRegularFile(folder().resolve(f))).toList();
    }

    /**
     * What an import did.
     *
     * @param copied  how many files were copied
     * @param missing the files that are not in the maker's folder
     * @param refused the files that are there and were not taken, each with the reason
     */
    public record Imported(int copied, List<String> missing, List<String> refused) {
    }

    /**
     * Copies the {@link #files} from the card maker's folder (or its {@code Template} folder), by name; nothing else there is looked at, and
     * nothing is written there. A link that leads out of the folder is not followed. Files of an earlier import that aren't there now stay.
     *
     * @throws IllegalArgumentException when it is no folder of the maker, with the reason for people
     */
    public Imported importFrom(String maker) throws IOException {
        synchronized (importing) {
            return copy(maker);
        }
    }

    private Imported copy(String maker) throws IOException {
        if (maker == null || maker.isBlank()) {
            throw new IllegalArgumentException("Name the folder of the card maker.");
        }
        Path root;
        try {
            Path given = Path.of(maker.strip());
            if (!given.isAbsolute()) {
                throw new IllegalArgumentException("Name the folder with its whole path.");
            }
            root = (Files.isDirectory(given.resolve("Template")) ? given.resolve("Template") : given).toRealPath();
        } catch (java.nio.file.InvalidPathException | IOException e) {
            throw new IllegalArgumentException("There is no such folder on the server, or it can't be read.");
        }
        if (!Files.isDirectory(root.resolve("Classic Minion")) || !Files.isDirectory(root.resolve("Fonts"))) {
            throw new IllegalArgumentException("This is not the card maker's folder: it has no folders \"Classic Minion\" and \"Fonts\", also not in \"Template\".");
        }
        Path target = folder();
        Files.createDirectories(target);
        if (target.toRealPath().startsWith(root)) {
            throw new IllegalArgumentException("The app's own folder lies in this one.");
        }
        int copied = 0;
        List<String> missing = new ArrayList<>();
        List<String> refused = new ArrayList<>();
        for (String name : files()) {
            Path from;
            try {
                from = root.resolve(name).toRealPath();
            } catch (IOException e) {
                missing.add(name);
                continue;
            }
            String problem = !from.startsWith(root) ? "a link out of the folder" : !Files.isRegularFile(from) ? "not a file"
                    : Files.size(from) > LARGEST ? "too large" : null;
            byte[] data = problem != null ? null : Files.readAllBytes(from);
            if (data != null) {
                problem = problem(name, data);
            }
            if (problem != null) {
                refused.add(name + ": " + problem);
                continue;
            }
            Path file = target.resolve(name);
            Files.createDirectories(file.getParent());
            Path part = file.resolveSibling(file.getFileName() + ".part");
            Files.write(part, data);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            copied++;
        }
        forget();
        log.info("Card assets: {} files copied, {} missing, {} refused", copied, missing.size(), refused.size());
        return new Imported(copied, List.copyOf(missing), List.copyOf(refused));
    }

    private static String problem(String name, byte[] data) {
        try {
            if (name.endsWith(".png")) {
                BufferedImage i = picture(data);
                return i == null ? "not a picture" : null;
            }
            Font.createFont(Font.TRUETYPE_FONT, new java.io.ByteArrayInputStream(data));
            return null;
        } catch (IOException | FontFormatException | RuntimeException e) {
            return name.endsWith(".png") ? "not a picture that can be read" : "not a font that can be read";
        }
    }

    private static BufferedImage picture(byte[] data) throws IOException {
        var readers = ImageIO.getImageReadersByFormatName("png");
        var reader = readers.next();
        try (var in = new javax.imageio.stream.MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(data))) {
            reader.setInput(in, true, true);
            if ((long) reader.getWidth(0) * reader.getHeight(0) > PIXELS) {
                throw new IOException("too many pixels");
            }
            return reader.read(0);
        } finally {
            reader.dispose();
        }
    }

    /** Reads the files again when they are next needed. */
    public synchronized void forget() {
        pictures.clear();
        pixels = 0;
        fonts.clear();
        stamp = null;
    }

    /** Changes when the files do: pictures drawn before that are out of date. */
    public synchronized String stamp() {
        if (stamp == null) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                for (String f : files()) {
                    Path p = folder().resolve(f);
                    if (Files.isRegularFile(p)) {
                        md.update((f + ":" + Files.size(p) + ":" + Files.getLastModifiedTime(p).toMillis() + "\n").getBytes(StandardCharsets.UTF_8));
                    }
                }
                stamp = HexFormat.of().formatHex(md.digest(), 0, 6);
            } catch (NoSuchAlgorithmException | IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return stamp;
    }

    /** A picture of the folder at a size, null when it isn't there. Not to be drawn on. */
    BufferedImage picture(String name, int width, int height) {
        if (name == null) {
            return null;
        }
        String key = name + "@" + width + "x" + height;
        synchronized (this) {
            Optional<BufferedImage> kept = pictures.get(key);
            if (kept != null) {
                return kept.orElse(null);
            }
        }
        BufferedImage read = null;
        Path file = folder().resolve(name);
        if (Files.isRegularFile(file)) {
            try {
                read = Pictures.scaled(picture(Files.readAllBytes(file)), width, height);
            } catch (IOException | RuntimeException e) {
                log.warn("The card asset {} can't be read: {}", name, e.toString());
            }
        }
        synchronized (this) {
            if (pictures.put(key, Optional.ofNullable(read)) == null && read != null) {
                pixels += (long) width * height;
            }
            var all = pictures.entrySet().iterator();
            while (pixels > KEPT && all.hasNext()) {
                var e = all.next();
                if (!e.getKey().equals(key)) {
                    pixels -= e.getValue().map(i -> (long) i.getWidth() * i.getHeight()).orElse(0L);
                    all.remove();
                }
            }
        }
        return read;
    }

    /** A font of the folder at one pixel per em, null when it isn't there. */
    synchronized Font font(String name) {
        return fonts.computeIfAbsent(name, n -> {
            Path file = folder().resolve(n);
            if (!Files.isRegularFile(file)) {
                return Optional.empty();
            }
            try {
                return Optional.of(Font.createFont(Font.TRUETYPE_FONT, file.toFile()));
            } catch (IOException | FontFormatException e) {
                log.warn("The card font {} can't be read: {}", n, e.toString());
                return Optional.empty();
            }
        }).orElse(null);
    }
}
