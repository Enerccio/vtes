package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Black Hand's cards and its promo. */
class BlackHandRulingsTest {

    private static boolean offered(Scenario s, String label) {
        return s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains(label)));
    }

    // ---- Abyssal Hunter ------------------------------------------------------------------------------------------

    /** It burns when ranged aggravated damage is inflicted on it, at close range too (PIB 20110818). */
    @Test
    void abyssalHunterRangedAggravatedAtCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 8);
        s.on("Anna", "Flamethrower", anson);
        int hunter = s.card("Bob", "Abyssal Hunter", Zone.READY);
        s.c(hunter).counters = 4;
        s.turn("Anna", Phase.MINION).run("Anna: Anson bleeds Bob", "Bob: Abyssal Hunter blocks", "Anna: Flamethrower");
        assertTrue(log(s).contains("range: close"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(hunter).zone, log(s));
    }

    // ---- The Admonitions -----------------------------------------------------------------------------------------

    /** Not usable in a card's "as played" window, to draw a cancel for it (RTR 20040501). */
    @Test
    void admonitionsNotAsACardIsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Banjoko", 5);
        s.card("Anna", "Admonitions, The", Zone.IN_PLAY);
        s.hand("Anna", "Sudden Reversal");
        s.library("Anna", "Nod", "Nod");
        s.ready("Bob", "Anvil", 5);
        s.hand("Bob", "Blood Doll");
        s.turn("Bob", Phase.MASTER).run("Bob: play Blood Doll", "Bob: Anvil", "Bob: end the master phase");
        var window = s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Sudden Reversal"))).toList();
        assertFalse(window.isEmpty(), log(s) + s.asked);
        assertTrue(window.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Admonitions"))), window.toString());
    }

    /** The only Methuselah with a ready Sabbat vampire keeps it each turn (LSJ 20031121). */
    @Test
    void admonitionsStayWithTheOnlySabbat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Banjoko", 5);
        int adm = s.card("Anna", "Admonitions, The", Zone.IN_PLAY);
        s.ready("Bob", "Anson", 5);
        s.turn("Anna", Phase.DISCARD).run();
        assertEquals(s.seat("Anna"), s.g.controller(adm), log(s));
    }

    // ---- Alpha Glint ---------------------------------------------------------------------------------------------

    /** [ANI][FOR] ends combat before range, and the round's end cards may still be played (RTR 20001020). */
    @Test
    void alphaGlintThenTasteOfVitae() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gitane St. Claire", 5);
        s.hand("Anna", "Alpha Glint", "Taste of Vitae");
        s.ready("Bob", "Angel", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Gitane St. Claire bleeds Bob", "Bob: Angel blocks", "Anna: Alpha Glint [ANI][FOR]");
        assertTrue(log(s).contains("Alpha Glint"), log(s));
        assertTrue(offered(s, "Taste of Vitae"), log(s));
    }

    // ---- The Art of Memory ---------------------------------------------------------------------------------------

    /** After the action, its own action card may be taken back (LSJ 20041115, LSJ 20031112). */
    @Test
    void artOfMemoryTakesTheActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Banjoko", 5);
        s.hand("Anna", "Govern the Unaligned", "Art of Memory, The");
        s.library("Anna", "Nod", "Nod");
        s.ready("Bob", "Angel", 2);
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Banjoko plays Govern the Unaligned [dom]", "Anna: Art of Memory", "Anna: yes",
                "Anna: Govern the Unaligned");
        assertTrue(s.g.player(0).zone(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Govern the Unaligned")), log(s));
        assertEquals(20 - 3, s.pool("Bob"), log(s));
    }

    // ---- Black Gloves --------------------------------------------------------------------------------------------

    /** The bearer's damage is environmental: a dodge doesn't stop it (LSJ 19970801). */
    @Test
    void blackGlovesAgainstADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 5);
        s.on("Anna", "Black Gloves", anson);
        s.ready("Bob", "Angel", 2);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Anson bleeds Bob", "Bob: Angel blocks", "Anna: Black Gloves", "Bob: Dodge");
        assertEquals(4, s.c(anson).counters, log(s));
    }

    // ---- Capitalist ----------------------------------------------------------------------------------------------

    /** After its blood, cards played after resolution still may be (ANK 20190113). */
    @Test
    void capitalistThenFreakDrive() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aaron = s.ready("Anna", "Aaron Bathurst", 3);
        s.on("Anna", "Capitalist", aaron);
        s.hand("Anna", "Freak Drive");
        s.ready("Bob", "Angel", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Aaron Bathurst bleeds Bob", "Anna: use Capitalist", "Anna: Freak Drive");
        assertTrue(log(s).contains("Freak Drive"), log(s));
        assertEquals(3, s.c(aaron).counters, log(s)); // 3, +1 from Capitalist, -1 for Freak Drive
        assertFalse(s.c(aaron).locked(), log(s));
    }

    // ---- Consignment to Duat -------------------------------------------------------------------------------------

    /** [ser] may target a vampire with no blood (RTR 20010711). */
    @Test
    void consignmentToDuatNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ezekiel, Lord of Montreal", 5);
        s.hand("Anna", "Consignment to Duat");
        int angel = s.ready("Bob", "Angel", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Ezekiel, Lord of Montreal plays Consignment to Duat [ser]", "Anna: Bob", "Anna: Angel");
        assertTrue(log(s).contains("Consignment to Duat"), log(s));
        assertEquals(Zone.READY, s.c(angel).zone, log(s));
    }

    // ---- burn options --------------------------------------------------------------------------------------------

    /** Council of Seraphim: not with your Seraph in torpor, who plays action modifiers in its own action (LSJ 20091204). */
    @Test
    void councilOfSeraphimBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Banjoko", 1);
        s.hand("Anna", "Council of Seraphim");
        s.turn("Anna", Phase.UNLOCK);
        s.g.next();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("burn option")), s.labels().toString());
    }

    /** Deep Cover Agent: usable with all your Seraphs in torpor (LSJ 20091203), not with a ready one (ANK 20240610). */
    @Test
    void deepCoverAgentBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        int banjoko = s.torpor("Anna", "Banjoko", 1);
        s.hand("Anna", "Deep Cover Agent");
        s.turn("Anna", Phase.UNLOCK);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Banjoko", 1); // no younger vampire to target
        t.hand("Anna", "Deep Cover Agent");
        t.turn("Anna", Phase.UNLOCK);
        t.g.next();
        assertTrue(t.labels().stream().noneMatch(l -> l.contains("burn option")), t.labels().toString());
    }

    // ---- Deed the Heart's Desire ---------------------------------------------------------------------------------

    /** A wake may be played as it is played, before it applies (ANK 20231028). */
    @Test
    void deedTheHeartsDesireWake() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mukhtar Bey", 7);
        s.hand("Anna", "Deed the Heart's Desire");
        s.ready("Bob", "Angel", 2);
        int trevon = s.ready("Bob", "Trevon Parker", 6);
        s.c(trevon).locked = true;
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Mukhtar Bey bleeds Bob", "Anna: Deed the Heart's Desire [QUI]", "Anna: Angel",
                "Bob: play Eyes of Argus [AUS]", "Bob: Trevon Parker blocks");
        int wake = s.g.log.indexOf("Trevon Parker wakes");
        assertTrue(wake >= 0, log(s));
        assertTrue(s.g.log.contains("Mukhtar Bey is blocked by Trevon Parker"), log(s));
    }

    // ---- Día de los Muertos --------------------------------------------------------------------------------------

    /** The referendum passes with no polling: nothing "during a referendum" is played (LSJ 19980107). */
    @Test
    void diaDeLosMuertosNoPolling() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Banjoko", 5);
        s.ready("Bob", "Anvil", 3);
        s.pool("Anna", 20).pool("Bob", 20);
        s.hand("Anna", "Día de los Muertos", "Reins of Power");
        s.hand("Bob", "Poison Pill");
        s.turn("Anna", Phase.MASTER).run("Anna: play Día de los Muertos", "Anna: Banjoko plays Reins of Power");
        assertTrue(log(s).contains("Reins of Power"), log(s));
        assertFalse(offered(s, "Poison Pill"), log(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.kind().contains("polling")), log(s));
        assertEquals(20 - 1 + 6, s.pool("Anna"), log(s));
    }

    // ---- Flaming Candle ------------------------------------------------------------------------------------------

    /** Not burned by another effect that burns 1 blood as the action is announced (Seeds of Corruption) (RTR 20020501). */
    @Test
    void flamingCandleNotBurnedByOtherBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 5);
        int candle = s.on("Anna", "Flaming Candle", anson);
        s.on("Bob", "Seeds of Corruption", anson);
        s.turn("Anna", Phase.MINION).run("Anna: Anson hunts");
        assertEquals(Zone.ON_CARD, s.c(candle).zone, log(s));
        assertTrue(s.c(anson).counters < 5 + 1, log(s)); // the Seeds' blood was burned
    }

    /** One already played may still be put into play by an effect that is not an equip action (LSJ 20060209). */
    @Test
    void flamingCandleGraspedFromTheAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 5);
        int candle = s.card("Anna", "Flaming Candle", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Anson equips with Flaming Candle");
        assertEquals(anson, s.c(candle).host, log(s));
        s.g.burn(candle);
        int accorri = s.ready("Bob", "Accorri Giovanni", 5);
        s.hand("Bob", "Grasp the Ghostly");
        s.turn("Bob", Phase.MINION, 5).run("Bob: Accorri Giovanni plays Grasp the Ghostly [nec]", "Bob: Flaming Candle");
        assertEquals(accorri, s.c(candle).host, log(s));
    }

    /** Once in play, another minion may take it with the equip action (ANK 20221103). */
    @Test
    void flamingCandleTakenByAnotherMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 5);
        int angel = s.ready("Anna", "Angel", 2);
        int candle = s.on("Anna", "Flaming Candle", anson);
        s.turn("Anna", Phase.MINION).run("Anna: Angel takes Flaming Candle from Anson");
        assertEquals(angel, s.c(candle).host, log(s));
    }

    // ---- Gemini's Mirror -----------------------------------------------------------------------------------------

    /** It protects the vampire, not its equipment (LSJ 20031118). */
    @Test
    void geminisMirrorNotForEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lord Vauxhall", 5);
        s.hand("Anna", "Shattering Blow");
        int jeffrey = s.ready("Bob", "Jeffrey Mullins", 5);
        int gun = s.on("Bob", ".44 Magnum", jeffrey);
        s.hand("Bob", "Gemini's Mirror");
        s.turn("Anna", Phase.MINION).run("Anna: Lord Vauxhall bleeds Bob", "Bob: Jeffrey Mullins blocks",
                "Bob: play Gemini's Mirror [OBF] with Jeffrey Mullins", "Anna: Shattering Blow [pot]", "Anna: .44 Magnum");
        assertTrue(log(s).contains("Gemini's Mirror: the coin comes up"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(gun).zone, log(s));
    }

    // ---- Guru ----------------------------------------------------------------------------------------------------

    /** The blood comes with the referendum passed, after its effects (LSJ 20090115-2). */
    @Test
    void guruAfterTheReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        int banjoko = s.ready("Anna", "Banjoko", 4);
        s.on("Anna", "Guru", banjoko);
        s.ready("Bob", "Anvil", 3);
        s.pool("Anna", 20).pool("Bob", 20);
        s.hand("Anna", "Reins of Power");
        s.turn("Anna", Phase.MINION).run("Anna: Banjoko plays Reins of Power", "Anna: Reins of Power: 1 vote for");
        assertTrue(log(s).contains("passes"), log(s));
        assertEquals(5, s.c(banjoko).counters, log(s));
    }

    // ---- Inscription ---------------------------------------------------------------------------------------------

    /** The vampire playing it need meet only Thaumaturgy's requirement: a Camarilla Tremere inscribes Crimethinc (LSJ 20031116). */
    @Test
    void inscriptionOtherRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lauren", 4);
        int other = s.ready("Anna", "Malachi", 4);
        s.hand("Anna", "Inscription", "CrimethInc.");
        s.turn("Anna", Phase.MINION).run("Anna: Lauren equips with Inscription", "Anna: Malachi", "Anna: CrimethInc.");
        int ins = s.c(other).attached.stream().filter(c -> s.g.name(c).equals("Inscription")).findFirst().orElseThrow();
        assertEquals(1, s.c(ins).stored.size(), log(s));
    }

    /** Its card is offered only when it could be played: a strike card in combat, not in the minion phase (PIB 20121014). */
    @Test
    void inscriptionOnlyInTheCardsWindow() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lauren", 4);
        s.ready("Anna", "Malachi", 4);
        s.hand("Anna", "Inscription", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Lauren equips with Inscription", "Anna: Malachi", "Anna: Theft of Vitae");
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Theft of Vitae")), s.labels().toString());
    }

    /** A "do not replace" card inscribed is replaced at once (ANK 20180627-1). */
    @Test
    void inscriptionIgnoresDoNotReplace() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lauren", 4);
        s.ready("Anna", "Malachi", 4);
        s.hand("Anna", "Inscription", "Mirror Walk", "Nod", "Nod", "Nod", "Nod", "Nod");
        s.library("Anna", "Dodge", "Dodge", "Dodge", "Dodge");
        s.g.handRule = true;
        s.turn("Anna", Phase.MINION).run("Anna: Lauren equips with Inscription", "Anna: Malachi", "Anna: Mirror Walk");
        assertEquals(7, s.g.player(0).zone(Zone.HAND).size(), log(s));
    }

    // ---- Last Stand ----------------------------------------------------------------------------------------------

    /** After the ousting action resolves, after-resolution cards may still be played (LSJ 20090731). */
    @Test
    void lastStandFreakDriveAfterTheOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Aaron Bathurst", 3);
        s.card("Anna", "Last Stand", Zone.IN_PLAY);
        s.hand("Anna", "Freak Drive");
        s.ready("Bob", "Angel", 2);
        s.ready("Carol", "Anvil", 2);
        s.pool("Bob", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Aaron Bathurst bleeds Bob", "Anna: Freak Drive");
        assertTrue(s.ousted("Bob"), log(s));
        assertTrue(log(s).contains("Freak Drive"), log(s));
    }

    // ---- Loyalist ------------------------------------------------------------------------------------------------

    /** Not by a vampire voting for (LSJ 20031115). */
    @Test
    void loyalistNotByAVampireVotingFor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Jefferson Foster", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Loyalist");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: Jefferson Foster: 1 vote for");
        int voted = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().equals("Jefferson Foster: 1 vote for"))) {
                voted = i;
            }
        }
        assertTrue(voted >= 0, log(s));
        assertTrue(s.asked.subList(voted + 1, s.asked.size()).stream()
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Loyalist"))), log(s));
    }

    /**
     * Gaining them makes the vampire vote against at once (LSJ 20031119); made to vote for afterwards, the 3 are not
     * counted (LSJ 20031115).
     */
    @Test
    void loyalistForcesAgainst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int anson = s.ready("Bob", "Jefferson Foster", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Loyalist");
        s.turn("Anna", Phase.MINION).until("Anna: Tamoszius plays Kine Resources Contested")
                .until("Anna: 1 point to Bob").until("Anna: 1 point to Bob").until("Anna: 1 point to Bob")
                .until("Anna: 1 point to Anna").until("Bob: play Loyalist with Jefferson Foster");
        s.g.next();
        assertEquals(Boolean.FALSE, s.g.referendum.cast.get("minion:" + anson), log(s));
        int votes = s.g.votes(anson);
        s.g.referendum.cast.put("minion:" + anson, true); // as Kindred Coercion [DOM] would change them
        assertEquals(votes - 3, s.g.votes(anson), log(s));
    }

    // ---- Mesmerize, Ministry -------------------------------------------------------------------------------------

    /** Not with no equipment to steal (RTR 19980928). */
    @Test
    void mesmerizeNeedsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        s.hand("Anna", "Mesmerize");
        s.ready("Bob", "Angel", 2);
        s.turn("Anna", Phase.MINION);
        s.g.next();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Mesmerize")), s.labels().toString());
    }

    /** Its +1 against a Sabbat acting vampire follows the acting vampire (Mask of a Thousand Faces) (ANK 20190416). */
    @Test
    void ministryFollowsTheActingVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        s.ready("Anna", "Ingram Frizer", 3);
        s.hand("Anna", "Mask of a Thousand Faces", "Lost in Crowds");
        int banjoko = s.ready("Bob", "Banjoko", 5);
        s.hand("Bob", "Ministry");
        s.turn("Anna", Phase.MINION).until("Anna: Anson hunts").until("Bob: Banjoko blocks").until("Bob: Ministry");
        s.g.next();
        assertEquals(2, s.g.intercept(banjoko), log(s));
        s.until("Anna: play Mask of a Thousand Faces [OBF] with Ingram Frizer");
        s.g.next();
        assertEquals(3, s.g.intercept(banjoko), log(s));
        // stealth 3 (the hunt, Mask [OBF], Lost in Crowds [obf]) against 3: blocked, where 2 would not
        s.run("Anna: Lost in Crowds [obf]");
        assertTrue(s.g.log.contains("Ingram Frizer is blocked by Banjoko"), log(s));
    }

    // ---- Path of Death and the Soul ------------------------------------------------------------------------------

    /**
     * Not a Master: Discipline card all your vampires have at superior already, and the blood comes even with no card
     * found (LSJ 20031209).
     */
    @Test
    void pathOfDeathAndTheSoul() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 3);
        s.card("Anna", "Path of Death and the Soul", Zone.IN_PLAY);
        s.library("Anna", "Celerity");
        int angel = s.ready("Bob", "Angel", 2);
        s.turn("Anna", Phase.MINION);
        s.g.burn(angel);
        s.run("Anna: yes", "Anna: Anson", "Anna: from library");
        assertEquals(4, s.c(anson).counters, log(s));
        assertFalse(offered(s, "Celerity"), log(s));
    }

    // ---- Recure of the Homeland ----------------------------------------------------------------------------------

    /** Not the basic leave torpor action: no blood is paid (ANK 20181017). */
    @Test
    void recureOfTheHomelandNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.torpor("Anna", "Brooke", 3);
        s.hand("Anna", "Recure of the Homeland");
        s.turn("Anna", Phase.MINION).run("Anna: Brooke plays Recure of the Homeland");
        assertEquals(Zone.READY, s.c(anson).zone, log(s));
        assertEquals(3, s.c(anson).counters, log(s));
    }

    // ---- the last ones -------------------------------------------------------------------------------------------

    /** Twice the blood first, then +1: a superior card costing 1 costs the Seer 3 under The Slow Withering (PIB 20150917). */
    @Test
    void thinBloodedSeerMultipliesFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Olga Triminov", 3);
        s.hand("Anna", "Thin-Blooded Seer");
        s.card("Bob", "Slow Withering, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Olga Triminov plays Thin-Blooded Seer");
        int seer = s.g.player(s.seat("Anna")).zone(Zone.READY).stream()
                .filter(i -> s.g.name(i).equals("Thin-Blooded Seer")).findFirst().orElseThrow();
        int card = s.card("Anna", "Tenebrous Form", Zone.HAND);
        assertEquals(3, CardPlays.bloodCost(s.g, s.g.program(card), 1, seer), log(s));
    }

    /** Nahir's research counters give hand size while she is in torpor (ANK 20191218). */
    @Test
    void nahirHandSizeFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nahir = s.torpor("Anna", "Nahir", 3);
        s.c(nahir).kinds.put("research", 2);
        assertEquals(9, s.g.handSize(s.seat("Anna")));
    }

    /** With two master phase actions, two research counters in one master phase (ANK 20191218). */
    @Test
    void nahirResearchTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nahir = s.ready("Anna", "Nahir", 3);
        s.pool("Anna", 20);
        s.turn("Anna", Phase.MASTER);
        s.g.extraMasterActions = 1;
        s.run("Anna: research", "Anna: research");
        assertEquals(2, s.c(nahir).kinds.getOrDefault("research", 0), log(s));
    }

    /** With no older vampire in the uncontrolled region, the climb removes the vampire and its blood is lost (LSJ 20041015). */
    @Test
    void socialLadderWithNoOlderVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angel = s.ready("Anna", "Angel", 2);
        s.on("Anna", "Social Ladder", angel);
        int young = s.uncontrolled("Anna", "Ingram Frizer", 0);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: climb");
        assertEquals(Zone.REMOVED, s.c(angel).zone, log(s));
        assertEquals(0, s.c(young).counters, log(s));
    }

    /** Played as an out-of-turn master in a referendum, it may be cancelled as it is played (LSJ 20031201). */
    @Test
    void voxSenisCancelledAsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Anson", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Vox Senis");
        s.hand("Carol", "Sudden Reversal");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: play Vox Senis \"votes\"", "Carol: play Sudden Reversal");
        assertTrue(log(s).contains("Sudden Reversal"), log(s));
        assertFalse(log(s).contains("Vox Senis: 3"), log(s));
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Vox Senis")), log(s));
    }

    /** Merged, Goratrix is Camarilla, the base card in play changing sect as he merges (ANK 20180524). */
    @Test
    void goratrixBecomesCamarillaAsHeMerges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200528, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 5;
        s.g.newCard(200529, s.seat("Anna"), Zone.UNCONTROLLED);
        assertEquals("Sabbat", s.g.sect(base));
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Goratrix with Goratrix");
        assertEquals("Camarilla", s.g.sect(base), log(s));
    }

    /** Merged, Sela is the Sabbat Archbishop of Rome (ANK 20180524). */
    @Test
    void selaIsArchbishopMerged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(201259, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 5;
        s.g.newCard(201260, s.seat("Anna"), Zone.UNCONTROLLED);
        assertEquals("bishop", s.g.title(base));
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Sela with Sela");
        assertEquals("archbishop", s.g.title(base), log(s));
        assertEquals("Sabbat", s.g.sect(base), log(s));
    }

    /** Owain's ability comes to his controller only once the turn player's mandatory effects are done (LSJ 20100723). */
    @Test
    void owainAfterTheMandatoryEffects() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angel", 2);
        s.card("Anna", "Anarch Revolt", Zone.IN_PLAY);
        s.ready("Bob", "Owain Evans, The Wanderer", 4);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.UNLOCK).until("Bob: blood");
        assertTrue(log(s).contains("Anarch Revolt"), log(s) + s.asked.stream().map(q -> q.seat() + " " + q.kind() + " " + q.options().stream().map(Question.Option::label).toList()).toList());
    }

    /** Gaining the Finger doesn't free the vampire from a Rötschreck played before (LSJ 20040210). */
    @Test
    void siresIndexFingerNotRetroactive() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 3);
        s.on("Bob", "Rötschreck", anson);
        s.on("Anna", "Sire's Index Finger", anson);
        assertTrue(Statics.doesNotUnlock(s.g, anson));
    }
}
