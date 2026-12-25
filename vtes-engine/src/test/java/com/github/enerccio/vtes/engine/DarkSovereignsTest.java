package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dark Sovereigns (1995), ported card by card: its crypt first (the Giovanni, the Ravnos, the Camarilla princes and Inner
 * Circle), each kernel piece it brought with a scenario.
 */
class DarkSovereignsTest {

    static List<Card> ds(boolean crypt) {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("DS") && (c instanceof Card.Crypt) == crypt).toList();
    }

    @Test
    void everyDsVampireRuns() {
        List<Card> crypt = ds(true);
        assertEquals(51, crypt.size());
        List<String> problems = new ArrayList<>();
        for (Card c : crypt) {
            var p = Scenario.REGISTRY.find(c.id());
            if (p.isEmpty()) {
                problems.add(c.name() + ": no script");
            } else {
                RunnableCardsTest.missing(p.get()).forEach(m -> problems.add(c.name() + ": " + m));
            }
        }
        assertEquals(List.of(), problems);
    }

    /** Constanza Vinti: +2 bleed against a Methuselah who controls a ready Ventrue, and only then. */
    @Test
    void bleedAgainstAReadyClan() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Constanza Vinti", 4);
        s.ready("Bob", "Ranjan Rishi, Camarilla Scholar", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Constanza Vinti bleeds Bob");
        assertEquals(27, s.pool("Bob"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Constanza Vinti", 4);
        t.ready("Bob", "Hector Sosa", 4);
        t.turn("Anna", Phase.MINION).run("Anna: Constanza Vinti bleeds Bob");
        assertEquals(29, t.pool("Bob"), log(t));
    }

    /** Franciscus is burned, not sent to torpor, once he has taken more than 3 damage in one combat. */
    @Test
    void franciscusBurnsOverThreeDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        s.on("Anna", "Assault Rifle", hector);
        int franciscus = s.ready("Bob", "Franciscus", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Franciscus blocks", "Anna: Assault Rifle: 4R damage");
        assertEquals(Zone.ASH_HEAP, s.c(franciscus).zone(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("has taken 4 damage this combat")), log(s));
    }

    /** Wilhelm Waldburg: contesting his title costs the other vampire 1 more blood. */
    @Test
    void wilhelmsTitleCostsMoreToContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Wilhelm Waldburg", 6);
        int arika = s.ready("Bob", "Arika", 6);
        s.on("Bob", "Praxis Seizure: Berlin", arika);
        s.turn("Bob", Phase.UNLOCK).run("Bob: Arika pays 2 blood to contest the title");
        assertEquals(4, s.c(arika).counters, log(s));
    }

    /** Klaus van der Veken cancels one of his prey's hunting grounds, chosen in the prey's unlock phase. */
    @Test
    void klausCancelsAHuntingGround() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Klaus van der Veken", 5);
        s.ready("Bob", "Hector Sosa", 2);
        s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        s.turn("Bob", Phase.UNLOCK).run();
        assertTrue(offered(s, "Bob", "use Academic Hunting Ground"), asked(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Klaus van der Veken", 5);
        t.ready("Bob", "Hector Sosa", 2);
        t.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        t.turn("Bob", Phase.UNLOCK).run("Bob: end the unlock phase", "Anna: use Klaus van der Veken", "Anna: Academic Hunting Ground");
        t.asked.clear();
        t.turn("Bob", Phase.UNLOCK, 3).run();
        assertFalse(offered(t, "Bob", "use Academic Hunting Ground"), asked(t));
    }

    /** Darius Styx looks at a random card from another hand and takes it if it is equipment. */
    @Test
    void dariusTakesARandomEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int darius = s.ready("Anna", "Darius Styx", 5);
        int hawg = s.card("Bob", "Hawg", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Darius Styx action: look at a card", "Anna: Bob");
        assertEquals(darius, s.c(hawg).host(), log(s));
    }

    /** A second vehicle Darius may not hold is burned (TOM 19950407). */
    @Test
    void dariusBurnsAnEquipmentHeCannotHold() {
        Scenario s = Scenario.table("Anna", "Bob");
        int darius = s.ready("Anna", "Darius Styx", 5);
        s.on("Anna", "Helicopter", darius);
        int hawg = s.card("Bob", "Hawg", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Darius Styx action: look at a card", "Anna: Bob");
        assertEquals(Zone.ASH_HEAP, s.c(hawg).zone(), log(s));
    }

    /** Dónal O'Connor: his blocker burns 1 blood as the block succeeds (RTR 19960530); an empty one may still block. */
    @Test
    void donalsBlockerBurnsBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 200364, Zone.READY, 4);
        int hector = s.ready("Bob", "Hector Sosa", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Dónal O'Connor bleeds Bob", "Bob: Hector Sosa blocks");
        assertEquals(3 - 1 - 1, s.c(hector).counters, "1 burned for the block, 1 to mend the hand strike: " + log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        AnarchsTest.put(t, "Anna", 200364, Zone.READY, 4);
        t.ready("Bob", "Hector Sosa", 0);
        t.turn("Anna", Phase.MINION).run("Anna: Dónal O'Connor bleeds Bob", "Bob: Hector Sosa blocks");
        assertTrue(t.g.log().stream().anyMatch(l -> l.contains("blocked by Hector Sosa")), log(t));
    }

    /** Antoinette DuChamp: an action card requiring Celerity costs her an additional blood, even one costing none. */
    @Test
    void antoinettePaysMoreForCelerity() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Antoinette DuChamp", 1);
        s.hand("Anna", "Cat Burglary");
        s.turn("Anna", Phase.MINION).run("Anna: Antoinette DuChamp plays Cat Burglary [cel]");
        assertEquals(0, s.c(a).counters, log(s));
    }

    /** Regina Giovanni: allies cost her 1 fewer pool. */
    @Test
    void reginaRecruitsForLess() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Regina Giovanni, The Right Hand of Augustus", 5);
        s.hand("Anna", "Carlton Van Wyk");
        s.turn("Anna", Phase.MINION).run("Anna: Regina Giovanni, The Right Hand of Augustus recruits Carlton Van Wyk");
        assertEquals(29, s.pool("Anna"), "2 pool, 1 fewer: " + log(s));
    }

    /** Gaspare Giovanni: 2 blood in the master phase to put a vampire from the ash heap on top of the crypt. */
    @Test
    void gaspareReturnsAVampireToTheCrypt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.ready("Anna", "Gaspare Giovanni", 4);
        int dead = s.card("Anna", "Hector Sosa", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MASTER).run("Anna: use Gaspare Giovanni", "Anna: Hector Sosa");
        assertEquals(Zone.CRYPT, s.c(dead).zone(), log(s));
        assertEquals(dead, s.g.player(s.seat("Anna")).zone(Zone.CRYPT).getFirst());
        assertEquals(2, s.c(g).counters);
    }

    /** Leandro: in each other Methuselah's unlock phase they burn 1 pool or lose their transfers that turn (mandatory). */
    @Test
    void leandroTaxesTheOthers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leandro", 5);
        s.ready("Bob", "Hector Sosa", 4);
        s.turn("Bob", Phase.UNLOCK, 3).run("Bob: option:1");
        assertTrue(Statics.playerTotal(s.g, "transfers", s.seat("Bob")) <= -4, "no transfers this turn: " + log(s));
        assertEquals(30, s.pool("Bob"));
    }

    /** Tereza Rostas steals the Edge as a (D) action costing 2 blood, never an uncontrolled one (TOM 19951214-2). */
    @Test
    void terezaStealsTheEdge() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Bob");
        int t = s.ready("Anna", "Tereza Rostas", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Tereza Rostas action: steal the Edge", "Anna: Bob");
        assertEquals(s.seat("Anna"), s.g.edge, log(s));
        assertEquals(2, s.c(t).counters);
        Scenario u = Scenario.table("Anna", "Bob");
        u.ready("Anna", "Tereza Rostas", 4);
        u.turn("Anna", Phase.MINION).run();
        assertFalse(offered(u, "Anna", "steal the Edge"), asked(u));
    }

    /** Regina keeps her title's votes when her sect changes (G00068, LSJ 20010714); set directly: no card here does it. */
    @Test
    void reginaKeepsHerVotesAcrossSects() {
        Scenario s = Scenario.table("Anna", "Bob");
        int regina = s.ready("Anna", "Regina Giovanni, The Right Hand of Augustus", 5);
        assertEquals(2, s.g.votes(regina));
        s.c(regina).sect = "Anarch";
        assertEquals(2, s.g.votes(regina));
    }

    // ---- the library ----

    /** Madness of the Bard (a rhyming rule) and Playing for Keeps (ante) are not ported. */
    static final java.util.Set<Integer> NOT_PORTED = java.util.Set.of(101140, 101403);

    @Test
    void everyScriptedDsLibraryCardRuns() {
        List<Card> library = ds(false);
        List<String> problems = new ArrayList<>();
        int scripted = 0;
        for (Card c : library) {
            var p = Scenario.REGISTRY.find(c.id());
            if (p.isPresent()) {
                scripted++;
                RunnableCardsTest.missing(p.get()).forEach(m -> problems.add(c.name() + ": " + m));
            }
        }
        System.out.println("DS library: " + scripted + " of " + library.size() + " scripted");
        assertEquals(List.of(), problems);
    }

    /** Command of the Harpies: a successful referendum takes a prince's title away (lose_title: the title card burns). */
    @Test
    void commandOfTheHarpiesTakesATitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int arika = s.ready("Bob", "Arika", 6);
        int praxis = s.on("Bob", "Praxis Seizure: Berlin", arika);
        s.hand("Anna", "Command of the Harpies");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Command of the Harpies", "Anna: Arika",
                "Anna: Command of the Harpies: 1 vote for");
        assertEquals(Zone.ASH_HEAP, s.c(praxis).zone(), log(s));
    }

    /** Giuseppe, Gravedigger: +1 stealth on an action whose card requires Necromancy (action.card_requires), not on a bleed. */
    @Test
    void giuseppeHidesNecromancyActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cristofero = s.ready("Anna", "Cristofero Giovanni", 3);
        s.on("Anna", "Giuseppe, Gravedigger", cristofero);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Jar the Soul");
        s.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(s, "Anna: Cristofero Giovanni plays Jar the Soul [nec]");
        s.answer("Anna: Bob");
        s.answer("Anna: Kathy Glens");
        s.pending();
        assertEquals(2, s.g.stealth(cristofero), log(s)); // the action's +1 and Giuseppe's
        Scenario t = Scenario.table("Anna", "Bob");
        int c2 = t.ready("Anna", "Cristofero Giovanni", 3);
        t.on("Anna", "Giuseppe, Gravedigger", c2);
        t.ready("Bob", "Kathy Glens", 4);
        t.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(t, "Anna: Cristofero Giovanni bleeds Bob");
        t.pending();
        assertEquals(0, t.g.stealth(c2), log(t));
    }

    /** The Mausoleum, Venice: 2 votes, or 1 while a card named Ventrue Headquarters is in play (named_in_play). */
    @Test
    void mausoleumCountsVentrueHeadquarters() {
        for (boolean hq : new boolean[] {false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Ayelech", 4);
            s.ready("Bob", "Arika", 6);
            s.card("Anna", "Mausoleum, Venice, The", Zone.IN_PLAY);
            if (hq) {
                s.card("Bob", "Ventrue Headquarters", Zone.IN_PLAY);
            }
            s.hand("Anna", "Kine Resources Contested");
            s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: Bob", "Anna: Bob",
                    "Anna: Bob", "Anna: Anna", "Anna: use Mausoleum, Venice, The",
                    "Anna: Mausoleum, Venice, The: " + (hq ? "1 vote" : "2 votes") + " for");
            assertTrue(s.g.log().contains("the referendum passes, " + (hq ? 1 : 2) + " to 0"), log(s));
        }
    }

    /** Werewolf Pack is not affected by damage from melee weapons; a hand strike still hurts it. */
    @Test
    void werewolfPackIgnoresMeleeWeapons() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        s.on("Anna", "Chainsaw", hector);
        int pack = s.ready("Bob", "Werewolf Pack", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Werewolf Pack blocks", "Anna: Chainsaw: 3 damage");
        assertEquals(3, s.c(pack).counters, log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("not affected by damage")), log(s));
    }

    /** Possession: [nec] a vampire from the ash heap to the uncontrolled region, [NEC] to the ready region with 1 blood. */
    @Test
    void possessionBringsAVampireBack() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cristofero Giovanni", 4);
        int arika = s.card("Anna", "Arika", Zone.ASH_HEAP);
        s.hand("Anna", "Possession");
        s.turn("Anna", Phase.MINION).run("Anna: Cristofero Giovanni plays Possession [nec]", "Anna: Arika");
        assertEquals(Zone.UNCONTROLLED, s.c(arika).zone(), log(s));
    }

    /** Burning Wrath [POT]: all the hand strike's damage is aggravated (LSJ 20020122), so a full vampire goes to torpor. */
    @Test
    void burningWrathIsAllAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Sosa", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.hand("Anna", "Burning Wrath");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: Burning Wrath [POT]");
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
    }

    /** Blessing of Durga Syn: not usable with no equipment to steal (RTR 19980928); with one, the equipment is stolen. */
    @Test
    void blessingOfDurgaSynNeedsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 4);
        s.ready("Bob", "Hector Sosa", 4);
        s.hand("Anna", "Blessing of Durga Syn");
        s.turn("Bob", Phase.MINION).run("Bob: Hector Sosa bleeds Anna", "Anna: Andrei Puxon blocks");
        assertFalse(offered(s, "Anna", "Blessing of Durga Syn"), asked(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int andrei = t.ready("Anna", "Andrei Puxon", 4);
        int hector = t.ready("Bob", "Hector Sosa", 4);
        int chainsaw = t.on("Bob", "Chainsaw", hector);
        t.hand("Anna", "Blessing of Durga Syn");
        t.turn("Bob", Phase.MINION).run("Bob: Hector Sosa bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: Blessing of Durga Syn [chi]", "Anna: Chainsaw");
        assertEquals(andrei, t.c(chainsaw).host(), log(t));
    }

    /** Corpse Minion: 1 blood for +1 intercept, as many times as the blood lasts in one action (TOM 19960109). */
    @Test
    void corpseMinionTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cristofero Giovanni", 4);
        s.hand("Anna", "Jar the Soul", "Spectral Divination");
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.ready("Bob", "Hector Sosa", 4);
        s.on("Bob", "Corpse Minion", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Cristofero Giovanni plays Jar the Soul [nec]", "Anna: Bob", "Anna: Hector Sosa",
                "Bob: Kathy Glens blocks", "Bob: use Corpse Minion", "Anna: play Spectral Divination [nec]", "Bob: use Corpse Minion");
        assertEquals(2, s.g.log().stream().filter(l -> l.contains("use Corpse Minion")).count(), log(s));
        assertTrue(s.g.log().contains("Cristofero Giovanni is blocked by Kathy Glens"), log(s));
    }

    /** Jar the Soul [NEC] on a vampire with no blood: it locks, and burning blood it doesn't have does nothing (TOM 19951212-2). */
    @Test
    void jarTheSoulOnAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cristofero Giovanni", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 0);
        s.hand("Anna", "Jar the Soul");
        s.turn("Anna", Phase.MINION).run("Anna: Cristofero Giovanni plays Jar the Soul [NEC]", "Anna: Bob", "Anna: Kathy Glens");
        assertTrue(s.c(kathy).locked, log(s));
        assertEquals(Zone.READY, s.c(kathy).zone(), log(s));
    }

    /** London Evening Star: used by the blocking Methuselah when they have the impulse, before the block (ANK 20200607). */
    @Test
    void londonEveningStarBeforeTheBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 4);
        s.hand("Anna", "Fata Morgana");
        s.ready("Bob", "Kathy Glens", 6);
        s.card("Bob", "London Evening Star, Tabloid Newspaper", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Fata Morgana [chi]", "Bob: use London Evening Star, Tabloid Newspaper", "Bob: Kathy Glens");
        assertEquals(30, s.pool("Bob"), "the bleed was blocked: " + log(s));
    }

    /** Rom Gypsy can lock for its ability the turn it is recruited (ANK 20180517). */
    @Test
    void romGypsyLocksTheTurnItIsRecruited() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 6);
        s.ready("Anna", "Anka, Priestess of Thorns", 6);
        s.hand("Anna", "Rom Gypsy");
        s.ready("Bob", "Kathy Glens", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon recruits Rom Gypsy", "Anna: Anka, Priestess of Thorns bleeds Bob",
                "Bob: Kathy Glens blocks", "Anna: use Rom Gypsy");
        assertTrue(s.c(ArikaTurboTest.find(s, "Rom Gypsy")).locked, log(s));
    }

    /**
     * Possession [NEC]: a vampire from the ash heap to the ready region with 1 blood, as a new vampire: what was applied to
     * it before is lost (LSJ 20040726), so Arika, who had yielded her Inner Circle title, has it again.
     */
    @Test
    void possessedVampireIsNew() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Carlotta Giovanni", 6);
        int arika = s.ready("Anna", "Arika", 2);
        s.g.yieldTitle(arika);
        s.g.burn(arika);
        s.hand("Anna", "Possession");
        s.turn("Anna", Phase.MINION).run("Anna: Carlotta Giovanni plays Possession [NEC]", "Anna: Arika");
        assertEquals(Zone.READY, s.c(arika).zone(), log(s));
        assertEquals(1, s.c(arika).counters, log(s));
        assertFalse(s.c(arika).printedTitleLost, log(s));
    }

    /** Giovanni Discrimination: a Giovanni burns 1 blood to attempt a block (blocker_cost), and can't with none. */
    @Test
    void giovanniDiscriminationTaxesBlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Sosa", 4);
        int cristofero = s.ready("Bob", "Cristofero Giovanni", 3);
        s.card("Anna", "Giovanni Discrimination", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Cristofero Giovanni blocks");
        assertTrue(s.g.log().contains("Cristofero Giovanni burns 1 blood to attempt to block"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Hector Sosa", 4);
        t.ready("Bob", "Cristofero Giovanni", 0);
        t.card("Anna", "Giovanni Discrimination", Zone.IN_PLAY);
        t.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob");
        assertFalse(offered(t, "Bob", "Cristofero Giovanni blocks"), asked(t));
    }

    /** Destructive Secrets: the chosen minion cannot block Nosferatu for the rest of the turn (cannot_block_clan). */
    @Test
    void destructiveSecretsKeepsABlockerOff() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Agrippina", 5);
        s.ready("Anna", "Chester DuBois", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Destructive Secrets");
        s.turn("Anna", Phase.MINION).run("Anna: Agrippina plays Destructive Secrets", "Anna: Bob", "Anna: Kathy Glens");
        s.asked.clear();
        s.run("Anna: Chester DuBois bleeds Bob");
        assertFalse(offered(s, "Bob", "Kathy Glens blocks"), asked(s));
    }

    /** Incriminating Videotape: the minion of the prey chosen as it is equipped cannot block its bearer. */
    @Test
    void incriminatingVideotapeChoosesABlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Sosa", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Incriminating Videotape");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa equips with Incriminating Videotape", "Anna: Kathy Glens");
        s.asked.clear();
        s.c(ArikaTurboTest.find(s, "Hector Sosa")).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob");
        assertFalse(offered(s, "Bob", "Kathy Glens blocks"), asked(s));
    }

    /** Inbase Discotek: locked as a vampire hunts successfully, for 1 more blood. */
    @Test
    void inbaseDiscotekAddsToAHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 1);
        s.card("Anna", "Inbase Discotek, Frankfurt", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa hunts", "Anna: use Inbase Discotek, Frankfurt");
        assertEquals(1 + 1 + 1, s.c(hector).counters, log(s));
    }

    /** Inveraray: the vampire stores blood on it as an action, up to 3, and bleeds for that much more. */
    @Test
    void inverarayStoresBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        int inv = s.on("Anna", "Inveraray, Scotland", hector);
        s.c(inv).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob");
        assertEquals(30 - 3, s.pool("Bob"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int h2 = t.ready("Anna", "Hector Sosa", 4);
        int i2 = t.on("Anna", "Inveraray, Scotland", h2);
        t.turn("Anna", Phase.MINION).run("Anna: Hector Sosa uses Inveraray, Scotland");
        assertEquals(1, t.c(i2).counters, log(t));
        assertEquals(3, t.c(h2).counters, log(t));
    }

    /** Ignis Fatuus: [chi] the acting minion has -1 stealth for the rest of the turn; [CHI] a bleed against anyone at -1. */
    @Test
    void ignisFatuusTakesStealthAndBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Sosa", 4);
        s.ready("Bob", "Anka, Priestess of Thorns", 4);
        s.hand("Bob", "Ignis Fatuus");
        int hector = ArikaTurboTest.find(s, "Hector Sosa");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: play Ignis Fatuus [chi]");
        assertEquals(-1, s.g.stealth(hector), "for the rest of the turn: " + log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Hector Sosa", 4);
        t.ready("Bob", "Joaquina Amaya", 6);
        t.hand("Bob", "Ignis Fatuus");
        t.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: play Ignis Fatuus [CHI]");
        assertEquals(30, t.pool("Bob"), log(t));
    }

    /** Spiritual Protector: its employer's blocker or blocked minion cannot use equipment in that combat. */
    @Test
    void spiritualProtectorStopsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        s.on("Anna", "Chainsaw", hector);
        int cristofero = s.ready("Bob", "Cristofero Giovanni", 3);
        int sp = s.on("Bob", "Spiritual Protector", cristofero);
        s.c(sp).counters = 1;
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Cristofero Giovanni blocks");
        assertFalse(offered(s, "Anna", "Chainsaw"), asked(s));
    }

    /** Bureaucratic Overload: a political action card costs 1 more blood. */
    @Test
    void bureaucraticOverloadTaxesPolitics() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Arika", 6);
        s.card("Bob", "Bureaucratic Overload", Zone.IN_PLAY);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: Bob", "Anna: Bob", "Anna: Bob",
                "Anna: Anna", "Anna: Kine Resources Contested: 1 vote for");
        assertEquals(4 - 1, s.c(ayelech).counters, log(s));
    }

    /** The Trick of the Danya: 1 blood from a vampire in the prey's uncontrolled region to your pool. */
    @Test
    void trickOfTheDanyaTakesUncontrolledBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 4);
        int kathy = s.uncontrolled("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Trick of the Danya, The");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Trick of the Danya, The [chi]", "Anna: card 1 of Bob's uncontrolled region", "Anna: gain_pool");
        assertEquals(2, s.c(kathy).counters, log(s));
        assertEquals(31, s.pool("Anna"), log(s));
    }

    /** Acquired Ventrue Assets: a blood for each Giovanni, one to a Giovanni each master phase, burned when empty. */
    @Test
    void acquiredVentrueAssetsFeedsGiovanni() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cristofero = s.ready("Anna", "Cristofero Giovanni", 1);
        s.hand("Anna", "Acquired Ventrue Assets");
        s.turn("Anna", Phase.MASTER).run("Anna: play Acquired Ventrue Assets");
        int ava = ArikaTurboTest.find(s, "Acquired Ventrue Assets");
        assertEquals(1, s.c(ava).counters, log(s));
        s.turn("Anna", Phase.MASTER).run("Anna: use Acquired Ventrue Assets", "Anna: Cristofero Giovanni");
        assertEquals(2, s.c(cristofero).counters, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(ava).zone(), log(s));
    }

    /** Riposte [CEL]: from the second round, combat ends and the opposing minion takes 2 unpreventable damage after it. */
    @Test
    void riposteDamagesAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Sosa", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.hand("Bob", "Riposte");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Kathy Glens blocks");
        assertFalse(offered(s, "Bob", "Riposte"), "not in the first round: " + asked(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int tamoszius = t.ready("Anna", "Tamoszius", 4);
        t.ready("Bob", "Kathy Glens", 6);
        t.hand("Anna", "Resist Earth's Grasp");
        t.hand("Bob", "Riposte");
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Anna: pass", "Anna: pass",
                "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press", "Bob: Riposte [cel]");
        // round 2: Riposte ends combat before the hand strike resolves, then 1 unpreventable damage
        int last = t.g.log().indexOf("combat ends");
        assertTrue(last >= 0 && t.g.log().indexOf("Tamoszius takes 1 unpreventable damage") > last, log(t));
    }

    /** Strained Vitae Supply: the basic hunt has no +1 stealth; a Methuselah's master phase action and pool add a counter. */
    @Test
    void strainedVitaeSupply() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 1);
        int svs = s.card("Bob", "Strained Vitae Supply", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Strained Vitae Supply");
        assertEquals(1, s.c(svs).counters, log(s));
        assertEquals(29, s.pool("Anna"), log(s));
        s.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(s, "Anna: Hector Sosa hunts");
        s.pending();
        assertEquals(0, s.g.stealth(hector), log(s));
    }

    /** Fortune Teller: in your minion phase, a look at a random card of your prey's hand. */
    @Test
    void fortuneTellerLooks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 4);
        s.on("Anna", "Fortune Teller", andrei);
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: use Fortune Teller");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("looks at a card (Deflection)")), log(s));
    }

    /** Powerbase: Rome: counters for master phase actions, burned for votes in the polling step of a political action. */
    @Test
    void powerbaseRomeVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Arika", 6);
        int rome = s.card("Anna", "Powerbase: Rome", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Powerbase: Rome");
        assertEquals(1, s.c(rome).counters, log(s));
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: Bob", "Anna: Bob", "Anna: Bob",
                "Anna: Anna", "Anna: use Powerbase: Rome \"1 vote\"", "Anna: Powerbase: Rome: 1 vote for");
        assertEquals(0, s.c(rome).counters, log(s));
        assertTrue(s.g.log().contains("the referendum passes, 1 to 0"), log(s));
    }

    /** Clan Loyalty: a block by a vampire of the same clan fails, unlocked, and that clan can't block the vampire this turn. */
    @Test
    void clanLoyaltyCancelsTheBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lupo", 3);
        int angel = s.ready("Bob", "Angel", 2);
        s.ready("Bob", "Dre, Leader of the Cold Dawn", 3);
        s.hand("Anna", "Clan Loyalty");
        s.turn("Anna", Phase.MINION);
        JyhadLibraryTest.until(s, "Anna: Lupo bleeds Bob");
        JyhadLibraryTest.until(s, "Bob: Angel blocks");
        JyhadLibraryTest.until(s, "Anna: play Clan Loyalty");
        s.asked.clear();
        s.run();
        assertFalse(s.c(angel).locked, log(s));
        assertFalse(offered(s, "Bob", "Dre, Leader of the Cold Dawn blocks"), asked(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Conflict of Interests: a reacting vampire cancels the votes of a vampire of its own clan. */
    @Test
    void conflictOfInterestsCancelsVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anvil", 6);
        s.ready("Bob", "Angel", 2);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Conflict of Interests");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil plays Kine Resources Contested", "Anna: Bob", "Anna: Bob", "Anna: Bob",
                "Anna: Anna", "Anna: Anvil: 1 vote for", "Bob: play Conflict of Interests", "Bob: Anvil");
        assertTrue(s.g.log().contains("Anvil abstains"), log(s));
        assertTrue(s.g.log().contains("the referendum fails, 0 to 0"), log(s));
    }

    /** Forest of Shadows: a Malkavian burns just enough blood to be 1 stealth above the blocker's intercept. */
    @Test
    void forestOfShadowsOutstealths() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aleph = s.ready("Anna", "Aleph", 4);
        s.ready("Bob", "Dorian Strack", 4);
        int forest = s.card("Anna", "Forest of Shadows", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Aleph bleeds Bob", "Bob: Dorian Strack blocks", "Anna: use Forest of Shadows");
        assertEquals(3, s.c(aleph).counters, log(s));
        assertTrue(s.c(forest).locked, log(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Goodnight, Sweet Prince: a Ravnos locks, the top card of a crypt goes to the ash heap, 2 pool for a prince. */
    @Test
    void goodnightSweetPrinceMillsAPrince() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 3);
        int villon = AnarchsTest.put(s, "Bob", 200478, Zone.CRYPT, 0);
        s.hand("Anna", "Goodnight, Sweet Prince");
        s.turn("Anna", Phase.MASTER).run("Anna: play Goodnight, Sweet Prince", "Anna: Andrei Puxon", "Anna: Bob");
        assertTrue(s.c(andrei).locked, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(villon).zone, log(s));
        assertEquals(30, s.pool("Anna"), log(s));
    }

    /** Horrific Countenance: the block is undone and the action can't be blocked any more. */
    @Test
    void horrificCountenanceUnblocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camille = s.ready("Anna", "Camille Devereux, The Raven", 5);
        int angel = s.ready("Bob", "Angel", 2);
        s.ready("Bob", "Lupo", 2);
        s.hand("Anna", "Horrific Countenance");
        s.turn("Anna", Phase.MINION);
        JyhadLibraryTest.until(s, "Anna: Camille Devereux, The Raven bleeds Bob");
        JyhadLibraryTest.until(s, "Bob: Angel blocks");
        JyhadLibraryTest.until(s, "Anna: play Horrific Countenance [pro]");
        s.asked.clear();
        s.run();
        assertFalse(offered(s, "Bob", "Lupo blocks"), asked(s));
        assertFalse(s.c(angel).locked, log(s));
        assertEquals(1, s.c(camille).counters, log(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Judgment: Camarilla Segregation: 1 pool in each unlock phase of a Methuselah with a non-Camarilla vampire. */
    @Test
    void camarillaSegregationTaxes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Emerson Bridges", 8);
        int andrei = s.ready("Bob", "Andrei Puxon", 3);
        s.hand("Anna", "Judgment: Camarilla Segregation");
        s.turn("Anna", Phase.MINION).run("Anna: Emerson Bridges plays Judgment: Camarilla Segregation");
        int card = ArikaTurboTest.find(s, "Judgment: Camarilla Segregation");
        assertEquals(Zone.IN_PLAY, s.c(card).zone, log(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(29, s.pool("Bob"), log(s));
        s.turn("Bob", Phase.MASTER).run("Bob: use Judgment: Camarilla Segregation", "Bob: Andrei Puxon");
        assertEquals(Zone.ASH_HEAP, s.c(andrei).zone, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(card).zone, log(s));
    }

    /** Judgment: Death to the Brujah!: any vampire may enter combat with another's Brujah; once each game. */
    @Test
    void deathToTheBrujahHunts() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Emerson Bridges", 8);
        s.ready("Anna", "Gideon Fontaine", 3);
        AnarchsTest.put(s, "Anna", 200478, Zone.READY, 10);
        s.ready("Bob", "Angel", 2);
        s.hand("Anna", "Judgment: Death to the Brujah!", "Judgment: Death to the Brujah!");
        s.turn("Anna", Phase.MINION).run("Anna: Emerson Bridges plays Judgment: Death to the Brujah!");
        s.asked.clear();
        s.run();
        assertFalse(offered(s, "Anna", "François Villon plays Judgment: Death to the Brujah!"), "once each game: " + asked(s));
        s.run("Anna: Gideon Fontaine uses Judgment: Death to the Brujah!", "Anna: Bob", "Anna: Angel");
        assertTrue(s.g.log().contains("combat: Gideon Fontaine and Angel"), log(s));
    }

    /** The Louvre, Paris: lock it to lock a Toreador; a minion when you control the Prince of Paris. */
    @Test
    void louvreLocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dorian = s.ready("Bob", "Dorian Strack", 4);
        s.ready("Bob", "Lupo", 2);
        s.card("Anna", "Louvre, Paris, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Louvre, Paris, The");
        assertFalse(offered(s, "Anna", "Lupo"), asked(s));
        s.run("Anna: Dorian Strack");
        assertTrue(s.c(dorian).locked, log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        AnarchsTest.put(t, "Anna", 200478, Zone.READY, 10);
        int lupo = t.ready("Bob", "Lupo", 2);
        t.card("Anna", "Louvre, Paris, The", Zone.IN_PLAY);
        t.turn("Anna", Phase.MASTER).run("Anna: use Louvre, Paris, The", "Anna: Lupo");
        assertTrue(t.c(lupo).locked, log(t));
    }

    /** Nosferatu Hosting: a master phase action to look at a vampire in another's uncontrolled region. */
    @Test
    void nosferatuHostingLooks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.uncontrolled("Bob", "Dorian Strack", 0);
        s.card("Anna", "Nosferatu Hosting", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Nosferatu Hosting", "Anna: Bob", "Anna: card 1 of Bob's uncontrolled region");
        assertTrue(s.g.log().contains("Anna looks at a card (Dorian Strack)"), log(s));
        // only Anna saw which it is
        assertTrue(s.g.view(0).log(0).contains("Anna looks at a card (Dorian Strack)"));
        assertTrue(s.g.view(1).log(0).contains("Anna looks at a card"));
        assertTrue(s.g.copy().view(1).log(0).stream().noneMatch(l -> l.contains("Dorian Strack")));
    }

    /** Brothers Grimm: whoever holds it chooses the master card of their own hand that keeps it, not the one who tries to take it. */
    @Test
    void theHolderKeepsBrothersGrimm() {
        Scenario s = Scenario.table("Anna", "Bob");
        int grimm = s.card("Anna", "Brothers Grimm", Zone.IN_PLAY);
        s.hand("Anna", "Nosferatu Hosting", "Fame");
        s.hand("Bob", "Blood Doll");
        s.turn("Bob", Phase.MASTER).run("Bob: use Brothers Grimm", "Bob: Blood Doll", "Anna: discard", "Anna: Fame");
        assertEquals(s.seat("Anna"), s.g.controller(grimm), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Anna discards Fame")), log(s));
    }

    /** Nosferatu Performance Art: a Toreador to torpor, or a Toreador location burned; +1 stealth above capacity 5. */
    @Test
    void performanceArt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int chester = s.ready("Anna", "Chester DuBois", 4);
        int dorian = s.ready("Bob", "Dorian Strack", 4);
        s.hand("Anna", "Nosferatu Performance Art");
        s.turn("Anna", Phase.MINION).run("Anna: Chester DuBois plays Nosferatu Performance Art", "Anna: Bob", "Anna: Dorian Strack");
        assertEquals(Zone.TORPOR, s.c(dorian).zone, log(s));
        assertEquals(2, s.c(chester).counters, log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Chester DuBois", 4);
        int louvre = t.card("Bob", "Louvre, Paris, The", Zone.IN_PLAY);
        t.hand("Anna", "Nosferatu Performance Art");
        t.turn("Anna", Phase.MINION).run("Anna: Chester DuBois plays Nosferatu Performance Art", "Anna: Bob",
                "Anna: Louvre, Paris, The");
        assertEquals(Zone.ASH_HEAP, t.c(louvre).zone, log(t));
    }

    /** Powerbase: Berlin: blood from the bank or from a Ventrue's action; spent for intercept against a political action. */
    @Test
    void powerbaseBerlin() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gideon = s.ready("Anna", "Gideon Fontaine", 3);
        s.ready("Bob", "Anvil", 6);
        int berlin = s.card("Anna", "Powerbase: Berlin", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Powerbase: Berlin");
        assertEquals(1, s.c(berlin).counters, log(s));
        s.turn("Anna", Phase.MINION).run("Anna: Gideon Fontaine uses Powerbase: Berlin");
        assertEquals(2, s.c(berlin).counters, log(s));
        assertEquals(2, s.c(gideon).counters, log(s));
        s.c(gideon).locked = false;
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Bob", Phase.MINION).run("Bob: Anvil plays Kine Resources Contested", "Anna: Gideon Fontaine blocks",
                "Anna: use Powerbase: Berlin \"intercept\"");
        assertEquals(0, s.c(berlin).counters, log(s));
        assertTrue(s.g.log().contains("Anvil is blocked by Gideon Fontaine"), log(s));
    }

    /** Ruins of Villers Abbey: in the first round, 1 blood for each optional maneuver. */
    @Test
    void ruinsOfVillersAbbeyManeuvers() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camille = s.ready("Anna", "Camille Devereux, The Raven", 5);
        s.on("Anna", "Ruins of Villers Abbey, Belgium", camille);
        s.ready("Bob", "Angel", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Camille Devereux, The Raven bleeds Bob", "Bob: Angel blocks",
                "Anna: use Ruins of Villers Abbey, Belgium", "Anna: use Ruins of Villers Abbey, Belgium");
        // 2 blood for two maneuvers, and 1 to Angel's hand strike
        assertEquals(2, s.c(camille).counters, log(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.contains("use Ruins of Villers Abbey")).count(), log(s));
    }

    /** Sacrificial Lamb: your vampire in torpor burned for blood, its equipment taken; not diablerie, so no blood hunt. */
    @Test
    void sacrificialLamb() {
        Scenario s = Scenario.table("Anna", "Bob");
        int didi = s.ready("Anna", "Didi Meyers", 3);
        int emerson = s.torpor("Anna", "Emerson Bridges", 0);
        int magnum = s.on("Anna", ".44 Magnum", emerson);
        s.hand("Anna", "Sacrificial Lamb");
        s.turn("Anna", Phase.MINION).run("Anna: Didi Meyers plays Sacrificial Lamb [obf]", "Anna: Emerson Bridges", "Anna: yes");
        assertEquals(Zone.ASH_HEAP, s.c(emerson).zone, log(s));
        assertEquals(5, s.c(didi).counters, log(s));
        assertEquals(didi, s.c(magnum).host(), log(s));
        assertFalse(s.g.log().contains("blood hunt"), log(s));
    }

    /** Shackles of Enkidu: put on the opponent before range, combat ends; it doesn't unlock and burns 2 blood. */
    @Test
    void shacklesOfEnkidu() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camille = s.ready("Anna", "Camille Devereux, The Raven", 5);
        int shackles = s.on("Anna", "Shackles of Enkidu", camille);
        int angel = s.ready("Bob", "Angel", 2);
        s.ready("Bob", "Lupo", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Camille Devereux, The Raven bleeds Bob", "Bob: Angel blocks",
                "Anna: use Shackles of Enkidu");
        assertEquals(angel, s.c(shackles).host(), log(s));
        assertTrue(s.g.log().contains("combat ends"), log(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertTrue(s.c(angel).locked, log(s));
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(0, s.c(angel).counters, log(s));
    }

    /** Vial of Garou Blood: burned before range for +1 strength and an additional strike, no other equipment. */
    @Test
    void vialOfGarouBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lupo = s.ready("Anna", "Lupo", 2);
        int vial = s.on("Anna", "Vial of Garou Blood", lupo);
        int angel = s.ready("Bob", "Angel", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Lupo bleeds Bob", "Bob: Angel blocks", "Anna: use Vial of Garou Blood");
        assertEquals(Zone.ASH_HEAP, s.c(vial).zone, log(s));
        // a hand strike at strength 2 wounds Angel (1 blood): torpor
        assertEquals(Zone.TORPOR, s.c(angel).zone, log(s));
    }

    /** Goodnight, Sweet Prince on your own crypt (TOM 19960419). */
    @Test
    void goodnightSweetPrinceOnYourOwnCrypt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int villon = AnarchsTest.put(s, "Anna", 200478, Zone.CRYPT, 0);
        s.hand("Anna", "Goodnight, Sweet Prince");
        s.turn("Anna", Phase.MASTER).run("Anna: play Goodnight, Sweet Prince", "Anna: Andrei Puxon", "Anna: Anna");
        assertEquals(Zone.ASH_HEAP, s.c(villon).zone, log(s));
        assertEquals(30, s.pool("Anna"), log(s));
    }

    /** Two Judgment: Camarilla Segregations each cost 1 pool (ANK 20200703-4). */
    @Test
    void camarillaSegregationStacks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Bob", "Andrei Puxon", 3);
        s.card("Anna", "Judgment: Camarilla Segregation", Zone.IN_PLAY);
        s.card("Anna", "Judgment: Camarilla Segregation", Zone.IN_PLAY);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(28, s.pool("Bob"), log(s));
    }

    /** The Louvre, Paris, between two actions of another Methuselah's minion phase (ANK 20210608). */
    @Test
    void louvreInAnotherMinionPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dorian = s.ready("Bob", "Dorian Strack", 4);
        s.card("Anna", "Louvre, Paris, The", Zone.IN_PLAY);
        s.turn("Bob", Phase.MINION);
        JyhadLibraryTest.until(s, "Anna: use Louvre, Paris, The");
        s.run("Anna: Dorian Strack");
        assertTrue(s.c(dorian).locked, log(s));
    }

    /** Sacrificial Lamb on a vampire with a Soul Gem of Etrius: the Gem applies and is not taken (LSJ 19970516). */
    @Test
    void sacrificialLambLeavesTheSoulGem() {
        Scenario s = Scenario.table("Anna", "Bob");
        int didi = s.ready("Anna", "Didi Meyers", 3);
        int emerson = s.torpor("Anna", "Emerson Bridges", 0);
        int gem = s.on("Anna", "Soul Gem of Etrius", emerson);
        s.hand("Anna", "Sacrificial Lamb");
        s.turn("Anna", Phase.MINION).run("Anna: Didi Meyers plays Sacrificial Lamb [obf]", "Anna: Emerson Bridges", "Anna: yes");
        assertEquals(Zone.ASH_HEAP, s.c(emerson).zone, log(s));
        assertNotEquals(didi, s.c(gem).host(), log(s));
    }

    /** Shackles of Enkidu on an ally: it doesn't unlock, but burns no blood (RTR 19971201). */
    @Test
    void shacklesOnAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camille = s.ready("Anna", "Camille Devereux, The Raven", 5);
        int shackles = s.on("Anna", "Shackles of Enkidu", camille);
        int garou = s.ready("Bob", "Renegade Garou", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Camille Devereux, The Raven bleeds Bob", "Bob: Renegade Garou blocks",
                "Anna: use Shackles of Enkidu");
        assertEquals(garou, s.c(shackles).host(), log(s));
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(5, s.c(garou).counters, log(s));
    }

    /** Brujah Debate: the oldest Brujah locks in its Methuselah's master phase; Brujah get +1 strength; a burn action. */
    @Test
    void brujahDebate() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lupo = s.ready("Anna", "Lupo", 2);
        int anvil = s.ready("Bob", "Anvil", 6);
        int angel = s.ready("Bob", "Angel", 2);
        s.card("Anna", "Brujah Debate", Zone.IN_PLAY);
        s.turn("Bob", Phase.MASTER).run("Bob: Anvil");
        assertTrue(s.c(anvil).locked, log(s));
        assertFalse(s.c(angel).locked, log(s));
        assertEquals(2, s.g.strength(angel), log(s));
        assertEquals(2, s.g.strength(lupo), log(s));
    }

    /** The Hunt Club: +1 stealth to diablerise; its vampire casts no votes in the blood hunt called on it. */
    @Test
    void huntClub() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anvil = s.ready("Anna", "Anvil", 3);
        s.on("Anna", "Hunt Club, The", anvil);
        s.torpor("Bob", "Lupo", 1);
        s.ready("Bob", "Angel", 2);
        s.turn("Anna", Phase.MINION);
        JyhadLibraryTest.until(s, "Anna: Anvil diablerises Lupo");
        s.pending();
        assertEquals(1, s.g.stealth(anvil), log(s));
        s.asked.clear();
        s.run();
        assertFalse(offered(s, "Anna", "Anvil: 1 vote"), asked(s));
    }

    /** Sensory Deprivation: on an ally, which doesn't unlock; burned once the acting vampire leaves the ready region. */
    @Test
    void sensoryDeprivation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 4);
        int garou = s.ready("Bob", "Renegade Garou", 3);
        s.c(garou).locked = true;
        s.hand("Anna", "Sensory Deprivation");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Sensory Deprivation [chi]", "Anna: Bob", "Anna: Renegade Garou");
        int card = ArikaTurboTest.find(s, "Sensory Deprivation");
        assertEquals(garou, s.c(card).host(), log(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertTrue(s.c(garou).locked, log(s));
        s.g.sendToTorpor(andrei);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(Zone.ASH_HEAP, s.c(card).zone, log(s));
    }

    /** Shepherd's Innocence [ani]: a card requiring Animalism changes hands, a retainer going on your vampire. */
    @Test
    void shepherdsInnocence() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 3);
        int lupo = s.ready("Bob", "Lupo", 2);
        int wolf = s.on("Bob", "Wolf Companion", lupo);
        s.hand("Anna", "Shepherd's Innocence");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon plays Shepherd's Innocence [ani]", "Anna: Bob", "Anna: Wolf Companion",
                "Anna: Andrei Puxon");
        assertEquals(andrei, s.c(wolf).host(), log(s));
        assertEquals(s.seat("Anna"), s.g.controller(wolf), log(s));
    }

    /** Tara: burns an equipment on a Ravnos, which gains blood equal to its cost. */
    @Test
    void taraBurnsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tara, The Hollow One", 2);
        int andrei = s.ready("Bob", "Andrei Puxon", 1);
        int magnum = s.on("Bob", ".44 Magnum", andrei);
        s.turn("Anna", Phase.MINION).run("Anna: Tara, The Hollow One action: burn equipment", "Anna: Bob", "Anna: .44 Magnum");
        assertEquals(Zone.ASH_HEAP, s.c(magnum).zone, log(s));
        assertEquals(3, s.c(andrei).counters, log(s));
    }

    /** Triole's Revenge: the Ventrue must hunt first, and burns if it hunts at full capacity. */
    @Test
    void triolesRevenge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lupo", 2);
        int gideon = s.ready("Bob", "Gideon Fontaine", 1);
        s.hand("Anna", "Triole's Revenge");
        s.turn("Anna", Phase.MINION).run("Anna: Lupo plays Triole's Revenge", "Anna: Bob", "Anna: Gideon Fontaine");
        int card = ArikaTurboTest.find(s, "Triole's Revenge");
        assertEquals(gideon, s.c(card).host(), log(s));
        s.asked.clear();
        s.c(gideon).counters = 3;
        s.turn("Bob", Phase.MINION).run();
        assertFalse(offered(s, "Bob", "Gideon Fontaine bleeds Anna"), asked(s));
        s.run("Bob: Gideon Fontaine hunts");
        assertEquals(Zone.ASH_HEAP, s.c(gideon).zone, log(s));
    }

    /** Malkavian Derangement: Alternate Personality: a coin each action; tails, it fails, 1 pool burned, the Malkavian locked. */
    @Test
    void alternatePersonality() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aleph = s.ready("Anna", "Aleph", 4);
        s.hand("Anna", "Malkavian Derangement: Alternate Personality");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Derangement: Alternate Personality", "Anna: Aleph");
        s.turn("Anna", Phase.MINION).run("Anna: Aleph bleeds Bob");
        if (s.g.log().contains("the coin comes up tails")) {
            assertEquals(30, s.pool("Bob"), log(s));
            assertTrue(s.c(aleph).locked, log(s));
        } else {
            assertTrue(s.g.log().contains("the coin comes up heads"), log(s));
            assertEquals(29, s.pool("Bob"), log(s));
        }
    }

    /** Ravnos Cache: 1 pool in the master phase for 2 counters, spent on an equipment's cost. */
    @Test
    void ravnosCache() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int cache = s.card("Anna", "Ravnos Cache", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Ravnos Cache \"counters\"");
        assertEquals(2, s.c(cache).counters, log(s));
        assertEquals(29, s.pool("Anna"), log(s));
        s.hand("Anna", ".44 Magnum");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon equips with .44 Magnum", "Anna: use Ravnos Cache \"pay 2\"");
        assertEquals(0, s.c(cache).counters, log(s));
        assertEquals(29, s.pool("Anna"), log(s));
    }

    /** Whispers of the Nictuku: a Nosferatu burns 1 blood to unlock, or stays locked; burned for 1 pool and 4 transfers. */
    @Test
    void whispersOfTheNictuku() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agrippina = s.ready("Anna", "Agrippina", 2);
        int chester = s.ready("Anna", "Chester DuBois", 0);
        s.c(agrippina).locked = true;
        s.c(chester).locked = true;
        int whispers = s.card("Bob", "Whispers of the Nictuku", Zone.IN_PLAY);
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(s.c(agrippina).locked, log(s));
        assertEquals(1, s.c(agrippina).counters, log(s));
        assertTrue(s.c(chester).locked, log(s));
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Whispers of the Nictuku");
        assertEquals(Zone.ASH_HEAP, s.c(whispers).zone, log(s));
        assertEquals(29, s.pool("Anna"), log(s));
    }

    /** Brujah Debate: the Methuselah chooses among Brujah of the same capacity, a locked one too (LSJ 19980224, LSJ 20010508). */
    @Test
    void brujahDebateChoosesAmongTheOldest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angel = s.ready("Bob", "Angel", 2);
        s.ready("Bob", "Lupo", 2);
        s.c(angel).locked = true;
        s.card("Anna", "Brujah Debate", Zone.IN_PLAY);
        s.turn("Bob", Phase.MASTER).run("Bob: Angel");
        assertTrue(offered(s, "Bob", "Lupo"), asked(s));
        assertTrue(s.c(angel).locked, log(s));
    }

    /** Shepherd's Innocence [ANI]: every card requiring Animalism, your own on an ally moved to your vampire too. */
    @Test
    void shepherdsInnocenceTakesThemAll() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 4);
        int garou = s.ready("Anna", "Renegade Garou", 3);
        int mine = s.on("Anna", "Wolf Companion", garou);
        int lupo = s.ready("Bob", "Lupo", 2);
        int theirs = s.on("Bob", "Wolf Companion", lupo);
        s.hand("Anna", "Shepherd's Innocence");
        s.turn("Anna", Phase.MINION).run("Anna: Gitane St. Claire plays Shepherd's Innocence [ANI]", "Anna: Gitane St. Claire",
                "Anna: Gitane St. Claire");
        assertEquals(gitane, s.c(mine).host(), log(s));
        assertEquals(gitane, s.c(theirs).host(), log(s));
    }

    /** Triole's Revenge: a blocked hunt at full capacity burns nothing (TOM 19951212-3). */
    @Test
    void triolesRevengeBlockedHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dieter = s.ready("Anna", "Dieter Kleist", 2);
        s.on("Anna", "Bowl of Convergence", dieter);
        int gideon = s.ready("Bob", "Gideon Fontaine", 3);
        s.on("Anna", "Triole's Revenge", gideon);
        s.turn("Bob", Phase.MINION).run("Bob: Gideon Fontaine hunts", "Anna: Dieter Kleist blocks");
        assertTrue(s.g.log().contains("Gideon Fontaine is blocked by Dieter Kleist"), log(s));
        assertEquals(Zone.READY, s.c(gideon).zone, log(s));
    }

    /** Giovanni Acceptance: once it passes, each Giovanni's controller may make it Camarilla, and each Giovanni entering play. */
    @Test
    void giovanniAcceptance() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gideon Fontaine", 3);
        int cristofero = s.ready("Bob", "Cristofero Giovanni", 3);
        int francesca = s.uncontrolled("Bob", "Francesca Giovanni", 4);
        s.hand("Anna", "Giovanni Acceptance");
        s.turn("Anna", Phase.MINION).run("Anna: Gideon Fontaine plays Giovanni Acceptance", "Anna: Giovanni Acceptance: 1 vote for",
                "Bob: yes");
        assertEquals("Camarilla", s.g.sect(cristofero), log(s));
        s.g.move(francesca, Zone.READY, s.seat("Bob"));
        s.turn("Bob", Phase.MASTER).run("Bob: yes");
        assertEquals("Camarilla", s.g.sect(francesca), log(s));
    }

    /** Vial of Elder Vitae: burned for +1 level of any Discipline until its controller's next unlock phase. */
    @Test
    void vialOfElderVitae() {
        Scenario s = Scenario.table("Anna", "Bob");
        int walter = s.ready("Anna", "Sir Walter Nash", 3);
        int vial = s.on("Anna", "Vial of Elder Vitae", walter);
        com.github.enerccio.vtes.cards.DisciplineLevel aus = new com.github.enerccio.vtes.cards.DisciplineLevel(
                com.github.enerccio.vtes.cards.Discipline.AUSPEX, false);
        s.turn("Anna", Phase.MINION).run("Anna: use Vial of Elder Vitae", "Anna: AUS");
        assertEquals(Zone.ASH_HEAP, s.c(vial).zone, log(s));
        assertTrue(s.g.has(walter, aus), log(s));
        assertFalse(offered(s, "Anna", "DOM"), "not one he has at superior: " + asked(s));
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(s.g.has(walter, aus), log(s));
    }

    /** The Treatment: only on a prince who bled you since your last turn; 1 damage each time he unlocks. */
    @Test
    void theTreatment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int walter = s.ready("Bob", "Sir Walter Nash", 3);
        int timothy = s.ready("Bob", "Timothy Crowley", 3);
        s.ready("Anna", "Andrei Puxon", 1);
        s.hand("Anna", "Treatment, The");
        s.turn("Bob", Phase.MINION).run("Bob: Sir Walter Nash bleeds Anna");
        assertEquals(29, s.pool("Anna"), log(s));
        s.turn("Anna", Phase.MASTER).run("Anna: play Treatment, The", "Anna: Sir Walter Nash");
        assertFalse(offered(s, "Anna", "Timothy Crowley"), "only a prince who bled Anna: " + asked(s));
        int card = ArikaTurboTest.find(s, "Treatment, The");
        assertEquals(walter, s.c(card).host(), log(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertFalse(s.c(walter).locked, log(s));
        assertEquals(2, s.c(walter).counters, log(s));
        assertEquals(3, s.c(timothy).counters, log(s));
        s.turn("Bob", Phase.MINION).run("Bob: Sir Walter Nash burns Treatment, The");
        assertEquals(Zone.ASH_HEAP, s.c(card).zone, log(s));
    }

    /** Tremere Convocation: basic Thaumaturgy plays a Thaumaturgy combat card at superior; a Malkavian burns it at -1 stealth. */
    @Test
    void tremereConvocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sir Walter Nash", 3);
        s.ready("Bob", "Roreca Quaid", 2);
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Sir Walter Nash bleeds Bob", "Bob: Roreca Quaid blocks");
        assertFalse(offered(s, "Bob", "strike with Theft of Vitae [THA]"), asked(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Sir Walter Nash", 3);
        int roreca = t.ready("Bob", "Roreca Quaid", 2);
        t.card("Bob", "Tremere Convocation", Zone.IN_PLAY);
        t.hand("Bob", "Theft of Vitae");
        t.turn("Anna", Phase.MINION).run("Anna: Sir Walter Nash bleeds Bob", "Bob: Roreca Quaid blocks",
                "Bob: strike with Theft of Vitae [THA]");
        assertTrue(t.g.log().contains("Roreca Quaid steals 2 from Sir Walter Nash"), log(t));
        assertEquals(Zone.READY, t.c(roreca).zone, log(t));
        Scenario u = Scenario.table("Anna", "Bob");
        AnarchsTest.put(u, "Anna", 200517, Zone.READY, 3);
        int card = u.card("Bob", "Tremere Convocation", Zone.IN_PLAY);
        u.turn("Anna", Phase.MINION).run("Anna: Gilbert Duane burns Tremere Convocation");
        assertEquals(Zone.ASH_HEAP, u.c(card).zone, log(u));
    }

    /** Compel the Spirit: an ally or retainer burned from play since your last turn, back to hand or into play (G00010). */
    @Test
    void compelTheSpirit() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cristofero = s.ready("Anna", "Cristofero Giovanni", 3);
        int garou = s.ready("Anna", "Renegade Garou", 3);
        s.card("Anna", "Ghoul Retainer", Zone.ASH_HEAP);
        s.g.burn(garou);
        s.hand("Anna", "Compel the Spirit");
        s.turn("Anna", Phase.MINION).run("Anna: Cristofero Giovanni plays Compel the Spirit [nec]", "Anna: Renegade Garou");
        assertFalse(offered(s, "Anna", "Ghoul Retainer"), "not burned from play since Anna's last turn: " + asked(s));
        assertEquals(Zone.HAND, s.c(garou).zone, log(s));
        assertEquals(2, s.c(cristofero).counters, log(s));
    }

    /** Compel the Spirit [NEC]: a retainer back on the acting minion with its starting life, no cost paid. */
    @Test
    void compelTheSpiritRetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 3);
        int wolf = s.on("Anna", "Wolf Companion", rudolfo);
        s.g.burn(wolf);
        s.hand("Anna", "Compel the Spirit");
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni plays Compel the Spirit [NEC]", "Anna: Wolf Companion");
        assertEquals(rudolfo, s.c(wolf).host(), log(s));
        assertEquals(30, s.pool("Anna"), log(s));
    }

    /** Veiled Sight [CHI]: the hunt's +1 stealth goes to 0, the block succeeds, and the blocker steals 1 blood as its strike. */
    @Test
    void veiledSight() {
        Scenario s = Scenario.table("Anna", "Bob");
        int walter = s.ready("Anna", "Sir Walter Nash", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 3);
        s.hand("Bob", "Veiled Sight");
        s.turn("Anna", Phase.MINION).run("Anna: Sir Walter Nash hunts", "Bob: Salbatore Bokkengro blocks",
                "Bob: play Veiled Sight [CHI] with Salbatore Bokkengro", "Bob: Veiled Sight: steal");
        assertTrue(s.g.log().contains("Sir Walter Nash is blocked by Salbatore Bokkengro"), log(s));
        assertTrue(s.g.log().contains("Salbatore Bokkengro steals 1 from Sir Walter Nash"), log(s));
        assertEquals(1, s.c(salbatore).counters, "3 - 2 for the card + 1 stolen - 1 to mend the hand strike: " + log(s));
        assertEquals(2, s.c(walter).counters, log(s));
    }

    /** Legacy of Power: a prince outside the combat locks, the combat ends, and both vampires go to torpor. */
    @Test
    void legacyOfPower() {
        Scenario s = Scenario.table("Anna", "Bob");
        int walter = s.ready("Anna", "Sir Walter Nash", 4);
        int timothy = s.ready("Anna", "Timothy Crowley", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 3);
        s.hand("Anna", "Legacy of Power");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Anna: play Legacy of Power with Sir Walter Nash");
        assertTrue(s.c(walter).locked, log(s));
        assertEquals(1, s.c(walter).counters, log(s));
        assertEquals(Zone.TORPOR, s.c(timothy).zone, log(s));
        assertEquals(Zone.TORPOR, s.c(salbatore).zone, log(s));
    }

    /** Legacy of Power against an ally: only your vampire goes to torpor (RTR 19960112). */
    @Test
    void legacyOfPowerAgainstAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sir Walter Nash", 4);
        int timothy = s.ready("Anna", "Timothy Crowley", 3);
        int garou = s.ready("Bob", "Renegade Garou", 3);
        s.hand("Anna", "Legacy of Power");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Renegade Garou blocks",
                "Anna: play Legacy of Power with Sir Walter Nash");
        assertEquals(Zone.TORPOR, s.c(timothy).zone, log(s));
        assertEquals(Zone.READY, s.c(garou).zone, log(s));
    }

    /** Kindred Coercion [DOM]: X = 1, the caller's prince's votes go against; it fails. */
    @Test
    void kindredCoercion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        int walter = s.ready("Bob", "Sir Walter Nash", 4);
        s.hand("Anna", "Giovanni Acceptance");
        s.hand("Bob", "Kindred Coercion");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley plays Giovanni Acceptance",
                "Anna: Timothy Crowley: 2 votes for", "Anna: Giovanni Acceptance: 1 vote for",
                "Bob: play Kindred Coercion [DOM] with Sir Walter Nash (X = 1)", "Bob: Timothy Crowley", "Bob: votes against",
                "Bob: Sir Walter Nash: 2 votes against");
        assertTrue(s.g.log().contains("Timothy Crowley's votes now go against"), log(s));
        assertEquals(3, s.c(walter).counters, log(s));
        assertTrue(s.g.log().contains("the referendum fails, 1 to 4"), log(s));
    }

    /** Kindred Coercion [dom]: a vampire that hasn't voted is kept from voting (RTR 19991001). */
    @Test
    void kindredCoercionBeforeVoting() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        s.ready("Bob", "Sir Walter Nash", 4);
        s.hand("Anna", "Giovanni Acceptance");
        s.hand("Bob", "Kindred Coercion");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley plays Giovanni Acceptance",
                "Anna: Giovanni Acceptance: 1 vote for",
                "Bob: play Kindred Coercion [dom] with Sir Walter Nash (X = 1)", "Bob: Timothy Crowley");
        assertTrue(s.g.log().contains("Timothy Crowley abstains"), log(s));
        assertTrue(s.g.log().contains("the referendum passes, 1 to 0"), "his 2 votes never cast: " + log(s));
    }

    /** Horrid Reality [chi]: the first weapon of the library, past other equipment, equipped free and burned after combat. */
    @Test
    void horridReality() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 4);
        s.library("Bob", "Kevlar Vest", ".44 Magnum", "Kevlar Vest");
        s.hand("Bob", "Horrid Reality");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Bob: play Horrid Reality [chi] with Salbatore Bokkengro");
        int magnum = ArikaTurboTest.find(s, ".44 Magnum");
        assertEquals(Zone.ASH_HEAP, s.c(magnum).zone, "burned at the end of combat: " + log(s));
        assertEquals(30, s.pool("Bob"), "its 2 pool not paid: " + log(s));
        assertEquals(1, s.c(salbatore).counters, "4 - 2 for the card - 1 to mend the hand strike: " + log(s));
    }

    /** Anathema: the vampire's last blood lost in combat burns it, the opposing minion's Methuselah gaining its capacity. */
    @Test
    void anathema() {
        Scenario s = Scenario.table("Anna", "Bob");
        int timothy = s.ready("Anna", "Timothy Crowley", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 1);
        s.hand("Anna", "Anathema");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley plays Anathema", "Anna: Salbatore Bokkengro",
                "Anna: Timothy Crowley: 2 votes for");
        int card = ArikaTurboTest.find(s, "Anathema");
        assertEquals(salbatore, s.c(card).host(), log(s));
        s.c(timothy).locked = false;
        s.turn("Bob", Phase.MINION).run("Bob: Salbatore Bokkengro bleeds Anna", "Anna: Timothy Crowley blocks");
        assertEquals(Zone.ASH_HEAP, s.c(salbatore).zone, log(s));
        assertEquals(30 + 4, s.pool("Anna"), "the 1 pool bled back and Salbatore's capacity 4: " + log(s));
    }

    /** Anathema: a vampire that enters combat with no blood has lost none (RTR 19980623). */
    @Test
    void anathemaNeedsALoss() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 0);
        s.on("Anna", "Anathema", salbatore);
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Salbatore Bokkengro blocks");
        assertEquals(Zone.TORPOR, s.c(salbatore).zone, "wounded by the hand strike, not burned: " + log(s));
    }

    /** Soul Stealing [nec]: after diablerising the prey's vampire, before the blood hunt, half its capacity in blood. */
    @Test
    void soulStealingAfterDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cristofero = s.ready("Anna", "Cristofero Giovanni", 1);
        int salbatore = s.torpor("Bob", "Salbatore Bokkengro", 0);
        s.hand("Anna", "Soul Stealing");
        s.turn("Anna", Phase.MINION).run("Anna: Cristofero Giovanni diablerises Salbatore Bokkengro",
                "Anna: play Soul Stealing [nec] with Cristofero Giovanni");
        assertEquals(Zone.ASH_HEAP, s.c(salbatore).zone, log(s));
        assertEquals(3, s.c(cristofero).counters, "1 + 4 / 2: " + log(s));
        int line = s.g.log().indexOf("Anna: play Soul Stealing [nec] with Cristofero Giovanni");
        assertTrue(line >= 0 && line < s.g.log().indexOf("referendum: blood hunt on Cristofero Giovanni"), "before the blood hunt: " + log(s));
    }

    /** Soul Stealing [NEC]: a vampire burned in combat was burned by its opponent (LSJ 20090922). */
    @Test
    void soulStealingInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 1);
        s.on("Anna", "Flamethrower", rudolfo);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 0);
        s.hand("Anna", "Soul Stealing");
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Anna: play Soul Stealing [NEC] with Rudolfo Giovanni");
        assertEquals(Zone.ASH_HEAP, s.c(salbatore).zone, log(s));
        assertEquals(2, s.c(rudolfo).counters, "1 - 1 to mend the hand strike + 4 / 2: " + log(s));
    }

    /** Pere Lachaise: any vampire of your ash heap goes on it face down and out of play (LSJ 20040812). */
    @Test
    void pereLachaise() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sir Walter Nash", 3);
        int salbatore = s.card("Anna", "Salbatore Bokkengro", Zone.ASH_HEAP);
        s.hand("Anna", "Père Lachaise, France");
        s.turn("Anna", Phase.MASTER).run("Anna: play Père Lachaise, France", "Anna: yes", "Anna: Salbatore Bokkengro");
        assertEquals(Zone.STORED, s.c(salbatore).zone, log(s));
    }

    /** Pere Lachaise: a master phase action adds 1 blood; at capacity the vampire comes in as the master phase ends. */
    @Test
    void pereLachaiseBringsTheVampireIn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sir Walter Nash", 3);
        int lachaise = s.card("Anna", "Père Lachaise, France", Zone.IN_PLAY);
        int salbatore = s.card("Anna", "Salbatore Bokkengro", Zone.ASH_HEAP);
        s.g.store(salbatore, lachaise);
        s.c(salbatore).counters = 3;
        s.turn("Anna", Phase.MASTER).run("Anna: use Père Lachaise, France \"blood\"");
        assertEquals(Zone.READY, s.c(salbatore).zone, log(s));
        assertEquals(4, s.c(salbatore).counters, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(lachaise).zone, log(s));
    }

    /** Pere Lachaise: any minion burns it as a (D) action, the vampire on it to the ash heap. */
    @Test
    void pereLachaiseBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lachaise = s.card("Anna", "Père Lachaise, France", Zone.IN_PLAY);
        int salbatore = s.card("Anna", "Salbatore Bokkengro", Zone.ASH_HEAP);
        s.g.store(salbatore, lachaise);
        s.c(salbatore).counters = 2;
        s.ready("Bob", "Timothy Crowley", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Timothy Crowley burns Père Lachaise, France");
        assertEquals(Zone.ASH_HEAP, s.c(salbatore).zone, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(lachaise).zone, log(s));
    }

    /** Anathema: a diablerie is not a loss of blood in combat (LSJ 20021122-2). */
    @Test
    void anathemaNotOnDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cristofero Giovanni", 1);
        int salbatore = s.torpor("Bob", "Salbatore Bokkengro", 2);
        s.on("Anna", "Anathema", salbatore);
        s.turn("Anna", Phase.MINION).run("Anna: Cristofero Giovanni diablerises Salbatore Bokkengro");
        assertEquals(Zone.ASH_HEAP, s.c(salbatore).zone, log(s));
        assertEquals(30, s.pool("Anna"), "no pool from Anathema: " + log(s));
    }

    /** Anathema: a vampire burned by aggravated damage at damage resolution is not burned by it (LSJ 20021120). */
    @Test
    void anathemaNotOnAggravatedBurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 3);
        s.on("Anna", "Flamethrower", rudolfo);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 1);
        s.on("Anna", "Anathema", salbatore);
        s.hand("Anna", "Target Vitals");
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Anna: play Target Vitals with Rudolfo Giovanni");
        assertTrue(s.g.log().contains("Salbatore Bokkengro is burned by aggravated damage"), "4 aggravated on 1 blood: " + log(s));
        assertEquals(30, s.pool("Anna"), "no pool from Anathema: " + log(s));
    }

    /** Two Anathemas: the first burns the vampire, the second goes with it (LSJ 20021117). */
    @Test
    void anathemaTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 1);
        int first = s.on("Anna", "Anathema", salbatore);
        int second = s.on("Anna", "Anathema", salbatore);
        assertEquals(s.g.controller(salbatore), s.g.controller(first), "controlled by the bearer's controller (PIB 20121028)");
        s.turn("Bob", Phase.MINION).run("Bob: Salbatore Bokkengro bleeds Anna", "Anna: Timothy Crowley blocks");
        assertEquals(Zone.ASH_HEAP, s.c(salbatore).zone, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(second).zone, log(s));
        assertEquals(30 + 4, s.pool("Anna"), "one capacity, not two: " + log(s));
    }

    /** Horrid Reality with no weapon in the library: the cost is paid (TOM 19951212-1). */
    @Test
    void horridRealityNoWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 4);
        s.library("Bob", "Kevlar Vest", "Kevlar Vest");
        s.hand("Bob", "Horrid Reality");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Bob: play Horrid Reality [chi] with Salbatore Bokkengro");
        assertEquals(1, s.c(salbatore).counters, "4 - 2 for the card - 1 to mend the hand strike: " + log(s));
    }

    /** The Treatment on a prince in torpor with no blood does nothing (TOM 19960423). */
    @Test
    void theTreatmentInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int walter = s.torpor("Bob", "Sir Walter Nash", 0);
        s.c(walter).locked = true;
        s.on("Anna", "Treatment, The", walter);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(Zone.TORPOR, s.c(walter).zone, log(s));
        assertEquals(0, s.c(walter).counters, log(s));
    }
}
