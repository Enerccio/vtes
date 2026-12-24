package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.UpdateService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The update on the home page, with the files the watcher on the server writes (tools/update-watcher/watch.sh) written by the test. */
class UpdateTileTest {

    private static final String NEWEST = "0123456789abcdef0123456789abcdef01234567";

    @TempDir
    Path data;

    @BeforeEach
    void page() {
        UI.setCurrent(new UI());
    }

    @AfterEach
    void noPage() {
        UI.setCurrent(null);
    }

    private static User user(AppContext app, String login, boolean admin) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(admin);
        return app.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private void watcherWrote(String state, long secondsAgo, String... more) throws Exception {
        long then = System.currentTimeMillis() / 1000 - secondsAgo;
        Files.createDirectories(data.resolve("update"));
        Files.writeString(data.resolve("update/status.properties"), String.join("\n", "state=" + state, "branch=master", "upstream=origin/master",
                "local=" + NEWEST, "remote=" + NEWEST, "fetchFailed=0", "checked=" + then, String.join("\n", more), ""));
    }

    private static Stream<Component> all(Component c) {
        return Stream.concat(Stream.of(c), c.getChildren().flatMap(UpdateTileTest::all));
    }

    private static String text(Component c) {
        return all(c).filter(x -> x instanceof Span && x.isVisible()).map(x -> ((Span) x).getText()).collect(Collectors.joining("\n"));
    }

    private static Button update(Component c) {
        return all(c).filter(x -> x instanceof Button b && b.getText().startsWith("Update")).map(x -> (Button) x).findFirst().orElseThrow();
    }

    @Test
    void withoutAWatcherThereIsNoTile() throws Exception {
        try (AppContext app = new AppContext(data)) {
            app.as(user(app, "anna", true));
            assertFalse(new UpdateTile().isVisible());
        }
    }

    @Test
    void anAdministratorSeesTheNewestCommitAndHowTheLastUpdateEnded() throws Exception {
        try (AppContext app = new AppContext(data)) {
            app.as(user(app, "anna", true));
            watcherWrote("idle", 60);
            UpdateTile tile = new UpdateTile();
            assertTrue(tile.isVisible());
            assertTrue(text(tile).contains("0123456"), text(tile));
            assertTrue(update(tile).isEnabled());

            watcherWrote("idle", 60, "lastRun=1798000000", "lastResult=failed");
            assertTrue(text(new UpdateTile()).contains("failed"), text(new UpdateTile()));

            app.bean(UpdateService.class).requestUpdate();
            assertTrue(Files.readString(data.resolve("update/request")).startsWith("anna "));
            assertFalse(update(new UpdateTile()).isEnabled(), "asked for already");

            Files.delete(data.resolve("update/request"));
            watcherWrote("running", 60);
            tile = new UpdateTile();
            assertTrue(text(tile).contains("running"), text(tile));
            assertFalse(update(tile).isEnabled());

            // no status for two hours: the watcher has stopped, and the tile says so
            watcherWrote("idle", 7200);
            tile = new UpdateTile();
            assertTrue(tile.isVisible());
            assertFalse(update(tile).isEnabled());
            assertThrows(IllegalStateException.class, () -> app.bean(UpdateService.class).requestUpdate());
        }
    }

    @Test
    void nobodyElseCanAskForIt() throws Exception {
        try (AppContext app = new AppContext(data)) {
            app.as(user(app, "anna", true));
            User bob = user(app, "bob", false);
            watcherWrote("idle", 60);
            app.as(bob);
            assertFalse(new UpdateTile().isVisible());
            assertThrows(SecurityException.class, () -> app.bean(UpdateService.class).requestUpdate());
            assertThrows(SecurityException.class, () -> app.bean(UpdateService.class).readLog(100));
            assertEquals(1, Files.list(data.resolve("update")).count());
        }
    }
}
