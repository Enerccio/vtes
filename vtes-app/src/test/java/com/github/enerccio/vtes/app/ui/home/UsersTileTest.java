package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The accounts in the administration, without a browser. */
class UsersTileTest {

    @TempDir
    Path data;

    private static User user(UserService users, String login, boolean admin) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(admin);
        return users.create(u, "a-Test-password-1");
    }

    private static Stream<Component> all(Component of) {
        return Stream.concat(Stream.of(of), of.getChildren().flatMap(UsersTileTest::all));
    }

    private static List<String> logins(UsersTile t) {
        return all(t).filter(c -> c instanceof Span s && s.hasClassName("vtes-user-login")).map(c -> ((Span) c).getText()).toList();
    }

    @Test
    void anAdministratorSeesAndDeletesAccounts() throws Exception {
        try (AppContext app = new AppContext(data)) {
            UserService users = app.bean(UserService.class);
            User anna = user(users, "anna", true);
            app.as(anna);
            User bob = user(users, "bob", false);
            user(users, "Carl", false);
            UsersTile tile = new UsersTile();
            assertEquals(List.of("anna", "bob", "Carl"), logins(tile));

            tile.remove(bob);
            assertEquals(List.of("anna", "Carl"), logins(tile));
            assertNull(users.findByName("bob"));
            tile.remove(anna);
            assertNotNull(users.findByName("anna"), "nobody deletes their own account");
        }
    }

    @Test
    void whoIsNoAdministratorSeesNobodyAndDeletesNobody() throws Exception {
        try (AppContext app = new AppContext(data)) {
            UserService users = app.bean(UserService.class);
            User anna = user(users, "anna", true);
            app.as(anna);
            User bob = user(users, "bob", false);
            User carl = user(users, "carl", false);
            UsersTile open = new UsersTile();
            assertFalse(logins(open).isEmpty());

            app.as(bob); // as when the right is taken away while the page is open
            assertTrue(logins(new UsersTile()).isEmpty());
            open.remove(carl);
            assertTrue(logins(open).isEmpty());
            assertNotNull(users.findByName("carl"));
        }
    }
}
