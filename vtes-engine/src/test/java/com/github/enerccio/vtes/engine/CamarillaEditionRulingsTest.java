package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.AnarchsRulingsTest.offered;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rulings of the Camarilla Edition cards (most of them reprints of earlier sets), one scenario each where no other
 * scenario covers them.
 */
class CamarillaEditionRulingsTest {

    static int line(Scenario s, String text) {
        for (int i = 0; i < s.g.log.size(); i++) {
            if (s.g.log.get(i).contains(text)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Blood Fury: the opposing weapon strike inflicts no damage, but the Bomb's damage to its own bearer is environmental
     * and still comes (LSJ 19980216, LSJ 19970801).
     */
    @Test
    void bloodFuryLeavesTheBombsSelfDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 9);
        s.on("Anna", "Bomb", hector);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Blood Fury");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Bomb: 5R damage", "Bob: strike with Blood Fury [THA]");
        assertEquals(5 - 1, s.c(gerald).counters, "only Blood Fury's cost: " + log(s));
        assertEquals(9 - 5 - 3, s.c(hector).counters, "its own 5 and Blood Fury's 3: " + log(s));
    }

    /** Blood Rage: the same, a hand strike with no bonus at [tha] (LSJ 19980216). */
    @Test
    void bloodRageLeavesTheBombsSelfDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 9);
        s.on("Anna", "Bomb", hector);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Blood Rage");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Bomb: 5R damage", "Bob: strike with Blood Rage [tha]");
        assertEquals(5, s.c(gerald).counters, log(s));
        assertEquals(9 - 5 - 1, s.c(hector).counters, log(s));
    }

    /** Bomb's damage to its bearer is environmental: Increased Strength's bonus doesn't reach it (LSJ 19970801). */
    @Test
    void bombSelfDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 9);
        int hector = s.ready("Bob", "Hector Sosa", 9);
        s.on("Bob", "Bomb", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: Bomb: 5R damage");
        assertEquals(9 - 5 - 1, s.c(hector).counters, log(s));
        assertEquals(9 - 5, s.c(tamoszius).counters, log(s));
    }

    /** Bomb: a combat-ends strike resolves first, so the Bomb is neither used nor burned (LSJ 19981006). */
    @Test
    void bombNotBurnedWhenCombatEndsFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Majesty");
        int hector = s.ready("Bob", "Hector Sosa", 9);
        int bomb = s.on("Bob", "Bomb", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Hector Sosa blocks",
                "Anna: strike with Majesty [pre]", "Bob: Bomb: 5R damage");
        assertEquals(hector, s.c(bomb).host(), log(s));
        assertEquals(9, s.c(hector).counters, log(s));
        assertEquals(5 - 1, s.c(leumeah).counters, "Majesty's cost only: " + log(s));
    }

    /** Grenade: the same, no damage and not burned (LSJ 20001127-2). */
    @Test
    void grenadeNotBurnedWhenCombatEndsFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Majesty");
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int grenade = s.on("Bob", "Grenade", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Hector Sosa blocks",
                "Anna: strike with Majesty [pre]", "Bob: Grenade: 3R damage");
        assertEquals(hector, s.c(grenade).host(), log(s));
        assertEquals(4, s.c(hector).counters, log(s));
    }

    /** Dragon's Breath Rounds: the gun is not burned when combat ends before its strike resolves (LSJ 19981006). */
    @Test
    void dragonsBreathRoundsNotBurnedWhenCombatEndsFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Majesty");
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int magnum = s.on("Bob", ".44 Magnum", hector);
        s.hand("Bob", "Dragon's Breath Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Hector Sosa blocks",
                "Anna: strike with Majesty [pre]", "Bob: .44 Magnum: 2R damage", "Bob: play Dragon's Breath Rounds");
        assertEquals(hector, s.c(magnum).host(), log(s));
    }

    /**
     * Dragon's Breath Rounds adds 2 aggravated damage, the gun's own 2 stay normal (LSJ 20030419-2): the Kevlar Vest
     * prevents the 2 aggravated, and the 2 normal are mended, so Tamoszius stays ready.
     */
    @Test
    void dragonsBreathRoundsLeavesTheBaseDamageNormal() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 9);
        s.on("Anna", "Kevlar Vest", tamoszius);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.on("Bob", ".44 Magnum", hector);
        s.hand("Bob", "Dragon's Breath Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: .44 Magnum: 2R damage", "Bob: play Dragon's Breath Rounds", "Anna: Kevlar Vest");
        assertEquals(Zone.READY, s.c(tamoszius).zone(), log(s));
        assertEquals(9 - 2, s.c(tamoszius).counters, log(s));
    }

    /** Burst of Sunlight: the damage to the striker is environmental and comes at any range (LSJ 19970801, ANK 20221212). */
    @Test
    void burstOfSunlightHurtsTheStrikerAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Pursuit");
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Burst of Sunlight");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: play Pursuit [cel]", "Bob: strike with Burst of Sunlight [THA]");
        assertTrue(line(s, "range: long") >= 0, log(s));
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), "2 aggravated on himself at long range: " + log(s));
        assertEquals(Zone.TORPOR, s.c(leumeah).zone(), log(s));
    }

    /**
     * Camarilla Exemplary: two copies may choose the same vampire (LSJ 19970707), their blood costs add up
     * (LSJ 19980225), and a blocker with too little blood still blocks, burning what it can (LSJ 19970707).
     */
    @Test
    void camarillaExemplaryTwiceOnOneVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.ready("Anna", "Anson", 3);
        int kathy = s.ready("Bob", "Kathy Glens", 1);
        s.hand("Anna", "Camarilla Exemplary", "Camarilla Exemplary");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Camarilla Exemplary", "Bob: no block", "Anna: Ayelech",
                "Anna: Camarilla Exemplary: 1 vote for");
        s.turn("Anna", Phase.MINION, 3).run("Anna: Anson plays Camarilla Exemplary", "Bob: no block", "Anna: Ayelech",
                "Anna: Camarilla Exemplary: 1 vote for", "Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks");
        assertEquals(2, Statics.of(s.g, "block_cost").stream().filter(e -> e.minion() == ayelech).count(), log(s));
        assertTrue(line(s, "Ayelech is blocked by Kathy Glens") >= 0, "she blocks with 1 blood: " + log(s));
        assertEquals(0, s.c(kathy).counters, log(s));
    }

    /** Archon: a vampire with no blood can still attempt to block its bearer (LSJ 19970707). */
    @Test
    void archonBlockedByAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.on("Anna", "Archon", ayelech);
        s.ready("Bob", "Kathy Glens", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(line(s, "Ayelech is blocked by Kathy Glens") >= 0, log(s));
    }

    /** Kindred Segregation: an ally with a blood cost is kept for 0 pool (RTR 20010711), or burned if its controller wishes (ANK 20190724). */
    @Test
    void kindredSegregationKeepsABloodCostAllyForNothing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int repo = s.ready("Bob", "Repo Man", 2);
        s.hand("Anna", "Kindred Segregation");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kindred Segregation", "Bob: no block",
                "Anna: Kindred Segregation: 1 vote for", "Bob: burn_pool");
        assertEquals(Zone.READY, s.c(repo).zone(), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
        assertTrue(s.asked("Bob", "effect.either").stream().anyMatch(q -> q.options().size() >= 2), "burning it is offered too: " + log(s));
    }

    /** Kindred Segregation can be called with no ally in play (RTR 20010711). */
    @Test
    void kindredSegregationWithNoAllies() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Kindred Segregation");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kindred Segregation",
                "Anna: Kindred Segregation: 1 vote for");
        assertTrue(line(s, "the referendum passes") >= 0, log(s));
    }

    /** Major Boon can't be played on the pool another Major Boon makes you burn: that loss is not a bleed's (RTR 19970630). */
    @Test
    void majorBoonCannotBoonTheFirst() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dave");
        s.ready("Bob", "Bianca", 4);
        s.hand("Anna", "Major Boon");
        s.hand("Dave", "Major Boon");
        s.turn("Bob", Phase.MINION).run("Bob: Bianca bleeds Carl", "Anna: play Major Boon");
        assertTrue(s.pool("Anna") < 30, log(s));
        assertEquals(30, s.pool("Dave"), log(s));
        assertFalse(s.asked.stream().skip(s.asked.stream().map(q -> q.seat()).toList().lastIndexOf(s.seat("Anna")))
                .anyMatch(q -> q.seat() == s.seat("Dave") && q.options().stream().anyMatch(o -> o.label().contains("Major Boon"))),
                log(s));
    }

    /** Two Major Boons in play: only one is burned on a bleed (LSJ 19990218). */
    @Test
    void majorBoonOnlyOnePerBleed() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Carl", "Kathy Glens", 4);
        int b1 = s.card("Anna", "Major Boon", Zone.IN_PLAY);
        int b2 = s.card("Anna", "Major Boon", Zone.IN_PLAY);
        s.c(b1).markedSeat = s.seat("Bob");
        s.c(b2).markedSeat = s.seat("Bob");
        s.turn("Carl", Phase.MINION).run("Carl: Kathy Glens bleeds Anna", "Anna: use:" + b1 + ":0:-1");
        assertEquals(Zone.ASH_HEAP, s.c(b1).zone(), log(s));
        assertEquals(Zone.IN_PLAY, s.c(b2).zone(), log(s));
        int used = s.asked.size();
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.id().equals("use:" + b1 + ":0:-1"))) {
                used = i;
                break;
            }
        }
        assertTrue(s.asked.stream().skip(used + 1)
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.id().equals("use:" + b2 + ":0:-1"))), log(s));
        assertEquals(30, s.pool("Anna"), log(s));
        assertTrue(s.pool("Bob") < 30, log(s));
    }

    /** First Tradition: two copies cost 4 pool to play the turn (RTR 19941222). */
    @Test
    void firstTraditionTwoCopiesAddUp() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 3);
        s.ready("Bob", "Kathy Glens", 3);
        s.card("Anna", "First Tradition: The Masquerade", Zone.IN_PLAY);
        s.card("Anna", "First Tradition: The Masquerade", Zone.IN_PLAY);
        s.turn("Bob", Phase.UNLOCK, 2).run("Bob: burn_pool", "Bob: burn_pool");
        assertEquals(26, s.pool("Bob"), log(s));
    }

    /** Scorn of Adonis: played after a vote against, it still counts it, and burns only 1 pool however many votes (RTR 19951110). */
    @Test
    void scornOfAdonisAfterTheVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Anson", 3);
        s.hand("Anna", "Kine Resources Contested", "Scorn of Adonis");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: burn the Edge: 1 vote against", "Bob: Anson: 2 votes against",
                "Anna: Scorn of Adonis");
        assertTrue(line(s, "the referendum fails") >= 0, log(s));
        assertEquals(29, s.pool("Bob"), "one pool for Scorn, however many nays: " + log(s));
    }

    /** Political Flux: simultaneous ousts give every beneficiary the amount (LSJ 20100116). */
    @Test
    void politicalFluxForSimultaneousOusts() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dave");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Anson", 3);
        s.hand("Anna", "Political Flux", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Political Flux", "Anna: 11",
                "Anna: Political Flux: 1 vote for");
        s.pool("Bob", 1).pool("Dave", 1);
        s.turn("Anna", Phase.MINION, 5).run("Anna: Anson plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Dave", "Anna: 1 point to Carl", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(s.ousted("Bob") && s.ousted("Dave"), log(s));
        assertEquals(30 - 1 + 11, s.pool("Anna"), log(s));
        assertEquals(30 - 1 + 11, s.pool("Carl"), log(s));
    }

    /** Drain Essence may target a minion with less blood than it steals: it takes what there is (RTR 20010711). */
    @Test
    void drainEssenceAgainstLessBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 7);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Drain Essence");
        s.card("Anna", "Mob Connections", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: use Mob Connections", "Anna: Ayelech", "Anna: strike with Drain Essence [THA]");
        assertEquals(0, s.c(kathy).counters, log(s));
        assertTrue(line(s, "round 2") >= 0, log(s));
    }

    /** Weighted Walking Stick: with 1 counter left the full damage is inflicted (ANK 20201229-2), then the Stick burns. */
    @Test
    void walkingStickWithOneCounter() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int stick = s.on("Bob", "Weighted Walking Stick", kathy);
        s.c(stick).counters = 1;
        int tam = s.seat("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: Weighted Walking Stick");
        assertEquals(Zone.ASH_HEAP, s.c(stick).zone(), log(s));
        assertEquals(5 - 2, s.c(tamoszius).counters, "strength 1 + 1, all of it: " + log(s));
        assertTrue(tam >= 0);
    }

    /** Shattering Blow can't be used with no equipment to destroy (RTR 19980928). */
    @Test
    void shatteringBlowNeedsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Leumeah", 5);
        s.hand("Bob", "Shattering Blow");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Leumeah blocks");
        assertFalse(offered(s, "Bob", "Shattering Blow"), log(s));
    }

    /** Grenade's damage to its bearer is environmental: Blood Fury doesn't stop it (LSJ 19970801, LSJ 19980216). */
    @Test
    void grenadeSelfDamageUnderBloodFury() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 6);
        s.on("Anna", "Grenade", hector);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Blood Fury");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Grenade: 3R damage", "Bob: strike with Blood Fury [THA]");
        assertEquals(5 - 1, s.c(gerald).counters, "only Blood Fury's cost: " + log(s));
        assertEquals(6 - 1 - 3, s.c(hector).counters, "its own 1 and Blood Fury's 3: " + log(s));
    }

    /** Rowan Ring: a dodge avoids it, and the ring stays with its bearer (LSJ 19980219). */
    @Test
    void rowanRingDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Dodge");
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int ring = s.on("Bob", "Rowan Ring", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Anna: strike with Dodge", "Bob: Rowan Ring");
        assertEquals(Zone.READY, s.c(tamoszius).zone(), log(s));
        assertEquals(hector, s.c(ring).host(), log(s));
    }

    /** Rowan Ring is a melee weapon: not usable at long range (LSJ 19980219). */
    @Test
    void rowanRingNotAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Pursuit");
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.on("Bob", "Rowan Ring", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Hector Sosa blocks", "Anna: play Pursuit [cel]");
        assertTrue(line(s, "range: long") >= 0, log(s));
        assertFalse(s.asked("Bob", "combat.strike").stream().anyMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Rowan Ring"))), log(s));
    }

    /** Rowan Ring: the vampire stays locked in torpor after the ring is burned (LSJ 19980831). */
    @Test
    void rowanRingHoldsAfterItIsBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int ring = s.on("Bob", "Rowan Ring", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: Rowan Ring", "Bob: Tamoszius");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), log(s));
        s.g.burn(ring);
        assertEquals(Zone.ASH_HEAP, s.c(ring).zone(), log(s));
        assertTrue(Statics.of(s.g, "does_not_unlock").stream().anyMatch(e -> e.minion() == tamoszius), log(s));
    }

    /** Weather Control's damage is environmental (RTR 19970630): Nephandus doesn't reduce it, where he does the opposing strike. */
    @Test
    void weatherControlDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 7);
        int neph = s.ready("Bob", "Nephandus", 3);
        s.hand("Anna", "Weather Control");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Nephandus blocks",
                "Anna: play Weather Control [tha] with Ayelech");
        assertTrue(line(s, "Weather Control") >= 0, log(s));
        assertEquals(3 - 1, s.c(neph).counters, "1 from the weather, the hand strike's 1 reduced to 0: " + log(s));
    }

    /** Weather Control's damage still comes when the combat is ended before range (Elysium: The Arboretum; LSJ 19971110). */
    @Test
    void weatherControlBeforeTheCombatEnds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 7);
        int tamoszius = s.ready("Bob", "Tamoszius", 5);
        s.hand("Anna", "Weather Control");
        s.card("Bob", "Elysium: The Arboretum", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Weather Control [tha] with Ayelech", "Bob: use Elysium: The Arboretum", "Bob: Tamoszius");
        assertTrue(line(s, "combat ends") >= 0, log(s));
        assertEquals(7 - 1, s.c(ayelech).counters, "the weather: " + log(s));
        assertEquals(5 - 1, s.c(tamoszius).counters, log(s));
    }

    /** Vast Wealth: blocked, nothing is searched or equipped (TOM 19951107). */
    @Test
    void vastWealthBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int wealth = s.on("Anna", "Vast Wealth", tamoszius);
        int flamer = s.card("Anna", "Flamethrower", Zone.LIBRARY);
        s.ready("Bob", "Gerald Windham", 4);
        s.hand("Bob", "Enhanced Senses");
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + wealth + ":0:" + tamoszius, "Bob: Gerald Windham blocks",
                "Bob: play Enhanced Senses [AUS]");
        assertTrue(line(s, "is blocked by Gerald Windham") >= 0, log(s));
        assertEquals(Zone.LIBRARY, s.c(flamer).zone(), log(s));
    }

    /** Vast Wealth: paying for the equipment is not optional, even when it ousts the Methuselah (RTR 20010711). */
    @Test
    void vastWealthPaysEvenToTheOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int wealth = s.on("Anna", "Vast Wealth", tamoszius);
        s.library("Anna", "Flamethrower");
        s.pool("Anna", 1);
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + wealth + ":0:" + tamoszius);
        assertTrue(s.ousted("Anna"), log(s));
    }

    /** Vast Wealth: an equipment the vampire may not have (a second vehicle) is burned without cost (TOM 19950407). */
    @Test
    void vastWealthBurnsASecondVehicle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", "Helicopter", tamoszius);
        int wealth = s.on("Anna", "Vast Wealth", tamoszius);
        int second = s.card("Anna", "Helicopter", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + wealth + ":0:" + tamoszius);
        assertEquals(Zone.ASH_HEAP, s.c(second).zone(), log(s));
        assertEquals(30, s.pool("Anna"), log(s));
    }

    /** Mask of a Thousand Faces: only the acting minion's controller plays it (LSJ 19990425). */
    @Test
    void maskOnlyByTheActingMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Agrippina", 5);
        s.hand("Bob", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertFalse(offered(s, "Bob", "Mask of a Thousand Faces"), log(s));
    }

    /** Mask of a Thousand Faces: two copies by different vampires on one action (ANK 20200515). */
    @Test
    void maskTwiceOnOneAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Anna", "Agrippina", 5);
        int third = s.ready("Anna", "Adelaide Davis", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Mask of a Thousand Faces", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: play Mask of a Thousand Faces [obf] with Agrippina",
                "Anna: play Mask of a Thousand Faces [obf] with Adelaide Davis");
        assertTrue(s.g.log().contains("Adelaide Davis takes over the action from Agrippina"), log(s));
        assertTrue(s.c(third).locked, log(s));
    }

    /** Mask of a Thousand Faces takes over a hunt the acting vampire had to make (LSJ 20001113). */
    @Test
    void maskTakesOverAMandatoryHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 0);
        int agrippina = s.ready("Anna", "Agrippina", 3);
        s.hand("Anna", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Anna: play Mask of a Thousand Faces [obf] with Agrippina");
        assertTrue(s.g.log().contains("Agrippina takes over the action from Tamoszius"), log(s));
        assertEquals(0, s.c(tamoszius).counters, log(s));
        assertTrue(s.c(agrippina).counters > 3, log(s));
    }

    /** Mask of a Thousand Faces after a block, before it resolves (LSJ 20010803), and not in the combat (LSJ 19980825). */
    @Test
    void maskAfterTheBlockNotInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Anna", "Agrippina", 5);
        s.hand("Anna", "Mask of a Thousand Faces");
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        int block = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).seat() == s.seat("Bob") && s.asked.get(i).kind().equals("action.block")) {
                block = i;
            }
        }
        assertTrue(block >= 0, log(s));
        boolean before = false;
        boolean inCombat = false;
        for (int i = block + 1; i < s.asked.size(); i++) {
            Question q = s.asked.get(i);
            boolean mask = q.seat() == s.seat("Anna") && q.options().stream().anyMatch(o -> o.label().contains("Mask"));
            if (q.kind().startsWith("combat")) {
                inCombat |= mask;
            } else {
                before |= mask;
            }
        }
        assertTrue(before, log(s));
        assertFalse(inCombat, log(s));
    }

    /** Charming Lobby: the next referendum passes automatically even when another Methuselah's vampire calls it (PIB 20110719). */
    @Test
    void charmingLobbyPassesAnotherMethuselahsReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        s.hand("Anna", "Kine Resources Contested", "Charming Lobby");
        s.ready("Bob", "Anson", 4);
        s.hand("Bob", "Political Flux");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Charming Lobby [PRE]", "Anna: Kine Resources Contested",
                "Anna: Bob", "Anna: Bob", "Anna: Bob", "Anna: Anna", "Anna: Kine Resources Contested: 1 vote for", "Anna: Anneke: 5 votes for");
        s.turn("Bob", Phase.MINION, 2).run("Bob: Anson plays Political Flux", "Bob: 8");
        assertTrue(s.g.log().contains("the referendum passes automatically"), log(s));
    }

    /** Charming Lobby is a political action, not a political action card: it can't be discarded for a vote (ANK 20220704). */
    @Test
    void charmingLobbyIsNoVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Political Flux");
        s.hand("Bob", "Charming Lobby");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Political Flux", "Anna: 8");
        assertFalse(offered(s, "Bob", "Charming Lobby"), log(s));
    }

    /** Charming Lobby blocked: the political action card stays in hand (ANK 20220704). */
    @Test
    void charmingLobbyBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        int kine = s.card("Anna", "Kine Resources Contested", Zone.HAND);
        s.hand("Anna", "Charming Lobby");
        s.ready("Bob", "Gerald Windham", 4);
        s.hand("Bob", "Enhanced Senses");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Charming Lobby [PRE]", "Anna: Kine Resources Contested",
                "Bob: Gerald Windham blocks", "Bob: play Enhanced Senses [AUS]");
        assertTrue(line(s, "is blocked by Gerald Windham") >= 0, log(s));
        assertEquals(Zone.HAND, s.c(kine).zone(), log(s));
    }

    /** Charming Lobby: the political action card's requirements apply (LSJ 20100819): Archon needs a prince or justicar. */
    @Test
    void charmingLobbyNeedsThePoliticalActionsRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 6);
        s.hand("Anna", "Archon", "Charming Lobby");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Charming Lobby")), s.labels().toString());
    }

    /** Ghoul Retainer's 1 damage doesn't come at long range (ANK 20210929). */
    @Test
    void ghoulRetainerNotAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Pursuit");
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.c(s.on("Bob", "Ghoul Retainer", kathy)).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Kathy Glens blocks", "Anna: play Pursuit [cel]");
        assertTrue(line(s, "range: long") >= 0, log(s));
        assertEquals(5, s.c(leumeah).counters, log(s));
    }

    /** Hostile Takeover: the controller, paying half, may bid up to twice their pool; another only up to theirs (LSJ 19990825). */
    @Test
    void hostileTakeoverBidsUpToWhatCanBePaid() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Courtland Leighton", 2);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Hostile Takeover");
        s.pool("Bob", 3).pool("Carl", 3);
        s.turn("Anna", Phase.MASTER).run("Anna: play Hostile Takeover", "Anna: Kathy Glens", "Anna: bid 3 pool");
        assertTrue(s.asked("Bob", "auction.bid").stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().equals("bid 6 pool"))),
                log(s));
        assertFalse(s.asked("Carl", "auction.bid").stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().equals("bid 4 pool"))),
                log(s));
        assertTrue(kathy >= 0);
    }

    /** Two Kindred Society Games on a vampire: each needs its own blood to unlock (RTR 19951017). */
    @Test
    void kindredSocietyGamesTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", "Kindred Society Games", tamoszius);
        s.on("Anna", "Kindred Society Games", tamoszius);
        s.c(tamoszius).locked = true;
        s.turn("Anna", Phase.UNLOCK, 3).run("Anna: burn_blood", "Anna: burn_blood");
        assertEquals(1, s.c(tamoszius).counters, log(s));
        assertFalse(s.c(tamoszius).locked, log(s));
    }

    /** Sabbat Threat: the Edge's pool may be gained before the Edge is burned for the counters (TOM 19951214-1). */
    @Test
    void sabbatThreatAfterTheEdgesPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int threat = s.card("Anna", "Sabbat Threat", Zone.IN_PLAY);
        s.g.card(threat).counters = 0;
        s.ready("Anna", "Anson", 3);
        s.hand("Anna", "Sabbat Threat");
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Sabbat Threat", "Anna: choose Bob", "Anna: done choosing",
                "Anna: Sabbat Threat: 1 vote for");
        s.edge("Bob");
        s.turn("Bob", Phase.UNLOCK, 2).run("Bob: gain 1 pool from the Edge", "Bob: burn_edge");
        assertEquals(31, s.pool("Bob"), log(s));
        assertEquals(null, s.edge(), log(s));
    }

    /** Aching Beauty: two copies burn 2 pool of the blocker's Methuselah (LSJ 19980225). */
    @Test
    void achingBeautyTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", "Aching Beauty", tamoszius);
        s.on("Anna", "Aching Beauty", tamoszius);
        s.ready("Bob", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks");
        assertEquals(28, s.pool("Bob"), log(s));
    }

    /** Archon and Camarilla Exemplary on one vampire: 2 blood to attempt to block it (LSJ 19980225). */
    @Test
    void archonAndExemplaryAddUp() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.on("Anna", "Archon", ayelech);
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Camarilla Exemplary");
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Camarilla Exemplary", "Bob: no block", "Anna: Ayelech",
                "Anna: Camarilla Exemplary: 1 vote for", "Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(line(s, "burns 2 blood to attempt to block") >= 0, log(s));
        assertTrue(s.c(kathy).counters <= 2, log(s));
    }

    /** Each Archon gives its own action: with two, an unlocked vampire may take the action again (RTR 20030519). */
    @Test
    void archonTwoCopiesTwoActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 6);
        int a1 = s.on("Anna", "Archon", ayelech);
        int a2 = s.on("Anna", "Archon", ayelech);
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + a1 + ":0:" + ayelech, "Anna: Bob", "Anna: Kathy Glens");
        s.c(ayelech).locked = false;
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run();
        assertTrue(s.pending().options().stream().anyMatch(o -> o.id().startsWith("useact:" + a2 + ":0:")), s.labels().toString());
        assertFalse(s.pending().options().stream().anyMatch(o -> o.id().startsWith("useact:" + a1 + ":0:")), s.labels().toString());
    }

    /** Baltimore Purge: not an action, so a vampire with a Secure Haven may be chosen (PIB 20121028), and both go to torpor together. */
    @Test
    void baltimorePurgeChoosesASecureHaven() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerald = s.ready("Anna", "Gerald Windham", 4);
        s.on("Anna", "Baltimore Purge", gerald);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.on("Bob", "Secure Haven", kathy);
        s.turn("Anna", Phase.UNLOCK, 3).run("Bob: Kathy Glens");
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), log(s));
    }

    /** Baltimore Purge with your ready Lasombra: you choose, still none older than this vampire (ANK 20210529). */
    @Test
    void baltimorePurgeWithALasombra() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        s.on("Anna", "Baltimore Purge", kathy);
        s.ready("Anna", "Gratiano", 4);
        s.ready("Bob", "Gerald Windham", 4);
        int agrippina = s.ready("Bob", "Agrippina", 4);
        s.turn("Anna", Phase.UNLOCK, 3).run("Anna: Agrippina");
        assertEquals(Zone.TORPOR, s.c(agrippina).zone(), log(s));
        assertFalse(s.asked("Anna", "effect.choose").stream().anyMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Gerald Windham"))), log(s));
    }

    /** Gregory Winter's steal can target a vampire with no blood (RTR 20010711). */
    @Test
    void gregoryWinterAgainstAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gregory = s.ready("Anna", "Gregory Winter", 2);
        s.ready("Bob", "Kathy Glens", 0);
        s.ready("Bob", "Agrippina", 3);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Gregory Winter")), s.labels().toString());
        s.answer("Anna: useact:" + gregory + ":0:" + gregory);
        assertTrue(s.labels().contains("Kathy Glens"), s.labels().toString());
    }

    /** Harass: the target has more than 3 blood and is unlocked as the action resolves: it fizzles (LSJ 20070411). */
    @Test
    void harassFizzles() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Harass");
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Tamoszius plays Harass");
        s.answer("Anna: Kathy Glens");
        s.c(kathy).counters = 5;
        s.run("Bob: no block");
        assertTrue(line(s, "fizzles") >= 0, log(s));
        assertTrue(s.g.lastCombat == null, log(s));
    }

    /** Domain Challenge: the locked minions are counted after the referendum, the acting vampire included (RTR 19941109). */
    @Test
    void domainChallengeCountsTheActingVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Domain Challenge");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Domain Challenge", "Anna: Domain Challenge: 1 vote for");
        assertTrue(line(s, "the referendum passes") >= 0, log(s));
        assertEquals(29, s.pool("Anna"), "the acting vampire is locked by then: " + log(s));
    }

    /** Patagia: its flight is for its own vampire's combat (ANK 20221021): another vampire's combat doesn't offer it. */
    @Test
    void patagiaOnlyInItsVampiresCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agrippina = s.ready("Anna", "Agrippina", 4);
        s.on("Anna", "Patagia: Flaps Allowing Limited Flight", agrippina);
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        assertFalse(offered(s, "Anna", "Patagia"), log(s));
    }

    /** Masquerade Enforcement taxes influencing, not merging (LSJ 20030527): a merge still costs 4 transfers and 1 pool. */
    @Test
    void masqueradeEnforcementLeavesMerging() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Masquerade Enforcement", Zone.IN_PLAY);
        int base = s.g.newCard(200874, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 4;
        int adv = s.g.newCard(200875, s.seat("Anna"), Zone.UNCONTROLLED);
        s.c(adv).counters = 2;
        s.pool("Anna", 10);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Lucita with Lucita");
        assertEquals(adv, s.c(base).merged, log(s));
        assertEquals(9, s.pool("Anna"), log(s));
    }

    /**
     * Minor Boon: a bleed from its vampire can't be redirected to you either (PIB 20130711): at three players Deflection
     * has nowhere else to send it, so it isn't offered.
     */
    @Test
    void minorBoonNoRedirectToYou() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        s.on("Carl", "Minor Boon", tamoszius);
        s.ready("Bob", "Gerald Windham", 4);
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertFalse(offered(s, "Bob", "Deflection"), log(s));
    }

    /** A dodge of Blood Fury takes its effect away: the dodging minion's weapon still inflicts its damage (LSJ 20040928). */
    @Test
    void bloodFuryDodged() {
        dodged("Blood Fury", "strike with Blood Fury [THA]", 1);
    }

    /** Blood Rage, the same (LSJ 20040928). */
    @Test
    void bloodRageDodged() {
        dodged("Blood Rage", "strike with Blood Rage [THA]", 0);
    }

    private static void dodged(String card, String strike, int cost) {
        Scenario s = Scenario.table("Anna", "Bob");
        int anvil = s.ready("Anna", "Anvil", 6);
        s.on("Anna", ".44 Magnum", anvil);
        s.hand("Anna", "Acrobatics");
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", card);
        s.turn("Anna", Phase.MINION).run("Anna: Anvil bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: strike with Acrobatics [CEL]", "Bob: " + strike, "Anna: .44 Magnum");
        assertEquals(6 - 1, s.c(anvil).counters, "Acrobatics' blood, the strike dodged: " + log(s));
        assertEquals(5 - cost - 2, s.c(gerald).counters, "the Magnum's 2, mended: " + log(s));
    }

    /** A weapon strike with first strike resolves before Blood Fury, so it inflicts its damage (LSJ 20040928). */
    @Test
    void bloodFuryAfterAFirstStrikeWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ruth = s.ready("Anna", "Ruth McGinley", 6);
        s.on("Anna", ".44 Magnum", ruth);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Blood Fury");
        s.turn("Anna", Phase.MINION).run("Anna: Ruth McGinley bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: .44 Magnum: 2R damage", "Bob: strike with Blood Fury [THA]");
        assertEquals(5 - 1 - 2, s.c(gerald).counters, "the Magnum's 2 before Blood Fury: " + log(s));
    }

    /**
     * Blood Fury takes the weapon's damage away only as it resolves: the weapon strike is still declared aggravated, so
     * Rötschreck is played on its target (ANK 20170519).
     */
    @Test
    void bloodFuryLeavesRotschreck() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 6);
        s.on("Anna", "Ivory Bow", ayelech);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Blood Fury");
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Ivory Bow", "Bob: strike with Blood Fury [THA]", "Carl: play Rötschreck", "Carl: Gerald Windham");
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), log(s));
    }

    /** Abandoning the Flesh is not played when the vampire is burned by a blood hunt (LSJ 20070417). */
    @Test
    void abandoningTheFleshNotAfterABloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ruth = s.ready("Anna", "Ruth McGinley", 3);
        s.hand("Anna", "Abandoning the Flesh");
        s.torpor("Bob", "Kathy Glens", 2);
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ruth McGinley diablerises Kathy Glens",
                "Bob: discard Kine Resources Contested: 1 vote for");
        assertTrue(log(s).contains("the referendum passes, 1 to 0"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(ruth).zone(), log(s));
        assertFalse(offered(s, "Anna", "Abandoning the Flesh"), log(s));
    }

    /** Abandoning the Flesh removes the vampire from the game, so its Soul Gem of Etrius does nothing (LSJ 20021010). */
    @Test
    void abandoningTheFleshNoSoulGem() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ruth = s.torpor("Bob", "Ruth McGinley", 2);
        int gem = s.on("Bob", "Soul Gem of Etrius", ruth);
        int next = s.card("Bob", "Kathy Glens", Zone.CRYPT);
        s.hand("Bob", "Abandoning the Flesh");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius diablerises Ruth McGinley", "Bob: play Abandoning the Flesh");
        assertEquals(Zone.REMOVED, s.c(ruth).zone(), log(s));
        assertEquals(Zone.CRYPT, s.c(next).zone(), "the Gem drew nothing: " + log(s));
        assertNotEquals(Zone.ON_CARD, s.c(gem).zone(), log(s));
    }

    /** Charnas the Imp takes no damage from its employer, who still uses effects that would damage it (RTR 19941109). */
    @Test
    void charnasImmuneToItsEmployersBodyOfSun() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camille = s.ready("Anna", "Camille Devereux, The Raven", 5);
        int charnas = s.on("Bob", "Charnas the Imp", camille);
        s.c(charnas).counters = 1;
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Body of Sun");
        s.turn("Anna", Phase.MINION).run("Anna: Camille Devereux, The Raven bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Body of Sun [PRO]");
        assertTrue(line(s, "Body of Sun") >= 0, log(s));
        assertEquals(Zone.ON_CARD, s.c(charnas).zone(), log(s));
        assertEquals(1, s.c(charnas).counters, log(s));
    }

    /** Charnas the Imp on a minion whose controller is ousted is removed from the game, not burned (ANK 20180408). */
    @Test
    void charnasRemovedWithTheOustedMinion() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        int charnas = s.on("Anna", "Charnas the Imp", kathy);
        s.c(charnas).counters = 1;
        s.pool("Bob", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertTrue(s.ousted("Bob"), log(s));
        assertEquals(Zone.REMOVED, s.c(charnas).zone(), log(s));
    }

    /** Dawn Operation aggravates only the damage of the combat, not damage after it (Catatonic Fear, LSJ 20020314). */
    @Test
    void dawnOperationNotAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Dawn Operation");
        s.hand("Bob", "Catatonic Fear");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Anna: play Dawn Operation [FOR] with Amavi",
                "Bob: Kathy Glens blocks", "Bob: strike with Catatonic Fear [PRE]");
        assertEquals(Zone.READY, s.c(amavi).zone(), log(s));
        assertEquals(8 - 1, s.c(amavi).counters, "the point after combat mended: " + log(s));
    }

    /** Dawn Operation aggravates environmental damage too (Weather Control, PIB 20150603-1). */
    @Test
    void dawnOperationAggravatesEnvironmentalDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Dawn Operation");
        s.hand("Bob", "Weather Control");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Anna: play Dawn Operation [FOR] with Amavi",
                "Bob: Kathy Glens blocks", "Bob: play Weather Control [tha] with Kathy Glens");
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
        assertEquals(Zone.TORPOR, s.c(amavi).zone(), log(s));
    }

    /** Day Operation and Force of Will: the acting Methuselah orders their after-resolution effects (LSJ 20040120-2). */
    @Test
    void dayOperationOrderedWithForceOfWill() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 8);
        s.c(arika).locked = true;
        s.hand("Anna", "Force of Will", "Day Operation");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [for]", "Anna: play Day Operation [for]",
                "Anna: Arika");
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Anna")
                && q.options().stream().anyMatch(o -> o.label().contains("Force of Will"))
                && q.options().stream().anyMatch(o -> o.label().contains("Day Operation"))), log(s) + s.asked);
    }

    /** Deer Rifle's maneuver is not used when its strike can't be (LSJ 20021028): not in Fast Reaction's first round. */
    @Test
    void deerRifleNoManeuverWithoutItsStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", "Deer Rifle", tamoszius);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Bob", "Lauren", 4);
        s.hand("Bob", "Fast Reaction");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: play Fast Reaction [aus] with Lauren");
        assertTrue(log(s).contains("combat: Lauren and Tamoszius"), log(s));
        assertEquals(1, s.asked.stream().filter(q -> q.seat() == s.seat("Anna")
                && q.options().stream().anyMatch(o -> o.label().contains("Deer Rifle"))
                && q.kind().contains("maneuver")).count(), "only in the first combat: " + s.asked);
    }

    /** Fast Reaction's combat drops an effect that ended the combat and was to do more after it: Form of Mist (LSJ 19980109). */
    @Test
    void fastReactionDropsFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Kamile Paukstys", 5);
        s.ready("Bob", "Lauren", 4);
        s.hand("Bob", "Fast Reaction");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Kamile Paukstys blocks",
                "Anna: Form of Mist [PRO]", "Anna: yes", "Bob: play Fast Reaction [aus] with Lauren");
        assertTrue(log(s).contains("combat: Lauren and Indira"), log(s));
        assertFalse(log(s).contains("continues as if unblocked"), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** First Tradition: the skip is decided as the turn begins; the 2 pool is then ordered with the unlock phase's effects (ANK 20210110). */
    @Test
    void firstTraditionOrderedWithVessel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        s.on("Anna", "Vessel", kathy);
        s.card("Bob", "First Tradition: The Masquerade", Zone.IN_PLAY);
        s.turn("Anna", Phase.UNLOCK, 2).run();
        s.run("Anna: burn_pool");
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Anna")
                && q.options().stream().anyMatch(o -> o.label().contains("Vessel"))
                && q.options().stream().anyMatch(o -> o.label().contains("First Tradition"))), s.asked.toString());
    }

    /** First Tradition burns only when one of its conditions is met in full: two skips and 4 pool keep it (LSJ 20031011). */
    @Test
    void firstTraditionTwoSkipsAndTwoPayments() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 4);
        int tradition = s.card("Anna", "First Tradition: The Masquerade", Zone.IN_PLAY);
        for (int turn : new int[] {2, 4}) {
            s.turn("Anna", Phase.UNLOCK, turn).run();
            s.run("Anna: skip_turn");
        }
        for (int turn : new int[] {6, 8}) {
            s.turn("Anna", Phase.UNLOCK, turn).run();
            s.run("Anna: burn_pool");
        }
        assertEquals(Zone.IN_PLAY, s.c(tradition).zone(), log(s));
        assertEquals(26, s.pool("Anna"), log(s));
    }

    /** Storm Sewers and Neutral Guard both set every round's range: the first to resolve wins (PIB 20120214). */
    @Test
    void stormSewersBeforeNeutralGuard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saulot, The Wanderer", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.card("Anna", "Storm Sewers", Zone.IN_PLAY);
        s.hand("Anna", "Neutral Guard");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer bleeds Bob", "Anna: use Storm Sewers",
                "Anna: play Neutral Guard [obe]", "Bob: Tamoszius blocks");
        assertTrue(log(s).contains("the round is at close range"), log(s));
        assertFalse(log(s).contains("the round is at long range"), log(s));
    }

    /** Once the range is set, High Ground cannot set it again (RTR 19970630). */
    @Test
    void highGroundAfterTheRangeIsSet() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.card("Anna", "Storm Sewers", Zone.IN_PLAY);
        s.ready("Bob", "Obsidian", 5);
        s.hand("Bob", "High Ground");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: use Storm Sewers", "Bob: Obsidian blocks");
        assertTrue(log(s).contains("the round is at close range"), log(s));
        assertFalse(offered(s, "Bob", "High Ground"), log(s) + s.asked);
    }

    /** Annabelle Triabell's +1 bleed goes to every Toreador for the turn, one that comes into play later too (LSJ 20030811). */
    @Test
    void annabelleTriabellsBleedForLaterToreadors() {
        Scenario s = Scenario.table("Anna", "Bob");
        int annabelle = AnarchsTest.put(s, "Anna", 200103, Zone.READY, 4);
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + annabelle + ":0:" + annabelle);
        assertTrue(log(s).contains("Annabelle Triabell's action"), log(s));
        int kathy = s.ready("Anna", "Kathy Glens", 3);
        assertEquals(2, s.g.bleedAmount(kathy), log(s));
    }

    /** Edith Blount gives Enid +1 stealth as often as she burns blood; Julio Martinez's +1 intercept likewise (LSJ 20040617). */
    @Test
    void edithAndJulioSeveralTimesEachAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enid Blount", 3);
        int edith = s.ready("Anna", "Edith Blount", 4);
        int julio = s.ready("Bob", "Julio Martinez", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Enid Blount bleeds Bob", "Bob: Julio Martinez blocks",
                "Anna: use Enid Blount", "Anna: Edith Blount", "Bob: use Julio Martinez",
                "Anna: use Enid Blount", "Anna: Edith Blount", "Bob: use Julio Martinez");
        assertEquals(4 - 2, s.c(edith).counters, log(s));
        assertEquals(5 - 2 - 1, s.c(julio).counters, "and Enid's hand strike, mended: " + log(s));
    }

    /** Maris Streck gives a blocking minion +1 intercept several times each action, locked too (LSJ 20020814, ANK 20220705). */
    @Test
    void marisStreckSeveralTimesWhileLocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enid Blount", 3);
        s.ready("Anna", "Edith Blount", 4);
        s.ready("Bob", "Gerald Windham", 5);
        int maris = s.ready("Bob", "Maris Streck", 5);
        s.c(maris).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: Enid Blount bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: use Enid Blount", "Anna: Edith Blount", "Bob: use Maris Streck",
                "Anna: use Enid Blount", "Anna: Edith Blount", "Bob: use Maris Streck");
        assertEquals(5 - 2, s.c(maris).counters, log(s));
        assertTrue(log(s).contains("Enid Blount is blocked by Gerald Windham"), log(s));
    }

    /** Edward Neally's +1 hand size, once for each master phase action spent (LSJ 20020814). */
    @Test
    void edwardNeallyTwiceWithTwoMasterPhaseActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Edward Neally", 4);
        s.ready("Anna", "Anson", 4);
        int size = s.g.handSize(s.seat("Anna"));
        s.turn("Anna", Phase.MASTER).run("Anna: use Edward Neally", "Anna: use Edward Neally");
        assertEquals(size + 2, s.g.handSize(s.seat("Anna")), log(s));
    }

    /** Ellison Humboldt's coercion: once each referendum (ANK 20180307-2). */
    @Test
    void ellisonOncePerReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Rachel Brandywine", 4);
        s.ready("Bob", "Ellison Humboldt", 5);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: 1 point to Bob",
                "Bob: use Ellison Humboldt");
        assertEquals(1, s.asked.stream().filter(q -> q.seat() == s.seat("Bob")
                && q.options().stream().anyMatch(o -> o.label().contains("use Ellison Humboldt"))).count(), log(s) + s.asked);
    }

    /** Hrothulf burns the Edge only if his action succeeds (LSJ 20030519). */
    @Test
    void hrothulfKeepsTheEdgeWhenBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hrothulf = s.ready("Anna", "Hrothulf", 5);
        s.edge("Anna");
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + hrothulf + ":0:" + hrothulf, "Anna: Kathy Glens",
                "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("blocked"), log(s));
        assertEquals(s.seat("Anna"), s.g.edge, log(s));
    }

    /** Horatio Ballard and Maxwell no longer Camarilla cannot become Prince of Chicago (LSJ 20030202). */
    @Test
    void horatioAndMaxwellOnlyAsCamarilla() {
        Scenario s = Scenario.table("Anna", "Bob");
        int horatio = s.ready("Anna", "Horatio Ballard", 4);
        int maxwell = s.ready("Anna", "Maxwell", 4);
        s.c(horatio).sect = "Sabbat";
        s.c(maxwell).sect = "Sabbat";
        s.turn("Anna", Phase.MINION);
        assertFalse(s.pending().options().stream().anyMatch(o -> o.id().startsWith("useact:" + horatio + ":")
                || o.id().startsWith("useact:" + maxwell + ":")), s.labels().toString());
    }

    /** Amelia's burn comes after a combat she ends in torpor, not one she is burned in (ANK 20200420-1). */
    @Test
    void ameliaFromTorporNotWhenBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int amelia = s.ready("Bob", "Amelia, The Blood Red Tears", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Amelia, The Blood Red Tears blocks");
        assertEquals(Zone.TORPOR, s.c(amelia).zone(), log(s));
        assertEquals(4 - 1 - 1, s.c(tamoszius).counters, "her hand strike, then her burn: " + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int t2 = t.ready("Anna", "Tamoszius", 4);
        t.on("Anna", "Flamethrower", t2);
        int a2 = t.ready("Bob", "Amelia, The Blood Red Tears", 0);
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Amelia, The Blood Red Tears blocks",
                "Anna: Flamethrower");
        assertEquals(Zone.ASH_HEAP, t.c(a2).zone(), log(t));
        assertEquals(4 - 1, t.c(t2).counters, "her hand strike only: " + log(t));
    }

    /** Amelia: after each combat of the action, the opposing minion burns 1 blood (ANK 20200420-1). */
    @Test
    void ameliaAfterEachCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amelia = s.ready("Anna", "Amelia, The Blood Red Tears", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int lauren = s.ready("Bob", "Lauren", 4);
        s.hand("Bob", "Fast Reaction");
        s.turn("Anna", Phase.MINION).run("Anna: Amelia, The Blood Red Tears bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: play Fast Reaction [aus] with Lauren");
        assertTrue(log(s).contains("combat: Lauren and Amelia, The Blood Red Tears"), log(s));
        assertEquals(5 - 1 - 1, s.c(kathy).counters, log(s));
        assertEquals(4 - 1, s.c(lauren).counters, "Amelia can't strike in the first round: " + log(s));
    }

    /** Rachel Brandywine: the discards of the phase go back into the library, the hand replaced first (RTR 20030519). */
    @Test
    void rachelBrandywineShufflesTheDiscardsBack() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rachel Brandywine", 4);
        int card = s.card("Anna", "Deflection", Zone.HAND);
        s.library("Anna", "Kevlar Vest");
        s.turn("Anna", Phase.DISCARD).run("Anna: discard Deflection", "Anna: yes");
        assertEquals(Zone.LIBRARY, s.c(card).zone(), log(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Kevlar Vest")), log(s));
    }

    /** Bomb's burn action, blocked: the minion is not forced to strike with the Bomb (LSJ 19971215). */
    @Test
    void bombActionNoForcedStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        s.on("Anna", "Bomb", hector);
        s.card("Bob", "Powerbase: Chicago", Zone.IN_PLAY);
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa burns Bomb", "Anna: Bob", "Anna: Powerbase: Chicago",
                "Bob: Kathy Glens blocks", "Anna: hand strike");
        assertTrue(log(s).contains("Hector Sosa strikes: hand strike"), log(s));
    }

    /** A hunt that gains no blood is not a successful hunt: no Masquerade Endangered, no XTC-Laced Blood (LSJ 20050720-2). */
    @Test
    void noMasqueradeEndangeredOrXtcAfterAnUnsuccessfulHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 0);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        s.ready("Bob", "Saiz", 0);
        s.hand("Bob", "Masquerade Endangered", "XTC-Laced Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah hunts Restricted Vitae", "Anna: Saiz");
        assertTrue(log(s).contains("not a successful hunt"), log(s));
        assertFalse(offered(s, "Bob", "Masquerade Endangered"), log(s));
        assertFalse(offered(s, "Bob", "XTC-Laced Blood"), log(s));
    }

    /** Two Masquerade Endangered on one hunt, by two Methuselahs: both burn in the vampire's next unlock phase (TOM 19950921). */
    @Test
    void masqueradeEndangeredTwoCopies() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int kathy = s.ready("Anna", "Kathy Glens", 1);
        int a = s.card("Bob", "Masquerade Endangered", Zone.HAND);
        int b = s.card("Carl", "Masquerade Endangered", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens hunts", "Bob: play Masquerade Endangered",
                "Bob: Kathy Glens", "Carl: play Masquerade Endangered", "Carl: Kathy Glens");
        assertEquals(kathy, s.c(a).host(), log(s));
        assertEquals(kathy, s.c(b).host(), log(s));
        s.turn("Anna", Phase.UNLOCK, s.g.turnNumber + 3).run();
        assertEquals(Zone.ASH_HEAP, s.c(a).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(b).zone(), log(s));
    }

    /**
     * The Meddling of Semsith stays, still reducing its player's hand size, when the chosen Methuselah is ousted; it goes
     * when its player is ousted (LSJ 20021008).
     */
    @Test
    void meddlingOfSemsithAndTheOusts() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Carl", "Kathy Glens", 4);
        int meddling = s.card("Carl", "Meddling of Semsith, The", Zone.IN_PLAY);
        s.c(meddling).markedSeat = s.seat("Bob");
        int size = s.g.handSize(s.seat("Carl"));
        s.pool("Bob", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertTrue(s.ousted("Bob"), log(s));
        assertEquals(Zone.IN_PLAY, s.c(meddling).zone(), log(s));
        assertEquals(size, s.g.handSize(s.seat("Carl")), log(s));

        Scenario t = Scenario.table("Anna", "Bob", "Carl");
        t.ready("Carl", "Tamoszius", 4);
        int m2 = t.card("Anna", "Meddling of Semsith, The", Zone.IN_PLAY);
        t.c(m2).markedSeat = t.seat("Bob");
        t.pool("Anna", 1);
        t.turn("Carl", Phase.MINION).run("Carl: Tamoszius bleeds Anna");
        assertTrue(t.ousted("Anna"), log(t));
        assertEquals(Zone.REMOVED, t.c(m2).zone(), log(t));
    }

    /** Secret Passage burned to make an action fail: the action reached resolution, so it isn't repeated (ANK 20211015). */
    @Test
    void secretPassageFailIsResolved() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 6);
        int archon = s.on("Anna", "Archon", kathy);
        int gerald = s.ready("Bob", "Gerald Windham", 4);
        int passage = s.on("Bob", "Secret Passage", gerald);
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + archon + ":0:" + kathy, "Anna: Bob", "Anna: Gerald Windham",
                "Bob: use Secret Passage");
        assertEquals(Zone.ASH_HEAP, s.c(passage).zone(), log(s));
        assertFalse(log(s).contains("combat:"), log(s));
        s.c(kathy).locked = false;
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run();
        assertFalse(s.pending().options().stream().anyMatch(o -> o.id().startsWith("useact:" + archon + ":0:")), s.labels().toString());
    }

    /** Vast Wealth's action is its bearer's only while the same Methuselah controls both (RTR 19951017); nothing is shown (PIB 20121028). */
    @Test
    void vastWealthOnAnotherMethuselahsVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        int wealth = s.on("Anna", "Vast Wealth", kathy);
        s.turn("Bob", Phase.MINION);
        assertFalse(s.pending().options().stream().anyMatch(o -> o.id().startsWith("useact:" + wealth + ":")), s.labels().toString());

        Scenario t = Scenario.table("Anna", "Bob");
        int tamoszius = t.ready("Anna", "Tamoszius", 5);
        int w2 = t.on("Anna", "Vast Wealth", tamoszius);
        t.library("Anna", "Deflection", "Flamethrower");
        t.turn("Anna", Phase.MINION).run("Anna: useact:" + w2 + ":0:" + tamoszius);
        assertFalse(log(t).contains("Deflection"), "the cards searched past are not shown: " + log(t));
    }

    /** Zip Gun: the damage to its bearer is environmental, so Blood Fury doesn't stop it (LSJ 19970801). */
    @Test
    void zipGunKickIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 9);
        s.hand("Anna", "Zip Gun");
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Blood Fury");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Gerald Windham blocks", "Anna: play Zip Gun",
                "Anna: Zip Gun: 1R damage", "Bob: strike with Blood Fury [THA]");
        assertEquals(5 - 1, s.c(gerald).counters, "only Blood Fury's cost: " + log(s));
        assertEquals(9 - 1 - 3, s.c(hector).counters, "the kick and Blood Fury's 3: " + log(s));
    }

    /** Zip Gun: no damage to the bearer when he doesn't strike with the gun (LSJ 20100310). */
    @Test
    void zipGunNoKickWithoutItsStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.hand("Bob", "Zip Gun");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: play Zip Gun",
                "Bob: hand strike");
        assertEquals(4 - 1, s.c(hector).counters, "only Tamoszius's hand strike: " + log(s));
        assertEquals(5 - 1, s.c(tamoszius).counters, log(s));
    }

    /** Fast Hands and Fractured Armament are not usable with nothing to steal or destroy (RTR 19980928). */
    @Test
    void stealAndDestroyNeedATarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Fast Hands");
        s.ready("Bob", "Hector Sosa", 4);
        s.hand("Bob", "Fractured Armament");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks");
        assertFalse(offered(s, "Anna", "Fast Hands"), log(s));
        assertFalse(offered(s, "Bob", "Fractured Armament"), log(s));

        s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Fast Hands");
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int magnum = s.on("Bob", ".44 Magnum", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Anna: strike with Fast Hands [cel]", "Anna: .44 Magnum");
        assertEquals(tamoszius, s.c(magnum).host(), log(s));
    }

    /** Torn Signpost sets the base strength, lower too, and +X strength adds to it (PIB 20130303, LSJ 20100813). */
    @Test
    void tornSignpostSetsBaseStrength() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 6);
        s.ready("Bob", "Marconius", 6);
        s.hand("Bob", "Torn Signpost");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Marconius blocks", "Bob: play Torn Signpost [pot]");
        assertEquals(6 - 3, s.c(tamoszius).counters, "a strength of 2, and Marconius's +1: " + log(s));
    }

    /** Catatonic Fear [PRE]: dodged, no damage after combat (LSJ 19980526). */
    @Test
    void catatonicFearDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.hand("Anna", "Catatonic Fear");
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Bob", "Side Strike");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Catatonic Fear [PRE]", "Bob: strike with Side Strike [cel]");
        assertEquals(5, s.c(kathy).counters, log(s));
    }

    /** Catatonic Fear [PRE]: the damage is the vampire's, so Nephandus reduces it even after combat (RTR 19970630, LSJ 20080630). */
    @Test
    void catatonicFearIsTheVampires() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.hand("Anna", "Catatonic Fear");
        int nephandus = s.ready("Bob", "Nephandus", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Nephandus blocks",
                "Anna: strike with Catatonic Fear [PRE]");
        assertEquals(4, s.c(nephandus).counters, log(s));
    }

    /** Drawing Out the Beast is not played against an ally (PIB 20121028); against a vampire it is. */
    @Test
    void drawingOutTheBeastNotAgainstAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bear Paw", 6);
        s.hand("Anna", "Drawing Out the Beast");
        s.ready("Bob", "Renegade Garou", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Bear Paw bleeds Bob", "Bob: Renegade Garou blocks");
        assertFalse(offered(s, "Anna", "Drawing Out the Beast"), log(s));

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bear Paw", 6);
        s.hand("Anna", "Drawing Out the Beast");
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Bear Paw bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(offered(s, "Anna", "Drawing Out the Beast"), log(s));
    }

    /** Blood Doll is used on a vampire in torpor too (PIB 20150522). */
    @Test
    void bloodDollInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerald = s.torpor("Anna", "Gerald Windham", 2);
        s.on("Anna", "Blood Doll", gerald);
        s.turn("Anna", Phase.MASTER).run("Anna: Blood Doll", "Anna: blood_to_pool");
        assertEquals(1, s.c(gerald).counters, log(s));
        assertEquals(31, s.pool("Anna"), log(s));
    }

    /** Soul Burn doesn't protect the striker's opponent from its own weapon's damage to itself: the Bomb's (LSJ 19980216). */
    @Test
    void soulBurnLeavesTheBombsSelfDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 9);
        s.on("Anna", "Bomb", hector);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Soul Burn");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Bomb: 5R damage", "Bob: strike with Soul Burn [tha]");
        assertEquals(5 - 1, s.c(gerald).counters, "only Soul Burn's cost: " + log(s));
        assertEquals(9 - 5 - 1, s.c(hector).counters, "its own 5 and Soul Burn's 1: " + log(s));
    }

    /** Personal Scourge doesn't protect from the Bomb's damage to its own bearer either (LSJ 19980216). */
    @Test
    void personalScourgeLeavesTheBombsSelfDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 9);
        s.on("Anna", "Bomb", hector);
        int adelaide = s.ready("Bob", "Adelaide Davis", 5);
        s.hand("Bob", "Personal Scourge");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Adelaide Davis blocks",
                "Anna: Bomb: 5R damage", "Bob: strike with Personal Scourge [dem]");
        assertEquals(5, s.c(adelaide).counters, log(s));
        assertEquals(9 - 5 - 1, s.c(hector).counters, "its own 5 and the Scourge's 1: " + log(s));
    }

    /** Psyche! [CEL]: the queued combat is still part of the action, which Form of Mist can continue (LSJ 20021213). */
    @Test
    void psycheCombatThenFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 5);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: pass", "Bob: pass", "Bob: play Psyche! [CEL]", "Anna: Form of Mist [PRO]", "Anna: yes");
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
        assertTrue(log(s).contains("continues as if unblocked"), log(s));
    }

    /** Stutter-Step [CEL]: its dodge protects against a first strike, its hand strike inflicts damage at normal resolution (ANK 20200601). */
    @Test
    void stutterStepAgainstFirstStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Stutter-Step");
        int chris = s.ready("Bob", "Christopher Houghton", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Christopher Houghton blocks",
                "Bob: first strike", "Anna: strike with Stutter-Step [CEL]");
        assertEquals(5, s.c(tamoszius).counters, log(s));
        assertEquals(6 - 1 - 1, s.c(chris).counters, "the ability's blood and the hand strike: " + log(s));
    }

    /** Hidden Lurker is played only by the acting minion's controller (LSJ 19990425): not by the blocker's. */
    @Test
    void hiddenLurkerOnlyByTheActingController() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Caliban", 6);
        s.ready("Bob", "Agrippina", 4);
        s.hand("Bob", "Hidden Lurker");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertFalse(offered(s, "Bob", "Hidden Lurker"), log(s));
    }

    /** Peace Treaty is called with no weapon in play (RTR 20010711). */
    @Test
    void peaceTreatyWithNoWeapons() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Peace Treaty");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Peace Treaty", "Anna: Peace Treaty: 1 vote for");
        assertTrue(log(s).contains("passes"), log(s));
    }

    /** Peace Treaty: a weapon with no pool cost may be burned rather than kept for nothing (ANK 20190724). */
    @Test
    void peaceTreatyBurnsAFreeWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Peace Treaty");
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int stake = s.on("Bob", "Wooden Stake", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Peace Treaty", "Bob: no block", "Anna: Peace Treaty: 1 vote for",
                "Bob: burn");
        assertEquals(Zone.ASH_HEAP, s.c(stake).zone(), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Minion Tap: the cost Secure Haven adds is paid as the pool is gained, so its player isn't ousted between (LSJ 20020620). */
    @Test
    void minionTapCostWithItsGain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int trevon = s.ready("Anna", "Trevon Parker", 4);
        s.on("Anna", "Secure Haven", trevon);
        s.ready("Bob", "Tamoszius", 4);
        s.g.player(s.seat("Anna")).pool = 1;
        s.hand("Anna", "Minion Tap");
        s.turn("Anna", Phase.MASTER).run("Anna: play Minion Tap", "Anna: Trevon Parker", "Anna: 3");
        assertFalse(s.g.player(s.seat("Anna")).ousted, log(s));
        assertEquals(1 - 1 + 3, s.pool("Anna"), log(s));
    }

    /** Command of the Beast [DOM] doesn't count against the limit: a limited bleed modifier goes before or after it (LSJ 20100218). */
    @Test
    void commandOfTheBeastBeforeOrAfterALimitedBleed() {
        for (boolean commandFirst : new boolean[]{true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Arika", 6);
            s.hand("Anna", "Command of the Beast", "Conditioning");
            String[] cards = commandFirst
                    ? new String[]{"Anna: play Command of the Beast [DOM]", "Anna: play Conditioning [DOM]"}
                    : new String[]{"Anna: play Conditioning [DOM]", "Anna: play Command of the Beast [DOM]"};
            s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", cards[0], cards[1]);
            assertEquals(30 - 3 - 1 - 3, s.pool("Bob"), log(s));
        }
    }
}
