package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.collections.ThemeMode;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.vtes.app.cards.CardLookup.Found;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.domain.VtesUserSetting;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.engine.CardSearch;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the page of a card asks of the app beside the card: how its user arranged it, and the cards they look up. */
class CardPageTest {

    private static final JsonObject MINE = JsonParser.parseString("{\"columns\":[{\"size\":30.5,\"groups\":[{\"tabs\":[\"script\",\"form\"]}]},{\"groups\":[{\"tabs\":[\"picture\"]},{\"tabs\":[\"cards\",\"later\"]}]}],"
            + "\"minimized\":[\"help\"],\"dock\":\"right\"}").getAsJsonObject();

    @TempDir
    Path data;

    private static User user(AppContext app, String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return app.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static CardSearch.Query named(String name) {
        CardSearch.Query q = new CardSearch.Query();
        q.name = name;
        return q;
    }

    @Test
    void eachUserHasTheirOwnLayout() throws Exception {
        try (AppContext app = new AppContext(data)) {
            User anna = user(app, "anna");
            app.as(anna);
            User bob = user(app, "bob");
            CardPageLayout layout = app.bean(CardPageLayout.class);
            assertNull(layout.read());
            layout.keep(MINE);
            assertEquals(MINE, layout.read());
            app.as(bob);
            assertNull(layout.read(), "Anna's is hers");
            layout.keep(CardPageLayout.usual(false));
            app.as(anna);
            assertEquals(MINE, layout.read());

            // it stands beside the other settings: neither takes the other away
            SettingService settings = app.bean(SettingService.class);
            VtesUserSetting s = settings.getOrCreate(VtesUserSetting.class);
            s.setThemeMode(ThemeMode.LIGHT);
            settings.save(s);
            assertEquals(MINE, layout.read());
            layout.keep(null);
            assertNull(layout.read());
            assertEquals(ThemeMode.LIGHT, settings.getOrCreate(VtesUserSetting.class).getThemeMode());

            // what can't be read is as if there was none, and is written over
            s = settings.getOrCreate(VtesUserSetting.class);
            s.setCardPageLayout("{\"version\":1,\"layout\":{\"columns\":");
            settings.save(s);
            assertNull(layout.read());
            layout.keep(MINE);
            assertEquals(MINE, layout.read());
        }
    }

    @Test
    void whatIsNoLayoutIsNone() {
        String good = "{\"version\":" + CardPageLayout.VERSION + ",\"layout\":" + MINE + "}";
        assertEquals(MINE, CardPageLayout.layout(good));
        for (String bad : List.of("", " ", "null", "[]", "{}", "x", good.substring(0, 40), "{\"version\":99,\"layout\":" + MINE + "}", "{\"version\":\"a\",\"layout\":" + MINE + "}",
                "{\"version\":1,\"layout\":[]}", "{\"version\":1,\"layout\":{\"columns\":3}}", "{\"version\":1,\"layout\":{\"columns\":[]}}", "{\"version\":1}")) {
            assertNull(CardPageLayout.layout(bad), bad);
        }
        for (boolean wide : List.of(true, false)) {
            String all = CardPageLayout.usual(wide).toString();
            assertTrue(List.of("form", "look", "script", "picture", "help", "cards", "assistant").stream().allMatch(p -> all.contains("\"" + p + "\"")), all);
        }
    }

    /** Settings of version 12 of the database, as the app wrote them, come along and take a layout: they need no column. */
    @Test
    void theSettingsOfVersion12TakeALayout() throws Exception {
        String url = "jdbc:sqlite:" + data.resolve("vtes.sqlite");
        Flyway.configure().dataSource(url, "", "").locations("classpath:vtes-migration").target("12").load().migrate();
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users (id, is_deleted, uuid, isAdmin, login) VALUES (1, 0, 'u-1', 1, 'anna')");
            s.execute("INSERT INTO settings (id, is_deleted, uuid, userId, key, dtype, extendedContent) VALUES (1, 0, 's-1', 1, 'VtesUserSetting', 'VtesUserSetting', CAST('{\"themeMode\":\"LIGHT\"}' AS BLOB))");
            s.execute("UPDATE settings_SEQ SET next_val = 100");
        }
        try (AppContext app = new AppContext(data)) {
            app.as(app.bean(UserService.class).findByName("anna"));
            CardPageLayout layout = app.bean(CardPageLayout.class);
            assertNull(layout.read());
            layout.keep(MINE);
            assertEquals(MINE, layout.read());
            assertEquals(ThemeMode.LIGHT, app.bean(SettingService.class).getOrCreate(VtesUserSetting.class).getThemeMode());
        }
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT count(*) FROM settings WHERE userId = 1")) {
            assertEquals(1, r.getInt(1), "in the row that was there");
        }
    }

    @Test
    void anyCardOneMaySeeIsFound() throws Exception {
        try (AppContext app = new AppContext(data)) {
            User anna = user(app, "anna");
            app.as(anna);
            User bob = user(app, "bob");
            CustomCardService cards = app.bean(CustomCardService.class);
            CardLookup lookup = app.bean(CardLookup.class);

            Own shared = cards.create("Govern the Rooftops", false);
            assertEquals(List.of(), cards.obstacles(shared.card().getUuid()));
            cards.publish(shared.card().getUuid(), null);
            cards.share(shared.card().getUuid(), true);
            String published = cards.own(shared.card().getUuid()).published().getScript();
            cards.draft(shared.card().getUuid(), published + "// not for others yet\n", null);
            cards.create("Govern in Secret", false);
            Own broken = cards.create("Govern half", false);
            cards.draft(broken.card().getUuid(), "card " + broken.card().getNumber() + " \"Govern half\" { traits {", null);

            List<Found> hers = lookup.find(named("govern"));
            assertEquals(Set.of("Govern the Rooftops", "Govern in Secret", "Govern half"), Set.copyOf(hers.stream().limit(3).map(Found::name).toList()), "her own first");
            assertTrue(hers.stream().limit(3).allMatch(Found::mine));
            assertTrue(hers.stream().skip(3).noneMatch(f -> f.uuid() != null));
            assertTrue(hers.stream().anyMatch(f -> f.name().equals("Govern the Unaligned")));
            Found half = hers.stream().filter(f -> f.name().equals("Govern half")).findFirst().orElseThrow();
            assertNull(half.card());
            assertTrue(lookup.show(half).script().endsWith("traits {"));
            assertTrue(lookup.show(find(hers, "Govern the Rooftops")).script().contains("not for others yet"), "her own as it is now");

            app.as(bob);
            List<Found> his = lookup.find(named("govern"));
            assertEquals("Govern the Rooftops", his.getFirst().name(), "before the official ones");
            assertFalse(his.getFirst().mine());
            assertEquals("anna", his.getFirst().by());
            assertEquals(1, his.stream().filter(f -> f.uuid() != null).count(), "not what isn't shared");
            CardLookup.Shown shown = lookup.show(his.getFirst());
            assertEquals(published, shown.script(), "as it was published");
            assertEquals("card-image/" + shared.card().getNumber() + ".jpg", shown.picture());
            // what he knows of from elsewhere he doesn't get either
            assertNull(lookup.show(half));
            assertNull(lookup.show(find(hers, "Govern in Secret")));

            Found govern = find(his, "Govern the Unaligned");
            assertTrue(lookup.show(govern).script().contains("card " + govern.number()));
            CardSearch.Query q = named("govern");
            q.types = Set.of(CardType.ACTION);
            q.text = "bleed";
            assertTrue(lookup.find(q).stream().allMatch(f -> f.card().traits().types().contains(CardType.ACTION)));
            assertTrue(lookup.find(new CardSearch.Query()).size() > 4000);

            app.as(anna);
            cards.share(shared.card().getUuid(), false);
            app.as(bob);
            assertNull(lookup.show(his.getFirst()), "no longer shared");
            assertTrue(lookup.find(named("govern")).stream().noneMatch(f -> f.uuid() != null));
            assertNotNull(govern.card());
        }
    }

    private static Found find(List<Found> in, String name) {
        return in.stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }
}
