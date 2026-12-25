package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Legacies of Blood's cards, and of earlier cards that waited for them, a scenario each. */
class LegaciesOfBloodRulingsTest {

    static boolean logged(Scenario s, String text) {
        return s.g.log.stream().anyMatch(l -> l.contains(text));
    }

    static List<String> handNames(Scenario s, int seat) {
        return s.g.player(seat).zone(Zone.HAND).stream().map(s.g::name).toList();
    }

    /** Ugadja (Laibon, [ABO] [POT]) with a 1-life ally of Bob's, his prey, to burn; a Master: Discipline card if named. */
    static Scenario ugadja(String master, String... hand) {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        if (master != null) {
            s.on("Anna", master, u);
        }
        s.ready("Bob", "Gypsies", 1);
        s.hand("Anna", hand);
        return s;
    }

    /**
     * A directed action that burns an ally counts as a (D) action burning an ally (ANK 20220507): Predator's
     * Transformation [ABO] after Brick Laying [POT]'s damage burns Bob's ally.
     */
    @Test
    void brickLayingBurnsAnAlly() {
        Scenario s = ugadja(null, "Brick Laying", "Predator's Transformation");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja plays Brick Laying [POT]", "Anna: Bob", "Anna: Gypsies", "Anna: lock",
                "Anna: Predator's Transformation [ABO] \"as a (D) action\"");
        assertTrue(s.g.player(1).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Gypsies")), log(s));
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Cryptic Mission [tha]: its unpreventable damage burns the ally, a (D) action burning an ally (ANK 20220507). */
    @Test
    void crypticMissionBurnsAnAlly() {
        Scenario s = ugadja("Thaumaturgy", "Cryptic Mission", "Predator's Transformation");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja plays Cryptic Mission [tha]", "Anna: Bob", "Anna: Gypsies", "Anna: Predator's Transformation [ABO] \"as a (D) action\"");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Jar the Soul [NEC]: the life burned burns the ally, a (D) action burning an ally (ANK 20220507). */
    @Test
    void jarTheSoulBurnsAnAlly() {
        Scenario s = ugadja("Necromancy", "Jar the Soul", "Predator's Transformation");
        s.on("Anna", "Necromancy", s.g.player(0).zone(Zone.READY).getFirst()); // the second: superior
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja plays Jar the Soul [NEC]", "Anna: Bob", "Anna: Gypsies", "Anna: Predator's Transformation [ABO] \"as a (D) action\"");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Consignment to Duat [ser]: the life stolen burns the ally, a (D) action burning an ally (ANK 20220507). */
    @Test
    void consignmentToDuatBurnsAnAlly() {
        Scenario s = ugadja("Serpentis", "Consignment to Duat", "Predator's Transformation");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja plays Consignment to Duat [ser]", "Anna: Bob", "Anna: Gypsies", "Anna: Predator's Transformation [ABO] \"as a (D) action\"");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** A directed action that burns nothing gives Predator's Transformation [ABO] nothing to answer. */
    @Test
    void predatorsTransformationNeedsTheBurn() {
        Scenario s = ugadja(null, "Brick Laying", "Predator's Transformation");
        s.c(s.g.player(1).zone(Zone.READY).getFirst()).counters = 3;
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja plays Brick Laying [POT]", "Anna: Bob", "Anna: Gypsies", "Anna: lock");
        assertTrue(s.asked("Anna", null).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("[ABO]")), log(s));
    }

    /**
     * Predator's Transformation [abo] and Squirrel Balance [cel] are played as the action is announced, before any
     * other action modifier or reaction (ANK 20190425), and the action card is replaced before (ANK 20181208).
     */
    @Test
    void asAnnouncedComesFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        s.on("Anna", "Celerity", u);
        s.ready("Bob", "Gypsies", 1);
        s.hand("Anna", "Brick Laying", "Predator's Transformation", "Squirrel Balance");
        s.library("Anna", "Dodge", "Dodge", "Dodge");
        s.turn("Anna", Phase.MINION).until("Anna: Ugadja plays Brick Laying [pot]");
        s.answer("Anna: Bob").answer("Anna: Gypsies");
        s.until("Anna: Predator's Transformation [abo]");
        assertTrue(handNames(s, 0).contains("Dodge"), log(s)); // Brick Laying already replaced
        s.run("Anna: lock");
        List<String> kinds = s.asked("Anna", null).stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Squirrel Balance"))).map(Question::kind).distinct().toList();
        assertEquals(List.of("action.announced"), kinds, log(s)); // only in the announcement round
    }

    /**
     * The first effect to set the range wins (PIB 20120214): Squirrel Balance [cel], played as the action is announced,
     * before Asanbonsam Ghoul's block.
     */
    @Test
    void squirrelBalanceBeforeAsanbonsam() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matata", 8);
        s.ready("Bob", "Asanbonsam Ghoul", 3);
        s.hand("Anna", "Squirrel Balance");
        s.turn("Anna", Phase.MINION).run("Anna: Matata bleeds", "Anna: Squirrel Balance [cel]", "Bob: Asanbonsam Ghoul blocks");
        assertTrue(logged(s, "the round is at long range"), log(s));
    }

    /** Asanbonsam Ghoul's block sets the first round before Neutral Guard [obe]'s each round (PIB 20120214). */
    @Test
    void asanbonsamBeforeNeutralGuard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saulot, The Wanderer", 4);
        s.ready("Bob", "Asanbonsam Ghoul", 3);
        s.hand("Anna", "Neutral Guard");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer bleeds Bob", "Anna: play Neutral Guard [obe]",
                "Bob: Asanbonsam Ghoul blocks");
        assertTrue(logged(s, "the round is at close range"), log(s));
    }

    /** Sniper Rifle: when another effect set the range, its bearer is not committed to the rifle (RTR 20020501). */
    @Test
    void sniperRifleNotCommittedWhenAnotherSetsTheRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matata", 8);
        int b = s.ready("Bob", "Ayelech", 7);
        s.on("Bob", "Sniper Rifle", b);
        s.hand("Anna", "Squirrel Balance");
        s.turn("Anna", Phase.MINION).run("Anna: Matata bleeds", "Anna: Squirrel Balance [cel]", "Bob: Ayelech blocks");
        assertTrue(logged(s, "the round is at long range"), log(s));
        assertTrue(s.asked("Bob", "combat.strike").stream().flatMap(q -> q.options().stream())
                .anyMatch(o -> o.label().contains("hand strike")), log(s));
    }

    static int cardId(Scenario s, String name) {
        return Scenario.byName(name).id();
    }

    static boolean onIt(Scenario s, String name, int host) {
        return s.c(host).attached.stream().anyMatch(c -> s.g.name(c).equals(name));
    }

    /**
     * Bima: the Discipline need not be announced as he is played, and the replacement card may be the one put on him
     * (PIB 20150418); Abombwe goes on him though he is no Laibon, the requirements ignored when a card is not played in
     * the normal way (LSJ 20051116-2), and he plays [abo] cards as a vampire.
     */
    @Test
    void bimaTakesHisReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ahmose Chambers", 3);
        s.hand("Anna", "Bima", "Predator's Transformation");
        s.library("Anna", "Abombwe", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Ahmose Chambers recruits Bima", "Anna: from hand", "Anna: Abombwe");
        int bima = s.g.player(0).zone(Zone.READY).stream().filter(c -> s.g.name(c).equals("Bima")).findFirst()
                .orElseThrow(() -> new AssertionError(log(s)));
        assertTrue(onIt(s, "Abombwe", bima), log(s));
        s.c(bima).locked = false;
        s.turn("Anna", Phase.MINION, 6).run("Anna: Bima bleeds", "Anna: Predator's Transformation [abo]");
        assertTrue(logged(s, "play Predator's Transformation [abo] with Bima"), log(s));
    }

    /** Bima: "that Discipline" is the card on him; with it gone, he plays no card requiring it (LSJ 20071006). */
    @Test
    void bimaWithoutHisCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ahmose Chambers", 3);
        int bima = s.ready("Anna", "Bima", 2);
        int abo = s.on("Anna", "Abombwe", bima);
        s.hand("Anna", "Predator's Transformation");
        s.g.burn(abo);
        s.turn("Anna", Phase.MINION).run("Anna: Bima bleeds");
        assertTrue(s.asked("Anna", null).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Predator's Transformation")), log(s));
    }

    /** Orun: a vampire with several Oruns burns one after a bleed for more than 2 (LSJ 20090603). */
    @Test
    void orunBurnsOneAtATime() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        s.on("Anna", "Orun", u);
        s.on("Anna", "Orun", u);
        s.hand("Anna", "Conditioning");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja bleeds", "Anna: Conditioning [dom]");
        assertEquals(1, s.c(u).attached.stream().filter(c -> s.g.name(c).equals("Orun")).count(), log(s));
    }

    /** Orun: the votes don't stack per card, 1 for every three Oruns together (LSJ 20051204, LSJ 20090623). */
    @Test
    void orunVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Socrate Cidibe", 5);
        s.on("Anna", "Orun", v);
        s.on("Anna", "Orun", v);
        assertEquals(0, s.g.votes(v), log(s));
        s.on("Anna", "Orun", v);
        assertEquals(1, s.g.votes(v), log(s));
        assertEquals(6, s.g.capacityForOthers(v), log(s)); // 2 for each
    }

    /**
     * Orun: the capacity counts for a card played before it (Aranthebes, LSJ 20051110), +2 for each Orun
     * (LSJ 20060407); a vampire no longer Laibon has none of it (ANK 20221208).
     */
    @Test
    void orunCapacityForAranthebes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Kamaria", 3);
        s.card("Bob", "Aranthebes, The Immortal", Zone.IN_PLAY);
        s.on("Anna", "Orun", k);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Kamaria bleeds");
        assertEquals(pool - 1, s.pool("Bob"), log(s)); // capacity 5 for Aranthebes: no -1 bleed

        Scenario t = Scenario.table("Anna", "Bob");
        int k2 = t.ready("Anna", "Kamaria", 3);
        t.card("Bob", "Aranthebes, The Immortal", Zone.IN_PLAY);
        t.on("Anna", "Orun", k2);
        t.c(k2).sect = "Anarch";
        int pool2 = t.pool("Bob");
        t.turn("Anna", Phase.MINION).run("Anna: Kamaria bleeds");
        assertEquals(pool2, t.pool("Bob"), log(t)); // not Laibon: capacity 3, -1 bleed
    }

    /** Orun: a (D) action entering combat burns the Orun only after combat (ANK 20240809). */
    @Test
    void orunBurnsAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        int orun = s.on("Anna", "Orun", u);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Harass", "Dodge");
        s.turn("Anna", Phase.MINION).until("Anna: Ugadja plays Harass");
        s.answer("Anna: Ayelech");
        s.until("Anna: hand strike");
        assertTrue(onIt(s, "Orun", u), log(s));
        s.run();
        assertEquals(Zone.ASH_HEAP, s.c(orun).zone, log(s));
    }

    /** Mata Hari: no Orun or Aye on her while she is not a Laibon (LSJ 20110611). */
    @Test
    void mataHariTakesNoOrun() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mata Hari", 7);
        s.ready("Anna", "Kamaria", 3);
        s.hand("Anna", "Orun", "Aye");
        s.turn("Anna", Phase.MASTER).run("Anna: Orun");
        assertEquals(List.of("Kamaria"), s.pending().options().stream().map(Question.Option::label).toList(), log(s));
        s.run("Anna: Kamaria");
        assertTrue(s.asked("Anna", null).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Mata Hari") && !o.id().startsWith("redmark")), log(s));
        assertTrue(s.g.player(0).zone(Zone.READY).stream().filter(v -> s.g.name(v).equals("Kamaria"))
                .anyMatch(v -> onIt(s, "Orun", v)), log(s));
    }

    /**
     * Bind the Night-Walker: the action ends at once, nothing more played in it (RTR 20180719), and it reached
     * resolution: not the same action again (ANK 20211015).
     */
    @Test
    void bindTheNightWalker() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        int k = s.ready("Bob", "Kamaria", 3);
        s.on("Bob", "Kerrie", k);
        s.hand("Anna", "Brick Laying", "Brick Laying");
        s.hand("Bob", "Bind the Night-Walker");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja plays Brick Laying [pot]", "Anna: Bob", "Anna: Kamaria",
                "Bob: Bind the Night-Walker");
        assertTrue(s.c(k).attached.size() >= 1 && !s.c(k).locked, log(s));
        int bind = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Bind the Night-Walker"))) {
                bind = i;
            }
        }
        assertTrue(s.asked.subList(bind + 1, s.asked.size()).stream().allMatch(q -> q.kind().startsWith("minion")
                || q.kind().startsWith("discard")), log(s));
        assertFalse(s.g.mayTake(u, "card:" + cardId(s, "Brick Laying")), log(s));
    }

    /**
     * Tangle Atropos' Hand: the action ends at once, nothing more played in it (RTR 20180719); it did not reach
     * resolution, so the same action may be taken again (LSJ 20070709), but not once it was blocked and continued (Form
     * of Mist [PRO], ANK 20210124).
     */
    @Test
    void tangleTheSameActionAgain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int x = s.ready("Anna", "Xaviar", 8);
        s.ready("Bob", "Kamaria", 3);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Brick Laying", "Tangle Atropos' Hand");
        s.turn("Anna", Phase.MINION).run("Anna: Xaviar plays Brick Laying [pot]", "Anna: Bob", "Anna: Kamaria",
                "Bob: Ayelech blocks", "Anna: Tangle Atropos' Hand [pot]");
        assertFalse(s.c(x).locked, log(s));
        assertTrue(s.g.mayTake(x, "card:" + cardId(s, "Brick Laying")), log(s));
        int tangle = 0;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Tangle"))) {
                tangle = i;
            }
        }
        assertTrue(s.asked.subList(tangle + 1, s.asked.size()).stream().allMatch(q -> q.kind().startsWith("minion")
                || q.kind().startsWith("discard")), log(s)); // nothing more in the action

        Scenario t = Scenario.table("Anna", "Bob");
        int x2 = t.ready("Anna", "Xaviar", 8);
        t.ready("Bob", "Kamaria", 3);
        t.ready("Bob", "Ayelech", 3);
        t.hand("Anna", "Brick Laying", "Tangle Atropos' Hand", "Form of Mist");
        t.turn("Anna", Phase.MINION).run("Anna: Xaviar plays Brick Laying [pot]", "Anna: Bob", "Anna: Kamaria",
                "Bob: Ayelech blocks", "Anna: Form of Mist [PRO]", "Anna: yes", "Bob: Kamaria blocks",
                "Anna: Tangle Atropos' Hand [pot]");
        assertTrue(logged(t, "Tangle"), log(t));
        assertFalse(t.g.mayTake(x2, "card:" + cardId(t, "Brick Laying")), log(t));
    }

    /** Tangle Atropos' Hand: the action was still taken, so the Enkil Cog's action is used (ANK 20210124). */
    @Test
    void tangleUsesTheEnkilCog() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int x = s.ready("Bob", "Xaviar", 8);
        s.on("Bob", "Enkil Cog", x);
        s.hand("Bob", "Tangle Atropos' Hand");
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase", "Bob: use Enkil Cog", "Bob: Xaviar bleeds Anna",
                "Anna: Ayelech blocks", "Bob: Tangle Atropos' Hand [pot]");
        assertFalse(s.c(x).locked, log(s));
        int tangle = 0;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Tangle"))) {
                tangle = i;
            }
        }
        assertTrue(s.asked.subList(tangle + 1, s.asked.size()).stream().noneMatch(q -> q.seat() == 1
                && q.options().stream().anyMatch(o -> o.label().startsWith("Xaviar bleeds"))), log(s));
    }


    /** Aye: its effects need a Laibon (ANK 20221208): three locked Aye wake a locked Laibon, not one no longer Laibon. */
    @Test
    void ayeNeedsALaibon() {
        for (boolean laibon : new boolean[] {true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int k = s.ready("Anna", "Kamaria", 3);
            s.c(k).locked = true;
            s.on("Anna", "Aye", k);
            s.on("Anna", "Aye", k);
            s.on("Anna", "Aye", k);
            if (!laibon) {
                s.c(k).sect = "Anarch";
            }
            s.ready("Bob", "Ayelech", 3);
            s.turn("Bob", Phase.MINION).run("Bob: Ayelech bleeds");
            boolean offered = s.asked("Anna", null).stream().flatMap(q -> q.options().stream())
                    .anyMatch(o -> o.label().contains("as if unlocked"));
            assertEquals(laibon, offered, log(s));
        }
    }

    /** Smash and Grab [ani]: the life burned burns the ally, a (D) action burning an ally (ANK 20220507). */
    @Test
    void smashAndGrabBurnsAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Aluc Romas de Leon", 5);
        s.on("Anna", "Abombwe", a);
        s.on("Anna", "Abombwe", a); // superior
        s.on("Anna", "Animalism", a);
        s.ready("Bob", "Gypsies", 1);
        s.hand("Anna", "Smash and Grab", "Predator's Transformation");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Aluc Romas de Leon plays Smash and Grab [ani]", "Anna: Gypsies",
                "Anna: Predator's Transformation [ABO] \"as a (D) action\"");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }


    static boolean offered(Scenario s, String player, String text) {
        return s.asked(player, null).stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains(text));
    }

    /**
     * Inspire Greatness: played by the acting minion's controller only (LSJ 19990425), by a locked vampire too
     * (LSJ 19980210), and one copy by each of several vampires on the same action (ANK 20200515).
     */
    @Test
    void inspireGreatnessByTheActingSide() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Kamaria", 3);
        int u = s.ready("Anna", "Ugadja", 8);
        s.c(u).locked = true;
        s.ready("Anna", "Urenna Bunu", 4);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "Inspire Greatness", "Inspire Greatness");
        s.hand("Bob", "Inspire Greatness");
        s.turn("Anna", Phase.MINION).until("Anna: Kamaria bleeds");
        Question q = s.pending();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Ugadja")), q.toString());
        s.answer("Anna: " + q.options().stream().filter(o -> o.label().contains("Ugadja")).findFirst().orElseThrow().label());
        s.answer("Anna: play Inspire Greatness [pot][pre] with Urenna Bunu");
        s.until("Bob: no block");
        assertEquals(3, s.g.strength(k), log(s)); // +1 from each
        s.run();
        assertFalse(offered(s, "Bob", "Inspire Greatness"), log(s));
    }

    /** Glutton unlocks a ready Ishtarri with no blood (LSJ 19970707). */
    @Test
    void gluttonUnlocksAnEmptyIshtarri() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Abu Nuwasi", 0);
        s.c(a).locked = true;
        s.card("Anna", "Glutton", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Glutton", "Anna: Abu Nuwasi");
        assertFalse(s.c(a).locked, log(s));
        assertEquals(0, s.c(a).counters, log(s));
    }

    /** Hatchling: the vampire it makes is not unique (LSJ 20100221). */
    @Test
    void hatchlingIsNotUnique() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Obsidian", 5);
        s.hand("Anna", "Hatchling");
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian plays Hatchling");
        int h = s.g.cards.stream().filter(c -> s.g.name(c.iid).equals("Hatchling")).findFirst().orElseThrow().iid;
        assertTrue(s.g.isVampire(h), log(s));
        assertFalse(s.g.unique(h), log(s));
    }

    /**
     * Goblinism [pot]: directed at the Methuselah controlling the location, undirected at your own (RBK
     * who-may-attempt-to-block, LSJ 20090324).
     */
    @Test
    void goblinismDirectedAtTheController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol", "Dave");
        s.ready("Anna", "Kamaria", 3);
        s.ready("Bob", "Ayelech", 3);
        s.ready("Carol", "Lumumba", 4);
        s.ready("Dave", "Xaviar", 8);
        s.card("Carol", "Barrens, The", Zone.IN_PLAY);
        s.hand("Anna", "Goblinism");
        s.turn("Anna", Phase.MINION).run("Anna: Kamaria plays Goblinism [pot]", "Anna: Barrens");
        assertTrue(s.asked("Carol", null).stream().anyMatch(q -> q.kind().equals("action.block")), log(s));
        assertTrue(s.asked("Bob", null).stream().noneMatch(q -> q.kind().equals("action.block")), log(s));

        Scenario t = Scenario.table("Anna", "Bob", "Carol", "Dave");
        t.ready("Anna", "Kamaria", 3);
        t.ready("Bob", "Ayelech", 3);
        t.ready("Carol", "Lumumba", 4);
        t.ready("Dave", "Xaviar", 8);
        t.card("Anna", "Barrens, The", Zone.IN_PLAY);
        t.hand("Anna", "Goblinism");
        t.turn("Anna", Phase.MINION).run("Anna: Kamaria plays Goblinism [pot]", "Anna: Barrens");
        assertTrue(t.asked("Bob", null).stream().anyMatch(q -> q.kind().equals("action.block")), log(t));
        assertTrue(t.asked("Carol", null).stream().noneMatch(q -> q.kind().equals("action.block")), log(t));
    }

    /** High Orun: its blood cost change applies to the current action card (LSJ 20091002). */
    @Test
    void highOrunForTheCurrentActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Kamaria", 2);
        s.on("Anna", "Orun", k);
        s.on("Anna", "Orun", k);
        s.on("Anna", "Orun", k);
        s.hand("Anna", "Revelations", "High Orun");
        s.turn("Anna", Phase.MINION).run("Anna: Kamaria plays Revelations [aus]", "Anna: Bob", "Anna: High Orun");
        assertTrue(logged(s, "High Orun"), log(s));
        assertEquals(2, s.c(k).counters, log(s));
    }

    /** Crawling Chamber [VIS]: its damage is environmental, so Nephandus doesn't reduce it (RTR 19970630). */
    @Test
    void crawlingChamberIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Obsidian", 5);
        int n = s.ready("Bob", "Nephandus", 2);
        s.hand("Anna", "Crawling Chamber");
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds", "Bob: Nephandus blocks", "Anna: Crawling Chamber [VIS]");
        assertTrue(logged(s, "Crawling Chamber"), log(s));
        assertEquals(1, s.c(n).counters, log(s));
    }


    static boolean askedToBlock(Scenario s, String player) {
        return s.asked(player, null).stream().anyMatch(q -> q.kind().equals("action.block"));
    }

    /**
     * Pariah takes a card's undirected hunt (ANK 20180202): Vulture's Buffet is a hunt action (ANK 20200421).
     */
    @Test
    void pariahHuntsWithVulturesBuffet() {
        Scenario s = Scenario.table("Anna", "Bob");
        int p = s.ready("Anna", "Pariah", 3);
        s.card("Bob", "Kamaria", Zone.ASH_HEAP);
        s.hand("Anna", "Vulture's Buffet");
        s.turn("Anna", Phase.MINION).run("Anna: Pariah plays Vulture's Buffet [obf]", "Anna: Kamaria");
        assertEquals(4, s.c(p).counters, log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Vulture's Buffet")), log(s));
    }

    /** Healing Touch [OBE] is not the basic rescue: no blood is paid (ANK 20181017). */
    @Test
    void healingTouchRescuesFree() {
        Scenario s = Scenario.table("Anna", "Bob");
        int e = s.ready("Anna", "Eurayle Gelasia Mylonas", 4);
        int k = s.card("Anna", "Kamaria", Zone.TORPOR);
        s.hand("Anna", "Healing Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Eurayle Gelasia Mylonas plays Healing Touch [OBE]", "Anna: Kamaria");
        assertEquals(Zone.READY, s.c(k).zone, log(s));
        assertEquals(1, s.c(k).counters, log(s));
        assertEquals(3, s.c(e).counters, log(s)); // the card's cost, not the rescue's 2
    }

    /** Eurayle's unlock is directed at the minion's controller, undirected at your own (PIB 20121210). */
    @Test
    void eurayleDirectedAtTheController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol", "Dave");
        s.ready("Anna", "Eurayle Gelasia Mylonas", 4);
        s.ready("Bob", "Ayelech", 3);
        int l = s.ready("Carol", "Lumumba", 4);
        s.c(l).locked = true;
        s.ready("Carol", "Urenna Bunu", 4);
        s.ready("Dave", "Xaviar", 8);
        s.turn("Anna", Phase.MINION).run("Anna: unlock", "Anna: Carol", "Anna: Lumumba");
        assertTrue(askedToBlock(s, "Carol"), log(s));
        assertFalse(askedToBlock(s, "Bob"), log(s));

        Scenario t = Scenario.table("Anna", "Bob", "Carol", "Dave");
        t.ready("Anna", "Eurayle Gelasia Mylonas", 4);
        int k = t.ready("Anna", "Kamaria", 3);
        t.c(k).locked = true;
        t.ready("Bob", "Ayelech", 3);
        t.ready("Carol", "Lumumba", 4);
        t.ready("Dave", "Xaviar", 8);
        t.turn("Anna", Phase.MINION).run("Anna: unlock", "Anna: Anna", "Anna: Kamaria");
        assertTrue(askedToBlock(t, "Bob"), log(t));
        assertFalse(askedToBlock(t, "Carol"), log(t));
    }

    /** Prejudice uses his ability only when bleeding (ANK 20180514). */
    @Test
    void prejudiceOnlyWhenBleeding() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Prejudice", 4);
        s.card("Bob", "Gypsies", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Prejudice hunts");
        assertFalse(offered(s, "Anna", "+2 bleed"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Prejudice", 4);
        t.card("Bob", "Gypsies", Zone.ASH_HEAP);
        int pool = t.pool("Bob");
        t.turn("Anna", Phase.MINION).run("Anna: Prejudice bleeds", "Anna: +2 bleed", "Anna: Gypsies");
        assertEquals(pool - 3, t.pool("Bob"), log(t));
    }

    /**
     * Wamukota: the action continues as if unblocked, the Methuselahs who declined to block not asked again (ANK
     * 20190116), the action card taken back from the ash heap (the ally recruited).
     */
    @Test
    void wamukotaContinuesTheRecruit() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Wamukota", 5);
        s.ready("Anna", "Ugadja", 8);
        s.ready("Bob", "Ayelech", 3);
        int l = s.ready("Carol", "Lumumba", 4);
        s.on("Carol", "Mr. Winthrop", l); // +1 intercept
        s.hand("Anna", "Caiaphas Smith");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja recruits Caiaphas Smith", "Bob: no block", "Carol: Lumumba blocks",
                "Anna: use Wamukota");
        assertTrue(s.c(l).locked, log(s));
        assertTrue(s.g.player(0).zone(Zone.READY).stream().anyMatch(c -> s.g.name(c).equals("Caiaphas Smith")), log(s));
        assertEquals(1, s.asked("Bob", null).stream().filter(q -> q.kind().equals("action.block")).count(), log(s));
    }

    /** Blooding by the Code goes on a vampire with superior Valeren (LSJ 20051012). */
    @Test
    void bloodingByTheCodeOnSuperiorValeren() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariel", 6);
        s.hand("Anna", "Blooding by the Code");
        s.turn("Anna", Phase.MASTER).run("Anna: Blooding by the Code", "Anna: Ariel");
        assertTrue(onIt(s, "Blooding by the Code", a), log(s));
    }

    /** Consume the Dead's burn option only with no ready Nagaraja, whatever the targets (ANK 20240610). */
    @Test
    void consumeTheDeadBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kamaria", 3);
        s.hand("Anna", "Consume the Dead");
        s.turn("Anna", Phase.UNLOCK).run();
        assertTrue(offered(s, "Anna", "burn option: discard Consume the Dead"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Prejudice", 4);
        t.hand("Anna", "Consume the Dead");
        t.turn("Anna", Phase.UNLOCK).run();
        assertFalse(offered(t, "Anna", "burn option: discard Consume the Dead"), log(t));
    }

    /** High Orun's burn option is not offered with a Laibon with three Orun, in torpor too (ANK 20240610). */
    @Test
    void highOrunBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ugadja", 8);
        int k = s.card("Anna", "Kamaria", Zone.TORPOR);
        s.on("Anna", "Orun", k);
        s.on("Anna", "Orun", k);
        s.on("Anna", "Orun", k);
        s.hand("Anna", "High Orun");
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(offered(s, "Anna", "burn option: discard High Orun"), log(s));
    }


    static int index(Scenario s, String player, String kind) {
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).seat() == s.seat(player) && s.asked.get(i).kind().equals(kind)) {
                return i;
            }
        }
        return -1;
    }

    /** Legend of the Leopard takes control of an ally in play, its requirements not applying (TOM 19960226-1). */
    @Test
    void legendOfTheLeopardIgnoresRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kamaria", 3);
        int g = s.ready("Bob", "Gypsies", 1);
        s.hand("Anna", "Legend of the Leopard");
        s.turn("Anna", Phase.MINION).run("Anna: Kamaria plays Legend of the Leopard", "Anna: Bob", "Anna: take_control",
                "Anna: Gypsies");
        assertEquals(0, s.g.controller(g), log(s));
    }

    /** Angelo cannot attempt an action to employ a retainer (LSJ 20050315). */
    @Test
    void angeloEmploysNothing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angelo", 4);
        s.ready("Anna", "Kamaria", 3);
        s.hand("Anna", "Mr. Winthrop");
        s.turn("Anna", Phase.MINION);
        Question q = s.pending();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Kamaria employs")), q.toString());
        assertTrue(q.options().stream().noneMatch(o -> o.label().contains("Angelo employs")), q.toString());
    }

    /** Pandora's Whisper [nec]: the card retrieved is named as the action is announced (LSJ 20010627). */
    @Test
    void pandorasWhisperNamesItsCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Eze, The Demon Prince", 6);
        s.ready("Bob", "Ayelech", 3);
        s.card("Anna", "Dodge", Zone.ASH_HEAP);
        s.hand("Anna", "Pandora's Whisper");
        s.turn("Anna", Phase.MINION).run("Anna: Eze, The Demon Prince plays Pandora's Whisper [nec]", "Anna: Dodge");
        int target = index(s, "Anna", "action.target");
        int block = index(s, "Bob", "action.block");
        assertTrue(target >= 0 && block > target, log(s));
    }

    /** Swarm: blocked, it goes on the acting minion at once, before the combat (LSJ 20090601). */
    @Test
    void swarmBeforeTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        int l = s.ready("Bob", "Lumumba", 4);
        s.on("Bob", "Mr. Winthrop", l);
        s.on("Bob", "Atonement", l);
        s.hand("Anna", "Swarm", "Dodge");
        s.turn("Anna", Phase.MINION).until("Anna: Ugadja plays Swarm");
        s.answer("Anna: Bob");
        s.answer("Anna: Lumumba");
        s.until("Bob: Lumumba blocks");
        s.until("Anna: hand strike");
        assertTrue(onIt(s, "Swarm", u), log(s));
    }

    /** Reindoctrination needs a Tremere or a Tremere antitribu, either one (ANK 20190203). */
    @Test
    void reindoctrinationByATremereAntitribu() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bryan Van Duesen", 7);
        int o = s.ready("Bob", "Obsidian", 5);
        s.hand("Anna", "Reindoctrination");
        s.turn("Anna", Phase.MINION).run("Anna: Bryan Van Duesen plays Reindoctrination", "Anna: Obsidian");
        assertEquals(0, s.g.controller(o), log(s));
    }


    /**
     * Hermana Hambrienta Mayor: influenced with more blood than her capacity, the excess drains before she burns 2
     * (LSJ 20051126).
     */
    @Test
    void hermanaDrainsFirst() {
        for (String name : List.of("Hermana Hambrienta Mayor", "Hermana Hambrienta Menor")) {
            Scenario s = Scenario.table("Anna", "Bob");
            int h = s.card("Anna", name, Zone.UNCONTROLLED);
            s.c(h).counters = 6;
            s.turn("Anna", Phase.INFLUENCE).run("Anna: move " + name + " to the ready region", "Anna: burn_blood");
            assertEquals(Zone.READY, s.c(h).zone, log(s));
            assertEquals(s.g.capacity(h) - 2, s.c(h).counters, log(s));
        }
    }


    /** Concealed Weapon reads the weapon's own cost: paying it from an investment (Alan Sovereign) changes nothing (LSJ 20020821). */
    @Test
    void concealedWeaponReadsThePrintedCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alan Sovereign", 6);
        int inv = s.card("Anna", "Short-Term Investment", Zone.IN_PLAY);
        s.c(inv).counters = 5;
        s.ready("Bob", "Lumumba", 4);
        s.hand("Anna", "Concealed Weapon", "Combat Shotgun");
        s.turn("Anna", Phase.MINION).until("Anna: Alan Sovereign bleeds");
        s.until("Bob: Lumumba blocks");
        assertFalse(offered(s, "Anna", "Concealed Weapon"), log(s));
    }

    /** Antonio d'Erlette's ally: cost reductions apply (Powerbase: Tshwane, LSJ 20090920-2). */
    @Test
    void antonioWithTshwane() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Antonio d'Erlette", 6);
        s.ready("Anna", "Kamaria", 3);
        s.card("Anna", "Powerbase: Tshwane", Zone.IN_PLAY);
        s.library("Anna", "Nephandus");
        int pool = s.pool("Anna");
        int cost = 2;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Antonio", "Anna: from library", "Anna: Nephandus", "Anna: reduce");
        assertTrue(s.g.player(0).zone(Zone.READY).stream().anyMatch(c -> s.g.name(c).equals("Nephandus")), log(s));
        assertEquals(pool - cost + 1, s.pool("Anna"), log(s));
    }

    /**
     * Wormwood caps the capacity at X, and Orun adds its 2 to that for other Methuselahs' cards (LSJ 20051205): with
     * X = 3, Aranthebes sees a capacity of 5.
     */
    @Test
    void wormwoodAndOrun() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        s.on("Anna", "Orun", u);
        int w = s.card("Bob", "Wormwood", Zone.IN_PLAY);
        s.c(w).counters = 3;
        s.card("Bob", "Aranthebes, The Immortal", Zone.IN_PLAY);
        assertEquals(3, s.g.capacity(u), log(s));
        assertEquals(5, s.g.capacity(u) + s.g.capacityForOthers(u));
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja bleeds");
        assertEquals(pool - 1, s.pool("Bob"), log(s)); // no -1 from Aranthebes
    }

    /**
     * Compel the Spirit [NEC] puts a card in play ignoring requirements and cost: a Reanimated Corpse comes back at
     * X = 0, with no pathos counter, and is removed at once (G00110, LSJ 20071015).
     */
    @Test
    void reanimatedCorpseBackAtZero() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kanimana Belghazi", 7);
        int r = s.card("Anna", "Reanimated Corpse", Zone.ASH_HEAP);
        s.c(r).burnedTurn = s.g.turnNumber;
        s.hand("Anna", "Compel the Spirit");
        s.turn("Anna", Phase.MINION).run("Anna: Kanimana Belghazi plays Compel the Spirit [NEC]", "Anna: Reanimated Corpse");
        assertTrue(logged(s, "Reanimated Corpse"), log(s));
        assertEquals(Zone.REMOVED, s.c(r).zone, log(s));
    }

    /**
     * Dog Pack put on after the opposing minion declared a combat-ends strike (Summon Spirit Beast [spi]): that strike
     * has no effect (ANK 20190412).
     */
    @Test
    void dogPackAfterMajesty() {
        Scenario s = Scenario.table("Anna", "Bob");
        int e = s.ready("Anna", "Effie Lowery", 5);
        s.card("Anna", "Dog Pack", Zone.ASH_HEAP);
        s.hand("Anna", "Summon Spirit Beast", "Dodge");
        int l = s.ready("Bob", "Lumumba", 4);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Effie Lowery bleeds", "Bob: Lumumba blocks", "Anna: hand strike",
                "Bob: strike with Majesty [pre]", "Anna: play Summon Spirit Beast [spi] with Effie Lowery (X = 1)");
        assertTrue(logged(s, "Lumumba's strike has no effect"), log(s));
        assertEquals(2, s.c(l).counters, log(s)); // Majesty's blood, and Effie's hand strike went through
    }

    /**
     * Unwholesome Bond [SAN] by Angelo, in any circle: he picks one circle, each uncontrolled New Blood being a circle
     * of one of its own (LSJ 20050927, ANK 20211113).
     */
    @Test
    void unwholesomeBondByAngelo() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angelo", 4);
        int n1 = s.card("Anna", "New Blood", Zone.UNCONTROLLED);
        int n2 = s.card("Anna", "New Blood", Zone.UNCONTROLLED);
        s.hand("Anna", "Unwholesome Bond");
        s.turn("Anna", Phase.MINION).run("Anna: Angelo plays Unwholesome Bond [SAN]", "Anna: card:1");
        assertEquals(1, s.c(n1).counters + s.c(n2).counters, log(s));
    }

    /** Amelia after a Free Fight: the last opposing minion burns the blood (ANK 20200420-1). */
    @Test
    void ameliaAfterFreeFight() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amelia, The Blood Red Tears", 4);
        int j = s.ready("Bob", "Jerry", 5);
        int l = s.ready("Bob", "Larry", 5);
        s.hand("Bob", "Free Fight");
        s.turn("Anna", Phase.MINION).run("Anna: Amelia, The Blood Red Tears bleeds", "Bob: Jerry blocks",
                "Bob: Free Fight [san]", "Bob: Larry", "Bob: swap", "Bob: Larry");
        assertTrue(logged(s, "Larry"), log(s));
        assertEquals(3, s.c(l).counters, log(s)); // the hand strike and Amelia's blood
        assertEquals(5, s.c(j).counters, log(s));
    }

    /**
     * Last Stand: an oust ends the current turn after the action, and so its minion phase: Tupdog burns as it ends
     * (LSJ 20090731).
     */
    @Test
    void lastStandEndsTheMinionPhase() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Ugadja", 8);
        int t = s.ready("Anna", "Tupdog", 2);
        s.card("Anna", "Last Stand", Zone.IN_PLAY);
        s.ready("Carol", "Lumumba", 4);
        s.pool("Bob", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja bleeds Bob");
        assertTrue(s.g.player(1).ousted, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(t).zone, log(s));
    }

    /** Ananasi Vampirephile plays Pack Alpha [ani] as a vampire to employ a retainer requiring Animalism (LSJ 20060417). */
    @Test
    void ananasiEmploysWithPackAlpha() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ananasi Vampirephile", 4);
        s.ready("Bob", "Lumumba", 4);
        s.hand("Anna", "Pack Alpha", "Raven Spy", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Ananasi Vampirephile bleeds Bob", "Bob: Lumumba blocks",
                "Anna: Pack Alpha [ani]", "Anna: Raven Spy");
        assertTrue(onIt(s, "Raven Spy", a), log(s));
    }

    /** Aye: a frenzy card that chooses the minion is played on it (Frenzy, LSJ 20051113), so Aye cancels it. */
    @Test
    void ayeCancelsFrenzy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Kamaria", 3);
        s.on("Anna", "Aye", k);
        s.ready("Bob", "Lumumba", 4);
        s.hand("Bob", "Frenzy");
        s.hand("Anna", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Kamaria bleeds", "Bob: Lumumba blocks", "Bob: Frenzy", "Bob: Kamaria",
                "Anna: cancel a frenzy card");
        assertTrue(logged(s, "Frenzy") && s.g.log().stream().anyMatch(x -> x.contains("cancel")), log(s));
    }


    /**
     * The Eldest Command Undeath: its vampire cannot gain blood, and Voter Captivation [PRE] may still move 2 to the pool
     * (LSJ 20081002).
     */
    @Test
    void eldestCommandUndeathWithVoterCaptivation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int l = s.ready("Anna", "Lumumba", 4);
        s.ready("Bob", "Hermana Hambrienta Menor", 2);
        s.hand("Anna", "Eldest Command Undeath, The", "Voter Captivation");
        s.edge("Anna");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Lumumba plays Eldest Command Undeath, The (X = 3)",
                "Anna: Hermana Hambrienta Menor", "Anna: Eldest Command Undeath, The: 1 vote for",
                "Anna: burn the Edge: 1 vote for", "Anna: play Voter Captivation [PRE] with Lumumba", "Anna: 2");
        assertEquals(pool + 2, s.pool("Anna"), log(s));
        assertEquals(1, s.c(l).counters, log(s));
    }

    /** Heaven's Gate [obe]: the ally kept from burning can't be in another combat, so no Psyche! (ANK 20220429). */
    @Test
    void heavensGateForbidsPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.card("Bob", "Arms Dealer", Zone.READY);
        s.c(g).counters = 1;
        s.ready("Bob", "Blanche Hill", 6);
        s.ready("Anna", "Massassi", 9);
        s.hand("Bob", "Heaven's Gate");
        s.hand("Anna", "Psyche!", "Dodge");
        s.turn("Bob", Phase.MINION).run("Bob: Arms Dealer bleeds", "Anna: Massassi blocks", "Anna: hand strike",
                "Bob: Heaven's Gate [obe]");
        assertEquals(Zone.READY, s.c(g).zone, log(s));
        assertFalse(offered(s, "Anna", "Psyche! [CEL]"), log(s));
    }

    /** High Aye: the discard comes after the action's resolution (LSJ 20060426). */
    @Test
    void highAyeDiscardsAfterResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Kamaria", 3);
        for (int n = 0; n < 3; n++) {
            s.on("Anna", "Aye", k);
        }
        s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "High Aye", "Dodge");
        int bob = s.pool("Bob");
        s.turn("Anna", Phase.MINION).until("Anna: Kamaria bleeds");
        s.until("Bob: Ayelech blocks");
        s.until("Anna: High Aye");
        s.until("Bob: no block");
        assertEquals(bob, s.pool("Bob"), log(s));
        s.answer("Anna: pass");
        s.answer("Anna: yes"); // asked only now, after the bleed
        assertEquals(bob - 1, s.pool("Bob"), log(s)); // the bleed resolved before the discard
    }

    /** Inspire Greatness: stealth can still be added after it (ANK 20210926). */
    @Test
    void inspireGreatnessThenStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int m = s.ready("Anna", "Massassi", 9);
        s.ready("Anna", "Ugadja", 10);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "Inspire Greatness", "Lost in Crowds");
        s.turn("Anna", Phase.MINION).run("Anna: Massassi bleeds", "Anna: play Inspire Greatness [pot][pre] with Ugadja",
                "Bob: Ayelech blocks", "Anna: Lost in Crowds");
        assertTrue(logged(s, "play Lost in Crowds"), log(s));
        assertEquals(1, m * 0 + 1);
    }

    /** Kerrie's ranged strike is the weapon's damage: Sword of the Righteous adds to it (LSJ 20051220). */
    @Test
    void kerrieRangedTakesMeleeBonus() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.ready("Anna", "Batsheva", 6);
        s.on("Anna", "Kerrie", b);
        int a = s.ready("Bob", "Ayelech", 6);
        s.hand("Anna", "Sword of the Righteous");
        s.turn("Anna", Phase.MINION).run("Anna: Batsheva bleeds", "Bob: Ayelech blocks", "Anna: Sword of the Righteous [ani]",
                "Anna: Kerrie", "Anna: strength ranged");
        assertEquals(4, s.c(a).counters, log(s)); // 2 damage mended with 2 blood
    }

    /** Maabara: the card moved from the ash heap is seen by everyone (ANK 20200523). */
    @Test
    void maabaraShowsTheCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kamaria", 3);
        s.card("Anna", "Maabara", Zone.IN_PLAY);
        int c = s.card("Anna", "Dodge", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: use Maabara \"store\"", "Anna: Dodge");
        assertTrue(s.g.knows(1, c), log(s));
    }

    /** No Secrets from the Magaji burns when its magaji's block attempt is then prevented (Daring the Dawn, LSJ 20090810). */
    @Test
    void noSecretsBurnsWhenTheBlockIsPrevented() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ugadja", 10);
        int n = s.ready("Bob", "Nkule Galadima", 8);
        int ns = s.on("Bob", "No Secrets From the Magaji", n);
        s.hand("Anna", "Daring the Dawn");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja bleeds", "Bob: Nkule Galadima blocks", "Anna: Daring the Dawn [for]");
        assertEquals(Zone.ASH_HEAP, s.c(ns).zone, log(s));
    }

    /** No Secrets from the Magaji is no wake: the locked magaji may block, not play reactions (LSJ 20070208). */
    @Test
    void noSecretsIsNoWake() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ugadja", 10);
        int n = s.ready("Bob", "Tsunda", 6);
        s.c(n).locked = true;
        s.on("Bob", "No Secrets From the Magaji", n);
        s.hand("Bob", "Predator's Communion");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja bleeds", "Bob: use No Secrets From the Magaji");
        assertTrue(s.asked("Bob", "action.block").stream().anyMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Tsunda blocks"))), log(s));
        assertFalse(offered(s, "Bob", "Predator's Communion"), log(s));
    }

    /** Ohoyo Hopoksia takes the combat, and the blocker still locks for its block (ANK 20200714). */
    @Test
    void ohoyoLeavesTheBlockerLocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Massassi", 9);
        int a = s.ready("Bob", "Ayelech", 7);
        int ohoyo = s.card("Bob", "Ohoyo Hopoksia (Bastet)", Zone.READY);
        s.c(ohoyo).counters = 3;
        s.turn("Anna", Phase.MINION).run("Anna: Massassi bleeds", "Bob: Ayelech blocks", "Bob: yes");
        assertTrue(logged(s, "Ohoyo Hopoksia (Bastet) becomes the combatant"), log(s));
        assertTrue(s.c(a).locked, log(s));
    }

    /** Persistent Echo's stored Phantom Speaker: a vampire with [chi] uses its [chi] mode (LSJ 20051114). */
    @Test
    void persistentEchoChimerstryMode() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Muse", 3);
        s.ready("Anna", "Andrei Puxon", 5);
        s.ready("Bob", "Ayelech", 7);
        s.hand("Anna", "Persistent Echo", "Phantom Speaker");
        s.turn("Anna", Phase.MINION).run("Anna: Muse plays Persistent Echo [mel]", "Anna: Phantom Speaker",
                "Anna: Andrei Puxon bleeds", "Bob: Ayelech blocks", "Anna: Phantom Speaker [chi]");
        assertTrue(logged(s, "Phantom Speaker"), log(s));
        assertFalse(logged(s, "combat: Andrei Puxon"), log(s));
    }


    /** Powerbase: Tshwane reduces a minion card's cost too, the card being played by its Methuselah (ANK 20221102). */
    @Test
    void tshwaneOnAMinionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kamaria", 3);
        s.card("Anna", "Powerbase: Tshwane", Zone.IN_PLAY);
        s.hand("Anna", "Arcanum Investigator");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Kamaria recruits Arcanum Investigator", "Anna: reduce");
        assertTrue(s.g.player(0).zone(Zone.READY).stream().anyMatch(c -> s.g.name(c).equals("Arcanum Investigator")), log(s));
        assertEquals(pool - 1, s.pool("Anna"), log(s));
    }

    /** Putrescent Servitude [THN] takes a retainer whose requirements the acting vampire doesn't meet (TOM 19960226-1). */
    @Test
    void putrescentTakesARetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angel = s.ready("Anna", "Angel Chavarria", 3);
        int b = s.ready("Bob", "Ayelech", 4);
        int slave = s.on("Bob", "Corpse Minion", b); // requires a Tremere
        s.hand("Anna", "Putrescent Servitude");
        s.turn("Anna", Phase.MINION).run("Anna: Angel Chavarria plays Putrescent Servitude [THN]", "Anna: Bob",
                "Anna: option:0", "Anna: Corpse Minion");
        assertEquals(angel, s.c(slave).host(), log(s));
    }

    /** Quicksilver Contemplation [aus][tem] can't be played in a referendum that passes automatically (PIB 20150105, LSJ 19980107). */
    @Test
    void quicksilverNotInAnAutomaticPass() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Nu, The Pillar", 9);
        s.edge("Bob");
        s.hand("Anna", "Political Flux", "Reversal of Fortunes", "Cryptic Rider");
        s.hand("Bob", "Quicksilver Contemplation");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Political Flux", "Anna: 8",
                "Anna: Ayelech: 2 votes for", "Anna: Cryptic Rider");
        int mark = s.asked.size();
        s.run("Anna: Tamoszius plays Reversal of Fortunes");
        assertTrue(s.g.log().contains("the referendum passes automatically"), log(s));
        assertTrue(s.asked.subList(mark, s.asked.size()).stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Quicksilver"))), log(s));
    }

    /** Quicksilver Contemplation [AUS][TEM]'s +2 bleed doesn't count against the limit: Conditioning after it (LSJ 20100218). */
    @Test
    void quicksilverThenALimitedBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nu = s.ready("Anna", "Nu, The Pillar", 9);
        s.on("Anna", "Auspex", nu);
        s.on("Anna", "Dominate", nu);
        s.hand("Anna", "Quicksilver Contemplation", "Conditioning");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Nu, The Pillar bleeds", "Anna: Quicksilver Contemplation [AUS][TEM]",
                "Anna: Conditioning [dom]");
        assertEquals(pool - 5, s.pool("Bob"), log(s));
    }

    /** A Reanimated Corpse brought back by Compel the Spirit [NEC] has no pathos counter and is removed at once (LSJ 20071015). */
    @Test
    void reanimatedCorpseBackWithNoCounters() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mister Schwartz", 6);
        int corpse = s.ready("Anna", "Reanimated Corpse", 2);
        s.g.burn(corpse);
        s.hand("Anna", "Compel the Spirit");
        s.turn("Anna", Phase.MINION).run("Anna: Mister Schwartz plays Compel the Spirit [NEC]", "Anna: Reanimated Corpse");
        assertTrue(logged(s, "Reanimated Corpse"), log(s));
        assertEquals(Zone.REMOVED, s.c(corpse).zone, log(s));
    }

    /**
     * Reanimated Corpse is recruited for X blood, X chosen as the action is announced, from zero (G00032, LSJ 20030502) to what
     * the vampire has: X pathos counters as it enters play, 2 more at [THN], one burned each unlock phase.
     */
    @Test
    void reanimatedCorpseRecruitedForX() {
        for (boolean superior : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int v = s.ready("Anna", superior ? "Mister Schwartz" : "Marie-Pierre", 4);
            String name = superior ? "Mister Schwartz" : "Marie-Pierre";
            int corpse = s.card("Anna", "Reanimated Corpse", Zone.HAND);
            s.turn("Anna", Phase.MINION);
            List<String> offered = s.g.next().options().stream().map(Question.Option::label).filter(l -> l.contains("Corpse")).toList();
            assertTrue(offered.contains(name + " recruits Reanimated Corpse [thn] (X = 0)") && offered.contains(name + " recruits Reanimated Corpse [thn] (X = 4)")
                    && offered.stream().noneMatch(l -> l.contains("X = 5")), offered.toString());
            s.run("Anna: " + name + " recruits Reanimated Corpse " + (superior ? "[THN]" : "[thn]") + " (X = 3)");
            assertEquals(Zone.READY, s.c(corpse).zone, log(s));
            assertEquals(1, s.c(v).counters, log(s));
            assertEquals(superior ? 5 : 3, s.c(corpse).kinds.getOrDefault("pathos", 0), log(s));
            assertEquals(2, s.c(corpse).counters, log(s));
        }
    }

    /** Recruited for nothing it has no pathos counter with [thn] and is removed at once; with [THN] it has 2 (G00032). */
    @Test
    void reanimatedCorpseRecruitedForNothing() {
        for (boolean superior : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Mister Schwartz", 4);
            int corpse = s.card("Anna", "Reanimated Corpse", Zone.HAND);
            s.turn("Anna", Phase.MINION).run("Anna: Mister Schwartz recruits Reanimated Corpse " + (superior ? "[THN]" : "[thn]") + " (X = 0)");
            assertEquals(superior ? Zone.READY : Zone.REMOVED, s.c(corpse).zone, log(s));
        }
    }

    /** Khobar Towers on an ally with a cost of X: X is what it was recruited for (ANK 20170716). */
    @Test
    void khobarTowersOnAnAllyOfX() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mister Schwartz", 4);
        int khobar = s.card("Anna", "Khobar Towers, Al-Khubar", Zone.IN_PLAY);
        int corpse = s.card("Anna", "Reanimated Corpse", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Mister Schwartz recruits Reanimated Corpse [thn] (X = 3)");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Khobar Towers, Al-Khubar", "Anna: Reanimated Corpse");
        assertTrue(s.c(khobar).locked, log(s));
        assertEquals(Zone.REMOVED, s.c(corpse).zone, log(s));
        assertEquals(pool + 3, s.pool("Anna"), log(s));
    }

    /** Redistribution leaves out a Blood Brother in the uncontrolled region (LSJ 20061109). */
    @Test
    void redistributionNotUncontrolled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mayor = s.ready("Anna", "Hermana Hambrienta Mayor", 3);
        int menor = s.card("Anna", "Hermana Hambrienta Menor", Zone.UNCONTROLLED);
        s.c(menor).counters = 1;
        s.hand("Anna", "Redistribution");
        s.turn("Anna", Phase.MINION).run("Anna: Hermana Hambrienta Mayor plays Redistribution");
        assertFalse(offered(s, "Anna", "to Hermana Hambrienta Menor"), log(s));
        assertEquals(1, s.c(menor).counters, log(s));
        assertEquals(4, s.c(mayor).counters, log(s));
    }

    /** Rockheart [VIS] still prevents only half of the strike it is played on (PIB 20120116). */
    @Test
    void rockheartHalfOfTheCurrentStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int o = s.ready("Anna", "Obsidian", 5);
        int b = s.ready("Bob", "Ayelech", 4);
        s.on("Bob", ".44 Magnum", b);
        s.hand("Anna", "Rockheart");
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds", "Bob: Ayelech blocks", "Bob: .44 Magnum: 2R",
                "Anna: Rockheart [VIS]");
        assertEquals(1, s.g.log().stream().filter(l -> l.startsWith("Obsidian prevents")).count(), log(s));
        assertEquals(4, s.c(o).counters, log(s));
    }

    /** Scry the Hearthstone [vis]'s maneuver is for the block's combat, not a combat queued by Psyche! (LSJ 20010813). */
    @Test
    void scryManeuverNotInPsycheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int iniko = s.ready("Anna", "Iniko, The Black Lion", 9);
        s.on("Anna", "Celerity", iniko);
        s.ready("Bob", "Saxum, Master of Slaves", 6);
        s.hand("Anna", "Psyche!");
        s.hand("Bob", "Scry the Hearthstone");
        s.turn("Anna", Phase.MINION).run("Anna: Iniko, The Black Lion bleeds", "Bob: Saxum, Master of Slaves blocks",
                "Bob: Scry the Hearthstone [vis]", "Anna: pass", "Anna: play Psyche! [CEL]");
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
        int first = (int) s.asked.stream().filter(q -> q.options().stream().anyMatch(op -> op.label().contains("optional maneuver"))).count();
        assertEquals(1, first, log(s));
    }

    /** Scry the Hearthstone [vis]'s maneuver comes again with a second block in the same action (Form of Mist, LSJ 20010814-2). */
    @Test
    void scryManeuverAgainAfterFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int iniko = s.ready("Anna", "Iniko, The Black Lion", 9);
        s.on("Anna", "Protean", iniko);
        s.on("Anna", "Protean", iniko);
        int x = s.ready("Bob", "Saxum, Master of Slaves", 6);
        s.on("Bob", "Auspex", x);
        s.on("Bob", "Auspex", x);
        s.hand("Anna", "Form of Mist");
        s.hand("Bob", "Scry the Hearthstone", "Eyes of Argus", "Enhanced Senses");
        s.turn("Anna", Phase.MINION).run("Anna: Iniko, The Black Lion bleeds", "Bob: Saxum, Master of Slaves blocks",
                "Bob: Scry the Hearthstone [vis]", "Anna: Form of Mist [PRO]", "Anna: yes", "Bob: Eyes of Argus [AUS]",
                "Bob: Saxum, Master of Slaves blocks", "Bob: Enhanced Senses [AUS]");
        assertEquals(2, s.g.log().stream().filter(l -> l.startsWith("Iniko, The Black Lion is blocked by Saxum")).count(), log(s));
        assertEquals(2, s.asked.stream().filter(q -> q.options().stream().anyMatch(op -> op.label().contains("optional maneuver"))).count(), log(s));
    }

    /** Static Virtue for a Laibon just influenced in: Aye and Orun in pairs, as many of each (LSJ 20051127). */
    @Test
    void staticVirtueInPairs() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.g.player(0).previousTurn = 1;
        s.c(amavi).influencedTurn = 1;
        s.hand("Anna", "Static Virtue", "Aye", "Aye");
        s.library("Anna", "Orun", "Aye");
        s.turn("Anna", Phase.MASTER).run("Anna: Static Virtue", "Anna: Amavi", "Anna: 1", "Anna: Aye", "Anna: Orun");
        assertEquals(1, s.c(amavi).attached().stream().filter(c -> s.g.name(c).equals("Aye")).count(), log(s));
        assertEquals(1, s.c(amavi).attached().stream().filter(c -> s.g.name(c).equals("Orun")).count(), log(s));
    }

    /** Roll: Obsidian maneuvers with it against Ayelech's block, and the card's replacement may be the card itself. */
    private static Scenario roll(String... bob) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Obsidian", 5);
        s.ready("Bob", "Felicia Mostrom", 4);
        s.hand("Anna", "Roll");
        s.library("Anna", "Dodge", "Dodge");
        s.hand("Bob", bob);
        return s;
    }

    /** Roll comes back to hand from the ash heap as its replacement, after combat. */
    @Test
    void rollBackToHand() {
        Scenario s = roll();
        int r = s.g.player(0).zone(Zone.HAND).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds", "Bob: Felicia Mostrom blocks", "Anna: Roll", "Anna: instead: Roll");
        assertEquals(Zone.HAND, s.c(r).zone, log(s));
    }

    /** Roll must be in the ash heap to come back (RBK targeting-of-cards): gone from it, it is replaced as normal. */
    @Test
    void rollMustBeInTheAshHeap() {
        Scenario s = roll();
        int r = s.g.player(0).zone(Zone.HAND).getFirst();
        s.turn("Anna", Phase.MINION).until("Anna: Obsidian bleeds");
        s.until("Bob: Felicia Mostrom blocks");
        s.until("Anna: Roll");
        s.pending();
        s.g.move(r, Zone.REMOVED, 0);
        s.run();
        assertFalse(offered(s, "Anna", "instead: Roll"), log(s));
        assertEquals(Zone.REMOVED, s.c(r).zone, log(s));
    }

    /** A cancelled Roll is replaced at once, its own replacing clause cancelled with it (LSJ 20080630). */
    @Test
    void rollCancelledIsReplacedAsNormal() {
        Scenario s = roll("Test Annul");
        int r = s.g.player(0).zone(Zone.HAND).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds", "Bob: Felicia Mostrom blocks", "Anna: Roll", "Bob: Test Annul");
        assertTrue(logged(s, "Roll is cancelled") || s.g.log().stream().anyMatch(l -> l.contains("cancel")), log(s));
        assertFalse(offered(s, "Anna", "instead: Roll"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(r).zone, log(s));
    }

    /** Roll's replacement delayed by The Meddling of Semsith may still be Roll itself, when the delay ends (LSJ 20100527). */
    @Test
    void rollDelayedByMeddling() {
        Scenario s = roll();
        int r = s.g.player(0).zone(Zone.HAND).getFirst();
        int m = s.card("Bob", "Meddling of Semsith, The", Zone.IN_PLAY);
        s.c(m).markedSeat = 0;
        s.ready("Anna", "Kamaria", 3); // the minion phase goes on
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds", "Bob: Felicia Mostrom blocks", "Anna: Roll");
        assertEquals(Zone.ASH_HEAP, s.c(r).zone, log(s));
        s.run("Anna: end the minion phase", "Anna: instead: Roll");
        assertEquals(Zone.HAND, s.c(r).zone, log(s));
    }

    /** Roll with Visit from the Capuchin: two replacements "instead", and its player chooses which (ENGINE-CONV-038). */
    @Test
    void rollWithTheCapuchin() {
        Scenario s = roll();
        int r = s.g.player(0).zone(Zone.HAND).getFirst();
        int v = s.card("Anna", "Visit from the Capuchin", Zone.IN_PLAY);
        s.c(v).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds", "Bob: Felicia Mostrom blocks", "Anna: Roll", "Anna: instead: Roll");
        assertTrue(offered(s, "Anna", "instead: Visit from the Capuchin"), log(s));
        assertEquals(Zone.HAND, s.c(r).zone, log(s));
        assertEquals(2, s.c(v).counters, log(s));
    }

    /** Transfusion [THN]: its third counter takes the ally, whatever the ally requires (TOM 19960226-1). */
    @Test
    void transfusionTakesAnAllyItCouldNotRecruit() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angel Chavarria", 3);
        int t = s.ready("Bob", "Marijava Thuggee", 3); // requires a Black Hand vampire
        s.c(t).kinds.put("transfusion@0", 2);
        s.hand("Anna", "Transfusion");
        s.turn("Anna", Phase.MINION).run("Anna: Angel Chavarria bleeds", "Bob: Marijava Thuggee blocks",
                "Anna: Transfusion [THN]");
        assertEquals(0, s.g.controller(t), log(s));
    }

    /** Transfusion [THN] needs damage the vampire inflicted: a Ghoul Retainer's environmental damage doesn't count (ANK 20200517). */
    @Test
    void transfusionNotForEnvironmentalDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Angel Chavarria", 3);
        s.on("Anna", "Ghoul Retainer", a);
        int f = s.ready("Bob", "Felicia Mostrom", 4);
        s.hand("Anna", "Transfusion");
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Angel Chavarria bleeds", "Bob: Felicia Mostrom blocks", "Bob: Dodge");
        assertEquals(3, s.c(f).counters, "the Ghoul Retainer's damage got through: " + log(s));
        assertFalse(offered(s, "Anna", "Transfusion"), log(s));
    }

    /** Travelers Obey the Tenets' damage is ordered by the acting Methuselah with the action's own (ANK 20180206). */
    @Test
    void travelersOrderedByTheActingMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisé", 6);
        s.hand("Anna", "Daring the Dawn");
        s.ready("Bob", "Cao Nguyen", 3);
        s.card("Bob", "Travelers Obey the Tenets", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Lisé bleeds Bob", "Anna: play Daring the Dawn [for] with Lisé");
        assertTrue(s.asked.stream().filter(q -> q.seat() == s.seat("Anna")).anyMatch(q -> q.options().stream()
                .filter(o -> o.label().startsWith("resolve the effect of")).count() == 2), log(s));
    }

    /** Wanderer's Counsel's hunt mode needs a successful hunt: a hunt gaining no blood is not one (LSJ 20050720-2). */
    @Test
    void wanderersCounselNeedsBloodGained() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 2);
        s.ready("Bob", "Kamau Jafari", 6);
        s.hand("Anna", "Wanderer's Counsel");
        s.hand("Bob", "Foul Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi hunts", "Bob: no block", "Bob: play Foul Blood [QUI]");
        assertTrue(logged(s, "Foul Blood"), log(s));
        assertFalse(offered(s, "Anna", "Wanderer's Counsel"), log(s));
    }

    /** Wanderer's Counsel can't be played in a referendum that passes automatically (PIB 20150105, LSJ 19980107). */
    @Test
    void wanderersCounselNotInAnAutomaticPass() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Amavi", 8);
        s.edge("Bob");
        s.hand("Anna", "Political Flux", "Reversal of Fortunes", "Cryptic Rider");
        s.hand("Bob", "Wanderer's Counsel");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Political Flux", "Anna: 8",
                "Anna: Ayelech: 2 votes for", "Anna: Cryptic Rider");
        assertTrue(offered(s, "Bob", "Wanderer's Counsel"), "in the polled referendum: " + log(s));
        int mark = s.asked.size();
        s.run("Anna: Tamoszius plays Reversal of Fortunes");
        assertTrue(s.g.log().contains("the referendum passes automatically"), log(s));
        assertTrue(s.asked.subList(mark, s.asked.size()).stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Wanderer"))), log(s));
    }

    /** Eze's unlock is mandatory: used even when the action left him unlocked, so a second action leaves him locked (LSJ 20051211). */
    @Test
    void ezeUnlockUsedEvenWhenUnlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int eze = s.ready("Anna", "Eze, The Demon Prince", 6);
        s.ready("Bob", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).until("Anna: Eze, The Demon Prince bleeds Bob");
        s.c(eze).locked = false; // as an effect unlocking him before resolution would
        s.run("Bob: no block");
        assertEquals(1, s.c(eze).kinds.getOrDefault("eze_turn", 0), log(s));
        s.run("Anna: Eze, The Demon Prince hunts");
        assertTrue(s.c(eze).locked, "his unlock used already: " + log(s));
    }

    /** Genina goes to torpor instead of being burned by a blood hunt, so she can't play Lay Low (ANK 20220810). */
    @Test
    void geninaNoLayLow() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.ready("Anna", "Genina, The Red Poet", 4);
        s.c(g).sect = "Anarch";
        s.torpor("Bob", "Crystal Lynn", 2);
        s.hand("Anna", "Lay Low");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Genina, The Red Poet diablerises Crystal Lynn",
                "Bob: burn the Edge: 1 vote for");
        assertTrue(logged(s, "the referendum passes"), log(s));
        assertFalse(offered(s, "Anna", "Lay Low"), log(s));
        assertEquals(Zone.TORPOR, s.c(g).zone(), log(s));
    }

    /** Helena [MERGED] is Independent, also merged onto a base version made Anarch (ANK 20180524). */
    @Test
    void helenaMergedIndependent() {
        Scenario s = Scenario.table("Anna", "Bob");
        int base = s.g.newCard(200586, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 3;
        s.c(base).sect = "Anarch";
        int adv = s.g.newCard(200587, s.seat("Anna"), Zone.UNCONTROLLED);
        s.g.merge(base, adv);
        assertEquals("Independent", s.g.sect(base));
    }

    /** Helena [MERGED] is immune to damage from demons: none is inflicted, outside combat too (LSJ 20010627). */
    @Test
    void helenaMergedImmuneToDemons() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int hunter = s.card("Anna", "Abyssal Hunter", Zone.READY);
        s.c(hunter).counters = 4;
        int base = s.g.newCard(200586, s.seat("Bob"), Zone.READY);
        s.c(base).counters = 3;
        int adv = s.g.newCard(200587, s.seat("Bob"), Zone.UNCONTROLLED);
        s.g.merge(base, adv);
        s.turn("Anna", Phase.MINION).run("Anna: Abyssal Hunter action: damage", "Anna: Bob", "Anna: Helena", "Bob: no block");
        assertTrue(logged(s, "is immune to damage from Abyssal Hunter"), log(s));
        assertEquals(3, s.c(base).counters, log(s));
        assertEquals(Zone.READY, s.c(base).zone(), log(s));
    }

    /** Helena pays no blood for Kindred Coercion, whatever X she chooses (LSJ 20051117). */
    @Test
    void helenaAnyXForKindredCoercion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        s.ready("Anna", "Ayelech", 3);
        s.ready("Anna", "Kathy Glens", 3);
        int h = s.g.newCard(200587, s.seat("Bob"), Zone.READY);
        s.c(h).counters = 1;
        s.hand("Anna", "Giovanni Acceptance");
        s.hand("Bob", "Kindred Coercion");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley plays Giovanni Acceptance",
                "Anna: Giovanni Acceptance: 1 vote for", "Bob: [dom] with Helena (X = 3)", "Bob: Timothy Crowley", "Bob: Ayelech");
        assertTrue(logged(s, "Kindred Coercion"), log(s));
        assertEquals(1, s.c(h).counters, log(s));
    }

    /** A vampire Hermana Hambrienta makes with The Embrace is in a circle of one of its own, not Mexico City (LSJ 20091012). */
    @Test
    void hermanaEmbraceCircleOfOne() {
        for (String name : List.of("Hermana Hambrienta Mayor", "Hermana Hambrienta Menor")) {
            Scenario s = Scenario.table("Anna", "Bob");
            int h = s.ready("Anna", name, 3);
            int e = s.card("Anna", "Embrace, The", Zone.HAND);
            s.turn("Anna", Phase.MINION).run("Anna: " + name + " plays Embrace, The");
            assertEquals(Zone.READY, s.c(e).zone(), log(s));
            assertEquals("Mexico City", Statics.circle(s.g, h), log(s));
            assertNotEquals("Mexico City", Statics.circle(s.g, e), log(s));
        }
    }

    /** Jibade gets +1 stealth on The Summoning [PRE], an action that recruits (LSJ 20091207). */
    @Test
    void jibadeStealthOnTheSummoning() {
        Scenario s = Scenario.table("Anna", "Bob");
        int j = s.ready("Anna", "Jibade el-Bahrawi", 6);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Summoning, The");
        s.library("Anna", "Ghouled Street Thug");
        s.turn("Anna", Phase.MINION).until("Anna: Jibade el-Bahrawi plays Summoning, The [PRE]");
        s.g.next(); // announced: the block question
        assertEquals(2, s.g.stealth(j), log(s) + DeckRulingsTest.asked(s));
    }

    /** Tupdog's Visceratika discount counts for a card played as [vis], one of its Discipline choices (PIB 20150924-2). */
    @Test
    void tupdogDiscountAsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int t = s.ready("Bob", "Tupdog", 2);
        s.hand("Bob", "Stone Quills");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds", "Bob: Tupdog blocks", "Bob: strike with Stone Quills [vis]");
        assertTrue(logged(s, "Stone Quills"), log(s));
        assertEquals(1, s.c(t).counters, "1 blood for the hand strike's damage, none for the card: " + log(s));
    }

    /** Nergal: a card he can pay only with his ability uses it as the action resolves; there is no paying without it (LSJ 20091021-2). */
    @Test
    void nergalMustUseTheReduction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int n = s.ready("Anna", "Nergal", 1);
        s.ready("Bob", "Brazil", 2);
        s.hand("Anna", "Propaganda");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Nergal plays Propaganda [pre]", "Anna: 1 blood less", "Bob: no block");
        assertTrue(s.asked.stream().filter(q -> q.kind().equals("play.cost")).allMatch(q -> q.options().stream().noneMatch(o -> o.label().equals("pay"))),
                log(s));
        assertEquals(0, s.c(n).counters, log(s));
        assertTrue(s.pool("Bob") < pool, "the bleed: " + log(s));
    }

    /** Nergal who lost blood during the action may use his ability to pay at resolution (LSJ 20091021-2). */
    @Test
    void nergalAfterLosingBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int n = s.ready("Anna", "Nergal", 2);
        s.ready("Bob", "Brazil", 2);
        s.hand("Anna", "Propaganda");
        s.turn("Anna", Phase.MINION).until("Anna: Nergal plays Propaganda [pre]");
        s.g.next(); // announced with 2 blood: no reduction needed then
        s.c(n).counters = 1;
        s.run("Bob: no block", "Anna: 1 blood less");
        assertEquals(0, s.c(n).counters, log(s));
        assertFalse(logged(s, "fizzles"), log(s));
    }

    /** Nergal who can't pay even with his ability doesn't use it: the action fizzles with it unused (LSJ 20091021-2). */
    @Test
    void nergalCannotPayEvenReduced() {
        Scenario s = Scenario.table("Anna", "Bob");
        int n = s.ready("Anna", "Nergal", 2);
        s.ready("Bob", "Brazil", 2);
        s.hand("Anna", "Propaganda");
        s.turn("Anna", Phase.MINION).until("Anna: Nergal plays Propaganda [pre]");
        s.g.next();
        s.c(n).counters = 0;
        s.run("Bob: no block");
        assertFalse(offered(s, "Anna", "1 blood less"), log(s));
        assertTrue(logged(s, "fizzles"), log(s));
    }

    /** Nergal's card cancelled as it is played, its cost not paid: his ability is not used for the turn (LSJ 20091021-2). */
    @Test
    void nergalCancelledCardLeavesTheAbility() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nergal", 1);
        s.ready("Bob", "Felicia Mostrom", 4);
        s.hand("Anna", "Skin of Steel", "Skin of Steel");
        s.hand("Bob", "Test Annul");
        s.turn("Anna", Phase.MINION).run("Anna: Nergal bleeds", "Bob: Felicia Mostrom blocks", "Anna: Skin of Steel [for]",
                "Bob: Test Annul", "Anna: Skin of Steel [for]", "Anna: 1 blood less");
        assertTrue(logged(s, "is cancelled") || log(s).contains("cancel"), log(s));
        assertTrue(offered(s, "Anna", "1 blood less"), "for the second Majesty: " + log(s));
    }

    /** Quincy's two actions come in two different turns: the same action can't be taken twice in one turn (ANK 20170202). */
    @Test
    void quincyTwoTurns() {
        Scenario s = Scenario.table("Anna", "Bob");
        int q = s.ready("Anna", "Quincy, The Trapper", 4);
        s.ready("Bob", "Ayelech", 3);
        int ally = s.card("Bob", "Ghouled Street Thug", Zone.READY);
        s.c(ally).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Quincy, The Trapper action: trap an ally", "Anna: Bob", "Anna: Ghouled Street Thug",
                "Bob: no block");
        assertEquals(1, s.c(ally).kinds.getOrDefault("trap@0", 0), log(s));
        s.c(q).locked = false;
        int mark = s.asked.size();
        s.run();
        assertTrue(s.asked.subList(mark, s.asked.size()).stream().noneMatch(x -> x.options().stream()
                .anyMatch(o -> o.label().contains("trap an ally"))), log(s));
        assertEquals(Zone.READY, s.c(ally).zone(), log(s));
    }

    /** Troglodytia looks at a hand after a master card whose replacement waits (Wash): without the replacement (ANK 20180512). */
    @Test
    void troglodytiaWithoutTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Troglodytia", 4);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Dreams of the Sphinx");
        s.hand("Bob", "Wash", "Dodge");
        s.library("Bob", "Deflection");
        s.turn("Anna", Phase.MASTER).run("Anna: Dreams of the Sphinx", "Bob: Wash", "Anna: yes");
        assertTrue(logged(s, "Anna looks at Bob's hand"), log(s));
        List<Integer> hand = s.g.player(1).zone(Zone.HAND);
        assertEquals(1, hand.size(), "Wash not replaced: " + log(s));
        assertTrue(hand.stream().allMatch(c -> s.g.knows(0, c)), log(s));
    }

    /** Wamukota's continuation keeps the reactions played, the blocker's intercept among them (RTR 19941109, ANK 20190116). */
    @Test
    void wamukotaKeepsTheReactions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Wamukota", 5);
        s.ready("Anna", "Ugadja", 8);
        int a = s.ready("Bob", "Ayelech", 3);
        s.hand("Bob", "Enhanced Senses");
        s.ready("Bob", "Tamoszius", 3); // the Enhanced Senses still on the action after it continues
        s.hand("Anna", "Caiaphas Smith");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja recruits Caiaphas Smith", "Bob: Ayelech blocks", "Bob: Enhanced Senses [aus]",
                "Anna: use Wamukota");
        assertTrue(logged(s, "Enhanced Senses"), log(s));
        assertTrue(s.g.player(0).zone(Zone.READY).stream().anyMatch(c -> s.g.name(c).equals("Caiaphas Smith")), log(s));
    }

    /** Wamukota uses his ability from torpor (LSJ 20011022). */
    @Test
    void wamukotaFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Wamukota", 5);
        s.ready("Anna", "Ugadja", 8);
        int a = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Mr. Winthrop", a); // +1 intercept
        s.hand("Anna", "Caiaphas Smith");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja recruits Caiaphas Smith", "Bob: Ayelech blocks", "Anna: use Wamukota");
        assertTrue(s.c(a).locked, log(s));
        assertTrue(s.g.player(0).zone(Zone.READY).stream().anyMatch(c -> s.g.name(c).equals("Caiaphas Smith")), log(s));
    }

    /** Zhenga's additional allies are not played in the normal way: Direct Intervention can't cancel them (LSJ 20060530-2). */
    @Test
    void zhengaAlliesNotPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Zhenga", 5);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Arcanum Investigator", "Arcanum Investigator");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Zhenga recruits Arcanum Investigator", "Anna: burn X blood", "Bob: no block",
                "Anna: yes", "Anna: Arcanum Investigator");
        assertEquals(2, s.g.player(0).zone(Zone.READY).stream().filter(c -> s.g.name(c).equals("Arcanum Investigator")).count(), log(s));
        assertEquals(1, s.asked.stream().filter(q -> q.seat() == 1).filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Direct Intervention"))).count(), "only for the recruit itself: " + log(s));
    }
}
