package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Fifth Edition, Fifth Edition: Anarch and New Blood's cards. */
class FifthEditionRulingsTest {

    private static boolean offered(Scenario s, String player, String text) {
        return s.asked(player, null).stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains(text));
    }

    /** Shroud of Decay [OBL]: its player chooses the 7 cards removed from the prey's ash heap (LSJ 20090710). */
    @Test
    void shroudOfDecayChoosesTheCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lenelle, Mambo of Birmingham", 6);
        s.hand("Anna", "Shroud of Decay");
        int kept = s.card("Bob", "Deflection", Zone.ASH_HEAP);
        for (int i = 0; i < 7; i++) {
            s.card("Bob", "Bonding", Zone.ASH_HEAP);
        }
        s.turn("Anna", Phase.MINION).run("Anna: Lenelle, Mambo of Birmingham plays Shroud of Decay [OBL]", "Anna: Bob");
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Deflection")), "the acting Methuselah chooses: " + s.labels());
        String[] steps = new String[7];
        java.util.Arrays.fill(steps, "Anna: Bonding");
        s.run(steps);
        assertEquals(27, s.pool("Bob"), log(s));
        assertEquals(List.of(kept), s.g.player(1).cards(Zone.ASH_HEAP), log(s));
    }

    /** Touch of Oblivion [OBL]: the opponent is wounded; with Undying Tenacity it goes to torpor after combat (LSJ 20090622-2). */
    @Test
    void touchOfOblivionWounds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lenelle, Mambo of Birmingham", 6);
        s.hand("Anna", "Touch of Oblivion");
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        s.hand("Bob", "Undying Tenacity");
        s.turn("Anna", Phase.MINION).run("Anna: Lenelle, Mambo of Birmingham bleeds Bob", "Bob: Aaron Bathurst blocks",
                "Anna: strike with Touch of Oblivion [OBL]", "Bob: play Undying Tenacity [for]");
        assertTrue(log(s).contains("Aaron Bathurst will not go to torpor until combat ends"), log(s));
        assertEquals(Zone.TORPOR, s.c(bob).zone(), log(s));
    }

    /** Bolesław Gutowski: usable when stealth is not yet needed (G00067, ANK 20231031). */
    @Test
    void boleslawUsableWithoutStealthNeeded() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bolesław Gutowski", 6);
        s.crypt("Anna", "Lauren");
        s.turn("Anna", Phase.MINION).run("Anna: Bolesław Gutowski bleeds Bob", "Anna: use Bolesław Gutowski \"reveal\"");
        assertTrue(log(s).contains("Anna reveals Lauren"), log(s));
    }

    /** Parijat: a block card's library cost is paid after the card's replacement is drawn (ANK 20260317). */
    @Test
    void parijatBlockCardPaysAfterTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Parijat, the Dark Oracle", 7);
        s.ready("Anna", "Aggressive Corpse", 3);
        int spiridonas = s.ready("Bob", "Spiridonas", 9);
        s.c(spiridonas).locked = true;
        s.hand("Bob", "Second Tradition: Domain");
        s.library("Bob", "Bonding", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Aggressive Corpse bleeds Bob",
                "Bob: play Second Tradition: Domain \"unlock and block\" with Spiridonas");
        assertTrue(log(s).contains("Spiridonas burns Deflection from the top of the library to attempt to block"), log(s));
        assertTrue(s.g.player(1).cards(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Bonding")), log(s));
    }

    /** The Gate of Acheron's action is an action requiring Hecata (G00138): "Mother" Anja may unlock its Hecata. */
    @Test
    void gateOfAcheronActionRequiresHecata() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "\"Mother\" Anja Giovanni", 8);
        int l = s.ready("Anna", "Lenelle, Mambo of Birmingham", 6);
        s.card("Anna", "Gate of Acheron, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Lenelle, Mambo of Birmingham others Gate of Acheron, The", "Anna: yes");
        assertFalse(s.c(l).locked(), log(s));
    }

    /** Grey Thorne can't play a card requiring both Celerity and Potence (ANK 20180731-1): Meia Lua. */
    @Test
    void greyThorneCannotPlayMeiaLua() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        int grey = s.card("Bob", "Grey Thorne", Zone.READY);
        s.c(grey).counters = 3;
        s.hand("Bob", "Meia Lua");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Grey Thorne blocks");
        assertFalse(offered(s, "Bob", "Meia Lua"), log(s));
    }

    // ---- Fifth Edition: Anarch -------------------------------------------------------------------------------------

    private static Scenario haqim() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 201596, Zone.READY, 6);
        s.ready("Anna", "Farah Sarroub", 7);
        s.card("Anna", "Haqim's Law: Retribution", Zone.IN_PLAY);
        s.card("Anna", "Haqim's Law: Retribution", Zone.IN_PLAY);
        s.hand("Anna", "Immortal Grapple", "Immortal Grapple", "Immortal Grapple");
        return s;
    }

    /** Haqim's Law: Retribution: once each action, each copy (ANK 20221102-2). */
    @Test
    void haqimsLawOncePerActionEachCopy() {
        Scenario s = haqim();
        s.turn("Anna", Phase.MINION).run("Anna: Kalinda bleeds Bob", "Anna: use Haqim's Law: Retribution \"bleed\"",
                "Anna: Immortal Grapple", "Anna: use Haqim's Law: Retribution \"bleed\"", "Anna: Immortal Grapple");
        assertEquals(30 - 3, s.pool("Bob"), log(s));
        assertEquals(1, s.g.player(0).cards(Zone.HAND).size(), log(s));
    }

    /** Haqim's Law: Retribution: used, then taken over with Mask of a Thousand Faces, not used again (ANK 20221102-2). */
    @Test
    void haqimsLawNotAgainAfterAMask() {
        Scenario s = haqim();
        s.card("Anna", "Haqim's Law: Retribution", Zone.ASH_HEAP);
        s.g.burn(s.g.player(0).cards(Zone.IN_PLAY).getFirst());
        s.hand("Anna", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Kalinda bleeds Bob", "Anna: use Haqim's Law: Retribution \"bleed\"",
                "Anna: Immortal Grapple", "Anna: play Mask of a Thousand Faces [obf] with Farah Sarroub");
        assertTrue(log(s).contains("Farah Sarroub takes over the action"), log(s));
        long uses = s.asked("Anna", null).stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Haqim"))).count();
        assertEquals(1, uses, "offered before the mask only: " + log(s));
    }

    /** Haqim's Law: Retribution: only for the acting bleeding minion (ANK 20220502): not during a hunt. */
    @Test
    void haqimsLawOnlyOnABleed() {
        Scenario s = haqim();
        s.turn("Anna", Phase.MINION).run("Anna: Kalinda hunts");
        assertFalse(offered(s, "Anna", "Haqim"), log(s));
    }

    /** Elen Kamjian: if she has bled already this turn, she is stuck and cannot act (ANK 20211009-2). */
    @Test
    void elenStuckAfterHerBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int elen = s.ready("Anna", "Elen Kamjian", 4);
        int l = s.ready("Anna", "Lauren", 3);
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Ayelech", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Elen Kamjian bleeds Bob");
        s.c(l).locked = true;
        s.c(elen).locked = false;
        s.run("Anna: Tamoszius hunts");
        assertTrue(s.labels().contains("Ayelech hunts"), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(o -> o.startsWith("Elen Kamjian")), s.labels().toString());
    }

    /** Elen Kamjian: another bleed action (Flurry of Action) doesn't count as her mandatory bleed (ANK 20211009-2). */
    @Test
    void elenFlurryIsNotHerBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Elen Kamjian", 4);
        int l = s.ready("Anna", "Lauren", 3);
        s.c(l).locked = true;
        s.hand("Anna", "Flurry of Action");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(o -> o.contains("Flurry of Action")), s.labels().toString());
    }

    /** Elen Kamjian: with no locked minion of hers left, she is free to take any action (LSJ 20090226). */
    @Test
    void elenFreeWithoutALockedMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Elen Kamjian", 4);
        s.ready("Anna", "Lauren", 3);
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().contains("Elen Kamjian hunts"), s.labels().toString());
    }

    /** Karl Schrekt, made Anarch, still plays cards requiring a justicar as a Camarilla one: he votes under Closed Session (LSJ 20050128). */
    @Test
    void karlAnarchStillJusticar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int karl = s.ready("Anna", "Karl Schrekt", 10);
        s.c(karl).sect = "Anarch";
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Anathema", "Closed Session");
        s.turn("Anna", Phase.MINION).run("Anna: Karl Schrekt plays Anathema", "Anna: Kathy Glens",
                "Anna: play Closed Session", "Anna: Karl Schrekt: 2 votes for", "Anna: Anathema: 1 vote for");
        assertTrue(log(s).contains("passes, 3 to 0"), log(s));
    }

    /** Karl Schrekt, made Anarch, can't play a card requiring a titled Camarilla vampire (ANK 20250410). */
    @Test
    void karlAnarchNoIronFist() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        int karl = s.ready("Anna", "Karl Schrekt", 10);
        s.hand("Anna", "Camarilla's Iron Fist");
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Iron Fist")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob", "Carol");
        int k = t.ready("Anna", "Karl Schrekt", 10);
        t.c(k).sect = "Anarch";
        t.hand("Anna", "Camarilla's Iron Fist");
        t.turn("Anna", Phase.MINION).run();
        assertFalse(t.labels().stream().anyMatch(l -> l.contains("Iron Fist")), t.labels().toString());
    }

    /** Nonu Dis: once each master phase (ANK 20220617). */
    @Test
    void nonuDisOncePerMasterPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nonu Dis", 4);
        s.hand("Anna", "Vessel", "Vessel");
        s.turn("Anna", Phase.MASTER);
        s.g.player(0).masters = 2;
        s.run("Anna: play Vessel", "Anna: Nonu Dis", "Anna: yes", "Anna: yes", "Anna: Nonu Dis", "Anna: play Vessel", "Anna: Nonu Dis", "Anna: yes");
        assertEquals(5, s.c(s.g.player(0).cards(Zone.READY).getFirst()).counters(), log(s) + DeckRulingsTest.asked(s));
        assertEquals(3, s.asked("Anna", "effect.may").size(), DeckRulingsTest.asked(s));
    }

    /** Theo Bell (G6) merges with the advanced Theo Bell (G2) (ANK 20220805-2). */
    @Test
    void theoBellMerges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = AnarchsTest.put(s, "Anna", 201613, Zone.READY, 4);
        int adv = AnarchsTest.put(s, "Anna", 201363, Zone.UNCONTROLLED, 2);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Theo Bell with Theo Bell");
        assertEquals(adv, s.c(base).merged, log(s));
    }

    // ---- New Blood ----------------------------------------------------------------------------------------------------

    /** Evan Klein: an action of his own Methuselah's minion aimed at him is undirected, so no coin (LSJ 20030214-2). */
    @Test
    void evanKleinOwnActionsFlipNoCoin() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 201627, Zone.TORPOR, 1);
        s.ready("Anna", "Tamoszius", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius rescues Evan Klein",
                "Anna: Tamoszius pays 2, Evan Klein pays 0");
        assertFalse(log(s).toLowerCase().contains("coin"), log(s));
    }

    /** Shadow Cast after an action directed at a set: the controller of its vampire is not part of the set (LSJ 20100527). */
    @Test
    void shadowCastSetLeavesOutItsController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int arthur = s.ready("Anna", "Arthur Denholm", 6);
        int pm = s.on("Bob", "Puppet Master", arthur);
        s.c(pm).mode = 1;
        int cast = s.on("Anna", "Shadow Cast", arthur);
        s.c(cast).markedSeats = List.of(s.seat("Bob"), s.seat("Carl"));
        s.hand("Bob", "Wave of Insanity");
        s.ready("Carl", "Political Ally", 1);
        int luma = s.ready("Carl", "Luma, Stone Beauty", 6);
        s.on("Carl", "Defender of the Haven", luma);
        s.turn("Bob", Phase.MINION).run("Bob: use Puppet Master", "Bob: Arthur Denholm plays Wave of Insanity [DEM]",
                "Carl: Luma, Stone Beauty blocks");
        assertTrue(log(s).contains("takes control of Arthur"), log(s) + DeckRulingsTest.asked(s));
        assertTrue(offered(s, "Bob", "Shadow Cast"), log(s) + DeckRulingsTest.asked(s));
    }

    /** Elen Kamjian: unlocked after her mandatory bleed, she is free to take any action (LSJ 20090226). */
    @Test
    void elenFreeAfterHerForcedBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int elen = s.ready("Anna", "Elen Kamjian", 4);
        int l = s.ready("Anna", "Lauren", 3);
        s.c(l).locked = true;
        s.ready("Anna", "Tamoszius", 4);
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().contains("Tamoszius hunts"), "her bleed first: " + s.labels());
        s.run("Anna: Elen Kamjian bleeds Bob");
        s.c(elen).locked = false;
        s.run("Anna: Tamoszius hunts");
        assertTrue(s.labels().contains("Elen Kamjian hunts"), s.labels().toString());
    }

    /** Hunger of Marduk's strike may be chosen more than once in the round (ANK 20220207): as an additional strike too. */
    @Test
    void hungerOfMardukStrikesTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Farah Sarroub", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.hand("Anna", "Hunger of Marduk", "Lightning Reflexes");
        s.turn("Anna", Phase.MINION).run("Anna: Farah Sarroub bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Hunger of Marduk [THA]", "Anna: Hunger of Marduk", "Anna: play Lightning Reflexes [cel]",
                "Anna: Hunger of Marduk");
        assertEquals(6 - 4, s.c(kathy).counters, log(s) + DeckRulingsTest.asked(s));
    }
}
