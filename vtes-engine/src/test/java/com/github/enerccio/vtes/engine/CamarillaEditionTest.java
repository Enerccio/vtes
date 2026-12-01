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

/** Camarilla Edition (2002) and its 2002 promos: every card runs, and a scenario for each kernel piece it brought. */
class CamarillaEditionTest {

    /**
     * Not ported: Monocle of Clarity (a free question between players, see docs/design.md). Not yet: Will of the Council
     * (its "play a card that requires a prince as if he or she were a prince" needs requirement grants).
     */
    static final Set<String> LEFT_OUT = Set.of("Monocle of Clarity", "Will of the Council");

    static List<Card> ce() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("CE") || c.inSet("Promo-20020201") || c.inSet("Promo-20020704")
                || c.inSet("Promo-20020811")).toList();
    }

    @Test
    void everyCamarillaEditionCardRuns() {
        List<Card> cards = ce().stream().filter(c -> !LEFT_OUT.contains(c.name())).toList();
        assertEquals(547, cards.size());
        assertEquals(List.of(), problems(cards));
    }

    /** Anastasz gets 1 fewer vote from his justicar title while another justicar is ready. */
    @Test
    void anastaszLosesAVoteToAnotherJusticar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anastasz = s.ready("Anna", "Anastasz di Zagreb", 3);
        assertEquals(3, s.g.votes(anastasz));
        s.ready("Bob", "Anneke", 3);
        assertEquals(2, s.g.votes(anastasz));
    }

    /** Maris Streck looks at the top 5 cards of the library and puts them back in the order chosen. */
    @Test
    void marisRearrangesTheLibrary() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Maris Streck", 3);
        s.library("Anna", "Kevlar Vest", "Deflection", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Maris Streck action: rearrange", "Anna: Bonding", "Anna: Kevlar Vest");
        List<String> top = s.g.player(s.seat("Anna")).zone(Zone.LIBRARY).stream().limit(3).map(s.g::name).toList();
        assertEquals(List.of("Bonding", "Kevlar Vest", "Deflection"), top, log(s));
    }

    /** Marlena does not lock when she recruits an ally, and recruits only one each turn. */
    @Test
    void marlenaRecruitsWithoutLocking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 30);
        int marlena = s.ready("Anna", "Marlena", 4);
        s.hand("Anna", "Carlton Van Wyk", "Carlton Van Wyk");
        s.turn("Anna", Phase.MINION).run("Anna: Marlena recruits Carlton Van Wyk");
        assertFalse(s.c(marlena).locked, log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Marlena recruits")), s.labels().toString());
    }
}
