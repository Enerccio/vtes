package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bargains (docs/design.md, Bots → Bargains): the engine asks for them, keeps the promises on record and notes when one
 * is broken, but never stops a player from breaking one (the rules don't enforce table deals).
 */
class BargainsTest {

    private static Scenario table() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 4);
        s.g.bargains(true);
        return s;
    }

    /** The turn player offers a truce, the prey accepts: two promises for the turn, on public record. */
    @Test
    void aTruceIsStruck() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: accept");
        assertEquals(2, s.g.promises.size());
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Anna and Bob strike a truce")));
        assertTrue(Bargains.active(s.g, s.seat("Anna"), Bargains.NO_BLEED, s.seat("Bob")));
        assertTrue(Bargains.active(s.g, s.seat("Bob"), Bargains.NO_BLOCK, s.seat("Anna")));
        // the promises last the turn only
        s.g.turnNumber++;
        assertFalse(Bargains.active(s.g, s.seat("Anna"), Bargains.NO_BLEED, s.seat("Bob")));
    }

    /** A bleed against the promise is still a legal action: the engine records the promise as broken. */
    @Test
    void aBleedBreaksTheTruce() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: accept", "Anna: Ayelech bleeds Bob");
        assertEquals(29, s.pool("Bob")); // Ayelech bleeds for 1
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Anna breaks the bargain with Bob (no bleed)")));
        assertTrue(s.g.promises.stream().anyMatch(p -> p.broken() && p.kind().equals(Bargains.NO_BLEED)));
    }

    /** The prey blocking the turn player's undirected action breaks its side of it. */
    @Test
    void aBlockBreaksTheTruce() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: accept", "Anna: Ayelech hunts", "Bob: Tamoszius blocks");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Bob breaks the bargain with Anna (no block)")));
    }

    /** When the turn player makes no offer, the prey may; a declined truce is not offered back. */
    @Test
    void thePreyMayOfferAndBeDeclined() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: no offer", "Bob: offer:", "Anna: decline");
        assertTrue(s.g.promises.isEmpty());
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Anna declines the truce")));
        assertEquals(1, s.asked("Bob", "bargain.offer").size());
    }

    /** "I won't bleed you" leaves votes open: the prey accepts only without pool damage by them, and terms that cost it pool break that. */
    @Test
    void theNoPoolClause() {
        for (String to : new String[]{"Bob", "Cid"}) {
            Scenario s = Scenario.table("Anna", "Bob", "Cid");
            s.ready("Anna", "Tamoszius", 4);
            s.ready("Bob", "Ayelech", 3);
            s.hand("Anna", "Kine Resources Contested");
            s.g.bargains(true);
            s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: only if", "Anna: accept");
            assertTrue(Bargains.active(s.g, s.seat("Anna"), Bargains.NO_POOL, s.seat("Bob")));
            assertTrue(Bargains.active(s.g, s.seat("Anna"), Bargains.NO_BLEED, s.seat("Bob")));
            s.until("Anna: Tamoszius plays Kine");
            for (int i = 0; i < 4; i++) {
                s.until("Anna: 1 point to " + (i == 3 ? "Anna" : to));
            }
            s.run();
            assertEquals(to.equals("Bob"), logged(s, "Anna breaks the bargain with Bob (no pool damage by votes)"), s.g.log::toString);
            // a broken truce frees the other side
            assertEquals(!to.equals("Bob"), Bargains.active(s.g, s.seat("Bob"), Bargains.NO_BLOCK, s.seat("Anna")));
        }
    }

    /** What a political action's text may cost somebody: pool burned, stolen or given away by the terms. */
    @Test
    void aTextThatTakesPool() {
        for (String takes : List.of("Kine Resources Contested", "Parity Shift", "Transfer of Power", "Tithings")) {
            assertTrue(Bargains.burnsPool(text(takes)), takes);
        }
        for (String harmless : List.of("Consanguineous Boon", "Political Stranglehold", "Autarkis Persecution")) {
            assertFalse(Bargains.burnsPool(text(harmless)), harmless);
        }
    }

    private static String text(String name) {
        return Scenario.REGISTRY.cards().stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow().traits().text();
    }

    /** The turn player may refuse the clause: no truce, no promises. */
    @Test
    void theNoPoolClauseRefused() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: only if", "Anna: decline");
        assertTrue(s.g.promises.isEmpty());
    }

    /** Off by default: no bargaining questions, so older saved games replay as they were. */
    @Test
    void offByDefault() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertTrue(s.asked("Anna", "bargain.offer").isEmpty());
        assertEquals(29, s.pool("Bob")); // Ayelech bleeds for 1
    }

    // ---- rescues across the table -----------------------------------------------------------------------------------

    /** Five at the table, Anna's turn: Cid (neither her prey nor her predator) has Alice Chen, a prince, in torpor. */
    private static Scenario torpor() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid", "Dan", "Eve");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Anna", "Tamoszius", 3);
        s.torpor("Cid", "Alice Chen", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.g.pleas(true);
        return s;
    }

    private static boolean logged(Scenario s, String text) {
        return s.g.log.stream().anyMatch(l -> l.contains(text));
    }

    /** Begged for nothing, Anna asks for votes, Cid adds the pool clause: the rescue done, the vote is owed. */
    @Test
    void aRescueIsBargainedFor() {
        Scenario s = torpor();
        s.turn("Anna", Phase.MINION).run("Cid: beg Anna to rescue Alice Chen, for nothing", "Anna: only for Cid's votes",
                "Cid: only unless it costs me pool", "Anna: agree to rescue Alice Chen");
        assertTrue(Bargains.active(s.g, s.seat("Anna"), Bargains.RESCUE, s.seat("Cid")));
        assertFalse(Bargains.active(s.g, s.seat("Cid"), Bargains.VOTE_SAFE, s.seat("Anna")), "owed once it is done");
        s.run("Anna: Ayelech rescues Alice Chen", "Anna: Ayelech pays 0");
        assertTrue(logged(s, "Alice Chen is rescued from torpor"));
        assertFalse(Bargains.active(s.g, s.seat("Anna"), Bargains.RESCUE, s.seat("Cid")), "kept");
        assertTrue(Bargains.active(s.g, s.seat("Cid"), Bargains.VOTE_SAFE, s.seat("Anna")));
    }

    /** The turn player's prey and predator aren't asked, nor is anybody without a vampire in torpor. */
    @Test
    void onlyAcrossTheTable() {
        Scenario s = torpor();
        s.torpor("Bob", "Chrysanthemum", 2);
        s.torpor("Eve", "Rosalina Cortez", 2);
        s.turn("Anna", Phase.MINION).run("Cid: ask for nothing");
        assertTrue(s.asked("Bob", "bargain.plea").isEmpty());
        assertTrue(s.asked("Eve", "bargain.plea").isEmpty());
        assertTrue(s.asked("Dan", "bargain.plea").isEmpty());
        assertTrue(s.g.promises.isEmpty());
    }

    /** A rescue promised and not tried by the end of the minion phase is a broken promise. */
    @Test
    void aRescueNotTriedIsABrokenPromise() {
        Scenario s = torpor();
        s.turn("Anna", Phase.MINION).run("Cid: beg Anna to rescue Alice Chen, for nothing", "Anna: agree to rescue Alice Chen",
                "Anna: end the minion phase");
        assertTrue(logged(s, "Anna breaks the bargain with Cid (the rescue)"));
    }

    private static Scenario voting(String price, String... points) {
        Scenario s = torpor();
        s.turn("Anna", Phase.MINION).run("Cid: beg Anna to rescue Alice Chen, for my votes on their next political action" + price,
                "Anna: agree to rescue Alice Chen", "Anna: Ayelech rescues Alice Chen", "Anna: Ayelech pays 0", "Anna: Tamoszius plays Kine");
        for (String p : points) {
            s.until("Anna: 1 point to " + p);
        }
        return s;
    }

    /** Votes for keep the promise, votes against or held back break it. */
    @Test
    void votesKeepOrBreakThePromise() {
        String[] points = {"Bob", "Bob", "Bob", "Dan"};
        Scenario s = voting(" unless", points);
        s.until("Cid: Alice Chen: 2 votes for");
        s.run();
        assertTrue(s.g.promises.stream().anyMatch(p -> p.kind().equals(Bargains.VOTE_SAFE) && p.kept()), s.g.log::toString);

        Scenario against = voting(" unless", points);
        against.until("Cid: Alice Chen: 2 votes against").run();
        assertTrue(logged(against, "Cid breaks the bargain with Anna (the vote)"));

        Scenario held = voting(" unless", points);
        held.run();
        assertTrue(logged(held, "Cid breaks the bargain with Anna (the vote)"));
    }

    /** Terms that cost the voter pool end a promise that excepted them; an open one still holds. */
    @Test
    void thePoolClause() {
        String[] points = {"Cid", "Cid", "Cid", "Bob"};
        Scenario s = voting(" unless", points);
        s.run();
        assertTrue(logged(s, "Cid owes no vote: the terms cost them pool"));
        assertFalse(logged(s, "breaks the bargain"));

        Scenario open = voting("", points);
        open.run();
        assertTrue(logged(open, "Cid breaks the bargain with Anna (the vote)"));
    }
}
