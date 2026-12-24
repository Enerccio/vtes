package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.images.CardImages;
import com.github.enerccio.vtes.engine.CardRegistry;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code /card-image/<card id>.jpg}: a card's image, for the table canvas and the deck pages: an official card's from {@link CardImages}, a
 * custom one's from {@link CustomCardImages}, which only those see who may use the card. {@code /card-image/draft/<uuid>.jpg} is the draft of a
 * custom card, {@code /card-image/played/<key>.jpg} a card as a saved game has it, of which only the page that shows the game knows the address, {@code /card-image/art/<uuid>.jpg} the whole of its art, both for its owner alone, {@code
 * /card-image/symbol/<uuid>.png} the symbol of a set for those who may see the set. Only for a logged-in user (the art is copyrighted, for local use only: never served to anyone who isn't signed in to this app).
 */
public class CardImageServlet extends HttpServlet {

    public static final String PATH = "/card-image/*";

    private static final Logger log = LoggerFactory.getLogger(CardImageServlet.class);

    private static final Pattern NAME = Pattern.compile("/(\\d{1,9})\\.jpg");
    private static final Pattern ART = Pattern.compile("/art/([0-9a-fA-F-]{36})\\.jpg");
    private static final Pattern PLAYED = Pattern.compile("/played/([0-9a-f]{24})\\.jpg");
    private static final Pattern SYMBOL = Pattern.compile("/symbol/([0-9a-fA-F-]{36})\\.png");
    private static final Pattern DRAFT = Pattern.compile("/draft/([0-9a-fA-F-]{36})\\.jpg");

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
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        Matcher m = NAME.matcher(path);
        Matcher draft = DRAFT.matcher(path);
        Matcher art = ART.matcher(path);
        Matcher played = PLAYED.matcher(path);
        Matcher symbol = SYMBOL.matcher(path);
        CustomCardImages custom = ctx.getBean(CustomCardImages.class);
        if (draft.matches()) {
            String uuid = draft.group(1);
            custom(req, resp, () -> custom.draftKey(uuid), () -> custom.draft(uuid));
        } else if (art.matches()) {
            String uuid = art.group(1);
            custom(req, resp, () -> custom.artKey(uuid), () -> new CustomCardImages.Picture(custom.artKey(uuid), custom.art(uuid)));
        } else if (symbol.matches()) {
            CustomCardImages.Picture[] found = new CustomCardImages.Picture[1];
            custom(req, resp, () -> {
                found[0] = custom.symbolOf(symbol.group(1));
                return found[0] == null ? null : found[0].key();
            }, () -> found[0]);
        } else if (played.matches()) {
            String key = played.group(1);
            custom(req, resp, () -> key, () -> custom.played(key));
        } else if (!m.matches()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
        } else if (CardRegistry.custom(Integer.parseInt(m.group(1)))) {
            int number = Integer.parseInt(m.group(1));
            custom(req, resp, () -> custom.key(user, number), () -> custom.picture(user, number));
        } else {
            official(resp, ctx.getBean(CardImages.class).file(Integer.parseInt(m.group(1))));
        }
    }

    private static void official(HttpServletResponse resp, Path file) throws IOException {
        if (file == null) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        resp.setContentType("image/jpeg");
        resp.setContentLengthLong(Files.size(file));
        resp.setHeader("Cache-Control", "private, max-age=86400");
        Files.copy(file, resp.getOutputStream());
    }

    interface Asked<T> {
        T get() throws Exception;
    }

    /**
     * A picture that changes: under its own address ({@code ?v=<key>}) a browser keeps it, under the plain one it asks each time whether it is still
     * the same. Whether the user may see it is asked first, and a card they may not see is as one that isn't there.
     */
    static void custom(HttpServletRequest req, HttpServletResponse resp, Asked<String> key, Asked<CustomCardImages.Picture> picture) throws IOException {
        try {
            String is = key.get();
            String tag = "\"" + is + "\"";
            if (is != null && tag.equals(req.getHeader("If-None-Match"))) {
                headers(resp, tag, false);
                resp.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
                return;
            }
            CustomCardImages.Picture p = is == null ? null : picture.get();
            if (p == null) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            headers(resp, "\"" + p.key() + "\"", p.key().equals(req.getParameter("v")));
            resp.setContentType(p.jpeg()[0] == (byte) 0x89 ? "image/png" : "image/jpeg");
            resp.setContentLength(p.jpeg().length);
            resp.getOutputStream().write(p.jpeg());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            log.error("The picture of a custom card could not be made ({})", req.getPathInfo(), e);
            resp.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    private static void headers(HttpServletResponse resp, String tag, boolean forever) {
        resp.setHeader("ETag", tag);
        resp.setHeader("Vary", "Cookie"); // another user of the same browser asks anew
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Cache-Control", forever ? "private, max-age=31536000, immutable" : "private, no-cache");
    }
}
