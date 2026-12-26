package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.model.impl.Webhook;
import com.github.enerccio.llm.commons.domain.model.impl.WebhookDelivery;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A database of an earlier version of the app comes along: the context starts on it (Hibernate checks the schema) and finds everything. */
class MigrationTest {

    @TempDir
    Path data;

    @Test
    void theDatabaseOfVersion4ComesAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("4").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO decks (id, is_deleted, uuid, userId, name, shared, built) VALUES (1, 0, 'd-1', 1, 'Old deck', 0, 1)");
            s.execute("INSERT INTO deck_versions (id, is_deleted, uuid, deckId, number, label, crypt, library, missing)"
                    + " VALUES (1, 0, 'v-1', 1, 1, 'first', '200107:12', '101:1,102:3', '')");
            s.execute("INSERT INTO deck_versions (id, is_deleted, uuid, deckId, number, crypt, library, missing)"
                    + " VALUES (2, 0, 'v-2', 1, 2, '200107:12', '101:1,102:4', '')");
            s.execute("INSERT INTO collections (id, is_deleted, uuid, userId, crypt, library, missing)"
                    + " VALUES (1, 0, 'c-1', 1, '200107:12', '102:9', '')");
            s.execute("INSERT INTO gpus (id, is_deleted, uuid, name) VALUES (1, 0, 'g-1', 'A card')");
            s.execute("UPDATE decks_SEQ SET next_val = 100");
            s.execute("UPDATE deck_versions_SEQ SET next_val = 100");
        }
        try (AppContext app = new AppContext(data)) {
            User anna = app.bean(UserService.class).findByName("anna");
            app.as(anna);
            DeckService decks = app.bean(DeckService.class);
            assertEquals(List.of("Old deck"), decks.own().stream().map(d -> d.deck().getName()).toList());
            assertEquals(List.of(2, 1), decks.versions("d-1").stream().map(StoredDeckVersion::getNumber).toList());
            assertEquals(new Cards(Map.of(200107, 12), Map.of(101, 1, 102, 4), List.of()), decks.visible("d-1").cards());
            assertEquals(9, app.bean(CollectionService.class).cards().count(102));
            assertNotNull(decks.create("New deck", null, null, Cards.NONE).deck().getId());
            assertEquals(1_000_000, app.bean(com.github.enerccio.vtes.app.cards.CustomCardService.class).create("New card", false).card().getNumber());
            EntityManager em = app.spring.getBean("em", EntityManager.class);
            assertEquals(0L, em.createQuery("select count(w) from " + Webhook.class.getName() + " w", Long.class).getSingleResult());
            assertEquals(0L, em.createQuery("select count(d) from " + WebhookDelivery.class.getName() + " d", Long.class).getSingleResult());
        }
    }

    /** A database that has been used for long, upgraded in one go or after an upgrade that ended half way: every row is as it was, and new ones find free ids. */
    @ParameterizedTest
    @ValueSource(ints = {4, 5, 6, 7, 8, 9, 10, 11, 12, 13})
    void manyRowsComeAlong(int already) throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("4").load().migrate();
        List<String> before;
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, creation, is_deleted, uuid, isAdmin, login) VALUES (1, 1000, 0, 'u-1', 1, 'anna'), (2, 1000, 0, 'u-2', 0, 'bob'), (3, 1000, 1, 'u-3', 0, 'carl#u-3')");
            // some are in the trash, some have no owner any more, and what may be empty is empty in every other one
            s.execute("WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 170) INSERT INTO decks (id, creation, is_deleted, modification, uuid, userId, name, author, description,"
                    + " tags, shared, plan, built) SELECT i, 1798044236251 + i, i % 17 = 0, 1798044236251 + i, 'd-' || i, CASE WHEN i % 50 = 0 THEN NULL ELSE 1 + i % 3 END, 'Deck \"' || i || '\" \u017d',"
                    + " CASE WHEN i % 2 THEN 'Someone' END, CASE WHEN i % 2 THEN 'Two' || char(10) || 'lines' END, CASE WHEN i % 2 THEN 'a, b' END, i % 5 = 0, CASE WHEN i % 7 = 0 THEN 'crypt: [' END, i % 3 = 0 FROM n");
            s.execute("INSERT INTO deck_versions (id, creation, is_deleted, modification, uuid, deckId, number, label, crypt, library, missing) SELECT (d.id - 1) * 3 + v.n, 1000, 0, 2000,"
                    + " 'v-' || d.id || '-' || v.n, d.id, v.n, CASE WHEN v.n = 2 THEN 'kept' END, '200107:12', CASE WHEN v.n = 1 THEN NULL ELSE '101:1,102:' || v.n END, CASE WHEN v.n = 3 THEN '2x No such card' END"
                    + " FROM decks d, (SELECT 1 AS n UNION SELECT 2 UNION SELECT 3) v");
            s.execute("INSERT INTO collections (id, is_deleted, uuid, userId, crypt, library, missing) VALUES (1, 0, 'c-1', 1, '200107:12', '102:9', ''), (2, 0, 'c-2', 2, '', '', null)");
            s.execute("INSERT INTO ais (id, is_deleted, uuid, name, userId, ai_type, shared) VALUES (1, 0, 'a-1', 'A model', 1, 0, 0)");
            s.execute("INSERT INTO ais_openaicompat (id, uri, model) VALUES (1, 'http://localhost:1/v1', 'm')");
            s.execute("UPDATE users_SEQ SET next_val = 53");
            s.execute("UPDATE decks_SEQ SET next_val = 221");
            s.execute("UPDATE deck_versions_SEQ SET next_val = 561");
            s.execute("UPDATE collections_SEQ SET next_val = 53");
            before = rows(s);
        }
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target(String.valueOf(already)).load().migrate();
        try (AppContext app = new AppContext(data)) {
            try (var kept = Files.list(data.resolve("db-backups"))) {
                assertEquals(1, kept.filter(f -> f.getFileName().toString().startsWith("pre-migration-")).count(), "a copy from before");
            }
            app.as(app.bean(UserService.class).findByName("anna"));
            try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
                assertEquals(before, rows(s));
                try (ResultSet r = s.executeQuery("SELECT count(*), sum(shared), sum(built), count(plan), count(userId) FROM decks")) {
                    assertEquals(List.of(170, 34, 56, 24, 167), List.of(r.getInt(1), r.getInt(2), r.getInt(3), r.getInt(4), r.getInt(5)));
                }
            }
            DeckService decks = app.bean(DeckService.class);
            int own = decks.own().size();
            assertTrue(own > 45, "own: " + own);
            DeckService.Shelved old = decks.visible("d-3");
            assertEquals("Deck \"3\" \u017d", old.deck().getName());
            assertEquals(List.of(3, 2, 1), decks.versions("d-3").stream().map(StoredDeckVersion::getNumber).toList());
            assertEquals(List.of("2x No such card"), old.cards().missing());
            for (int i = 0; i < 60; i++) { // more than the ids that are taken at a time
                decks.addVersion("d-3", new Cards(Map.of(200107, 12), Map.of(102, i + 4), List.of()), null);
                decks.create("New", null, null, Cards.NONE);
            }
            assertEquals(own + 60, decks.own().size());
            assertEquals(63, decks.versions("d-3").size());
            assertEquals(1, app.bean(AIService.class).findAllForUser().size());
        }
    }

    /** The versions of the decks are moved to a table of another shape: every row, what refers to it and what may not be twice are as before. */
    @Test
    void theVersionsOfVersion8ComeAlongAndCanBePurged() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("8").load().migrate();
        List<String> before;
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO decks (id, is_deleted, uuid, userId, name, shared, built) VALUES (1, 0, 'd-1', 1, 'Kept', 0, 0), (2, 1, 'd-2', 1, 'Deleted', 0, 0)");
            s.execute("INSERT INTO deck_versions (id, creation, is_deleted, modification, uuid, deckId, number, label, crypt, library, missing) VALUES"
                    + " (1, 1000, 0, 2000, 'v-1', 1, 1, 'first', '200107:12', '101:1,102:3', '2x Nothing'),"
                    + " (7, 3000, 0, 4000, 'v-7', 1, 2, null, '200107:12', '101:1,102:4', ''),"
                    + " (8, 3000, 0, 4000, 'v-8', 2, 1, null, '200107:12', '', ''), (9, 3000, 0, 4000, 'v-9', 2, 2, null, '200107:13', '', '')");
            s.execute("INSERT INTO deck_trials (id, is_deleted, uuid, userId, deckId, version, cards, field, bot, games, seed, state) VALUES"
                    + " (1, 0, 't-1', 1, 1, 2, 'x', 'x', 'RULES', 5, 1, 'FINISHED'), (2, 0, 't-2', 1, 2, 1, 'x', 'x', 'RULES', 5, 1, 'FINISHED')");
            s.execute("INSERT INTO deck_talks (id, is_deleted, uuid, userId, deckId, kind, version) VALUES (1, 0, 'k-1', 1, 1, 'TALK', 0), (2, 0, 'k-2', 1, 2, 'TALK', 0)");
            before = rows(s);
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
                assertEquals(before, rows(s));
                assertThrows(SQLException.class, () -> s.execute("INSERT INTO deck_versions (id, is_deleted, uuid, deckId, number) VALUES (20, 0, 'v-20', 1, 2)"));
                assertThrows(SQLException.class, () -> s.execute("INSERT INTO deck_versions (id, is_deleted, uuid, deckId, number) VALUES (20, 0, 'v-1', 1, 9)"));
                assertThrows(SQLException.class, () -> s.execute("INSERT INTO deck_versions (id, is_deleted, uuid, deckId, number) VALUES (1, 0, 'v-20', 1, 9)"));
            }
            app.bean(CleanupService.class).purge();
            try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
                assertEquals(before.subList(0, 2), rows(s));
                for (String table : List.of("decks", "deck_trials", "deck_talks")) {
                    try (ResultSet r = s.executeQuery("SELECT group_concat(id) FROM " + table)) {
                        assertEquals("1", r.getString(1), table);
                    }
                }
            }
        }
    }

    /** Cards of version 12 are in no set; they are as they were, published pictures too, and can be put into one. */
    @Test
    void theCardsOfVersion12ComeAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("12").load().migrate();
        String script = "card 1000000 \"Old Card\" { traits { type: [MASTER] text: \"Gain 1 pool.\" } effect { gain_pool(you, 1) } }";
        String look = "{\"artist\":\"Me\",\"copyright\":\"Mine\"}";
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO custom_cards (id, creation, is_deleted, modification, uuid, userId, number, name, crypt, shared, draft, draftLook, notes) VALUES"
                    + " (1, 1000, 0, 2000, 'c-1', 1, 1000000, 'Old Card', 0, 1, '" + script + "', '" + look + "', 'a note'), (2, 1000, 1, 2000, 'c-2', 1, 1000001, 'Thrown', 0, 0, 'x', null, null)");
            s.execute("INSERT INTO custom_card_versions (id, creation, is_deleted, modification, uuid, cardId, number, name, script, hash, look) VALUES"
                    + " (1, 1000, 0, 1000, 'cv-1', 1, 1, 'Old Card', '" + script + "', 'h', '" + look + "')");
            s.execute("INSERT INTO custom_card_numbers (id, is_deleted, uuid, number, name, crypt, madeBy, seen) VALUES (1, 0, 'n-1', 1000000, 'Old Card', 0, 1, 1), (2, 0, 'n-2', 1000001, 'Thrown', 0, 1, 0)");
            for (String t : List.of("users", "custom_cards", "custom_card_versions", "custom_card_numbers")) {
                s.execute("UPDATE " + t + "_SEQ SET next_val = 100");
            }
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            var cards = app.bean(com.github.enerccio.vtes.app.cards.CustomCardService.class);
            var sets = app.bean(com.github.enerccio.vtes.app.cards.CustomSetService.class);
            var old = cards.own("c-1");
            assertEquals("a note", old.card().getNotes());
            assertEquals("Mine", old.published().look().copyright());
            assertTrue(old.place() == null && !old.renumbered() && !old.changed());
            String set = sets.create("A set").getUuid();
            sets.add(set, List.of("c-1"));
            assertEquals(1, cards.own("c-1").place().number());
            cards.trash("c-2", false);
            sets.add(set, List.of("c-2"));
            assertEquals(List.of("Old Card", "Thrown"), sets.cards(set).stream().map(o -> o.card().getName()).toList());
            assertEquals(1, cards.publish("c-1", null).getNumber(), "nothing on its picture is another");
        }
    }

    /** A database of version 13 with a set of cards: the set is as it was, and products can be made of it. */
    @Test
    void theSetsOfVersion13ComeAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("13").load().migrate();
        String script = "card 1000000 \"Old Card\" { traits { type: [MASTER] text: \"Gain 1 pool.\" } effect { gain_pool(you, 1) } }";
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO custom_card_sets (id, creation, is_deleted, modification, uuid, userId, name, shared) VALUES (1, 1000, 0, 2000, 's-1', 1, 'Old set', 0)");
            s.execute("INSERT INTO custom_cards (id, creation, is_deleted, modification, uuid, userId, number, name, crypt, shared, draft, setId, position, rarity) VALUES"
                    + " (1, 1000, 0, 2000, 'c-1', 1, 1000000, 'Old Card', 0, 0, '" + script + "', 1, 1, 'RARE')");
            s.execute("INSERT INTO custom_card_versions (id, creation, is_deleted, modification, uuid, cardId, number, name, script, hash) VALUES"
                    + " (1, 1000, 0, 1000, 'cv-1', 1, 1, 'Old Card', '" + script + "', 'h')");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            var products = app.bean(com.github.enerccio.vtes.app.products.ProductService.class);
            var plan = com.github.enerccio.vtes.engine.draft.ProductPlan.boosters(List.of(new com.github.enerccio.vtes.engine.draft.ProductPlan.Slot(1,
                    com.github.enerccio.vtes.engine.draft.ProductPlan.Pool.set("s-1", com.github.enerccio.vtes.engine.Rarity.RARE))));
            String made = products.create("Of the old set", null, com.github.enerccio.vtes.app.products.Contents.of(plan)).getUuid();
            assertEquals(List.of(List.of(1_000_000)), app.bean(com.github.enerccio.vtes.app.products.Products.class).product(made).open(1, 1));
        }
    }

    /** A database of version 14 with a product for drafts: it is as it was, and a tournament can be played. */
    @Test
    void theProductsOfVersion14ComeAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("14").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO draft_products (id, creation, is_deleted, modification, uuid, userId, name, shared, content) VALUES (1, 1000, 0, 2000, 'p-1', 1, 'Old cube', 1,"
                    + " '{\"kind\":\"CUBE\",\"size\":11,\"cards\":{\"100199\":3}}')");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            var old = app.bean(com.github.enerccio.vtes.app.products.ProductService.class).own("p-1");
            assertEquals("Old cube", old.getName());
            assertEquals(java.util.Map.of(100199, 3), old.contents().plan().cards());
            var tournaments = app.bean(com.github.enerccio.vtes.app.tournaments.Tournaments.class);
            var entry = new com.github.enerccio.vtes.app.tournaments.Tournaments.Entry("bundled:v5-toreador", com.github.enerccio.vtes.app.replay.Bot.RULES, null);
            String made = tournaments.start(new com.github.enerccio.vtes.app.tournaments.Tournaments.Request("First", java.util.Collections.nCopies(5, entry), 2, 3, false, 1)).getUuid();
            for (int i = 0; i < 600 && tournaments.look(made).stage() != com.github.enerccio.vtes.app.tournaments.Tournaments.Stage.FINISHED; i++) {
                Thread.sleep(50);
            }
            assertEquals(2, app.bean(com.github.enerccio.vtes.app.tournaments.TournamentService.class).own(made).progress().results().size());
        }
    }

    /** A database of version 15 with a tournament: it is as it was, and a product can be tested. */
    @Test
    void theTournamentsOfVersion15ComeAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("15").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO tournaments (id, creation, is_deleted, modification, uuid, userId, name, shared, state, sheet, progress) VALUES (1, 1000, 0, 2000, 't-1', 1, 'Old one', 0, 'STOPPED',"
                    + " '{\"plan\":{\"players\":5,\"rounds\":2,\"limit\":3,\"seed\":1},\"draft\":false,\"players\":[],\"cards\":{}}', '{\"results\":[],\"after\":-1,\"out\":0,\"problem\":null,\"cleared\":false}')");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            assertEquals("Old one", app.bean(com.github.enerccio.vtes.app.tournaments.TournamentService.class).own("t-1").getName());
            var tests = app.bean(com.github.enerccio.vtes.app.producttests.ProductTests.class);
            String made = tests.start(new com.github.enerccio.vtes.app.producttests.ProductTests.Request("official:Jyhad", 1,
                    new com.github.enerccio.vtes.bots.draft.ProductRuns.Setup(5, 2, 2, 3, false, com.github.enerccio.vtes.bots.DeckTrial.Bot.RULES, 1))).getUuid();
            for (int i = 0; i < 600 && tests.look(made).stored().getState() != com.github.enerccio.vtes.app.producttests.StoredProductTest.State.FINISHED; i++) {
                Thread.sleep(50);
            }
            assertEquals(1, tests.look(made).report().runs());
        }
    }

    /** A database of version 16 with a test of a product and a tournament: they are as they were, and a draft can be begun. */
    @Test
    void whatVersion16HasComesAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("16").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO tournaments (id, creation, is_deleted, modification, uuid, userId, name, shared, state, sheet, progress) VALUES (1, 1000, 0, 2000, 't-1', 1, 'Old one', 0, 'STOPPED',"
                    + " '{\"plan\":{\"players\":5,\"rounds\":2,\"limit\":3,\"seed\":1},\"draft\":false,\"players\":[],\"cards\":{}}', '{\"results\":[],\"after\":-1,\"out\":0,\"problem\":null,\"cleared\":false}')");
            s.execute("INSERT INTO product_tests (id, creation, is_deleted, modification, uuid, userId, product, name, state, runs, done, sheet) VALUES (1, 1000, 0, 2000, 'x-1', 1, 'official:Jyhad', 'Jyhad', 'STOPPED', 3, 0, '{}')");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            var sheet = app.bean(com.github.enerccio.vtes.app.tournaments.TournamentService.class).own("t-1").sheet();
            assertEquals(0, sheet.recursions());
            assertEquals(null, sheet.drafted());
            assertEquals("Jyhad", app.bean(com.github.enerccio.vtes.app.producttests.ProductTestService.class).own("x-1").getName());
            var drafts = app.bean(com.github.enerccio.vtes.app.drafts.Drafts.class);
            var bot = new com.github.enerccio.vtes.app.drafts.Drafts.Entry(com.github.enerccio.vtes.app.replay.Bot.RULES, null);
            String made = drafts.start(new com.github.enerccio.vtes.app.drafts.Drafts.Request("First", "official:LotN", java.util.Collections.nCopies(4, bot), 2, 0, true, 1)).getUuid();
            assertEquals(11, drafts.look(made).pack().size());
        }
    }

    /** A database of version 19 with a tournament that waits for a person's game, one that is over, a draft and a table: all are as they were, the tournament goes on, and one of several people can be made. */
    @Test
    void theTournamentsOfVersion19GoOn() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("19").load().migrate();
        StringBuilder players = new StringBuilder();
        com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper();
        var library = new com.github.enerccio.vtes.app.replay.CardLibrary(null).decks().stream().filter(d -> d.name().startsWith("v5-")).toList();
        for (int i = 0; i < 5; i++) {
            var deck = library.get(i % 2).deck();
            players.append(i == 0 ? "" : ",").append("{\"name\":").append(i == 0 ? "\"anna\"" : "null").append(",\"deck\":").append(json.writeValueAsString(deck).replace("'", "''"))
                    .append(",\"origin\":null,\"plan\":null,\"bot\":").append(i == 0 ? "null" : "\"RULES\"").append(",\"named\":null}");
        }
        String sheet = "{\"plan\":{\"players\":5,\"rounds\":2,\"limit\":3,\"seed\":1},\"draft\":false,\"players\":[" + players + "],\"cards\":{},\"recursions\":0,\"drafted\":null}";
        String none = "{\"results\":[],\"after\":-1,\"out\":0,\"problem\":null,\"cleared\":false}";
        String all = "{\"results\":[{\"round\":1,\"table\":1,\"vps\":[2.0,0.5,0.5,0.5,0.5],\"end\":\"TIME\",\"turns\":15},{\"round\":2,\"table\":1,\"vps\":[0.5,0.5,0.5,0.5,0.5],\"end\":\"TIME\",\"turns\":15}],"
                + "\"after\":-1,\"out\":0,\"problem\":null,\"cleared\":false}";
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna'), (2, 0, 'u-2', 0, 'bob')");
            s.execute("INSERT INTO tournaments (id, creation, is_deleted, modification, uuid, userId, name, shared, state, sheet, progress) VALUES (1, 1000, 0, 2000, 't-1', 1, 'Going on', 0, 'RUNNING', '" + sheet + "', '" + none
                    + "'), (2, 1000, 0, 2000, 't-2', 1, 'Over', 1, 'FINISHED', '" + sheet + "', '" + all + "')");
            s.execute("INSERT INTO draft_people (draftId, userId) VALUES (7, 2)");
            s.execute("INSERT INTO table_people (tableId, userId) VALUES (8, 2)");
            s.execute("UPDATE tournaments_SEQ SET next_val = 101");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            var tournaments = app.bean(com.github.enerccio.vtes.app.tournaments.Tournaments.class);
            var service = app.bean(com.github.enerccio.vtes.app.tournaments.TournamentService.class);
            assertEquals(java.util.Set.of("Going on", "Over"), service.own().stream().map(t -> t.getName()).collect(java.util.stream.Collectors.toSet()));
            assertEquals(2, tournaments.look("t-2").event().results().size());
            var shown = tournaments.look("t-1");
            assertEquals(com.github.enerccio.vtes.app.tournaments.Tournaments.Stage.PERSON, shown.stage());
            assertEquals(false, shown.sheet().several());
            var seat = tournaments.seat("t-1");
            var g = seat.game().playOn();
            for (int i = 0; i < 100_000 && !g.over() && g.prompt() != null; i++) {
                var p = g.prompt();
                g.answer(p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
            }
            seat.save();
            seat.leave();
            for (int i = 0; i < 1000 && tournaments.look("t-1").event().round() == 1; i++) {
                Thread.sleep(20);
            }
            assertEquals(2, tournaments.look("t-1").event().round());
            var signups = app.bean(com.github.enerccio.vtes.app.tournaments.Signups.class);
            String made = signups.open(new com.github.enerccio.vtes.app.tournaments.Signups.Request("First", "bundled:v5-toreador", 5, List.of(), 2, 3, false, new com.github.enerccio.vtes.app.play.SharedGame.Times(4000, 30_000, 60_000)));
            String token = signups.gathering(made).token();
            app.as(app.bean(UserService.class).findByName("bob"));
            assertEquals(List.of(), service.own());
            assertNotNull(tournaments.look("t-2"), "it is shared");
            signups.join(token);
            assertEquals(2, signups.gathering(made).people().size());
        }
    }

    /** A database of version 17 with a draft that goes on and one that is over: they are as they were, go on, and a draft of several people can be made. */
    @Test
    void theDraftsOfVersion17ComeAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("17").load().migrate();
        String sheet = "{\"product\":\"official:KoT\",\"opened\":\"Keepers of Tradition\",\"expected\":{\"100199\":4.0,\"200001\":4.0},\"boosters\":[[[100199,200001]],[[100199,200001]],[[100199,200001]],[[100199,200001]]],"
                + "\"pods\":[[0,1,2,3]],\"seats\":[{\"name\":\"anna\",\"user\":1,\"bot\":null,\"named\":null}" + ",{\"name\":\"Rule bot\",\"user\":null,\"bot\":\"RULES\",\"named\":null}".repeat(3)
                + "],\"seconds\":0,\"effects\":true,\"seed\":5,\"cards\":{}}";
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO drafts (id, creation, is_deleted, modification, uuid, userId, name, state, ended, sheet, progress) VALUES (1, 1000, 0, 2000, 'd-1', 1, 'Old one', 'PICKING', NULL, '" + sheet
                    + "', '{\"picks\":[[],[],[],[]],\"decks\":[null,null,null,null],\"open\":false,\"games\":[]}')");
            String deck = "{\"name\":\"anna\",\"crypt\":[200001],\"library\":[100199]}";
            s.execute("INSERT INTO drafts (id, creation, is_deleted, modification, uuid, userId, name, state, ended, sheet, progress) VALUES (2, 1000, 0, 2000, 'd-2', 1, 'Over', 'DRAFTED', 3000, '" + sheet
                    + "', '{\"picks\":[[200001,100199],[200001,100199],[200001,100199],[200001,100199]],\"decks\":[" + deck + "," + deck + "," + deck + "," + deck + "],\"open\":false,\"games\":[\"gone\"]}')");
            s.execute("UPDATE drafts_SEQ SET next_val = 101");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            var drafts = app.bean(com.github.enerccio.vtes.app.drafts.Drafts.class);
            assertEquals(List.of("Over", "Old one"), drafts.own().stream().map(d -> d.stored().getName()).toList());
            var seen = drafts.look("d-1");
            assertEquals(List.of(100199, 200001), seen.pack());
            assertEquals(List.of(), seen.people());
            seen = drafts.pick("d-1", 0, 200001);
            seen = drafts.pick("d-1", 1, seen.pack().getFirst());
            assertEquals(2, seen.deck() == null ? 0 : seen.picks().size());
            var over = drafts.look("d-2");
            assertEquals(List.of(200001), over.deck().crypt());
            assertEquals(false, over.fixed());
            drafts.open("d-2");
            assertEquals(4, drafts.everybody("d-2").pods().getFirst().size());
            var bot = new com.github.enerccio.vtes.app.drafts.Drafts.Entry(com.github.enerccio.vtes.app.replay.Bot.RULES, null);
            String made = drafts.gather(new com.github.enerccio.vtes.app.drafts.Drafts.Request("First", "official:LotN", java.util.Collections.nCopies(3, bot), 2, 0, true, 1), 2,
                    com.github.enerccio.vtes.app.replay.Bot.RULES).getUuid();
            assertEquals(1, drafts.table(made).people().size());
        }
    }

    private static List<String> rows(Statement s) throws SQLException {
        List<String> out = new ArrayList<>();
        try (ResultSet r = s.executeQuery("SELECT * FROM deck_versions ORDER BY id")) {
            while (r.next()) {
                List<String> row = new ArrayList<>();
                for (int i = 1; i <= r.getMetaData().getColumnCount(); i++) {
                    row.add(r.getMetaData().getColumnName(i) + "=" + r.getString(i));
                }
                out.add(row.toString());
            }
        }
        return out;
    }

    /** A database of version 18 with a deck and somebody in a draft: they are as they were, and people can sit down at a table. */
    @Test
    void theDataOfVersion18ComesAlong() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("18").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna'), (2, 0, 'u-2', 0, 'bob')");
            s.execute("INSERT INTO decks (id, is_deleted, uuid, userId, name, shared, built) VALUES (1, 0, 'd-1', 1, 'Old deck', 0, 1)");
            s.execute("INSERT INTO deck_versions (id, is_deleted, uuid, deckId, number, crypt, library, missing) VALUES (1, 0, 'v-1', 1, 1, '200107:12', '101:1', '')");
            s.execute("INSERT INTO draft_people (draftId, userId) VALUES (7, 2)");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            assertEquals(List.of("Old deck"), app.bean(DeckService.class).own().stream().map(d -> d.deck().getName()).toList());
            var tables = app.bean(com.github.enerccio.vtes.app.tables.Tables.class);
            String id = tables.open(new com.github.enerccio.vtes.app.tables.Tables.Request("First", List.of(com.github.enerccio.vtes.app.tables.Tables.Entry.mine("bundled:v5-toreador"),
                    com.github.enerccio.vtes.app.tables.Tables.Entry.free()), false, false, new com.github.enerccio.vtes.app.play.SharedGame.Times(4000, 0, 0)));
            String token = tables.gathering(id).token();
            app.as(app.bean(UserService.class).findByName("bob"));
            assertEquals(id, tables.join(token));
            assertEquals(2, tables.gathering(id).chairs().stream().filter(x -> x.name() != null).count());
        }
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement(); var r = s.executeQuery("SELECT count(*) FROM draft_people")) {
            assertEquals(1, r.getInt(1));
        }
    }
}
