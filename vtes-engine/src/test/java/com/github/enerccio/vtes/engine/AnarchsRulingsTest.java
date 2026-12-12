package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of the Anarchs cards and its promos, one scenario each where no other scenario covers them. */
class AnarchsRulingsTest {

    /** An option with this text was offered to the player at some point of the run. */
    static boolean offered(Scenario s, String player, String text) {
        int seat = s.seat(player);
        return s.asked.stream().anyMatch(q -> q.seat() == seat
                && q.options().stream().anyMatch(o -> o.label().contains(text)));
    }

    private static int line(Scenario s, String text) {
        for (int i = 0; i < s.g.log.size(); i++) {
            if (s.g.log.get(i).contains(text)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Banshee Ironwail: the acting minion burns 1 blood as the block succeeds, before anything else (ANK 20210627), and
     * the bearer is not made to strike with it (LSJ 19971215): the hand strike is still offered.
     */
    @Test
    void bansheeIronwailBurnsBloodAsTheBlockSucceeds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int leumeah = s.ready("Bob", "Leumeah", 4);
        s.on("Bob", "Banshee Ironwail", leumeah);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Leumeah blocks", "Bob: hand");
        int burned = line(s, "burns 1 blood");
        assertTrue(burned >= 0, log(s));
        int combat = line(s, "combat");
        assertTrue(combat < 0 || burned < combat, log(s));
        assertTrue(offered(s, "Bob", "Banshee Ironwail"), log(s));
        assertEquals(4 - 1 - 1, s.c(tamoszius).counters, "1 burned, 1 from the hand strike: " + log(s));
    }

    /** Bear-Baiting: the acting anarch's crypt card is younger, so it takes 1 unpreventable damage and combat goes on. */
    @Test
    void bearBaitingHurtsTheYoungerAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int laura = s.ready("Anna", "Laura Goldman", 3);
        s.ready("Bob", "Tamoszius", 4);
        s.crypt("Anna", "Laura Goldman");
        s.crypt("Bob", "Tamoszius");
        s.hand("Anna", "Bear-Baiting");
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Bear-Baiting");
        assertTrue(line(s, "1 damage") >= 0 || s.c(laura).counters < 3, log(s));
        assertTrue(s.g.lastCombat != null, "combat happened: " + log(s));
    }

    /**
     * Bear-Baiting: the anarch's crypt card is not younger, so the combat is cancelled; the action is still blocked
     * (LSJ 20090322): no bleed, and the card goes on the anarch.
     */
    @Test
    void bearBaitingCancelsTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int laura = s.ready("Anna", "Laura Goldman", 3);
        s.ready("Bob", "Tamoszius", 4);
        s.crypt("Anna", "Tamoszius");
        s.crypt("Bob", "Laura Goldman");
        int bb = s.card("Anna", "Bear-Baiting", Zone.HAND);
        s.pool("Bob", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Bear-Baiting");
        assertEquals(laura, s.c(bb).host(), log(s));
        assertEquals(10, s.pool("Bob"), "blocked, no bleed: " + log(s));
        assertTrue(s.c(laura).locked(), log(s));
    }

    /** Bear-Baiting is no obstacle to Change of Target after it in the same window (LSJ 20040312). */
    @Test
    void changeOfTargetAfterBearBaiting() {
        Scenario s = Scenario.table("Anna", "Bob");
        int laura = s.ready("Anna", "Laura Goldman", 3);
        s.ready("Bob", "Tamoszius", 4);
        s.crypt("Anna", "Laura Goldman");
        s.crypt("Bob", "Tamoszius");
        s.hand("Anna", "Bear-Baiting", "Change of Target");
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Bear-Baiting", "Anna: play Change of Target");
        assertTrue(line(s, "Change of Target") >= 0, log(s));
        assertTrue(s.g.lastCombat == null, "the action ended before combat: " + log(s));
        assertEquals(3 - 1 - 1, s.c(laura).counters, "Bear-Baiting's cost and damage: " + log(s));
    }

    /** Body Bag on a vampire that is not an anarch still counts as its haven (LSJ 20030607), though it gives nothing. */
    @Test
    void bodyBagIsAHavenOnANonAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", "Body Bag", v);
        int rv = s.card("Anna", "Highway Haven: RV", Zone.HAND);
        assertFalse(Rearrange.mayHold(s.g, rv, v));
        s.ready("Bob", "Ayelech", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Ayelech bleeds Anna");
        assertFalse(offered(s, "Anna", "Body Bag"), log(s));
    }

    /**
     * Car Bomb is played as the action is announced (PIB 20150820), before modifiers and reactions (ANK 20190425),
     * the acting Methuselah's "as announced" cards first (LSJ 20081105): the vehicle is burned, 2 damage, the action
     * fails.
     */
    @Test
    void carBombAsTheActionIsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bituin = s.ready("Anna", "Bituin", 5);
        int heli = s.on("Anna", "Helicopter", bituin);
        s.ready("Bob", "Laura Goldman", 3);
        s.hand("Bob", "Car Bomb");
        s.hand("Anna", "Seduction");
        s.pool("Bob", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Bituin bleeds Bob", "Bob: play Car Bomb", "Bob: Helicopter");
        assertEquals(Zone.ASH_HEAP, s.c(heli).zone(), log(s));
        assertEquals(5 - 2, s.c(bituin).counters, log(s));
        assertEquals(10, s.pool("Bob"), log(s));
        int anna = -1;
        int bob = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            Question q = s.asked.get(i);
            if (anna < 0 && q.options().stream().anyMatch(o -> o.label().contains("Seduction"))) {
                anna = i;
            }
            if (bob < 0 && q.options().stream().anyMatch(o -> o.label().contains("Car Bomb"))) {
                bob = i;
            }
        }
        assertTrue(anna >= 0 && anna < bob, "the acting Methuselah is asked first: " + log(s));
    }

    /** Diversion [tha] may steal from a vampire with no blood (RTR 20010711). */
    @Test
    void diversionAgainstAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bituin", 4);
        s.ready("Bob", "Tamoszius", 0);
        s.hand("Anna", "Diversion");
        s.turn("Anna", Phase.MINION).run("Anna: Bituin bleeds Bob", "Bob: Tamoszius blocks", "Anna: Diversion [tha]");
        assertTrue(line(s, "Diversion") >= 0, log(s));
    }

    /** The Drum of Xipe Totec gives nothing to a vampire that cannot use equipment (Drawing Out the Beast, RTR 20010711). */
    @Test
    void drumOfXipeTotecUnderDrawingOutTheBeast() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", "Drum of Xipe Totec", tamoszius);
        assertTrue(s.g.has(tamoszius, new DisciplineLevel(Discipline.CELERITY, true)));
        s.ready("Bob", "Casey Snyder", 5);
        s.hand("Bob", "Drawing Out the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Casey Snyder blocks",
                "Bob: play Drawing Out the Beast");
        assertFalse(offered(s, "Anna", "maneuver"), log(s));
    }

    /** Flesh of Marble [pro] never prevents aggravated damage, not even treated as normal by Skin of Night (LSJ 20040812-2). */
    @Test
    void fleshOfMarbleBasicLeavesAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.on("Anna", "Flamethrower", amavi);
        int casey = s.ready("Bob", "Casey Snyder", 5);
        s.hand("Bob", "Flesh of Marble", "Skin of Night");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Casey Snyder blocks",
                "Bob: play Flesh of Marble [pro]", "Anna: Flamethrower", "Bob: play Skin of Night [for]");
        assertEquals(5 - 2, s.c(casey).counters, "2 damage, none prevented: " + log(s));
    }

    /** Flesh of Marble [PRO]: aggravated damage too; the vampire keeps a normal point rather than an aggravated one. */
    @Test
    void fleshOfMarbleSuperiorTakesAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.on("Anna", "Flamethrower", amavi);
        int casey = s.ready("Bob", "Casey Snyder", 5);
        s.hand("Bob", "Flesh of Marble");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Casey Snyder blocks",
                "Bob: play Flesh of Marble [PRO]", "Anna: Flamethrower");
        assertNotEquals(Zone.ASH_HEAP, s.c(casey).zone(), log(s));
    }

    /**
     * Galaric's Legacy makes the vampire Anarch, a change of its actual sect; a Writ of Acceptance overrides it, and the
     * Legacy burns (LSJ 20100811).
     */
    @Test
    void galaricsLegacyBurnsUnderAWrit() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Tamoszius", 5);
        int legacy = s.card("Anna", "Galaric's Legacy", Zone.HAND);
        s.hand("Anna", "Writ of Acceptance");
        s.turn("Anna", Phase.MASTER).run("Anna: play Galaric's Legacy", "Anna: Tamoszius");
        assertEquals("Anarch", s.g.sect(v), log(s));
        assertEquals(v, s.c(legacy).host(), log(s));
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius equips with Writ of Acceptance");
        assertEquals("Camarilla", s.g.sect(v), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(legacy).zone(), log(s));
    }

    /**
     * Go Anarch: the vampire becomes Anarch and unlocks, with no blood paid (it is not the default action, ANK
     * 20181017); a Writ of Acceptance then overrides the sect and the card burns (LSJ 20100811).
     */
    @Test
    void goAnarchCostsNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Tamoszius", 5);
        int go = s.card("Anna", "Go Anarch", Zone.HAND);
        s.hand("Anna", "Writ of Acceptance");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Go Anarch");
        assertEquals("Anarch", s.g.sect(v), log(s));
        assertEquals(5, s.c(v).counters, log(s));
        assertFalse(s.c(v).locked(), log(s));
        s.run("Anna: Tamoszius equips with Writ of Acceptance");
        assertEquals("Camarilla", s.g.sect(v), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(go).zone(), log(s));
    }

    /**
     * Into the Fire changes the actual sect (LSJ 20100811): a prince made Sabbat keeps his title but not its votes
     * (LSJ 20060904); a Writ of Acceptance overrides the sect, and the votes come back.
     */
    @Test
    void intoTheFireTakesThePrincesVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        assertEquals(2, s.g.votes(ayelech));
        s.hand("Anna", "Into the Fire", "Writ of Acceptance");
        s.turn("Anna", Phase.MASTER).run("Anna: play Into the Fire", "Anna: Ayelech");
        assertEquals("Sabbat", s.g.sect(ayelech), log(s));
        assertEquals("prince", s.g.title(ayelech), log(s));
        assertEquals(0, s.g.votes(ayelech), log(s));
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech equips with Writ of Acceptance");
        assertEquals("Camarilla", s.g.sect(ayelech), log(s));
        assertEquals(2, s.g.votes(ayelech), log(s));
    }

    /** Out of the Frying Pan: a bishop made Camarilla loses the bishop's vote while he is not Sabbat (LSJ 20060904). */
    @Test
    void outOfTheFryingPanTakesTheBishopsVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrew = s.ready("Anna", "Andrew Emory", 5);
        assertEquals(1, s.g.votes(andrew));
        s.hand("Anna", "Out of the Frying Pan");
        s.turn("Anna", Phase.MASTER).run("Anna: play Out of the Frying Pan", "Anna: Andrew Emory");
        assertEquals("Camarilla", s.g.sect(andrew), log(s));
        assertEquals(0, s.g.votes(andrew), log(s));
        s.c(andrew).sect = "Sabbat"; // an effect setting the actual sect back
        assertEquals(1, s.g.votes(andrew), log(s));
    }

    /**
     * Derange overrides the sect (and clan) as it is put on; a later change of the underlying sect (Into the Fire)
     * leaves the override in place (LSJ 20100811, ANK 20190619).
     */
    @Test
    void derangeOverridesALaterSectChange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arthur Denholm", 5);
        int bob = s.ready("Bob", "Laura Goldman", 3);
        s.hand("Anna", "Derange");
        s.turn("Anna", Phase.MINION).run("Anna: Arthur Denholm plays Derange", "Anna: Bob", "Anna: Laura Goldman");
        assertEquals("Camarilla", s.g.sect(bob), log(s));
        s.hand("Bob", "Into the Fire");
        s.turn("Bob", Phase.MASTER).run("Bob: play Into the Fire", "Bob: Laura Goldman");
        assertEquals("Camarilla", s.g.sect(bob), "the most recent override stays: " + log(s));
    }

    /**
     * Gather brings the marked Gangrel in during any Methuselah's influence phase (ANK 20240118), only from the
     * uncontrolled region: not from torpor (LSJ 20030520-1).
     */
    @Test
    void gatherInAnotherMethuselahsInfluencePhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gather = s.card("Anna", "Gather", Zone.IN_PLAY);
        int hanna = s.uncontrolled("Anna", "Hanna Nokelainen", 2);
        s.c(gather).marked = hanna;
        s.c(gather).locked = false;
        s.turn("Bob", Phase.INFLUENCE).run("Anna: Gather");
        assertEquals(Zone.READY, s.c(hanna).zone(), log(s));
        assertEquals(2, s.c(hanna).counters, log(s));
    }

    @Test
    void gatherNotFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gather = s.card("Anna", "Gather", Zone.IN_PLAY);
        int hanna = s.torpor("Anna", "Hanna Nokelainen", 2);
        s.c(gather).marked = hanna;
        s.c(gather).locked = false;
        s.turn("Anna", Phase.INFLUENCE).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Gather")), s.labels().toString());
        assertEquals(Zone.TORPOR, s.c(hanna).zone());
    }

    /** Hospital Food: the hunt is successful even if no blood is gained (LSJ 20050720-2); the extra blood comes with it. */
    @Test
    void hospitalFoodOnAHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int laura = s.ready("Anna", "Laura Goldman", 0);
        int food = s.card("Anna", "Hospital Food", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman hunts", "Anna: Hospital Food");
        assertTrue(s.c(food).locked(), log(s));
        assertEquals(1 + 1, s.c(laura).counters, log(s));
    }

    /** Sword of Nuln: a vampire with only 1 blood pays it, still fails to mend, and goes to torpor empty (LSJ 20090901). */
    @Test
    void swordOfNulnAgainstOneBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 1);
        int bituin = s.ready("Bob", "Bituin", 3);
        s.on("Bob", "Sword of Nuln", bituin);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Bituin blocks",
                "Bob: Sword of Nuln: strength damage");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), log(s));
        assertEquals(0, s.c(tamoszius).counters, log(s));
    }

    /** Sword of Nuln with Taste of Vitae: the wielder gains what the opponent lost to the damage, doubled (PIB 20130415). */
    @Test
    void swordOfNulnWithTasteOfVitae() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int bituin = s.ready("Bob", "Bituin", 2);
        s.on("Bob", "Sword of Nuln", bituin);
        s.hand("Bob", "Taste of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Bituin blocks",
                "Bob: Sword of Nuln: strength damage", "Bob: play Taste of Vitae");
        assertEquals(4 - 2, s.c(tamoszius).counters, log(s));
        assertEquals(2 - 1 + 2, s.c(bituin).counters, "Taste of Vitae costs 1, gains the 2 lost: " + log(s));
    }

    /** Unlicensed Taxicab: +1 stealth on the action to equip it from another minion of yours too (LSJ 20060222). */
    @Test
    void taxicabStealthWhenTakenFromAnotherMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int laura = s.ready("Anna", "Laura Goldman", 3);
        int leumeah = s.ready("Anna", "Leumeah", 3);
        int cab = s.on("Anna", "Unlicensed Taxicab", leumeah);
        s.ready("Bob", "Bituin", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman takes Unlicensed Taxicab from Leumeah", "Bob: Bituin blocks");
        assertEquals(laura, s.c(cab).host(), "+2 stealth, Bituin fails: " + log(s));
    }

    /** Year of Fortune's hand size bonus goes with the card (PIB 20121028). */
    @Test
    void yearOfFortuneBonusGoesWithTheCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bob = s.seat("Bob");
        int base = s.g.handSize(bob);
        int year = s.card("Anna", "Year of Fortune", Zone.IN_PLAY);
        s.c(year).kinds.put("fortune@" + bob, 1);
        assertEquals(base + 1, s.g.handSize(bob));
        s.g.burn(year);
        assertEquals(base, s.g.handSize(bob));
    }

    /** Étienne Fauberge: an ally has no blood, so it cannot take a directed action against him (LSJ 20030815). */
    @Test
    void etienneFaubergeAgainstAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int wolf = s.card("Anna", "Cry Wolf", Zone.READY);
        s.c(wolf).counters = 3;
        s.ready("Bob", "Étienne Fauberge", 5);
        s.ready("Bob", "Bituin", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Cry Wolf action: forced");
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Bituin")), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Étienne")), s.labels().toString());
    }

    /** Michael Luther's ability is usable once each referendum (LSJ 20041207). */
    @Test
    void michaelLutherOnceEachReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int michael = s.ready("Bob", "Michael Luther", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Bob: Michael Luther", "Bob: Ayelech");
        assertTrue(s.c(michael).locked(), log(s));
        assertEquals(1, s.asked.stream().filter(q -> q.seat() == s.seat("Bob")
                && q.options().stream().anyMatch(o -> o.label().contains("change votes"))).count(), log(s));
    }

    /** Marcus Vitel: the merged vampire is Sabbat, the advanced card's sect, and an anarch token goes (ANK 20180524). */
    @Test
    void marcusVitelBecomesSabbatAsHeMerges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200915, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 5;
        s.c(base).sect = "Anarch";
        s.g.newCard(200916, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Marcus Vitel with Marcus Vitel");
        assertEquals("Sabbat", s.g.sect(base), log(s));
    }

    /** Petra Resonance is directed at every other Methuselah (G00165): any of them may block it, not only prey and predator. */
    @Test
    void petraResonanceBlockedCrossTable() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid", "Dee");
        s.ready("Anna", "Arthur Denholm", 5);
        s.ready("Cid", "Bituin", 3);
        s.crypt("Anna", "Tamoszius");
        s.crypt("Bob", "Tamoszius");
        s.crypt("Cid", "Tamoszius");
        s.crypt("Dee", "Tamoszius");
        s.hand("Anna", "Petra Resonance");
        s.turn("Anna", Phase.MINION).run("Anna: Arthur Denholm plays Petra Resonance");
        assertTrue(offered(s, "Cid", "Bituin blocks"), log(s));
    }

    /** Horrock's -1 blood on Protean cards: a card requiring Animalism or Protean played by him counts as Protean (PIB 20150924-2). */
    @Test
    void horrockPlaysBeastMeldCheaper() {
        Scenario s = Scenario.table("Anna", "Bob");
        int horrock = s.ready("Anna", "Horrock", 4);
        s.ready("Bob", "Bituin", 3);
        s.hand("Anna", "Beast Meld");
        s.turn("Anna", Phase.MINION).run("Anna: Horrock bleeds Bob", "Bob: Bituin blocks", "Anna: play Beast Meld [ani][pro]");
        assertEquals(4 - 1, s.c(horrock).counters, log(s));
    }

    /** Kahina the Sorceress: 1 damage to each minion with corruption counters, however many (LSJ 20030820). */
    @Test
    void kahinaDealsOneDamageEach() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kahina the Sorceress", 6);
        int bituin = s.ready("Bob", "Bituin", 4);
        s.c(bituin).kinds.put("corruption@" + s.seat("Anna"), 3);
        s.turn("Anna", Phase.MINION).run("Anna: Kahina the Sorceress calls a referendum", "Anna: Kahina the Sorceress: 1 vote for");
        assertEquals(4 - 1, s.c(bituin).counters, log(s));
    }

    /**
     * Ghouled: the ally is recruited as a mortal (Sunset Strip lowers its cost) and becomes a ghoul afterwards, with 1
     * more life than its starting life (LSJ 20030520-2).
     */
    @Test
    void ghouledAllyRecruitedAsAMortal() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Laura Goldman", 3);
        int strip = s.card("Anna", "Sunset Strip, Hollywood", Zone.IN_PLAY);
        int carlton = s.card("Anna", "Carlton Van Wyk", Zone.HAND);
        s.hand("Anna", "Ghouled");
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman recruits Carlton Van Wyk", "Anna: play Ghouled",
                "Anna: use Sunset Strip, Hollywood \"reduce cost\"");
        assertTrue(s.c(strip).locked(), log(s));
        assertEquals(10 - 1, s.pool("Anna"), log(s));
        assertEquals(Zone.READY, s.c(carlton).zone(), log(s));
        assertEquals(2 + 1, s.c(carlton).counters, "its starting life 2, +1: " + log(s));
        assertTrue(Statics.has(s.g, "not_mortal", carlton), "a ghoul now, not a mortal: " + log(s));
    }

    /**
     * Repo Man: the vehicle found must be paid for when a ready minion can take it (RTR 19941109), even if paying ousts
     * its Methuselah (RTR 20010711).
     */
    @Test
    void repoManPaysEvenToTheOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Laura Goldman", 3);
        int repo = s.card("Anna", "Repo Man", Zone.READY);
        s.c(repo).counters = 2;
        s.library("Anna", "Helicopter");
        s.pool("Anna", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Repo Man action: retrieve", "Anna: Laura Goldman");
        assertTrue(s.ousted("Anna"), log(s));
    }

    /** Mob Rule: blood is burned for votes one at a time during polling (LSJ 20030602); above capacity 7, 2 votes each. */
    @Test
    void mobRuleOneBloodAtATime() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.ready("Anna", "Leumeah", 4);
        int amadeo = s.ready("Bob", "Amadeo", 5);
        s.hand("Anna", "Kine Resources Contested", "Mob Rule");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: play Mob Rule",
                "Bob: Amadeo: burn 1 blood", "Bob: Amadeo: burn 1 blood");
        assertEquals(5 - 2, s.c(amadeo).counters, log(s) + DeckRulingsTest.asked(s));
    }

    /** Nosferatu Bestial has basic Animalism: a retainer it employs from hand is the basic mode only (LSJ 20080803). */
    @Test
    void nosferatuBestialEmploysAtBasic() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Beetleman", 4);
        int bestial = s.card("Anna", "Nosferatu Bestial", Zone.HAND);
        int raven = s.card("Anna", "Raven Spy", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Beetleman plays Nosferatu Bestial");
        assertEquals(Zone.READY, s.c(bestial).zone(), log(s));
        s.c(bestial).counters = 2;
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Nosferatu Bestial", "Anna: Raven Spy");
        assertEquals(bestial, s.c(raven).host(), log(s));
        assertEquals(0, s.c(raven).mode, "the basic mode: " + log(s));
        assertEquals(1, s.c(raven).counters, log(s));
    }

    /** Molotov Cocktail: against a strike that ends combat the throw is not resolved and the Cocktail stays off (ANK 20200203-1). */
    @Test
    void molotovAgainstMajesty() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Laura Goldman", 3);
        int molotov = s.card("Anna", "Molotov Cocktail", Zone.HAND);
        s.ready("Bob", "Leumeah", 5);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman bleeds Bob", "Bob: Leumeah blocks",
                "Anna: strike with Molotov Cocktail", "Bob: strike with Majesty [pre]");
        assertNotEquals(Zone.ON_CARD, s.c(molotov).zone(), log(s));
    }

    /** Improvised Tactics [pot] is a strike that requires Potence, so Increased Strength adds to it (LSJ 20030611). */
    @Test
    void improvisedTacticsWithIncreasedStrength() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 5);
        int tamoszius = s.ready("Bob", "Tamoszius", 6);
        s.hand("Anna", "Improvised Tactics", "Increased Strength", "Pursuit");
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds Anna", "Anna: Leumeah blocks",
                "Anna: play Improvised Tactics [pot]", "Anna: play Increased Strength [pot]", "Anna: play Pursuit [cel]",
                "Anna: 2R damage");
        assertEquals(6 - 3, s.c(tamoszius).counters, log(s));
    }

    /** Smallpox Griet's pox damage is environmental: 1 damage in the unlock phase, from no minion (RTR 19970630). */
    @Test
    void smallpoxGrietsPoxInTheUnlockPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Bob", "Smallpox Griet", 5);
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.c(tamoszius).kinds.put("pox", 1);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(3 - 1, s.c(tamoszius).counters, log(s));
    }

    /** Smallpox Griet: hand damage in two consecutive rounds gives the opponent a pox counter (PIB 20141210). */
    @Test
    void smallpoxGrietConsecutiveRounds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Bob", "Smallpox Griet", 8);
        int tamoszius = s.ready("Anna", "Tamoszius", 8);
        s.hand("Bob", "Nimble Feet");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Smallpox Griet blocks",
                "Bob: pass", "Bob: play Nimble Feet [cel]");
        assertEquals(1, s.c(tamoszius).kinds.getOrDefault("pox", 0), log(s));
    }

    /** Velya's press is offered only in the press step (PIB 20150121). */
    @Test
    void velyaPressesOnlyInThePressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.ready("Bob", "Velya, The Flayer", 8);
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Velya, The Flayer blocks");
        List<Question> uses = s.asked.stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Velya, The Flayer \"press\""))).toList();
        assertFalse(uses.isEmpty(), DeckRulingsTest.asked(s));
        assertTrue(uses.stream().allMatch(q -> q.kind().contains("press")), DeckRulingsTest.asked(s));
    }

    /** General Perfidio Díos may burn blood to unlock and attempt to block an action against your location (LSJ 20030605). */
    @Test
    void perfidioUnlocksToBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Smash and Grab");
        int perfidio = s.ready("Bob", "General Perfidio Díos", 4);
        s.c(perfidio).locked = true;
        s.card("Bob", "Hospital Food", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah plays Smash and Grab [pot]", "Anna: Hospital Food", "Bob: General Perfidio Díos");
        assertEquals(4 - 1, s.c(perfidio).counters, log(s));
        assertTrue(log(s).contains("General Perfidio Díos attempts to block"), log(s));
    }

    /** Cry Wolf: once he has taken his mandatory action, if he unlocks he may take any action (LSJ 20090226). */
    @Test
    void cryWolfFreeAfterHisForcedAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int wolf = s.card("Anna", "Cry Wolf", Zone.READY);
        s.c(wolf).counters = 3;
        s.ready("Anna", "Laura Goldman", 3);
        s.ready("Bob", "Bituin", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Cry Wolf action: forced", "Anna: Bituin");
        s.c(wolf).locked = false; // unlocked by some effect, the same minion phase
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.startsWith("Cry Wolf bleeds")), s.labels() + log(s));
    }

    /** Lazarus, merged: his press for blood is offered only in the press step (PIB 20150121). */
    @Test
    void lazarusPressesOnlyInThePressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        int lazarus = s.g.newCard(200821, s.seat("Bob"), Zone.READY);
        s.c(lazarus).counters = 6;
        int base = s.g.newCard(200820, s.seat("Bob"), Zone.UNCONTROLLED);
        s.g.merge(lazarus, base);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Lazarus blocks");
        List<Question> uses = s.asked.stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Lazarus \"press\""))).toList();
        assertFalse(uses.isEmpty(), DeckRulingsTest.asked(s));
        assertTrue(uses.stream().allMatch(q -> q.kind().contains("press")), DeckRulingsTest.asked(s));
    }

    /** Torn Signpost sets the base strength, lower too: Rock Cat's 3 becomes 2 (PIB 20130303). */
    @Test
    void tornSignpostLowersRockCat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rock Cat", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Torn Signpost");
        s.turn("Anna", Phase.MINION).run("Anna: Rock Cat action: enter combat", "Anna: Kathy Glens", "Bob: no block",
                "Anna: play Torn Signpost [pot]");
        assertTrue(log(s).contains("Torn Signpost"), log(s) + DeckRulingsTest.asked(s));
        assertEquals(3, s.c(kathy).counters, log(s));
    }

    /** Uncontrollable Rage: all the hand strike's damage is aggravated, the +1 with the rest (LSJ 20011204, TOM 19960225). */
    @Test
    void uncontrollableRageAllAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mark Decker", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Uncontrollable Rage");
        s.turn("Anna", Phase.MINION).run("Anna: Mark Decker bleeds Bob", "Anna: play Uncontrollable Rage [PRO]",
                "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("Uncontrollable Rage"), log(s) + DeckRulingsTest.asked(s));
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), "3 aggravated damage can't be mended: " + log(s));
    }
}
