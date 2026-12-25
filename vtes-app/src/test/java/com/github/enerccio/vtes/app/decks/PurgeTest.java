package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.vtes.app.assistant.TalkService;
import com.github.enerccio.vtes.app.cards.CustomCard;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.Skeleton;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.products.Contents;
import com.github.enerccio.vtes.app.products.ProductService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A user who is deleted for good takes everything of theirs along, and nothing of anybody else's. */
class PurgeTest {

    @TempDir
    Path data;

    private AppContext app;
    private DeckService decks;

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna"));
        return app.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private record Made(String deck, String player) {
    }

    /** One of everything a user can have. */
    private Made make(String who) throws Exception {
        CustomCardService cards = app.bean(CustomCardService.class);
        CustomCard card = cards.create("Card of " + who, Skeleton.ACTION).card();
        cards.publish(card.getUuid(), null);
        cards.share(card.getUuid(), true);
        String deck = app.bean(DeckShelf.class).copy("bundled:v5-toreador").deck().getUuid();
        Cards c = decks.visible(deck).cards();
        Map<Integer, Integer> library = new TreeMap<>(c.library());
        library.put(card.getNumber(), 1);
        decks.addVersion(deck, new Cards(c.crypt(), library, List.of()), "second");
        decks.describe(deck, "Deck of " + who, null, null, null, true);
        app.bean(LinkService.class).create(deck, null, new LinkService.Tells(true, true, List.of(card.getNumber())));
        app.bean(CollectionService.class).set(c);
        String player = app.bean(PlayerService.class).create(new PlayerService.Sheet("Player of " + who, Bot.CLAUDE, null, null, true)).getUuid();
        app.bean(ProductService.class).create("Cube of " + who, null, Contents.of(ProductPlan.cube(Map.of(card.getNumber(), 2), 11)));
        return new Made(deck, player);
    }

    /** A test and a conversation about a deck, and memories of a player. */
    private void use(Made of) throws Exception {
        Trials trials = app.bean(Trials.class);
        trials.start(new Trials.Request(of.deck, null, null, Set.of(Trials.Field.PRECONS), 1, DeckTrial.Bot.RULES)).over().get(60, TimeUnit.SECONDS);
        app.bean(TalkService.class).begin(of.deck);
        app.bean(PlayerService.class).write(of.player, 0, "- a line");
    }

    private Map<String, Integer> rows() throws Exception {
        Map<String, Integer> out = new LinkedHashMap<>();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + data.resolve("vtes.sqlite")); Statement s = c.createStatement()) {
            for (String t : List.of("users", "decks", "deck_versions", "collections", "deck_trials", "deck_talks", "deck_links", "custom_cards", "custom_card_versions", "computer_players",
                    "player_memories", "draft_products")) {
                try (ResultSet r = s.executeQuery("SELECT count(*) FROM " + t)) {
                    out.put(t, r.getInt(1));
                }
            }
            for (String[] ref : new String[][]{{"decks", "userId", "users"}, {"deck_versions", "deckId", "decks"}, {"collections", "userId", "users"}, {"deck_trials", "userId", "users"},
                    {"deck_trials", "deckId", "decks"}, {"deck_talks", "userId", "users"}, {"deck_talks", "deckId", "decks"}, {"deck_links", "deckId", "decks"}, {"custom_cards", "userId", "users"},
                    {"custom_card_versions", "cardId", "custom_cards"}, {"computer_players", "userId", "users"}, {"player_memories", "userId", "users"}, {"draft_products", "userId", "users"},
                    {"player_memories", "playerId", "computer_players"}}) {
                try (ResultSet r = s.executeQuery("SELECT count(*) FROM " + ref[0] + " WHERE " + ref[1] + " IS NULL OR " + ref[1] + " NOT IN (SELECT id FROM " + ref[2] + ")")) {
                    assertEquals(0, r.getInt(1), ref[0] + "." + ref[1]);
                }
            }
        }
        return out;
    }

    @Test
    void aUserGoesWithEverythingOfTheirs() throws Exception {
        try (AppContext context = new AppContext(data)) {
            app = context;
            decks = app.bean(DeckService.class);
            User anna = user("anna");
            app.as(anna);
            User bob = user("bob");
            Made hers = make("Anna");
            use(hers);
            Map<String, Integer> before = rows();
            app.as(bob);
            Made his = make("Bob");
            use(his);
            use(hers);
            app.as(anna);
            use(his);

            UserService users = app.bean(UserService.class);
            users.deleteUser(users.findByName("bob"));
            app.bean(CleanupService.class).purge();
            Map<String, Integer> after = rows();
            before.put("users", 1);
            assertEquals(before, after);
            app.bean(PlayerService.class).memory(hers.player);
            assertEquals("Deck of Anna", decks.visible(hers.deck).deck().getName());
        }
    }
}
