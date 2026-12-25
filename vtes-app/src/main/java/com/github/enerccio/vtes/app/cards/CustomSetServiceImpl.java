package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.llm.commons.domain.service.TrashService;
import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.engine.Rarity;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;

public class CustomSetServiceImpl extends OwnedServiceImpl<CustomSet, CustomSetRepository> implements CustomSetService {

    private static final int NAME = 60;
    private static final int ABBREVIATION = 12;
    private static final int FORMAT = 40;

    @Autowired
    private TrashService trash;

    @Autowired
    private CustomCardService cards;

    @Autowired
    private CustomCardRepository cardRepository;

    // ---- reading ------------------------------------------------------------------------------------------------

    @Override
    @CommonTxReadOnly
    public List<Counted> own() throws Exception {
        List<Counted> out = new ArrayList<>();
        for (CustomSet s : getRepository().findAll(currentUser)) {
            out.add(new Counted(s, cardRepository.order(s.getId()).size()));
        }
        out.sort(Comparator.comparing((Counted c) -> c.set().getName(), String.CASE_INSENSITIVE_ORDER).thenComparing(c -> c.set().getId()));
        return List.copyOf(out);
    }

    @Override
    @CommonTxReadOnly
    public CustomSet own(String uuid) throws Exception {
        return findForUser(uuid);
    }

    @Override
    @CommonTxReadOnly
    public List<Own> cards(String uuid) throws Exception {
        CustomSet set = findForUser(uuid);
        return set == null ? List.of() : cards.own(getRepository().cards(set));
    }

    @Override
    @CommonTxReadOnly
    public List<Shown> shared() throws Exception {
        List<Shown> out = new ArrayList<>();
        Map<Integer, Published> usable = null;
        for (CustomSet s : getRepository().findShared()) {
            if (s.getOwner().getId().equals(currentUser.getId())) {
                continue;
            }
            usable = usable == null ? usable() : usable;
            Shown shown = shown(s, usable);
            if (!shown.cards().isEmpty()) {
                out.add(shown);
            }
        }
        out.sort(Comparator.comparing(Shown::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Shown::uuid));
        return List.copyOf(out);
    }

    @Override
    @CommonTxReadOnly
    public Shown visible(String uuid) throws Exception {
        CustomSet s = uuid == null ? null : find(find(uuid));
        return s == null || s.isDeleted() || s.getOwner() == null || s.getOwner().isDeleted() || !isMine(s) && !s.isShared() ? null : shown(s, usable());
    }

    @Override
    @CommonTxReadOnly
    public List<Rated> rated() throws Exception {
        List<Rated> out = new ArrayList<>();
        for (Counted c : own()) {
            out.add(rated(c.set(), null, n -> true));
        }
        List<Shown> shared = shared();
        for (Shown s : shared) {
            Set<Integer> usable = s.cards().stream().map(Published::number).collect(Collectors.toSet());
            out.add(rated(find(find(s.uuid())), s.owner(), usable::contains));
        }
        return List.copyOf(out);
    }

    private Rated rated(CustomSet s, String owner, IntPredicate which) throws Exception {
        Map<Integer, Rarity> cards = new LinkedHashMap<>();
        getRepository().cards(s).stream().filter(c -> which.test(c.getNumber())).forEach(c -> cards.put(c.getNumber(), c.getRarity()));
        return new Rated(s.getUuid(), s.getName(), owner, Collections.unmodifiableMap(cards));
    }

    private Map<Integer, Published> usable() throws Exception {
        return cards.usable(currentUser).stream().collect(Collectors.toMap(Published::number, Function.identity()));
    }

    /** Of the set's cards, only those that the user may use: that there are others is not said. */
    private Shown shown(CustomSet s, Map<Integer, Published> usable) throws Exception {
        List<Published> in = getRepository().cards(s).stream().map(c -> usable.get(c.getNumber())).filter(Objects::nonNull).toList();
        return new Shown(s.getUuid(), s.getName(), s.getAbbreviation(), s.getSymbol(), s.getOwner().getLogin(), isMine(s), in);
    }

    // ---- changing -----------------------------------------------------------------------------------------------

    @Override
    @CommonTx
    public CustomSet create(String name) throws Exception {
        CustomSet s = new CustomSet();
        s.setName(name(name));
        return save(s);
    }

    private static String name(String name) {
        String n = Look.line(name, "The set's name", NAME);
        if (n == null) {
            throw new IllegalArgumentException("The set needs a name.");
        }
        return n;
    }

    @Override
    @CommonTx
    public void change(String uuid, String name, String abbreviation, String format) throws Exception {
        CustomSet s = mine(uuid);
        s.setName(name(name));
        s.setAbbreviation(Look.line(abbreviation, "The abbreviation", ABBREVIATION));
        String f = Look.line(format, "The format of the number", FORMAT);
        if (f != null && !f.contains("{position}") && !f.contains("{total}")) {
            throw new IllegalArgumentException("The format needs {position} or {total}, where the card's number and the number of cards are put.");
        }
        s.setFormat(CustomSet.FORMAT.equals(f) ? null : f);
        save(s);
    }

    @Override
    @CommonTx
    public void symbol(String uuid, String symbol) throws Exception {
        CustomSet s = mine(uuid);
        s.setSymbol(symbol);
        save(s);
    }

    @Override
    @CommonTx
    public void share(String uuid, boolean shared) throws Exception {
        CustomSet s = mine(uuid);
        s.setShared(shared);
        save(s);
    }

    @Override
    @CommonTx
    public void add(String uuid, List<String> uuids) throws Exception {
        CustomSet s = mine(uuid);
        List<CustomCard> order = new ArrayList<>(getRepository().cards(s));
        Set<Long> there = order.stream().map(CustomCard::getId).collect(Collectors.toCollection(HashSet::new));
        for (CustomCard c : cards(uuids)) {
            if (there.add(c.getId())) {
                c.setSet(s);
                order.add(c);
            }
        }
        number(order);
    }

    @Override
    @CommonTx
    public void takeOut(Collection<String> uuids) throws Exception {
        for (CustomCard c : cards(uuids)) {
            c.setSet(null);
            c.setPosition(null);
            c.setRarity(null);
            cardRepository.saveWithoutModification(c);
        }
    }

    @Override
    @CommonTx
    public void move(String uuid, Collection<String> uuids, int number) throws Exception {
        List<CustomCard> all = getRepository().cards(mine(uuid));
        Set<String> which = new HashSet<>(uuids);
        List<CustomCard> moved = all.stream().filter(c -> which.contains(c.getUuid())).toList();
        List<CustomCard> order = new ArrayList<>(all.stream().filter(c -> !which.contains(c.getUuid())).toList());
        order.addAll(Math.clamp(number - 1L, 0, order.size()), moved);
        number(order);
    }

    /** Gives the cards their places. Only what changed is written, and not as a change of the card. */
    private void number(List<CustomCard> order) throws Exception {
        for (int i = 0; i < order.size(); i++) {
            CustomCard c = order.get(i);
            c.setPosition(i + 1);
            cardRepository.saveWithoutModification(c);
        }
    }

    @Override
    @CommonTx
    public void rarity(Collection<String> uuids, Rarity rarity) throws Exception {
        for (CustomCard c : cards(uuids)) {
            c.setRarity(rarity);
            cardRepository.saveWithoutModification(c);
        }
    }

    // ---- the trash ----------------------------------------------------------------------------------------------

    @Override
    @CommonTx
    public void trash(String uuid, boolean trashed) throws Exception {
        CustomSet s = find(find(uuid));
        if (s == null || !isMine(s)) {
            throw new IllegalArgumentException("The set is not there any more.");
        }
        if (trashed) {
            delete(s, false);
        } else {
            s.setDeleted(false);
            save(s);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<CustomSet> thrown() throws Exception {
        return getRepository().findDeleted(currentUser);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        CustomSet s = find(find(uuid));
        if (s == null || !isMine(s) || !s.isDeleted()) {
            throw new IllegalArgumentException("The set is not in your trash any more.");
        }
        TrashService.DeleteResult r = trash.deletePermanently(List.of(new CleanupService.EntityKey(CustomSet.class, s.getId())));
        if (r.isBlocked()) {
            throw new IllegalStateException("something still needs it: " + String.join(", ", r.getBlocked().values().iterator().next()));
        }
    }

    private boolean isMine(CustomSet s) {
        return s.getOwner() != null && Objects.equals(s.getOwner().getId(), currentUser.getId());
    }

    private CustomSet mine(String uuid) throws Exception {
        CustomSet s = findForUser(uuid);
        if (s == null) {
            throw new IllegalArgumentException("The set is not there any more, or it is not yours.");
        }
        return s;
    }

    /** These cards of the current user, in this order; one that is not theirs is refused. */
    private List<CustomCard> cards(Collection<String> uuids) throws Exception {
        List<CustomCard> out = new ArrayList<>();
        for (String u : uuids) {
            CustomCard c = cardRepository.findByUuid(u, currentUser);
            if (c == null) {
                throw new IllegalArgumentException("A card is not there any more, or it is not yours.");
            }
            out.add(c);
        }
        return out;
    }
}
