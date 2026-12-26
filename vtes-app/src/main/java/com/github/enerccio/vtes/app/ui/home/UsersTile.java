package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.ui.dialogs.UserDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The accounts, for administrators: who can log in, a new account, and for each one its login, name, password and rights ({@link UserDialog}), or its end. The platform's service asks for the
 * administrator's right at every change; the list is asked for here.
 */
@Configurable(preConstruction = true)
public class UsersTile extends Div {

    @Autowired
    private UserService users;

    @Autowired
    private AdminGuard guard;

    @Autowired
    private Localization loc;

    @Autowired
    private User user;

    private final Div list = new Div();

    public UsersTile() {
        addClassName("vtes-tile");
        setWidthFull();
        list.addClassName("vtes-users");
        Button add = new Button("Add a user", VaadinIcon.PLUS.create(), e -> edit(null));
        add.addThemeVariants(ButtonVariant.PRIMARY);
        add(new H3("Users"), new Paragraph("Who can log in. Give friends an account to play with them; they change its password with the button of a person at the top of the page. "
                + "Administrators see this administration, and may use Claude."), list, add);
        refresh();
    }

    private void refresh() {
        list.removeAll();
        try {
            guard.requireAdmin();
            List<User> all = users.findAll();
            all.stream().sorted(Comparator.comparing(User::getLogin, String.CASE_INSENSITIVE_ORDER)).forEach(u -> list.add(row(u)));
        } catch (SecurityException e) {
            list.setText("Only administrators can do this.");
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div row(User u) {
        boolean you = u.getId().equals(user.getId());
        Span login = new Span(u.getLogin());
        login.addClassName("vtes-user-login");
        String about = String.join(", ", Stream.of(u.getFullName() == null ? "" : u.getFullName(), u.isAdmin() ? "administrator" : "", you ? "you" : "",
                u.getLockedUntil() > System.currentTimeMillis() ? "locked after wrong passwords" : "").filter(s -> !s.isBlank()).toList());
        Span more = new Span(about);
        more.addClassName("vtes-user-about");
        Button edit = new Button(VaadinIcon.PENCIL.create(), e -> edit(u.getId()));
        edit.setTooltipText("Change " + u.getLogin());
        edit.setAriaLabel("Change " + u.getLogin());
        edit.addThemeVariants(ButtonVariant.TERTIARY);
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> delete(u));
        delete.setTooltipText(you ? "You can\u2019t delete your own account" : "Delete " + u.getLogin());
        delete.setAriaLabel("Delete " + u.getLogin());
        delete.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR);
        delete.setEnabled(!you);
        Div row = new Div(login, more, edit, delete);
        row.addClassName("vtes-user");
        return row;
    }

    /** @param id of the user as they are now, null for a new one */
    private void edit(Long id) {
        try {
            guard.requireAdmin();
            User of = id == null ? new User() : users.find(id);
            if (of == null || of.isDeleted()) {
                refresh();
                return;
            }
            UserDialog d = new UserDialog(of, false);
            d.setOnSave(this::refresh);
            d.create();
            d.open();
        } catch (SecurityException e) {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void delete(User u) {
        ConfirmDialog d = new ConfirmDialog("Delete the account " + u.getLogin() + "?", "They can\u2019t log in any more, and the account can\u2019t be brought back. Bots play on for them at tables "
                + "and in tournaments with other people.", "Delete", e -> remove(u));
        d.setCancelable(true);
        d.setConfirmButtonTheme("error primary");
        d.open();
    }

    /** The service refuses the last administrator. */
    void remove(User u) {
        try {
            if (!u.getId().equals(user.getId())) {
                users.deleteUser(u);
            }
        } catch (SecurityException e) {
            // the list says it
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        refresh();
    }
}
