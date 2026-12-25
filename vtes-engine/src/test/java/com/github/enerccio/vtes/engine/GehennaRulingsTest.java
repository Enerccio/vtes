package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Gehenna's cards and the promos of early 2004. */
class GehennaRulingsTest {

    private static int inPlay(Scenario s, String player, String name) {
        return s.g.player(s.seat(player)).zone(Zone.IN_PLAY).stream().filter(c -> s.g.name(c).equals(name))
                .findFirst().orElseThrow();
    }

    /** A ghoul made by Absimiliard's Army in Anna's unlock phase; returns it. */
    private static int ghoul(Scenario s) {
        return ghoul(s, "Tension in the Ranks");
    }

    private static int ghoul(Scenario s, String top) {
        s.card("Anna", "Absimiliard's Army", Zone.IN_PLAY);
        s.library("Anna", top, "Nod");
        int ghoul = s.g.player(s.seat("Anna")).zone(Zone.LIBRARY).getFirst();
        s.turn("Anna", Phase.UNLOCK).run("Anna: yes");
        return ghoul;
    }

    /** Absimiliard's Army: the ghoul is not played (LSJ 20040531): no card is replaced, the hand stays as it was. */
    @Test
    void absimiliardsGhoulIsNotPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Trelane", 3);
        int g = ghoul(s);
        assertEquals(Zone.READY, s.c(g).zone, log(s));
        assertFalse(log(s).contains("plays Tension in the Ranks"), log(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).isEmpty(), log(s));
    }

    /**
     * Absimiliard's Army: the ghoul's name is ignored (LSJ 20040623), so a unique card of that name in play is not
     * contested and is not "in play" by name.
     */
    @Test
    void absimiliardsGhoulHasNoName() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Trelane", 3);
        int tension = s.card("Bob", "Tension in the Ranks", Zone.IN_PLAY);
        int g = ghoul(s);
        assertEquals(Zone.IN_PLAY, s.c(tension).zone, log(s));
        assertEquals(Zone.READY, s.c(g).zone, log(s));
        assertFalse(s.g.unique(g), log(s));
    }

    /**
     * Absimiliard's Army: a burned ghoul is removed from the game but still burned, so Tension in the Ranks sees it
     * (LSJ 20090920); when the Army leaves play, its ghouls are removed without burning.
     */
    @Test
    void absimiliardsGhoulBurnedOrRemoved() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Trelane", 3);
        s.card("Bob", "Tension in the Ranks", Zone.IN_PLAY);
        s.pool("Anna", 10);
        int g = ghoul(s, "Nod");
        s.turn("Anna", Phase.MASTER, s.g.turnNumber);
        s.g.burn(g);
        s.run();
        assertEquals(Zone.REMOVED, s.c(g).zone, log(s));
        assertEquals(9, s.pool("Anna"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Hector Trelane", 3);
        t.card("Bob", "Tension in the Ranks", Zone.IN_PLAY);
        t.pool("Anna", 10);
        int g2 = ghoul(t, "Nod");
        t.turn("Anna", Phase.MASTER, t.g.turnNumber);
        t.g.burn(inPlay(t, "Anna", "Absimiliard's Army"));
        t.run();
        assertEquals(Zone.REMOVED, t.c(g2).zone, log(t));
        assertEquals(10, t.pool("Anna"), log(t));
    }

    /** Carver's Meat Packing and Storage: the hostage counters can be burned only once each turn (ANK 20200729). */
    @Test
    void carversFreeOnceEachTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Carver's Meat Packing and Storage", Zone.IN_PLAY);
        int a = s.torpor("Anna", "Angel", 0);
        int b = s.torpor("Anna", "Afifa, The Herald", 0);
        s.c(a).kinds.put("hostage", 1);
        s.c(b).kinds.put("hostage", 1);
        s.ready("Anna", "Anvil", 6);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Carver's Meat Packing and Storage \"free\"", "Anna: Angel",
                "Anna: Anvil");
        assertEquals(0, s.c(a).kinds.getOrDefault("hostage", 0), log(s) + s.asked);
        assertTrue(s.asked.stream().skip(3).flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Carver's")), log(s));
        assertEquals(1, s.c(b).kinds.getOrDefault("hostage", 0), log(s));
    }

    /** Chain of Command: one copy of a unique vampire only (LSJ 20040722). */
    @Test
    void chainOfCommandOneCopyOfAUniqueVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anvil", 5);
        int a1 = s.uncontrolled("Anna", "Angel", 0);
        int a2 = s.uncontrolled("Anna", "Angel", 0);
        s.hand("Anna", "Chain of Command");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil plays Chain of Command [dom] (X = 2)");
        long ready = java.util.stream.Stream.of(a1, a2).filter(c -> s.c(c).zone == Zone.READY).count();
        assertEquals(1, ready, log(s));
    }

    /** Chain of Command: a commanded vampire burned is not brought back to the crypt (LSJ 20040616). */
    @Test
    void chainOfCommandBurnedVampireStaysBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anvil", 5);
        int angel = s.uncontrolled("Anna", "Angel", 0);
        s.hand("Anna", "Chain of Command");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil plays Chain of Command [dom] (X = 1)");
        int anson = s.ready("Bob", "Anson", 4);
        s.on("Bob", "Flamethrower", anson);
        s.c(angel).counters = 0;
        s.run("Anna: Angel bleeds Bob", "Bob: Anson blocks", "Bob: Flamethrower:");
        s.turn("Bob", Phase.UNLOCK, s.g.turnNumber + 1).run();
        assertEquals(Zone.ASH_HEAP, s.c(angel).zone, log(s));
    }

    /** Chain of Command: with none of them able to bleed, they all go to the bottom of the crypt (LSJ 20040518-2). */
    @Test
    void chainOfCommandNoneCanBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anvil", 5);
        int aabbt = s.uncontrolled("Anna", "Aabbt Kindred", 0);
        s.hand("Anna", "Chain of Command");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil plays Chain of Command [dom] (X = 1)");
        assertEquals(Zone.READY, s.c(aabbt).zone, log(s));
        s.run("Anna: end the minion phase");
        assertEquals(Zone.CRYPT, s.c(aabbt).zone, log(s));
        assertEquals(aabbt, (int) s.g.player(s.seat("Anna")).zone(Zone.CRYPT).getLast(), log(s));
    }

    /**
     * Poison Pill with Ancient Influence: the pool gain and the 5 pool loss are separate, so the acting vampire's
     * controller loses 5 (ANK 20180813, ANK 20180719-2: burning counts as losing).
     */
    @Test
    void poisonPillCountsTheLossNotTheNet() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Anvil", 3);
        s.pool("Anna", 20).pool("Bob", 20);
        s.hand("Anna", "Ancient Influence");
        s.hand("Bob", "Poison Pill");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Ancient Influence", "Bob: Poison Pill",
                "Anna: Ayelech: 2 votes for", "Anna: yes", "Anna: Ayelech", "Bob: yes", "Bob: Anvil");
        assertEquals(20 + 7 - 5 - 5, s.pool("Anna"), log(s));
        assertEquals(20 + 6 - 5, s.pool("Bob"), log(s));
    }

    /** Poison Pill with Reins of Power: the loss counts, the gain doesn't (ANK 20180813). */
    @Test
    void poisonPillWithReinsOfPower() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Anvil", 3);
        s.pool("Anna", 20).pool("Bob", 20);
        s.hand("Anna", "Reins of Power");
        s.hand("Bob", "Poison Pill");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Reins of Power", "Bob: Poison Pill",
                "Anna: Ayelech: 2 votes for", "Bob: yes", "Bob: Anvil", "Anna: yes", "Anna: Ayelech");
        assertEquals(20 + 6 - 7, s.pool("Bob"), log(s));
        assertEquals(20 + 6 - 6 - 7, s.pool("Anna"), log(s));
    }

    /**
     * Siphon: a vampire with no blood can be chosen (RTR 20010711), and the vampires are chosen as the action succeeds
     * (PIB 20110725); the Siphon itself can't be taken back to hand (PIB 20110725).
     */
    @Test
    void siphonChoosesAtResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int acc = s.ready("Anna", "Accorri Giovanni", 2);
        int angel = s.torpor("Bob", "Angel", 0);
        int afifa = s.torpor("Bob", "Afifa, The Herald", 2);
        s.hand("Anna", "Siphon");
        s.g.newCard(Scenario.byName("Nod").id(), s.seat("Anna"), Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni plays Siphon", "Anna: Angel", "Anna: Afifa, The Herald",
                "Anna: yes");
        assertEquals(3, s.c(acc).counters(), log(s));
        assertEquals(1, s.c(afifa).counters(), log(s));
        assertEquals(0, s.c(angel).counters(), log(s));
        assertTrue(s.asked.stream().filter(q -> q.kind().equals("effect.choose")).flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Siphon")), log(s));
    }

    /** Sleep of Reason: a target with 2 or more blood at resolution fizzles the action, its cost paid (LSJ 20090514). */
    @Test
    void sleepOfReasonFizzles() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ad = s.ready("Anna", "Adelaide Davis", 4);
        int angel = s.ready("Bob", "Angel", 1);
        s.hand("Anna", "Sleep of Reason");
        s.turn("Anna", Phase.MINION).answer("Anna: Adelaide Davis plays Sleep of Reason [dem]");
        s.g.next();
        s.answer("Anna: Angel");
        s.c(angel).counters = 2;
        s.run();
        assertEquals(Zone.READY, s.c(angel).zone, log(s));
        assertEquals(2, s.c(ad).counters(), log(s));
        assertTrue(s.c(ad).locked(), log(s));
    }

    /** Aura of Invincibility: a failed first referendum puts nothing in play and sends no one to torpor (LSJ 20040730). */
    @Test
    void auraOfInvincibilityFailedFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ay = s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Anson", 4);
        s.hand("Anna", "Aura of Invincibility", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: play Aura of Invincibility",
                "Anna: Ayelech: 2 votes against");
        assertEquals(Zone.READY, s.c(ay).zone, log(s));
        assertTrue(s.c(ay).attached.stream().noneMatch(c -> s.g.name(c).equals("Aura of Invincibility")), log(s));
    }

    /** Aura of Invincibility: a vampire with one can't play another, not even to cycle it (LSJ 20040730-2). */
    @Test
    void auraOfInvincibilityOnlyOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ay = s.ready("Anna", "Ayelech", 5);
        s.on("Anna", "Aura of Invincibility", ay);
        s.hand("Anna", "Aura of Invincibility", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertTrue(s.asked.stream().flatMap(q -> q.options().stream()).noneMatch(o -> o.label().contains("Aura")), log(s));
    }

    // ---- Descent into Darkness ----------------------------------------------------------------------------------

    private static int stored(Scenario s, String player) {
        return inPlay(s, player, "Descent into Darkness");
    }

    /** Descent into Darkness breaks temporary control: the vampire and the card go to the permanent controller (LSJ 20040526). */
    @Test
    void descentBreaksTemporaryControl() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerard = s.ready("Anna", "Gerard", 5);
        s.c(gerard).controlReturnsTo = s.seat("Bob"); // Anna holds Bob's Gerard until the end of the turn
        s.hand("Anna", "Descent into Darkness");
        s.turn("Anna", Phase.MINION).run("Anna: Gerard plays Descent into Darkness [obt]");
        int d = stored(s, "Bob");
        assertEquals(Zone.STORED, s.c(gerard).zone, log(s));
        assertEquals(d, s.c(gerard).host, log(s));
        assertEquals(-1, s.c(gerard).controlReturnsTo, log(s));
    }

    /** Damage after the action's resolution (Daring the Dawn) is not applied to the vampire out of play (LSJ 20040616). */
    @Test
    void descentNoDamageAfterResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerard = s.ready("Anna", "Gerard", 5);
        s.hand("Anna", "Descent into Darkness", "Daring the Dawn");
        s.turn("Anna", Phase.MINION).run("Anna: Gerard plays Descent into Darkness [obt]", "Anna: Daring the Dawn");
        assertEquals(Zone.STORED, s.c(gerard).zone, log(s));
        assertEquals(4, s.c(gerard).counters, log(s)); // the Descent's 1 blood only
        assertFalse(log(s).contains("damage"), log(s));
    }

    /** The cards on the vampire come back unlocked (LSJ 20060908), and it is the same vampire: a lost title stays lost (RTR 20000501). */
    @Test
    void descentComesBackRemembering() {
        Scenario s = Scenario.table("Anna", "Bob");
        int julius = s.ready("Anna", "Dr. Julius Sutphen", 1);
        int magnum = s.on("Anna", ".44 Magnum", julius);
        s.c(magnum).locked = true;
        s.c(julius).printedTitleLost = true;
        s.hand("Anna", "Descent into Darkness");
        s.turn("Anna", Phase.MINION).run("Anna: Dr. Julius Sutphen plays Descent into Darkness [obt]");
        assertEquals(Zone.STORED, s.c(julius).zone, log(s));
        s.turn("Anna", Phase.INFLUENCE, 5).run("Anna: use Descent into Darkness \"return\"", "Anna: yes");
        assertEquals(Zone.READY, s.c(julius).zone, log(s));
        assertTrue(s.c(julius).locked(), log(s));
        assertFalse(s.c(magnum).locked(), log(s));
        assertEquals(julius, s.c(magnum).host, log(s));
        assertEquals(null, s.g.title(julius), log(s));
        assertEquals(2, s.c(julius).counters, log(s)); // 1, less the Descent's 1 blood, then 2
    }

    /** The Rack's ability on the vampire stops while it is out of play and resumes as it comes back (TOM 19960211). */
    @Test
    void descentTheRackResumes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerard = s.ready("Anna", "Gerard", 3);
        int rack = s.card("Anna", "Rack, The", Zone.IN_PLAY);
        s.c(rack).marked = gerard;
        s.hand("Anna", "Descent into Darkness");
        s.turn("Anna", Phase.MINION).run("Anna: Gerard plays Descent into Darkness [obt]");
        s.turn("Anna", Phase.UNLOCK, 5);
        s.g.next();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Rack")), s.labels().toString());
        s.turn("Anna", Phase.INFLUENCE, 5).run("Anna: use Descent into Darkness \"return\"", "Anna: yes");
        s.turn("Anna", Phase.UNLOCK, 6);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Rack")), s.labels().toString());
    }

    // ---- The Diamond Thunderbolt --------------------------------------------------------------------------------

    /**
     * Against Corruption only the change of control is prevented: the counters are burned all the same
     * (LSJ 20070222-2, LSJ 20040518).
     */
    @Test
    void thunderboltAgainstCorruption() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aisha = s.ready("Anna", "Aisha", 5);
        int angel = s.ready("Bob", "Angel", 1);
        s.c(angel).kinds.put("corruption@" + s.seat("Anna"), 1);
        s.hand("Anna", "Corruption");
        s.hand("Bob", "Diamond Thunderbolt, The");
        s.turn("Anna", Phase.MINION).run("Anna: Aisha plays Corruption", "Anna: Bob", "Anna: Angel", "Anna: yes",
                "Bob: Diamond Thunderbolt");
        assertEquals(s.seat("Bob"), s.g.controller(angel), log(s));
        assertEquals(0, s.c(angel).kinds.getOrDefault("corruption@" + s.seat("Anna"), 0), log(s));
        assertEquals(2, s.c(angel).counters, log(s));
    }

    /** It doesn't extend a temporary control as it expires (LSJ 20040518). */
    @Test
    void thunderboltNotOnExpiry() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        int angel = s.ready("Bob", "Angel", 1);
        s.c(angel).controlReturnsTo = s.seat("Anna"); // Bob holds Anna's Angel until the end of the turn
        s.hand("Bob", "Diamond Thunderbolt, The");
        s.turn("Bob", Phase.DISCARD).run("Bob: end the discard phase");
        assertEquals(s.seat("Anna"), s.g.controller(angel), log(s) + s.asked);
        assertTrue(s.asked.stream().flatMap(q -> q.options().stream()).noneMatch(o -> o.label().contains("play Diamond Thunderbolt")), s.asked.toString());
    }

    // ---- Flash Grenade -------------------------------------------------------------------------------------------

    private static Scenario grenade(String acting) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", acting, 5);
        int anson = s.ready("Bob", "Anson", 5);
        s.on("Bob", "Flash Grenade", anson);
        return s;
    }

    /** Dodged, the grenade locks nobody but still burns (RTR 20041202, LSJ 20060808). */
    @Test
    void flashGrenadeDodged() {
        Scenario s = grenade("Anvil");
        s.hand("Anna", "Dodge");
        s.hand("Bob", "Fake Out");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil bleeds Bob", "Bob: Anson blocks", "Bob: Fake Out", "Anna: Dodge",
                "Bob: Flash Grenade");
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Flash Grenade")), log(s));
        s.turn("Anna", Phase.UNLOCK, 5).run();
        assertFalse(s.c(s.g.player(0).zone(Zone.READY).getFirst()).locked(), log(s));
    }

    /** Against a "strike: combat ends" (Majesty) the grenade still burns (LSJ 20001127-2). */
    @Test
    void flashGrenadeAgainstMajesty() {
        Scenario s = grenade("Anvil");
        s.hand("Anna", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil bleeds Bob", "Bob: Anson blocks", "Anna: Majesty", "Bob: Flash Grenade");
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Flash Grenade")), log(s));
    }

    /** An opponent unlocked before combat ends (Majesty [PRE]) is locked again by the grenade after it (LSJ 20040601). */
    @Test
    void flashGrenadeLocksAfterMajestyUnlock() {
        Scenario s = grenade("Aisha");
        int aisha = s.g.player(0).zone(Zone.READY).getFirst();
        s.hand("Anna", "Majesty");
        s.hand("Bob", "Fake Out");
        s.turn("Anna", Phase.MINION).run("Anna: Aisha bleeds Bob", "Bob: Anson blocks", "Bob: Fake Out", "Anna: Majesty [PRE]",
                "Bob: Flash Grenade");
        assertTrue(s.c(aisha).locked(), log(s));
        s.turn("Anna", Phase.UNLOCK, 5).run();
        assertTrue(s.c(aisha).locked(), log(s));
    }

    // ---- Fall of the Sabbat -------------------------------------------------------------------------------------

    /**
     * The Fall overrides the sect while in play: a Sabbat vampire is Independent, its title gives nothing, and a card
     * making a vampire Sabbat makes it Independent; once the Fall is gone the sects come back (LSJ 20040519,
     * LSJ 20060904).
     */
    @Test
    void fallOfTheSabbat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int julius = s.ready("Anna", "Dr. Julius Sutphen", 5);
        int anvil = s.ready("Anna", "Anvil", 5);
        int votes = s.g.votes(julius);
        assertTrue(votes > 0);
        int fall = s.card("Bob", "Fall of the Sabbat", Zone.IN_PLAY);
        s.hand("Anna", "Into the Fire");
        assertEquals("Independent", s.g.sect(julius));
        assertEquals(0, s.g.votes(julius));
        s.turn("Anna", Phase.MASTER).run("Anna: Into the Fire", "Anna: Anvil");
        assertEquals("Independent", s.g.sect(anvil), log(s));
        s.g.burn(fall);
        assertEquals("Sabbat", s.g.sect(anvil), log(s));
        assertEquals("Sabbat", s.g.sect(julius), log(s));
        assertEquals(votes, s.g.votes(julius));
    }

    // ---- Leadership Vacuum --------------------------------------------------------------------------------------

    /** X counts votes from cards (Legendary Vampire) (ANK 20211009), and stays X when the counters change (ANK 20221024). */
    @Test
    void leadershipVacuumVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        int ay = s.ready("Bob", "Ayelech", 5);
        s.on("Bob", "Legendary Vampire", ay);
        int votes = s.g.votes(ay);
        assertEquals(4, votes);
        s.hand("Anna", "Leadership Vacuum");
        s.turn("Anna", Phase.MASTER);
        s.g.sendToTorpor(ay);
        s.run("Anna: Leadership Vacuum");
        int lv = inPlay(s, "Anna", "Leadership Vacuum");
        assertEquals(4, s.c(lv).counters, log(s));
        s.c(lv).counters = 1; // a counter moved off it (Goth Band)
        s.pool("Bob", 20);
        s.turn("Bob", Phase.UNLOCK, 5).run();
        assertEquals(16, s.pool("Bob"), log(s));
    }

    /** A priscus's ballots are not votes (ANK 20211009, LSJ 20041025). */
    @Test
    void leadershipVacuumNoBallots() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        int kij = s.ready("Bob", "Kij Dansky", 5);
        int votes = s.g.votes(kij);
        s.hand("Anna", "Leadership Vacuum");
        s.turn("Anna", Phase.MASTER);
        s.g.sendToTorpor(kij);
        s.run("Anna: Leadership Vacuum");
        assertEquals(votes, s.c(inPlay(s, "Anna", "Leadership Vacuum")).counters, log(s));
    }

    // ---- Nod -----------------------------------------------------------------------------------------------------

    /** Each equipment's new minion is chosen, then all move together: two vehicles can be swapped (ANK 20190617-1). */
    @Test
    void nodSwapsVehicles() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Anson", 5);
        int b = s.ready("Anna", "Anvil", 5);
        int truck = s.on("Anna", "Delivery Truck", a);
        int hawg = s.on("Anna", "Hawg", b);
        s.hand("Anna", "Nod");
        s.turn("Anna", Phase.MASTER).run("Anna: Nod", "Anna: move Delivery Truck to Anvil", "Anna: move Hawg to Anson");
        assertEquals(b, s.c(truck).host, log(s));
        assertEquals(a, s.c(hawg).host, log(s));
    }

    // ---- Principia Discordia, Gear Up ---------------------------------------------------------------------------

    /** [qui] and [ser] can target a vampire with no blood (RTR 20010711). */
    @Test
    void principiaDiscordiaNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rodrigo = s.ready("Anna", "Rodrigo", 5);
        s.c(rodrigo).sect = "Anarch";
        int angel = s.ready("Bob", "Angel", 0);
        s.hand("Anna", "Principia Discordia");
        s.turn("Anna", Phase.MINION).run("Anna: Rodrigo plays Principia Discordia [qui]", "Anna: Angel");
        assertTrue(s.c(angel).locked(), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int aisha = t.ready("Anna", "Aisha", 3);
        t.c(aisha).sect = "Anarch";
        t.ready("Bob", "Angel", 0);
        t.hand("Anna", "Principia Discordia");
        t.turn("Anna", Phase.MINION).run("Anna: Aisha plays Principia Discordia [ser]", "Anna: Angel");
        assertTrue(log(t).contains("succeeds"), log(t));
    }

    /** [aus] is directed at the Methuselah who controls the equipment (LSJ 20090324). */
    @Test
    void principiaDiscordiaEquipment() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        int aisha = s.ready("Anna", "Aisha", 3);
        s.c(aisha).sect = "Anarch";
        int anson = s.ready("Cid", "Anson", 3);
        int magnum = s.on("Cid", ".44 Magnum", anson);
        s.ready("Bob", "Anvil", 3);
        s.hand("Anna", "Principia Discordia");
        s.turn("Anna", Phase.MINION).run("Anna: Aisha plays Principia Discordia [aus]", "Anna: .44 Magnum");
        assertEquals(Zone.ASH_HEAP, s.c(magnum).zone, log(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.seat() == s.seat("Bob") && q.kind().equals("action.block")), log(s));
    }

    /** Gear Up [nec]: the card to retrieve is named as the action is announced (LSJ 20010627). */
    @Test
    void gearUpNamesTheCardFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int accorri = s.ready("Anna", "Accorri Giovanni", 3);
        s.c(accorri).sect = "Anarch";
        int dodge = s.card("Anna", "Dodge", Zone.ASH_HEAP);
        s.ready("Bob", "Anson", 3);
        s.hand("Anna", "Gear Up");
        s.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni plays Gear Up [nec]", "Anna: Dodge");
        assertEquals(Zone.HAND, s.c(dodge).zone, log(s));
        int target = -1, block = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).kind().equals("action.target") && target < 0) {
                target = i;
            }
            if (s.asked.get(i).kind().equals("action.block") && block < 0) {
                block = i;
            }
        }
        assertTrue(target >= 0 && target < block, s.asked.toString());
    }

    // ---- other cards ----------------------------------------------------------------------------------------------

    /** Kaymakli Nightmares: every crypt card in each uncontrolled region goes, the same number comes back (LSJ 20080229). */
    @Test
    void kaymakliNightmaresAll() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 3);
        s.uncontrolled("Anna", "Angel", 2);
        s.uncontrolled("Anna", "Anvil", 1);
        s.card("Anna", "Ayelech", Zone.CRYPT);
        s.pool("Anna", 10);
        s.hand("Anna", "Kaymakli Nightmares");
        s.turn("Anna", Phase.MASTER).run("Anna: play Kaymakli Nightmares");
        assertEquals(2, s.g.player(0).zone(Zone.UNCONTROLLED).size(), log(s));
        assertEquals(13, s.pool("Anna"), log(s));
    }

    /** Loner looks only at the minions controlled in the influence phase (LSJ 20060616-1). */
    @Test
    void lonerOnlyMinionsStillControlled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 3);
        int angel = s.ready("Anna", "Angel", 1);
        s.on("Anna", "Loner", anson);
        s.turn("Anna", Phase.MINION).answer("Anna: Angel hunts");
        s.answer("Anna: Anson hunts");
        s.g.burn(angel);
        s.run();
        assertEquals(5, s.c(anson).counters, log(s));
    }

    /** Emergency Powers' burn option is usable when every Seraph you control is in torpor (LSJ 20091203). */
    @Test
    void emergencyPowersBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Banjoko", 3);
        s.ready("Anna", "Anson", 3);
        s.hand("Anna", "Emergency Powers");
        s.turn("Anna", Phase.UNLOCK);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Emergency Powers")), s.labels().toString());
    }

    /** The New Inquisition is replaced before any other effect of the torpor (Fame's pool) (LSJ 20100527). */
    @Test
    void newInquisitionReplacedFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 3);
        int ay = s.ready("Bob", "Ayelech", 3);
        s.on("Anna", "Fame", ay);
        s.card("Anna", "Absimiliard's Army", Zone.IN_PLAY);
        s.hand("Anna", "New Inquisition, The");
        s.library("Anna", "Dodge", "Dodge", "Dodge");
        s.turn("Anna", Phase.DISCARD).run("Anna: play New Inquisition");
        int before = s.g.log.size();
        s.turn("Bob", Phase.MASTER, 5);
        s.g.sendToTorpor(ay);
        s.run();
        java.util.List<String> after = s.g.log.subList(before, s.g.log.size());
        int fame = -1, draw = -1;
        for (int i = 0; i < after.size(); i++) {
            if (after.get(i).contains("(Fame)") && fame < 0) {
                fame = i;
            }
            if (after.get(i).contains("replaces New Inquisition") && draw < 0) {
                draw = i;
            }
        }
        assertTrue(draw >= 0 && fame > draw, after.toString());
    }

    /** Church of the Order of St. Blaise adds a counter to a location that uses blood counters (PIB 20110712-1). */
    @Test
    void churchOnBloodCounters() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Banjoko", 3);
        s.card("Anna", "Church of the Order of St. Blaise", Zone.IN_PLAY);
        int pb = s.card("Anna", "Powerbase: Barranquilla", Zone.IN_PLAY);
        s.c(pb).counters = 2;
        s.turn("Anna", Phase.MASTER).run("Anna: use Church of the Order of St. Blaise", "Anna: Powerbase: Barranquilla");
        assertEquals(3, s.c(pb).counters, log(s));
    }

    /** Aura of Invincibility goes to the ash heap as it is played; removed from there, it does nothing (ANK 20220805). */
    @Test
    void auraOfInvincibilityRemoved() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ay = s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Anson", 3);
        s.hand("Anna", "Aura of Invincibility", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION);
        for (String step : new String[]{"Anna: Ayelech plays Kine Resources Contested", "Bob: no block", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: play Aura of Invincibility"}) {
            s.answer(step);
        }
        s.g.next();
        int aura = s.g.player(0).zone(Zone.ASH_HEAP).stream().filter(c -> s.g.name(c).equals("Aura of Invincibility"))
                .findFirst().orElseThrow();
        s.g.move(aura, Zone.REMOVED, 0);
        s.run("Anna: Ayelech: 2 votes for");
        assertEquals(Zone.REMOVED, s.c(aura).zone, log(s));
        assertTrue(s.c(ay).attached.isEmpty(), log(s));
    }

    // ---- Marthe Dizier -------------------------------------------------------------------------------------------

    /**
     * Between a combat and the one Psyche! queued, Marthe takes back the Psyche! she played (PIB 20111208), once for
     * that combat (LSJ 20040617).
     */
    @Test
    void martheBetweenCombats() {
        Scenario s = Scenario.table("Anna", "Bob");
        int marthe = s.ready("Anna", "Marthe Dizier", 5);
        s.ready("Bob", "Anson", 8);
        s.hand("Anna", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Marthe Dizier bleeds Bob", "Bob: Anson blocks", "Anna: pass",
                "Anna: play Psyche! [CEL] with", "Anna: yes", "Anna: Psyche!");
        int psyche = s.g.player(0).zone(Zone.HAND).getFirst();
        assertEquals("Psyche!", s.g.name(psyche), log(s));
        assertEquals(2, s.c(marthe).counters, log(s)); // 5, a hand strike in each combat, 1 for her ability
        assertEquals(1, s.g.log.stream().filter(l -> l.contains("burns 1 blood (Marthe Dizier)")).count(), log(s));
        assertEquals(2, s.g.log.stream().filter(l -> l.startsWith("combat:")).count(), log(s));
    }

    /** A card cancelled as it was played was still played: she takes it back (LSJ 19980212, ANK 20190701). */
    @Test
    void martheCancelledCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Marthe Dizier", 5);
        s.c(s.ready("Bob", "Anvil", 8)).sect = "Anarch";
        s.hand("Anna", "Scourge of Alecto");
        s.hand("Bob", "Bollix");
        s.turn("Anna", Phase.MINION).run("Anna: Marthe Dizier bleeds Bob", "Bob: Anvil blocks", "Anna: strike with Scourge of Alecto [CEL][PRE]",
                "Bob: Bollix [pre]", "Anna: yes", "Anna: Scourge of Alecto");
        assertEquals("Scourge of Alecto", s.g.name(s.g.player(0).zone(Zone.HAND).getFirst()), log(s));
        // once each combat (LSJ 20040617)
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().equals("Scourge of Alecto"))).count(), log(s));
    }

    /** Only a card she played in that combat: one that went to the ash heap another way is not offered (LSJ 20041119). */
    @Test
    void martheOnlyCardsSheplayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Marthe Dizier", 5);
        s.ready("Bob", "Anson", 8);
        int old = s.card("Anna", "Psyche!", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Marthe Dizier bleeds Bob", "Bob: Anson blocks", "Anna: yes");
        assertEquals(Zone.ASH_HEAP, s.c(old).zone, log(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().equals("Psyche!"))), log(s));
    }

    // ---- Veil of Darkness ----------------------------------------------------------------------------------------

    /**
     * The first Discipline card of the turn with a master card on top has no effect, before anyone could cancel it
     * (LSJ 20100728); a cancelled action card leaves its vampire unlocked, free to act again (LSJ 20090323).
     */
    @Test
    void veilOfDarkness() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerard = s.ready("Anna", "Gerard", 5);
        s.card("Bob", "Veil of Darkness", Zone.IN_PLAY);
        s.hand("Anna", "Descent into Darkness");
        s.library("Anna", "Nod", "Dodge");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).answer("Anna: Gerard plays Descent into Darkness [obt]");
        s.g.next();
        assertEquals(3, s.c(gerard).counters, log(s));
        assertFalse(s.c(gerard).locked(), log(s));
        assertEquals(Zone.READY, s.c(gerard).zone, log(s));
        assertTrue(s.labels().stream().anyMatch(l -> l.startsWith("Gerard bleeds")), s.labels().toString());
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Direct Intervention"))), log(s));
    }

    // ---- Seal of Veddartha ---------------------------------------------------------------------------------------

    /**
     * A vampire of capacity 5 or less may equip it: no bleed from it, but the counters' Disciplines, two of Dominate
     * then two of Fortitude, whatever it has (LSJ 20030607, LSJ 20070320-2).
     */
    @Test
    void sealOfVeddarthaYoungVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angel = s.ready("Anna", "Angel", 2);
        s.hand("Anna", "Seal of Veddartha");
        s.turn("Anna", Phase.MINION).run("Anna: Angel equips with Seal of Veddartha");
        int seal = s.c(angel).attached.getFirst();
        assertEquals("Seal of Veddartha", s.g.name(seal), log(s));
        s.c(seal).counters = 1;
        assertTrue(s.g.has(angel, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[dom]").orElseThrow()));
        s.c(seal).counters = 3;
        assertTrue(s.g.has(angel, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[DOM]").orElseThrow()));
        assertTrue(s.g.has(angel, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[for]").orElseThrow()));
        s.c(seal).counters = 4;
        assertTrue(s.g.has(angel, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[FOR]").orElseThrow()));
        s.c(angel).locked = false;
        s.turn("Anna", Phase.MINION, 5);
        s.g.next();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Seal of Veddartha")), s.labels().toString());
    }

    // ---- Aeron ---------------------------------------------------------------------------------------------------

    /** His extra damage is environmental: a dodge doesn't stop it (RTR 19970630). */
    @Test
    void aeronDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aeron", 5);
        int anson = s.ready("Bob", "Anson", 5);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Aeron bleeds Bob", "Bob: Anson blocks", "Bob: Dodge");
        assertEquals(4, s.c(anson).counters, log(s));
    }

    /** His press only in the press step (PIB 20150121). */
    @Test
    void aeronPressInThePressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aeron", 5);
        s.ready("Bob", "Anson", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Aeron bleeds Bob", "Bob: Anson blocks");
        var offered = s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Aeron \"press\"")))
                .toList();
        assertFalse(offered.isEmpty(), log(s));
        assertTrue(offered.stream().allMatch(q -> q.kind().contains("press")), offered.toString());
    }

    // ---- other crypt cards ---------------------------------------------------------------------------------------

    /** Sascha Vykos's card is drawn, then the hand is discarded down (ANK 20190606-2). */
    @Test
    void saschaVykosDiscardsAfterward() {
        Scenario s = Scenario.table("Anna", "Bob");
        int sascha = s.g.newCard(201245, s.seat("Anna"), Zone.READY); // the advanced card
        s.c(sascha).counters = 5;
        s.ready("Bob", "Anson", 5);
        s.hand("Anna", "Dodge", "Dodge", "Dodge", "Dodge", "Dodge", "Dodge", "Dodge");
        s.library("Anna", "Psyche!", "Nod");
        s.hand("Bob", "Nod");
        s.g.handRule = true;
        s.turn("Bob", Phase.MASTER).run("Bob: play Nod", "Anna: yes", "Anna: discard Psyche!");
        assertEquals(7, s.g.player(0).zone(Zone.HAND).size(), log(s));
        assertTrue(s.g.player(0).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Psyche!")), log(s));
    }

    /** Marie Faucigny's -1 applies to equipment that is a location (Palatial Estate) (LSJ 20080109). */
    @Test
    void marieFaucignyLocationEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int marie = s.ready("Anna", "Marie Faucigny", 5);
        s.hand("Anna", "Palatial Estate");
        s.turn("Anna", Phase.MINION).run("Anna: Marie Faucigny equips with Palatial Estate");
        assertEquals(4, s.c(marie).counters, log(s));
    }

    // ---- other library cards -------------------------------------------------------------------------------------

    /** Root of Vitality [vic] is not the basic rescue: no 2 blood are paid (ANK 20181017). */
    @Test
    void rootOfVitalityNoRescueBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jade = s.ready("Anna", "Creamy Jade", 4);
        int angel = s.torpor("Anna", "Angel", 0);
        s.hand("Anna", "Root of Vitality");
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Creamy Jade plays Root of Vitality [vic]", "Anna: Angel");
        assertEquals(Zone.READY, s.c(angel).zone, log(s));
        assertEquals(4, s.c(jade).counters, log(s));
        assertEquals(0, s.c(angel).counters, log(s));
    }

    /** The liaison title stays once Rise of the Nephtali is gone, but can't be claimed any more (LSJ 20070125). */
    @Test
    void riseOfTheNephtaliGone() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Trelane", 5);
        s.ready("Anna", "Aisha", 5);
        int rise = s.card("Anna", "Rise of the Nephtali", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Trelane uses Rise of the Nephtali");
        assertTrue(s.c(hector).liaison, log(s));
        s.g.burn(rise);
        s.turn("Anna", Phase.MINION, 5);
        s.g.next();
        assertTrue(s.c(hector).liaison, log(s));
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Rise of the Nephtali")), s.labels().toString());
    }

    /** Reformation [chi] needs an equipment to steal (RTR 19980928). */
    @Test
    void reformationNeedsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 5);
        s.c(andrei).sect = "Anarch";
        int anson = s.ready("Bob", "Anson", 5);
        s.hand("Anna", "Reformation");
        s.turn("Anna", Phase.MINION);
        s.g.next();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Reformation [chi]")), s.labels().toString());
        s.on("Bob", ".44 Magnum", anson);
        s.turn("Anna", Phase.MINION);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Reformation [chi]")), s.labels().toString());
    }

    // ---- Mukhtar Bey, Trap, Frenzy -------------------------------------------------------------------------------

    /** Mukhtar can't press, but Trap's press is the card's, not his: the combat goes on (LSJ 20040521). */
    @Test
    void mukhtarBeyWithTrap() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mukhtar Bey", 7);
        s.ready("Bob", "Anson", 8);
        s.hand("Anna", "Trap");
        s.turn("Anna", Phase.MINION).run("Anna: Mukhtar Bey bleeds Bob", "Bob: Anson blocks", "Anna: Trap");
        assertTrue(s.g.log.contains("round 2"), log(s));
    }

    /** Frenzy on Mukhtar: the round's press is the card's (LSJ 20040521). */
    @Test
    void mukhtarBeyWithFrenzy() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mukhtar Bey", 7);
        s.ready("Bob", "Anson", 8);
        s.hand("Bob", "Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Mukhtar Bey bleeds Bob", "Bob: Anson blocks", "Bob: Frenzy", "Bob: Mukhtar Bey");
        assertTrue(s.g.log.contains("round 2"), log(s));
    }

    // ---- Ahriman's Demesne ---------------------------------------------------------------------------------------

    /** [OBT]: the opposing vampire is burned instead of going to torpor, so no Undead Persistence (LSJ 20040608). */
    @Test
    void ahrimansDemesneNoUndeadPersistence() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lord Vauxhall", 7);
        int gerard = s.ready("Bob", "Gerard", 0);
        s.hand("Anna", "Trap", "Fake Out", "Fake Out", "Ahriman's Demesne");
        s.hand("Bob", "Undead Persistence");
        s.turn("Anna", Phase.MINION).run("Anna: Lord Vauxhall bleeds Bob", "Bob: Gerard blocks", "Anna: Trap", "Anna: Fake Out",
                "Anna: Fake Out", "Anna: Ahriman's Demesne [OBT]");
        assertEquals(Zone.ASH_HEAP, s.c(gerard).zone, log(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Undead Persistence"))),
                s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Undead Persistence"))).toList().toString());
    }

    // ---- Hector Trelane ------------------------------------------------------------------------------------------

    /** Burned by the blood hunt after his Amaranth in combat: the opposing minion's controller gains 4 pool (LSJ 20091210). */
    @Test
    void hectorTrelaneBloodHuntInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Trelane", 5);
        s.ready("Bob", "Angel", 0);
        s.pool("Bob", 10);
        s.hand("Anna", "Amaranth");
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Trelane bleeds Bob", "Bob: Angel blocks", "Anna: Amaranth",
                "Bob: discard Kine Resources Contested: 1 vote for");
        assertEquals(Zone.ASH_HEAP, s.c(hector).zone, log(s));
        assertEquals(14, s.pool("Bob"), log(s));
    }

    // ---- Jan Pieterzoon, Theo Bell (merged) ----------------------------------------------------------------------

    /** Merged, the advanced card's Independent wins over the base's sect and its anarch change (ANK 20180524). */
    @Test
    void mergedJanIsIndependent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200669, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 4;
        s.c(base).sect = "Anarch";
        int adv = s.g.newCard(200670, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Jan Pieterzoon with Jan Pieterzoon");
        assertEquals(adv, s.c(base).merged, log(s));
        assertEquals("Independent", s.g.sect(base), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.pool("Anna", 10);
        int theo = t.g.newCard(201362, t.seat("Anna"), Zone.READY);
        t.c(theo).counters = 4;
        t.g.newCard(201363, t.seat("Anna"), Zone.UNCONTROLLED);
        t.turn("Anna", Phase.INFLUENCE);
        t.g.player(t.seat("Anna")).transfers = 4;
        t.run("Anna: merge Theo Bell with Theo Bell");
        assertEquals("Independent", t.g.sect(theo), log(t));
    }

    // ---- Concealed Weapon ----------------------------------------------------------------------------------------

    /**
     * Cost changes not limited to cards played count for its limit of 3 pool: Black Cat may equip a Combat Shotgun,
     * Centralized Background Check makes a .44 Magnum too costly (LSJ 20040701).
     */
    @Test
    void concealedWeaponCostChanges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Black Cat", 5);
        s.ready("Bob", "Anson", 8);
        s.pool("Anna", 10);
        s.hand("Anna", "Concealed Weapon", "Combat Shotgun");
        s.turn("Anna", Phase.MINION).run("Anna: Black Cat bleeds Bob", "Bob: Anson blocks", "Anna: Concealed Weapon",
                "Anna: Combat Shotgun");
        assertTrue(log(s).contains("Combat Shotgun"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Anson", 5);
        t.ready("Bob", "Anvil", 8);
        t.pool("Anna", 10);
        t.card("Bob", "Centralized Background Check", Zone.IN_PLAY);
        t.hand("Anna", "Concealed Weapon", ".44 Magnum");
        t.turn("Anna", Phase.MINION).run("Anna: Anson bleeds Bob", "Bob: Anvil blocks");
        assertTrue(t.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Concealed Weapon"))), log(t));
    }

    // ---- Loose Cannon, Approximation of Loyalty ------------------------------------------------------------------

    /** Loose Cannon's effect comes as the block succeeds, before block resolution (ANK 20220116). */
    @Test
    void looseCannonBeforeBlockResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lord = s.ready("Anna", "Lord Vauxhall", 3);
        s.c(lord).sect = "Anarch";
        s.ready("Bob", "Anson", 8);
        int angel = s.ready("Bob", "Angel", 2);
        s.hand("Anna", "Loose Cannon");
        s.turn("Anna", Phase.MINION).run("Anna: Lord Vauxhall bleeds Bob", "Anna: Loose Cannon [tha]", "Bob: Anson blocks",
                "Anna: Angel");
        assertEquals(0, s.c(angel).counters, log(s));
        assertEquals(3, s.c(lord).counters, log(s)); // 3, the card's 1, the 2 moved before the combat, a hand strike's 1
    }

    /** Approximation of Loyalty [pre] is played as the action is announced, not once the regular modifiers begin (ANK 20190425). */
    @Test
    void approximationOfLoyaltyAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jessica", 5);
        s.ready("Bob", "Angel", 2);
        s.edge("Anna");
        s.hand("Anna", "Approximation of Loyalty", "Leverage");
        s.turn("Anna", Phase.MINION).run("Anna: Jessica bleeds Bob", "Anna: pass", "Anna: Leverage");
        var offered = s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Approximation of Loyalty [pre]")))
                .toList();
        assertEquals(1, offered.size(), s.asked.toString());
        assertTrue(log(s).contains("Leverage"), log(s));
    }

    /** The action card is replaced before Approximation of Loyalty can be played (ANK 20181208). */
    @Test
    void approximationOfLoyaltyAfterReplacing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jessica", 5);
        s.ready("Bob", "Angel", 2);
        s.hand("Anna", "Approximation of Loyalty", "Descent into Darkness");
        s.library("Anna", "Nod");
        s.turn("Anna", Phase.MINION).answer("Anna: Jessica plays Descent into Darkness [obt]");
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Approximation of Loyalty")), s.labels().toString());
        assertTrue(s.g.player(0).zone(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Nod")), log(s));
    }

    // ---- Instinctive Reaction ------------------------------------------------------------------------------------

    /** [ANI]'s maneuver comes again when the vampire blocks a second time after Form of Mist (LSJ 20010814-2). */
    @Test
    void instinctiveReactionSecondBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Devin Bisley", 5);
        s.hand("Bob", "Instinctive Reaction", "Eyes of Argus", "Spirit's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Indira hunts", "Bob: Devin Bisley blocks", "Bob: play Instinctive Reaction [ANI]",
                "Anna: Form of Mist [PRO]", "Anna: yes",
                "Bob: play Eyes of Argus [AUS]", "Bob: Devin Bisley blocks", "Bob: play Spirit's Touch [aus]",
                "Bob: use an optional maneuver");
        assertEquals(2, s.g.log.stream().filter(l -> l.startsWith("Indira is blocked by Devin Bisley")).count(), log(s));
        assertTrue(s.g.log.contains("Devin Bisley maneuvers to long range"), log(s));
    }

    /** [ANI]'s maneuver is for the block's combat only, not a combat queued after it (Psyche!) (LSJ 20010813). */
    @Test
    void instinctiveReactionNotInTheQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anvil", 5);
        s.hand("Anna", "Psyche!");
        s.ready("Bob", "Devin Bisley", 5);
        s.hand("Bob", "Instinctive Reaction");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil hunts", "Bob: Devin Bisley blocks", "Bob: play Instinctive Reaction [ANI]",
                "Anna: pass", "Anna: play Psyche! [CEL] with");
        assertTrue(s.g.log.contains("the queued combat begins"), log(s));
        int psyche = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Psyche! [CEL]"))) {
                psyche = i;
            }
        }
        assertTrue(psyche >= 0, log(s));
        assertTrue(s.asked.subList(0, psyche).stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("optional maneuver"))),
                s.asked.toString());
        assertTrue(s.asked.subList(psyche + 1, s.asked.size()).stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("optional maneuver"))), s.asked.toString());
    }

    // ---- Games of Instinct ---------------------------------------------------------------------------------------

    /** The blood comes after the combat has ended (LSJ 20100324). */
    @Test
    void gamesOfInstinctAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int julius = s.ready("Anna", "Dr. Julius Sutphen", 2);
        int anson = s.ready("Bob", "Anson", 0);
        s.hand("Anna", "Games of Instinct");
        s.turn("Anna", Phase.MINION).run("Anna: Dr. Julius Sutphen plays Games of Instinct", "Anna: Anson");
        assertEquals(Zone.TORPOR, s.c(anson).zone, log(s));
        assertEquals(5, s.c(julius).counters, log(s));
    }

    // ---- Songs of the Distant Vitae ------------------------------------------------------------------------------

    /** A hunt that gained no blood is not a successful hunt: no +1 bleed (LSJ 20050720-2). */
    @Test
    void songsOfTheDistantVitaeUnsuccessfulHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mukhtar = s.ready("Anna", "Mukhtar Bey", 7);
        s.ready("Bob", "Anson", 3);
        s.pool("Bob", 20);
        s.hand("Anna", "Foul Blood", "Songs of the Distant Vitae");
        s.turn("Bob", Phase.MINION, 5).run("Bob: Anson hunts", "Anna: Foul Blood [qui]");
        assertTrue(log(s).contains("Foul Blood"), log(s));
        s.c(mukhtar).locked = false;
        s.turn("Anna", Phase.MINION, 6).run("Anna: Mukhtar Bey plays Songs of the Distant Vitae [QUI]");
        assertEquals(19, s.pool("Bob"), log(s));
    }

    /** Smoke and Mirrors [chi]'s maneuver comes with a successful block, in the block's combat (LSJ 20010813). */
    @Test
    void smokeAndMirrorsManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        int danielle = s.ready("Anna", "Danielle Diron", 4);
        s.c(danielle).sect = "Anarch";
        s.hand("Anna", "Smoke and Mirrors");
        s.ready("Bob", "Trevon Parker", 6);
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Danielle Diron bleeds Bob", "Bob: Trevon Parker blocks", "Anna: Smoke and Mirrors [chi]",
                "Bob: play Eyes of Argus [aus]", "Anna: use an optional maneuver");
        assertTrue(s.g.log.contains("Danielle Diron is blocked by Trevon Parker"), log(s));
        assertTrue(s.g.log.contains("Danielle Diron maneuvers to long range"), log(s));
    }

    /** Veil of Darkness doesn't touch an ally playing a Potence card as a vampire (LSJ 20050606). */
    @Test
    void veilOfDarknessNotForAllies() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        int thug = s.card("Bob", "Ghouled Street Thug", Zone.READY);
        s.c(thug).counters = 3;
        s.card("Bob", "Veil of Darkness", Zone.IN_PLAY);
        s.library("Bob", "Nod");
        s.hand("Bob", "Torn Signpost");
        s.turn("Anna", Phase.MINION).run("Anna: Anson bleeds Bob", "Bob: Ghouled Street Thug blocks", "Bob: Torn Signpost [pot]");
        assertTrue(log(s).contains("Torn Signpost"), log(s));
        assertTrue(s.g.log.stream().noneMatch(l -> l.contains("reveals")), log(s));
        assertEquals(0, s.c(thug).kinds.getOrDefault("veil", 0), log(s));
    }

    /** Scattershot's +2 is the strike's damage, with its properties: Kevlar Vest prevents it as weapon damage (TOM 19960225). */
    @Test
    void scattershotIsTheStrikesDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 8);
        s.on("Anna", ".44 Magnum", anson);
        s.hand("Anna", "Scattershot");
        int angel = s.ready("Bob", "Angel", 6);
        s.on("Bob", "Kevlar Vest", angel);
        s.turn("Anna", Phase.MINION).run("Anna: Anson bleeds Bob", "Bob: Angel blocks", "Anna: pass", "Anna: .44 Magnum: 2R", "Anna: Scattershot",
                "Bob: use Kevlar Vest");
        assertTrue(log(s).contains("Scattershot"), log(s));
        assertEquals(4, s.c(angel).counters, log(s)); // 2 + 2, all gun strike damage, so the vest prevents 2 of it
        assertTrue(s.g.log.contains("Angel prevents 2 damage"), log(s));
    }
}
