package com.github.enerccio.vtes.app.suggestions;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.bots.DeckAdvisor;
import com.github.enerccio.vtes.bots.WinningDecks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The archive of the decks that won tournaments, as KRCG publishes it: {@code twda.json} in the app's data folder, downloaded by an
 * administrator and never bundled, and the {@link DeckAdvisor} that suggests cards from it. It is read into memory when a deck page first asks,
 * and again after a download. A download that breaks off or holds no decks leaves the one before in place.
 * <p>
 * One download runs at a time, in a background thread; listeners hear its progress from that thread.
 */
public class WinningDeckArchive {

    private static final Logger log = LoggerFactory.getLogger(WinningDeckArchive.class);

    public static final URI KRCG_DECKS = URI.create("https://static.krcg.org/data/twda.json");
    static final String FILE = "twda.json";
    /** More than this (it has about 30 MB) is not the archive. */
    private static final long MOST_BYTES = 300L * 1024 * 1024;
    /** The archive has thousands of decks; a file with so few is something else. */
    private static final int LEAST_DECKS = 100;
    private static final int STEP = 1 << 20;

    /** A download. @param total the bytes in all, 0 when not known */
    public record Progress(boolean running, long total, long done, String message) {
    }

    /** What there is. @param decks how many winning decks, 0 without a file. @param downloaded when; null without */
    public record Held(int decks, Instant downloaded) {
    }

    private final CardLibrary library;
    private final Configuration configuration;
    private final URI source;
    private final int least;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();
    private final List<Consumer<Progress>> listeners = new CopyOnWriteArrayList<>();
    private volatile Progress progress = new Progress(false, 0, 0, null);
    private DeckAdvisor advisor;
    private int decks;

    public WinningDeckArchive(CardLibrary library, Configuration configuration) {
        this(library, configuration, KRCG_DECKS, LEAST_DECKS);
    }

    WinningDeckArchive(CardLibrary library, Configuration configuration, URI source, int least) {
        this.library = library;
        this.configuration = configuration;
        this.source = source;
        this.least = least;
    }

    public Path file() {
        return configuration.getFolder().toPath().resolve(FILE).toAbsolutePath().normalize();
    }

    /** What suggests cards: with the archive when there is one, else by the app's own tournament decks. */
    public synchronized DeckAdvisor advisor() {
        if (advisor == null) {
            WinningDecks archive = null;
            if (Files.isRegularFile(file())) {
                try {
                    archive = read(file());
                } catch (IOException e) {
                    log.error("The archive of winning decks {} could not be read", file(), e);
                }
            }
            use(archive);
        }
        return advisor;
    }

    public synchronized Held held() {
        advisor();
        try {
            return new Held(decks, decks == 0 ? null : Files.getLastModifiedTime(file()).toInstant());
        } catch (IOException e) {
            return new Held(decks, null);
        }
    }

    private synchronized void use(WinningDecks archive) {
        decks = archive == null ? 0 : archive.decks().size();
        advisor = new DeckAdvisor(library.registry(), archive, library.decks().stream()
                .filter(d -> d.playable() && !CardLibrary.precon(d.name())).map(DeckOption::deck).toList());
    }

    private WinningDecks read(Path file) throws IOException {
        long start = System.nanoTime();
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16)) {
            WinningDecks w = WinningDecks.read(in, library.registry());
            if (w.decks().size() < least) {
                throw new IOException("it has " + w.decks().size() + " decks, which can't be all");
            }
            log.info("{} winning decks read in {} ms, {} entries passed over", w.decks().size(), (System.nanoTime() - start) / 1_000_000, w.passedOver());
            return w;
        }
    }

    // ---- the download -------------------------------------------------------------------------------------------------

    public Progress progress() {
        return progress;
    }

    /** Listens to downloads; returns what removes the listener. */
    public Runnable listen(Consumer<Progress> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** Starts downloading the archive. False if a download is already running. */
    public synchronized boolean download() {
        if (progress.running()) {
            return false;
        }
        update(new Progress(true, 0, 0, "Asking KRCG for the archive"));
        Thread.ofPlatform().name("winning-decks").daemon(true).start(this::run);
        return true;
    }

    private void run() {
        Path part = file().resolveSibling(FILE + ".part");
        try {
            Files.createDirectories(part.getParent());
            fetch(part);
            update(new Progress(true, 0, 0, "Reading the decks"));
            WinningDecks archive = read(part);
            Files.move(part, file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            use(archive);
            update(new Progress(false, 0, 0, "Downloaded " + archive.decks().size() + " winning decks"));
        } catch (Exception e) {
            log.error("The archive of winning decks could not be downloaded", e);
            update(new Progress(false, 0, 0, "Failed: " + e.getMessage()));
        } finally {
            try {
                Files.deleteIfExists(part);
            } catch (IOException e) {
                log.warn("{} could not be deleted: {}", part, e.toString());
            }
        }
    }

    private void fetch(Path part) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(source).timeout(Duration.ofSeconds(60)).header("User-Agent", "vtes-app").GET().build();
        HttpResponse<InputStream> r = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
            if (r.statusCode() != 200) {
                throw new IOException("HTTP " + r.statusCode() + " from " + source.getHost());
            }
            long total = r.headers().firstValueAsLong("Content-Length").orElse(0);
            long done = 0;
            long told = 0;
            byte[] buffer = new byte[1 << 16];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                out.write(buffer, 0, n);
                done += n;
                if (done > MOST_BYTES) {
                    throw new IOException("the file is far larger than the archive is");
                }
                if (done - told >= STEP) {
                    told = done;
                    update(new Progress(true, total, done, "Downloading"));
                }
            }
        }
    }

    private void update(Progress p) {
        progress = p;
        for (Consumer<Progress> l : listeners) {
            try {
                l.accept(p);
            } catch (RuntimeException e) {
                log.debug("A page was not told of the download: {}", e.toString());
            }
        }
    }
}
