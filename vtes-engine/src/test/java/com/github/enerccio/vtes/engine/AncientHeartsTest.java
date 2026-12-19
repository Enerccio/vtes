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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ancient Hearts (1996), ported card by card: its crypt first (the Assamites, the Followers of Set and the Camarilla of the
 * Middle East), each kernel piece it brought with a scenario.
 */
class AncientHeartsTest {

    static List<Card> ah(boolean crypt) {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("AH") && (c instanceof Card.Crypt) == crypt).toList();
    }

    static List<String> problems(List<Card> cards) {
        List<String> problems = new ArrayList<>();
        for (Card c : cards) {
            var p = Scenario.REGISTRY.find(c.id());
            if (p.isEmpty()) {
                problems.add(c.name() + ": no script");
            } else {
                RunnableCardsTest.missing(p.get()).forEach(m -> problems.add(c.name() + ": " + m));
            }
        }
        return problems;
    }

    @Test
    void everyAhVampireRuns() {
        List<Card> crypt = ah(true);
        assertEquals(55, crypt.size());
        assertEquals(List.of(), problems(crypt));
    }

    /** Not yet: Illusions of the Kindred (a crypt card brought into a queued combat, with no contest). */
    static final List<String> WAITING = List.of("Illusions of the Kindred");

    @Test
    void everyAhLibraryCardRuns() {
        List<Card> library = ah(false).stream().filter(c -> !WAITING.contains(c.name())).toList();
        assertEquals(123, library.size());
        assertEquals(List.of(), problems(library));
    }

    /** Blood cursed (Rulebook glossary, p. 41): the vampire cannot commit diablerie. */
    @Test
    void bloodCursedCannotDiablerise() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abd al-Rashid", 3);
        s.torpor("Bob", "Brachah", 2);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.pending().options().toString().contains("diablerises"), s.pending().options().toString());
        assertTrue(s.pending().options().toString().contains("Abd al-Rashid bleeds"), s.pending().options().toString());
    }

    /** Kalinda bleeds at +1 bleed and +1 stealth for 2 blood. */
    @Test
    void kalindaBleeds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kalinda = AnarchsTest.put(s, "Anna", 200745, Zone.READY, 3);
        s.turn("Anna", Phase.MINION).run("Anna: Kalinda action: bleed", "Anna: Bob");
        assertEquals(28, s.pool("Bob"), log(s) + asked(s));
        assertEquals(1, s.c(kalinda).counters, log(s));
    }

    /** Spiridonas: X+2 blood for +X bleed, once each turn. */
    @Test
    void spiridonasBurnsXPlusTwo() {
        Scenario s = Scenario.table("Anna", "Bob");
        int spiridonas = s.ready("Anna", "Spiridonas", 9);
        s.turn("Anna", Phase.MINION).run("Anna: Spiridonas bleeds Bob", "Anna: use Spiridonas \"+2 bleed\"");
        assertEquals(27, s.pool("Bob"), log(s));
        assertEquals(5, s.c(spiridonas).counters, log(s));
        assertEquals(1, s.g.log().stream().filter(l -> l.contains("bleed\"")).count() + 0, log(s));
    }

    /** Julius is burned when he goes to torpor. */
    @Test
    void juliusBurnsInsteadOfTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Akram", 4);
        int julius = s.ready("Bob", "Julius", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Akram bleeds Bob", "Bob: Julius blocks");
        assertEquals(Zone.ASH_HEAP, s.c(julius).zone, log(s));
    }

    /** Contract: the chosen Assamite enters combat with the minion as a +1 stealth (D) action; not on Iliana. */
    @Test
    void contract() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 200745, Zone.READY, 3);
        int brachah = s.ready("Bob", "Brachah", 3);
        s.ready("Bob", "Iliana", 3);
        s.hand("Anna", "Contract");
        s.turn("Anna", Phase.MASTER).run("Anna: play Contract", "Anna: Kalinda", "Anna: Brachah");
        assertFalse(offered(s, "Anna", "Iliana"), "contracts cannot be placed on Iliana: " + asked(s));
        int contract = ArikaTurboTest.find(s, "Contract");
        assertEquals(brachah, s.c(contract).host(), log(s));
        s.turn("Anna", Phase.MINION).run("Anna: Kalinda others Contract", "Anna: Bob");
        assertTrue(s.g.log().contains("combat: Kalinda and Brachah"), log(s));
    }

    /** Husamettin: after he burns a vampire with a contract on them, a master Discipline card from the library on him. */
    @Test
    void husamettinAfterAContract() {
        Scenario s = Scenario.table("Anna", "Bob");
        int husamettin = s.ready("Anna", "Husamettin", 4);
        s.on("Anna", "Flamethrower", husamettin);
        s.hand("Anna", "Target Vitals");
        s.library("Anna", "Kevlar Vest", "Auspex");
        int brachah = s.ready("Bob", "Brachah", 1);
        int contract = s.on("Anna", "Contract", brachah);
        s.g.card(contract).marked = husamettin;
        s.turn("Anna", Phase.MINION).run("Anna: Husamettin others Contract", "Anna: Bob", "Anna: Flamethrower: 2R aggravated damage",
                "Anna: play Target Vitals with Husamettin", "Anna: yes", "Anna: Auspex");
        assertEquals(Zone.ASH_HEAP, s.c(brachah).zone, log(s));
        int auspex = ArikaTurboTest.find(s, "Auspex");
        assertEquals(husamettin, s.c(auspex).host(), log(s));
    }

    /** Makarios: a seduction counter on the prey's Ventrue, who then cannot block him and may burn it as an action. */
    @Test
    void makariosSeduces() {
        Scenario s = Scenario.table("Anna", "Bob");
        int makarios = s.ready("Anna", "Makarios, The Seducer", 8);
        int itzahk = s.ready("Bob", "Itzahk Levine", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Makarios, The Seducer action: seduce", "Anna: Bob", "Anna: Itzahk Levine");
        assertEquals(1, s.c(itzahk).kinds.getOrDefault("seduction", 0), log(s));
        s.c(makarios).locked = false;
        s.c(makarios).actedTurn = -1;
        s.asked.clear();
        s.turn("Anna", Phase.MINION).run("Anna: Makarios, The Seducer bleeds Bob");
        assertFalse(offered(s, "Bob", "Itzahk Levine blocks"), asked(s));
        s.turn("Bob", Phase.MINION).run("Bob: Itzahk Levine others Makarios, The Seducer");
        assertEquals(0, s.c(itzahk).kinds.getOrDefault("seduction", 0), log(s));
    }

    /** Muaziz: no blood hunt on her diablerie. */
    @Test
    void muazizNoBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Muaziz, Archon of Ulugh Beg", 3);
        int brachah = s.torpor("Bob", "Brachah", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Muaziz, Archon of Ulugh Beg diablerises Brachah");
        assertEquals(Zone.ASH_HEAP, s.c(brachah).zone, log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("referendum: blood hunt")), log(s));
    }

    /** Patrizia Giovanni employs a retainer from the ash heap, its cost +1 blood. */
    @Test
    void patriziaEmploysFromTheAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        int patrizia = s.ready("Anna", "Patrizia Giovanni, Collector of Secrets", 4);
        int servant = s.card("Anna", "Faithful Servant", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Patrizia Giovanni, Collector of Secrets action: employ from the ash heap",
                "Anna: Faithful Servant");
        assertEquals(patrizia, s.c(servant).host(), log(s));
        assertEquals(1, s.c(patrizia).counters, "4 - 2 - 1: " + log(s));
    }

    /** Damaskenos: as he becomes the Prince of Cairo, each ready Follower of Set burns 1 blood. */
    @Test
    void damaskenosBecomesPrinceOfCairo() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Damaskenos, Herald of Leandro", 4);
        int lalitha = s.ready("Bob", "Lalitha", 2);
        s.hand("Anna", "Praxis Seizure: Cairo");
        s.turn("Anna", Phase.MINION).run("Anna: Damaskenos, Herald of Leandro plays Praxis Seizure: Cairo",
                "Anna: Praxis Seizure: Cairo: 1 vote for");
        assertEquals(1, s.c(lalitha).counters, log(s));
    }

    /** Kemintiri: another Methuselah's Ventrue enters combat with her as a (D) action. */
    @Test
    void aVentrueEntersCombatWithKemintiri() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kemintiri", 4);
        s.ready("Bob", "Itzahk Levine", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Itzahk Levine others Kemintiri", "Bob: Anna");
        assertTrue(s.g.log().contains("combat: Itzahk Levine and Kemintiri"), log(s) + asked(s));
    }

    /** Rafaele Giovanni bleeds his predator. */
    @Test
    void rafaeleBleedsThePredator() {
        Scenario s = Scenario.table("Anna", "Bob", "Cyd");
        s.ready("Anna", "Rafaele Giovanni", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Rafaele Giovanni action: bleed your predator", "Anna: Cyd");
        assertEquals(28, s.pool("Cyd"), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Nakova: burned in combat, the opposing minion takes 4 unpreventable damage. */
    @Test
    void nakovaBurnedInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int husamettin = s.ready("Anna", "Husamettin", 3);
        s.on("Anna", "Flamethrower", husamettin);
        s.hand("Anna", "Target Vitals");
        int nakova = s.ready("Bob", "Nakova, Advocate of Golconda", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Husamettin bleeds Bob", "Bob: Nakova, Advocate of Golconda blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Anna: play Target Vitals with Husamettin");
        assertEquals(Zone.ASH_HEAP, s.c(nakova).zone, log(s));
        assertEquals(Zone.TORPOR, s.c(husamettin).zone, "3 blood against 4 damage: " + log(s));
    }

    /** Watenda cancels a combat card the opposing minion plays, for blood equal to its cost (ANK 20221021: in his combat). */
    @Test
    void watendaCancelsACombatCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int husamettin = s.ready("Anna", "Husamettin", 4);
        s.on("Anna", "Flamethrower", husamettin);
        s.hand("Anna", "Target Vitals");
        s.ready("Bob", "Watenda", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Husamettin bleeds Bob", "Bob: Watenda blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Anna: play Target Vitals with Husamettin", "Bob: use Watenda \"cancel\"");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Target Vitals") && l.contains("cancel")), log(s));
        assertFalse(s.g.log().contains("Husamettin's aim: +2 damage"), log(s));
    }

    /** Akram: once each turn, 1 blood to begin another combat with the opposing minion (RTR 20020501: a queued combat). */
    @Test
    void akramBeginsAnotherCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int akram = s.ready("Anna", "Akram", 4);
        s.ready("Bob", "Itzahk Levine", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Akram bleeds Bob", "Bob: Itzahk Levine blocks", "Anna: use Akram \"another combat\"");
        assertEquals(2, s.g.log().stream().filter(l -> l.equals("combat: Akram and Itzahk Levine")).count(), log(s));
        assertEquals(1, s.c(akram).counters, "4 - 1 - 1 mended - 1 mended: " + log(s));
    }

    // ---- the library ---------------------------------------------------------------------------------------------------

    /** Absolution of the Diabolist: another Methuselah with a ready Inner Circle member cancels the passed blood hunt. */
    @Test
    void absolutionCancelsTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob", "Charlie");
        int adrino = s.ready("Anna", "Adrino Manauara", 3);
        s.torpor("Bob", "Crystal Lynn", 2);
        s.ready("Charlie", "Arika", 11);
        int absolution = s.card("Charlie", "Absolution of the Diabolist", Zone.HAND);
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Adrino Manauara diablerises Crystal Lynn",
                "Bob: burn the Edge: 1 vote for", "Charlie: play Absolution of the Diabolist");
        assertEquals(Zone.READY, s.c(adrino).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(absolution).zone(), log(s));
        assertTrue(log(s).contains("the blood hunt is cancelled"), log(s));
    }

    /** Clan Impersonation: the vampire is of the chosen clan, its sect unchanged (RTR 20201130); burned, its own again. */
    @Test
    void clanImpersonation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int itzahk = s.ready("Anna", "Itzahk Levine", 3);
        s.card("Anna", "Clan Impersonation", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Itzahk Levine plays Clan Impersonation", "Anna: Tremere");
        assertEquals(List.of("Tremere"), s.g.clans(itzahk), log(s));
        assertEquals("Camarilla", s.g.sect(itzahk), log(s));
    }

    /** Revelation of the Sire: the younger Caitiff takes the acting vampire's clan, keeps its sect, and +1 capacity. */
    @Test
    void revelationOfTheSire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Khalil Anvari", 3);
        int julius = s.ready("Anna", "Julius", 1);
        s.card("Anna", "Revelation of the Sire", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Khalil Anvari plays Revelation of the Sire", "Anna: Julius");
        assertEquals(List.of("Ministry"), s.g.clans(julius), log(s));
        assertEquals("Camarilla", s.g.sect(julius), log(s));
        assertEquals(2, s.g.capacity(julius), log(s));
    }

    /** Writ of Acceptance: its bearer is Camarilla, its clan its own. */
    @Test
    void writOfAcceptance() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hadrian = s.ready("Anna", "Hadrian Garrick", 3);
        s.card("Anna", "Writ of Acceptance", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Hadrian Garrick equips with Writ of Acceptance");
        assertEquals("Camarilla", s.g.sect(hadrian), log(s));
        assertEquals(List.of("Ministry"), s.g.clans(hadrian), log(s));
    }

    /** Anachronism burns the vampire's ranged weapons (LSJ 20060825) and keeps it from having any. */
    @Test
    void anachronismBurnsRangedWeapons() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Itzahk Levine", 3);
        int bindusara = s.ready("Bob", "Bindusara, Historian of the Kindred", 3);
        int magnum = s.on("Bob", ".44 Magnum", bindusara);
        s.card("Anna", "Anachronism", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Anachronism", "Anna: Bindusara, Historian of the Kindred");
        assertEquals(Zone.ASH_HEAP, s.c(magnum).zone(), log(s));
        assertFalse(Rearrange.mayHold(s.g, magnum, bindusara), log(s));
    }

    /** The Realm of the Black Sun: when your prey gains pool in their master phase, you may gain 1 pool. */
    @Test
    void realmOfTheBlackSun() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Khalil Anvari", 3);
        s.ready("Bob", "Itzahk Levine", 3);
        s.card("Anna", "Realm of the Black Sun, The", Zone.IN_PLAY);
        s.card("Bob", "Ascendance", Zone.HAND);
        s.turn("Bob", Phase.MASTER).run("Bob: play Ascendance", "Anna: yes");
        assertEquals(31, s.pool("Bob"), log(s));
        assertEquals(31, s.pool("Anna"), log(s) + asked(s));
    }

    /** Tomb of Rameses III: each transfer to the chosen vampire puts a counter on the Tomb; together they bring it in. */
    @Test
    void tombOfRameses() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Khalil Anvari", 3);
        int kephamos = s.uncontrolled("Anna", "Kephamos, High Priest of Marrakech", 4);
        int tomb = s.card("Anna", "Tomb of Rameses III", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Tomb of Rameses III", "Anna: Kephamos, High Priest of Marrakech");
        assertEquals(kephamos, s.c(tomb).marked, log(s));
        String k = "Anna: Kephamos, High Priest of Marrakech";
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Tomb of Rameses III \"transfer\"", k,
                "Anna: use Tomb of Rameses III \"transfer\"", k, "Anna: use Tomb of Rameses III \"move to ready\"", k);
        assertEquals(Zone.READY, s.c(kephamos).zone(), log(s) + asked(s));
        assertEquals(6, s.c(kephamos).counters, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(tomb).zone(), log(s));
    }

    /** The Khabar: Honor is offered only to an Assamite chosen for a contract on the opposing minion. */
    @Test
    void khabarHonorNeedsAContract() {
        for (boolean contract : new boolean[] {true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int kalinda = AnarchsTest.put(s, "Anna", 200745, Zone.READY, 5);
            int itzahk = s.ready("Bob", "Itzahk Levine", 3);
            if (contract) {
                int c = s.on("Bob", "Contract", itzahk);
                s.c(c).marked = kalinda;
            }
            s.card("Anna", "Khabar: Honor, The", Zone.HAND);
            s.turn("Anna", Phase.MINION).run("Anna: Kalinda bleeds Bob", "Bob: Itzahk Levine blocks");
            assertEquals(contract, offered(s, "Anna", "Khabar: Honor"), asked(s));
        }
    }

    /** Mind Numb stuns: the vampire locks and does not unlock in its controller's next unlock phase (ENGINE-CONV-036). */
    @Test
    void mindNumbStuns() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aisha", 3);
        int itzahk = s.ready("Bob", "Itzahk Levine", 3);
        s.ready("Bob", "Khalil Anvari", 3); // so Bob's minion phase waits
        s.card("Anna", "Mind Numb", Zone.HAND);
        s.turn("Anna", Phase.MINION, 2);
        s.g.turnLimit(5);
        s.run("Anna: Aisha plays Mind Numb [pre]", "Anna: Bob", "Anna: Itzahk Levine");
        // Anna has nobody left to act: the run goes on to Bob's turn, past his unlock phase
        assertEquals(s.seat("Bob"), s.g.turnPlayer, log(s));
        assertTrue(s.c(itzahk).locked, "stunned: not unlocked in Bob's next unlock phase: " + log(s));
        s.run("Bob: end the minion phase", "Anna: end the minion phase");
        assertEquals(s.seat("Bob"), s.g.turnPlayer, log(s));
        assertFalse(s.c(itzahk).locked, "unlocked in the one after: " + log(s));
    }

    /** Temptation: once its counters reach the vampire's blood, they are burned to unlock it and take it for the turn. */
    @Test
    void temptationTakesControl() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aisha", 3);
        int itzahk = s.ready("Bob", "Itzahk Levine", 2);
        int t = s.on("Anna", "Temptation", itzahk);
        s.c(t).counters = 1;
        s.c(itzahk).locked = true;
        s.turn("Anna", Phase.MASTER).run("Anna: use Temptation \"counter\"");
        assertEquals(2, s.c(t).counters, log(s) + asked(s));
        s.turn("Anna", Phase.MINION).run("Anna: use Temptation \"take control\"");
        assertEquals(s.seat("Anna"), s.g.controller(itzahk), log(s) + asked(s));
        assertFalse(s.c(itzahk).locked, log(s));
        assertEquals(0, s.c(t).counters, log(s));
    }

    /** Weakness burns a Master: Discipline card on the opposing vampire, its capacity going down with it. */
    @Test
    void weaknessBurnsAMasterDiscipline() {
        Scenario s = Scenario.table("Anna", "Bob");
        int abd = s.ready("Anna", "Abd al-Rashid", 5);
        int itzahk = s.ready("Bob", "Itzahk Levine", 3);
        s.card("Anna", "Weakness", Zone.HAND);
        int md = s.on("Bob", "Potence", itzahk);
        s.turn("Anna", Phase.MINION).run("Anna: Abd al-Rashid bleeds Bob", "Bob: Itzahk Levine blocks",
                "Anna: strike with Weakness [qui]", "Anna: Potence");
        assertEquals(Zone.ASH_HEAP, s.c(md).zone(), log(s) + asked(s));
    }

    /** Seeds of Corruption [tha]: the vampire burns 1 blood as it attempts an action, blocked or not. */
    @Test
    void seedsOfCorruptionCostsBloodToAttempt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 3);
        s.ready("Bob", "Caliban", 6);
        s.on("Bob", "Seeds of Corruption", andrei);
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: Caliban blocks");
        String l = log(s);
        assertTrue(l.contains("Andrei Puxon burns 1 blood to attempt the action"), l);
    }

    /** Seeds of Corruption: a vampire without the blood can't attempt any action. */
    @Test
    void seedsOfCorruptionNeedsTheBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 0);
        s.on("Bob", "Seeds of Corruption", andrei);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.asked("Anna", "minion.action").stream().noneMatch(q -> q.options().toString().contains("Andrei")), asked(s));
    }

    /** Tainted Vitae: the attached vampire burns 1 blood to bleed its card's controller, not to bleed anyone else. */
    @Test
    void taintedVitaeTaxesBleedsAgainstItsController() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 3);
        s.on("Bob", "Tainted Vitae", andrei);
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob");
        assertEquals(2, s.c(andrei).counters(), log(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Clan Impersonation: removed, the vampire goes back to its own clan (RTR 20201130, ANK 20200415). */
    @Test
    void clanImpersonationRemoved() {
        Scenario s = Scenario.table("Anna", "Bob");
        int itzahk = s.ready("Anna", "Itzahk Levine", 3);
        List<String> own = s.g.clans(itzahk);
        int ci = s.card("Anna", "Clan Impersonation", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Itzahk Levine plays Clan Impersonation", "Anna: Tremere");
        assertEquals(List.of("Tremere"), s.g.clans(itzahk), log(s));
        s.g.burn(ci);
        assertEquals(own, s.g.clans(itzahk), log(s));
    }

    /** The Ancestor's Talisman: its intercept is not optional (RTR 19980707): the block of a Dominate action succeeds. */
    @Test
    void ancestorsTalismanNotOptional() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Krassimir", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", "Ancestor's Talisman, The", kathy);
        s.card("Bob", "Lauren", Zone.UNCONTROLLED);
        s.hand("Anna", "Govern the Unaligned");
        s.turn("Anna", Phase.MINION).run("Anna: Krassimir plays Govern the Unaligned [dom]", "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("is blocked by Kathy Glens"), log(s) + asked(s));
    }

    /** Shadow of the Wolf: the +1 strength is for the additional strike only (LSJ 19970331). */
    @Test
    void shadowOfTheWolfStrengthOnTheAdditionalStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mark Decker", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.hand("Anna", "Shadow of the Wolf");
        s.turn("Anna", Phase.MINION).run("Anna: Mark Decker bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Shadow of the Wolf [pro]");
        assertTrue(log(s).contains("Shadow of the Wolf"), log(s) + asked(s));
        assertEquals(6 - 2 - 3, s.c(kathy).counters, "Mark Decker's strength is 2: " + log(s) + asked(s));
    }

    /** A hunt that gains no blood is not a successful hunt (LSJ 20050720-2): after Foul Blood's -1, no Immaculate Vitae. */
    @Test
    void foulBloodHuntNotSuccessful() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 1);
        s.ready("Bob", "Kamau Jafari", 6);
        s.hand("Bob", "Foul Blood", "Immaculate Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens hunts", "Bob: no block", "Bob: play Foul Blood [QUI]");
        assertTrue(log(s).contains("Foul Blood"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Immaculate Vitae"), asked(s) + log(s));
        assertEquals(0, s.c(kathy).counters, "1 blood, no gain, 1 unpreventable damage: " + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kathy Glens", 1);
        t.ready("Bob", "Kamau Jafari", 6);
        t.hand("Bob", "Immaculate Vitae");
        t.turn("Anna", Phase.MINION).run("Anna: Kathy Glens hunts", "Bob: no block");
        assertTrue(offered(t, "Bob", "Immaculate Vitae"), asked(t) + log(t));
    }
}
