package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.TwilightRebellionRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Ebony Kingdom's cards, and the earlier ones that waited for them. */
class EbonyKingdomRulingsTest {

    /** Week of Nightmares stops the hunt as normal, not Abactor's hunt, whose own text applies (G00120, LSJ 20090606). */
    @Test
    void abactorUnderWeekOfNightmares() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 1);
        s.card("Anna", "Week of Nightmares", Zone.IN_PLAY);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().contains("Andrei Puxon hunts"), log(s));
        s.run("Anna: Andrei Puxon plays Abactor");
        assertEquals(Math.min(6, s.g.capacity(andrei)), s.c(andrei).counters, log(s));
    }

    /** Set's Curse on Ilomba: Ilomba isn't burned, its bearer burns a blood instead, so the Curse stays out of play (ANK 20190422). */
    @Test
    void setsCurseOnIlomba() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int curse = s.card("Anna", "Set's Curse", Zone.HAND);
        int bob = s.ready("Bob", "Mamadou Keita", 4);
        int il = s.on("Bob", "Ilomba", bob);
        s.c(il).counters = 1;
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Set's Curse [ser]", "Anna: Ilomba");
        assertEquals(Zone.ON_CARD, s.c(il).zone(), log(s));
        assertEquals(3, s.c(bob).counters, log(s));
        assertTrue(s.c(curse).zone() != Zone.READY && s.c(curse).zone() != Zone.IN_PLAY, log(s));
    }

    /** Abactor: no blood gained, no successful resolution, so no blood hunt (LSJ 20090411). */
    @Test
    void abactorWithoutBloodCallsNoBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 5);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Abactor");
        assertFalse(log(s).contains("blood hunt is called"), log(s));
    }

    /** Abactor is no diablerie: its vampire has committed none (LSJ 20090724). */
    @Test
    void abactorIsNoDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 1);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Abactor");
        assertTrue(log(s).contains("blood hunt on Andrei Puxon"), log(s));
        assertEquals(-1, s.c(andrei).diablerieTurn, log(s));
    }

    /** Abactor's referendum is a blood hunt: Trophy: Diablerie keeps it from being called (LSJ 20091026). */
    @Test
    void abactorWithTrophyDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 1);
        s.on("Anna", "Trophy: Diablerie", andrei);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Abactor");
        assertTrue(log(s).contains("no blood hunt is called"), log(s));
    }

    /** Impundulu steals from a vampire with no blood too (RTR 20010711): nothing moves. */
    @Test
    void impunduluStealsFromAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int imp = s.ready("Anna", "Impundulu", 1);
        int bob = s.ready("Bob", "Brandon Grime", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Impundulu action: steal", "Anna: Bob", "Anna: Brandon Grime");
        assertTrue(log(s).contains("steals 0 from Brandon Grime"), log(s));
    }

    /** Impundulu stealing from his controller's own minion takes an undirected action: the prey may block (ANK 20180917). */
    @Test
    void impunduluOnYourOwnMinionIsUndirected() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara", "Dan");
        s.ready("Anna", "Impundulu", 1);
        s.ready("Anna", "Mamadou Keita", 3);
        s.ready("Bob", "Brandon Grime", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Impundulu action: steal", "Anna: Anna", "Anna: Mamadou Keita");
        assertFalse(s.asked("Bob", "action.block").isEmpty(), log(s));
    }

    /** Make an Example: by a locked Guruhi too (PIB 20150720). */
    @Test
    void makeAnExampleByALockedGuruhi() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mam = s.ready("Anna", "Mamadou Keita", 5);
        int nana = s.ready("Anna", "Nana Buruku", 3);
        s.c(nana).locked = true;
        int bob = s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Make an Example");
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: play Make an Example with Nana Buruku");
        assertEquals(3, s.c(mam).counters, log(s));
        assertEquals(3, s.c(bob).counters, log(s));
    }

    /** Make an Example: not by a Guruhi in torpor (PIB 20150720). */
    @Test
    void makeAnExampleNotFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mamadou Keita", 5);
        s.torpor("Anna", "Nana Buruku", 3);
        s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Make an Example");
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita bleeds Bob", "Bob: Brandon Grime blocks");
        assertFalse(offered(s, "plays Make an Example"), log(s));
    }

    /** 419 Operation: the prey may burn the Edge to burn it even with no counters on it (ANK 20221011-3). */
    @Test
    void operation419BurnedWithNoCounters() {
        Scenario s = Scenario.table("Anna", "Bob");
        int op = s.card("Anna", "419 Operation", Zone.IN_PLAY);
        s.ready("Bob", "Brandon Grime", 3);
        s.edge("Bob");
        s.turn("Bob", Phase.MINION).run("Bob: burn");
        assertEquals(Zone.ASH_HEAP, s.c(op).zone(), log(s));
    }

    /** Ilomba: each point of damage to it is a blood of the minion it is on (ANK 20180525). */
    @Test
    void ilombaEachPoint() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Mamadou Keita", 5);
        int il = s.on("Anna", "Ilomba", v);
        s.c(il).counters = 1;
        Prims.damageRetainer(s.g, il, 3, false, -1);
        assertEquals(Zone.ON_CARD, s.c(il).zone(), log(s));
        assertEquals(2, s.c(v).counters, log(s));
    }

    /** Inceptor: its vampire plays the stored cards' copies with the basic level too (LSJ 20090508). */
    @Test
    void inceptorAtTheBasicLevel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Ismitta", 3);
        int inc = s.on("Anna", "Inceptor", v);
        s.g.store(s.card("Anna", "Conditioning", Zone.HAND), inc);
        s.hand("Anna", "Conditioning");
        s.turn("Anna", Phase.MINION).run("Anna: Ismitta bleeds Bob");
        assertTrue(offered(s, "Conditioning [dom]"), log(s));
    }

    /** Supernatural Resistance cancels a strike card: its minion chooses a strike again, the same card too (LSJ 20090818). */
    @Test
    void supernaturalResistanceStrikeChosenAgain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Mamadou Keita", 5);
        for (int i = 0; i < 3; i++) {
            s.on("Anna", "Orun", v);
        }
        s.hand("Anna", "Supernatural Resistance");
        s.ready("Bob", "Brandon Grime", 5);
        s.hand("Bob", "Theft of Vitae", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita bleeds Bob", "Bob: Brandon Grime blocks",
                "Bob: strike with Theft of Vitae", "Anna: Supernatural Resistance");
        assertTrue(log(s).contains("cancel"), log(s));
        assertEquals(2, s.asked("Bob", "combat.strike").size(), log(s));
    }

    /** Savannah Runner [cel]: the blood is burned as it resolves, so a Laibon with none can't play it (ANK 20210226). */
    @Test
    void savannahRunnerNeedsTheBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Impundulu", 1);
        s.ready("Anna", "Brandon Grime", 3);
        s.ready("Bob", "Kenyatta", 0);
        s.hand("Bob", "Savannah Runner");
        s.turn("Anna", Phase.MINION).run("Anna: Impundulu action: steal", "Anna: Bob", "Anna: Kenyatta", "Bob: Kenyatta blocks");
        assertFalse(offered(s, "Savannah Runner"), log(s));
    }

    /** Brutal Influence: Orun on a vampire that isn't Laibon may be locked, and none burns for the bleed (ANK 20221208). */
    @Test
    void brutalInfluenceWithOrunOnANonLaibon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Brandon Grime", 5);
        int orun = s.on("Anna", "Orun", v);
        s.hand("Anna", "Brutal Influence");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Brandon Grime plays Brutal Influence [pot]", "Anna: yes", "Anna: 1");
        assertEquals(pool - 3, s.pool("Bob"), log(s));
        assertEquals(Zone.ON_CARD, s.c(orun).zone(), log(s));
    }

    /** Bamba: one Master: Discipline card in all, from library, hand or ash heap (LSJ 20090528-1). */
    @Test
    void bambaFetchesOneCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mamadou Keita", 5);
        s.hand("Anna", "Bamba");
        int cel = s.card("Anna", "Celerity", Zone.HAND);
        int pot = s.card("Anna", "Potence", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita plays Bamba", "Anna: yes", "Anna: from hand", "Anna: Celerity");
        assertEquals(Zone.ON_CARD, s.c(cel).zone(), log(s));
        assertTrue(s.c(pot).zone() != Zone.ON_CARD, log(s));
    }

    /** Lucian: a strike to end combat whose damage comes after combat is a strike against him, taxed (LSJ 20031118). */
    @Test
    void lucianTaxesCatatonicFear() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lucian, the Perfect", 5);
        int bat = s.ready("Bob", "Batsheva", 5);
        s.hand("Bob", "Catatonic Fear");
        s.turn("Anna", Phase.MINION).run("Anna: Lucian, the Perfect bleeds Bob", "Bob: Batsheva blocks",
                "Bob: strike with Catatonic Fear [PRE]");
        assertTrue(s.c(bat).counters <= 3, log(s));
    }

    /** Lucian: a strike aimed at a retainer on him is no strike against him, so it costs nothing more (LSJ 20090528-2). */
    @Test
    void lucianDoesNotTaxAStrikeAtHisRetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lucian = s.ready("Anna", "Lucian, the Perfect", 5);
        s.on("Anna", "Raven Spy", lucian);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        s.hand("Bob", "Target Retainer");
        s.turn("Anna", Phase.MINION).run("Anna: Lucian, the Perfect bleeds Bob", "Bob: Brandon Grime blocks",
                "Bob: hand strike", "Bob: play Target Retainer", "Bob: strike_at_retainer", "Bob: Raven Spy");
        assertTrue(log(s).contains("gets back the 1 blood"), log(s));
    }

    /** Familial Bond: not played when the intercept isn't needed (ANK 20200329). */
    @Test
    void familialBondOnlyWhenNeeded() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 4);
        s.ready("Bob", "Mamadou Keita", 4);
        s.hand("Bob", "Familial Bond");
        s.turn("Anna", Phase.MINION).run("Anna: Brandon Grime bleeds Bob", "Bob: Mamadou Keita blocks");
        assertFalse(offered(s, "Familial Bond"), log(s));
    }

    /** Jibade el-Bahrawi's prevention may be used more than once each combat (LSJ 20040617). */
    @Test
    void jibadePreventsTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jib = s.g.newCard(200704, s.seat("Anna"), Zone.READY);
        s.c(jib).counters = 5;
        s.on("Anna", "Aye", jib);
        s.on("Anna", "Aye", jib);
        int runner = s.ready("Anna", "Tunnel Runner", 2);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        s.on("Bob", "Chainsaw", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Tunnel Runner bleeds Bob", "Bob: Brandon Grime blocks", "Bob: Chainsaw",
                "Anna: use Jibade", "Anna: use Jibade");
        assertEquals(3, s.c(jib).counters, log(s));
        assertEquals(Zone.READY, s.c(runner).zone(), log(s));
    }

    /** Blood Shield: the striker's 2 blood burn as the damage is prevented, before it mends (LSJ 20090528-1). */
    @Test
    void bloodShieldBurnsBeforeTheMend() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mam = s.ready("Anna", "Mamadou Keita", 4);
        s.on("Anna", "Blood Shield", mam);
        int bob = s.ready("Bob", "Brandon Grime", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: Blood Shield");
        assertEquals(Zone.TORPOR, s.c(bob).zone(), log(s));
    }

    /** Taking the Skin: Minion: a minion burned in combat was burned by its opponent (LSJ 20090922). */
    @Test
    void takingTheSkinAfterACombatBurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kik = s.ready("Anna", "Kikiyaon, The", 4);
        s.hand("Anna", "Taking the Skin: Minion");
        int imp = s.ready("Bob", "Impundulu", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Kikiyaon, The bleeds Bob", "Bob: Impundulu blocks",
                "Anna: Taking the Skin: Minion");
        assertEquals(Zone.ASH_HEAP, s.c(imp).zone(), log(s));
        assertTrue(s.c(kik).attached.stream().anyMatch(x -> s.g.name(x).equals("Taking the Skin: Minion")), log(s));
    }
}
