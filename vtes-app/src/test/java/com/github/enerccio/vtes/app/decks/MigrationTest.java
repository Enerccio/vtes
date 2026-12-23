package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.model.impl.Webhook;
import com.github.enerccio.llm.commons.domain.model.impl.WebhookDelivery;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
            EntityManager em = app.spring.getBean("em", EntityManager.class);
            assertEquals(0L, em.createQuery("select count(w) from " + Webhook.class.getName() + " w", Long.class).getSingleResult());
            assertEquals(0L, em.createQuery("select count(d) from " + WebhookDelivery.class.getName() + " d", Long.class).getSingleResult());
        }
    }
}
