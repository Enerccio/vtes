package com.github.enerccio.vtes.app.images;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The image download, against a local server standing in for KRCG. */
class CardImagesTest {

    @Test
    void readsOnlyIdsAndUrls() throws Exception {
        String json = "[{\"id\":100236,\"_name\":\"Bonding\",\"url\":\"https://x/bonding.jpg\",\"rulings\":{\"text\":[\"a\"]},"
                + "\"i18n\":{\"fr-FR\":{\"url\":\"https://x/fr.jpg\"}}},{\"id\":5,\"name\":\"no image\"}]";
        Map<Integer, String> urls = KrcgIndex.imageUrls(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(Map.of(100236, "https://x/bonding.jpg"), urls);
    }

    @Test
    void downloadsTheMissingImages(@TempDir Path dir) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, 1, 2, 3};
        server.createContext("/data/vtes.json", ex -> {
            byte[] body = ("[{\"id\":1,\"url\":\"" + base + "/card/one.jpg\"},{\"id\":2,\"url\":\"" + base
                    + "/card/two.jpg\"},{\"id\":3,\"url\":\"" + base + "/card/gone.jpg\"}]").getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.createContext("/card/", ex -> {
            if (ex.getRequestURI().getPath().endsWith("gone.jpg")) {
                ex.sendResponseHeaders(404, -1);
            } else {
                ex.sendResponseHeaders(200, jpeg.length);
                ex.getResponseBody().write(jpeg);
            }
            ex.close();
        });
        server.start();
        try {
            Files.write(dir.resolve("2.jpg"), new byte[]{9});
            CardImages images = new CardImages(dir.toString(), null, URI.create(base + "/data/vtes.json"));
            assertEquals(List.of(1, 3, 4), images.missing(List.of(1, 2, 3, 4)));

            CountDownLatch finished = new CountDownLatch(1);
            images.listen(p -> {
                if (!p.running()) {
                    finished.countDown();
                }
            });
            assertTrue(images.download(List.of(1, 2, 3, 4)));
            assertTrue(finished.await(20, TimeUnit.SECONDS));

            CardImages.Progress p = images.progress();
            assertFalse(p.running());
            assertEquals(3, p.total());
            assertEquals(3, p.done());
            assertEquals(2, p.failed(), p.message()); // 3 is missing on the server, 4 has no URL
            assertArrayEquals(jpeg, Files.readAllBytes(images.file(1)));
            assertArrayEquals(new byte[]{9}, Files.readAllBytes(images.file(2)), "an image on disk is kept");
            assertNull(images.file(3));
            assertFalse(Files.exists(dir.resolve("3.jpg.part")));
        } finally {
            server.stop(0);
        }
    }
}
