package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.LinkService;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code /linked/<token>}: the deck of a link ({@link LinkService}) for anyone who has it, signed in or not; {@code /linked/<token>/deck.txt} is its list as text,
 * and a POST to {@code /linked/<token>/copy} copies it to the decks of a signed-in user.
 * <p>
 * The one page of the app that needs no login. It is a plain page, no Vaadin one: a visitor gets no session and no script, and nothing here starts work that
 * takes longer than counting a deck. It serves no card images; a signed-in user's browser gets them from {@link CardImageServlet}, by its rules. Whatever
 * is the matter with a link, the answer is the same. The token is in the address, so nothing may keep or pass on the address: no cache, no referrer, no search engine.
 */
public class LinkedDeckServlet extends HttpServlet {

    public static final String PATH = "/linked/*";

    private static final Logger log = LoggerFactory.getLogger(LinkedDeckServlet.class);

    private static final Pattern ADDRESS = Pattern.compile("/([^/]{1,100})(/deck\\.txt|/copy)?");
    /** In the session of a signed-in user: what a form of theirs has to bring along, so that no other site copies a deck in their name. */
    private static final String FORM_KEY = LinkedDeckServlet.class.getName() + ".form";

    private final SecureRandom random = new SecureRandom();

    /** What is asked of the servlet, and what of the app answers it. */
    record Asked(LinkService links, User user, String token, String what) {
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Asked a = asked(req);
        String nonce = secret();
        headers(resp, nonce);
        try {
            LinkService.Linked deck = a == null || "/copy".equals(a.what) ? null : a.links.open(a.token);
            if (deck == null) {
                none(resp, nonce);
            } else if (a.what == null) {
                String key = null;
                if (a.user != null) {
                    HttpSession session = req.getSession();
                    key = (String) session.getAttribute(FORM_KEY);
                    if (key == null) {
                        key = secret();
                        session.setAttribute(FORM_KEY, key);
                    }
                }
                write(resp, "text/html", LinkedDeckPage.of(deck, a.token, req.getContextPath(), nonce, a.user == null ? null : a.user.getLogin(), key));
            } else {
                String name = deck.name().replaceAll("[^\\p{L}\\p{N} .,&()'_-]", "_") + ".txt";
                resp.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20"));
                write(resp, "text/plain", deck.cards().text(deck.name(), deck.author(), deck.about(), deck.known()));
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            failed(resp, e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Asked a = asked(req);
        String nonce = secret();
        headers(resp, nonce);
        try {
            if (a == null || !"/copy".equals(a.what) || a.user == null || !same((String) req.getSession().getAttribute(FORM_KEY), req.getParameter("key"))) {
                none(resp, nonce);
                return;
            }
            DeckService.Shelved copy = a.links.copy(a.token);
            if (copy == null) {
                none(resp, nonce);
                return;
            }
            resp.setStatus(HttpServletResponse.SC_SEE_OTHER);
            resp.setHeader("Location", req.getContextPath() + "/decks/" + copy.deck().getUuid());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            failed(resp, e);
        }
    }

    private Asked asked(HttpServletRequest req) {
        Matcher m = ADDRESS.matcher(req.getPathInfo() == null ? "" : req.getPathInfo());
        if (!m.matches()) {
            return null;
        }
        User user = req.getSession(false) == null ? null : app().getBean("user", User.class); // asking for it would begin a session
        return new Asked(app().getBean(LinkService.class), user == null || user.getId() == null ? null : user, m.group(1), m.group(2));
    }

    BeanFactory app() {
        return WebApplicationContextUtils.getRequiredWebApplicationContext(getServletContext());
    }

    /** The answer to every address that shows no deck. */
    private static void none(HttpServletResponse resp, String nonce) throws IOException {
        resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
        write(resp, "text/html", LinkedDeckPage.none(nonce));
    }

    private static void failed(HttpServletResponse resp, Exception e) throws IOException {
        log.error("The deck of a link could not be shown", e); // without the address: it has the token
        resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        write(resp, "text/plain", "The deck could not be shown.");
    }

    static void headers(HttpServletResponse resp, String nonce) {
        resp.setHeader("Referrer-Policy", "no-referrer");
        resp.setHeader("X-Robots-Tag", "noindex, nofollow, noarchive");
        resp.setHeader("Cache-Control", "private, no-store");
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Content-Security-Policy", "default-src 'none'; style-src 'nonce-" + nonce + "'; img-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'");
    }

    private static void write(HttpServletResponse resp, String type, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        resp.setContentType(type + ";charset=UTF-8");
        resp.setContentLength(bytes.length);
        resp.getOutputStream().write(bytes);
    }

    private String secret() {
        byte[] b = new byte[16];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    private static boolean same(String a, String b) {
        return a != null && b != null && MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
