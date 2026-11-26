package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.marginalia.domain.security.model.User;
import com.github.enerccio.marginalia.ui.main.LoginCheckRoute;
import com.github.enerccio.marginalia.utils.UIUtils;
import com.github.enerccio.vtes.app.ui.replay.ReplayView;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The one route: the platform's login (or first user) first, then the replay view. */
@Route("/")
@Configurable(preConstruction = true)
public class Main extends LoginCheckRoute {

    @Autowired
    private User user;

    public Main() {
        showLogin();
    }

    @Override
    protected String getAppTitle() {
        return "VTES";
    }

    @Override
    protected String getAppDescription() {
        return "Vampire: The Eternal Struggle simulator";
    }

    @Override
    protected String authenticatedSessionUser() {
        return user.getId() == null ? null : user.getLogin();
    }

    @Override
    protected boolean authenticate(String userName, String password) throws Exception {
        return userService.authenticate(userName, password, clientAddress());
    }

    @Override
    protected void proceedWithLogin(String username) {
        try {
            User u = userService.findByName(username);
            user.setId(u.getId());
            user.setLogin(u.getLogin());
            user.setFullName(u.getFullName());
            sessionManager.userLoggedIn(user, VaadinSession.getCurrent());
            removeAll();
            add(new ReplayView(this::logout));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
