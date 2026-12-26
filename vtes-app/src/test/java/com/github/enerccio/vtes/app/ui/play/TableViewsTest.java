package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.play.LiveGame.Frame;
import com.github.enerccio.vtes.app.play.LiveGame.Look;
import com.github.enerccio.vtes.app.play.LiveGame.Shown;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.Tables.Entry;
import com.github.enerccio.vtes.app.tables.Tables.Request;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pages of a table of several people without a browser: what each of its users finds on them, and the hidden cards somebody was shown. */
class TableViewsTest {

    @TempDir
    Path data;

    /** Held here: the current page is known only weakly. */
    private UI ui;
    private AppContext context;
    private Tables tables;
    private User anna;
    private User bob;
    private User eve;

    @BeforeEach
    void start() throws Exception {
        context = new AppContext(data);
        tables = context.bean(Tables.class);
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        eve = user("eve");
        ui = new UI();
        UI.setCurrent(ui);
    }

    @AfterEach
    void stop() {
        UI.setCurrent(null);
        context.close();
    }

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna"));
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Stream<Component> all(Component of) {
        return Stream.concat(Stream.of(of), of.getChildren().flatMap(TableViewsTest::all));
    }

    private static Button button(Component of, String text) {
        return all(of).filter(Button.class::isInstance).map(Button.class::cast).filter(b -> b.isVisible() && b.getText().equals(text)).findFirst().orElse(null);
    }

    private static String text(Component of) {
        return String.join(" | ", all(of).filter(Span.class::isInstance).map(s -> ((Span) s).getText()).toList());
    }

    private static TableView page(String id) {
        TableView v = new TableView();
        v.show(id);
        return v;
    }

    private static TableView link(String token) {
        TableView v = new TableView();
        v.invited(token);
        return v;
    }

    @Test
    void fromTheLinkToTheGame() throws Exception {
        context.as(anna);
        assertNotNull(button(new NewTableView(), "Set up the table"));
        String id = tables.open(new Request("Friday", List.of(Entry.mine("bundled:v5-toreador"), Entry.free(), Entry.bot(Bot.RULES, "bundled:v5-ventrue")), false, false, new Times(4000, 60_000, 600_000)));
        String token = tables.gathering(id).token();
        assertNotNull(button(page(id), "Begin the game"));
        assertTrue(text(page(id)).contains("v5-toreador"));

        context.as(eve);
        assertTrue(text(page(id)).contains("you don\u2019t sit at it"));
        assertTrue(text(link("x".repeat(32))).contains("withdrawn"));

        context.as(bob);
        TableView v = link(token);
        assertFalse(text(v).contains("v5-toreador"), "no deck is told");
        assertNull(button(v, "Begin the game"));
        assertNotNull(button(v, "Take a seat"));
        tables.join(token);
        tables.choose(id, "bundled:v5-tremere");
        v = page(id);
        assertNotNull(button(v, "Leave"));
        assertNull(button(v, "Take off"));

        context.as(anna);
        assertNotNull(button(page(id), "Take off"));
        tables.begin(id);
        TableView mine = page(id);
        ui.add(mine);
        PlayView game = all(mine).filter(PlayView.class::isInstance).map(PlayView.class::cast).findFirst().orElseThrow();
        assertTrue(game.hasClassName("shared-game"));
        for (String b : List.of("Go on", "Wait", "Don\u2019t ask me", "Pause", "Talk", "Leave")) {
            assertNotNull(button(game, b), b);
        }
        assertTrue(text(game).contains("anna (you)") && text(game).contains("bob"), text(game));

        context.as(eve);
        assertTrue(text(page(id)).contains("you don\u2019t sit at it"));

        context.as(anna);
        tables.close(id);
        for (int i = 0; i < 500 && tables.games().isEmpty(); i++) {
            Thread.sleep(20);
        }
        ui.removeAll();
        ui.add(page(id));
        assertTrue(all(ui).anyMatch(c -> c instanceof Anchor a && a.getText().equals("Replay it")));
        assertTrue(all(new TablesView()).anyMatch(c -> c instanceof Anchor a && a.getHref().startsWith("replay?game=")));
        context.as(eve);
        assertFalse(all(new TablesView()).anyMatch(c -> c instanceof Anchor a && a.getHref().startsWith("replay?game=")));
    }

    private static Frame frame(List<Look> looks, List<Look> sights) {
        return new Frame(null, null, null, List.of(), null, false, false, 1, null, null, null, looks, sights);
    }

    @Test
    void theCardsSomebodyWasShown() {
        Look hand = new Look(3, "Bob's hand", List.of(new Shown(100199, "Blood Doll"), new Shown(100518, "Deflection")));
        Look top = new Look(5, "Bob's library", List.of(new Shown(100199, "Blood Doll")));
        LooksPanel p = new LooksPanel();
        ui.add(p);
        p.show(frame(List.of(), List.of()));
        assertFalse(p.isVisible());
        p.show(frame(List.of(hand), List.of()));
        assertTrue(p.isVisible());
        assertEquals(List.of("Blood Doll", "Deflection"), p.shown());
        p.show(frame(List.of(hand, top), List.of()));
        assertEquals(List.of("Blood Doll"), p.shown(), "the new one only");
        p.click();
        assertEquals(List.of("Blood Doll", "Blood Doll", "Deflection"), p.shown(), "all, the last first");
        p.clear();
        assertFalse(p.isVisible());
        assertEquals(Arrays.asList(), p.shown());
        p.show(frame(List.of(hand), List.of()));
        assertEquals(List.of(), p.shown(), "a game opened again shows nothing by itself");
        assertTrue(p.isVisible());
    }
}
