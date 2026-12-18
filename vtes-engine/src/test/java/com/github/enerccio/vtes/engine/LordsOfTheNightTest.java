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

/** Lords of the Night (2007) and its promos of June 2007: every card runs, a scenario for each kernel piece it brought. */
class LordsOfTheNightTest {

    static final Set<String> SETS = Set.of("LotN", "Promo-20070601");

    static List<Card> lotn() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everyLordsOfTheNightCardRuns() {
        assertEquals(List.of(), problems(lotn()));
    }

    /** Paolo Sardenzo: Giovanni get +1 intercept against him, the others none. */
    @Test
    void paoloGivesGiovanniIntercept() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Paolo Sardenzo", 4);
        int mario = s.ready("Bob", "Mario Giovanni", 3);
        int arjun = s.ready("Bob", "Arjun Shah", 3);
        s.turn("Anna", Phase.MINION).until("Anna: Paolo Sardenzo bleeds Bob");
        s.pending();
        assertEquals(1, s.g.intercept(mario), log(s));
        assertEquals(0, s.g.intercept(arjun), log(s));
    }

    /** Nakhthorheb: minions with any of your corruption counters cannot block him. */
    @Test
    void nakhthorhebUnblockableByCorrupted() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nakhthorheb", 6);
        int arjun = s.ready("Bob", "Arjun Shah", 3);
        s.c(arjun).kinds.put("corruption@" + s.seat("Anna"), 1);
        s.ready("Bob", "Mario Giovanni", 3);
        s.turn("Anna", Phase.MINION).until("Anna: Nakhthorheb bleeds Bob");
        s.answer("Anna: pass");
        List<String> labels = s.labels();
        assertFalse(labels.stream().anyMatch(l -> l.contains("Arjun Shah blocks")), labels.toString());
        assertTrue(labels.stream().anyMatch(l -> l.contains("Mario Giovanni blocks")), labels.toString());
    }

    /** Hafsa the Watcher: Camarilla vampires burn 1 blood to attempt to block her. */
    @Test
    void hafsaTaxesCamarillaBlockers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hafsa, The Watcher", 6);
        int arjun = s.ready("Bob", "Arjun Shah", 3);
        s.turn("Anna", Phase.MINION).until("Anna: Hafsa, The Watcher bleeds Bob");
        s.until("Bob: Arjun Shah blocks");
        assertEquals(2, s.c(arjun).counters(), log(s));
    }

    /** Seterpenre: Master: Discipline cards give him their Discipline but no capacity. */
    @Test
    void seterpenreGainsNoCapacity() {
        Scenario s = Scenario.table("Anna", "Bob");
        int seter = s.ready("Anna", "Seterpenre", 5);
        int before = s.g.capacity(seter);
        s.on("Anna", "Auspex", seter);
        assertEquals(before, s.g.capacity(seter));
        assertTrue(s.g.has(seter, new com.github.enerccio.vtes.cards.DisciplineLevel(
                com.github.enerccio.vtes.cards.Discipline.AUSPEX, false)));
    }

    /** Khazar's Diary with 7 counters: Giovanni get superior Necromancy. */
    @Test
    void khazarsDiaryGivesSuperiorNecromancy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lia = s.ready("Anna", "Lia Milliner", 3);
        int diary = s.card("Anna", "Khazar's Diary (Endless Night)", Zone.IN_PLAY);
        var nec = new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.NECROMANCY, true);
        s.g.card(diary).counters = 6;
        assertFalse(s.g.has(lia, nec));
        s.g.card(diary).counters = 7;
        assertTrue(s.g.has(lia, nec));
    }

    /** Therbold Realty: locations cost you 1 less pool. */
    @Test
    void therboldRealtyDiscountsLocations() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lia Milliner", 3);
        s.card("Anna", "Therbold Realty", Zone.IN_PLAY);
        s.hand("Anna", "Carver's Meat Packing and Storage");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MASTER).run("Anna: play Carver's Meat Packing and Storage");
        assertEquals(pool, s.pool("Anna"), log(s));
    }

    /** Dream World [PRE]: each of your minions gets +1 bleed for the rest of the turn. */
    @Test
    void dreamWorldRaisesEveryBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.ready("Anna", "Lia Milliner", 3);
        s.hand("Anna", "Dream World");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Dream World [PRE]", "Anna: Lia Milliner bleeds Bob");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Urban Jungle: blood hunt referendums get 2 more votes against. */
    @Test
    void urbanJungleVotesAgainstTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Ayelech", 4);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon);
        s.card("Anna", "Urban Jungle", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: Trevon Parker blocks",
                "Bob: Trevon Parker diablerises Ayelech");
        assertTrue(s.g.log().contains("the referendum fails, 0 to 2"), log(s));
    }

    /** Preternatural Strength: its vampire cannot play Torn Signpost. */
    @Test
    void preternaturalStrengthBansTornSignpost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int domenic = s.ready("Anna", "Domenic Giovanni", 4);
        s.on("Anna", "Preternatural Strength", domenic);
        s.hand("Anna", "Torn Signpost");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Torn Signpost")), s.labels().toString());
    }

    /** Target Head: the opposing minion may discard one combat card to cancel it. */
    @Test
    void targetHeadCancelledByOneDiscard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Domenic Giovanni", 4);
        s.ready("Bob", "Mario Giovanni", 3);
        s.hand("Anna", "Target Head");
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Domenic Giovanni bleeds Bob", "Bob: Mario Giovanni blocks",
                "Anna: play Target Head with Domenic Giovanni", "Bob: discard Dodge to cancel Target Head");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Target Head is cancelled")), log(s));
        assertTrue(s.g.log().contains("Bob discards Dodge"), log(s));
    }

    /** Eyes of Blades chosen as a strike is not replaced until its player's next unlock phase. */
    @Test
    void eyesOfBladesWaitsForTheUnlockPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Domenic Giovanni", 4);
        s.ready("Bob", "Colin Flynn", 3);
        s.hand("Bob", "Eyes of Blades");
        s.library("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Domenic Giovanni bleeds Bob", "Bob: Colin Flynn blocks",
                "Bob: strike with Eyes of Blades");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Colin Flynn dodges")), log(s));
        assertEquals(0, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), log(s));
    }

    private static int put(Scenario s, String player, int id, Zone zone, int blood) {
        int iid = s.g.newCard(id, s.seat(player), zone);
        s.g.card(iid).counters = blood;
        return iid;
    }
}
