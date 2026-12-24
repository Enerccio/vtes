package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The words that the catalog names for a parameter do something in the engine, each its own thing; and cards whose words, or whose delayed parts, depend on that. */
class ParameterValuesTest {

    private static final int ID = 1_000_000;

    private static Set<String> wordsOf(String call, String param) {
        return Catalog.values(Catalog.primitive(call).orElseThrow().params().stream().filter(p -> p.name().equals(param)).findFirst().orElseThrow()).names();
    }

    @Test
    void everyKindOfMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int prince = s.ready("Anna", "Angus the Unruled", 8);
        int small = s.ready("Anna", "Anastasia Grey", 3);
        int infernal = s.ready("Anna", "Arishat", 4);
        int wolf = s.card("Anna", "Renegade Garou", Zone.READY);
        int mortal = s.card("Anna", "Carlton Van Wyk", Zone.READY);
        int zombie = s.card("Anna", "Gravebound Drone", Zone.READY);
        List<Integer> all = List.of(prince, small, infernal, wolf, mortal, zombie);
        for (String kind : Catalog.MINION_KINDS) {
            all.forEach(m -> Statics.is(s.g, kind, m)); // none of them is unknown
        }
        IntPredicate vampire = s.g::isVampire;
        for (int m : all) {
            assertEquals(vampire.test(m), Statics.is(s.g, "vampires", m));
            assertEquals(!vampire.test(m), Statics.is(s.g, "allies", m));
        }
        assertTrue(Statics.is(s.g, "titled_vampires", prince) && !Statics.is(s.g, "untitled", prince) && Statics.is(s.g, "untitled", small));
        assertTrue(Statics.is(s.g, "non_mortal_allies", wolf) && Statics.is(s.g, "non_zombie_allies", wolf) && !Statics.is(s.g, "non_zombie_allies", zombie));
        assertTrue(Statics.is(s.g, "infernal", infernal) && !Statics.is(s.g, "infernal", small) && !Statics.is(s.g, "infernal", wolf));
        assertTrue(Statics.is(s.g, "small_noninfernal", small) && !Statics.is(s.g, "small_noninfernal", prince) && !Statics.is(s.g, "small_noninfernal", wolf));
    }

    /** Righteous Endeavor: "+1 intercept against infernal minions", and against no others. */
    @Test
    void interceptAgainstInfernals() {
        for (String acting : List.of("Arishat", "Seren Sukardi")) {
            Scenario s = Scenario.table("Anna", "Bob");
            int righteous = s.ready("Bob", "Righteous Endeavor", 8);
            s.ready("Anna", acting, 4);
            s.turn("Anna", Phase.MINION).until("Anna: " + acting + " bleeds Bob");
            s.g.next();
            assertEquals(acting.equals("Arishat") ? 1 : 0, s.g.intercept(righteous), log(s));
        }
    }

    @Test
    void everyPhase() {
        for (String phase : wordsOf("in_phase", "phase")) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.turn("Anna", Phase.valueOf(phase.toUpperCase()));
            for (String other : wordsOf("in_phase", "phase")) {
                assertEquals(phase.equals(other), Eval.bool(s.g, condition("in_phase(\"" + other + "\", you)"), Abilities.env(s.g, s.card("Anna", "Hidden Strength", Zone.HAND), -1)), phase + " " + other);
            }
        }
    }

    private static Ir.Expr condition(String text) {
        Ir.CardProgram p = CardScripts.compileCustom(ID, "card " + ID + " \"X\" { traits { type: [MASTER] text: \"\"\"X.\"\"\" } static if " + text + " { hand_size(you, +1) } }", null).scripts().cards().getFirst();
        return p.modes().getFirst().statics().getFirst().condition();
    }

    /** "Weapons cost him 1 fewer blood or pool" (Izhim abd Azrael), and nothing else he equips with does. */
    @Test
    void weaponsCostLess() {
        assertEquals(3, paid("Izhim abd Azrael", "Flamethrower"));
        assertEquals(4, paid("Angus the Unruled", "Flamethrower"));
        assertEquals(1, paid("Izhim abd Azrael", "Kevlar Vest"));
    }

    private static int paid(String vampire, String equipment) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", vampire, 6);
        s.hand("Anna", equipment);
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: " + vampire + " equips with " + equipment);
        return pool - s.pool("Anna");
    }

    /** What an ally is stands at the head of its text; one that is something else instead (Pressing Flesh: "a zombie instead of what it used to be") is only that. */
    @Test
    void aKindInstead() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        int wolf = s.card("Anna", "Cry Wolf", Zone.ASH_HEAP);
        s.c(wolf).burnedTurn = 0;
        s.hand("Anna", "Pressing Flesh");
        s.turn("Anna", Phase.MINION).run("Anna: Abebe plays Pressing Flesh [thn]", "Anna: Cry Wolf");
        for (String kind : List.of("zombie", "werewolf")) {
            assertEquals(kind.equals("zombie"), Eval.bool(s.g, condition("you.others_control_kind(\"" + kind + "\")"), Abilities.env(s.g, s.card("Bob", "Hidden Strength", Zone.HAND), -1)), kind);
        }
    }

    /** Kiss of Lachesis [ser]: "Burn a retainer or non-unique equipment", whatever the retainer's text begins with. */
    @Test
    void kissOfLachesisBurnsAnyRetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int owl = s.on("Bob", "Raven Spy", s.ready("Bob", "Aaron Bathurst", 4));
        s.hand("Anna", "Kiss of Lachesis");
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Kiss of Lachesis [ser]", "Anna: Raven Spy");
        assertEquals(Zone.ASH_HEAP, s.c(owl).zone, log(s) + asked(s));
    }

    /** Collapse the Arches: "a ready vampire who has blocked a directed action", whatever kind of action that is (Arson burns a location). */
    @Test
    void collapseTheArchesAfterAnyDirectedAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int acting = s.ready("Anna", "Angus the Unruled", 9);
        s.ready("Bob", "Alabástrom", 7);
        s.card("Bob", "Creepshow Casino", Zone.IN_PLAY);
        s.hand("Anna", "Arson");
        s.hand("Bob", "Collapse the Arches", "Flash");
        s.turn("Anna", Phase.MINION).run("Anna: Angus the Unruled plays Arson", "Anna: Bob", "Anna: Creepshow Casino", "Bob: Alabástrom blocks", "Bob: Flash", "Bob: maneuver", "Bob: strike with Collapse the Arches [VIS]");
        assertEquals(5, s.c(acting).counters(), "4 damage mended: " + log(s));
    }

    /** "You cannot steal a card from yourself" (Rulebook p. 44): a location that others may steal is not offered to its controller's own minions. */
    @Test
    void nobodyStealsFromThemselves() {
        for (String owner : List.of("Anna", "Bob")) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Kamaria", 3);
            int base = s.card(owner, "Powerbase: Tshwane", Zone.IN_PLAY);
            s.turn("Anna", Phase.MINION);
            assertEquals(owner.equals("Bob"), s.run().labels().stream().anyMatch(l -> l.contains("steal")), s.labels().toString());
            if (owner.equals("Bob")) {
                s.run("Anna: steal");
                assertEquals(s.seat("Anna"), s.g.controller(base), log(s));
            }
        }
    }

    /** Skaald: "Any older non-titled Gangrel can steal this card", but no one from the Methuselah who has it. */
    @Test
    void nobodyPutsTheirOwnCardOnAnother() {
        for (String owner : List.of("Anna", "Bob")) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Bear Paw", 5);
            s.on(owner, "Skaald", s.ready(owner, "Anastasia Grey", 3));
            s.turn("Anna", Phase.MINION);
            assertEquals(owner.equals("Bob"), s.run().labels().stream().anyMatch(l -> l.contains("steal")), s.labels().toString());
        }
    }

    /** Cobra Fangs [SER]: "the opposing vampire goes to torpor during their next unlock phase". */
    @Test
    void cobraFangsLater() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int aaron = s.ready("Bob", "Aaron Bathurst", 4);
        s.hand("Anna", "Cobra Fangs");
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Bob: Aaron Bathurst blocks", "Anna: strike with Cobra Fangs [SER]");
        assertEquals(Zone.READY, s.c(aaron).zone, log(s) + asked(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(Zone.TORPOR, s.c(aaron).zone, log(s) + asked(s));
    }

    /** Grasp the Ghostly: "During your unlock phase, burn 1 pathos counter from that equipment. Remove the equipment from the game if it has no pathos counters." */
    @Test
    void graspTheGhostlyRunsOut() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brigitte Mandisa", 5);
        int vest = s.card("Bob", "Kevlar Vest", Zone.ASH_HEAP);
        s.hand("Anna", "Grasp the Ghostly");
        int grasp = s.g.player(0).zone(Zone.HAND).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Brigitte Mandisa plays Grasp the Ghostly [NEC]", "Anna: Kevlar Vest");
        assertEquals(Zone.IN_PLAY, s.c(grasp).zone, log(s) + asked(s));
        for (int left = 2; left >= 0; left--) {
            s.turn("Bob", Phase.UNLOCK).run();
            s.turn("Anna", Phase.UNLOCK).run();
            assertEquals(left > 0 ? Zone.ON_CARD : Zone.REMOVED, s.c(vest).zone, left + log(s));
        }
        assertEquals(Zone.ASH_HEAP, s.c(grasp).zone, log(s));
    }
}
