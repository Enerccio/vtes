package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.vtes.app.domain.VtesUserSetting;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * How a user arranged the parts of the page of a card, one arrangement for all cards, kept with the user's settings. It is the layout of the platform's
 * {@code TabDock} under a version of its own. Whatever can't be read is as if nothing was kept, and what can't be kept stays as it is on the page.
 */
public class CardPageLayout {

    private static final Logger log = LoggerFactory.getLogger(CardPageLayout.class);

    /** Counted up when a kept arrangement makes no sense any more: the parts are cut differently. */
    static final int VERSION = 1;

    private final SettingService settings;
    private final User user;

    /** @param user of the session */
    public CardPageLayout(SettingService settings, User user) {
        this.settings = settings;
        this.user = user;
    }

    /** The user's own arrangement, null when there is none. */
    public JsonObject read() {
        try {
            return layout(settings.findOrBlank(VtesUserSetting.class, user).getCardPageLayout());
        } catch (Exception e) {
            log.warn("The layout of the card page could not be read: {}", e.toString());
            return null;
        }
    }

    /** What was kept as this text, null when it is no arrangement. */
    static JsonObject layout(String kept) {
        if (kept == null || kept.isBlank()) {
            return null;
        }
        try {
            JsonObject all = JsonParser.parseString(kept).getAsJsonObject();
            JsonObject layout = all.get("version").getAsInt() == VERSION ? all.getAsJsonObject("layout") : null;
            JsonElement columns = layout == null ? null : layout.get("columns");
            return columns != null && columns.isJsonArray() && !columns.getAsJsonArray().isEmpty() ? layout : null;
        } catch (RuntimeException e) {
            log.warn("The kept layout of the card page is not one: {}", e.toString());
            return null;
        }
    }

    /** Keeps the arrangement of the page; null for the usual one. */
    public void keep(JsonObject layout) {
        try {
            VtesUserSetting s = settings.getOrCreate(VtesUserSetting.class);
            String text = null;
            if (layout != null) {
                JsonObject all = new JsonObject();
                all.addProperty("version", VERSION);
                all.add("layout", layout);
                text = all.toString();
            }
            s.setCardPageLayout(text);
            settings.save(s);
        } catch (Exception e) {
            log.warn("The layout of the card page could not be kept", e);
        }
    }

    /**
     * The arrangement of who made none: three columns, or two where there is less room.
     *
     * @param wide the window has room for three
     */
    public static JsonObject usual(boolean wide) {
        return wide ? columns(column(27, "form", "look"), column(39, "script"), column(34, "picture", "help", "cards", "assistant"))
                : columns(column(58, "form", "script", "look"), column(42, "picture", "help", "cards", "assistant"));
    }

    private static JsonObject columns(JsonObject... of) {
        JsonArray all = new JsonArray();
        for (JsonObject c : of) {
            all.add(c);
        }
        JsonObject o = new JsonObject();
        o.add("columns", all);
        return o;
    }

    private static JsonObject column(int percent, String... parts) {
        JsonArray tabs = new JsonArray();
        for (String p : parts) {
            tabs.add(p);
        }
        JsonObject sheet = new JsonObject();
        sheet.add("tabs", tabs);
        JsonArray sheets = new JsonArray();
        sheets.add(sheet);
        JsonObject c = new JsonObject();
        c.addProperty("size", percent);
        c.add("groups", sheets);
        return c;
    }
}
