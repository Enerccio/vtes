package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Unaligned (2014) and the Storyline Rewards promos of February 2015: every card runs, a scenario for each kernel piece it brought. */
class TheUnalignedTest {

    static List<Card> theUnaligned() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("TU") || c.sets().stream().anyMatch(p -> p.startsWith("Promo-201502"))).toList();
    }

    @Test
    void everyTheUnalignedCardRuns() {
        assertEquals(List.of(), problems(theUnaligned()));
    }

    /** Dam the Heart's River [qui]: each strike against the opposing minion inflicts +1 damage. */
    @Test
    void damTheHeartsRiver() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enam", 5);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        s.hand("Anna", "Dam the Heart's River");
        s.turn("Anna", Phase.MINION).run("Anna: Enam bleeds Bob", "Bob: Brandon Grime blocks", "Anna: play Dam the Heart's River [qui]");
        assertEquals(2, s.c(bob).counters, log(s) + s.g.lastingAlive());
    }

    /** Suspension of Disbelief [CHI]: a card reducing the bleed costs 1 more blood (Ophidian Gaze [ser]). */
    @Test
    void suspensionOfDisbeliefTaxesBounces() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Iago Castille", 5);
        int e = s.ready("Bob", "Abdelsobek", 3);
        s.hand("Anna", "Suspension of Disbelief");
        s.hand("Bob", "Ophidian Gaze");
        int pool = s.g.player(1).pool;
        s.turn("Anna", Phase.MINION).run("Anna: Iago Castille plays Suspension of Disbelief [CHI]", "Bob: no block",
                "Bob: play Ophidian Gaze [pre][ser] with Abdelsobek");
        assertEquals(2, s.c(e).counters, log(s));
        assertEquals(pool, s.g.player(1).pool, log(s));
    }

    /** Nar-Sheptha: while she is in combat the opposing minion is considered the acting minion. */
    @Test
    void narSheptha() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lupo = s.ready("Anna", "Lupo Giovanni", 4);
        int n = s.on("Anna", "Nar-Sheptha", lupo);
        s.c(n).counters = 1;
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Lupo Giovanni bleeds Bob", "Bob: Brandon Grime blocks");
        assertTrue(log(s).indexOf("Brandon Grime strikes") < log(s).indexOf("Lupo Giovanni strikes"), log(s));
    }

    /** Spiritual Guidance: a combat card from your ash heap, removed from the game when it would be burned. */
    @Test
    void spiritualGuidance() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lupo Giovanni", 4);
        s.ready("Bob", "Brandon Grime", 4);
        int dodge = s.card("Anna", "Dodge", Zone.ASH_HEAP);
        s.hand("Anna", "Spiritual Guidance");
        s.turn("Anna", Phase.MINION).run("Anna: Lupo Giovanni bleeds Bob", "Bob: Brandon Grime blocks", "Anna: play Spiritual Guidance",
                "Anna: Dodge", "Anna: strike with Dodge");
        assertEquals(Zone.REMOVED, s.c(dodge).zone(), log(s));
    }

    /** The Capuchin: burned, he goes to the uncontrolled region and you get +3 transfers in your next influence phase. */
    @Test
    void capuchinComesBack() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Capuchin, The", 2);
        s.turn("Anna", Phase.MINION);
        s.g.burn(c);
        s.run();
        assertEquals(Zone.UNCONTROLLED, s.c(c).zone(), log(s));
        // the run goes on into the influence phase, where the bonus is added
        assertEquals(Math.min(s.g.turnNumber, 4) + 3, s.g.player(0).transfers, log(s));
    }

    /** Vestgeir plays a political action card from another Methuselah's ash heap, removed from the game afterwards. */
    @Test
    void vestgeirPlaysFromAnotherAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Vestgeir", 5);
        int krc = s.card("Bob", "Kine Resources Contested", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Vestgeir plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Kine Resources Contested: 1 vote for");
        assertEquals(Zone.REMOVED, s.c(krc).zone(), log(s));
    }
}
