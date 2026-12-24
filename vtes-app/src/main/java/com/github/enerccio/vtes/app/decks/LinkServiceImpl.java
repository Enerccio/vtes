package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCards;
import org.springframework.beans.factory.annotation.Autowired;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

public class LinkServiceImpl implements LinkService {

    /** 192 bits, as 32 characters that need no escaping in an address. */
    private static final int BYTES = 24;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{32}");

    private final SecureRandom random = new SecureRandom();
    private final DeckRepository repository;

    @Autowired
    private DeckService decks;

    @Autowired
    private CustomCardService service;

    @Autowired
    private CustomCards customs;

    @Autowired
    private User currentUser;

    public LinkServiceImpl(DeckRepository repository) {
        this.repository = repository;
    }

    @Override
    @CommonTxReadOnly
    public List<StoredLink> of(String deck) throws Exception {
        return repository.links(own(deck).deck());
    }

    @Override
    @CommonTxReadOnly
    public List<Integer> ownCards(String deck) throws Exception {
        return service.usable(currentUser, own(deck).cards().custom()).stream().filter(CustomCardService.Published::mine).map(CustomCardService.Published::number).toList();
    }

    @Override
    @CommonTx
    public StoredLink create(String deck, Date expires, Tells tells) throws Exception {
        StoredDeck d = own(deck).deck();
        if (repository.links(d).size() >= MOST) {
            throw new IllegalArgumentException("a deck has " + MOST + " links at most; revoke one first");
        }
        if (expires != null && !expires.after(new Date())) {
            throw new IllegalArgumentException("that time is over already");
        }
        byte[] bytes = new byte[BYTES];
        random.nextBytes(bytes);
        StoredLink l = new StoredLink();
        l.setDeck(d);
        l.setToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
        l.setExpires(expires);
        l.setWithLogin(tells.login());
        l.setWithAbout(tells.about());
        List<Integer> mine = ownCards(deck);
        l.cards(tells.cards().stream().filter(mine::contains).toList());
        return repository.saveLink(l);
    }

    @Override
    @CommonTx
    public void revoke(String deck, String uuid) throws Exception {
        for (StoredLink l : repository.links(own(deck).deck())) {
            if (l.getUuid().equals(uuid)) {
                repository.removeLink(l);
            }
        }
    }

    @Override
    @CommonTxReadOnly
    public Linked open(String token) throws Exception {
        StoredLink l = token == null || !TOKEN.matcher(token).matches() ? null : repository.link(token);
        if (l == null || l.expired()) {
            return null;
        }
        StoredDeck deck = l.getDeck();
        Cards cards = repository.versions(deck).getFirst().cards();
        // only what the owner chose is looked up: the page can't tell more than it knows
        Set<Integer> shown = l.cards();
        Map<Integer, Integer> of = new TreeMap<>(cards.library());
        of.putAll(cards.crypt());
        of.keySet().retainAll(shown);
        return new Linked(deck.getName(), l.isWithLogin() ? deck.getOwner().getLogin() : null, l.isWithAbout() ? deck.getDescription() : null, cards,
                Known.official(customs.of(deck.getOwner(), List.of(new Cards(Map.of(), of, List.of())))));
    }

    @Override
    @CommonTx
    public DeckService.Shelved copy(String token) throws Exception {
        Linked l = open(token);
        return l == null ? null : decks.create(l.name(), l.author(), l.about(), l.cards());
    }

    private DeckService.Shelved own(String uuid) throws Exception {
        DeckService.Shelved s = decks.visible(uuid);
        if (s == null || !decks.mine(s.deck())) {
            throw new IllegalArgumentException("the deck is not there any more, or it is not yours");
        }
        return s;
    }
}
