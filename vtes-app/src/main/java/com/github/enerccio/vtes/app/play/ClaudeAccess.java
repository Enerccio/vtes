package com.github.enerccio.vtes.app.play;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/** Who may use Claude: it is asked through the program on the server, on the login of whoever runs it, so only administrators may. */
public class ClaudeAccess {

    private static final Logger log = LoggerFactory.getLogger(ClaudeAccess.class);

    /** The reason, for people. */
    public static final String WHY = "Claude runs on the login of whoever runs this server, so only administrators can use it.";

    @Autowired
    private AdminGuard guard;

    @Autowired
    private UserService users;

    /** Whether the current user may use Claude. */
    public boolean allowed() {
        try {
            return guard.isAdmin();
        } catch (Exception e) {
            log.error("Whether the user is an administrator could not be read", e);
            return false;
        }
    }

    /**
     * Claude, for the game of a user who began it, whoever is at the page now.
     *
     * @throws SecurityException when they may not use it any more
     */
    public Models models(Long user) {
        try {
            User u = users.find(user);
            if (u != null && !u.isDeleted() && u.isAdmin()) {
                return Models.CLAUDE;
            }
        } catch (Exception e) {
            log.error("Whether a user is an administrator could not be read", e);
        }
        throw new SecurityException(WHY);
    }

    /**
     * Claude, for the current user.
     *
     * @throws SecurityException when they may not use it
     */
    public Models models() {
        if (!allowed()) {
            throw new SecurityException(WHY);
        }
        return Models.CLAUDE;
    }
}
