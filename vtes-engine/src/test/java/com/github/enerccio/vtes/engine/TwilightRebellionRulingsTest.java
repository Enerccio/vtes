package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Twilight Rebellion's cards, and the earlier rulings that waited for them. */
class TwilightRebellionRulingsTest {

    private static boolean offered(Scenario s, String text) {
        return s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains(text)))
                || s.labels().stream().anyMatch(l -> l.contains(text));
    }

    /** Walks-With-Might: only the master cards of his controller cost more (LSJ 20081124-1). */
    @Test
    void walksWithMightOnlyHisController() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anita Wainwright", 3);
        s.card("Anna", "Walks-With-Might", Zone.READY);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Bob", "Smiling Jack, The Anarch");
        int pool = s.pool("Bob");
        s.turn("Bob", Phase.MASTER).run("Bob: play Smiling Jack, The Anarch");
        assertEquals(pool, s.pool("Bob"), log(s));
    }

    /** Power of One [pre]: only during a bleed action (ANK 20171023). */
    @Test
    void powerOfOnePreOnlyOnABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 2);
        s.hand("Anna", "Power of One");
        s.turn("Anna", Phase.MINION).until("Anna: Brandon Grime hunts");
        s.run();
        assertFalse(offered(s, "play Power of One"), log(s));
    }

    /** Power of One [pot]: a limited bleed modifier can be played before or after it (LSJ 20100218). */
    @Test
    void powerOfOnePotWithALimitedModifier() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adrino Manauara", 8);
        s.hand("Anna", "Bonding", "Power of One");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).until("Anna: Adrino Manauara bleeds Bob");
        s.run("Anna: play Bonding [dom] with Adrino Manauara", "Anna: play Power of One [pot] with Adrino Manauara");
        assertEquals(pool - 3, s.pool("Bob"), log(s));
    }

    /** T.J.: he must be unlocked, with 2 blood, to cancel the referendum (ANK 20200508-2). */
    @Test
    void tjNeedsTwoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.ready("Bob", "T.J.", 1);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertFalse(offered(s, "use T.J."), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Arika", 11);
        t.ready("Bob", "T.J.", 2);
        t.hand("Anna", "Kine Resources Contested");
        t.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: use T.J.");
        assertTrue(t.g.log().stream().anyMatch(l -> l.contains("cancelled")), log(t));
    }

    /** Toby: his ability can be used while he is locked or in torpor (ANK 20220705). */
    @Test
    void tobyFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Toby", 2);
        s.ready("Anna", "Anita Wainwright", 3);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Anita Wainwright bleeds Bob", "Anna: use Toby");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** No Confidence: a vampire with two has no votes, is not titled and yields its title if it would contest (LSJ 20080602). */
    @Test
    void noConfidenceNotTitled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Bob", "Arika", 11);
        s.on("Anna", "No Confidence", arika);
        s.on("Anna", "No Confidence", arika);
        assertEquals(0, s.g.votes(arika));
        assertEquals(Boolean.FALSE, Eval.cardProperty(s.g, arika, "titled"), log(s));

        // a rival prince of the same city comes in: the vampire yields at once, without a contest
        int anson = s.ready("Bob", "Anson", 8);
        s.on("Anna", "No Confidence", anson);
        s.on("Anna", "No Confidence", anson);
        int casino = s.ready("Anna", "Casino Reeds", 9);
        s.turn("Anna", Phase.MASTER).run();
        assertEquals(null, s.g.title(anson), log(s));
        assertTrue(s.g.log().contains("Anson yields the title"), log(s));
        // Casino Reeds, left alone, acquires it in his controller's next unlock phase (p. 18)
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals("prince", s.g.title(casino), log(s));
    }

    /** Revolutionary Council: the Anarchs are chosen with the terms and count even if locked during the vote (LSJ 20081203). */
    @Test
    void revolutionaryCouncilCountsTheLockedAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Casey Snyder", 6);
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        s.hand("Anna", "Revolutionary Council");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Casey Snyder plays Revolutionary Council", "Anna: Anita Wainwright",
                "Anna: 1 point to Bob");
        s.until("Anna: 1 point to Bob");
        s.g.lock(anita);
        s.run("Anna: Casey Snyder: 2 votes for");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Treaty of Laibach: it can lower a level, a Follower of Set's Thaumaturgy to its Serpentis (LSJ 20080205). */
    @Test
    void treatyLowersALevel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int sahira = s.ready("Anna", "Sahira Siraj", 4);
        s.on("Anna", "Thaumaturgy", sahira);
        DisciplineLevel tha = new DisciplineLevel(Discipline.THAUMATURGY, true);
        assertTrue(s.g.has(sahira, tha));
        s.card("Anna", "Treaty of Laibach", Zone.IN_PLAY);
        assertFalse(s.g.has(sahira, tha));
        assertTrue(s.g.has(sahira, new DisciplineLevel(Discipline.THAUMATURGY, false)));
    }

    /** Elixir of Distillation: it is not burned if combat ends before it resolves (LSJ 20001127-2). */
    @Test
    void elixirStaysIfCombatEndsFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        int elixir = s.on("Anna", "Elixir of Distillation", anita);
        s.ready("Bob", "Reverend Adams", 4);
        s.hand("Bob", "Majesty");
        s.turn("Bob", Phase.MINION).run("Bob: Reverend Adams bleeds Anna", "Anna: Anita Wainwright blocks",
                "Bob: strike with Majesty [pre]", "Anna: Elixir of Distillation: burn 1 blood and capacity");
        assertEquals(Zone.ON_CARD, s.c(elixir).zone(), log(s));
    }

    /** Grey Thorne plays cards as an Anarch vampire, but is not Anarch himself (ANK 20230417). */
    @Test
    void greyThorneIsNotAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int grey = s.card("Anna", "Grey Thorne", Zone.READY);
        s.c(grey).counters = 2;
        assertNotEquals("Anarch", s.g.sect(grey), log(s));
    }

    private static int iid(Scenario s, String name) {
        for (int i = 0; i < s.g.cards.size(); i++) {
            if (s.g.name(i).equals(name)) {
                return i;
            }
        }
        throw new AssertionError(name);
    }

    private static Scenario piper(String anarch, int blood, String card) {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", anarch, blood);
        s.c(a).sect = "Anarch";
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Piper", card);
        s.turn("Anna", Phase.MASTER).run("Anna: play Piper", "Anna: " + anarch, "Anna: " + card);
        return s;
    }

    /** Kuyén: animals recruited or employed with Piper cost her 1 less too (ANK 20210913). */
    @Test
    void kuyenWithPiper() {
        Scenario s = piper("Kuyén", 3, "Raven Spy");
        assertEquals(3, s.c(iid(s, "Kuyén")).counters, log(s));
        assertEquals(Zone.ON_CARD, s.c(iid(s, "Raven Spy")).zone(), log(s));
    }

    /** Piper: the retainer's mode is the employing vampire's, by its Disciplines (LSJ 20080803): [ANI] Raven Spy. */
    @Test
    void piperRetainerByTheVampiresDisciplines() {
        Scenario s = piper("Kuyén", 3, "Raven Spy");
        assertEquals(2, s.c(iid(s, "Raven Spy")).counters, log(s));
    }

    /** Sébastien Goulet: allies brought in with Piper cost him 1 less (ANK 20210913). */
    @Test
    void sebastienWithPiper() {
        int pool = 30;
        Scenario s = piper("Sébastien Goulet", 4, "Mylan Horseed");
        assertEquals(pool, s.pool("Anna"), log(s));
    }

    /** The Little Tailor of Prague: allies requiring a Tzimisce brought in with Piper cost him 1 less (ANK 20210913). */
    @Test
    void littleTailorWithPiper() {
        Scenario s = piper("Little Tailor of Prague", 4, "Guardian Ghoul");
        assertEquals(30, s.pool("Anna"), log(s));
    }

    /** Charisma: its reduction is for recruit ally actions, not an ally brought in by Piper (G00131, LSJ 20090115-1). */
    @Test
    void charismaNotWithPiper() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Anita Wainwright", 3);
        s.on("Anna", "Charisma", a);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Piper", "Mylan Horseed");
        s.turn("Anna", Phase.MASTER).run("Anna: play Piper", "Anna: Anita Wainwright", "Anna: Mylan Horseed");
        assertEquals(29, s.pool("Anna"), log(s));
    }

    /** Piper: the ally it recruits cannot act this turn (RBK recruit-ally). */
    @Test
    void piperAllyCannotAct() {
        Scenario s = piper("Anita Wainwright", 3, "Mylan Horseed");
        s.turn("Anna", Phase.MINION);
        s.run();
        assertFalse(offered(s, "Mylan Horseed bleeds"), log(s));
    }

    /** Direct Intervention: an ally brought in by Piper is not played from hand, so it can't be cancelled (RTR 20001020). */
    @Test
    void directInterventionNotOnPipersAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anita Wainwright", 3);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Piper", "Mylan Horseed");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MASTER).run("Anna: play Piper", "Anna: Anita Wainwright", "Anna: Mylan Horseed");
        assertEquals(Zone.READY, s.c(iid(s, "Mylan Horseed")).zone(), log(s));
        assertFalse(offered(s, "Direct Intervention"), log(s));
    }

    /** Powerbase: Los Angeles: Open War, which requires a baron, is a card requiring an Anarch (LSJ 20050128). */
    @Test
    void losAngelesCountsOpenWar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int casey = s.ready("Anna", "Casey Snyder", 6);
        s.g.lock(casey);
        s.card("Anna", "Powerbase: Los Angeles", Zone.IN_PLAY);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Open War");
        s.turn("Anna", Phase.DISCARD).run("Anna: use Powerbase: Los Angeles", "Anna: from hand: discard",
                "Anna: Open War", "Anna: yes",
                "Anna: Casey Snyder");
        assertFalse(s.c(casey).locked, log(s));
    }

    /** CrimethInc.: Open War's action, requiring a baron, is an action requiring an Anarch (LSJ 20080603). */
    @Test
    void crimethIncAfterOpenWar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int casey = s.ready("Anna", "Casey Snyder", 6);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Open War", "CrimethInc.");
        s.turn("Anna", Phase.MINION).run("Anna: Casey Snyder plays Open War", "Bob: no block",
                "Anna: play CrimethInc. [pro] with Casey Snyder");
        assertFalse(s.c(casey).locked, log(s));
    }

    /** Trophy: Hunting Ground is a non-derivative hunting ground for Poacher's Hunting Ground (ANK 20170430). */
    @Test
    void poachersCountsTrophyHuntingGround() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 1);
        s.card("Anna", "Poacher's Hunting Ground", Zone.IN_PLAY);
        int brandon = s.ready("Bob", "Brandon Grime", 3);
        s.on("Bob", "Trophy: Hunting Ground", brandon);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Poacher's Hunting Ground", "Anna: Anita Wainwright");
        assertEquals(2, s.c(anita).counters, log(s));
    }

    /** Blade Clot: several clot counters may be on one vampire, and an older rescuer burns them all (PIB 20150122). */
    @Test
    void bladeClotOlderRescuerBurnsAll() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Blade Clot", Zone.IN_PLAY);
        s.ready("Anna", "Anita Wainwright", 3);
        int belle = s.torpor("Bob", "Belle Equitone", 0);
        s.c(belle).kinds.put("clot", 2);
        s.ready("Bob", "Casey Snyder", 6);
        s.turn("Bob", Phase.MINION).run("Bob: Casey Snyder rescues Belle Equitone", "Anna: no block");
        assertEquals(0, s.c(belle).kinds.getOrDefault("clot", 0), log(s));
    }

    /** Blade Clot: a vampire in torpor stays there or burns, its controller's choice; an ally burns (LSJ 20080612-3). */
    @Test
    void bladeClotControllerChooses() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Blade Clot", Zone.IN_PLAY);
        s.ready("Anna", "Anita Wainwright", 3);
        int belle = s.torpor("Bob", "Belle Equitone", 0);
        s.c(belle).kinds.put("clot", 1);
        int mylan = s.card("Bob", "Mylan Horseed", Zone.READY);
        s.c(mylan).counters = 1;
        s.c(mylan).kinds.put("clot", 1);
        s.turn("Bob", Phase.UNLOCK).run("Bob: no");
        assertEquals(Zone.TORPOR, s.c(belle).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(mylan).zone(), log(s));
    }

    /** Blood Turnip: the blood moved to an ally is life (LSJ 20080704). */
    @Test
    void bloodTurnipGivesAnAllyLife() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        int turnip = s.on("Anna", "Blood Turnip", anita);
        int mylan = s.card("Bob", "Mylan Horseed", Zone.READY);
        s.c(mylan).counters = 1;
        s.turn("Bob", Phase.MINION).run("Bob: Mylan Horseed bleeds Anna", "Anna: Anita Wainwright blocks");
        assertEquals(2, s.c(anita).counters, log(s));
        assertEquals(mylan, s.c(turnip).host(), log(s));
        // its 1 life, the blood moved as 1 more, less the hand strike's damage
        assertEquals(1 + 1 - 1, s.c(mylan).counters, log(s));
    }

    /** Blood Turnip: an Anarch opponent gets the blood and chooses where the Turnip goes (LSJ 20080704). */
    @Test
    void bloodTurnipAnarchChooses() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        int turnip = s.on("Anna", "Blood Turnip", anita);
        int brandon = s.ready("Bob", "Brandon Grime", 3);
        int casey = s.ready("Bob", "Casey Snyder", 6);
        s.turn("Bob", Phase.MINION).run("Bob: Brandon Grime bleeds Anna", "Anna: Anita Wainwright blocks", "Bob: Casey Snyder");
        assertEquals(3 + 1 - 1, s.c(brandon).counters, log(s)); // its blood, the one moved, less the hand strike's damage
        assertEquals(casey, s.c(turnip).host(), log(s));
    }

    /** Crypt's Sons: used to cancel the combat, the blocker is still locked (LSJ 20080611). */
    @Test
    void cryptsSonsLocksTheBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        int sons = s.on("Anna", "Crypt's Sons", anita);
        s.c(sons).counters = 3;
        int casey = s.ready("Bob", "Casey Snyder", 6);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Anita Wainwright bleeds Bob", "Bob: Casey Snyder blocks", "Anna: use Crypt's Sons");
        assertTrue(s.c(casey).locked, log(s));
        assertEquals(pool - 1, s.pool("Bob"), log(s));
    }

    /** Chameleon: it may take one of your own vampires, to make it Anarch (LSJ 20080803-2). */
    @Test
    void chameleonOnYourOwnVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Casey Snyder", 6);
        int belle = s.card("Anna", "Belle Equitone", Zone.UNCONTROLLED);
        s.c(belle).counters = 2;
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Chameleon");
        s.g.turnNumber = 3;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Belle Equitone to the ready region");
        s.turn("Anna", Phase.MINION).run("Anna: Casey Snyder plays Chameleon (X = 2)", "Anna: Belle Equitone", "Bob: no block");
        assertEquals("Anarch", s.g.sect(belle), log(s));
    }

    /** Chameleon: a vampire merged last turn did not enter play (PIB 20150728). */
    @Test
    void chameleonNotOnAMergedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Casey Snyder", 6);
        s.hand("Anna", "Chameleon");
        int base = s.g.newCard(201180, s.seat("Bob"), Zone.READY);
        s.c(base).counters = 3;
        s.g.newCard(201181, s.seat("Bob"), Zone.UNCONTROLLED);
        s.pool("Bob", 10);
        s.g.turnNumber = 3;
        s.turn("Bob", Phase.INFLUENCE);
        s.g.player(s.seat("Bob")).transfers = 4;
        int belle = s.card("Bob", "Belle Equitone", Zone.UNCONTROLLED);
        s.c(belle).counters = 2;
        s.run("Bob: move Belle Equitone to the ready region", "Bob: merge Reverend Adams with Reverend Adams");
        assertEquals(4, s.g.capacity(base), log(s));
        s.turn("Anna", Phase.MINION);
        s.run();
        assertTrue(offered(s, "Chameleon (X = 2)"), log(s)); // Belle, influenced in
        assertFalse(offered(s, "Chameleon (X = 4)"), log(s)); // not the merged Adams
    }

    /** Reverend Adams [MERGED] is Camarilla: the Independent base card in play changes sect as it merges (ANK 20180524). */
    @Test
    void reverendAdamsMergedIsCamarilla() {
        Scenario s = Scenario.table("Anna", "Bob");
        int base = s.g.newCard(201180, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 3;
        s.g.newCard(201181, s.seat("Anna"), Zone.UNCONTROLLED);
        s.pool("Anna", 10);
        assertEquals("Independent", s.g.sect(base));
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Reverend Adams with Reverend Adams");
        assertEquals("Camarilla", s.g.sect(base), log(s));
    }

    /** Haven Hunting: not with another combat already queued (RTR 20020501). */
    @Test
    void havenHuntingNotWithAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tam = s.ready("Anna", "Tamoszius", 6);
        s.c(tam).sect = "Anarch";
        int haven = s.card("Anna", "Haven Hunting", Zone.IN_PLAY);
        s.ready("Bob", "Felicia Mostrom", 6);
        s.hand("Anna", "Lucky Blow");
        s.library("Anna", "Lucky Blow");
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: strike with Lucky Blow", "Anna: option:0", "Bob: pass", "Bob: play Psyche! [CEL]");
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
        // asked only as the queued combat ends, not as the first one does
        assertEquals(1, s.asked.stream().filter(q -> q.prompt().startsWith("Haven Hunting")).count(), log(s));
        assertEquals(Zone.IN_PLAY, s.c(haven).zone(), log(s));
    }

    /** No Confidence is not a card requiring an Anarch (LSJ 20080812): Powerbase: Los Angeles unlocks nobody for it. */
    @Test
    void noConfidenceDoesNotRequireAnAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int casey = s.ready("Anna", "Casey Snyder", 6);
        s.g.lock(casey);
        s.card("Anna", "Powerbase: Los Angeles", Zone.IN_PLAY);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "No Confidence");
        s.turn("Anna", Phase.DISCARD).run("Anna: use Powerbase: Los Angeles", "Anna: from hand: discard", "Anna: No Confidence");
        assertTrue(s.c(casey).locked, log(s));
        assertFalse(offered(s, "Casey Snyder"), log(s));
    }

    /** Detect Authority [ani]: not against an action aimed at equipment, which doesn't target the minion (LSJ 20090324). */
    @Test
    void detectAuthorityNotAgainstEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kuyen = s.ready("Anna", "Kuyén", 4);
        s.on("Anna", ".44 Magnum", kuyen);
        s.ready("Bob", "Topaz", 7);
        s.hand("Anna", "Detect Authority");
        s.hand("Bob", "Conceal");
        s.turn("Bob", Phase.MINION).run("Bob: Topaz plays Conceal [obf]", "Bob: .44 Magnum");
        assertFalse(offered(s, "Detect Authority [ani]"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kuyén", 4);
        t.card("Anna", "Powerbase: Los Angeles", Zone.IN_PLAY);
        t.ready("Bob", "Topaz", 7);
        t.hand("Anna", "Detect Authority");
        t.hand("Bob", "Conceal");
        t.turn("Bob", Phase.MINION).run("Bob: Topaz plays Conceal [OBF]", "Bob: Powerbase: Los Angeles");
        assertTrue(offered(t, "Detect Authority [ani]"), log(t)); // a location is a target it answers
    }

    private static Scenario keystone() {
        Scenario s = Scenario.table("Anna", "Bob");
        int celine = s.ready("Anna", "Celine Chevalier", 4);
        s.c(celine).sect = "Anarch";
        s.hand("Anna", "Keystone Kine");
        int mylan = s.card("Bob", "Mylan Horseed", Zone.READY);
        s.c(mylan).counters = 1;
        int liz = s.card("Bob", "Liz \"Ticket312\" Thornton", Zone.READY);
        s.c(liz).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Celine Chevalier plays Keystone Kine [obf]", "Bob: no block", "Anna: yes",
                "Anna: Mylan Horseed");
        return s;
    }

    /** Keystone Kine [obf]: the ally is chosen as the action resolves, once the bleed is known (LSJ 20080608). */
    @Test
    void keystoneKineChoosesAtResolution() {
        Scenario s = keystone();
        // the choice comes after the bleed has resolved for 1, so a bleed of 1 limits it
        assertTrue(s.g.log().contains("Bob burns 1 pool (bled by Celine Chevalier), 29 left"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(iid(s, "Mylan Horseed")).zone(), log(s));
    }

    /** Keystone Kine [obf]: an imbued's cost is its starting life, so Liz Thornton (2) is out of reach of a bleed of 1 (ANK 20220528). */
    @Test
    void keystoneKineImbuedCostIsItsLife() {
        Scenario s = keystone();
        assertTrue(s.asked.stream().anyMatch(q -> q.prompt().startsWith("Keystone Kine: choose")), log(s));
        assertFalse(s.asked.stream().filter(q -> q.prompt().startsWith("Keystone Kine: choose"))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Thornton"))), log(s));
    }

    /** Nergal: a card of two types costs more only as a reaction, not as his own action modifier (PIB 20150924-2). */
    @Test
    void nergalTwoTypeCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nergal = s.ready("Anna", "Nergal", 1);
        s.ready("Bob", "Anita Wainwright", 0);
        s.hand("Anna", "Kine Resources Contested", "Mob Rule");
        s.hand("Bob", "Mob Rule");
        s.turn("Anna", Phase.MINION).until("Anna: Nergal plays Kine Resources Contested");
        for (int i = 0; i < 3; i++) {
            s.until("Anna: 1 point to Bob");
        }
        s.until("Anna: 1 point to Anna");
        s.until("Anna: play Mob Rule with Nergal").run();
        assertEquals(1, s.c(nergal).counters, log(s)); // no extra blood as his own action modifier
        assertFalse(offered(s, "play Mob Rule with Anita Wainwright"), log(s)); // a reaction: +1 blood she hasn't
    }

    /** Zhenga: her ability is for a recruit or employ action, so not with Piper (LSJ 20090115-1). */
    @Test
    void zhengaNotWithPiper() {
        Scenario s = piper("Zhenga", 4, "Mylan Horseed");
        assertEquals(Zone.READY, s.c(iid(s, "Mylan Horseed")).zone(), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.prompt().contains("Zhenga") && q.options().stream()
                .anyMatch(o -> o.label().contains("burn X blood"))), log(s));
    }

    /** Mata Hari can't meet an ally's clan requirement as if of any clan when Piper brings it in (LSJ 20050119). */
    @Test
    void mataHariNotThroughPiper() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mata = s.ready("Anna", "Mata Hari", 7);
        s.c(mata).sect = "Anarch";
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Piper", "Guardian Ghoul");
        s.turn("Anna", Phase.MASTER);
        s.run();
        assertFalse(offered(s, "play Piper"), log(s));
        s.hand("Anna", "Mylan Horseed"); // a card with no clan requirement: offered
        s.turn("Anna", Phase.MASTER);
        s.run();
        assertTrue(offered(s, "play Piper"), log(s));
    }

    /** Haven Hunting's new combat drops Form of Mist's continuation as if unblocked (LSJ 19980109). */
    @Test
    void havenHuntingDropsFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mirembe = s.ready("Anna", "Mirembe Kabbada", 5);
        s.c(mirembe).sect = "Anarch";
        s.card("Anna", "Haven Hunting", Zone.IN_PLAY);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Trevon Parker", 4);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Mirembe Kabbada bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: strike with Form of Mist [PRO]", "Anna: yes");
        assertTrue(s.g.log().contains("the effects waiting for the end of combat are lost"), log(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.startsWith("combat: Mirembe Kabbada")).count(), log(s));
        assertEquals(pool, s.pool("Bob"), log(s));
    }

    /** Topaz: she pays only for her own equipment; the one taken from the prey's hand has no cost (LSJ 20080702-4). */
    @Test
    void topazPaysOnlyTheOriginal() {
        Scenario s = Scenario.table("Anna", "Bob");
        int topaz = s.ready("Anna", "Topaz", 7);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Leather Jacket");
        s.hand("Bob", ".44 Magnum");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Topaz equips with Leather Jacket", "Bob: no block", "Anna: yes", "Anna: .44 Magnum");
        int magnum = iid(s, ".44 Magnum");
        assertEquals(topaz, s.c(magnum).host(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(iid(s, "Leather Jacket")).zone(), log(s));
        assertEquals(pool, s.pool("Anna"), log(s)); // the Leather Jacket costs nothing, and nothing for the Magnum
    }

    /** Soul of the Earth reduces the cost of a retainer brought in by Piper too (ANK 20210928). */
    @Test
    void soulOfTheEarthWithPiper() {
        Scenario s = Scenario.table("Anna", "Bob");
        int luma = s.ready("Anna", "Luma, Stone Beauty", 5);
        s.c(luma).sect = "Anarch";
        int soul = s.on("Anna", "Soul of the Earth", luma);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Piper", "Razor Bat");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MASTER).run("Anna: play Piper", "Anna: Luma, Stone Beauty", "Anna: Razor Bat",
                "Anna: use Soul of the Earth");
        assertEquals(luma, s.c(iid(s, "Razor Bat")).host(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(soul).zone(), log(s));
        assertEquals(pool, s.pool("Anna"), log(s)); // Piper free, the Razor Bat's 2 pool reduced away
    }

    /** Baseball Bat equipped by Concealed Weapon is replaced at once, not after the action (LSJ 20080702-2). */
    @Test
    void baseballBatByConcealedWeaponReplacedAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 3);
        s.ready("Bob", "Kuyén", 4);
        s.hand("Anna", "Concealed Weapon", "Baseball Bat");
        s.library("Anna", "Bum's Rush", "Bum's Rush", "Bum's Rush");
        s.turn("Bob", Phase.MINION).run("Bob: Kuyén bleeds Anna", "Anna: Brandon Grime blocks",
                "Anna: play Concealed Weapon with Brandon Grime", "Anna: Baseball Bat");
        int bat = iid(s, "Baseball Bat");
        assertEquals(iid(s, "Brandon Grime"), s.c(bat).host(), log(s));
        assertFalse(s.g.delayed.stream().anyMatch(d -> d.card() == bat), log(s)); // not held until after the action
    }

    /** Baseball Bat played normally and blocked, equipped by Gift of Bellona [VAL]: still not replaced until after the action (ANK 20200517-3). */
    @Test
    void baseballBatWithGiftOfBellona() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aredhel", 5);
        int ulugh = s.ready("Bob", "Ulugh Beg, The Watcher", 6);
        s.c(s.on("Bob", "Mr. Winthrop", ulugh)).counters = 1;
        s.c(s.on("Bob", "Razor Bat", ulugh)).counters = 1;
        s.hand("Anna", "Baseball Bat", "Gift of Bellona");
        s.library("Anna", "Bum's Rush", "Bum's Rush", "Bum's Rush");
        s.turn("Anna", Phase.MINION).run("Anna: Aredhel equips with Baseball Bat", "Bob: Ulugh Beg, The Watcher blocks",
                "Anna: play Gift of Bellona [VAL] with Aredhel");
        int bat = iid(s, "Baseball Bat");
        assertEquals(iid(s, "Aredhel"), s.c(bat).host(), log(s));
        // still not replaced until after the action: not as Gift of Bellona equips it
        assertTrue(s.g.log().indexOf("Anna replaces Baseball Bat") > s.g.log().indexOf("combat ends"), log(s));
    }

    /** Crypt's Sons cancels the combat, so a reaction about that combat (Obedience) can't follow (ANK 20210131). */
    @Test
    void cryptsSonsBeforeObedience() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        int sons = s.on("Anna", "Crypt's Sons", anita);
        s.c(sons).counters = 3;
        s.ready("Bob", "Ulugh Beg, The Watcher", 6);
        s.hand("Bob", "Obedience");
        s.turn("Anna", Phase.MINION).run("Anna: Anita Wainwright bleeds Bob", "Bob: Ulugh Beg, The Watcher blocks",
                "Anna: use Crypt's Sons");
        assertFalse(offered(s, "Obedience"), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("combat:")), log(s));
    }

    /** Shoulder Drop comes after the strikes resolved, before an additional strike and the press step (ANK 20171225). */
    @Test
    void shoulderDropBeforeAdditionalStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 3);
        s.ready("Bob", "Ulugh Beg, The Watcher", 6);
        s.hand("Anna", "Shoulder Drop");
        s.hand("Bob", "Lightning Reflexes");
        s.turn("Bob", Phase.MINION).run("Bob: Ulugh Beg, The Watcher bleeds Anna", "Anna: Brandon Grime blocks",
                "Bob: play Lightning Reflexes [cel] with Ulugh Beg, The Watcher", "Anna: play Shoulder Drop with Brandon Grime");
        int dropped = s.g.log().indexOf("Anna: play Shoulder Drop with Brandon Grime");
        int second = s.g.log().lastIndexOf("Ulugh Beg, The Watcher strikes: hand strike"); // the additional strike
        assertTrue(s.g.log().indexOf("Ulugh Beg, The Watcher strikes: hand strike") < second, log(s));
        assertTrue(dropped >= 0 && dropped < second, log(s));
    }

    /** Topaz's ability works when she equips from hand in another way (Concealed Weapon, PIB 20150105-2). */
    @Test
    void topazWithConcealedWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int topaz = s.ready("Anna", "Topaz", 7);
        s.ready("Bob", "Kuyén", 4);
        s.hand("Anna", "Concealed Weapon", "Baseball Bat");
        s.hand("Bob", ".44 Magnum");
        s.turn("Bob", Phase.MINION).run("Bob: Kuyén bleeds Anna", "Anna: Topaz blocks",
                "Anna: play Concealed Weapon with Topaz", "Anna: Baseball Bat", "Anna: yes", "Anna: .44 Magnum");
        assertEquals(topaz, s.c(iid(s, ".44 Magnum")).host(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(iid(s, "Baseball Bat")).zone(), log(s));
    }

    /** Keystone Kine's burn is a directed action burning the ally, so a Red List ally gives a trophy (LSJ 20080608). */
    @Test
    void keystoneKineBurnGivesATrophy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int celine = s.ready("Anna", "Celine Chevalier", 4);
        s.c(celine).sect = "Anarch";
        s.hand("Anna", "Keystone Kine", "Trophy: Wealth");
        int mylan = s.card("Bob", "Mylan Horseed", Zone.READY);
        s.c(mylan).counters = 1;
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Red List");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Red List", "Anna: Bob", "Anna: Mylan Horseed",
                "Anna: Celine Chevalier plays Keystone Kine [obf]", "Anna: yes",
                "Anna: Mylan Horseed", "Anna: Trophy: Wealth");
        assertEquals(Zone.ASH_HEAP, s.c(mylan).zone(), log(s));
        assertEquals(celine, s.c(iid(s, "Trophy: Wealth")).host(), log(s));
    }
}
