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

/**
 * Keepers of Tradition (2008), with the promos of August to November 2008: every card runs, a scenario for each kernel
 * piece it brought.
 */
class KeepersOfTraditionTest {

    static final Set<String> SETS = Set.of("KoT", "Promo-20080810", "Promo-20081023", "Promo-20081119");

    static List<Card> kot() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        // Monocle of Clarity is not ported (a free question between players, see the design notes)
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet) && c.id() != 101240).toList();
    }

    @Test
    void everyKeepersOfTraditionCardRuns() {
        assertEquals(List.of(), problems(kot()));
    }

    /** Hardestadt: a vampire contesting his title must yield it in its own unlock phase, paying nothing. */
    @Test
    void hardestadtsRivalYields() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hard = s.ready("Anna", "Hardestadt", 5);
        int arika = s.ready("Bob", "Arika", 5);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(null, s.g.title(arika), log(s));
        assertEquals(5, s.c(arika).counters, log(s));
    }

    /** Freddy Gage: titled vampires get +1 bleed against his controller. */
    @Test
    void freddyGageTitledBleedMore() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Freddy Gage", 1);
        s.ready("Bob", "Johannes Castelein", 5);
        s.ready("Bob", "Hiram \"Hide\" DeVries", 3);
        int pool = s.pool("Anna");
        s.turn("Bob", Phase.MINION).run("Bob: Johannes Castelein bleeds Anna");
        assertEquals(pool - 2, s.pool("Anna"), log(s));
        pool = s.pool("Anna");
        s.run("Bob: Hiram \"Hide\" DeVries bleeds Anna");
        assertEquals(pool - 1, s.pool("Anna"), log(s));
    }

    /** Santaleous: +1 bleed for each unique hunting ground in play, any Methuselah's. */
    @Test
    void santaleousBleedsByHuntingGrounds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Santaleous", 5);
        s.card("Anna", "Papillon", Zone.IN_PLAY);
        s.card("Bob", "Ventrue Headquarters", Zone.IN_PLAY);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Santaleous bleeds Bob");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Miguel Cordovera: in their minion phase his controller's predator may burn 1 pool to take and unlock him. */
    @Test
    void miguelGoesToThePredatorForTheMinionPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int miguel = s.ready("Anna", "Miguel Cordovera", 5);
        s.c(miguel).locked = true;
        int pool = s.pool("Bob");
        s.turn("Bob", Phase.MINION).run("Bob: steal");
        assertEquals(pool - 1, s.pool("Bob"), log(s));
        assertEquals(s.seat("Bob"), s.g.controller(miguel), log(s));
        assertFalse(s.c(miguel).locked, log(s));
        s.run("Bob: end the minion phase");
        assertEquals(s.seat("Anna"), s.g.controller(miguel), log(s));
    }

    /** Reiner Stoschka: Master: Discipline cards are trifles, so the first gives another master phase action. */
    @Test
    void reinerMakesMasterDisciplinesTrifles() {
        Scenario s = Scenario.table("Anna", "Bob");
        int reiner = s.ready("Anna", "Reiner Stoschka", 5);
        s.hand("Anna", "Celerity", "Potence");
        s.turn("Anna", Phase.MASTER).run("Anna: play Celerity", "Anna: Reiner Stoschka", "Anna: play Potence", "Anna: Reiner Stoschka");
        assertEquals(2, s.c(reiner).attached.size(), log(s));
    }

    /** Mictlantecuhtli: damage from weapons does nothing to him. */
    @Test
    void mictlantecuhtliIgnoresWeapons() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mic = s.ready("Anna", "Mictlantecuhtli", 6);
        int bob = s.ready("Bob", "Hiram \"Hide\" DeVries", 3);
        s.on("Bob", "Flamethrower", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Mictlantecuhtli bleeds Bob", "Bob: Hiram \"Hide\" DeVries blocks",
                "Bob: Flamethrower: 2R aggravated damage");
        assertEquals(6, s.c(mic).counters, log(s));
        assertTrue(log(s).contains("is not affected by damage from Flamethrower"), log(s));
    }

    /** The Ankou: a vampire that hunted successfully may be burned by the Ankou's (D) action, on another's turn too. */
    @Test
    void theAnkouBurnsAHunterOnAnotherTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ankou, The", 6);
        int hiram = s.ready("Bob", "Hiram \"Hide\" DeVries", 1);
        s.turn("Bob", Phase.MINION).run("Bob: Hiram \"Hide\" DeVries hunts", "Anna: burn the hunter", "Anna: Hiram");
        assertEquals(Zone.ASH_HEAP, s.c(hiram).zone, log(s));
    }

    /** Hiram "Hide" DeVries: actions to burn a location his controller controls cost 1 more blood. */
    @Test
    void hiramTaxesBurningYourLocations() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hiram \"Hide\" DeVries", 3);
        int loc = s.card("Anna", "Papillon", Zone.IN_PLAY);
        s.ready("Bob", "Brandon Grime", 5);
        s.hand("Bob", "Smash and Grab");
        s.turn("Bob", Phase.MINION).run("Bob: Brandon Grime plays Smash and Grab [pot]", "Bob: Papillon");
        assertEquals(Zone.ASH_HEAP, s.c(loc).zone, log(s));
        assertTrue(log(s).contains("pays 1 blood for the"), log(s));
    }

    /** Repair the Undead Flesh: in combat its vampire burns 3 blood (2 with [FOR]) to heal each point of aggravated damage. */
    @Test
    void repairTheUndeadFleshHealsAggravatedDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Hardestadt", 8);
        int rep = s.on("Anna", "Repair the Undead Flesh", v);
        assertTrue(s.c(rep).zone == Zone.ON_CARD);
        int bob = s.ready("Bob", "Brandon Grime", 5);
        s.on("Bob", "Flamethrower", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Hardestadt bleeds Bob", "Bob: Brandon Grime blocks",
                "Bob: Flamethrower: 2R aggravated damage");
        assertEquals(2, s.c(v).counters, log(s));
        assertTrue(log(s).contains("burns 3 blood to heal 1 aggravated damage"), log(s));
    }

    /** Ephor: its Ventrue forces a vampire to yield a contested title as a (D) action. */
    @Test
    void ephorForcesAContestedTitleYielded() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hard = s.ready("Anna", "Hardestadt", 5);
        s.on("Anna", "Ephor", hard);
        int arika = s.ready("Bob", "Arika", 5);
        s.ready("Bob", "Hiram \"Hide\" DeVries", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Hardestadt others Ephor", "Anna: Arika");
        assertTrue(log(s).contains("Arika yields the title"), log(s));
    }

    /** Subdued by the Blood: a diablerist of a vampire more than twice its capacity is removed, the victim back. */
    @Test
    void subduedByTheBloodRestoresTheVictim() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hiram = s.ready("Anna", "Hiram \"Hide\" DeVries", 2);
        int arika = s.torpor("Bob", "Arika", 0);
        s.hand("Bob", "Subdued by the Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Hiram \"Hide\" DeVries diablerises Arika", "Bob: play Subdued by the Blood");
        assertEquals(Zone.READY, s.c(arika).zone, log(s));
        assertEquals(Zone.REMOVED, s.c(hiram).zone, log(s));
    }

    /** Persona Non Grata: its vampire cannot gain a non-Anarch title. */
    @Test
    void personaNonGrataKeepsTitlesAway() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Brandon Grime", 5);
        s.on("Bob", "Persona Non Grata", v);
        s.on("Anna", "Praxis Seizure: Berlin", v);
        assertEquals(null, s.g.title(v), log(s));
    }

    /** Soul Scan [aus]: a younger vampire without Obfuscate from the crypt to the uncontrolled region. */
    @Test
    void soulScanFindsAYoungerVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Reiner Stoschka", 5);
        s.crypt("Anna", "Hiram \"Hide\" DeVries", "Brandon Grime");
        s.hand("Anna", "Soul Scan");
        s.turn("Anna", Phase.MINION).run("Anna: Reiner Stoschka plays Soul Scan [aus]", "Anna: Brandon Grime");
        assertTrue(log(s).contains("Brandon Grime"), log(s));
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.UNCONTROLLED).size(), log(s));
    }

    /** Zelios: he may lock to pay a location's pool cost with his blood. */
    @Test
    void zeliosPaysForALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int z = s.ready("Anna", "Zelios", 5);
        s.ready("Anna", "Johannes Castelein", 5);
        s.hand("Anna", "Papillon");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MASTER).run("Anna: play Papillon", "Anna: use Zelios");
        assertEquals(pool, s.pool("Anna"), log(s));
        assertEquals(2, s.c(z).counters, log(s));
        assertTrue(s.c(z).locked, log(s));
    }

    /** Kateline Nadasdy: in the polling of a political action she burns 1 blood to make a vampire abstain, of any age. */
    @Test
    void katelineMakesAnOlderVampireAbstain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Kateline Nadasdy", 4);
        s.ready("Bob", "Hardestadt", 5);
        s.ready("Bob", "Dmitra Ilyanova", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Dmitra Ilyanova calls a referendum on Dmitra Ilyanova", "Bob: 1 point to Dmitra",
                "Bob: 1 point to Dmitra", "Bob: 1 point to Dmitra", "Bob: 1 point to Dmitra", "Anna: use Kateline Nadasdy",
                "Anna: Hardestadt");
        assertEquals(3, s.c(k).counters, log(s));
        assertTrue(log(s).contains("Hardestadt abstains"), log(s));
    }

    /** Dmitra Ilyanova: her referendum's 4 blood go to ready vampires, any of them. */
    @Test
    void dmitraDistributesBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int d = s.ready("Anna", "Dmitra Ilyanova", 5);
        int h = s.ready("Anna", "Hiram \"Hide\" DeVries", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Dmitra Ilyanova calls a referendum on Dmitra Ilyanova", "Anna: 1 point to Hiram",
                "Anna: 1 point to Hiram", "Anna: 1 point to Hiram", "Anna: 1 point to Dmitra", "Anna: Dmitra Ilyanova: 3 votes for");
        assertEquals(4, s.c(h).counters, log(s));
        assertEquals(6, s.c(d).counters, log(s));
    }

    /** Force of Personality [PRE]: vampires burn 1 blood to attempt the block; non-zombie allies cannot. */
    @Test
    void forceOfPersonalityTaxesBlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Johannes Castelein", 5);
        int b = s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Force of Personality");
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein bleeds Bob", "Anna: Force of Personality [PRE]",
                "Bob: Brandon Grime blocks");
        assertTrue(log(s).contains("Brandon Grime burns 1 blood to attempt to block"), log(s));
    }

    /** Johannes Castelein: the Methuselah cancelling a political action card he plays burns 2 pool. */
    @Test
    void johannesPunishesTheCanceller() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Johannes Castelein", 5);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Direct Intervention");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein plays Kine Resources Contested",
                "Bob: play Direct Intervention");
        assertTrue(log(s).contains("Direct Intervention"), log(s));
        assertEquals(pool - 3, s.pool("Bob"), log(s)); // 1 for Direct Intervention, 2 for Johannes
    }

    /** Karen Suadela: while she is a prince, Gehenna events do not affect her (Restricted Vitae lets her hunt). */
    @Test
    void karenIgnoresGehennaEvents() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Karen Suadela", 3);
        s.ready("Anna", "Brandon Grime", 3);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run();
        List<String> labels = s.labels();
        assertTrue(labels.contains("Karen Suadela hunts"), labels.toString());
        assertFalse(labels.contains("Brandon Grime hunts"), labels.toString());
    }

    /** Target Retainer: the strike is aimed at a retainer on the opposing minion instead. */
    @Test
    void targetRetainerStrikesTheRetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Karen Suadela", 3);
        int b = s.ready("Bob", "Brandon Grime", 5);
        int spy = s.on("Bob", "Raven Spy", b);
        s.c(spy).counters = 1;
        s.hand("Anna", "Target Retainer");
        s.turn("Anna", Phase.MINION).run("Anna: Karen Suadela bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: play Target Retainer", "Anna: strike_at_retainer", "Anna: Raven Spy");
        assertEquals(Zone.ASH_HEAP, s.c(spy).zone, log(s));
        assertEquals(5, s.c(b).counters, log(s));
    }

    /** The Oath: played when the opposing vampire steals blood, it puts an oath counter on that vampire. */
    @Test
    void theOathMarksTheThief() {
        Scenario s = Scenario.table("Anna", "Bob");
        int h = s.ready("Anna", "Johannes Castelein", 5);
        int r = s.ready("Bob", "Reiner Stoschka", 4);
        s.hand("Bob", "Theft of Vitae");
        s.hand("Anna", "Oath, The");
        s.turn("Bob", Phase.MINION).run("Bob: Reiner Stoschka bleeds Anna", "Anna: Johannes Castelein blocks",
                "Bob: Theft of Vitae [tha]", "Anna: play Oath, The");
        assertEquals(1, (int) s.c(r).kinds.getOrDefault("oath@" + s.seat("Anna"), 0), log(s));
        assertEquals(h, s.c(ArikaTurboTest.find(s, "Oath, The")).host(), log(s));
    }
}
