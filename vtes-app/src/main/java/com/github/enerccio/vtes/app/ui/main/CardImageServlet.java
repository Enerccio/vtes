package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.images.CardImages;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code /card-image/<card id>.jpg}: a card's image from {@link CardImages}, for the table canvas. Only for a logged-in
 * user (the art is copyrighted, for local use only: never served to anyone who isn't signed in to this app).
 */
public class CardImageServlet extends HttpServlet {

    public static final String PATH = "/card-image/*";

    private static final Pattern NAME = Pattern.compile("/(\\d{1,9})\\.jpg");

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (req.getSession(false) == null) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        WebApplicationContext ctx = WebApplicationContextUtils.getRequiredWebApplicationContext(getServletContext());
        User user = ctx.getBean("user", User.class);
        if (user.getId() == null) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Matcher m = NAME.matcher(req.getPathInfo() == null ? "" : req.getPathInfo());
        if (!m.matches()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        Path file = ctx.getBean(CardImages.class).file(Integer.parseInt(m.group(1)));
        if (file == null) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        resp.setContentType("image/jpeg");
        resp.setContentLengthLong(Files.size(file));
        resp.setHeader("Cache-Control", "private, max-age=86400");
        Files.copy(file, resp.getOutputStream());
    }
}
