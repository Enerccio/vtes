package com.github.enerccio.vtes.app.products;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.cards.CustomSetService;
import com.github.enerccio.vtes.app.cards.CustomSetService.Rated;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.OfficialBoosters;
import com.github.enerccio.vtes.engine.draft.Product;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Every product the current user can open: their own, those others share, and the boosters of the official sets. A product has an id for links ({@code
 * /products/<id>}): the uuid of a stored one, {@code official:<set>} for a set's.
 */
public class Products {

    private static final String OFFICIAL = "official:";

    private final ProductService service;
    private final CustomCards customs;
    private final CustomSetService sets;
    private final User user;

    /**
     * A product as the current user has it.
     *
     * @param owner    the login of who made it, null for an official one
     * @param mine     it is the user's own, which they may change
     * @param official what is known of a set's boosters, null for a user's product
     */
    public record Shown(String id, String name, String description, String owner, boolean mine, boolean shared, Contents contents, OfficialBoosters official) {
    }

    public Products(ProductService service, CustomCards customs, CustomSetService sets, User user) {
        this.service = service;
        this.customs = customs;
        this.sets = sets;
        this.user = user;
    }

    public List<Shown> own() throws Exception {
        return service.own().stream().map(p -> shown(p, true)).toList();
    }

    public List<Shown> shared() throws Exception {
        return service.shared().stream().map(p -> shown(p, false)).toList();
    }

    public List<Shown> official() {
        return OfficialBoosters.all().reversed().stream().map(Products::shown).toList();
    }

    /** The product of a link, null when there is none the user may see. */
    public Shown find(String id) throws Exception {
        if (id != null && id.startsWith(OFFICIAL)) {
            OfficialBoosters b = OfficialBoosters.of(id.substring(OFFICIAL.length()));
            return b == null ? null : shown(b);
        }
        StoredProduct p = service.visible(id);
        return p == null ? null : shown(p, p.getOwner().getId().equals(user.getId()));
    }

    private Shown shown(StoredProduct p, boolean mine) {
        return new Shown(p.getUuid(), p.getName(), p.getDescription(), mine ? user.getLogin() : p.getOwner().getLogin(), mine, p.isShared(), p.contents(), null);
    }

    private static Shown shown(OfficialBoosters b) {
        return new Shown(OFFICIAL + b.set().code(), b.set().name(), null, null, false, true, Contents.of(b.plan()), b);
    }

    /** The custom sets the current user can fill a product from. */
    public List<Rated> sets() throws Exception {
        return sets.rated();
    }

    /** The cards and sets the current user can fill a product from. */
    public CardStock stock() throws Exception {
        Map<String, Map<Integer, Rarity>> custom = new HashMap<>();
        for (Rated s : sets()) {
            custom.put(s.uuid(), s.cards());
        }
        return new CardStock(customs.of(user), custom);
    }

    /** What is opened for a table: its cards are those the current user may use. */
    public Product product(String id) throws Exception {
        Shown s = find(id);
        if (s == null) {
            throw new IllegalArgumentException("It is not there any more, or it isn't shared with you.");
        }
        return s.contents().plan().product(s.name(), stock());
    }

    /** What the current user knows of these cards. */
    public Known known(Collection<Integer> cards) {
        return customs.known(user, List.of(cards(cards)));
    }

    /** The names of the custom cards among these that only the current user can use. */
    public List<String> unshared(Collection<Integer> cards) {
        return customs.unshared(user, List.of(cards(cards)));
    }

    private static Cards cards(Collection<Integer> cards) {
        return new Cards(Map.of(), cards.stream().filter(CardRegistry::custom).distinct().collect(Collectors.toMap(c -> c, c -> 1)), List.of());
    }

    /** A copy for the current user, private. */
    public StoredProduct copy(Shown s) throws Exception {
        return service.create(s.name(), s.description(), s.contents());
    }
}
