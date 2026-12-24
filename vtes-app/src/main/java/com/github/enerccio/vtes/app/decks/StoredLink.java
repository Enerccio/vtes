package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.model.BaseEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * A link that shows a deck as it is now to anyone who has it, without a login. Revoking it deletes it. The token is kept as it is, so that the owner
 * can copy the link again: whoever can read this table can read the deck too.
 */
@Entity
@Table(name = "deck_links")
public class StoredLink extends BaseEntity {

    /** Null only while the platform's cleanup removes both. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deckId")
    @CleanupReference(CleanupReference.Policy.OWNED_BY)
    private StoredDeck deck;

    @Column(nullable = false)
    private String token;

    /** From when on it shows nothing any more, null for never. */
    @Column
    private Date expires;

    /** It names the owner, by login, as the deck's author. */
    @Column(nullable = false)
    private boolean withLogin;

    /** It shows the deck's description. */
    @Column(nullable = false)
    private boolean withAbout;

    /** The numbers of the owner's custom cards it shows with name and text, separated by commas. */
    @Lob
    private String cards;

    public StoredDeck getDeck() {
        return deck;
    }

    void setDeck(StoredDeck deck) {
        this.deck = deck;
    }

    public String getToken() {
        return token;
    }

    void setToken(String token) {
        this.token = token;
    }

    public Date getExpires() {
        return expires;
    }

    void setExpires(Date expires) {
        this.expires = expires;
    }

    public boolean expired() {
        return expires != null && !expires.after(new Date());
    }

    public boolean isWithLogin() {
        return withLogin;
    }

    void setWithLogin(boolean withLogin) {
        this.withLogin = withLogin;
    }

    public boolean isWithAbout() {
        return withAbout;
    }

    void setWithAbout(boolean withAbout) {
        this.withAbout = withAbout;
    }

    public Set<Integer> cards() {
        return cards == null || cards.isEmpty() ? Set.of() : Arrays.stream(cards.split(",")).map(Integer::valueOf).collect(Collectors.toCollection(TreeSet::new));
    }

    void cards(Collection<Integer> numbers) {
        cards = new TreeSet<>(numbers).stream().map(String::valueOf).collect(Collectors.joining(","));
    }
}
