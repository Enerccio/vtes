package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Anarchs (2003) and its promos: every card runs, and a scenario for each kernel piece it brought. */
class AnarchsTest {

    /** Not yet: Brinksmanship (withdrawing from the game is not built). */
    static final Set<String> LEFT_OUT = Set.of("Brinksmanship");

    static List<Card> an() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("Anarchs") || c.inSet("Promo-20021101") || c.inSet("Promo-20021201")
                || c.inSet("Promo-20030307")).toList();
    }

    @Test
    void everyAnarchsCardRuns() {
        List<Card> cards = an().stream().filter(c -> !LEFT_OUT.contains(c.name())).toList();
        assertEquals(261, cards.size());
        assertEquals(List.of(), problems(cards));
    }

    /** A card by its id: an advanced vampire and its base share a name. */
    private static int put(Scenario s, String player, int id, Zone zone, int blood) {
        int iid = s.g.newCard(id, s.seat(player), zone);
        s.g.card(iid).counters = blood;
        return iid;
    }

    /**
     * Merging (Rulebook p. 36): 4 transfers and 1 pool in the influence phase move the advanced Lucita from the
     * uncontrolled region onto the base one in play; the pair is one vampire, the advanced card's text applies, its
     * [MERGED] title too, and the blood on the incoming card is burned.
     */
    @Test
    void lucitaMergesInTheInfluencePhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = put(s, "Anna", 200874, Zone.READY, 4);
        int adv = put(s, "Anna", 200875, Zone.UNCONTROLLED, 2);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Lucita with Lucita");
        assertEquals(adv, s.c(base).merged, log(s));
        assertEquals(Zone.STORED, s.c(adv).zone, log(s));
        assertEquals(0, s.c(adv).counters());
        assertEquals("archbishop", s.g.title(base), log(s));
        assertEquals(8, s.g.capacity(base));
        assertEquals(9, s.pool("Anna"));
    }

    /** Gift of Experience: the other version of the vampire comes from the crypt and is merged with it. */
    @Test
    void giftOfExperienceMergesFromTheCrypt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int base = put(s, "Anna", 200874, Zone.READY, 4);
        int adv = put(s, "Anna", 200875, Zone.CRYPT, 0);
        s.hand("Anna", "Gift of Experience");
        s.turn("Anna", Phase.MASTER).run("Anna: play Gift of Experience", "Anna: Lucita");
        assertEquals(adv, s.c(base).merged, log(s));
        assertTrue(s.c(base).locked(), log(s));
    }

    /** Ardan Lane steals 1 more blood with a strike that requires Thaumaturgy: Theft of Vitae [tha] steals 2, not 1. */
    @Test
    void ardanStealsMoreWithThaumaturgy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Ardan Lane", 3);
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ardan Lane blocks",
                "Bob: strike with Theft of Vitae [tha]");
        assertEquals(3, s.c(tamoszius).counters(), log(s));
    }

    /** Boss Callihan cannot rescue other vampires from torpor. */
    @Test
    void bossCallihanCannotRescue() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Boss Callihan", 5);
        s.ready("Anna", "Tamoszius", 5);
        s.torpor("Anna", "Ayelech", 1);
        s.turn("Anna", Phase.MINION);
        s.run();
        assertTrue(s.labels().stream().anyMatch(l -> l.startsWith("Tamoszius rescues")), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Boss Callihan rescues")), s.labels().toString());
    }

    /** Tegyrius, Vizier lets each Camarilla Assamite burn blood for votes, none other. */
    @Test
    void tegyriusBuysVotesForAssamites() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tegyrius = put(s, "Anna", 201353, Zone.READY, 5);
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        assertEquals(1, ReferendumTask.bloodVotes(s.g, tegyrius));
        assertEquals(0, ReferendumTask.bloodVotes(s.g, tamoszius));
    }

    /** Gambit Accepted: ousted, its player gives the predator an additional victory point. */
    @Test
    void gambitAcceptedGivesAnExtraPoint() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.card("Bob", "Gambit Accepted", Zone.IN_PLAY);
        s.pool("Bob", 1);
        s.burnPool("Bob", 1);
        assertTrue(s.ousted("Bob"));
        int pred = s.g.predator(s.seat("Bob"));
        assertEquals(Vp.of(2), s.g.player(pred).vp, log(s));
    }

    /** A minion may have only one haven. */
    @Test
    void oneHavenEach() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", "Body Bag", v);
        int rv = s.card("Anna", "Highway Haven: RV", Zone.HAND);
        assertFalse(Rearrange.mayHold(s.g, rv, v));
    }

    /** The Eye of Hazimel cannot be moved while its bearer is ready. */
    @Test
    void eyeOfHazimelStays() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Tamoszius", 5);
        int other = s.ready("Anna", "Ayelech", 5);
        int eye = s.on("Anna", "Eye of Hazimel", v);
        s.g.putOn(eye, other);
        assertEquals(v, s.c(eye).host, log(s));
    }

    /** Damage from the Sword of Nuln costs twice the blood to mend. */
    @Test
    void swordOfNulnDoublesTheMend() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int ardan = s.ready("Bob", "Ardan Lane", 3);
        s.on("Bob", "Sword of Nuln", ardan);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ardan Lane blocks",
                "Bob: Sword of Nuln: strength damage");
        assertEquals(1, s.c(tamoszius).counters(), log(s));
    }

    /** Combat cards Nedal plays are not replaced until his controller's next unlock phase. */
    @Test
    void nedalReplacesAtUnlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", ".44 Magnum", tamoszius); // Fast Hands needs a weapon to steal (RTR 19980928)
        s.ready("Bob", "Nedal, The Careless", 1);
        int fh = s.card("Bob", "Fast Hands", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Nedal, The Careless blocks",
                "Bob: strike with Fast Hands [cel]", "Bob: .44 Magnum");
        assertTrue(s.g.delayed.stream().anyMatch(d -> d.card() == fh && d.timing().equals("unlock_phase")), log(s));
    }
}
