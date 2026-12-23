package com.github.enerccio.vtes.app.suggestions;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.bots.Suggestions;
import com.github.enerccio.vtes.engine.Deck;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The download of the archive of winning decks, against a local server standing in for KRCG. */
class WinningDeckArchiveTest {

    private static final CardLibrary LIBRARY = new CardLibrary("");

    @TempDir
    Path data;

    private HttpServer server;
    private volatile int status = 200;
    private volatile String body;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/twda.json", ex -> {
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private WinningDeckArchive archive() {
        Configuration c = new Configuration() {
            @Override
            public File getFolder() {
                return data.toFile();
            }
        };
        return new WinningDeckArchive(LIBRARY, c, URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/twda.json"), 10);
    }

    private static Deck deck(String name) {
        return LIBRARY.decks().stream().filter(d -> d.name().equals(name)).map(DeckOption::deck).findFirst().orElseThrow();
    }

    /** So many winners with the deck's crypt and twelve more of a card. */
    private static String winners(int n, Deck d, String card) {
        List<Integer> all = new ArrayList<>(d.crypt());
        all.addAll(d.library());
        all.addAll(Collections.nCopies(12, LIBRARY.registry().byName(card).id()));
        Map<Integer, Integer> counts = new TreeMap<>();
        all.forEach(c -> counts.merge(c, 1, Integer::sum));
        String cards = counts.entrySet().stream().map(e -> "{\"id\":" + e.getKey() + ",\"count\":" + e.getValue() + "}").collect(Collectors.joining(","));
        return "{" + java.util.stream.IntStream.range(0, n).mapToObj(i -> "\"" + i + "\":{\"name\":\"w" + i + "\",\"cards\":[" + cards + "]}").collect(Collectors.joining(",")) + "}";
    }

    private static String download(WinningDeckArchive a) throws Exception {
        CountDownLatch over = new CountDownLatch(1);
        Runnable unlisten = a.listen(p -> {
            if (!p.running()) {
                over.countDown();
            }
        });
        assertTrue(a.download());
        assertTrue(over.await(20, TimeUnit.SECONDS));
        unlisten.run();
        return a.progress().message();
    }

    @Test
    void downloadsReadsAndKeepsIt() throws Exception {
        WinningDeckArchive a = archive();
        Deck toreador = deck("v5-toreador");
        assertEquals(0, a.held().decks());
        assertNull(a.held().downloaded());
        assertEquals(Suggestions.Against.BUNDLED, a.advisor().suggest(toreador, null).compared().against());

        body = winners(12, toreador, "Telepathic Misdirection");
        assertEquals("Downloaded 12 winning decks", download(a));
        assertEquals(12, a.held().decks());
        Suggestions s = a.advisor().suggest(toreador, null);
        assertEquals(Suggestions.Against.SIMILAR, s.compared().against());
        assertEquals("Telepathic Misdirection", s.together().getFirst().card().name());
        assertEquals(12, archive().held().decks(), "the next start of the app reads the file");

        // whatever comes instead of the archive leaves it in place
        body = winners(5, toreador, "Villein");
        assertTrue(download(a).startsWith("Failed: it has 5 decks"), a.progress().message());
        body = "<html>out of order</html>";
        assertTrue(download(a).startsWith("Failed: "));
        status = 503;
        assertTrue(download(a).startsWith("Failed: HTTP 503"), a.progress().message());
        assertEquals(12, a.held().decks());
        assertEquals(12, archive().held().decks());
        assertFalse(Files.exists(data.resolve("twda.json.part")));
    }

    /** A file that can't be read is as good as none. */
    @Test
    void aBrokenFile() throws Exception {
        Files.writeString(data.resolve(WinningDeckArchive.FILE), "{\"a\":{\"cards\":[");
        assertEquals(0, archive().held().decks());
        assertFalse(archive().advisor().archive());
    }
}
