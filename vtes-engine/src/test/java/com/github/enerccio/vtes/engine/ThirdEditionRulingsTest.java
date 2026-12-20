package com.github.enerccio.vtes.engine;

import java.util.List;
import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Third Edition's cards (docs/design.md, Milestones: Third Edition). */
class ThirdEditionRulingsTest {

    /** Black Forest Base: once each turn, even when the first attempt was blocked (LSJ 20091224). */
    @Test
    void blackForestBaseOnceEvenIfBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Black Forest Base", Zone.IN_PLAY);
        s.ready("Anna", "Hektor", 5);
        s.ready("Anna", "Antón de Concepción", 5);
        s.ready("Bob", "Kurt Densch", 5);
        s.hand("Bob", "Enhanced Senses");
        s.turn("Anna", Phase.MINION).run("Anna: Hektor calls a referendum on Black Forest Base", "Bob: Kurt Densch blocks",
                "Bob: Enhanced Senses");
        assertTrue(log(s).contains("is blocked by Kurt Densch"), log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("calls a referendum on Black Forest Base")), s.labels() + log(s));
    }

    /** Blade of Enoch: a younger vampire may equip it but cannot strike with it (LSJ 20030607). */
    @Test
    void bladeOfEnochYoungerEquipsCannotStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Blade of Enoch");
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Blade of Enoch")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        int tamo = t.ready("Anna", "Tamoszius", 5);
        t.on("Anna", "Blade of Enoch", tamo);
        t.ready("Bob", "Hektor", 5);
        t.turn("Bob", Phase.MINION).run("Bob: Hektor bleeds Anna", "Anna: Tamoszius blocks");
        assertTrue(t.asked("Anna", null).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("strength+1")), log(t));
    }

    /** Cheval de Bataille: vampires that voted against before it was played burn 1 blood too (RTR 19951110). */
    @Test
    void chevalDeBatailleEarlierVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Antón de Concepción", 4);
        int h = s.ready("Bob", "Hektor", 4);
        s.hand("Anna", "Kine Resources Contested", "Cheval de Bataille");
        s.turn("Anna", Phase.MINION).run("Anna: Antón de Concepción plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: Hektor: 1 ballot against", "Anna: play Cheval de Bataille");
        assertEquals(3, s.c(h).counters, log(s));
    }

    /** Frontal Assault: two in play, each gives its pool (LSJ 20061018). */
    @Test
    void frontalAssaultStacks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Frontal Assault", Zone.IN_PLAY);
        s.card("Anna", "Frontal Assault", Zone.IN_PLAY);
        int t = s.ready("Bob", "Tamoszius", 4);
        s.turn("Anna", Phase.MINION);
        int before = s.pool("Anna");
        s.g.sendToTorpor(t);
        s.run();
        assertEquals(before + 2, s.pool("Anna"), log(s));
    }

    /** Gurchon Hall: two ready vampires are needed to gain blood (PIB 20130221). */
    @Test
    void gurchonHallNeedsTwo() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Gurchon Hall", Zone.IN_PLAY);
        int a = s.ready("Anna", "Antón de Concepción", 4);
        s.turn("Anna", Phase.UNLOCK).run();
        if (s.labels().stream().anyMatch(l -> l.contains("Gurchon Hall"))) {
            s.run("Anna: use Gurchon Hall");
        }
        assertEquals(4, s.c(a).counters, log(s));
    }

    /** NRA PAC: a minion that equipped while it was in play unlocks at the end of the turn, PAC gone or not (LSJ 20080619). */
    @Test
    void nraPacUnlocksEvenIfGone() {
        Scenario s = Scenario.table("Anna", "Bob");
        int pac = s.card("Anna", "NRA PAC", Zone.IN_PLAY);
        int t = s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Antón de Concepción", 4);
        s.hand("Anna", ".44 Magnum");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius equips with .44 Magnum");
        assertTrue(s.c(t).locked, log(s));
        s.g.burn(pac);
        s.run("Anna: end the minion phase", "Anna: end the influence phase");
        assertFalse(s.c(t).locked, log(s));
    }

    /** NRA PAC: no effect on an equip action made before it came into play (LSJ 20061218). */
    @Test
    void nraPacNotForEarlierEquips() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Antón de Concepción", 4);
        s.hand("Anna", ".44 Magnum");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius equips with .44 Magnum");
        s.card("Anna", "NRA PAC", Zone.IN_PLAY);
        s.run("Anna: end the minion phase", "Anna: end the influence phase");
        assertTrue(s.c(t).locked, log(s));
    }

    /** Jaggedy Andy: with too few cards, his controller discards as many as they can (ANK 20211010). */
    @Test
    void jaggedyAndyDiscardsWhatThereIs() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Jaggedy Andy", 3);
        s.hand("Anna", "Deflection");
        s.turn("Anna", Phase.MINION);
        s.g.sendToTorpor(a);
        s.run();
        assertTrue(log(s).contains("Anna discards Deflection at random"), log(s));
    }

    /** Hukros: one card in each unlock phase, as many as you like over the turns (LSJ 20070320-2). */
    @Test
    void hukrosAccumulates() {
        Scenario s = Scenario.table("Anna", "Bob");
        int h = s.ready("Anna", "Hukros", 4);
        s.hand("Anna", "Deflection", "Conditioning");
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Hukros", "Anna: Deflection");
        s.turn("Anna", Phase.UNLOCK, 3).run("Anna: use Hukros", "Anna: Conditioning");
        assertEquals(2, s.c(h).stored.size(), log(s));
    }

    /** Raphael Catarari: unlocking comes first, so a blood gained later in the unlock phase doesn't unlock him (LSJ 20060911). */
    @Test
    void raphaelUnlocksFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int r = s.ready("Anna", "Raphael Catarari", 3);
        s.c(r).locked = true;
        s.card("Anna", "Gurchon Hall", Zone.IN_PLAY);
        s.ready("Anna", "Hektor", 4);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Gurchon Hall");
        assertTrue(s.c(r).locked, log(s));
    }

    /** Young Bloods: a vampire with only 1 blood may be chosen, and burns it (LSJ 20070213). */
    @Test
    void youngBloodsOneBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Young Bloods", Zone.READY);
        int t = s.ready("Bob", "Tamoszius", 1);
        s.c(t).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: Young Bloods action: burn blood", "Anna: Bob", "Anna: Tamoszius");
        assertEquals(0, s.c(t).counters, s.labels() + log(s));
    }

    /** Young Bloods: burned by a strike, their blood comes after strike resolution, too late to mend that strike (LSJ 20080212). */
    @Test
    void youngBloodsBloodAfterStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int yb = s.card("Anna", "Young Bloods", Zone.READY);
        s.c(yb).counters = 1;
        int t = s.ready("Bob", "Tamoszius", 1);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds Anna", "Anna: Young Bloods blocks");
        assertEquals(Zone.TORPOR, s.c(t).zone, log(s));
        assertEquals(2, s.c(t).counters, log(s));
    }

    /** Aksinya Daclau: her redirect comes only once blocks are declined (LSJ 20000507). */
    @Test
    void aksinyaAfterBlocksDeclined() {
        Scenario s = Scenario.table("Anna", "Bob", "Cal");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Aksinya Daclau", 4);
        s.hand("Bob", "Gurchon Hall");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: no block", "Bob: use Aksinya Daclau",
                "Bob: Cal", "Bob: Gurchon Hall");
        assertTrue(s.asked("Bob", "action.block").stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Aksinya Daclau") && !o.label().contains("block")), log(s));
        assertTrue(log(s).contains("Cal"), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Armin Brenner: his pool comes after the referendum's effects, an oust included (LSJ 20090115-2). */
    @Test
    void arminAfterTheOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Cal");
        s.ready("Anna", "Armin Brenner", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.pool("Bob", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Armin Brenner plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Cal", "Anna: 1 point to Cal",
                "Anna: Armin Brenner: 2 votes for", "Anna: done voting", "Anna: yes");
        String l = log(s);
        int oust = l.indexOf("Bob is ousted");
        int gain = l.lastIndexOf("gains 1 pool");
        assertTrue(oust >= 0 && gain > oust, l);
    }

    /** Fabrizia Contreraz: -2 votes only while the prey controls no ready Camarilla vampire (PIB 20150713). */
    @Test
    void fabriziaVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int f = s.ready("Anna", "Fabrizia Contreraz", 4);
        s.ready("Bob", "Catherine du Bois", 4);
        assertEquals(2, s.g.votes(f), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int g = t.ready("Anna", "Fabrizia Contreraz", 4);
        t.ready("Bob", "Hektor", 4);
        assertEquals(0, t.g.votes(g), log(t));
    }

    /** White Lily: she equips only in a combat she is in (ANK 20221021). */
    @Test
    void whiteLilyOnlyInHerCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "White Lily", 4);
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", ".44 Magnum");
        s.ready("Bob", "Hektor", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Hektor bleeds Anna", "Anna: Tamoszius blocks");
        assertTrue(s.asked("Anna", null).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("use White Lily")), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int w = t.ready("Anna", "White Lily", 4);
        t.hand("Anna", ".44 Magnum");
        t.ready("Bob", "Hektor", 4);
        t.turn("Bob", Phase.MINION).run("Bob: Hektor bleeds Anna", "Anna: White Lily blocks", "Anna: use White Lily", "Anna: .44 Magnum");
        assertTrue(t.g.cards.stream().anyMatch(c -> c.host == w && t.g.name(c.iid).equals(".44 Magnum")), log(t));
    }

    /** Waxen Poetica: not burned when combat ends before it resolves (LSJ 20001127-2). */
    @Test
    void waxenPoeticaStaysAfterMajesty() {
        Scenario s = Scenario.table("Anna", "Bob");
        int h = s.ready("Anna", "Hektor", 4);
        int w = s.on("Anna", "Waxen Poetica", h);
        s.ready("Bob", "Catherine du Bois", 4);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Hektor bleeds Bob", "Bob: Catherine du Bois blocks",
                "Anna: Waxen Poetica", "Bob: strike with Majesty");
        assertEquals(h, s.c(w).host, log(s));
    }

    /** New Management: a location's requirements do not apply to taking it (TOM 19960226-1). */
    @Test
    void newManagementIgnoresRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "New Management");
        int b = s.card("Bob", "Black Forest Base", Zone.IN_PLAY);
        s.ready("Bob", "Hektor", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays New Management", "Anna: Black Forest Base");
        assertEquals(s.seat("Anna"), s.g.controller(b), log(s));
        assertEquals(Zone.IN_PLAY, s.c(b).zone, log(s));
    }

    /** New Management: may take your own location (LSJ 20080803-2). */
    @Test
    void newManagementOwnLocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "New Management");
        s.card("Anna", "Black Forest Base", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("New Management")), s.labels().toString());
    }

    /** Yawp Court: the action's cost is paid before Yawp Court is locked (LSJ 20080201). */
    @Test
    void yawpCourtAfterTheCost() {
        Scenario s = Scenario.table("Anna", "Bob", "Cal");
        int anson = s.ready("Anna", "Anson", 4);
        s.hand("Anna", "Camarilla's Iron Fist");
        s.card("Bob", "Yawp Court", Zone.IN_PLAY);
        s.ready("Bob", "Antón de Concepción", 6);
        s.turn("Anna", Phase.MINION).until("Anna: Anson plays Camarilla's Iron Fist");
        s.until("Bob: use Yawp Court");
        assertEquals(3, s.c(anson).counters, "the blood paid as the action succeeds, before Yawp Court: " + log(s));
    }

    /** Yawp Court: Rötschreck on the acting vampire ends combat before its torpor, so the Sabbat vampire takes its 2
     *  damage, and there is no referendum (LSJ 20080821). */
    @Test
    void yawpCourtAndRotschreck() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamo = s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Kine Resources Contested");
        s.card("Bob", "Yawp Court", Zone.IN_PLAY);
        int anton = s.ready("Bob", "Antón de Concepción", 8);
        s.on("Bob", "Flamethrower", anton);
        s.hand("Bob", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: use Yawp Court",
                "Bob: Antón de Concepción", "Bob: Flamethrower", "Bob: play Rötschreck", "Bob: Tamoszius",
                "Anna: resolve Rötschreck's effect next");
        assertEquals(Zone.TORPOR, s.c(tamo).zone, log(s) + DeckRulingsTest.asked(s));
        assertTrue(log(s).contains("no referendum"), log(s));
        assertEquals(6, s.c(anton).counters, log(s));
    }

    /** Botched Move: against any combat card, one played at the end of the round too (LSJ 20070214). */
    @Test
    void botchedMoveAtTheEndOfTheRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Botched Move");
        int h = s.ready("Bob", "Hektor", 5);
        s.on("Bob", ".44 Magnum", h);
        s.hand("Bob", "Disarm");
        s.library("Bob", "Disarm", "Dodge");
        s.turn("Bob", Phase.MINION).run("Bob: Hektor bleeds Anna", "Anna: Tamoszius blocks", "Bob: .44 Magnum: 2R damage",
                "Bob: play Disarm [pot]", "Bob: Tamoszius", "Anna: Botched Move");
        assertTrue(log(s).contains("Disarm is cancelled"), log(s));
        assertEquals(3, s.c(h).counters, log(s));
    }

    /** Conrad Adoula: a card of two types counts as the type it is played as: a combat card is no reaction (PIB 20150924-2). */
    @Test
    void conradTwoTypeCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Conrad Adoula", 6);
        int andrei = s.ready("Bob", "Andrei Puxon", 4);
        s.hand("Bob", "Fata Amria");
        s.turn("Anna", Phase.MINION).run("Anna: Conrad Adoula bleeds Bob", "Bob: Andrei Puxon blocks", "Bob: Fata Amria");
        assertTrue(log(s).contains("Fata Amria"), log(s));
        assertEquals(2, s.c(andrei).counters, log(s));
    }

    /** Yawp Court: with a new combat after the first, its damage comes between the two, and the referendum after both
     *  (ANK 20180910-1, LSJ 20060903). */
    @Test
    void yawpCourtBetweenTwoCombats() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.hand("Anna", "Kine Resources Contested", "Psyche!");
        s.card("Bob", "Yawp Court", Zone.IN_PLAY);
        s.ready("Bob", "Antón de Concepción", 8);
        s.turn("Anna", Phase.MINION).until("Anna: Tamoszius plays Kine Resources Contested");
        s.until("Bob: use Yawp Court");
        s.until("Bob: Antón de Concepción");
        // passes everything until Psyche! [CEL] is offered (the label match would take [cel] in the press step)
        for (int guard = 0; guard < 200; guard++) {
            Question q = s.pending();
            var o = q.options().stream().filter(x -> x.label().contains("Psyche! [CEL]")).findFirst();
            if (o.isPresent()) {
                s.g.answer(o.get().id());
                break;
            }
            s.g.answer(q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        s.run();
        String l = log(s);
        int first = l.indexOf("combat ends");
        int damage = l.indexOf("Antón de Concepción takes 2 damage");
        int second = l.indexOf("combat ends", first + 1);
        assertTrue(first >= 0 && damage > first && second > damage, l);
        assertTrue(l.indexOf("referendum:") > second || !l.contains("referendum:"), l);
    }

    /** Lord Aaron Wesley Wilkshire: the Methuselah playing the frenzy card chooses blood or pool for the extra cost (LSJ 20060831). */
    @Test
    void lordAaronBloodOrPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lord Aaron Wesley Wilkshire", 6);
        int h = s.ready("Bob", "Antón de Concepción", 5);
        s.hand("Bob", "Drawing Out the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Lord Aaron Wesley Wilkshire bleeds Bob", "Bob: Antón de Concepción blocks",
                "Bob: play Drawing Out the Beast [ani]", "Bob: burn 1 blood");
        assertEquals(30, s.pool("Bob"), log(s));
        assertTrue(s.c(h).counters <= 4, log(s));
        assertTrue(log(s).contains("Drawing Out the Beast"), log(s));
    }

    /** Winged Second: the Second is not in combat (LSJ 20051126-2). */
    @Test
    void wingedSecondNotInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int cedric = s.ready("Anna", "Cedric", 5);
        s.hand("Anna", "Winged Second");
        s.ready("Bob", "Hektor", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hektor blocks", "Anna: Winged Second");
        assertTrue(log(s).contains("Winged Second"), log(s));
        assertTrue(s.g.lastCombat != null && s.g.lastCombat.side(cedric) < 0, log(s));
        assertTrue(s.c(cedric).locked, log(s));
    }

    /** Zhenga: allies brought in by her ability, one after another in her order, from hand (LSJ 20070707). */
    @Test
    void zhengaOrdersHerAllies() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Zhenga", 5);
        s.hand("Anna", "Hellhound", "Carlton Van Wyk", "Caiaphas Smith");
        s.turn("Anna", Phase.MINION).run("Anna: Zhenga recruits Hellhound", "Anna: burn X blood",
                "Anna: yes", "Anna: Caiaphas Smith");
        long allies = s.g.cards.stream().filter(c -> c.zone == Zone.READY && List.of("Hellhound", "Caiaphas Smith")
                .contains(s.g.name(c.iid))).count();
        assertEquals(2, allies, log(s));
        assertTrue(s.g.cards.stream().anyMatch(c -> s.g.name(c.iid).equals("Carlton Van Wyk") && c.zone == Zone.HAND), log(s));
        assertTrue(log(s).indexOf("Hellhound") < log(s).indexOf("Caiaphas Smith"), log(s));
    }

    /** Gran Madre di Dio: equipment while not in play, so a unique one: no second copy while one is in play (RTR 20111202). */
    @Test
    void granMadreIsUniqueEquipmentInHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Gran Madre di Dio, Italy");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("equips with Gran Madre")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 5);
        t.card("Anna", "Gran Madre di Dio, Italy", Zone.IN_PLAY);
        t.hand("Anna", "Gran Madre di Dio, Italy");
        t.turn("Anna", Phase.MINION);
        assertTrue(t.labels().stream().noneMatch(l -> l.contains("equips with Gran Madre")), t.labels().toString());
    }

    /** Martinelli's Ring: its bearer can't use a Serpentis card on itself (Mummify, LSJ 20080212). */
    @Test
    void martinellisRingNoSerpentisOnItself() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Zhenga", 5);
        s.on("Anna", "Martinelli's Ring", v);
        s.hand("Anna", "Mummify");
        s.ready("Bob", "Hektor", 5);
        s.turn("Anna", Phase.MINION).until("Anna: Zhenga bleeds Bob");
        s.until("Bob: Hektor blocks");
        s.run();
        assertTrue(log(s).contains("Zhenga strikes: hand strike"), log(s));
        assertTrue(s.g.cards.stream().anyMatch(c -> s.g.name(c.iid).equals("Mummify") && c.zone == Zone.HAND), log(s));
    }
}
