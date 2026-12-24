package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DraftEffectsGameTest.table;
import static com.github.enerccio.vtes.engine.DraftEffectsGameTest.vampire;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The draft effects that are effects of their own (docs/draft.md): the ones alike together, the others one by one. */
class DraftOwnEffectsTest {

    /** A table at which Anna's vampire with every Discipline has the card, and Bob a vampire without any. */
    private static Scenario against(String card) {
        Scenario s = table(true);
        vampire(s, "Anna", "All Round", Zone.READY, 6);
        vampire(s, "Bob", "Plain One", Zone.READY, 5);
        s.hand("Anna", card);
        return s;
    }

    private static int only(Scenario s, String player) {
        return s.g.player(s.seat(player)).zone(Zone.READY).getFirst();
    }

    private static void draft(Scenario s, String card, String... more) {
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains(card) && l.contains("\"draft\"")), card + " was not played\n" + log(s));
        for (String m : more) {
            assertTrue(log(s).contains(m), card + ": " + m + "\n" + log(s));
        }
    }

    /** "+1 stealth.": a block without intercept fails, and what the printed text asks for is not asked (Forgotten Labyrinth in a bleed). */
    @Test
    void stealth() {
        Map<String, Integer> costs = new LinkedHashMap<>(Map.of("Command of the Beast [obt]", 0, "Elder Impersonation [dem]", 1, "Forgotten Labyrinth", 1, "Lost in Crowds [pro]", 0, "Spying Mission [pro]", 0,
                "Rapid Change [obf]", 1, "Faceless Night", 2, "Leverage [dom]", 0, "Mirror's Visage [nec]", 1, "Hide the Mind [obf]", 0));
        costs.forEach((card, cost) -> {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: Plain One blocks", "Anna: " + card + " \"draft\"");
            assertEquals(29, s.pool("Bob"), card + "\n" + log(s));
            assertEquals(6 - cost, s.c(only(s, "Anna")).counters, card + "\n" + log(s));
        });
    }

    /** "+1 intercept.": a hunt with 1 stealth is blocked. */
    @Test
    void intercept() {
        for (String card : List.of("Instinctive Reaction [aus]", "Enhanced Senses [ani]", "Precognition [dem]", "Read the Winds [aus]", "Telepathic Misdirection [dom]", "Open Dossier", "Familial Bond")) {
            Scenario s = table(true);
            vampire(s, "Anna", "Plain One", Zone.READY, 2);
            String blocker = card.startsWith("Open") ? "A Haqim" : card.startsWith("Familial") ? "A Laibon" : "All Round";
            vampire(s, "Bob", blocker, Zone.READY, 5);
            s.hand("Bob", card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: Plain One hunts", "Bob: " + blocker + " blocks", "Bob: " + card + " \"draft\"");
            assertTrue(log(s).contains("is blocked by"), card + "\n" + log(s));
        }
    }

    /** Strikes: the damage to the opposing vampire and to the one that strikes, which has its card's cost to pay too. */
    @Test
    void strikes() {
        Map<String, List<Integer>> all = new LinkedHashMap<>();
        for (String c : List.of("Form of Mist [cel]", "Acrobatics", "Apportation [aus]", "Meld with the Land", "Staredown [aus]", "Superior Mettle [dom]", "Charismatic Aura [aus]", "Charismatic Aura [pre]",
                "Invoke Poison Glands [aus]", "Burst of Sunlight [aus]", "Catatonic Fear [obf]", "Psychic Assault [pre]")) {
            all.put(c, List.of(0, 0));
        }
        for (String c : List.of("Stunt Cycle [obt]", "Walk of Flame [obt]", "Clockwerx [san]", "Taming the Beast [pot]", "Death Seeker")) {
            all.put(c, List.of(2, 1));
        }
        all.put("Kraken's Kiss", List.of(1, 1));
        all.put("Soul Burn [cel]", List.of(1, 1));
        for (Map.Entry<String, List<Integer>> e : all.entrySet()) {
            String name = e.getKey().replaceFirst(" \\[.*", "");
            Scenario s = against(name);
            int cost = Scenario.byName(name).traits().bloodCost() == null ? 0 : Integer.parseInt(String.valueOf(Scenario.byName(name).traits().bloodCost()));
            s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: Plain One blocks", "Anna: strike with " + e.getKey() + " \"draft\"");
            assertEquals(5 - e.getValue().get(0), s.c(only(s, "Bob")).counters, e.getKey() + "\n" + log(s));
            assertEquals(6 - e.getValue().get(1) - cost, s.c(only(s, "Anna")).counters, e.getKey() + "\n" + log(s));
        }
    }

    /** Strikes that need another table: a Coma and a Body Flare only against a younger vampire (or an ally), a hand or melee weapon strike at +1. */
    @Test
    void strikesAgainstSome() {
        for (boolean younger : List.of(true, false)) {
            for (String card : List.of("Coma [obt]", "Body Flare")) {
                Scenario s = table(true);
                vampire(s, "Anna", "All Round", Zone.READY, 6);
                int o = vampire(s, "Bob", younger ? "Young One" : "Old One", Zone.READY, 3);
                s.hand("Anna", card.replaceFirst(" \\[.*", ""));
                s.turn("Anna", Phase.MINION);
                if (younger) {
                    s.run("Anna: All Round bleeds Bob", "Bob: blocks", "Anna: strike with " + card + " \"draft\"");
                    assertEquals(Zone.TORPOR, s.c(o).zone, card + "\n" + log(s));
                } else {
                    s.run("Anna: All Round bleeds Bob", "Bob: blocks");
                    assertTrue(s.asked.stream().flatMap(q -> q.options().stream()).noneMatch(l -> l.label().contains("strike with " + card + " \"draft\"")), log(s) + s.asked);
                }
            }
        }
        Scenario s = table(true);
        vampire(s, "Anna", "All Round", Zone.READY, 6);
        int ally = s.ready("Bob", "War Ghoul", 1);
        s.hand("Anna", "Body Flare");
        s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: blocks", "Anna: strike with Body Flare \"draft\"");
        assertEquals(Zone.ASH_HEAP, s.c(ally).zone, log(s));

        s = against("Quick Jab");
        int sword = s.on("Anna", "Bastard Sword", only(s, "Anna"));
        s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: blocks", "Anna: strike with Quick Jab \"draft\"", "Anna: weapon_strike");
        assertEquals(2, s.c(only(s, "Bob")).counters, "strength 1, the sword's 1 and 1 more\n" + log(s));
        assertEquals(only(s, "Anna"), s.c(sword).host);
    }

    /** Maneuvers, some with their card replaced after combat; a press; one more strike. */
    @Test
    void theRestOfCombat() {
        for (String card : List.of("Aid from Bats", "Quick Meld [cel]", "Blur", "Chiropteran Marauder", "Pursuit [pot]", "Swallowed by the Night", "Olid Loa")) {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            s.library("Anna", "Deflection", "Deflection");
            s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: Plain One blocks", "Anna: " + card + " \"draft\"");
            assertTrue(log(s).contains("range: long"), log(s));
            List<String> log = s.g.log();
            boolean late = card.equals("Aid from Bats") || card.equals("Chiropteran Marauder") || card.startsWith("Swallowed");
            int replaced = java.util.stream.IntStream.range(0, log.size()).filter(k -> log.get(k).contains("Anna replaces")).findFirst().orElse(-1);
            assertEquals(late, replaced > log.indexOf("combat ends"), card + "\n" + log);
            assertEquals(1, s.g.player(0).zone(Zone.HAND).size(), card + "\n" + log);
        }
        for (String card : List.of("Immortal Grapple [obt]", "Psyche! [obt]")) {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: Plain One blocks", "Anna: " + card + " \"draft\"");
            assertEquals(3, s.c(only(s, "Bob")).counters, "two rounds\n" + log(s));
        }
        for (String card : List.of("Backstab", "Quickness [aus]", "Sanguinary Wind [cel]")) {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            s.hand("Anna", card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: Plain One blocks", "Anna: " + card + " \"draft\"");
            assertEquals(3, s.c(only(s, "Bob")).counters, "two strikes\n" + log(s));
            assertEquals(1, s.asked("Anna", "combat.additional").size(), "limited: the second copy is not offered\n" + log(s));
        }
    }

    /** "Prevent 1 damage." */
    @Test
    void prevention() {
        for (String card : List.of("Resilience [pro]", "Jua Vema [for]")) {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: Plain One blocks", "Anna: " + card + " \"draft\"");
            assertEquals(6, s.c(only(s, "Anna")).counters, log(s));
        }
    }

    /** Bleeds by a card: how much, and at what stealth. */
    @Test
    void bleeds() {
        Map<String, List<Integer>> all = new LinkedHashMap<>();
        all.put("Enchant Kindred", List.of(2, 0));
        all.put("Intimidation [pot]", List.of(2, 0));
        all.put("Restructure [dem]", List.of(2, 0));
        all.put("Public Trust [obf]", List.of(1, 1));
        all.put("Hive Mind [san]", List.of(1, 0));
        all.put("Precision [cel]", List.of(1, 0));
        all.put("Vermin Channel [ani]", List.of(1, 0));
        all.forEach((card, n) -> {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: " + card + " \"draft\"");
            assertEquals(30 - n.get(0), s.pool("Bob"), card + "\n" + log(s));
            s = against(card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: " + card + " \"draft\"", "Bob: Plain One blocks");
            assertEquals(n.get(1) == 0, log(s).contains("is blocked by"), card + "\n" + log(s));
        });
    }

    /** "Allies cannot block this action.": Command as an action is announced, and Restructure's bleed; a vampire can. */
    @Test
    void alliesCannotBlock() {
        for (boolean ally : List.of(true, false)) {
            for (String card : List.of("Command", "Restructure")) {
                Scenario s = table(true);
                vampire(s, "Anna", "All Round", Zone.READY, 6);
                if (ally) {
                    s.ready("Bob", "War Ghoul", 1);
                } else {
                    vampire(s, "Bob", "Plain One", Zone.READY, 5);
                }
                s.hand("Anna", card);
                s.turn("Anna", Phase.MINION);
                if (card.equals("Command")) {
                    s.run("Anna: All Round bleeds Bob", "Anna: play Command \"draft\"");
                } else {
                    s.run("Anna: Restructure [dem] \"draft\"");
                }
                assertEquals(!ally, !s.asked("Bob", "action.block").isEmpty(), card + "\n" + log(s));
            }
        }
    }

    /** Flurry of Action: up to three cards discarded, each replaced. */
    @Test
    void flurryOfAction() {
        Scenario s = against("Flurry of Action");
        s.hand("Anna", "Deflection", "Conditioning", "Majesty");
        s.library("Anna", "Blur", "Blur", "Blur", "Blur");
        s.turn("Anna", Phase.MINION).run("Anna: Flurry of Action \"draft\"", "Anna: Deflection", "Anna: Majesty", "Anna: Conditioning");
        assertEquals(List.of("Blur", "Blur", "Blur", "Blur"), s.g.player(0).zone(Zone.HAND).stream().map(s.g::name).toList(), log(s));
    }

    /** Cards found: an ally or retainer in the library (Far Mastery), any card on top of it (Development), a card in the ash heap (Threading the Path of Orpheus). */
    @Test
    void cardsFound() {
        Scenario s = against("Far Mastery");
        int ally = s.card("Anna", "Vagabond Mystic", Zone.LIBRARY);
        s.library("Anna", "Deflection", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Far Mastery \"draft\"");
        assertEquals(Zone.HAND, s.c(ally).zone, log(s));

        s = against("Development");
        s.library("Anna", "Blur", "Blur", "Blur");
        int found = s.card("Anna", "Majesty", Zone.LIBRARY);
        s.library("Anna", "Blur", "Blur", "Blur");
        s.turn("Anna", Phase.MASTER).run("Anna: Development \"draft\"", "Anna: Majesty");
        assertTrue(s.g.player(0).zone(Zone.LIBRARY).getFirst() == found || s.c(found).zone == Zone.HAND, log(s));

        s = against("Threading the Path of Orpheus");
        int back = s.card("Anna", "Majesty", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Threading the Path of Orpheus [nec] \"draft\"", "Anna: Majesty");
        assertEquals(Zone.HAND, s.c(back).zone, log(s));
    }

    /** "Burn the Edge to gain 2 pool.": the Edge is the cost, so the card is no action without it; Epiphany needs nothing but a vampire. */
    @Test
    void poolGained() {
        for (String card : List.of("Art Scam", "Off Kilter")) {
            for (boolean edge : List.of(true, false)) {
                Scenario s = against(card);
                if (edge) {
                    s.edge("Anna");
                }
                s.turn("Anna", Phase.MINION);
                assertEquals(edge, s.labels().stream().anyMatch(l -> l.contains(card)), s.labels().toString());
                if (edge) {
                    s.run("Anna: " + card + " \"draft\"");
                    assertEquals(32, s.pool("Anna"), log(s));
                    assertEquals(null, s.edge(), log(s));
                }
            }
        }
        Scenario s = against("Epiphany");
        s.turn("Anna", Phase.MINION).run("Anna: Epiphany \"draft\"");
        assertEquals(32, s.pool("Anna"), log(s));
    }

    /** Reducing a bleed: Darksight by 1, Forced Vigilance by 2, by a vampire that is not locked too. */
    @Test
    void lesserBleeds() {
        for (Map.Entry<String, Integer> e : Map.of("Darksight [dom]", 29, "Forced Vigilance", 30).entrySet()) {
            Scenario s = table(true);
            vampire(s, "Anna", "All Round", Zone.READY, 6);
            vampire(s, "Bob", "All Round", Zone.READY, 6);
            s.hand("Anna", "Intimidation");
            s.hand("Bob", e.getKey().replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: Intimidation [pre]", "Bob: " + e.getKey() + " \"draft\"");
            assertEquals(e.getValue(), s.pool("Bob"), log(s));
        }
    }

    /** The Art of Love on a vampire: burned for +1 bleed. */
    @Test
    void artOfLove() {
        Scenario s = against("Art of Love, The");
        int v = only(s, "Anna");
        s.turn("Anna", Phase.MASTER).run("Anna: Art of Love, The \"draft\"", "Anna: All Round");
        assertFalse(s.c(v).attached.isEmpty(), log(s) + s.asked);
        int card = s.c(v).attached.getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Anna: use Art of Love, The");
        assertEquals(28, s.pool("Bob"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(card).zone);
    }

    /** Votes: Awe's X for X blood, and Kindred Manipulation on a younger vampire's. */
    @Test
    void votes() {
        Scenario s = against("Awe");
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: All Round plays Kine Resources Contested", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: play Awe [pot] \"draft\" with All Round (X = 3)", "Anna: All Round: 3 votes for");
        assertEquals(3, s.c(only(s, "Anna")).counters, log(s));
        assertEquals(27, s.pool("Bob"), log(s));

        // a primogen of capacity 6, or one of 11: the older one is not chosen
        for (boolean younger : List.of(true, false)) {
            Scenario k = against("Kindred Manipulation");
            k.hand("Anna", "Kine Resources Contested");
            String voter = younger ? "Antoinette, She Who Watches" : "Arika";
            k.ready("Bob", voter, 5);
            List<String> steps = new java.util.ArrayList<>(List.of("Anna: All Round plays Kine Resources Contested", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob",
                    "Anna: 1 point to Anna", "Anna: Kindred Manipulation \"draft\""));
            if (younger) {
                steps.add("Anna: " + voter);
            }
            k.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
            assertEquals(!younger, k.asked("Bob", "referendum.polling").stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().startsWith(voter)), log(k) + k.asked);
        }
    }

    /** Cryptic Rider: played now, the next referendum passes this turn or before the end of the next one, no later. */
    @Test
    void crypticRider() {
        for (int turns : List.of(0, 1, 2)) {
            Scenario s = against("Cryptic Rider");
            s.ready("Bob", "Arika", 5);
            vampire(s, "Anna", "Plain One", Zone.READY, 3);
            s.hand("Anna", "Kine Resources Contested");
            s.turn("Anna", Phase.MINION, 4);
            s.g.player(0).lastTurn = 4;
            s.run("Anna: All Round hunts", "Anna: Cryptic Rider \"draft\"");
            for (int i = 1; i <= turns; i++) {
                s.turn("Anna", Phase.MINION, 4 + 3 * i);
                s.g.player(0).previousTurn = s.g.player(0).lastTurn;
                s.g.player(0).lastTurn = 4 + 3 * i;
            }
            s.run("Anna: Plain One plays Kine Resources Contested", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
            assertEquals(turns < 2, log(s).contains("passes automatically"), turns + "\n" + log(s));
        }
    }

    /** Force of Will by a vampire that is not locked, which unlocks; Guard Dogs wakes a locked one. */
    @Test
    void unlockedAndAwake() {
        Scenario s = against("Force of Will");
        s.turn("Anna", Phase.MINION).run("Anna: Force of Will [aus] \"draft\"");
        assertFalse(s.c(only(s, "Anna")).locked, log(s));

        s = against("Guard Dogs");
        s.hand("Bob", "Guard Dogs");
        s.c(only(s, "Bob")).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: All Round bleeds Bob", "Bob: Guard Dogs \"draft\"", "Bob: Plain One blocks");
        assertTrue(log(s).contains("is blocked by"), log(s));
        assertTrue(s.c(only(s, "Bob")).locked, "awake, not unlocked");
    }

    /** What is burned: a location, an equipment or a location, a vampire in torpor. */
    @Test
    void burned() {
        for (String card : List.of("New Management", "Conceal [chi]")) {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            int ground = s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
            int sword = s.on("Bob", "Bastard Sword", only(s, "Bob"));
            s.turn("Anna", Phase.MINION).run("Anna: " + card + " \"draft\"", "Anna: Academic Hunting Ground");
            assertEquals(Zone.ASH_HEAP, s.c(ground).zone, log(s));
            boolean both = s.asked.stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains("Bastard Sword"));
            assertEquals(card.startsWith("Conceal"), both, log(s));
            assertEquals(Zone.ON_CARD, s.c(sword).zone);
        }
        Scenario s = against("Poison the Well of Life");
        int v = vampire(s, "Bob", "Old One", Zone.TORPOR, 2);
        s.turn("Anna", Phase.MINION).run("Anna: Poison the Well of Life [qui] \"draft\"", "Anna: Old One");
        assertEquals(Zone.ASH_HEAP, s.c(v).zone, log(s));
    }

    /** Community Justice: only on a vampire that bled you since your last turn; its damage is not prevented. */
    @Test
    void communityJustice() {
        Scenario s = table(true);
        int bleeder = vampire(s, "Cid", "Plain One", Zone.READY, 3);
        int other = vampire(s, "Cid", "Old One", Zone.READY, 3);
        vampire(s, "Anna", "All Round", Zone.READY, 6);
        s.hand("Anna", "Community Justice");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Community Justice")), s.labels().toString());
        s.c(bleeder).bledTurns = new java.util.HashMap<>(Map.of(0, 3));
        s.turn("Anna", Phase.MINION, 6).run("Anna: Community Justice \"draft\"", "Anna: Plain One");
        assertEquals(2, s.c(bleeder).counters, log(s));
        assertEquals(3, s.c(other).counters, log(s));
    }

    /** Uncontrollable Rage: hand strikes at +1 until the end of the action, not a weapon's. */
    @Test
    void uncontrollableRage() {
        for (boolean sword : List.of(false, true)) {
            Scenario s = against("Uncontrollable Rage");
            if (sword) {
                s.on("Anna", "Bastard Sword", only(s, "Anna"));
            }
            List<String> steps = new java.util.ArrayList<>(List.of("Anna: All Round bleeds Bob", "Anna: Uncontrollable Rage [ani] \"draft\"", "Bob: Plain One blocks"));
            if (sword) {
                steps.add("Anna: Bastard Sword");
            }
            s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
            assertTrue(log(s).contains(sword ? "Bastard Sword" : "hand strike"), log(s));
            assertEquals(3, s.c(only(s, "Bob")).counters, sword + "\n" + log(s));
        }
    }

    /** Hunts: Khazar's Diary for +2 blood; Visionquest, after which the vampire is unlocked; blocked, it is not. */
    @Test
    void hunts() {
        Scenario s = against("Khazar's Diary (Endless Night)");
        s.c(only(s, "Anna")).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Khazar's Diary (Endless Night) [nec] \"draft\"");
        assertEquals(5, s.c(only(s, "Anna")).counters, log(s));
        assertTrue(s.g.player(0).zone(Zone.IN_PLAY).isEmpty(), log(s));
        for (boolean blocked : List.of(false, true)) {
            s = against("Visionquest");
            s.c(only(s, "Anna")).counters = 2;
            s.turn("Anna", Phase.MINION).run("Anna: Visionquest \"draft\"", blocked ? "Bob: Plain One blocks" : "Bob: no block");
            assertEquals(blocked, s.c(only(s, "Anna")).locked, log(s));
            assertEquals(blocked ? 1 : 3, s.c(only(s, "Anna")).counters, log(s));
        }
        s = against("Visionquest");
        s.c(only(s, "Anna")).counters = 8;
        s.turn("Anna", Phase.MINION).run("Anna: Visionquest \"draft\"", "Bob: no block");
        assertTrue(s.c(only(s, "Anna")).locked, "full, it gained none: no successful hunt\n" + log(s));
    }

    /** Combat by an action: Haven Hunting, Oppugnant Night, and Warrant, a political action card played as an action and taken back to the hand. */
    @Test
    void combatByAnAction() {
        for (String card : List.of("Haven Hunting", "Oppugnant Night [for]")) {
            Scenario s = against(card.replaceFirst(" \\[.*", ""));
            s.turn("Anna", Phase.MINION).run("Anna: " + card + " \"draft\"", "Anna: Bob", "Anna: Plain One");
            assertTrue(log(s).contains("combat: All Round and Plain One"), log(s));
        }
        Scenario s = table(true);
        int v = vampire(s, "Anna", "A Haqim", Zone.READY, 5);
        vampire(s, "Bob", "Plain One", Zone.READY, 5);
        vampire(s, "Bob", "Old One", Zone.READY, 5);
        int warrant = s.card("Anna", "Warrant", Zone.HAND);
        s.library("Anna", "Blur", "Blur");
        s.turn("Anna", Phase.MINION);
        assertEquals(2, s.labels().stream().filter(l -> l.contains("Warrant")).count(), s.labels().toString());
        s.run("Anna: Warrant \"draft\"", "Anna: Bob", "Anna: Plain One");
        assertTrue(s.asked.stream().flatMap(q -> q.options().stream()).noneMatch(o -> o.label().equals("Old One")), "only a younger one");
        assertTrue(log(s).contains("combat: A Haqim and Plain One"), log(s));
        assertFalse(log(s).contains("referendum"), log(s));
        assertEquals(Zone.HAND, s.c(warrant).zone, log(s));
        assertTrue(s.c(v).locked);
    }

    /** Masters that give blood: a Black Hand vampire in play, an uncontrolled vampire, a younger one than a ready vampire of yours, one out of torpor. */
    @Test
    void bloodFromMasters() {
        Scenario s = table(true);
        vampire(s, "Anna", "Plain One", Zone.READY, 1);
        int hand = vampire(s, "Anna", "A Hand", Zone.READY, 1);
        s.hand("Anna", "Trophy: Chosen");
        s.turn("Anna", Phase.MASTER).run("Anna: Trophy: Chosen \"draft\"", "Anna: A Hand");
        assertEquals(3, s.c(hand).counters, log(s));

        s = table(true);
        vampire(s, "Anna", "Plain One", Zone.READY, 1);
        int young = vampire(s, "Anna", "Young One", Zone.UNCONTROLLED, 0);
        int old = vampire(s, "Anna", "Old One", Zone.UNCONTROLLED, 0);
        s.hand("Anna", "Tend the Flock");
        s.turn("Anna", Phase.MASTER).run("Anna: Tend the Flock \"draft\"", "Anna: Plain One", "Anna: Young One");
        assertEquals(2, s.c(young).counters, log(s));
        assertEquals(0, s.c(old).counters, log(s));

        s = table(true);
        old = vampire(s, "Anna", "Old One", Zone.UNCONTROLLED, 0);
        s.hand("Anna", "Eternals of Sirius, The");
        s.turn("Anna", Phase.MASTER).run("Anna: Eternals of Sirius, The \"draft\"", "Anna: Old One");
        assertEquals(5, s.c(old).counters, log(s));
        assertEquals(26, s.pool("Anna"), "the printed cost\n" + log(s));

        s = table(true);
        old = vampire(s, "Anna", "Old One", Zone.TORPOR, 0);
        s.hand("Anna", "Blessed Resilience");
        s.turn("Anna", Phase.MASTER).run("Anna: Blessed Resilience \"draft\"", "Anna: Old One");
        assertEquals(Zone.READY, s.c(old).zone, log(s));
        assertEquals(1, s.c(old).counters, log(s));
    }

    /** Your prey burns 3 pool: Harmony for a Daughter of Cacophony, Patsy's referendum by any vampire while you have the Edge; Promise of 1528 for +1 bleed. */
    @Test
    void pool() {
        Scenario s = table(true);
        vampire(s, "Anna", "A Daughter", Zone.READY, 3);
        s.hand("Anna", "Harmony");
        s.turn("Anna", Phase.MINION).run("Anna: Harmony \"draft\"", "Anna: Bob");
        assertEquals(27, s.pool("Bob"), log(s));
        for (boolean edge : List.of(true, false)) {
            s = table(true);
            s.ready("Anna", "Antoinette, She Who Watches", 5);
            s.hand("Anna", "Patsy");
            if (edge) {
                s.edge("Anna");
            }
            s.turn("Anna", Phase.MINION);
            assertEquals(edge, s.labels().stream().anyMatch(l -> l.contains("Patsy")), s.labels().toString());
            if (edge) {
                s.run("Anna: Patsy \"draft\"", "Anna: Antoinette, She Who Watches: 1 vote for");
                assertEquals(27, s.pool("Bob"), log(s));
                assertEquals("Anna", s.edge(), "required, not burned\n" + log(s));
            }
        }
        s = table(true);
        vampire(s, "Anna", "A Giovanni", Zone.READY, 3);
        s.hand("Anna", "Promise of 1528", "Promise of 1528");
        s.turn("Anna", Phase.MINION).run("Anna: A Giovanni bleeds Bob", "Anna: Promise of 1528 \"draft\"");
        assertEquals(28, s.pool("Bob"), log(s));
    }

    /** 419 Operation and Despiral count as Aye and Orun: on the Laibon, and in the library where Nkishi looks; only with draft effects. */
    @Test
    void countsAsAyeOrOrun() {
        for (String card : List.of("419 Operation", "Despiral")) {
            Scenario s = table(true);
            int v = vampire(s, "Anna", "A Laibon", Zone.READY, 3);
            int c = s.card("Anna", card, Zone.HAND);
            int aye = s.on("Anna", "Aye", v);
            s.turn("Anna", Phase.MINION).run("Anna: " + card + " \"draft\"");
            assertEquals(Zone.ON_CARD, s.c(c).zone, log(s));
            assertFalse(s.c(v).locked, log(s));
            assertTrue(s.g.goesBy(c, "Aye") && s.g.goesBy(c, "Orun") && !s.g.goesBy(c, "Blur"));
            assertTrue(s.labels().stream().noneMatch(l -> l.contains("use " + card)), "nothing of the printed text: " + s.labels());
            // Dusk Work's draft effect locks two Aye: this card is one
            s.hand("Anna", "Dusk Work");
            s.run("Anna: A Laibon hunts", "Anna: Dusk Work");
            assertTrue(s.c(c).locked && s.c(aye).locked, log(s));
        }
        for (boolean draft : List.of(true, false)) {
            Scenario s = table(draft);
            int v = vampire(s, "Anna", "A Laibon", Zone.READY, 3);
            s.on("Anna", "Nkishi", v);
            int c = s.card("Anna", "419 Operation", Zone.LIBRARY);
            s.library("Anna", "Blur");
            s.turn("Anna", Phase.MASTER).run(draft ? new String[]{"Anna: use Nkishi \"search\"", "Anna: 419 Operation"} : new String[]{"Anna: use Nkishi \"search\""});
            assertEquals(draft ? Zone.ON_CARD : Zone.LIBRARY, s.c(c).zone, log(s));
            assertEquals(draft, s.g.goesBy(c, "Orun"));
        }
    }

    /** The Aye and Orun on a Laibon are burned above its capacity: a card that counts as either is one card. */
    @Test
    void oneCardNotTwo() {
        for (int more : List.of(0, 1)) {
            Scenario s = table(true);
            int v = vampire(s, "Anna", "A Laibon", Zone.READY, 3);
            for (int i = 0; i < 4 + more; i++) {
                s.on("Anna", "Orun", v);
            }
            s.hand("Anna", "419 Operation");
            s.turn("Anna", Phase.MINION).run("Anna: 419 Operation \"draft\"");
            assertEquals(5, s.c(v).attached.size(), "five of them on capacity 5; the sixth burns one\n" + log(s));
        }
    }

    /** Amulet of Temporal Perception: a level of Temporis, basic for one without it. */
    @Test
    void amulet() {
        Scenario s = against("Amulet of Temporal Perception");
        s.turn("Anna", Phase.MINION).run("Anna: Amulet of Temporal Perception \"draft\"");
        com.github.enerccio.vtes.cards.DisciplineLevel tem = com.github.enerccio.vtes.cards.DisciplineLevel.parse("tem").orElseThrow();
        assertTrue(s.g.has(only(s, "Anna"), tem), log(s));
        assertFalse(s.g.has(only(s, "Anna"), com.github.enerccio.vtes.cards.DisciplineLevel.parse("TEM").orElseThrow()), log(s));
    }

    /** Thicker than Blood: a Blood Brother like one you control, of its circle, that can play its cards. */
    @Test
    void thickerThanBlood() {
        Scenario s = table(true);
        int v = vampire(s, "Anna", "A Brother", Zone.READY, 3);
        int card = s.card("Anna", "Thicker than Blood", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: Thicker than Blood \"draft\"", "Anna: A Brother");
        assertEquals(Zone.READY, s.c(card).zone, log(s));
        assertEquals(4, s.g.capacity(card));
        assertEquals("Chicago", Statics.circle(s.g, card));
        assertEquals(s.g.clans(v), s.g.clans(card));
        assertTrue(s.g.has(card, com.github.enerccio.vtes.cards.DisciplineLevel.parse("san").orElseThrow()));
        assertEquals(28, s.pool("Anna"), log(s));
    }
}
