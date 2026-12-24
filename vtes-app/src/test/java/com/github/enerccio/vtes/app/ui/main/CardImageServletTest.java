package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.cards.CustomCardImages.Picture;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the pictures of custom cards are sent: kept by the browser under an address of their own only, and never told of when the user may not see them. */
class CardImageServletTest {

    private static final Picture PICTURE = new Picture("abc", new byte[]{1, 2, 3});

    private static final class Answer {
        int status = 200;
        final Map<String, String> headers = new HashMap<>();
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
    }

    private static Answer ask(String version, String ifNoneMatch, String key, Picture picture) throws IOException {
        Answer a = new Answer();
        HttpServletRequest req = (HttpServletRequest) Proxy.newProxyInstance(Answer.class.getClassLoader(), new Class<?>[]{HttpServletRequest.class}, (p, m, args) -> switch (m.getName()) {
            case "getParameter" -> version;
            case "getHeader" -> ifNoneMatch;
            default -> null;
        });
        HttpServletResponse resp = (HttpServletResponse) Proxy.newProxyInstance(Answer.class.getClassLoader(), new Class<?>[]{HttpServletResponse.class}, (p, m, args) -> {
            switch (m.getName()) {
                case "setHeader" -> a.headers.put((String) args[0], (String) args[1]);
                case "setStatus", "sendError" -> a.status = (int) args[0];
                case "getOutputStream" -> {
                    return new ServletOutputStream() {
                        @Override
                        public void write(int b) {
                            a.body.write(b);
                        }

                        @Override
                        public boolean isReady() {
                            return true;
                        }

                        @Override
                        public void setWriteListener(WriteListener l) {
                        }
                    };
                }
                default -> {
                }
            }
            return null;
        });
        CardImageServlet.custom(req, resp, () -> key, () -> picture);
        return a;
    }

    @Test
    void theAddressWithTheVersionIsKept() throws IOException {
        Answer a = ask("abc", null, "abc", PICTURE);
        assertEquals(200, a.status);
        assertEquals(3, a.body.size());
        assertTrue(a.headers.get("Cache-Control").contains("immutable") && a.headers.get("Cache-Control").startsWith("private"));
        assertEquals("Cookie", a.headers.get("Vary"));
        // an old address gives the picture of today, which is not kept under it
        assertEquals("private, no-cache", ask("old", null, "abc", PICTURE).headers.get("Cache-Control"));
        assertEquals("private, no-cache", ask(null, null, "abc", PICTURE).headers.get("Cache-Control"));
    }

    @Test
    void anUnchangedPictureIsNotSentAgain() throws IOException {
        Answer a = ask(null, "\"abc\"", "abc", null);
        assertEquals(304, a.status);
        assertEquals(0, a.body.size());
        assertEquals(3, ask(null, "\"old\"", "abc", PICTURE).body.size());
    }

    @Test
    void whatTheUserMayNotSeeIsNotThere() throws IOException {
        Answer a = ask("abc", "\"abc\"", null, PICTURE);
        assertEquals(404, a.status);
        assertNull(a.headers.get("ETag"));
        assertFalse(a.body.size() > 0);
    }
}
