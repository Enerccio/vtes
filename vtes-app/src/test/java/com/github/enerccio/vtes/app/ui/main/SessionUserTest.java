package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.decks.AppContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Who a session belongs to when a page is opened in it. */
class SessionUserTest {

    @TempDir
    Path data;

    private static User user(UserService users, String login, boolean admin) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(admin);
        return users.create(u, "a-Test-password-1");
    }

    /** The session of a deleted user is over, also when a new user has the login; a renamed user stays who they are. */
    @Test
    void aSessionIsItsUsersAndNobodyElses() throws Exception {
        try (AppContext context = new AppContext(data)) {
            UserService users = context.bean(UserService.class);
            User session = context.named("user", User.class);
            User anna = user(users, "anna", true);
            context.as(anna);
            User bob = user(users, "bob", false);
            assertEquals("anna", VtesPage.login(session, users));

            User renamed = users.find(bob.getId());
            renamed.setLogin("robert");
            users.save(renamed);
            User second = user(users, "bob", false);
            User old = new User();
            old.setId(bob.getId());
            old.setLogin("bob");
            assertEquals("robert", VtesPage.login(old, users));

            users.deleteUser(users.findByName("bob"));
            assertNotEquals(second.getId(), user(users, "bob", true).getId());
            User gone = new User();
            gone.setId(second.getId());
            gone.setLogin("bob");
            assertNull(VtesPage.login(gone, users));
            assertNull(gone.getId());
            assertNull(gone.getLogin());
            assertNull(VtesPage.login(new User(), users));
        }
    }
}
