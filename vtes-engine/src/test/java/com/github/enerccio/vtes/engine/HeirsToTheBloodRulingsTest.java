package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Heirs to the Blood's cards, and the earlier ones that waited for them. */
class HeirsToTheBloodRulingsTest {

    /** Xeper is not titled: his votes are his own, not a title's (LSJ 20100601). */
    @Test
    void xeperIsNotTitled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int xeper = s.ready("Anna", "Xeper, Sultan of Lepers", 5);
        s.ready("Anna", "Annazir", 5);
        assertNull(s.g.title(xeper));
        assertEquals(2, s.g.votes(xeper), log(s));
    }

    /** Byzar's ability makes a diablerie unsuccessful: his blood and equipment stay on him (LSJ 20100228). */
    @Test
    void byzarEscapesADiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int byzar = s.torpor("Bob", "Byzar", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech diablerises Byzar", "Bob: use Byzar \"instead\"");
        assertEquals(Zone.TORPOR, s.c(byzar).zone(), log(s));
        assertEquals(2, s.c(byzar).counters, log(s));
        assertEquals(3, s.c(ayelech).counters, log(s));
        assertEquals(1, (int) s.c(byzar).kinds.getOrDefault("burn", 0), log(s));
    }

    /** Barrenness, Minor Curse: their burn option is usable while every vampire of yours with [mal] is in torpor (LSJ 20091203). */
    @Test
    void maleficiaBurnOptionWithTheVampireInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.torpor("Anna", "unnamed, The", 4);
        s.on("Anna", "Maleficia", unnamed);
        s.hand("Anna", "Barrenness");
        s.hand("Anna", "Minor Curse");
        s.turn("Anna", Phase.UNLOCK);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option") && l.contains("Barrenness")), s.labels().toString());
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option") && l.contains("Minor Curse")), s.labels().toString());
    }

    /** Strix: its burn option is usable while every vampire of yours with [str] is in torpor (LSJ 20091203). */
    @Test
    void strigaBurnOptionWithTheVampireInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.torpor("Anna", "unnamed, The", 4);
        s.on("Anna", "Striga", unnamed);
        s.hand("Anna", "Strix");
        s.turn("Anna", Phase.UNLOCK);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option") && l.contains("Strix")), s.labels().toString());
    }

    /** Qawiyya el-Ghaduba unlocks once each minion phase (ANK 20190207). */
    @Test
    void qawiyyaUnlocksOnceEachMinionPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int q = s.ready("Anna", "Qawiyya el-Ghaduba", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Qawiyya el-Ghaduba hunts", "Anna: use Qawiyya el-Ghaduba \"unlock\"",
                "Anna: Qawiyya el-Ghaduba hunts");
        assertTrue(s.c(q).locked, log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("\"unlock\"")), s.labels().toString());
    }

    /** Arishat's abstain cancels the votes the vampire had cast (LSJ 20100311), a priscus's ballot too (LSJ 19971001). */
    @Test
    void arishatCancelsCastVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Arishat", 4);
        int t = s.ready("Bob", "Timothy Crowley", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: Anna", "Anna: Anna",
                "Anna: Anna", "Anna: Bob", "Anna: Ayelech: 2 votes for", "Bob: Timothy Crowley: 2 votes against",
                "Anna: use Arishat \"abstain\"", "Anna: Timothy Crowley");
        assertTrue(log(s).contains("passes, 2 to 0"), log(s));
        assertEquals(Zone.READY, s.c(t).zone());
    }

    /** Helen Fairchild cannot take an action to equip (LSJ 20050315). */
    @Test
    void helenFairchildCannotEquip() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Helen Fairchild", 4);
        s.hand("Anna", "Flak Jacket");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Flak Jacket")), s.labels().toString());
    }

    /** Annazir can't take his ability's action twice in a turn (ANK 20220615). */
    @Test
    void annazirOnceEachTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Annazir", 6);
        s.card("Bob", "Ventrue Headquarters", Zone.IN_PLAY);
        s.card("Bob", "Elysium: The Arboretum", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Annazir action: burn location", "Anna: Bob", "Anna: Ventrue Headquarters");
        s.c(a).locked = false;
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("burn location")), s.labels().toString());
    }

    /** Annazir's action is directed at the location's controller (LSJ 20090324). */
    @Test
    void annazirDirectedAtTheController() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Annazir", 6);
        s.card("Cara", "Ventrue Headquarters", Zone.IN_PLAY);
        s.ready("Bob", "Ayelech", 3);
        s.ready("Cara", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Annazir action: burn location", "Anna: Cara", "Anna: Ventrue Headquarters");
        assertTrue(offered(s, "Cara", "Tamoszius blocks"), log(s));
        assertFalse(offered(s, "Bob", "Ayelech blocks"), log(s));
    }

    /** Grotesque, with no location to choose, removes itself from the game as it enters play (LSJ 20091216). */
    @Test
    void grotesqueWithNoLocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.card("Anna", "Grotesque", Zone.UNCONTROLLED);
        s.c(g).counters = 5;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Grotesque to the ready region");
        assertEquals(Zone.REMOVED, s.c(g).zone(), log(s));
    }

    /** Helen Fairchild may equip with equipment that is a location in play (LSJ 20050315). */
    @Test
    void helenFairchildTakesALocquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int helen = s.ready("Anna", "Helen Fairchild", 4);
        int manse = s.card("Anna", "Catacombs", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Helen Fairchild equips with Catacombs");
        assertEquals(helen, s.c(manse).host, log(s));
    }

    /** Danylo can't fetch equipment that is a location in play (LSJ 20080114). */
    @Test
    void danyloFetchesNoLocquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Danylo", 4);
        s.card("Anna", "Catacombs", Zone.LIBRARY);
        s.card("Anna", "Ventrue Headquarters", Zone.LIBRARY);
        s.card("Anna", "Elysium: The Arboretum", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Danylo action: search", "Anna: Ventrue Headquarters");
        assertTrue(offered(s, "Anna", "Elysium: The Arboretum"), log(s));
        assertFalse(offered(s, "Anna", "Catacombs"), log(s));
    }

    /** Anu Diptinatpa's +1 bleed is only for a bleeding acting minion (ANK 20220502). */
    @Test
    void anuOnlyOnABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anu Diptinatpa", 4);
        s.ready("Anna", "Ayelech", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech hunts");
        assertFalse(offered(s, "Anna", "use Anu Diptinatpa"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Anu Diptinatpa", 4);
        t.ready("Anna", "Ayelech", 4);
        t.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertTrue(offered(t, "Anna", "use Anu Diptinatpa"), log(t));
    }

    /** Thicker than Blood: the Blood Brother keeps the blood he had in the uncontrolled region (LSJ 20100206-2). */
    @Test
    void thickerThanBloodKeepsTheBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Barry", 3);
        int jerry = s.card("Anna", "Jerry", Zone.UNCONTROLLED);
        s.c(jerry).counters = 2;
        s.hand("Anna", "Thicker than Blood");
        s.turn("Anna", Phase.MASTER).run("Anna: play Thicker than Blood", "Anna: Barry", "Anna: Jerry");
        assertEquals(Zone.READY, s.c(jerry).zone(), log(s));
        assertEquals(2, s.c(jerry).counters, log(s));
    }

    /** Journal of Hrorsh: equipping it puts no counter on it (LSJ 20100207-2). */
    @Test
    void journalOfHrorshNoCounterForEquipping() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matthias", 4);
        int j = s.card("Anna", "Journal of Hrorsh", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Matthias equips with Journal of Hrorsh");
        assertEquals(0, s.c(j).counters, log(s));
    }

    /** Lord of Serenity [for] is not the rescue action: no blood is paid for the rescue, only the card's 3 (ANK 20181017). */
    @Test
    void lordOfSerenityPaysNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Blanche Hill", 4);
        int a = s.torpor("Anna", "Ayelech", 1);
        s.hand("Anna", "Lord of Serenity");
        s.turn("Anna", Phase.MINION).run("Anna: Blanche Hill plays Lord of Serenity [for]", "Anna: Ayelech", "Anna: Ayelech");
        assertEquals(Zone.READY, s.c(a).zone(), log(s));
        assertEquals(1, s.c(t).counters, log(s));
        assertEquals(1, s.c(a).counters, log(s));
    }

    /** Warding the Beast [val] is not the rescue action: no blood is paid (ANK 20181017). */
    @Test
    void wardingTheBeastPaysNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int d = s.ready("Anna", "Dela Eden", 4);
        int a = s.torpor("Anna", "Ayelech", 1);
        s.hand("Anna", "Warding the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Dela Eden plays Warding the Beast [val]", "Anna: Ayelech");
        assertEquals(Zone.READY, s.c(a).zone(), log(s));
        assertEquals(4, s.c(d).counters, log(s));
    }

    /** Shattering Crescendo [mel] needs a second Shattering Crescendo in hand (LSJ 20100208-2). */
    @Test
    void shatteringCrescendoNeedsASecondCopy() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angela Preston", 4);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "Shattering Crescendo");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Shattering Crescendo [mel]")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Angela Preston", 4);
        t.ready("Bob", "Ayelech", 4);
        t.hand("Anna", "Shattering Crescendo");
        t.hand("Anna", "Shattering Crescendo");
        t.turn("Anna", Phase.MINION);
        assertTrue(t.labels().stream().anyMatch(l -> l.contains("Shattering Crescendo [mel]")), t.labels().toString());
    }

    /** Great Symposium fetches one Kiasyd, not any number (ANK 20210304). */
    @Test
    void greatSymposiumFetchesOneKiasyd() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bartholomew", 4);
        int a = s.card("Anna", "Dame Hollerton", Zone.CRYPT);
        int b = s.card("Anna", "Greer Worder", Zone.CRYPT);
        s.hand("Anna", "Great Symposium");
        s.turn("Anna", Phase.MASTER).run("Anna: play Great Symposium", "Anna: Dame Hollerton", "Anna: Dame Hollerton", "Anna: Dame Hollerton", "Anna: Dame Hollerton");
        assertEquals(Zone.UNCONTROLLED, s.c(a).zone(), log(s));
        assertEquals(Zone.CRYPT, s.c(b).zone(), log(s));
        assertEquals(3, s.c(a).counters, log(s));
    }

    /** Great Symposium: a search that finds nothing still distributes the 3 blood (LSJ 20100306). */
    @Test
    void greatSymposiumWithAFailedSearch() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bartholomew", 4);
        int a = s.card("Anna", "Dame Hollerton", Zone.UNCONTROLLED);
        s.hand("Anna", "Great Symposium");
        s.turn("Anna", Phase.MASTER).run("Anna: play Great Symposium", "Anna: Dame Hollerton", "Anna: Dame Hollerton", "Anna: Dame Hollerton");
        assertEquals(3, s.c(a).counters, log(s));
    }

    /** The Rising: any pool a Methuselah would gain is gaining pool (ANK 20181105): Off Kilter's goes to the bank without the Edge. */
    @Test
    void theRisingTakesOffKiltersPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        s.card("Anna", "Rising, The", Zone.IN_PLAY);
        s.hand("Anna", "Off Kilter");
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Abebe plays Off Kilter");
        assertEquals(10, s.g.player(0).pool, log(s));
        assertEquals(0, s.g.edge, log(s));
    }

    /** The Rising: Off Kilter's additional pool is lost, the Edge being burned before it is gained (LSJ 20100207). */
    @Test
    void theRisingAndOffKiltersEdge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        s.card("Anna", "Rising, The", Zone.IN_PLAY);
        s.hand("Anna", "Off Kilter");
        s.pool("Anna", 10);
        s.edge("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Abebe plays Off Kilter", "Anna: yes");
        assertEquals(11, s.g.player(0).pool, log(s));
        assertEquals(-1, s.g.edge, log(s));
    }

    /**
     * Byzar's replacement leaves Sacrificial Lamb nothing (LSJ 20100423, LSJ 20091217): he goes to torpor, the acting
     * vampire gains no blood and his equipment stays on him.
     */
    @Test
    void sacrificialLambOnByzar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aaron = s.ready("Anna", "Aaron Bathurst", 4);
        int byzar = s.torpor("Anna", "Byzar", 1);
        int vest = s.on("Anna", "Kevlar Vest", byzar);
        s.hand("Anna", "Sacrificial Lamb");
        s.turn("Anna", Phase.MINION).run("Anna: Aaron Bathurst plays Sacrificial Lamb [obf]", "Anna: Byzar", "Anna: yes",
                "Anna: use Byzar \"instead\"");
        assertEquals(Zone.TORPOR, s.c(byzar).zone(), log(s));
        assertEquals(1, s.c(aaron).counters, log(s)); // only the card's 3 blood paid
        assertEquals(byzar, s.c(vest).host, log(s));
    }

    /** Gremlins [myt] is directed at the Methuselah controlling the equipment (LSJ 20090324). */
    @Test
    void gremlinsDirectedAtTheEquipmentsController() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Greer Worder", 4);
        s.ready("Bob", "Ayelech", 4);
        int t = s.ready("Cara", "Tamoszius", 4);
        s.on("Cara", "Kevlar Vest", t);
        s.hand("Anna", "Gremlins");
        s.turn("Anna", Phase.MINION).run("Anna: Greer Worder plays Gremlins [myt]", "Anna: Kevlar Vest");
        assertTrue(offered(s, "Cara", "Tamoszius blocks"), log(s));
        assertFalse(offered(s, "Bob", "Ayelech blocks"), log(s));
    }

    /** Cavalier works when another vampire pays the action's blood: a rescue (LSJ 20100315). */
    @Test
    void cavalierAfterARescue() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", "Cavalier", a);
        s.torpor("Anna", "Tamoszius", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech rescues Tamoszius", "Anna: Ayelech pays 2");
        assertTrue(offered(s, "Anna", "use Cavalier"), log(s));
    }

    /** Summon History: X is chosen as the card is played, each X a play of its own (LSJ 20100314). */
    @Test
    void summonHistoryChoosesX() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gwyedd", 4);
        s.hand("Anna", "Summon History");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().filter(l -> l.contains("Summon History")).count() > 2, s.labels().toString());
    }

    /** Shadow Court Satyr's "when he enters play" applies however he comes in: Pressing Flesh (ANK 20170309-2). */
    @Test
    void shadowCourtSatyrThroughPressingFlesh() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        s.c(s.card("Anna", "Shadow Court Satyr", Zone.ASH_HEAP)).burnedTurn = 0;
        int card = s.card("Anna", "Hidden Strength", Zone.HAND);
        s.hand("Anna", "Pressing Flesh");
        s.turn("Anna", Phase.MINION).run("Anna: Abebe plays Pressing Flesh [thn]", "Anna: Shadow Court Satyr", "Anna: yes",
                "Anna: Hidden Strength");
        assertEquals(Zone.STORED, s.c(card).zone(), log(s));
    }

    /** Cry Wolf brought back by Pressing Flesh, a zombie and no werewolf, keeps his text (LSJ 20100212). */
    @Test
    void cryWolfThroughPressingFlesh() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        int cw = s.card("Anna", "Cry Wolf", Zone.ASH_HEAP);
        s.c(cw).burnedTurn = 0;
        s.hand("Anna", "Pressing Flesh");
        s.turn("Anna", Phase.MINION).run("Anna: Abebe plays Pressing Flesh [thn]", "Anna: Cry Wolf");
        assertEquals(Zone.READY, s.c(cw).zone(), log(s));
        assertTrue(Statics.has(s.g, "does_not_unlock", cw), log(s));
    }

    /** Hunger Moon: a hunt that gains no blood is no successful hunt, so it takes nothing (LSJ 20050720-2). */
    @Test
    void hungerMoonNeedsTheBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 4);
        s.c(t).counters = s.g.capacity(t); // full: the hunt gains nothing
        int moon = s.card("Bob", "Hunger Moon", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts");
        assertEquals(0, s.c(moon).counters, log(s));
    }

    /** Raw Recruit: the vampire it makes is not unique (LSJ 20100221), and the blood and cards on its target are burned (LSJ 20100302-2). */
    @Test
    void rawRecruitMakesANonUniqueVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Elysium: The Arboretum", Zone.IN_PLAY);
        s.ready("Anna", "Grotesque", 4);
        s.ready("Anna", "Aidan Lyle", 4);
        int a = s.torpor("Bob", "Ayelech", 2);
        int vest = s.on("Bob", "Kevlar Vest", a);
        int rr = s.card("Anna", "Raw Recruit", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Grotesque plays Raw Recruit", "Anna: Ayelech");
        assertEquals(0, s.c(a).counters, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(vest).zone(), log(s));
        s.run("Anna: Aidan Lyle others Raw Recruit");
        assertTrue(s.g.isVampire(rr), log(s));
        assertFalse(s.g.unique(rr), log(s));
    }

    /** Death Seeker cancels a strike card as it is played, and another strike is chosen (LSJ 20100206). */
    @Test
    void deathSeekerLetsAnotherStrikeBeChosen() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adonai", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Death Seeker");
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Adonai bleeds Bob", "Bob: Tamoszius blocks",
                "Bob: strike with Dodge", "Anna: play Death Seeker with Adonai");
        assertTrue(log(s).contains("Dodge is cancelled"), log(s));
        assertTrue(log(s).contains("Tamoszius strikes: hand strike"), log(s));
    }

    /** Hide the Heart [val]: an ally has no blood to pay, so its action fails (LSJ 20050216). */
    @Test
    void hideTheHeartAnAllyCannotPay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adonai", 4);
        s.card("Bob", "Rock Cat", Zone.READY);
        s.hand("Anna", "Hide the Heart");
        s.pool("Anna", 20);
        s.turn("Bob", Phase.MINION).run("Bob: Rock Cat bleeds Anna", "Anna: play Hide the Heart [val] with Adonai");
        assertEquals(20, s.g.player(0).pool, log(s));
    }

    /** Hide the Heart [VAL]: reducing a bleed against another Methuselah locks the vampire (ANK 20230817). */
    @Test
    void hideTheHeartLocksForAnotherMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        int adonai = s.ready("Anna", "Adonai", 4);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "Hide the Heart");
        s.pool("Cara", 20);
        s.turn("Bob", Phase.MINION).run("Bob: Ayelech bleeds Cara", "Anna: play Hide the Heart [VAL] with Adonai");
        assertTrue(s.c(adonai).locked, log(s));
        assertEquals(20, s.g.player(2).pool, log(s));
    }

    /** Loving Agony [val] dodged does no damage after combat (LSJ 19980526). */
    @Test
    void lovingAgonyDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adonai", 4);
        int t = s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Loving Agony");
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Adonai bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: strike with Loving Agony [val]", "Bob: strike with Dodge");
        assertEquals(4, s.c(t).counters, log(s));
    }

    /** Loving Agony [val]'s damage is the vampire's, not environmental, so Nephandus reduces it (RTR 19970630). */
    @Test
    void lovingAgonyIsTheVampiresDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adonai", 4);
        int n = s.card("Bob", "Nephandus", Zone.READY);
        int life = s.c(n).counters;
        s.hand("Anna", "Loving Agony");
        s.turn("Anna", Phase.MINION).run("Anna: Adonai bleeds Bob", "Bob: Nephandus blocks",
                "Anna: strike with Loving Agony [val]");
        assertEquals(life, s.c(n).counters, log(s));
    }

    /** Morphean Blow [val] dodged: the card is not put on the opposing minion (RTR 20041202). */
    @Test
    void morpheanBlowDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adonai", 4);
        int t = s.ready("Bob", "Tamoszius", 4);
        int mb = s.card("Anna", "Morphean Blow", Zone.HAND);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Adonai bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: strike with Morphean Blow [val]", "Bob: strike with Dodge");
        assertNotEquals(t, s.c(mb).host, log(s));
    }

    /** Diabolic Lure [DAI]: the acting minion's controller burns 1 pool even when the counters stay below capacity (LSJ 20100205-2). */
    @Test
    void diabolicLureBurnsPoolBelowCapacity() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arishat", 4);
        int t = s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Diabolic Lure");
        s.pool("Bob", 20);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds Anna", "Anna: Arishat blocks",
                "Anna: play Diabolic Lure [DAI] with Arishat");
        assertEquals(19, s.g.player(1).pool, log(s));
        assertEquals(4, (int) s.c(t).kinds.getOrDefault("pact", 0), log(s));
    }

    /** Guide and Mentor may be used by a vampire that already has an archetype (PIB 20110914). */
    @Test
    void guideAndMentorWithAnArchetype() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", "Cavalier", a);
        s.card("Anna", "Guide and Mentor", Zone.IN_PLAY);
        s.card("Anna", "Bravo", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Guide and Mentor")), s.labels().toString());
        s.run("Anna: Ayelech others Guide and Mentor", "Anna: Bravo");
        assertEquals(5, s.c(a).counters, log(s));
    }

    /** Pocket Out of Time [TEM] starts no new combat when the opposing minion is not ready (ANK 20220429). */
    @Test
    void pocketOutOfTimeNeedsAReadyOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mikael Birkholm", 4);
        int t = s.ready("Bob", "Tamoszius", 0);
        s.hand("Anna", "Pocket Out of Time");
        s.turn("Anna", Phase.MINION).run("Anna: Mikael Birkholm bleeds Bob", "Bob: Tamoszius blocks");
        assertEquals(Zone.TORPOR, s.c(t).zone(), log(s));
        assertFalse(offered(s, "Anna", "Pocket Out of Time [TEM]"), log(s));
    }

    /** Asguresh cancels a strike card as it is played, and another strike is chosen (LSJ 20100206). */
    @Test
    void asgureshLetsAnotherStrikeBeChosen() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Asguresh", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Asguresh bleeds Bob", "Bob: Tamoszius blocks",
                "Bob: strike with Dodge", "Anna: use Asguresh \"cancel\"");
        assertTrue(log(s).contains("Dodge is cancelled"), log(s));
        assertTrue(log(s).contains("Tamoszius strikes: hand strike"), log(s));
    }

    /** Outside the Hourglass [TEM]: the damage is the vampire's, not environmental, so Nephandus reduces it (PIB 20120426). */
    @Test
    void outsideTheHourglassIsTheVampiresDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mikael Birkholm", 4);
        int n = s.card("Bob", "Nephandus", Zone.READY);
        s.c(n).counters = 4;
        int life = s.c(n).counters;
        s.hand("Anna", "Outside the Hourglass");
        s.turn("Anna", Phase.MINION).run("Anna: Mikael Birkholm bleeds Bob", "Bob: Nephandus blocks",
                "Anna: play Outside the Hourglass [TEM]");
        assertEquals(life - 1, s.c(n).counters, log(s));
    }

    /** Outside the Hourglass [TEM]: the damage is inflicted though the combat ends before range (ANK 20180104). */
    @Test
    void outsideTheHourglassWhenCombatEndsEarly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mikael Birkholm", 4);
        int t = s.ready("Bob", "Tamoszius", 4);
        s.on("Bob", "Living Manse", t);
        s.hand("Anna", "Outside the Hourglass");
        s.turn("Anna", Phase.MINION).run("Anna: Mikael Birkholm bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Outside the Hourglass [TEM]", "Bob: use Living Manse \"end combat\"");
        assertTrue(log(s).contains("Living Manse"), log(s));
        assertEquals(2, s.c(t).counters, log(s));
    }

    /** Chaundice may use both her preventions on one strike, 4 damage (LSJ 20100708). */
    @Test
    void chaundicePreventsFourOnOneStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", "Assault Rifle", a);
        int c = s.ready("Bob", "Chaundice", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Chaundice blocks", "Anna: Assault Rifle: 4R damage",
                "Bob: use Chaundice \"prevent\"", "Bob: use Chaundice \"prevent\"");
        assertEquals(8, s.c(c).counters, log(s));
    }

    /** Spirit Claws [pro] played in combat does not contest the Spirit Claws on the vampire (ANK 20180629). */
    @Test
    void spiritClawsDoNotContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Sylvie Helgon", 6);
        int on = s.on("Anna", "Spirit Claws", v);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Spirit Claws");
        s.turn("Anna", Phase.MINION).run("Anna: Sylvie Helgon bleeds Bob", "Bob: Tamoszius blocks", "Anna: play Spirit Claws [pro]");
        assertTrue(log(s).contains("Spirit Claws"), log(s));
        assertEquals(v, s.c(on).host, log(s));
        assertEquals(Zone.IN_PLAY, s.c(on).zone() == Zone.CONTESTED ? Zone.CONTESTED : Zone.IN_PLAY, log(s));
    }

    /** Iron Heart cancels only a card played with Presence: not Virtuosa played at [mel] (PIB 20130704). */
    @Test
    void ironHeartReadsTheModePlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angela Preston", 6);
        s.ready("Bob", "Annazir", 6);
        s.hand("Anna", "Virtuosa", "Virtuosa");
        s.hand("Bob", "Iron Heart");
        s.turn("Anna", Phase.MINION).run("Anna: Angela Preston bleeds Bob", "Anna: play Virtuosa [mel]");
        assertFalse(offered(s, "Bob", "Iron Heart"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Angela Preston", 6);
        t.ready("Bob", "Annazir", 6);
        t.hand("Anna", "Virtuosa");
        t.hand("Bob", "Iron Heart");
        t.turn("Anna", Phase.MINION).run("Anna: Angela Preston bleeds Bob", "Bob: Annazir blocks", "Anna: play Virtuosa [pre]");
        assertTrue(offered(t, "Bob", "Iron Heart"), log(t));
    }

    /** Jar of Skin Eaters' strike does not burn it when a combat-ends strike ends combat first (LSJ 20001127-2). */
    @Test
    void jarOfSkinEatersNotBurnedWhenCombatEnds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 4);
        int jar = s.on("Anna", "Jar of Skin Eaters", a);
        s.c(jar).counters = 1;
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Jar of Skin Eaters: 3R aggravated damage", "Bob: strike with Majesty [pre]");
        assertTrue(log(s).contains("Majesty"), log(s));
        assertEquals(a, s.c(jar).host, log(s));
    }

    /** Jar of Skin Eaters' action, blocked, does not force the minion to strike with the Jar (LSJ 19971215). */
    @Test
    void jarOfSkinEatersActionBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 4);
        int jar = s.on("Anna", "Jar of Skin Eaters", a);
        s.c(jar).counters = 1;
        s.ready("Bob", "Tamoszius", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech others Jar of Skin Eaters", "Anna: Bob", "Anna: Tamoszius", "Bob: Tamoszius blocks", "Anna: hand strike");
        assertTrue(log(s).contains("Ayelech strikes: hand strike"), log(s));
        assertEquals(a, s.c(jar).host, log(s));
    }

    /** Helen Fairchild can neither take an action to equip nor strike to steal equipment (LSJ 20050315, LSJ 20010210). */
    @Test
    void helenFairchildNeitherEquipsNorSteals() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Helen Fairchild", 4);
        int t = s.ready("Bob", "Tamoszius", 4);
        s.on("Bob", ".44 Magnum", t);
        s.hand("Anna", "Kevlar Vest", "Fast Hands");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("equips with Kevlar Vest")), s.labels().toString());
        s.run("Anna: Helen Fairchild bleeds Bob", "Bob: Tamoszius blocks");
        assertFalse(offered(s, "Anna", "Fast Hands"), log(s));
    }

    /** The Rising: the unnamed gains his 2 pool after a successful bleed, the Edge gained first (LSJ 20100210-2). */
    @Test
    void theRisingAndTheUnnamed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "unnamed, The", 6);
        s.card("Anna", "Rising, The", Zone.IN_PLAY);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: yes");
        assertEquals(12, s.g.player(0).pool, log(s));
    }

    /** Lead Fist [tha]: its +1 is of the strike's type, aggravated with Samantha's hand strike (TOM 19960225). */
    @Test
    void leadFistBonusIsAggravated() {
        LibraryRulingsTest.aggravatedBonus("Samantha", "Lead Fist", "Anna: strike with Lead Fist [tha]");
    }

    /** Loving Agony [ani]: its +1 is aggravated with Samantha's hand strike (TOM 19960225). */
    @Test
    void lovingAgonyBonusIsAggravated() {
        LibraryRulingsTest.aggravatedBonus("Samantha", "Loving Agony", "Anna: strike with Loving Agony [ani]");
    }

    /** Potio Martyrium needs only one of its clans: a Tremere antitribu plays it on its own clan's slave (ANK 20190203). */
    @Test
    void potioMartyriumByATremereAntitribu() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alejandro Aguirre", 4);
        s.ready("Anna", "Grotesque", 2); // a Tremere slave: not enslaved to the Tremere antitribu
        int g = s.ready("Anna", "Tupdog", 2);
        int p = s.card("Anna", "Potio Martyrium", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Alejandro Aguirre plays Potio Martyrium", "Anna: Tupdog");
        assertEquals(g, s.c(p).host, log(s));
    }

    /** Scarlet Lore [nec] names its card as the action is announced (LSJ 20010627): with none, no action. */
    @Test
    void scarletLoreNamesTheCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Accorri Giovanni", 5);
        s.hand("Anna", "Scarlet Lore");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Scarlet Lore")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Accorri Giovanni", 5);
        t.hand("Anna", "Scarlet Lore");
        int a = t.card("Anna", "Kine Resources Contested", Zone.ASH_HEAP);
        t.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni plays Scarlet Lore [nec]", "Anna: Kine Resources Contested");
        assertEquals(Zone.LIBRARY, t.c(a).zone(), log(t));
    }

    /** Scout Youngwood: a card of two types played as an action modifier costs him no more (PIB 20150924-2). */
    @Test
    void scoutYoungwoodTwoTypes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int scout = s.ready("Anna", "Scout Youngwood", 6);
        s.hand("Anna", "Ancient Influence", "Madrigal");
        s.turn("Anna", Phase.MINION).run("Anna: Scout Youngwood plays Ancient Influence", "Anna: play Madrigal [mel] with Scout Youngwood");
        assertTrue(log(s).contains("Madrigal"), log(s));
        assertEquals(6, s.c(scout).counters, log(s));
    }

    /** The Ailing Spirit [OBE]: ousted while holding the Malkavian, it is removed from the game (LSJ 20081105). */
    @Test
    void ailingSpiritControllerOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Blanche Hill", 6);
        int a = s.ready("Bob", "Adelaide Davis", 3);
        s.ready("Carol", "Tamoszius", 3);
        s.hand("Anna", "Ailing Spirit, The");
        s.turn("Anna", Phase.MINION).run("Anna: Blanche Hill plays Ailing Spirit, The [OBE]", "Anna: Adelaide Davis");
        assertEquals(s.seat("Anna"), s.c(a).zoneSeat, log(s));
        s.burnPool("Anna", 30);
        assertTrue(s.ousted("Anna"), log(s));
        assertEquals(Zone.REMOVED, s.c(a).zone(), log(s));
    }

    /** Asguresh cancels Dodge: its "do not replace until after combat" goes with it, and it is replaced at once (LSJ 20011023). */
    @Test
    void asgureshCancelDropsTheDelay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Asguresh", 4);
        s.ready("Bob", "Tamoszius", 4);
        int dodge = s.card("Bob", "Dodge", Zone.HAND);
        int ayelech = s.card("Bob", "Ayelech", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).until("Anna: Asguresh bleeds Bob").until("Bob: Tamoszius blocks")
                .until("Bob: strike with Dodge").until("Anna: use Asguresh \"cancel\"");
        s.g.next(); // Bob chooses another strike
        String l = log(s);
        assertTrue(l.contains("Dodge is cancelled"), l);
        assertFalse(s.g.delayed.stream().anyMatch(d -> d.card() == dodge), l);
        assertEquals(Zone.HAND, s.c(ayelech).zone(), l);
    }

    /** Asguresh cancels a limited additional strike: the limit is not used, so another may be played (LSJ 20100206). */
    @Test
    void asgureshCancelLeavesTheLimit() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Asguresh", 4);
        s.ready("Bob", "Artemis", 6);
        s.hand("Bob", "Acrobatics", "Acrobatics");
        s.turn("Anna", Phase.MINION).run("Anna: Asguresh bleeds Bob", "Bob: Artemis blocks",
                "Bob: play Acrobatics [cel] with Artemis", "Anna: use Asguresh \"cancel\"");
        assertTrue(log(s).contains("Acrobatics is cancelled"), log(s));
        assertTrue(offered(s, "Bob", "Acrobatics [cel]"), log(s) + asked(s));
    }

    /** Asguresh cancels only cards played from hand: not the weapon Disguised Weapon equips (RTR 20001020). */
    @Test
    void asgureshNotTheDisguisedWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Asguresh", 4);
        s.ready("Bob", "Artemis", 6);
        s.hand("Bob", "Disguised Weapon", ".44 Magnum");
        s.turn("Anna", Phase.MINION).run("Anna: Asguresh bleeds Bob", "Bob: Artemis blocks",
                "Bob: play Disguised Weapon [obf] with Artemis", "Bob: .44 Magnum");
        assertTrue(log(s).contains("Artemis is equipped with .44 Magnum"), log(s) + asked(s));
        assertEquals(1, asked(s).split("Asguresh \"cancel\"", -1).length - 1, asked(s));
    }

    /** Death Seeker cancels a card played at the end of the round (Disarm), as it is played (ANK 20180910-2). */
    @Test
    void deathSeekerCancelsDisarm() {
        Scenario s = Scenario.table("Anna", "Bob");
        int adonai = s.ready("Anna", "Adonai", 6);
        int agatha = s.ready("Bob", "Agatha", 4);
        s.on("Bob", ".44 Magnum", agatha);
        s.hand("Anna", "Death Seeker");
        s.hand("Bob", "Disarm");
        s.turn("Anna", Phase.MINION).run("Anna: Adonai bleeds Bob", "Bob: Agatha blocks", "Bob: .44 Magnum: 2R damage",
                "Bob: play Disarm [pot] with Agatha", "Bob: Adonai",
                "Anna: play Death Seeker with Adonai");
        assertTrue(log(s).contains("Disarm is cancelled"), log(s) + asked(s));
        assertNotEquals(Zone.TORPOR, s.c(adonai).zone(), log(s));
    }

    /** Byzar burned by Amaranth comes back in torpor, and another Amaranth may be played on him (ANK 20210424). */
    @Test
    void byzarAmaranthTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Branimira", 3);
        int byzar = s.ready("Bob", "Byzar", 0);
        s.hand("Anna", "Amaranth", "Amaranth");
        s.pool("Anna", 9);
        s.turn("Anna", Phase.MINION).run("Anna: Branimira bleeds Bob", "Bob: Byzar blocks", "Anna: play Amaranth",
                "Bob: use Byzar \"instead\"", "Anna: play Amaranth", "Bob: use Byzar \"instead\"");
        assertEquals(Zone.TORPOR, s.c(byzar).zone(), log(s) + asked(s));
        assertEquals(2, (int) s.c(byzar).kinds.getOrDefault("burn", 0), log(s));
    }

    /** Byzar burned by aggravated damage goes to torpor, and the damage left is lost (ANK 20210424). */
    @Test
    void byzarAggravatedDamageLost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", "Flamethrower", a);
        int byzar = s.ready("Bob", "Byzar", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Byzar blocks", "Anna: Flamethrower",
                "Bob: use Byzar \"instead\"");
        assertEquals(Zone.TORPOR, s.c(byzar).zone(), log(s) + asked(s));
        assertEquals(1, (int) s.c(byzar).kinds.getOrDefault("burn", 0), log(s));
    }

    /** Rötschreck played on Ayelech, Bliss [dom][pre] in Dana's hand, Dana's vampire outside the combat. */
    private static Scenario blissTable(boolean torpor) {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dana");
        s.ready("Anna", "Ayelech", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.on("Bob", "Flamethrower", tamoszius);
        s.hand("Carl", "Rötschreck");
        if (torpor) {
            s.torpor("Dana", "Anvil", 2);
        } else {
            s.ready("Dana", "Anvil", 2);
        }
        s.hand("Dana", "Bliss");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks",
                "Bob: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Ayelech",
                "Dana: play Bliss [dom][pre] with Anvil");
        return s;
    }

    /** Bliss [dom][pre] is played by a minion of a Methuselah not involved in the combat (ANK 20181101). */
    @Test
    void blissFromOutsideTheCombat() {
        Scenario s = blissTable(false);
        assertTrue(log(s).contains("Rötschreck is cancelled"), log(s) + asked(s));
    }

    /** Bliss [dom][pre] is played by a vampire in torpor during a combat (LSJ 20020416). */
    @Test
    void blissFromTorpor() {
        Scenario s = blissTable(true);
        assertTrue(log(s).contains("Rötschreck is cancelled"), log(s) + asked(s));
    }

    /** Charge of the Buffalo [spi]: its +1 is of the strike's type, aggravated after Claws of the Dead (TOM 19960225). */
    @Test
    void chargeOfTheBuffaloBonusIsAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nettie Hale", 6);
        int apache = s.ready("Bob", "Apache Jones", 5);
        int skin = s.on("Bob", "Ablative Skin", apache);
        s.c(skin).counters = 3;
        s.hand("Anna", "Charge of the Buffalo", "Claws of the Dead");
        s.turn("Anna", Phase.MINION).run("Anna: Nettie Hale plays Charge of the Buffalo [spi]", "Anna: Apache Jones",
                "Anna: play Claws of the Dead [pro] with Nettie Hale");
        assertTrue(log(s).contains("Claws of the Dead"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(apache).zone(), log(s));
        assertFalse(offered(s, "Bob", "Ablative Skin"), "nothing normal to prevent: " + asked(s) + log(s));
        assertEquals(3, s.c(skin).counters, log(s));
    }

    /** Potio Martyrium's damage does not depend on the range: at long range too (ANK 20181024). */
    @Test
    void potioMartyriumAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alejandro Aguirre", 4);
        int g = s.ready("Anna", "Grotesque", 1);
        s.on("Anna", "Potio Martyrium", g);
        int agatha = s.ready("Bob", "Agatha", 4);
        s.on("Bob", ".44 Magnum", agatha);
        s.turn("Bob", Phase.MINION).run("Bob: Agatha bleeds Anna", "Anna: Grotesque blocks", "Bob: .44 Magnum",
                "Bob: .44 Magnum: 2R damage");
        assertTrue(log(s).contains("range: long"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(agatha).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(g).zone(), log(s));
    }

    /** Potio Martyrium's damage is done in combat: the opposing minion may prevent it with combat cards (LSJ 20100205). */
    @Test
    void potioMartyriumDamagePrevented() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alejandro Aguirre", 4);
        int g = s.ready("Anna", "Grotesque", 0);
        s.on("Anna", "Potio Martyrium", g);
        int aaron = s.ready("Bob", "Aaron Bathurst", 4);
        s.hand("Bob", "Resilience");
        s.turn("Bob", Phase.MINION).run("Bob: Aaron Bathurst bleeds Anna", "Anna: Grotesque blocks",
                "Bob: take the damage", "Bob: play Resilience [for] with Aaron Bathurst");
        assertTrue(log(s).contains("Bob: play Resilience"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(aaron).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(g).zone(), log(s));
    }

    /** Karsh [MERGED] is Imperator, the same unique title Imperator gives: another Imperator contests it (ANK 20190407). */
    @Test
    void mergedKarshIsImperator() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200757, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 4;
        int adv = s.g.newCard(200758, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Karsh with Karsh");
        assertEquals(adv, s.c(base).merged, log(s));
        assertEquals("imperator", s.g.title(base), log(s));
        assertEquals(3, s.g.votes(base), log(s));
        int cat = s.ready("Bob", "Catherine du Bois", 4);
        s.on("Bob", "Imperator", cat);
        assertNull(s.g.title(base), "contested: " + log(s));
        assertNull(s.g.title(cat), log(s));
    }

    /** Infamous Insurgent does not require an Anarch: Mata Hari's "as any sect" can't put it on her (ANK 20220718). */
    @Test
    void infamousInsurgentNotOnMataHari() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mata Hari", 6);
        s.hand("Anna", "Infamous Insurgent");
        s.turn("Anna", Phase.MASTER);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Infamous Insurgent")), s.labels().toString());
    }

    /** Cavalier reads the cost as modified: an action card made free (The Ankara Citadel) costs no blood (PIB 20150725). */
    @Test
    void cavalierModifiedCost() {
        for (boolean ankara : new boolean[] {false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int cat = s.ready("Anna", "Catherine du Bois", 5);
            s.on("Anna", "Cavalier", cat);
            if (ankara) {
                s.on("Anna", "Ankara Citadel, Turkey, The", cat);
            }
            s.hand("Anna", "Govern the Unaligned");
            s.ready("Bob", "Ayelech", 3);
            s.uncontrolled("Anna", "Arika", 0);
            s.turn("Anna", Phase.MINION).run("Anna: Catherine du Bois plays Govern the Unaligned [dom]");
            boolean offered = s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Cavalier")));
            assertEquals(!ankara, offered, "ankara=" + ankara + "\n" + log(s) + asked(s));
        }
    }

    /** Carna bleeds, Lailah blocks and strikes with the card, Carna answers with Telepathic Tracking. */
    private static Scenario trackedAfter(String card, String mode) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Carna, The Princess Witch", 7);
        s.ready("Bob", "Lailah", 6);
        s.hand("Anna", "Telepathic Tracking");
        s.hand("Bob", card);
        s.turn("Anna", Phase.MINION).until("Anna: Carna, The Princess Witch bleeds Bob").until("Bob: Lailah blocks")
                .until("Bob: strike with " + card + " " + mode);
        return s;
    }

    /** Loving Agony [VAL] and the combat going on (Telepathic Tracking): no damage, but the unlock stays (RTR 20020501). */
    @Test
    void lovingAgonyWhenCombatContinues() {
        Scenario s = trackedAfter("Loving Agony", "[VAL]");
        s.run("Bob: unlock", "Anna: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        String l = log(s);
        assertTrue(l.contains("instead of the end of combat"), l + asked(s));
        assertFalse(s.c(s.g.player(s.seat("Bob")).zone(Zone.READY).getFirst()).locked(), l);
        assertFalse(l.contains("takes 1 unpreventable damage"), l);
    }

    /** Morphean Blow [val] and the combat going on (Telepathic Tracking): it is not put on the opposing minion (RTR 20020501). */
    @Test
    void morpheanBlowWhenCombatContinues() {
        Scenario s = trackedAfter("Morphean Blow", "[val]");
        s.run("Anna: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(log(s).contains("instead of the end of combat"), log(s) + asked(s));
        int carna = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        assertTrue(s.c(carna).attached().isEmpty(), log(s));
    }

    /** Morphean Blow [val]: once the combat has ended it goes on the opposing minion, which can't act. */
    @Test
    void morpheanBlowAfterCombat() {
        Scenario s = trackedAfter("Morphean Blow", "[val]");
        s.run();
        int carna = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        assertEquals(1, s.c(carna).attached().size(), log(s));
    }

    /** Summon History fetching a card with a cost of X: its X is 0, whatever was paid (PIB 20111101). */
    @Test
    void summonHistoryXIsZero() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gwyedd", 6);
        s.card("Anna", "Dodge", Zone.LIBRARY);
        int corpse = s.card("Anna", "Reanimated Corpse", Zone.LIBRARY);
        s.card("Anna", "Dodge", Zone.LIBRARY);
        s.hand("Anna", "Summon History");
        s.turn("Anna", Phase.MINION);
        s.run("Anna: Gwyedd plays Summon History [tem] (X = 3)", "Anna: from library",
                "Anna: Reanimated Corpse");
        assertEquals(0, (int) s.c(corpse).kinds.getOrDefault("pathos", 0), log(s) + asked(s));
        assertEquals(Zone.REMOVED, s.c(corpse).zone(), log(s));
    }

    /** Momentary Delay after a slave took the blocker's combat: still usable, the action continues (ANK 20200114). */
    @Test
    void momentaryDelayAfterASlave() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saxum, Master of Slaves", 4);
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Agatha", 4);
        s.hand("Anna", "Momentary Delay");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Agatha blocks", "Anna: slave",
                "Anna: play Momentary Delay with Ayelech");
        assertTrue(log(s).contains("Anna: play Momentary Delay"), log(s) + asked(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Hay Ride after a blocked action: played after the combat, and the action card goes to the other Blood Brother (RTR 19980623). */
    @Test
    void hayRideAfterABlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Truman", 6);
        int karl = s.ready("Anna", "Karl", 6);
        s.ready("Bob", "Agatha", 4);
        int govern = s.card("Anna", "Govern the Unaligned", Zone.HAND);
        s.hand("Anna", "Hay Ride");
        s.turn("Anna", Phase.MINION).run("Anna: Truman plays Govern the Unaligned [dom]", "Bob: Agatha blocks",
                "Anna: play Hay Ride [san] with Truman", "Anna: Karl");
        String l = log(s);
        int combat = l.indexOf("combat ends");
        int ride = l.indexOf("Anna: play Hay Ride");
        assertTrue(combat >= 0 && ride > combat, l + asked(s));
        assertEquals(karl, s.c(govern).host, l);
    }

    /** A card played from Hay Ride is not replaced, whatever its replacement says (LSJ 20081126). */
    @Test
    void hayRideCardNotReplaced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Truman", 6);
        s.ready("Anna", "Karl", 6);
        s.ready("Bob", "Agatha", 4);
        int shoes = s.card("Anna", "Horseshoes", Zone.HAND);
        s.hand("Anna", "Hay Ride");
        s.card("Anna", "Dodge", Zone.LIBRARY);
        s.card("Anna", "Dodge", Zone.LIBRARY);
        int top = s.card("Anna", "Dodge", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Karl plays Horseshoes [pot]", "Anna: Agatha", "Bob: Agatha blocks",
                "Anna: play Hay Ride [san] with Karl", "Anna: Truman", "Anna: Truman plays Horseshoes [pot]", "Anna: Agatha");
        String l = log(s);
        assertTrue(l.contains("Truman takes an action with Horseshoes"), l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(shoes).zone(), l);
        assertEquals(Zone.LIBRARY, s.c(top).zone(), "nothing drawn for it: " + l);
    }

    /** Byzar yielded in a contest is burned: his ability applies only while he is controlled (LSJ 20100423). */
    @Test
    void byzarYieldedIsBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bobs = s.ready("Bob", "Byzar", 4);
        int byzar = s.uncontrolled("Anna", "Byzar", 11);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Byzar to the ready region");
        assertEquals(Zone.CONTESTED, s.c(byzar).zone(), log(s));
        s.turn("Bob", Phase.UNLOCK).run("Bob: yield Byzar");
        assertEquals(Zone.ASH_HEAP, s.c(bobs).zone(), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Byzar \"instead\""), asked(s));
    }

    /**
     * Raw Recruit's second action puts a vampire into play: Blood Cult Awareness Network gives it -1 stealth, and a
     * sterile vampire (a Blood Brother) can't take it (LSJ 20011212).
     */
    @Test
    void rawRecruitPutsAVampireInPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Elysium: The Arboretum", Zone.IN_PLAY);
        s.ready("Anna", "Grotesque", 4);
        s.ready("Anna", "Aidan Lyle", 4);
        s.ready("Anna", "Karl", 4);
        s.torpor("Bob", "Ayelech", 2);
        s.card("Anna", "Raw Recruit", Zone.HAND);
        s.card("Bob", "Blood Cult Awareness Network", Zone.IN_PLAY);
        s.ready("Bob", "Jack \"Hannibal137\" Harmon", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Grotesque plays Raw Recruit", "Anna: Ayelech", "Bob: no block");
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Karl others Raw Recruit")), s.labels().toString());
        s.run("Anna: Aidan Lyle others Raw Recruit", "Bob: blocks");
        assertTrue(log(s).contains("Aidan Lyle is blocked by Jack"), log(s) + asked(s));
    }

    /** Blessed Resilience: only a vampire burned from play, not one burned from the uncontrolled region (ANK 20210813). */
    @Test
    void blessedResilienceOnlyFromPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ready = s.ready("Anna", "Anisa Marianna Lopez", 3);
        int unc = s.uncontrolled("Anna", "Babalawo Alafin", 2);
        s.g.burn(ready);
        s.g.burn(unc);
        s.hand("Anna", "Blessed Resilience");
        s.turn("Anna", Phase.MASTER).run("Anna: play Blessed Resilience");
        Question q = s.pending();
        String o = q == null ? "" : q.options().toString();
        assertTrue(o.contains("Anisa") || s.c(ready).zone() == Zone.READY, o + log(s));
        assertFalse(o.contains("Babalawo"), o);
    }

    /** After Cavalier's unlock, cards usable "after resolution" may still be played (Freak Drive), and only they (ANK 20190113). */
    @Test
    void cavalierThenFreakDrive() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cat = s.ready("Anna", "Catherine du Bois", 5);
        s.on("Anna", "Cavalier", cat);
        s.hand("Anna", "Govern the Unaligned", "Freak Drive");
        s.ready("Bob", "Ayelech", 3);
        s.uncontrolled("Anna", "Arika", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Catherine du Bois plays Govern the Unaligned [dom]", "Anna: use Cavalier");
        assertFalse(s.c(cat).locked(), log(s) + asked(s));
        // the after-resolution window after the unlock still offers Freak Drive
        long withFreak = s.asked.stream().filter(q -> q.kind().equals("action.after")
                && q.options().stream().anyMatch(o -> o.label().contains("Freak Drive"))).count();
        assertEquals(2, withFreak, asked(s));
    }
}
