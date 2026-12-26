package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.ui.main.DraftsPage;
import com.github.enerccio.vtes.app.ui.main.CardsPage;
import com.github.enerccio.vtes.app.ui.main.PlayPage;
import com.github.enerccio.vtes.app.ui.main.PlayersPage;
import com.github.enerccio.vtes.app.ui.main.ReplayPage;
import com.github.enerccio.vtes.app.ui.main.StrategyPage;
import com.github.enerccio.vtes.app.ui.main.TablesPage;
import com.github.enerccio.vtes.app.ui.main.TournamentsPage;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardSets;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.RouterLink;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;

/**
 * The home page: what the app can do now (a summary of the scripted cards and the decks, the ways to /play and /replay), and for
 * administrators the administration ({@link AdminPanel}).
 */
@Configurable(preConstruction = true)
public class HomeView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(HomeView.class);

    @Autowired
    private ReplayService replays;

    @Autowired
    private AdminGuard adminGuard;

    public HomeView() {
        setWidthFull();
        setMaxWidth("1100px");
        getStyle().set("margin", "0 auto");
        addClassName("vtes-home");

        List<Ir.CardProgram> cards = replays.library().registry().cards();
        long crypt = cards.stream().filter(c -> c.traits().crypt()).count();
        List<DeckOption> decks = replays.library().decks();
        long playable = decks.stream().filter(DeckOption::playable).count();

        FlexLayout tiles = new FlexLayout(
                tile("Play", "Play a game against bots with one of the decks: the options are written on the cards, "
                        + "and only what must be decided stops the game.", new RouterLink("Sit at the table", PlayPage.class)),
                tile("Play with others", "One game with other people, each at their own computer: set up a table, send them its link, and give the other seats to bots.",
                        new RouterLink("See your tables", TablesPage.class)),
                tile("Tournaments", "Let 5 to 20 players meet in rounds and a final, by the rules of the VEKN. Bots play them in the background, and you can take a seat.",
                        new RouterLink("See the tournaments", TournamentsPage.class)),
                tile("Computer players", "Give a computer player a name, somebody who plays it and a way of playing. One played by a model remembers its games.",
                        new RouterLink("See the players", PlayersPage.class)),
                tile("Replay", "Watch bots play a game with the decks you choose, or a saved game, step by step on the table.",
                        new RouterLink("Open the replay", ReplayPage.class)),
                tile("Strategy", "Have a model work out how to play a deck, with what you tell it, and change what it plays by.",
                        new RouterLink("Open the strategies", StrategyPage.class)),
                tile("Card designer", "Make a card of your own: its text, its script and its picture, tried at a test table and in a game.",
                        new RouterLink("Open the card designer", CardsPage.class)),
                tile("Draft", "Open boosters with computer players, build a deck of the cards you take and play it against theirs. The boosters are those of the official sets, or cubes and boosters of your own.",
                        new RouterLink("See your drafts", DraftsPage.class)),
                tile("Cards", cards.size() + " cards scripted: " + crypt + " crypt, " + (cards.size() - crypt)
                        + " library. Only decks made of scripted cards can be played.", null),
                tile("Decks", playable + " of " + decks.size() + " deck lists playable (" + replays.library().decksSource()
                        + ").", null));
        tiles.setFlexWrap(FlexLayout.FlexWrap.WRAP);
        tiles.addClassName("vtes-tiles");
        tiles.setWidthFull();

        add(new H2("Vampire: The Eternal Struggle"), tiles);
        if (isAdmin()) {
            add(new AdminPanel(CardSets.cards().stream().map(CardSets.Official::id).toList()));
        }
    }

    private boolean isAdmin() {
        try {
            return adminGuard.isAdmin();
        } catch (Exception e) {
            log.warn("Could not check whether the user is an administrator", e);
            return false;
        }
    }

    private static Div tile(String title, String text, RouterLink link) {
        Div d = new Div(new H3(title), new Paragraph(text));
        if (link != null) {
            d.add(link);
        }
        d.addClassName("vtes-tile");
        return d;
    }
}
