package com.github.enerccio.vtes.app.cards;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.engine.Rarity;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * What somebody sent to be imported, whoever made it: a single card ({@link CardFile}), a set ({@link SetFile}), or the card maker's files, each a zip.
 * The maker's zip has its JSON files, each of which becomes a set, beside each the folder {@code <name> Arts} with the pictures, and possibly the scripts
 * of the cards ({@code scripts/<uuid>.vtes}, {@code scripts-partial/<uuid>.vtes}) and what still has to be done with them
 * ({@code unfinished/<uuid>.txt}).
 *
 * <p>Pictures are read from the file one at a time and only when they are asked for; nothing is ever unpacked to the disk, so the names in the zip are only
 * names.
 */
public final class ImportFile implements AutoCloseable {

    /**
     * A card in the file.
     *
     * @param id         tells the card again at the next import
     * @param art        the name of its picture in the zip, null for none
     * @param clan       the same of its symbol in the clan's place
     * @param box        the part of the picture that is shown, in its pixels: left, top, right, bottom; null when the look has it
     * @param unfinished what still has to be done, or null
     * @param hash       of all it is made of
     * @param remarks    what is worth saying of it, for people
     * @param artMissing the card names a picture that is not in the file
     */
    public record Incoming(String id, String name, String script, Look look, Rarity rarity, String art, String clan, double[] box, String unfinished, String hash,
                           List<String> remarks, boolean artMissing) {
    }

    /** @param name null for a single card, which goes into no set */
    public record Group(String name, String abbreviation, String format, String symbol, List<Incoming> cards) {
    }

    private static final int ENTRIES = 6_000;
    private static final int DIRECTORY = 3 << 20;
    private static final int CARDS = 1_500;
    private static final int JSON = 10 << 20;
    /** All that is read of texts together. */
    private static final int TEXTS = 60 << 20;
    private static final int MAGIC = 0x06054b50;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ZipFile zip;
    /** By their names, with slashes and composed letters, whatever packed them. */
    private final Map<String, ZipEntry> entries = new TreeMap<>();
    private final List<Group> groups = new ArrayList<>();
    private final List<String> remarks = new ArrayList<>();
    private int texts;
    private int cards;

    /**
     * Reads what cards are in a file. The file itself is deleted: it is only kept open.
     *
     * @throws IllegalArgumentException when it is none that can be imported, with the reason for people
     */
    public static ImportFile open(Path file) throws IOException {
        try {
            check(file);
            ImportFile f = new ImportFile(new ZipFile(file.toFile(), StandardCharsets.UTF_8));
            try {
                f.read();
                return f;
            } catch (Throwable e) {
                f.close();
                throw e;
            }
        } catch (java.util.zip.ZipException e) {
            throw new IllegalArgumentException("The file is no zip, or it is damaged.", e);
        } finally {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) { // some systems keep an open file
                file.toFile().deleteOnExit();
            }
        }
    }

    private ImportFile(ZipFile zip) {
        this.zip = zip;
    }

    public List<Group> groups() {
        return Collections.unmodifiableList(groups);
    }

    /** What is worth saying of the file as a whole, for people. */
    public List<String> remarks() {
        return Collections.unmodifiableList(remarks);
    }

    /** Looks at the end of the file, before the list of its entries is read into memory. */
    private static void check(Path file) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
            int tail = (int) Math.min(f.length(), 22 + 65_535);
            byte[] end = new byte[tail];
            f.seek(f.length() - tail);
            f.readFully(end);
            ByteBuffer b = ByteBuffer.wrap(end).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = tail - 22; i >= 0; i--) {
                if (b.getInt(i) == MAGIC && i + 22 + (b.getShort(i + 20) & 0xffff) == tail) {
                    if ((b.getShort(i + 10) & 0xffff) > ENTRIES || (b.getInt(i + 12) & 0xffffffffL) > DIRECTORY) {
                        throw new IllegalArgumentException("There are too many files in the zip: at most " + ENTRIES + ".");
                    }
                    return;
                }
            }
        }
        throw new IllegalArgumentException("The file is no zip, or it is damaged.");
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }

    /** One file of the zip, null when there is none of that name. */
    public byte[] bytes(String name, int most) throws IOException {
        ZipEntry e = name == null ? null : entries.get(name);
        if (e == null) {
            return null;
        }
        try (InputStream in = zip.getInputStream(e)) {
            byte[] b = in.readNBytes(most + 1);
            if (b.length > most) {
                throw new IllegalArgumentException("\u201c" + shown(name) + "\u201d is too large: at most " + (most >> 20 > 0 ? (most >> 20) + " MB." : (most >> 10) + " KB."));
            }
            return b;
        } catch (java.util.zip.ZipException x) {
            throw new IllegalArgumentException("\u201c" + shown(name) + "\u201d is damaged.", x);
        }
    }

    private String text(String name, int most) throws IOException {
        byte[] b = bytes(name, most);
        if (b == null) {
            return null;
        }
        texts += b.length;
        if (texts > TEXTS) {
            throw new IllegalArgumentException("There is too much text in the file.");
        }
        try {
            String s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
            return s.startsWith("\uFEFF") ? s.substring(1) : s;
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("\u201c" + shown(name) + "\u201d is no text.");
        }
    }

    private static String shown(String name) {
        return MakerCard.cut(name.replaceAll("\\p{C}", ""), 80);
    }

    private void read() throws IOException {
        for (Iterator<? extends ZipEntry> i = zip.entries().asIterator(); i.hasNext(); ) {
            ZipEntry e = i.next();
            String name = Normalizer.normalize(e.getName().replace('\\', '/'), Normalizer.Form.NFC);
            String last = name.substring(name.lastIndexOf('/') + 1);
            if (!e.isDirectory() && !last.startsWith(".") && !name.startsWith("__MACOSX/") && !name.contains("/__MACOSX/")) {
                entries.putIfAbsent(name, e);
            }
        }
        for (String name : List.copyOf(entries.keySet())) {
            if (name.equals(SetFile.SET) || name.endsWith("/" + SetFile.SET)) {
                set(name.substring(0, name.length() - SetFile.SET.length()));
            }
        }
        if (groups.isEmpty()) {
            maker();
        }
        if (groups.isEmpty()) {
            for (String name : List.copyOf(entries.keySet())) {
                if (name.equals(CardFile.SCRIPT) || name.endsWith("/" + CardFile.SCRIPT)) {
                    groups.add(new Group(null, null, null, null, List.of(card(name.substring(0, name.length() - CardFile.SCRIPT.length()), null, null, null))));
                }
            }
        }
        if (groups.isEmpty()) {
            throw new IllegalArgumentException("There are no cards in the file: neither what \u201cExport\u201d gives nor the card maker's JSON files.");
        }
    }

    private void count() {
        if (++cards > CARDS) {
            throw new IllegalArgumentException("There are too many cards in the file: at most " + CARDS + ".");
        }
    }

    // ---- what this app exported ---------------------------------------------------------------------------------

    private void set(String folder) throws IOException {
        SetFile.Head head;
        try {
            head = MAPPER.readValue(text(folder + SetFile.SET, JSON), SetFile.Head.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("What the file says of its set can't be read.", e);
        }
        if (head.vtes() != 1 || head.cards() == null) {
            throw new IllegalArgumentException("The set in the file was written by a newer app, or by none.");
        }
        List<Incoming> in = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (SetFile.Card c : head.cards()) {
            String at = folder + c.folder() + "/";
            if (c.folder() == null || !entries.containsKey(at + CardFile.SCRIPT)) {
                remarks.add("The card in \u201c" + shown(String.valueOf(c.folder())) + "\u201d is not in the file.");
            } else if (c.id() == null || seen.add(c.id())) {
                in.add(card(at, c.id(), c.rarity(), c.unfinished()));
            }
        }
        String symbol = folder + SetFile.SYMBOL;
        groups.add(new Group(name(head.name()), line(head.abbreviation(), 12), format(head.format()), entries.containsKey(symbol) ? symbol : null, List.copyOf(in)));
    }

    /** The files of one card, as {@link CardFile} has them. */
    private Incoming card(String folder, String id, Rarity rarity, String unfinished) throws IOException {
        count();
        String script = text(folder + CardFile.SCRIPT, CardFile.TEXT);
        String json = text(folder + CardFile.LOOK, CardFile.TEXT);
        Look look = json == null ? Look.DEFAULT : Look.of(json);
        String art = entries.containsKey(folder + CardFile.ART) ? folder + CardFile.ART : null;
        String clan = entries.containsKey(folder + CardFile.CLAN) ? folder + CardFile.CLAN : null;
        String name = ScriptText.name(script);
        return incoming(line(id, 64), name == null ? "Imported card" : name, script, look.clan(null), rarity, art, clan, null, line(unfinished, 1_000), new ArrayList<>(), false);
    }

    private Incoming incoming(String id, String name, String script, Look look, Rarity rarity, String art, String clan, double[] box, String unfinished, List<String> remarks,
                              boolean artMissing) {
        String hash = CustomCardImages.hash(String.join("\u0000", script, look.json(), String.valueOf(rarity), sum(art), sum(clan), java.util.Arrays.toString(box),
                String.valueOf(unfinished)).getBytes(StandardCharsets.UTF_8));
        return new Incoming(id, name, script, look, rarity, art, clan, box, unfinished, hash, List.copyOf(remarks), artMissing);
    }

    private String sum(String entry) {
        ZipEntry e = entry == null ? null : entries.get(entry);
        return e == null ? "" : e.getCrc() + "/" + e.getSize();
    }

    // ---- the card maker's ---------------------------------------------------------------------------------------

    private record Saved(String file, List<JsonNode> cards) {
    }

    private void maker() throws IOException {
        List<Saved> all = new ArrayList<>();
        for (String name : List.copyOf(entries.keySet())) {
            if (name.toLowerCase(Locale.ROOT).endsWith(".json")) {
                List<JsonNode> cards = saved(name);
                if (!cards.isEmpty()) {
                    all.add(new Saved(name, cards));
                }
            }
        }
        // a card that is in two files belongs to the larger one
        all.sort(Comparator.comparing((Saved s) -> -s.cards.size()).thenComparing(Saved::file));
        Set<String> seen = new HashSet<>();
        for (Saved s : all) {
            List<MakerCard> in = new ArrayList<>();
            Map<MakerCard, JsonNode> nodes = new java.util.IdentityHashMap<>();
            int twice = 0;
            for (JsonNode j : s.cards) {
                String id = MakerCard.text(j, "uuid");
                if (!seen.add(id)) {
                    twice++;
                    continue;
                }
                count();
                String script = script(s.file, "scripts/", id);
                MakerCard c = new MakerCard(j, script == null ? script(s.file, "scripts-partial/", id) : script);
                in.add(c);
                nodes.put(c, j);
            }
            String file = s.file.substring(s.file.lastIndexOf('/') + 1).replaceFirst("(?i)\\.json$", "");
            if (twice > 0) {
                remarks.add(twice + (twice == 1 ? " card" : " cards") + " of \u201c" + shown(file) + "\u201d " + (twice == 1 ? "is" : "are") + " in another file too and "
                        + (twice == 1 ? "is" : "are") + " taken from there.");
            }
            in.sort(Comparator.comparingInt((MakerCard c) -> c.position));
            if (!in.isEmpty()) {
                List<Incoming> cards = new ArrayList<>();
                for (MakerCard c : in) {
                    cards.add(incoming(s.file, file, c, nodes.get(c)));
                }
                String symbol = in.stream().map(c -> picture(s.file, file, MakerCard.text(nodes.get(c), "set_image"))).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                String format = in.stream().map(c -> MakerCard.text(nodes.get(c), "set_info_format")).filter(f -> !f.isBlank()).findFirst().orElse(null);
                groups.add(new Group(name(file), null, format(format), symbol, List.copyOf(cards)));
            }
        }
    }

    /** The cards of a JSON file of the maker's, none when it is another one. */
    private List<JsonNode> saved(String file) throws IOException {
        JsonNode root;
        try {
            root = MAPPER.readTree(text(file, JSON));
        } catch (JsonProcessingException e) {
            remarks.add("\u201c" + shown(file) + "\u201d can't be read and is left out: it is no JSON.");
            return List.of();
        }
        List<JsonNode> out = new ArrayList<>();
        if (root != null && root.isObject()) {
            for (JsonNode j : root) {
                if (!j.isObject() || !j.has("card_type") || !j.has("name")) {
                    continue;
                }
                if (MakerCard.text(j, "uuid").matches("[0-9a-fA-F-]{8,40}")) {
                    out.add(j);
                } else {
                    remarks.add("A card of \u201c" + shown(file) + "\u201d has no id and is left out: open the file in the card maker and save it again.");
                }
            }
        }
        if (out.isEmpty()) {
            remarks.add("\u201c" + shown(file) + "\u201d has no cards of the card maker's.");
        }
        return out;
    }

    private String script(String json, String folder, String id) throws IOException {
        String above = json.substring(0, json.lastIndexOf('/') + 1);
        for (String name : List.of(above + folder + id + ".vtes", folder + id + ".vtes")) {
            if (entries.containsKey(name)) {
                return text(name, CardFile.TEXT);
            }
        }
        return null;
    }

    private Incoming incoming(String json, String file, MakerCard c, JsonNode j) throws IOException {
        List<String> remarks = new ArrayList<>(c.remarks);
        String above = json.substring(0, json.lastIndexOf('/') + 1);
        String named = MakerCard.text(j, "art_path");
        boolean none = named.isBlank() || named.endsWith("Dummy.png");
        String art = none ? null : picture(json, file, named);
        String unfinished = null;
        for (String name : List.of(above + "unfinished/" + c.id + ".txt", "unfinished/" + c.id + ".txt")) {
            unfinished = unfinished == null && entries.containsKey(name) ? line(text(name, CardFile.TEXT).strip(), 1_000) : unfinished;
        }
        boolean partial = entries.containsKey(above + "scripts-partial/" + c.id + ".vtes") || entries.containsKey("scripts-partial/" + c.id + ".vtes");
        if (unfinished == null && !c.scripted) {
            unfinished = "No script came with the card: the rules of its text have to be written.";
        } else if (unfinished == null && partial && script(json, "scripts/", c.id) == null) {
            unfinished = "The script does not do all that the text says.";
        }
        double[] box = null;
        JsonNode b = j.get("art_box");
        if (art != null && b != null && b.size() == 4) {
            box = new double[]{b.get(0).asDouble(), b.get(1).asDouble(), b.get(2).asDouble(), b.get(3).asDouble()};
        }
        return incoming(c.id, c.name, c.script, c.look, null, art, picture(json, file, MakerCard.text(j, "custom_clan")), box, unfinished, remarks, art == null && !none);
    }

    /** The picture that a card names, wherever its folder was when it was saved; the type may have changed since. */
    private String picture(String json, String file, String named) {
        if (named.isBlank()) {
            return null;
        }
        String above = json.substring(0, json.lastIndexOf('/') + 1);
        String path = Normalizer.normalize(named.replace('\\', '/'), Normalizer.Form.NFC);
        String last = path.substring(path.lastIndexOf('/') + 1);
        String bare = last.replaceFirst("\\.[A-Za-z]{3,4}$", "");
        for (String n : List.of(above + path, above + file + " Arts/" + last)) {
            if (entries.containsKey(n)) {
                return n;
            }
        }
        return Stream.of(".jpg", ".png", ".jpeg", ".webp").map(x -> above + file + " Arts/" + bare + x).filter(entries::containsKey).findFirst().orElse(null);
    }

    // ---- what a set is called -----------------------------------------------------------------------------------

    private static String line(String s, int most) {
        String l = s == null ? "" : s.replaceAll("[\\p{C}\\s]+", " ").strip();
        return l.isEmpty() ? null : MakerCard.cut(l, most);
    }

    private static String name(String s) {
        String n = line(s, 60);
        return n == null ? "Imported set" : n;
    }

    /** As {@link CustomSet#number} reads it, null for the usual one: also for a format that has something else in braces. */
    private static String format(String s) {
        String f = line(s, 200);
        return f == null || f.length() > 40 || f.equals(CustomSet.FORMAT) || !f.contains("{position}") && !f.contains("{total}")
                || f.replace("{position}", "").replace("{total}", "").matches(".*[{}].*") ? null : f;
    }
}
