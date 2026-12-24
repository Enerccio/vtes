package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.app.cards.ScriptHints;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the editor's hints answer to any request. */
class ScriptHintServletTest {

    private static final ScriptHelp HELP = new ScriptHelp(new CardLibrary(null));

    /** The JSON of the answer, or the status of a refusal. */
    private static String ask(String at, String script) throws IOException {
        ByteArrayInputStream in = new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8));
        ServletInputStream body = new ServletInputStream() {
            public int read() {
                return in.read();
            }

            public boolean isFinished() {
                return in.available() == 0;
            }

            public boolean isReady() {
                return true;
            }

            public void setReadListener(ReadListener l) {
            }
        };
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ServletOutputStream sent = new ServletOutputStream() {
            public void write(int b) {
                out.write(b);
            }

            public boolean isReady() {
                return true;
            }

            public void setWriteListener(WriteListener l) {
            }
        };
        int[] refused = {0};
        ClassLoader loader = ScriptHintServletTest.class.getClassLoader();
        HttpServletRequest req = (HttpServletRequest) Proxy.newProxyInstance(loader, new Class<?>[]{HttpServletRequest.class}, (p, m, a) -> switch (m.getName()) {
            case "getInputStream" -> body;
            case "getParameter" -> at;
            default -> throw new UnsupportedOperationException(m.getName());
        });
        HttpServletResponse resp = (HttpServletResponse) Proxy.newProxyInstance(loader, new Class<?>[]{HttpServletResponse.class}, (p, m, a) -> {
            if (m.getName().equals("sendError")) {
                refused[0] = (int) a[0];
            }
            return m.getName().equals("getOutputStream") ? sent : null;
        });
        ScriptHintServlet.answer(req, resp, HELP);
        return refused[0] != 0 ? refused[0] + "" : out.toString(StandardCharsets.UTF_8);
    }

    @Test
    void itAnswersOrRefuses() throws IOException {
        String script = "card 1 \"X\" { static if in_phase(";
        assertTrue(ask(script.length() + "", script).contains("in_phase"));
        for (String at : new String[]{null, "", "-1", "x", "1.5", "99999999999"}) {
            assertEquals("400", ask(at, script), at);
        }
        assertEquals("400", ask("1", "x".repeat(3 * ScriptHints.LONGEST + 1)));
        // a place past the end, nothing at all, and what is no script are answered like any other
        assertTrue(ask("9999999", script).startsWith("{"));
        assertTrue(ask("0", "").startsWith("{"));
        assertTrue(ask("5", "\"\"\"\u0000{{{)))").startsWith("{"));
    }
}
