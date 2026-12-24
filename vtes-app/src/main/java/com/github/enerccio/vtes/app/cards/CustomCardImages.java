package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.llm.commons.domain.service.CleanupService.EntityKey;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.app.cards.draw.ArtReader;
import com.github.enerccio.vtes.app.cards.draw.CardPainter;
import com.github.enerccio.vtes.app.cards.draw.Pictures;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The art of the custom cards and their finished pictures, in a folder per card ({@code custom-cards/<number>} in the app's data folder):
 * {@code art-<hash>.jpg}, what the users sent as {@link ArtReader} made it anew, and {@code card-<key>.jpg}, the last published version
 * as it was drawn, and {@code clan-<hash>.png}, a symbol of the designer's in the place of the clan's. The symbols of the sets lie together
 * ({@code custom-cards/symbols}), as a published card goes on showing the one it was published with. Pictures are drawn when they are first asked for, and again when the card, the assets or the way of drawing changed.
 */
public class CustomCardImages implements CleanupService.CleanupContributor {

    private static final Logger log = LoggerFactory.getLogger(CustomCardImages.class);

    private static final float QUALITY = 0.9f;
    private static final float ART_QUALITY = 0.93f;
    private static final int WINDOWS = 8;
    private static final int DRAFTS = 16;
    private static final int PLAYED = 500;
    /** How much art one user may keep, of all their cards and versions together, in MB. */
    private static final int MOST_ART = Integer.getInteger("vtes.card-art-mb", 200);

    /**
     * A finished picture.
     *
     * @param key      what is in it, as a hash: another picture has another one
     * @param problems what does not fit on it, for people
     */
    public record Picture(String key, byte[] jpeg, List<String> problems) {
        public Picture(String key, byte[] jpeg) {
            this(key, jpeg, List.of());
        }
    }

    /** A card of a saved game that is another one now. */
    private record Played(int number, String script, Look look, String art, String owner, Printed printed) {
    }

    private record Window(int number, String art, Look.Crop crop, boolean crypt) {
    }

    private final Configuration configuration;
    private final CustomCardService service;
    private final CustomCards cards;
    private final CardPainter painter;
    /** One change of art at a time. */
    private final Object arts = new Object();
    /** One picture is drawn at a time, and none while a card's files are deleted. */
    private final Object files = new Object();

    /** The arts last drawn, cut to their cards' windows: while a card is written its art stays the same. */
    private final Map<Window, BufferedImage> windows = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Window, BufferedImage> eldest) {
            return size() > WINDOWS;
        }
    };

    /** The drafts last drawn, by their keys: the page draws one and the browser asks for it next. */
    private final Map<String, Picture> drafts = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Picture> eldest) {
            return size() > DRAFTS;
        }
    });

    /** The cards of saved games that pages were given pictures of, by the pictures' keys; none can be asked for that wasn't given. */
    private final Map<String, Played> played = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Played> eldest) {
            return size() > PLAYED;
        }
    });

    @Autowired
    private User currentUser;

    @Autowired
    private CleanupService cleanup;

    @Autowired
    private CustomCardRepository repository;

    @Autowired
    private CustomSetService sets;

    @Autowired
    private CustomSetRepository repositoryOfSets;

    public CustomCardImages(Configuration configuration, CustomCardService service, CustomCards cards, CardPainter painter) {
        this.configuration = configuration;
        this.service = service;
        this.cards = cards;
        this.painter = painter;
    }

    /** Called by Spring, as {@link #stop}. */
    void start() {
        cleanup.registerContributor(this);
    }

    void stop() {
        cleanup.unregisterContributor(this);
    }

    Path folder(int number) {
        return folder().resolve(String.valueOf(number));
    }

    private Path folder() {
        return configuration.getFolder().toPath().toAbsolutePath().normalize().resolve("custom-cards");
    }

    // ---- art ----------------------------------------------------------------------------------------------------

    /**
     * Gives the draft of a card of the current user this art.
     *
     * @param file a JPEG or PNG as the user sent it, whatever it is
     * @throws IllegalArgumentException when it can't be used, with the reason for people
     */
    public void art(String uuid, byte[] file) throws Exception {
        int number = own(uuid).card().getNumber(); // before the work of reading it
        keep(uuid, number, Pictures.jpeg(ArtReader.read(file), ART_QUALITY));
    }

    /** Takes the art of the draft away. */
    public void noArt(String uuid) throws Exception {
        int number = own(uuid).card().getNumber();
        synchronized (arts) {
            service.art(uuid, null);
            tidy(uuid, number);
        }
    }

    /** The art of the draft, for its owner, null when it has none. */
    public byte[] art(String uuid) throws Exception {
        Own own = own(uuid);
        Path f = art(own.card().getNumber(), own.card().getDraftArt());
        return f == null ? null : Files.readAllBytes(f);
    }

    /** What {@link #art(String)} is known by, null when the draft has none or is not the current user's. */
    public String artKey(String uuid) throws Exception {
        Own own = service.own(uuid);
        return own == null || art(own.card().getNumber(), own.card().getDraftArt()) == null ? null : own.card().getDraftArt();
    }

    /** A new card of the current user as a copy of another one, official or custom, with a custom one's art. */
    public Own copy(int number) throws Exception {
        List<Published> from = service.usable(currentUser, List.of(number));
        String hash = !from.isEmpty() ? from.getFirst().version().getArt() : service.own().stream().map(Own::card)
                .filter(c -> c.getNumber() == number).map(CustomCard::getDraftArt).filter(Objects::nonNull).findFirst().orElse(null);
        Path art = art(number, hash);
        if (art == null) {
            Own copy = service.copy(number);
            clanOf(number, copy);
            return copy;
        }
        room(Files.size(art));
        Own copy = service.copy(number);
        keep(copy.card().getUuid(), copy.card().getNumber(), Files.readAllBytes(art));
        clanOf(number, copy);
        return service.own(copy.card().getUuid());
    }

    /** A card of the current user as a file, its draft as it is now. */
    public byte[] file(String uuid) throws Exception {
        return content(uuid).zip();
    }

    CardFile content(String uuid) throws Exception {
        CustomCard c = own(uuid).card();
        return new CardFile(c.getDraft(), c.look(), art(uuid), clan(uuid));
    }

    /** Another card's clan symbol for a copy of it, whose look names it already. */
    private void clanOf(int from, Own copy) throws IOException {
        Path f = clan(from, copy.card().look().clan());
        if (f != null) {
            write(folder(copy.card().getNumber()).resolve(f.getFileName()), Files.readAllBytes(f));
        }
    }

    /**
     * A new card of the current user from such a file, whoever wrote it.
     *
     * @throws IllegalArgumentException when it can't be used, with the reason for people
     */
    public Own read(byte[] file) throws Exception {
        CardFile f = CardFile.read(file);
        byte[] jpeg = f.art() == null ? null : Pictures.jpeg(ArtReader.read(f.art()), ART_QUALITY); // before there is a card
        if (jpeg != null) {
            room(jpeg.length);
        }
        byte[] clan = f.clan() == null ? null : Pictures.png(ArtReader.symbol(f.clan()));
        Own made = service.read(f.script(), f.look().clan(null));
        if (jpeg != null) {
            keep(made.card().getUuid(), made.card().getNumber(), jpeg);
        }
        if (clan != null) {
            keepClan(made.card().getUuid(), clan);
        }
        return service.own(made.card().getUuid());
    }

    /**
     * Gives the draft of a card of the current user a symbol in the place of its clan's, or takes it away with null.
     *
     * @throws IllegalArgumentException when it can't be used, with the reason for people
     */
    public void clan(String uuid, byte[] file) throws Exception {
        own(uuid);
        if (file != null) {
            keepClan(uuid, Pictures.png(ArtReader.symbol(file)));
            return;
        }
        synchronized (arts) {
            CustomCard c = own(uuid).card();
            service.draft(uuid, c.getDraft(), c.look().clan(null));
            tidy(uuid, c.getNumber());
        }
    }

    private void keepClan(String uuid, byte[] png) throws Exception {
        String hash = hash(png);
        synchronized (arts) {
            CustomCard c = own(uuid).card();
            write(folder(c.getNumber()).resolve("clan-" + hash + ".png"), png);
            service.draft(uuid, c.getDraft(), c.look().clan(hash));
            tidy(uuid, c.getNumber());
        }
    }

    /** The symbol of the draft for the clan's place, for its owner, null when it has none. */
    public byte[] clan(String uuid) throws Exception {
        CustomCard c = own(uuid).card();
        Path f = clan(c.getNumber(), c.look().clan());
        return f == null ? null : Files.readAllBytes(f);
    }

    // ---- the symbols of the sets --------------------------------------------------------------------------------

    /**
     * Gives a set of the current user this symbol, or takes it away with null.
     *
     * @throws IllegalArgumentException when it can't be used, with the reason for people
     */
    public void symbol(String set, byte[] file) throws Exception {
        CustomSet s = sets.own(set);
        if (s == null) {
            throw new IllegalArgumentException("The set is not there any more, or it is not yours.");
        }
        byte[] png = file == null ? null : Pictures.png(ArtReader.symbol(file));
        String hash = png == null ? null : hash(png);
        synchronized (arts) {
            if (png != null) {
                write(symbolFile(hash), png);
            }
            sets.symbol(set, hash);
            if (s.getSymbol() != null && !s.getSymbol().equals(hash) && !repositoryOfSets.uses(s.getSymbol())) {
                Files.deleteIfExists(symbolFile(s.getSymbol()));
            }
        }
    }

    /** A set's symbol as a PNG, null when there is none of that hash. */
    byte[] symbol(String hash) throws IOException {
        return hash == null || !hash.matches("[0-9a-f]{24}") || !Files.isRegularFile(symbolFile(hash)) ? null : Files.readAllBytes(symbolFile(hash));
    }

    /** The symbol of a set the current user may see, null for none. */
    public Picture symbolOf(String set) throws Exception {
        CustomSetService.Shown s = sets.visible(set);
        byte[] png = s == null ? null : symbol(s.symbol());
        return png == null ? null : new Picture(s.symbol(), png);
    }

    private Path symbolFile(String hash) {
        return folder().resolve("symbols").resolve(hash + ".png");
    }

    private void keep(String uuid, int number, byte[] jpeg) throws Exception {
        String hash = hash(jpeg);
        synchronized (arts) {
            if (art(number, hash) == null) {
                room(jpeg.length);
            }
            write(folder(number).resolve("art-" + hash + ".jpg"), jpeg);
            service.art(uuid, hash);
            tidy(uuid, number);
        }
    }

    /** Refuses art for which the user has no room left. */
    private void room(long more) throws Exception {
        long all = more;
        for (int number : service.allNumbers()) {
            try (Stream<Path> files = Files.isDirectory(folder(number)) ? Files.list(folder(number)) : Stream.empty()) {
                for (Path f : files.filter(f -> f.getFileName().toString().startsWith("art-")).toList()) {
                    all += Files.size(f);
                }
            }
        }
        if (all > MOST_ART * 1024L * 1024) {
            throw new IllegalArgumentException("Your cards hold " + MOST_ART + " MB of art, which is all there is room for. Delete cards you don't need, also from the trash.");
        }
    }

    /** Deletes art and symbols that neither the draft nor a version has. */
    private void tidy(String uuid, int number) throws Exception {
        Set<String> used = new HashSet<>();
        used.add("art-" + own(uuid).card().getDraftArt() + ".jpg");
        service.versions(uuid).forEach(v -> used.add("art-" + v.getArt() + ".jpg"));
        delete(number, "art-", used);
        Set<String> clans = new HashSet<>();
        clans.add("clan-" + own(uuid).card().look().clan() + ".png");
        service.versions(uuid).forEach(v -> clans.add("clan-" + v.look().clan() + ".png"));
        delete(number, "clan-", clans);
    }

    private Own own(String uuid) throws Exception {
        Own own = service.own(uuid);
        if (own == null) {
            throw new IllegalArgumentException("The card is not there any more, or it is not yours.");
        }
        return own;
    }

    private Path art(int number, String hash) {
        Path f = hash == null || !hash.matches("[0-9a-f]+") ? null : folder(number).resolve("art-" + hash + ".jpg");
        return f != null && Files.isRegularFile(f) ? f : null;
    }

    private Path clan(int number, String hash) {
        Path f = hash == null || !hash.matches("[0-9a-f]+") ? null : folder(number).resolve("clan-" + hash + ".png");
        return f != null && Files.isRegularFile(f) ? f : null;
    }

    // ---- pictures -----------------------------------------------------------------------------------------------

    /** The address of a card's picture, which changes with the picture; null when the user may not see the card. */
    public String url(User user, int number) throws Exception {
        List<Published> found = service.usable(user, List.of(number));
        return found.isEmpty() ? null : "card-image/" + number + ".jpg?v=" + key(found.getFirst());
    }

    /** What a card's picture is known by, without drawing it; null when the user may not see the card. */
    public String key(User user, int number) throws Exception {
        List<Published> found = service.usable(user, List.of(number));
        return found.isEmpty() ? null : key(found.getFirst());
    }

    private String key(Published p) {
        return key(p.version().getScript(), p.version().look(), p.version().getArt(), p.owner(), p.version().printed());
    }

    private String key(String script, Look look, String art, String owner, Printed printed) {
        return hash(String.join("\u0000", painter.stamp(), script, look.json(), String.valueOf(art), owner, String.valueOf(printed.json())).getBytes(StandardCharsets.UTF_8));
    }

    /** The picture of the last published version of a card, null when the user may not see it or its script can't be read any more. */
    public Picture picture(User user, int number) throws Exception {
        List<Published> found = service.usable(user, List.of(number));
        if (found.isEmpty()) {
            return null;
        }
        Published p = found.getFirst();
        String key = key(p);
        Path file = folder(number).resolve("card-" + key + ".jpg");
        synchronized (files) {
            if (Files.isRegularFile(file)) {
                return new Picture(key, Files.readAllBytes(file));
            }
            CardPainter.Drawn d = draw(number, cards.compiled(p), p.version().look(), p.version().getArt(), p.owner(), p.version().printed());
            if (d == null) {
                return null;
            }
            byte[] jpeg = Pictures.jpeg(d.image(), QUALITY);
            write(file, jpeg);
            delete(number, "card-", Set.of(file.getFileName().toString()));
            return new Picture(key, jpeg);
        }
    }

    /**
     * The addresses of the pictures of a saved game's cards, by number. A card that is still the same has its own picture; another one
     * is drawn as it was then, with the look and the art it has now when the user may see those, else plain.
     *
     * @param scripts as {@link com.github.enerccio.vtes.app.replay.SavedGame#cards} has them
     */
    public Map<Integer, String> played(User user, Map<Integer, String> scripts) throws Exception {
        Map<Integer, String> out = new TreeMap<>();
        if (scripts.isEmpty()) {
            return out;
        }
        Map<Integer, Published> now = service.usable(user, scripts.keySet()).stream().collect(Collectors.toMap(Published::number, p -> p));
        for (Map.Entry<Integer, String> e : scripts.entrySet()) {
            int number = e.getKey();
            Published p = now.get(number);
            if (p != null && p.version().getScript().equals(e.getValue())) {
                out.put(number, "card-image/" + number + ".jpg?v=" + key(p));
                continue;
            }
            Look look = p == null ? Look.DEFAULT : p.version().look();
            String owner = p == null ? "" : p.owner();
            Printed printed = p == null ? Printed.NONE : p.version().printed();
            String art = p == null ? null : p.version().getArt();
            String key = hash(String.join("\u0000", painter.stamp(), String.valueOf(number), e.getValue(), look.json(), String.valueOf(art), owner, String.valueOf(printed.json()))
                    .getBytes(StandardCharsets.UTF_8));
            played.put(key, new Played(number, e.getValue(), look, art, owner, printed));
            out.put(number, "card-image/played/" + key + ".jpg?v=" + key);
        }
        return out;
    }

    /** A picture {@link #played(User, Map)} gave the address of, null when that was too long ago. */
    public Picture played(String key) throws IOException {
        Played p = played.get(key);
        if (p == null) {
            return null;
        }
        Picture kept = drafts.get(key);
        if (kept == null) {
            CardPainter.Drawn d = draw(p.number, CardScripts.compileCustom(p.number, p.script, null), p.look, p.art, p.owner, p.printed);
            if (d == null) {
                return null;
            }
            kept = new Picture(key, Pictures.jpeg(d.image(), QUALITY));
            drafts.put(key, kept);
        }
        return kept;
    }

    /** What the picture of the current user's draft is known by, null when the card is not theirs. */
    public String draftKey(String uuid) throws Exception {
        Own own = service.own(uuid);
        return own == null ? null : draftKey(own);
    }

    /** What the picture of a draft is known by. */
    public String draftKey(Own own) {
        return key(own.card().getDraft(), own.card().look(), own.card().getDraftArt(), currentUser.getLogin(), own.printed());
    }

    /** The picture of the current user's draft as it is kept, null when the card is not theirs or its script can't be read. */
    public Picture draft(String uuid) throws Exception {
        Own own = service.own(uuid);
        if (own == null) {
            return null;
        }
        CustomCard c = own.card();
        String key = draftKey(own);
        Picture kept = drafts.get(key);
        if (kept == null) {
            CardPainter.Drawn d = draw(c.getNumber(), CardScripts.compileCustom(c.getNumber(), c.getDraft(), null), c.look(), c.getDraftArt(), currentUser.getLogin(), own.printed());
            if (d == null) {
                return null;
            }
            kept = new Picture(key, Pictures.jpeg(d.image(), QUALITY), List.copyOf(d.problems()));
            drafts.put(key, kept);
        }
        return kept;
    }

    /**
     * Draws a card, also one with errors as far as its traits can be read; null when there is nothing to draw.
     *
     * @param art the hash of its art, or null
     */
    CardPainter.Drawn draw(int number, CardScripts.Result script, Look look, String art, String owner, Printed printed) {
        if (script.scripts().cards().isEmpty()) {
            return null;
        }
        Ir.CardProgram p = script.scripts().cards().getFirst();
        return painter.draw(new CardPainter.Face(p.name(), p.traits(), look, window(number, art, look.crop(), p.traits().crypt()),
                new CardPainter.Extra(owner, printed.number(), picture(symbolPath(printed.symbol())), picture(clan(number, look.clan())))));
    }

    private Path symbolPath(String hash) {
        return hash == null || !hash.matches("[0-9a-f]{24}") ? null : symbolFile(hash);
    }

    /** A small picture that was kept, null when it isn't there. */
    private static BufferedImage picture(Path file) {
        try {
            return file == null || !Files.isRegularFile(file) ? null : ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(file)));
        } catch (IOException e) {
            log.warn("The symbol {} can't be read: {}", file.getFileName(), e.toString());
            return null;
        }
    }

    private BufferedImage window(int number, String art, Look.Crop crop, boolean crypt) {
        Path file = art(number, art);
        if (file == null) {
            return null;
        }
        Window key = new Window(number, art, crop, crypt);
        synchronized (windows) {
            BufferedImage kept = windows.get(key);
            if (kept != null) {
                return kept;
            }
        }
        try {
            BufferedImage drawn = CardPainter.window(ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(file))), crop, crypt);
            synchronized (windows) {
                windows.put(key, drawn);
            }
            return drawn;
        } catch (IOException | RuntimeException e) {
            log.warn("The art of the custom card {} can't be read: {}", number, e.toString());
            return null;
        }
    }

    // ---- files --------------------------------------------------------------------------------------------------

    private static void write(Path file, byte[] data) throws IOException {
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        Files.write(part, data);
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Deletes a card's files that begin so, but for these. */
    private void delete(int number, String begin, Collection<String> keep) {
        try (Stream<Path> all = Files.isDirectory(folder(number)) ? Files.list(folder(number)) : Stream.empty()) {
            for (Path f : all.filter(f -> f.getFileName().toString().startsWith(begin) && !keep.contains(f.getFileName().toString())).toList()) {
                Files.deleteIfExists(f);
            }
        } catch (IOException e) {
            log.warn("Old pictures of the custom card {} could not be deleted: {}", number, e.toString());
        }
    }

    /** The files of cards that are deleted for good go with them, once that is certain. */
    @Override
    public void beforePurge(Set<EntityKey> purged) throws Exception {
        List<Integer> numbers = repository.numbers(purged.stream().filter(k -> k.type() == CustomCard.class).map(EntityKey::id).toList());
        if (numbers.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                synchronized (files) {
                    for (int n : numbers) {
                        delete(n, "", Set.of());
                        try {
                            Files.deleteIfExists(folder(n));
                        } catch (IOException e) {
                            log.warn("The folder of the custom card {} could not be deleted: {}", n, e.toString());
                        }
                    }
                }
            }
        });
    }

    static String hash(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data), 0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
