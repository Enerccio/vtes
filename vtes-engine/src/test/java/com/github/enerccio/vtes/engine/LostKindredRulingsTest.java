package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Lost Kindred, each a scenario. */
class LostKindredRulingsTest {

    private static boolean offered(Scenario s, int seat, String label) {
        return s.asked.stream().anyMatch(q -> q.seat() == seat && q.options().stream().anyMatch(o -> o.label().contains(label)));
    }

    /**
     * A minion who maneuvered with Blade of Bellona may still use Blessed Blade to strike with it as the initial strike
     * (ANK 20180704, LSJ 20050304).
     */
    @Test
    void blessedBladeAfterBladeOfBellonasManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariel", 6);
        s.on("Anna", "Blade of Bellona", a);
        s.hand("Anna", "Blessed Blade");
        int b = s.ready("Bob", "Badger", 8);
        s.on("Bob", ".44 Magnum", b);
        s.turn("Bob", Phase.MINION).run("Bob: Badger bleeds Anna", "Anna: Ariel blocks", "Bob: .44 Magnum",
                "Anna: use Blade of Bellona", "Bob: .44 Magnum: 2R damage", "Anna: Blessed Blade [VAL]");
        assertTrue(log(s).contains("Ariel strikes: Blessed Blade") || log(s).contains("Blessed Blade"), log(s));
        assertEquals(3, s.c(b).counters, "strength 1 + 1 + 3 with the blade, Badger 8 blood less 5: " + log(s));
    }

    /** Children of Stone [tha] is an equip action (TOM 19960130). */
    @Test
    void childrenOfStoneIsAnEquipAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Chalcedony", 5);
        s.ready("Anna", "Claus Wegener", 4);
        s.hand("Anna", "Children of Stone", ".44 Magnum");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Chalcedony plays Children of Stone [tha]", "Anna: .44 Magnum", "Bob: no block");
        assertTrue(log(s).contains("(equip)"), log(s));
    }

    /** Necrosis's additional damage has the properties of the hand strike's: aggravated with Jean Lisle's (TOM 19960225). */
    @Test
    void necrosisBonusInheritsAggravation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jean Lisle", 8);
        s.hand("Anna", "Necrosis");
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Jean Lisle bleeds Bob", "Bob: Brandon Grime blocks", "Anna: use Jean Lisle",
                "Anna: Necrosis [thn]");
        assertEquals(Zone.TORPOR, s.c(b).zone, log(s));
        assertEquals(6, s.c(b).counters, "3 aggravated: wounded, then 2 blood burned: " + log(s));
    }

    /** Necrosis [THN]: if the strike is dodged, the environmental damage is not applied (ANK 20200517). */
    @Test
    void necrosisDodgedNoEnvironmentalDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Marie-Pierre", 6);
        s.hand("Anna", "Necrosis");
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Marie-Pierre bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Necrosis [THN]",
                "Bob: Dodge");
        assertEquals(8, s.c(b).counters, log(s));
    }

    /** Necrosis [THN]: the environmental damage is not strike damage, so Target Vitals adds nothing to it (ANK 20201228-2). */
    @Test
    void necrosisEnvironmentalNotStrikeDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Marie-Pierre", 6);
        s.hand("Anna", "Necrosis", "Target Vitals");
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Marie-Pierre bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Necrosis [THN]",
                "Anna: Target Vitals");
        assertEquals(2, s.c(b).counters, "3 + 2 from the strike, 1 in the press step: " + log(s));
    }

    /** Righteous Aura is burned before its vampire leaves the ready region: not banished with it (ANK 20180511-1). */
    @Test
    void righteousAuraBurnedBeforeBanishment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariel", 6);
        int aura = s.on("Anna", "Righteous Aura", a);
        s.ready("Bob", "Gitane St. Claire", 8);
        s.hand("Bob", "Banishment");
        s.turn("Bob", Phase.MINION).run("Bob: Gitane St. Claire plays Banishment", "Anna: no block", "Bob: Ariel", "Bob: Gitane St. Claire: 1 vote for");
        assertEquals(Zone.UNCONTROLLED, s.c(a).zone, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(aura).zone, log(s));
    }

    /**
     * Marie-Pierre's ability is used after combat has ended: a card played as the combat would end (Relentless Reaper)
     * comes first (ANK 20180928-2).
     */
    @Test
    void mariePierreAfterCombatWouldEnd() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "George Frederick", 6);
        int mp = s.ready("Anna", "Marie-Pierre", 6);
        s.hand("Anna", "Relentless Reaper");
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: George Frederick bleeds Bob", "Bob: Brandon Grime blocks", "Anna: take the damage",
                "Anna: pass", "Anna: play Relentless Reaper [THN] with George Frederick", "Anna: use Marie-Pierre");
        String l = log(s);
        assertTrue(l.contains("round 2") && l.indexOf("round 2") < l.indexOf("combat: Marie-Pierre and Brandon Grime"), l);
        assertTrue(s.c(mp).locked, l);
    }

    /**
     * Marie-Pierre entering combat with her ability is not acting: no Obedience for the opponent, though she is younger
     * (ANK 20180929).
     */
    @Test
    void mariePierreIsNotActing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "George Frederick", 6);
        s.ready("Anna", "Marie-Pierre", 6);
        s.ready("Bob", "Truman", 8);
        s.hand("Bob", "Obedience");
        s.turn("Anna", Phase.MINION).run("Anna: George Frederick bleeds Bob", "Bob: Truman blocks", "Anna: use Marie-Pierre");
        assertTrue(log(s).contains("combat: Marie-Pierre and Truman"), log(s));
        assertFalse(offered(s, 1, "Obedience"), DeckRulingsTest.asked(s));
    }

    /**
     * Marie-Pierre's combat drops the effects that end combat and then do something after it, Form of Mist [PRO]'s
     * continuation included (LSJ 19980109, RTR 20020501, ANK 20180928-2).
     */
    @Test
    void mariePierreDropsFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "George Frederick", 6);
        s.ready("Anna", "Marie-Pierre", 6);
        s.ready("Bob", "Badger", 8);
        s.hand("Bob", "Form of Mist");
        int before = s.pool("Anna");
        s.turn("Bob", Phase.MINION).run("Bob: Badger bleeds Anna", "Anna: George Frederick blocks", "Bob: Form of Mist [PRO]",
                "Anna: use Marie-Pierre");
        assertTrue(log(s).contains("combat: Marie-Pierre and Badger"), log(s));
        assertEquals(before, s.pool("Anna"), "no continuation, no bleed: " + log(s));
    }

    /** Michaela's cancel only while she is in combat herself (ANK 20221021). */
    @Test
    void michaelaOnlyInHerCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Michaela", 6);
        s.ready("Anna", "Ariel", 6);
        s.ready("Bob", "Badger", 8);
        s.hand("Bob", "Immortal Grapple");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Badger blocks", "Bob: play Immortal Grapple");
        assertTrue(log(s).contains("Immortal Grapple"), log(s));
        assertFalse(offered(s, 0, "use Michaela"), DeckRulingsTest.asked(s));
    }

    /** Verbruch's "as he enters play" search comes before the contest with another Verbruch (LSJ 20080526). */
    @Test
    void verbruchBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bobs = s.ready("Bob", "Verbruch", 5);
        int v = s.uncontrolled("Anna", "Verbruch", 5);
        s.crypt("Anna", "Claus Wegener");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Verbruch to the ready region", "Anna: use Verbruch \"search\"", "Anna: Claus Wegener");
        assertTrue(s.g.player(0).zone(Zone.UNCONTROLLED).stream().anyMatch(i -> s.g.name(i).equals("Claus Wegener")), log(s));
        assertEquals(Zone.CONTESTED, s.c(v).zone, log(s));
        assertEquals(Zone.CONTESTED, s.c(bobs).zone, log(s));
    }
}
