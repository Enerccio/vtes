package com.github.enerccio.vtes.app.play;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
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
