package com.github.enerccio.vtes.app.ui.players;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.Memory;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The computer players with a name: the user's own, made and changed here, and those others share. What each remembers opens in {@link MemoryDialog}. */
@Configurable(preConstruction = true)
public class PlayersView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(PlayersView.class);

    @Autowired
    private PlayerService players;

    @Autowired
    private AIService ais;

    @Autowired
    private ClaudeAccess claude;

    private final Div own = new Div();
    private final Div shared = new Div();

    public PlayersView() {
        setWidthFull();
        addClassName("vtes-home");
        Button create = new Button("New player", VaadinIcon.PLUS.create(), e -> new PlayerDialog(null, this::load).open());
        create.addThemeVariants(ButtonVariant.PRIMARY);
        Button trash = new Button("Trash", VaadinIcon.TRASH.create(), e -> new PlayerTrashDialog(players, this::load).open());
        trash.addThemeVariants(ButtonVariant.TERTIARY);
        trash.setTooltipText("Your deleted players: bring them back, or delete them for good");
        HorizontalLayout top = new HorizontalLayout(create, trash);
        top.setWrap(true);
        Paragraph about = new Paragraph("Somebody to play against: on the Play page a seat can be given to a player of this list, with any deck. Saved games and the numbers of a deck name it."
                + " One played by a model remembers its games; a bot plays every game afresh.");
        about.setMaxWidth("50em");
        own.addClassName("player-list");
        shared.addClassName("player-list");
        add(top, about, own, shared);
        load();
    }

    private void load() {
        run("read", () -> {
            List<ComputerPlayer> mine = players.own();
            List<ComputerPlayer> others = players.shared();
            List<AI> known = ais.findAllForUser();
            own.removeAll();
            shared.removeAll();
            if (mine.isEmpty()) {
                own.add(new Span("You have no computer player yet."));
            }
            for (ComputerPlayer p : mine) {
                own.add(row(p, true, known));
            }
            if (!others.isEmpty()) {
                shared.add(new H3("Shared by others"));
            }
            for (ComputerPlayer p : others) {
                shared.add(row(p, false, known));
            }
        });
    }

    private Div row(ComputerPlayer p, boolean mine, List<AI> known) throws Exception {
        String id = p.getUuid();
        Span name = new Span(p.getName());
        name.addClassName("player-name");
        Div what = new Div(name, facts(by(p, known) + (mine ? p.isShared() ? " \u00b7 shared with every user" : "" : " \u00b7 made by " + p.getOwner().getLogin())));
        what.addClassNames("finder-card", "trash-deck");
        if (p.getManner() != null) {
            what.add(facts("\u201c" + p.getManner() + "\u201d"));
        }
        Div buttons = new Div();
        buttons.addClassName("player-buttons");
        Div row = new Div(what, buttons);
        row.addClassName("trash-row");
        if (p.getBot().model()) {
            PlayerService.Remembered r = players.memory(id);
            what.add(facts(state(r)));
            buttons.add(new Button("Memory", VaadinIcon.BOOK.create(), e -> new MemoryDialog(p, this::load).open()));
        } else {
            what.add(facts("A bot has no memory"));
        }
        if (mine) {
            Button edit = new Button("Edit", VaadinIcon.EDIT.create(), e -> new PlayerDialog(p, this::load).open());
            Button delete = new Button(VaadinIcon.TRASH.create(), e -> run("deleted", () -> {
                players.trash(id, true);
                load();
                Notification.show(p.getName() + " is in the trash.");
            }));
            delete.addThemeVariants(ButtonVariant.TERTIARY);
            delete.setTooltipText("Move to the trash");
            delete.setAriaLabel("Move " + p.getName() + " to the trash");
            buttons.add(edit, delete);
        }
        return row;
    }

    private static Span facts(String text) {
        Span s = new Span(text);
        s.addClassName("deck-facts");
        return s;
    }

    private String by(ComputerPlayer p, List<AI> known) {
        return switch (p.getBot()) {
            case LOCAL -> known.stream().filter(a -> a.getUuid().equals(p.getAi())).findFirst().map(a -> "Played by the AI " + a.getName())
                    .orElse("Played by an AI that is not there for you: you choose one of yours for the game");
            case CLAUDE -> "Played by " + Bot.CLAUDE.label() + (claude.allowed() ? "" : ", which only administrators can use");
            default -> "Played by the " + p.getBot().label().toLowerCase(java.util.Locale.ROOT);
        };
    }

    static String state(PlayerService.Remembered r) {
        Memory m = r.memory();
        String what = m.text().isEmpty() ? "Remembers nothing yet of its games with you" : "Memory of its games with you: " + m.text().length() + " characters, " + from(m.versions().getFirst());
        return what + (r.learning() ? "" : " \u00b7 learning is off");
    }

    /** Where a version came from, for people. */
    static String from(Memory.Version v) {
        return switch (v.by()) {
            case GAME -> "written after a game";
            case PERSON -> "changed by you";
            case CLEARED -> "cleared by you";
        } + ", " + time(Instant.ofEpochMilli(v.at()));
    }

    static String time(Instant at) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(at);
    }

    interface Work {
        void run() throws Exception;
    }

    /** Does something with a player, and says what is wrong when it can't be done. */
    static boolean run(String what, Work work) {
        try {
            work.run();
            return true;
        } catch (IllegalArgumentException | IllegalStateException e) {
            Notification.show(e.getMessage(), 6000, Notification.Position.MIDDLE);
        } catch (Exception e) {
            log.error("A computer player could not be {}", what, e);
            Notification.show("The player could not be " + what + ": " + e.getMessage(), 6000, Notification.Position.MIDDLE);
        }
        return false;
    }
}
