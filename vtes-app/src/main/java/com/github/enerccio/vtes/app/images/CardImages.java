package com.github.enerccio.vtes.app.images;

import com.github.enerccio.llm.commons.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The card images on disk ({@code <id>.jpg}, the layout of the repository's {@code data/images}) and their download from
 * KRCG. The art is copyrighted: it is fetched for local use only, never bundled in the app, and served only to logged-in
 * users ({@code CardImageServlet}). The folder is {@code images} in the app's data folder, or the one named by the
 * setting {@code vtes.images} ({@code mvn jetty:run} points it at the repository's {@code data/images}).
 *
 * <p>One download runs at a time, in a background thread; listeners hear its progress (from that thread).
 */
public class CardImages {

    private static final Logger log = LoggerFactory.getLogger(CardImages.class);

    public static final URI KRCG_DATA = URI.create("https://static.krcg.org/data/vtes.json");

    /** A download: {@code done} counts the cards handled so far, of which {@code failed} could not be fetched. */
    public record Progress(boolean running, int total, int done, int failed, String message) {
    }

    private final String override;
    private final Configuration configuration;
    private final URI data;
    private final HttpClient http;
    private final List<Consumer<Progress>> listeners = new CopyOnWriteArrayList<>();
    private volatile Path folder;
    private volatile Progress progress = new Progress(false, 0, 0, 0, null);

    /** @param override a folder for the images; blank for {@code images} in the app's data folder */
    public CardImages(String override, Configuration configuration) {
        this(override, configuration, KRCG_DATA);
    }

    CardImages(String override, Configuration configuration, URI data) {
        this.override = override;
        this.configuration = configuration;
        this.data = data;
        this.http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20)).build();
    }

    public Path folder() {
        if (folder == null) {
            Path f = override == null || override.isBlank()
                    ? configuration.getFolder().toPath().resolve("images") : Path.of(override);
            folder = f.toAbsolutePath().normalize();
        }
        return folder;
    }

    /** The image of a card, or null when it isn't on disk. */
    public Path file(int cardId) {
        Path f = folder().resolve(cardId + ".jpg");
        return Files.isRegularFile(f) ? f : null;
    }

    public List<Integer> missing(Collection<Integer> cardIds) {
        return cardIds.stream().filter(id -> file(id) == null).sorted().toList();
    }

    public Progress progress() {
        return progress;
    }

    /** Listens to downloads; returns what removes the listener. */
    public Runnable listen(Consumer<Progress> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /**
     * Starts downloading the images of these cards that are not on disk yet: KRCG's card data first (it names each
     * card's image), then each image. False if a download is already running.
     */
    public synchronized boolean download(Collection<Integer> cardIds) {
        if (progress.running()) {
            return false;
        }
        List<Integer> todo = missing(cardIds);
        update(new Progress(true, todo.size(), 0, 0, "Reading the card list from KRCG"));
        Thread t = new Thread(() -> run(todo), "card-images");
        t.setDaemon(true);
        t.start();
        return true;
    }

    private void run(List<Integer> todo) {
        int done = 0;
        int failed = 0;
        try {
            Files.createDirectories(folder());
            Map<Integer, String> urls = todo.isEmpty() ? Map.of() : fetchUrls();
            for (int id : todo) {
                String url = urls.get(id);
                if (url == null || !fetch(id, url)) {
                    failed++;
                }
                done++;
                update(new Progress(true, todo.size(), done, failed, "Downloading images"));
            }
            update(new Progress(false, todo.size(), done, failed, failed == 0
                    ? "Downloaded " + done + " images" : "Downloaded " + (done - failed) + " images, " + failed + " failed"));
        } catch (Exception e) {
            log.error("The card image download failed", e);
            update(new Progress(false, todo.size(), done, failed + todo.size() - done, "Failed: " + e.getMessage()));
        }
    }

    private Map<Integer, String> fetchUrls() throws IOException, InterruptedException {
        HttpResponse<InputStream> r = http.send(request(data), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = r.body()) {
            if (r.statusCode() != 200) {
                throw new IOException("KRCG card data: HTTP " + r.statusCode());
            }
            return KrcgIndex.imageUrls(in);
        }
    }

    private boolean fetch(int id, String url) {
        Path part = folder().resolve(id + ".jpg.part");
        try {
            HttpResponse<Path> r = http.send(request(URI.create(url)), HttpResponse.BodyHandlers.ofFile(part));
            if (r.statusCode() != 200) {
                log.warn("Image of card {}: HTTP {} from {}", id, r.statusCode(), url);
                Files.deleteIfExists(part);
                return false;
            }
            Files.move(part, folder().resolve(id + ".jpg"), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (Exception e) {
            log.warn("Image of card {} from {} failed: {}", id, url, e.toString());
            try {
                Files.deleteIfExists(part);
            } catch (IOException ignored) {
                // nothing more to clean
            }
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return false;
        }
    }

    private static HttpRequest request(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).header("User-Agent", "vtes-app").GET().build();
    }

    private void update(Progress p) {
        progress = p;
        for (Consumer<Progress> l : listeners) {
            try {
                l.accept(p);
            } catch (RuntimeException e) {
                log.warn("A card image listener failed", e);
            }
        }
    }
}
