package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.ui.components.RunCorner;
import com.github.enerccio.llm.commons.ui.dialogs.UserDialog;
import com.github.enerccio.llm.commons.ui.main.LoginCheckRoute;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.llm.commons.utils.BuildInfo;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Map;

/**
 * A page of the app behind the platform's login (or the first user's dialog): once someone is logged in, the header
 * (the app's name, the pages, who is logged in and their account, log out) and the page's own content under it. A reload or another page
 * in the same session skips the login. An open dialog is a step of the browser: Back closes it. A content that is a
 * {@link PageHistory.View} has steps of its own. The user's long work (trials of decks) is in the corner of every page.
 */
@Configurable(preConstruction = true)
public abstract class VtesPage extends LoginCheckRoute {

    @Autowired
    protected User user;

    protected VtesPage() {
        showLogin();
    }

    /** The page under the header, made once the user is logged in. */
    protected abstract Component content();

    @Override
    protected String getAppTitle() {
        return "VTES";
    }

    @Override
    protected String getAppDescription() {
        return "Vampire: The Eternal Struggle simulator";
    }

    @Override
    protected String getAppAdditionalInformation() {
        return BuildInfo.current().getNamedShortText();
    }

    @Override
    protected String authenticatedSessionUser() {
        try {
            return login(user, userService);
        } catch (Exception e) {
            throw new IllegalStateException("The user of the session could not be read", e);
        }
    }

    /**
     * What the user of a session is called now, null when nobody is logged in or the user was deleted, which ends the session's login. A
     * login can belong to another user by now, so the user is found by the id.
     */
    static String login(User session, UserService users) throws Exception {
        User is = session.getId() == null ? null : users.find(session.getId());
        if (is == null || is.isDeleted()) {
            session.setId(null);
            session.setLogin(null);
            return null;
        }
        return is.getLogin();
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
            Component content = content();
            if (content instanceof HasSize sized) {
                // the space under the header, not the page's full height (which would push the page down by the header)
                sized.setHeight(null);
                sized.setMinHeight("0");
            }
            VerticalLayout page = new VerticalLayout(header(), content);
            page.setSizeFull();
            page.setPadding(false);
            page.setSpacing(false);
            page.expand(content);
            add(page, new RunCorner());
            PageHistory.of(UI.getCurrent()).start(content instanceof PageHistory.View view ? view : new OnePlace(), content);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** A page that is always at the address it was opened with. */
    private static final class OnePlace implements PageHistory.View {
        private Map<String, String> at = Map.of();

        @Override
        public Map<String, String> location() {
            return at;
        }

        @Override
        public void show(Map<String, String> location) {
            at = location;
        }
    }

    private Component header() {
        Span title = new Span("VTES");
        title.addClassName("vtes-title");
        RouterLink home = new RouterLink("Home", Main.class);
        RouterLink decks = new RouterLink("Decks", DecksPage.class);
        RouterLink collection = new RouterLink("Collection", CollectionPage.class);
        RouterLink cards = new RouterLink("Card designer", CardsPage.class);
        RouterLink draft = new RouterLink("Draft", ProductsPage.class);
        RouterLink play = new RouterLink("Play", PlayPage.class);
        RouterLink players = new RouterLink("Computer players", PlayersPage.class);
        RouterLink replay = new RouterLink("Replay", ReplayPage.class);
        RouterLink strategy = new RouterLink("Strategy", StrategyPage.class);
        home.setHighlightCondition((link, event) -> event.getLocation().getPath().isEmpty());
        HorizontalLayout nav = new HorizontalLayout(title, home, decks, collection, cards, draft, play, players, replay, strategy);
        nav.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        nav.addClassName("vtes-nav");
        Span who = new Span(user.getFullName() == null || user.getFullName().isBlank() ? user.getLogin() : user.getFullName());
        who.addClassName("vtes-who");
        Button account = new Button(who, e -> account());
        account.setIcon(VaadinIcon.USER.create());
        account.addThemeVariants(ButtonVariant.TERTIARY);
        account.setTooltipText("Your account: name and password");
        account.setAriaLabel("Your account");
        Button exit = new Button("Log out", VaadinIcon.SIGN_OUT.create(), e -> logout());
        exit.addThemeVariants(ButtonVariant.TERTIARY);
        HorizontalLayout header = new HorizontalLayout(nav, account, exit);
        header.setWidthFull();
        header.expand(nav);
        header.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        header.addClassName("vtes-header");
        return header;
    }

    /** The user changes their own name or password, with the password they have. */
    private void account() {
        try {
            UserDialog d = new UserDialog(userService.find(user.getId()), true);
            d.setSelfEdit(true);
            d.create();
            d.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
