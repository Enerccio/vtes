package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.bots.llm.Chat;
import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.vtes.engine.Deck;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The saved games, one text file each in {@code games} of the app's data folder (or the folder named by the setting
 * {@code vtes.games}): a header (title, time, script version, seed, the seats played by people, the bot of each other
 * seat, who left for a bot, the result), the decks
 * as card ids, which decks of the app they are, the computer players with a name, the scripts of their custom cards, the plans the bots play them to, and the answers one per line. Plain text, so a save can be read and kept.
 * <p>
 * The games of a tournament, and that of a table of several people, lie in a folder of their own, named by its uuid, compressed; their ids are {@code <uuid>/<name>}. They are not in the {@link #list}.
 */
public class SavedGames {

    private static final Logger log = LoggerFactory.getLogger(SavedGames.class);

    private static final String MAGIC = "vtes-save 1";
    private static final String EXT = ".vtes-game";
    private static final String CHAT = ".chat.gz";

    private final String override;
    private final Configuration configuration;
    private volatile Path folder;
    /** The second of the last new ids, and those given in it: their games are on the disk only once they are saved. */
    private String second;
    private final Set<String> given = new HashSet<>();

    /** @param override a folder for the saves; blank for {@code games} in the app's data folder */
    public SavedGames(String override, Configuration configuration) {
        this.override = override;
        this.configuration = configuration;
    }

    public Path folder() {
        if (folder == null) {
            Path f = override == null || override.isBlank()
                    ? configuration.getFolder().toPath().resolve("games") : Path.of(override);
            folder = f.toAbsolutePath().normalize();
        }
        return folder;
    }

    /** Writes the game (a save with the same id is replaced); returns the id. */
    public synchronized String save(SavedGame game) throws IOException {
        Files.createDirectories(folder());
        StringBuilder b = new StringBuilder(MAGIC).append('\n');
        b.append("title\t").append(one(game.title())).append('\n');
        b.append("saved\t").append(game.saved()).append('\n');
        b.append("version\t").append(game.version()).append('\n');
        b.append("seed\t").append(game.seed()).append('\n');
        b.append("human\t").append(game.seats()).append('\n');
        if (!game.bots().isEmpty()) {
            b.append("bots\t").append(String.join(",", game.bots().stream().map(x -> x == null ? "-" : x.name()).toList()))
                    .append('\n');
        }
        if (game.bargains()) {
            b.append("bargains\ttrue\n");
        }
        if (game.pleas()) {
            b.append("pleas\ttrue\n");
        }
        if (game.traitors()) {
            b.append("traitors\ttrue\n");
        }
        if (game.draft()) {
            b.append("draft\ttrue\n");
        }
        if (game.turns() > 0) {
            b.append("turns\t").append(game.turns()).append('\n');
        }
        if (game.recursions() > 0) {
            b.append("recursions\t").append(game.recursions()).append('\n');
        }
        for (SavedGame.Left l : game.left()) {
            b.append("left\t").append(l.seat()).append('\t').append(l.answer()).append('\t').append(l.bot().name()).append('\n');
        }
        b.append("result\t").append(game.result() == null ? "" : one(game.result())).append('\n');
        for (Deck d : game.decks()) {
            b.append("deck\t").append(one(d.name())).append('\t').append(csv(d.crypt())).append('\t')
                    .append(csv(d.library())).append('\n');
        }
        for (int i = 0; i < game.origins().size(); i++) {
            SavedGame.Origin o = game.origins().get(i);
            if (o != null) {
                b.append("origin\t").append(i).append('\t').append(one(o.deck())).append('\t').append(o.version()).append('\n');
            }
        }
        for (int i = 0; i < game.players().size(); i++) {
            SavedGame.Player p = game.players().get(i);
            if (p != null) {
                b.append("player\t").append(i).append('\t').append(one(p.id())).append('\t').append(one(p.name())).append('\t').append(p.memory() == null ? "" : one(p.memory()))
                        .append('\t').append(p.version()).append('\n');
            }
        }
        game.cards().forEach((number, script) -> b.append("card\t").append(number).append('\t').append(hash(script)).append('\t').append(escaped(script)).append('\n'));
        for (int i = 0; i < game.plans().size(); i++) {
            BotPlan p = game.plans().get(i);
            if (p != null) {
                b.append("plan\t").append(i).append('\t').append(csv(p.cards().crypt())).append('\t').append(csv(p.cards().library())).append('\t')
                        .append(escaped(p.text())).append('\n');
            }
        }
        b.append("answers\n");
        game.answers().forEach(a -> b.append(a).append('\n'));
        Path file = file(game.id());
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = packed(game.id()) ? new GZIPOutputStream(Files.newOutputStream(tmp)) : Files.newOutputStream(tmp)) {
            out.write(b.toString().getBytes(StandardCharsets.UTF_8));
        }
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return game.id();
    }

    /** Whether the id is that of a game of a tournament, or of a table of several people. */
    public static boolean packed(String id) {
        return id.indexOf('/') >= 0;
    }

    private Path file(String id) {
        return folder().resolve(id + EXT + (packed(id) ? ".gz" : ""));
    }

    /** The game of a tournament or a table with that id, null when there is none (any more) or it can't be read, which is logged. */
    public SavedGame ofTournament(String id) {
        if (!id.matches("[\\w-]+/[\\w-]+") || !Files.isRegularFile(file(id))) {
            return null;
        }
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file(id)))) {
            return read(id, new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        } catch (IOException | RuntimeException e) {
            log.warn("The saved game {} can't be read: {}", id, e.toString());
            return null;
        }
    }

    /** The id of the game of a table of several people ({@link com.github.enerccio.vtes.app.tables.Tables}): it lies in a folder of its own as those of a tournament do. */
    public static String ofTable(String table) {
        return table + "/table";
    }

    public static boolean isTable(String id) {
        return id.endsWith("/table");
    }

    /** The tables that have a game here. */
    public List<String> tables() throws IOException {
        return folders().stream().filter(f -> Files.exists(file(ofTable(f)))).toList();
    }

    /** The tournaments that have games here. */
    public List<String> tournaments() throws IOException {
        return folders().stream().filter(f -> !Files.exists(file(ofTable(f)))).toList();
    }

    private List<String> folders() throws IOException {
        if (!Files.isDirectory(folder())) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder())) {
            return files.filter(Files::isDirectory).map(p -> p.getFileName().toString()).filter(n -> n.matches("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}")).toList();
        }
    }

    /** Removes the games of a tournament. */
    public synchronized void clear(String tournament) throws IOException {
        Path of = folder().resolve(tournament);
        if (!tournament.matches("[\\w-]+") || !Files.isDirectory(of)) {
            return;
        }
        List<Path> all;
        try (Stream<Path> files = Files.list(of)) {
            all = files.toList();
        }
        for (Path f : all) {
            Files.deleteIfExists(f);
        }
        Files.deleteIfExists(of);
    }

    /** Keeps the models' chat beside the save; nothing when there was none. */
    public synchronized void saveChat(String id, List<Chat.Entry> chat) throws IOException {
        if (!chat.isEmpty()) {
            Files.createDirectories(folder());
            Chat.write(folder().resolve(id + CHAT), chat);
        }
    }

    /** The models' chat of a saved game, empty when it has none (or it can't be read, which is logged). */
    public List<Chat.Entry> chat(String id) {
        try {
            return Chat.read(folder().resolve(id + CHAT));
        } catch (IOException e) {
            log.warn("The chat of the saved game {} can't be read: {}", id, e.toString());
            return List.of();
        }
    }

    /** The saved games, the latest first; a file that can't be read is left out (and logged). */
    public List<SavedGame> list() {
        List<SavedGame> out = new ArrayList<>();
        if (!Files.isDirectory(folder())) {
            return out;
        }
        try (Stream<Path> files = Files.list(folder())) {
            for (Path f : files.filter(p -> p.getFileName().toString().endsWith(EXT)).toList()) {
                try {
                    out.add(read(f));
                } catch (IOException | RuntimeException e) {
                    log.warn("The saved game {} can't be read: {}", f, e.toString());
                }
            }
        } catch (IOException e) {
            log.warn("The saved games in {} can't be listed", folder(), e);
        }
        out.sort(Comparator.comparing(SavedGame::saved).reversed());
        return out;
    }

    /** A fresh id for a save: the time, to the second, then a number if a saved game or another new one has it. */
    public synchronized String newId() {
        String base = "game-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        if (!base.equals(second)) {
            second = base;
            given.clear();
        }
        String id = base;
        for (int i = 2; given.contains(id) || Files.exists(folder().resolve(id + EXT)); i++) {
            id = base + "-" + i;
        }
        given.add(id);
        return id;
    }

    private static SavedGame read(Path file) throws IOException {
        String name = file.getFileName().toString();
        return read(name.substring(0, name.length() - EXT.length()), Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    private static SavedGame read(String id, List<String> lines) throws IOException {
        if (lines.isEmpty() || !lines.getFirst().equals(MAGIC)) {
            throw new IOException("not a saved game");
        }
        String title = "", version = "", result = null;
        Instant saved = Instant.EPOCH;
        long seed = 0;
        List<Integer> humans = List.of();
        List<SavedGame.Left> left = new ArrayList<>();
        boolean bargains = false;
        boolean pleas = false;
        boolean traitors = false;
        boolean draft = false;
        int turns = 0;
        int recursions = 0;
        List<Deck> decks = new ArrayList<>();
        List<Bot> bots = new ArrayList<>();
        List<String> answers = new ArrayList<>();
        List<BotPlan> plans = new ArrayList<>();
        Map<Integer, String> cards = new TreeMap<>();
        List<SavedGame.Origin> origins = new ArrayList<>();
        List<SavedGame.Player> players = new ArrayList<>();
        boolean inAnswers = false;
        for (String line : lines.subList(1, lines.size())) {
            if (inAnswers) {
                answers.add(line);
                continue;
            }
            String[] f = line.split("\t", -1);
            switch (f[0]) {
                case "title" -> title = f[1];
                case "saved" -> saved = Instant.parse(f[1]);
                case "version" -> version = f[1];
                case "seed" -> seed = Long.parseLong(f[1]);
                case "human" -> humans = f[1].equals("-1") ? List.of() : ids(f[1]);
                case "left" -> left.add(new SavedGame.Left(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Bot.valueOf(f[3])));
                case "bots" -> {
                    for (String b : f[1].split(",")) {
                        bots.add(b.equals("-") ? null : Bot.valueOf(b));
                    }
                }
                case "result" -> result = f[1].isEmpty() ? null : f[1];
                case "bargains" -> bargains = Boolean.parseBoolean(f[1]);
                case "pleas" -> pleas = Boolean.parseBoolean(f[1]);
                case "traitors" -> traitors = Boolean.parseBoolean(f[1]);
                case "draft" -> draft = Boolean.parseBoolean(f[1]);
                case "turns" -> turns = Integer.parseInt(f[1]);
                case "recursions" -> recursions = Integer.parseInt(f[1]);
                case "deck" -> decks.add(new Deck(f[1], ids(f[2]), ids(f[3])));
                case "origin" -> {
                    int seat = Integer.parseInt(f[1]);
                    while (origins.size() <= seat) {
                        origins.add(null);
                    }
                    origins.set(seat, new SavedGame.Origin(f[2], Integer.parseInt(f[3])));
                }
                case "player" -> {
                    int seat = Integer.parseInt(f[1]);
                    while (players.size() <= seat) {
                        players.add(null);
                    }
                    players.set(seat, new SavedGame.Player(f[2], f[3], f[4].isEmpty() ? null : f[4], Integer.parseInt(f[5])));
                }
                case "card" -> {
                    String script = unescaped(f[3]);
                    if (!hash(script).equals(f[2])) {
                        throw new IOException("the script of the custom card " + f[1] + " is not as it was saved");
                    }
                    cards.put(Integer.valueOf(f[1]), script);
                }
                case "plan" -> {
                    int seat = Integer.parseInt(f[1]);
                    while (plans.size() <= seat) {
                        plans.add(null);
                    }
                    plans.set(seat, new BotPlan(unescaped(f[4]), new Deck("", ids(f[2]), ids(f[3]))));
                }
                case "answers" -> inAnswers = true;
                default -> throw new IOException("unknown line " + f[0]);
            }
        }
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots,
                answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    private static String one(String s) {
        return s.replaceAll("[\\t\\r\\n]+", " ");
    }

    private static String hash(String script) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(script.replace("\r", "").getBytes(StandardCharsets.UTF_8)), 0, 8);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A text on one line. */
    static String escaped(String s) {
        return s.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n").replace("\t", "\\t");
    }

    static String unescaped(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private static String csv(List<Integer> ids) {
        return String.join(",", ids.stream().map(String::valueOf).toList());
    }

    private static List<Integer> ids(String csv) {
        return csv.isEmpty() ? List.of() : java.util.Arrays.stream(csv.split(",")).map(Integer::valueOf).toList();
    }
}
