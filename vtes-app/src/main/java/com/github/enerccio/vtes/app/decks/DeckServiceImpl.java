package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.llm.commons.domain.service.TrashService;
import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public class DeckServiceImpl extends OwnedServiceImpl<StoredDeck, DeckRepository> implements DeckService {

    private static final Logger log = LoggerFactory.getLogger(DeckServiceImpl.class);

    @Autowired
    private TrashService trash;

    @Override
    @CommonTxReadOnly
    public List<Shelved> own() throws Exception {
        return shelved(getRepository().findAll(currentUser));
    }

    @Override
    @CommonTxReadOnly
    public List<Shelved> shared() throws Exception {
        return shelved(getRepository().findShared(currentUser));
    }

    private List<Shelved> shelved(List<StoredDeck> decks) throws Exception {
        Map<Long, StoredDeckVersion> current = getRepository().current(decks).stream()
                .collect(Collectors.toMap(v -> v.getDeck().getId(), Function.identity()));
        return decks.stream().filter(d -> current.containsKey(d.getId())).map(d -> new Shelved(d, current.get(d.getId())))
                .sorted(Comparator.comparing((Shelved s) -> s.deck().getName(), String.CASE_INSENSITIVE_ORDER).thenComparing(s -> s.deck().getId())).toList();
    }

    @Override
    @CommonTxReadOnly
    public Shelved visible(String uuid) throws Exception {
        StoredDeck deck = uuid == null ? null : getRepository().findVisible(uuid, currentUser);
        return deck == null ? null : shelved(List.of(deck)).stream().findFirst().orElse(null);
    }

    @Override
    public boolean mine(StoredDeck deck) {
        return deck.getOwner() != null && Objects.equals(deck.getOwner().getId(), currentUser.getId());
    }

    @Override
    @CommonTx
    public Shelved create(String name, String author, String description, Cards cards) throws Exception {
        return create(name, author, description, cards, null);
    }

    @Override
    @CommonTx
    public Shelved create(String name, String author, String description, Cards cards, String plan) throws Exception {
        StoredDeck deck = new StoredDeck();
        deck.setName(free(name, null));
        deck.setAuthor(cut(author));
        deck.setDescription(description);
        deck.setPlan(plan);
        deck = save(deck);
        return new Shelved(deck, version(deck, 1, cards, null));
    }

    @Override
    @CommonTx
    public StoredDeck describe(String uuid, String name, String author, String description, String tags, boolean shared) throws Exception {
        StoredDeck deck = own(uuid);
        deck.setName(free(name, deck));
        deck.setAuthor(cut(author));
        deck.setDescription(description);
        deck.setTags(cut(tags));
        deck.setShared(shared);
        return save(deck);
    }

    @Override
    @CommonTx
    public StoredDeckVersion addVersion(String uuid, Cards cards, String label) throws Exception {
        StoredDeck deck = own(uuid);
        StoredDeckVersion last = getRepository().versions(deck).getFirst();
        if (last.cards().equals(cards)) {
            return last;
        }
        save(deck); // its time of change
        return version(deck, last.getNumber() + 1, cards, label);
    }

    @Override
    @CommonTx
    public Edit edit(String uuid, Integer open, Cards cards) throws Exception {
        StoredDeck deck = own(uuid);
        List<StoredDeckVersion> versions = getRepository().versions(deck);
        StoredDeckVersion last = versions.getFirst();
        // a version somebody named or tested, or that another window saved since, stays as it is
        boolean goesOn = open != null && open == last.getNumber() && last.getLabel() == null && !getRepository().tested(last);
        if (last.cards().equals(cards)) {
            return new Edit(last, goesOn ? open : null);
        }
        save(deck); // its time of change
        if (!goesOn) {
            StoredDeckVersion begun = version(deck, last.getNumber() + 1, cards, null);
            return new Edit(begun, begun.getNumber());
        }
        if (versions.size() > 1 && versions.get(1).cards().equals(cards)) {
            getRepository().removeVersion(last);
            return new Edit(versions.get(1), null);
        }
        last.cards(cards);
        return new Edit(getRepository().saveVersion(last), open);
    }

    @Override
    @CommonTx
    public void built(String uuid, boolean built) throws Exception {
        StoredDeck deck = own(uuid);
        deck.setBuilt(built);
        save(deck);
    }

    private StoredDeckVersion version(StoredDeck deck, int number, Cards cards, String label) throws Exception {
        StoredDeckVersion v = new StoredDeckVersion();
        v.setDeck(deck);
        v.setNumber(number);
        v.setLabel(blank(label));
        v.cards(cards);
        return getRepository().saveVersion(v);
    }

    @Override
    @CommonTxReadOnly
    public List<StoredDeckVersion> versions(String uuid) throws Exception {
        StoredDeck deck = getRepository().findVisible(uuid, currentUser);
        return deck == null ? List.of() : getRepository().versions(deck);
    }

    @Override
    @CommonTx
    public void label(String uuid, int number, String label) throws Exception {
        for (StoredDeckVersion v : getRepository().versions(own(uuid))) {
            if (v.getNumber() == number) {
                v.setLabel(blank(label));
                getRepository().saveVersion(v);
            }
        }
    }

    @Override
    @CommonTx
    public void trash(String uuid, boolean trashed) throws Exception {
        StoredDeck deck = find(find(uuid));
        if (deck == null || !mine(deck)) {
            throw new IllegalArgumentException("The deck is not there any more.");
        }
        if (trashed) {
            delete(deck, false);
        } else {
            deck.setName(free(deck.getName(), deck)); // its name may have been given away since
            deck.setDeleted(false);
            save(deck);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<Thrown> thrown() throws Exception {
        List<Thrown> out = new ArrayList<>();
        for (StoredDeck d : getRepository().findDeleted(currentUser)) {
            out.add(new Thrown(d, getRepository().versions(d).size()));
        }
        return out;
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        StoredDeck deck = find(find(uuid));
        if (deck == null || !mine(deck) || !deck.isDeleted()) {
            throw new IllegalArgumentException("The deck is not in your trash any more.");
        }
        TrashService.DeleteResult r = trash.deletePermanently(List.of(new CleanupService.EntityKey(StoredDeck.class, deck.getId())));
        if (r.isBlocked()) {
            throw new IllegalStateException("something still needs it: " + String.join(", ", r.getBlocked().values().iterator().next()));
        }
    }

    @Override
    @CommonTxReadOnly
    public StoredDeck named(String playingName) {
        int at = playingName.lastIndexOf(" (");
        if (at < 0 || !playingName.endsWith(")")) {
            return null;
        }
        try {
            return getRepository().findByLogin(playingName.substring(at + 2, playingName.length() - 1), playingName.substring(0, at));
        } catch (Exception e) {
            log.warn("The deck {} could not be read: {}", playingName, e.toString());
            return null;
        }
    }

    @Override
    @CommonTxReadOnly
    public List<Cards> lists(StoredDeck deck) {
        try {
            return getRepository().versions(deck).stream().map(StoredDeckVersion::cards).toList();
        } catch (Exception e) {
            log.warn("The versions of the deck {} could not be read: {}", deck.getName(), e.toString());
            return List.of();
        }
    }

    private StoredDeck own(String uuid) throws Exception {
        StoredDeck deck = findForUser(uuid);
        if (deck == null) {
            throw new IllegalArgumentException("The deck is not there any more, or it is not yours.");
        }
        return deck;
    }

    /** The name, with a number when another deck of the user has it. */
    private String free(String wanted, StoredDeck self) throws Exception {
        String name = wanted == null || wanted.isBlank() ? "Unnamed deck" : wanted.replaceAll("\\s+", " ").strip();
        name = name.substring(0, Math.min(name.length(), StoredDeck.LENGTH - 8));
        Set<String> taken = getRepository().findAll(currentUser).stream().filter(d -> self == null || !d.getId().equals(self.getId()))
                .map(StoredDeck::getName).collect(Collectors.toSet());
        String free = name;
        for (int i = 2; taken.contains(free); i++) {
            free = name + " (" + i + ")";
        }
        return free;
    }

    private static String cut(String s) {
        String t = blank(s);
        return t == null ? null : t.substring(0, Math.min(t.length(), StoredDeck.LENGTH));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
