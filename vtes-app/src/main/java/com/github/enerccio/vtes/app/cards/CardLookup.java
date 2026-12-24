package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardSearch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Any card a designer may look at, with its script: their own as it is now, those that others share as they were published last, and the official ones.
 * What others see of a card is what {@link CustomCardService} gives them, asked anew each time.
 */
public class CardLookup {

    /**
     * A card that was found.
     *
     * @param uuid of a custom card, null for an official one
     * @param by   who made it, null for an official one
     * @param mine it is the user's own
     * @param card what its script says; null when that can't be read
     */
    public record Found(int number, String uuid, String name, String by, boolean mine, Ir.CardProgram card) {
    }

    /**
     * A card to be looked at.
     *
     * @param picture its address
     */
    public record Shown(Found card, String script, String picture) {
    }

    private final CardLibrary library;
    private final CustomCardService service;
    private final CustomCards registries;
    private final User user;

    /** @param user of the session */
    public CardLookup(CardLibrary library, CustomCardService service, CustomCards registries, User user) {
        this.library = library;
        this.service = service;
        this.registries = registries;
        this.user = user;
    }

    /** The cards that fit: the user's own, then those that others share, then the official ones; each of them the best fitting name first. */
    public List<Found> find(CardSearch.Query q) throws Exception {
        List<Found> mine = service.own().stream().map(this::found).toList();
        List<Found> theirs = service.shared().stream().map(this::found).toList();
        Map<Integer, Found> custom = new LinkedHashMap<>();
        mine.forEach(f -> custom.put(f.number(), f));
        theirs.forEach(f -> custom.put(f.number(), f));
        CardSearch search = registries.search(registries.with(custom.values().stream().map(Found::card).filter(c -> c != null).toList()));

        List<Found> own = new ArrayList<>();
        List<Found> rest = new ArrayList<>();
        for (Ir.CardProgram p : search.find(q)) {
            Found f = custom.get(p.id());
            (f != null && f.mine() ? own : rest).add(f == null ? new Found(p.id(), null, p.name(), null, false, p) : f);
        }
        if (onlyNamed(q)) { // a card half written is found by its name alone
            List<String> words = Arrays.stream(q.name.split("[\\s,]+")).map(CardNames::key).toList();
            mine.stream().filter(f -> f.card() == null && words.stream().allMatch(CardNames.key(f.name())::contains)).forEach(own::add);
        }
        own.addAll(rest);
        return own;
    }

    private static boolean onlyNamed(CardSearch.Query q) {
        return q.text.isBlank() && q.types.isEmpty() && q.clans.isEmpty() && q.disciplines.isEmpty() && q.sets.isEmpty() && q.rarities.isEmpty();
    }

    private Found found(Own o) {
        return new Found(o.card().getNumber(), o.card().getUuid(), o.card().getName(), user.getLogin(), true, read(o.card().getNumber(), o.card().getDraft()));
    }

    private Found found(Published p) {
        return new Found(p.number(), p.uuid(), p.name(), p.owner(), p.mine(), read(p.number(), p.version().getScript()));
    }

    private Ir.CardProgram read(int number, String script) {
        CardScripts.Result r = registries.compiled(number, script);
        return r.ok() ? r.scripts().cards().getFirst() : null;
    }

    /** The card as it is now, null when it isn't there for the user any more. */
    public Shown show(Found card) throws Exception {
        if (card.uuid() == null) {
            return new Shown(card, ScriptText.official(card.card()), "card-image/" + card.number() + ".jpg");
        }
        Own own = service.own(card.uuid());
        if (own != null) {
            return new Shown(found(own), own.card().getDraft(), "card-image/draft/" + card.uuid() + ".jpg");
        }
        Published p = service.visible(card.uuid());
        return p == null ? null : new Shown(found(p), p.version().getScript(), "card-image/" + p.number() + ".jpg");
    }

    /** An official card. */
    public static Found official(Ir.CardProgram card) {
        return new Found(card.id(), null, card.name(), null, false, card);
    }

    /** What the official cards can be asked for. */
    public List<String> clans() {
        return library.search().clans();
    }
}
