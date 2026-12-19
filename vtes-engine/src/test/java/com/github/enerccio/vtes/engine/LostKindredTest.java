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

/** Lost Kindred (2019): every card runs, a scenario for each kernel piece it brought. */
class LostKindredTest {

    static List<Card> lostKindred() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("LK")).toList();
    }

    @Test
    void everyLostKindredCardRuns() {
        assertEquals(41, lostKindred().size());
        assertEquals(List.of(), problems(lostKindred()));
    }

    /** Chalcedony: cards requiring a Gargoyle cost her 1 fewer blood or pool (Hatchling: 1 blood, not 2). */
    @Test
    void chalcedonyPaysLessForGargoyleCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Chalcedony", 5);
        s.ready("Anna", "Cedric", 3);
        s.ready("Anna", "Ilse", 3);
        s.hand("Anna", "Hatchling");
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Chalcedony plays Hatchling", "Bob: no block");
        assertEquals(4, s.c(c).counters, log(s));
    }

    /** Angelique: while she is ready, Necromancy cards cost Harbingers of Skulls you control 1 fewer blood; not another's. */
    @Test
    void angeliqueMakesNecromancyCheaper() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angelique", 4);
        int k = s.ready("Anna", "Khurshid", 4);
        s.hand("Anna", "Ex Nihilo");
        int m = s.ready("Bob", "Mordechai Ben-Nun", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Khurshid plays Ex Nihilo [nec]", "Bob: no block");
        assertEquals(4, s.c(k).counters, log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Angelique", 4);
        t.ready("Anna", "Brandon Grime", 4);
        int m2 = t.ready("Bob", "Mordechai Ben-Nun", 4);
        t.hand("Bob", "Ex Nihilo");
        t.turn("Bob", Phase.MINION).run("Bob: Mordechai Ben-Nun plays Ex Nihilo [nec]", "Anna: no block");
        assertEquals(3, t.c(m2).counters, "Bob's Harbinger pays in full: " + log(t));
    }

    /** Khurshid: +2 strength, so 3 damage with a hand strike. */
    @Test
    void khurshidStrikesForThree() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Khurshid", 8);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Khurshid bleeds Bob", "Bob: Brandon Grime blocks");
        assertEquals(5, s.c(b).counters, log(s));
    }

    /** Mambo Jeanne: the opposing minion takes 2 environmental damage at strike resolution at close range. */
    @Test
    void mamboJeanneDamagesAtCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mambo Jeanne", 6);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Mambo Jeanne bleeds Bob", "Bob: Brandon Grime blocks");
        assertEquals(5, s.c(b).counters, "1 from her hand strike and 2 environmental: " + log(s));
    }

    /** Gabi: the opposing minion cannot dodge in the first round. */
    @Test
    void gabiStopsDodges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gabi", 6);
        s.ready("Bob", "Brandon Grime", 8);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Gabi bleeds Bob", "Bob: Brandon Grime blocks");
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Dodge"))), log(s));
    }

    /** Hecate: after a successful bleed, the top card of the bled Methuselah's library may be burned. */
    @Test
    void hecateMillsAfterABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hecate", 6);
        s.library("Bob", "Dodge", "Deflection");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Hecate bleeds Bob", "Bob: no block", "Anna: yes");
        assertEquals(1, s.g.player(s.seat("Bob")).zone(Zone.LIBRARY).size(), log(s));
        assertEquals(1, s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).size(), log(s));
    }

    /** Porphyry: +2 bleed against a Methuselah who controls a location. */
    @Test
    void porphyryBleedsMoreAgainstALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Porphyry", 4);
        s.ready("Anna", "Claus Wegener", 3);
        s.ready("Bob", "Brandon Grime", 8);
        s.card("Bob", "Elysium: The Arboretum", Zone.IN_PLAY);
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Porphyry bleeds Bob", "Bob: no block");
        assertEquals(before - 3, s.pool("Bob"), log(s));
    }

    /** Sheela Na Gig locks to give an acting Tremere antitribu +1 bleed. */
    @Test
    void sheelaNaGigBoostsABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sheela Na Gig", 2);
        s.ready("Anna", "Kurt Strauss", 8);
        s.ready("Bob", "Brandon Grime", 8);
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Kurt Strauss bleeds Bob", "Bob: no block", "Anna: use Sheela Na Gig");
        assertEquals(before - 2, s.pool("Bob"), log(s));
    }

    /** Verbruch: as he enters play, a Tremere from the crypt goes to the uncontrolled region. */
    @Test
    void verbruchFetchesATremere() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.uncontrolled("Anna", "Verbruch", 5);
        s.crypt("Anna", "Cedric", "Claus Wegener");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Verbruch to the ready region", "Anna: use Verbruch \"search\"", "Anna: Claus Wegener");
        assertEquals(Zone.READY, s.c(v).zone(), log(s));
        assertTrue(s.g.player(0).zone(Zone.UNCONTROLLED).stream().anyMatch(i -> s.g.name(i).equals("Claus Wegener")), log(s));
    }

    /** Viri gets +1 strength while Zizi is in your ready region, and Zizi then locks to unlock a Blood Brother of the circle. */
    @Test
    void viriAndZizi() {
        Scenario s = Scenario.table("Anna", "Bob");
        int viri = s.ready("Anna", "Viri", 3);
        s.ready("Anna", "Zizi", 3);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Viri bleeds Bob", "Bob: Brandon Grime blocks");
        assertEquals(6, s.c(b).counters, "2 damage: " + log(s));
        assertTrue(s.c(viri).locked, log(s));
        s.run("Anna: use Zizi", "Anna: Viri");
        assertFalse(s.c(viri).locked, log(s));
    }

    /** Dorka enters combat with a minion of the prey as a (D) action. */
    @Test
    void dorkaEntersCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dorka", 4);
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Dorka action: enter combat", "Anna: Bob", "Anna: Brandon Grime", "Bob: no block");
        assertTrue(log(s).contains("combat: Dorka and Brandon Grime") || log(s).contains("combat: Brandon Grime and Dorka"), log(s));
    }

    /** Castiel equips with a melee weapon from hand before range when he has none. */
    @Test
    void castielEquipsBeforeRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Castiel", 6);
        s.hand("Anna", "Meat Hook");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Castiel bleeds Bob", "Bob: Brandon Grime blocks", "Anna: use Castiel", "Anna: Meat Hook");
        assertTrue(log(s).contains("Castiel is equipped with Meat Hook"), log(s));
    }

    /** Jean Lisle burns 1 blood to make his hand strikes aggravated that round. */
    @Test
    void jeanLisleAggravatedHandStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int j = s.ready("Anna", "Jean Lisle", 6);
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Jean Lisle bleeds Bob", "Bob: Brandon Grime blocks", "Anna: use Jean Lisle");
        assertTrue(log(s).contains("Brandon Grime is wounded and goes to torpor"), "aggravated: " + log(s));
    }

    /** Marie-Pierre locks after another Samedi's combat to enter combat with the opposing minion. */
    @Test
    void mariePierreFollowsUp() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        int mp = s.ready("Anna", "Marie-Pierre", 6);
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Abebe bleeds Bob", "Bob: Brandon Grime blocks", "Anna: use Marie-Pierre");
        assertTrue(s.c(mp).locked, log(s));
        assertTrue(log(s).contains("combat: Marie-Pierre and Brandon Grime"), log(s));
    }

    /** Michaela burns 1 blood to cancel a grapple card played by the opposing minion, its cost not paid. */
    @Test
    void michaelaCancelsAGrapple() {
        Scenario s = Scenario.table("Anna", "Bob");
        int m = s.ready("Anna", "Michaela", 6);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.hand("Bob", "Immortal Grapple");
        s.turn("Anna", Phase.MINION).run("Anna: Michaela bleeds Bob", "Bob: Brandon Grime blocks", "Bob: play Immortal Grapple",
                "Anna: use Michaela");
        assertTrue(log(s).contains("Immortal Grapple is cancelled, its cost not paid"), log(s));
        assertEquals(4, s.c(m).counters, "1 blood, 1 damage: " + log(s));
    }

    /** Nuriel: +1 damage with melee weapons, and an optional additional strike in the first round. */
    @Test
    void nurielStrikesTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int n = s.ready("Anna", "Nuriel", 8);
        s.on("Anna", "Meat Hook", n);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Nuriel bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Meat Hook");
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == 0 && q.options().stream().anyMatch(o -> o.label().contains("additional"))),
                DeckRulingsTest.asked(s));
        assertTrue(s.c(b).counters <= 5, "3 from the hook: " + log(s));
    }

    /** Achilles' Heel: while its vampire is in torpor, Blood Brothers of the chosen circle bleed its controller for 1 more. */
    @Test
    void achillesHeel() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ilse", 6);
        s.hand("Anna", "Achilles' Heel");
        s.torpor("Bob", "Brandon Grime", 2);
        s.turn("Anna", Phase.MASTER).run("Anna: play Achilles' Heel", "Anna: Brandon Grime", "Anna: Torrance");
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Ilse bleeds Bob");
        assertEquals(before - 2, s.pool("Bob"), log(s));
    }

    /** Alvusia: counters for each Tremere and Gargoyle; one burned for a slave Gargoyle's +1 bleed. */
    @Test
    void alvusiaBoostsASlave() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rusticus", 4);
        s.ready("Anna", "Claus Wegener", 4);
        s.hand("Anna", "Alvusia");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MASTER).run("Anna: play Alvusia");
        int a = s.g.cards.stream().filter(x -> s.g.name(x.iid).equals("Alvusia")).findFirst().orElseThrow().iid;
        assertEquals(2, s.c(a).counters, log(s));
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Rusticus bleeds Bob", "Anna: use Alvusia", "Anna: Rusticus", "Anna: bleed", "Bob: no block");
        assertEquals(before - 2, s.pool("Bob"), log(s));
        assertEquals(1, s.c(a).counters, log(s));
    }

    /** Blessed Blade [val]: a melee weapon strike at +2. */
    @Test
    void blessedBladeStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Castiel", 6);
        s.on("Anna", "Meat Hook", c);
        s.hand("Anna", "Blessed Blade");
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Castiel bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Blessed Blade [val]");
        assertEquals(4, s.c(b).counters, "strength 1 + 1 + 2: " + log(s));
    }

    /** Blessings of the Loa: a Samedi with capacity 4 or more bleeds the prey for 1 more for each vampire the prey has in torpor. */
    @Test
    void blessingsOfTheLoa() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        s.card("Anna", "Blessings of the Loa", Zone.IN_PLAY);
        s.ready("Bob", "Brandon Grime", 8);
        s.torpor("Bob", "Claus Wegener", 1);
        s.torpor("Bob", "Kurt Strauss", 1);
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Abebe bleeds Bob", "Bob: no block");
        assertEquals(before - 3, s.pool("Bob"), log(s));
    }

    /** Blood Buff: a Blood Brother with basic Sanguinus gets the superior level. */
    @Test
    void bloodBuff() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Viri", 3);
        s.hand("Anna", "Blood Buff");
        s.turn("Anna", Phase.MASTER).run("Anna: play Blood Buff", "Anna: Viri");
        assertTrue(s.g.has(k, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.SANGUINUS, true)), log(s));
    }

    /** Camaraderie [SAN]: another ready unlocked Blood Brother of the circle, -3 bleed. */
    @Test
    void camaraderie() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 8);
        s.ready("Bob", "Truman", 6);
        s.ready("Bob", "Ilse", 6);
        s.hand("Bob", "Camaraderie");
        s.library("Bob", "Dodge");
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Brandon Grime bleeds Bob", "Bob: play Camaraderie [SAN] with Truman");
        assertEquals(before, s.pool("Bob"), log(s));
    }

    /** Children of Stone [tha]: equip from hand for 1 less. */
    @Test
    void childrenOfStoneEquips() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Chalcedony", 5);
        s.ready("Anna", "Claus Wegener", 4);
        s.hand("Anna", "Children of Stone", ".44 Magnum");
        s.ready("Bob", "Brandon Grime", 8);
        int before = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Chalcedony plays Children of Stone [tha]", "Anna: .44 Magnum", "Bob: no block");
        assertTrue(log(s).contains("equipped with .44 Magnum"), log(s));
        assertEquals(before - 1, s.pool("Anna"), log(s));
    }

    /** Children of Stone [VIS]: a gargoyle creature retainer from the library, employed for 1 less. */
    @Test
    void childrenOfStoneEmploys() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rusticus", 4);
        s.ready("Anna", "Claus Wegener", 4);
        s.hand("Anna", "Children of Stone");
        s.library("Anna", "Dodge", "Razor Bat");
        s.ready("Bob", "Brandon Grime", 8);
        int before = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Rusticus plays Children of Stone [VIS]", "Bob: no block", "Anna: from library", "Anna: Razor Bat");
        assertTrue(log(s).contains("Razor Bat"), log(s));
        assertEquals(before - 1, s.pool("Anna"), log(s));
    }

    /** Disciple of Lazarus: a Harbinger of Skulls from the crypt to the uncontrolled region. */
    @Test
    void discipleOfLazarus() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Khurshid", 8);
        s.hand("Anna", "Disciple of Lazarus");
        s.crypt("Anna", "Claus Wegener", "Mordechai Ben-Nun");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Khurshid plays Disciple of Lazarus", "Bob: no block", "Anna: from crypt", "Anna: Mordechai Ben-Nun");
        assertTrue(s.g.player(0).zone(Zone.UNCONTROLLED).stream().anyMatch(i -> s.g.name(i).equals("Mordechai Ben-Nun")), log(s));
    }

    /** Necrosis [THN]: +2 hand strike, and 1 unpreventable damage in the press step at close range. */
    @Test
    void necrosis() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Marie-Pierre", 6);
        s.hand("Anna", "Necrosis");
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Marie-Pierre bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Necrosis [THN]");
        assertEquals(4, s.c(b).counters, "3 from the strike, 1 in the press step: " + log(s));
    }

    /** Relentless Reaper [THN]: as combat would end, 1 blood for a new round. */
    @Test
    void relentlessReaper() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mp = s.ready("Anna", "Marie-Pierre", 6);
        s.hand("Anna", "Relentless Reaper");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Marie-Pierre bleeds Bob", "Bob: Brandon Grime blocks", "Anna: take the damage", "Anna: pass", "Anna: play Relentless Reaper [THN] with Marie-Pierre");
        assertTrue(log(s).contains("round 2"), log(s) + s.asked.stream().map(Object::toString).toList());
        assertEquals(3, s.c(mp).counters, "1 blood for the new round, 1 damage each round: " + log(s) + s.asked.stream().map(Object::toString).toList());
    }

    /** Righteous Aura: after the opposing minion is sent to torpor, +2 bleed. */
    @Test
    void righteousAura() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariel", 6);
        s.hand("Anna", "Righteous Aura", "Immortal Grapple");
        s.ready("Bob", "Kurt Strauss", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Kurt Strauss blocks", "Anna: play Righteous Aura with Ariel");
        assertTrue(s.c(a).attached.stream().anyMatch(i -> s.g.name(i).equals("Righteous Aura")), log(s));
    }

    /** Unleash the Hounds [VIS]: a unique slave Gargoyle gets +1 bleed for each ready Tremere. */
    @Test
    void unleashTheHounds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Verbruch", 5);
        s.ready("Anna", "Claus Wegener", 4);
        s.ready("Anna", "Cohn Rose", 4);
        s.hand("Anna", "Unleash the Hounds");
        s.ready("Bob", "Brandon Grime", 8);
        int before = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Verbruch bleeds Bob", "Anna: Unleash the Hounds [VIS]", "Bob: no block");
        assertEquals(before - 3, s.pool("Bob"), log(s));
    }

    /** Vengeful Spirit: +1 bleed for the employer, and 1 environmental damage at close range. */
    @Test
    void vengefulSpirit() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Mordechai Ben-Nun", 8);
        s.on("Anna", "Vengeful Spirit", k);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Mordechai Ben-Nun bleeds Bob", "Bob: Brandon Grime blocks");
        assertEquals(6, s.c(b).counters, log(s));
        int before = s.pool("Bob");
        Scenario t = Scenario.table("Anna", "Bob");
        int k2 = t.ready("Anna", "Mordechai Ben-Nun", 8);
        t.on("Anna", "Vengeful Spirit", k2);
        t.ready("Bob", "Brandon Grime", 8);
        int b2 = t.pool("Bob");
        t.turn("Anna", Phase.MINION).run("Anna: Mordechai Ben-Nun bleeds Bob", "Bob: no block");
        assertEquals(b2 - 2, t.pool("Bob"), log(t));
    }

    /** Their Master's Voice: a locked Tremere unlocks a gargoyle creature ally. */
    @Test
    void theirMastersVoice() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 8);
        int c = s.ready("Bob", "Claus Wegener", 4);
        s.c(c).locked = true;
        int cat = s.ready("Bob", "Rock Cat", 4);
        s.c(cat).locked = true;
        s.hand("Bob", "Their Master's Voice");
        s.turn("Anna", Phase.MINION).run("Anna: Brandon Grime bleeds Bob", "Bob: play Their Master's Voice with Claus Wegener", "Bob: Rock Cat");
        assertFalse(s.c(cat).locked, log(s));
    }
}
