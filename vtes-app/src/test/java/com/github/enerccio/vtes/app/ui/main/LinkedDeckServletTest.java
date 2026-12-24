package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.Skeleton;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.LinkService;
import com.github.enerccio.vtes.app.decks.StoredLink;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckList;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.BeanFactory;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A deck shown by a link: to a visitor without a session, to its owner and to another user, and what is left of it when the link or the deck is gone. */
class LinkedDeckServletTest {

    private static final LinkService.Tells NOTHING = new LinkService.Tells(false, false, List.of());

    @TempDir
    static Path data;

    private static AppContext context;
    private static DeckService decks;
    private static DeckShelf shelf;
    private static LinkService links;
    private static CustomCardService customs;
    private static User anna;
    private static User bob;

    /** Who asks: null for a visitor, who has no session. */
    private User visitor;
    private final Map<String, Object> session = new HashMap<>();
    private boolean sessionBegun;

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        decks = context.bean(DeckService.class);
        shelf = context.bean(DeckShelf.class);
        links = context.bean(LinkService.class);
        customs = context.bean(CustomCardService.class);
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    @BeforeEach
    void again() {
        context.as(anna);
        visitor = null;
    }

    private static User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna"));
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static final class Answer {
        int status = 200;
        final Map<String, String> headers = new HashMap<>();
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        String body() {
            return bytes.toString(StandardCharsets.UTF_8);
        }

        /** The page without what differs from one answer to the next. */
        String plain() {
            return body().replaceAll("nonce=\"[0-9a-f]+\"", "");
        }
    }

    private Answer ask(String method, String path, String key) throws Exception {
        Answer a = new Answer();
        HttpSession s = (HttpSession) Proxy.newProxyInstance(Answer.class.getClassLoader(), new Class<?>[]{HttpSession.class}, (p, m, args) -> switch (m.getName()) {
            case "getAttribute" -> session.get((String) args[0]);
            case "setAttribute" -> session.put((String) args[0], args[1]);
            default -> null;
        });
        HttpServletRequest req = (HttpServletRequest) Proxy.newProxyInstance(Answer.class.getClassLoader(), new Class<?>[]{HttpServletRequest.class}, (p, m, args) -> switch (m.getName()) {
            case "getPathInfo" -> path;
            case "getContextPath" -> "/vtes";
            case "getParameter" -> key;
            case "getSession" -> {
                sessionBegun |= visitor == null && (args == null || (boolean) args[0]);
                yield visitor == null ? null : s;
            }
            default -> null;
        });
        HttpServletResponse resp = (HttpServletResponse) Proxy.newProxyInstance(Answer.class.getClassLoader(), new Class<?>[]{HttpServletResponse.class}, (p, m, args) -> {
            switch (m.getName()) {
                case "setHeader" -> a.headers.put((String) args[0], (String) args[1]);
                case "setContentType" -> a.headers.put("Content-Type", (String) args[0]);
                case "setStatus" -> a.status = (int) args[0];
                case "getOutputStream" -> {
                    return new ServletOutputStream() {
                        @Override
                        public void write(int b) {
                            a.bytes.write(b);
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
        LinkedDeckServlet servlet = new LinkedDeckServlet() {
            @Override
            BeanFactory app() {
                return (BeanFactory) Proxy.newProxyInstance(Answer.class.getClassLoader(), new Class<?>[]{BeanFactory.class}, (p, m, args) -> {
                    assertEquals("getBean", m.getName());
                    if ("user".equals(args[0])) {
                        return visitor;
                    }
                    return context.bean((Class<?>) args[0]);
                });
            }
        };
        if (method.equals("GET")) {
            servlet.doGet(req, resp);
        } else {
            servlet.doPost(req, resp);
        }
        return a;
    }

    private Answer get(String path) throws Exception {
        return ask("GET", path, null);
    }

    /** The app's session is that user's, and the servlet sees them. */
    private void signedIn(User u) {
        context.as(u);
        visitor = u;
        session.clear();
    }

    /** Nobody is signed in, neither for the servlet nor for the services behind it. */
    private void anonymous() {
        context.as(new User());
        visitor = null;
    }

    private static String deck(String name) throws Exception {
        String id = shelf.copy("bundled:v5-toreador").deck().getUuid();
        shelf.describe(decks.visible(id).deck(), d -> new DeckShelf.Details(name, "Somebody Else", "My <b>plan</b>", "secret tag", false));
        return id;
    }

    private void none(String path) throws Exception {
        Answer a = get(path);
        assertEquals(404, a.status, path);
        assertEquals(get("/" + "x".repeat(32)).plain(), a.plain(), path);
        assertEquals("no-referrer", a.headers.get("Referrer-Policy"));
        assertFalse(a.headers.containsKey("Content-Disposition"));
    }

    @Test
    void aVisitorSeesTheDeckAndNothingElse() throws Exception {
        String id = deck("A \"deck\" <script>alert(1)</script>");
        StoredLink link = links.create(id, null, NOTHING);
        assertTrue(link.getToken().matches("[A-Za-z0-9_-]{32}"), "192 bits");
        assertNotEquals(link.getToken(), links.create(id, null, NOTHING).getToken());
        anonymous();
        String path = "/" + link.getToken();
        Answer a = get(path);
        assertEquals(200, a.status);
        assertTrue(a.headers.get("Content-Type").startsWith("text/html"));
        assertEquals("no-referrer", a.headers.get("Referrer-Policy"));
        assertTrue(a.headers.get("X-Robots-Tag").contains("noindex"));
        assertEquals("private, no-store", a.headers.get("Cache-Control"));
        assertTrue(a.headers.get("Content-Security-Policy").startsWith("default-src 'none'; style-src 'nonce-"));
        String page = a.body();
        assertTrue(page.contains("<meta name=\"robots\" content=\"noindex") && page.contains("<meta name=\"referrer\" content=\"no-referrer\">"));
        for (String there : List.of("Catalina Vega", "Crypt (12)", "Master (14)", "Average capacity", "&lt;script&gt;", "sign in", "Legal")) {
            assertTrue(page.contains(there), there);
        }
        for (String not : List.of("<script", "anna", "Somebody Else", "plan", "secret tag", "card-image", "<form", "<img", id)) {
            assertFalse(page.contains(not), not);
        }
        Answer text = get(path + "/deck.txt");
        assertTrue(text.headers.get("Content-Type").startsWith("text/plain"));
        assertTrue(text.headers.get("Content-Disposition").startsWith("attachment;"));
        Cards read = Cards.of(DeckList.read("x", text.body().lines().toList(), shelf.known(List.of()).registry()));
        assertFalse(text.body().contains("Somebody Else") || text.body().contains("plan") || text.body().contains("anna"));
        context.as(anna);
        assertEquals(decks.visible(id).cards(), read);
        anonymous();
        assertFalse(sessionBegun, "a visitor gets no session");
        // nothing else is there, and nothing can be done
        for (String other : List.of("", "/", "/decks", path + "/", path + "/copy", path + "/deck.txt/x", path + "/../decks", "/" + id, path.toLowerCase() + "x", "/" + "%27".repeat(10))) {
            none(other);
        }
        assertEquals(404, ask("POST", path + "/copy", "x").status);
        assertEquals(404, ask("POST", path, null).status);
        assertFalse(sessionBegun);
    }

    @Test
    void theOwnerSaysWhatIsTold() throws Exception {
        String id = deck("Told");
        StoredLink link = links.create(id, null, new LinkService.Tells(true, true, List.of()));
        anonymous();
        String page = get("/" + link.getToken()).body();
        assertTrue(page.contains("by anna") && page.contains("My &lt;b&gt;plan&lt;/b&gt;"));
        assertFalse(page.contains("Somebody Else") || page.contains("secret tag"));
        assertTrue(get("/" + link.getToken() + "/deck.txt").body().contains("anna"));
        // it is the deck as it is now
        context.as(anna);
        decks.addVersion(id, decks.visible(id).cards().with(decks.visible(id).cards().library().keySet().iterator().next(), 7), null);
        int size = decks.visible(id).cards().size();
        anonymous();
        assertEquals(size, Cards.of(DeckList.read("x", get("/" + link.getToken() + "/deck.txt").body().lines().toList(), context.bean(com.github.enerccio.vtes.app.replay.CardLibrary.class).registry())).size());
    }

    @Test
    void aSignedInUserCopiesIt() throws Exception {
        String id = deck("To copy");
        StoredLink link = links.create(id, null, new LinkService.Tells(true, false, List.of()));
        Cards cards = decks.visible(id).cards();
        signedIn(bob);
        assertNull(decks.visible(id), "a link doesn't share the deck in the app");
        String page = get("/" + link.getToken()).body();
        assertTrue(page.contains("Signed in as bob") && page.contains("src=\"/vtes/card-image/"));
        Matcher m = Pattern.compile("name=\"key\" value=\"([0-9a-f]{32})\"").matcher(page);
        assertTrue(m.find());
        String copy = "/" + link.getToken() + "/copy";
        for (String key : new String[]{null, "", "0".repeat(32)}) {
            assertEquals(404, ask("POST", copy, key).status, "another site can't do it");
        }
        assertEquals(0, decks.own().size());
        Answer a = ask("POST", copy, m.group(1));
        assertEquals(303, a.status);
        DeckService.Shelved mine = decks.own().getFirst();
        assertEquals("/vtes/decks/" + mine.deck().getUuid(), a.headers.get("Location"));
        assertEquals(cards, mine.cards());
        assertEquals("To copy", mine.deck().getName());
        assertEquals("anna", mine.deck().getAuthor());
        assertNull(mine.deck().getDescription());
        assertFalse(mine.deck().isShared());
        // only the owner has to do with the links
        assertThrows(IllegalArgumentException.class, () -> links.of(id));
        assertThrows(IllegalArgumentException.class, () -> links.create(id, null, NOTHING));
        assertThrows(IllegalArgumentException.class, () -> links.revoke(id, link.getUuid()));
        // nor with those of a deck that is shared with them
        context.as(anna);
        shelf.describe(decks.visible(id).deck(), d -> new DeckShelf.Details(d.name(), null, null, null, true));
        context.as(bob);
        assertThrows(IllegalArgumentException.class, () -> links.of(id));
        // bob's own deck can't revoke anna's link either
        links.revoke(mine.deck().getUuid(), link.getUuid());
        assertEquals(200, get("/" + link.getToken()).status);
        context.as(anna);
        links.revoke(id, link.getUuid());
        context.as(bob);
        assertEquals(404, ask("POST", copy, m.group(1)).status);
    }

    @Test
    void whatIsGoneIsGoneForWhateverReason() throws Exception {
        String id = deck("Gone");
        StoredLink revoked = links.create(id, null, NOTHING);
        StoredLink expired = links.create(id, Date.from(Instant.now().plus(Duration.ofDays(1))), NOTHING);
        StoredLink kept = links.create(id, null, NOTHING);
        assertThrows(IllegalArgumentException.class, () -> links.create(id, new Date(0), NOTHING));
        anonymous();
        for (StoredLink l : List.of(revoked, expired, kept)) {
            assertEquals(200, get("/" + l.getToken()).status);
        }
        context.as(anna);
        links.revoke(id, revoked.getUuid());
        sql("UPDATE deck_links SET expires = 1000 WHERE token = '" + expired.getToken() + "'");
        assertEquals(List.of(kept.getToken(), expired.getToken()), links.of(id).stream().map(StoredLink::getToken).toList());
        assertTrue(links.of(id).getLast().expired());
        anonymous();
        none("/" + revoked.getToken());
        none("/" + revoked.getToken() + "/deck.txt");
        none("/" + expired.getToken());
        none("/" + expired.getToken() + "/deck.txt");
        assertEquals(200, get("/" + kept.getToken()).status);
        context.as(anna);
        decks.trash(id, true);
        anonymous();
        none("/" + kept.getToken());
        context.as(anna);
        decks.trash(id, false);
        anonymous();
        assertEquals(200, get("/" + kept.getToken()).status, "brought back, the link works again");
        context.as(anna);
        decks.trash(id, true);
        decks.remove(id);
        anonymous();
        none("/" + kept.getToken());
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + data.resolve("vtes.sqlite")); Statement s = c.createStatement()) {
            assertEquals(0, s.executeQuery("SELECT count(*) FROM deck_links WHERE token IN ('" + kept.getToken() + "', '" + expired.getToken() + "')").getInt(1), "purged with the deck");
        }
    }

    private static void sql(String update) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + data.resolve("vtes.sqlite")); Statement s = c.createStatement()) {
            assertEquals(1, s.executeUpdate(update));
        }
    }

    @Test
    void aCustomCardIsShownOnlyWhenItsOwnerSaysSo() throws Exception {
        int shown = published("Shown Thing");
        int hidden = published("Hidden Thing");
        context.as(bob);
        int bobs = published("Bobs Thing");
        customs.share(customs.own().stream().filter(o -> o.card().getNumber() == bobs).findFirst().orElseThrow().card().getUuid(), true);
        context.as(anna);
        CardRegistry mine = shelf.known(List.of()).registry();
        Cards c = Cards.NONE.with(mine.get(shown), 2).with(mine.get(hidden), 3).with(mine.get(bobs), 4);
        String id = decks.create("Customs", null, null, c).deck().getUuid();
        assertEquals(List.of(shown, hidden), links.ownCards(id).stream().sorted().toList());
        StoredLink none = links.create(id, null, NOTHING);
        StoredLink some = links.create(id, null, new LinkService.Tells(false, false, List.of(shown, bobs)));
        assertEquals(java.util.Set.of(shown), some.cards(), "bob's card is not anna's to show");
        for (User u : new User[]{null, bob, anna}) {
            if (u == null) {
                anonymous();
            } else {
                signedIn(u);
            }
            for (String what : List.of("", "/deck.txt")) {
                String all = get("/" + none.getToken() + what).body();
                String one = get("/" + some.getToken() + what).body();
                assertFalse(all.contains("Shown Thing") || all.contains("Hidden Thing") || all.contains("Bobs Thing"), what);
                assertTrue(one.contains("Shown Thing"), what);
                assertFalse(one.contains("Hidden Thing") || one.contains("Bobs Thing"), what);
                assertTrue(all.contains(String.valueOf(shown)) && one.contains(String.valueOf(hidden)) && one.contains(String.valueOf(bobs)), what);
            }
            assertTrue(get("/" + some.getToken()).body().contains("7 cards are not counted here"));
            assertFalse(get("/" + some.getToken()).body().contains("card-image/" + shown), "its text is there, the picture has its own rights");
        }
        // thrown away it is shown by its number, like the others
        context.as(anna);
        customs.trash(customs.own().stream().filter(o -> o.card().getNumber() == shown).findFirst().orElseThrow().card().getUuid(), true);
        anonymous();
        assertFalse(get("/" + some.getToken()).body().contains("Shown Thing"));
    }

    private static int published(String name) throws Exception {
        Own o = customs.create(name, Skeleton.values()[0]);
        customs.publish(o.card().getUuid(), null);
        return o.card().getNumber();
    }

    /** A deck has only so many links, and one that has expired still counts until it is revoked. */
    @Test
    void thereAreNotTooMany() throws Exception {
        String id = deck("Many");
        for (int i = 0; i < LinkService.MOST; i++) {
            links.create(id, null, NOTHING);
        }
        assertThrows(IllegalArgumentException.class, () -> links.create(id, null, NOTHING));
        links.revoke(id, links.of(id).getFirst().getUuid());
        links.create(id, null, NOTHING);
    }
}
