package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.app.cards.ScriptHints;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * {@code POST /script-hint?at=<offset>} with a script: what is at that place of it ({@link ScriptHints}), for the editor of the card designer. It is no
 * Vaadin call, so an answer doesn't wait until the page has compiled and drawn the card. It reads nothing of the user's and keeps nothing.
 */
public class ScriptHintServlet extends HttpServlet {

    public static final String PATH = "/script-hint";

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebApplicationContext ctx = WebApplicationContextUtils.getRequiredWebApplicationContext(getServletContext());
        if (req.getSession(false) == null || ctx.getBean("user", User.class).getId() == null) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        answer(req, resp, ctx.getBean(ScriptHelp.class));
    }

    static void answer(HttpServletRequest req, HttpServletResponse resp, ScriptHelp help) throws IOException {
        // a character is three bytes at most, or four for two of them
        byte[] script = req.getInputStream().readNBytes(3 * ScriptHints.LONGEST + 1);
        String at = req.getParameter("at");
        if (script.length > 3 * ScriptHints.LONGEST || at == null || !at.matches("\\d{1,7}")) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        byte[] json = ScriptHints.json(help.at(new String(script, StandardCharsets.UTF_8), Integer.parseInt(at))).getBytes(StandardCharsets.UTF_8);
        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "private, no-store");
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setContentLength(json.length);
        resp.getOutputStream().write(json);
    }
}
