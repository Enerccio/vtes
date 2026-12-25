package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.CardScripts;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a card asks for before it is played ("Requires an Anarch", "Only usable at long range"), and the time at which its effect holds. */
class CardConditionsTest {

    private static final String MANY = "[ABO] [ANI] [CEL] [DEM] [DOM] [FOR] [MEL] [OBF] [OBT] [POT] [PRE] [PRO] [QUI] [SER] [SPI] [TEM] [THA] [THN] [VAL] [VIC] [VIS]";
    private static final List<List<String>> VAMPIRES = List.of(
            List.of("Many Gifts", "8", "Camarilla", "Caitiff", MANY),
            List.of("Anarch Gifts", "8", "Anarch", "Caitiff", MANY),
            List.of("Ravnos Gifts", "8", "Independent", "Ravnos", MANY),
            List.of("Assamite Gifts", "8", "Independent", "Assamite", MANY),
            List.of("Primogen Gifts", "8", "Camarilla primogen", "Caitiff", MANY),
            List.of("Winged Gifts", "8", "Camarilla", "Caitiff", MANY + " [fli]"),
            List.of("Middle One", "5", "Camarilla", "Caitiff", "none"),
            List.of("Elder One", "10", "Camarilla", "Caitiff", "none"),
            List.of("Elder Toreador", "10", "Camarilla", "Toreador", "none"),
            List.of("Swift One", "5", "Camarilla", "Caitiff", "[cel]"));
    private static final Map<String, Integer> IDS = new LinkedHashMap<>();
    private static final CardRegistry REGISTRY = registry();

    private static CardRegistry registry() {
        Map<String, String> files = new LinkedHashMap<>();
        for (List<String> v : VAMPIRES) {
            int id = 999300 + IDS.size();
            IDS.put(v.getFirst(), id);
            files.put("crypt/" + id + "-" + v.getFirst().toLowerCase().replace(' ', '-') + ".vtes", "card " + id + " \"" + v.getFirst() + "\" { traits { type: [VAMPIRE] clan: " + v.get(3)
                    + " capacity: " + v.get(1) + " disciplines: " + v.get(4) + " sect: " + v.get(2).replace(" primogen", " title: primogen") + " group: 4 text: \"\"\"" + v.get(2) + ".\"\"\" } }");
        }
        CardScripts.Result r = CardScripts.compileCardFiles(files, null);
        assertTrue(r.ok(), r.errors().toString());
        return Scenario.REGISTRY.with(r.scripts().cards());
    }

    private static Scenario table() {
        return Scenario.table(REGISTRY, "Anna", "Bob");
    }

    private static int vampire(Scenario s, String player, String name, int blood) {
        return new TableSetup(s.g).minion(IDS.get(name), s.seat(player), Zone.READY, blood);
    }

    private static boolean offered(Scenario s, String label) {
        return s.asked.stream().filter(q -> q.kind().startsWith("combat")).flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains(label));
    }

    /**
     * Anna's vampire with nearly every Discipline bleeds and is blocked, with the strike card in hand: is its strike offered?
     *
     * @param with its equipment or null
     * @param at   "long": it maneuvers to long range first; "2": the question of the second round, after a press
     */
    private static boolean strikes(String card, String vampire, String opponent, String with, String at) {
        Scenario s = table();
        int v = vampire(s, "Anna", vampire, 6);
        if (with != null) {
            s.on("Anna", with, v);
        }
        if (IDS.containsKey(opponent)) {
            vampire(s, "Bob", opponent, 5);
        } else {
            s.ready("Bob", opponent, 3);
        }
        List<String> steps = new ArrayList<>(List.of("Anna: " + vampire + " bleeds Bob", "Bob: blocks"));
        List<String> hand = new ArrayList<>(List.of(card.replaceFirst(" \\[.*", "")));
        if (at.contains("long")) {
            hand.add("Pursuit");
            steps.add("Anna: Pursuit [cel]");
        }
        if (at.contains("2")) {
            hand.add("Relentless Pursuit");
            steps.add("Anna: Relentless Pursuit [pot]");
        }
        s.hand("Anna", hand.toArray(String[]::new));
        s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
        assertTrue(!asked(s).isEmpty(), log(s));
        return offered(s, "strike with " + card);
    }

    /** "Requires an Anarch." */
    @Test
    void strikesOfAnAnarch() {
        for (String card : List.of("Bollix [tha]", "Diversion [tha]", "Donnybrook [pro]", "Donnybrook [ser]", "Dust Up [ani]", "Dust Up [cel]", "Dust Up [pot]",
                "Hell-for-Leather [ani]", "Lam Into [for]", "Lam Into [pot]", "Lam Into [vic]", "Steely Tenacity [ani]")) {
            assertTrue(strikes(card, "Anarch Gifts", "Middle One", null, ""), card);
            assertFalse(strikes(card, "Many Gifts", "Middle One", null, ""), card);
        }
    }

    /** The maneuver of a strike card asks for the same as the strike (Diversion, Lam Into). */
    @Test
    void maneuversOfAnAnarchsStrikes() {
        for (String card : List.of("Diversion", "Lam Into")) {
            for (String vampire : List.of("Anarch Gifts", "Many Gifts")) {
                Scenario s = table();
                vampire(s, "Anna", vampire, 6);
                vampire(s, "Bob", "Middle One", 5);
                s.hand("Anna", card);
                s.turn("Anna", Phase.MINION).run("Anna: " + vampire + " bleeds Bob", "Bob: blocks");
                assertEquals(vampire.startsWith("Anarch"), s.asked("Anna", "combat.maneuver").stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains(card)), card + "\n" + asked(s));
            }
        }
    }

    /** "with an optional maneuver": used before range is determined, it chooses the strike. */
    @Test
    void theManeuverOfAStrikeCard() {
        for (String card : List.of("Lam Into [for]", "Stone Quills [vis]", "Stone Quills [VIS]", "Dust to Dust [THN]")) {
            Scenario s = table();
            vampire(s, "Anna", "Anarch Gifts", 6);
            int bob = vampire(s, "Bob", "Swift One", 5);
            s.hand("Anna", card.replaceFirst(" \\[.*", ""), "Haymaker");
            s.hand("Bob", "Pursuit");
            s.turn("Anna", Phase.MINION).run("Anna: Anarch Gifts bleeds Bob", "Bob: blocks", "Bob: Pursuit [cel]", "Anna: " + card, "Anna: strike with " + card);
            if (card.startsWith("Lam")) {
                s.run("Anna: hand_strike");
            }
            assertTrue(log(s).contains("for its maneuver") && log(s).contains("range: close"), card + "\n" + log(s) + asked(s));
            assertFalse(offered(s, "strike with Haymaker"), card + "\n" + asked(s));
            assertEquals(card.contains("[VIS]") ? 2 : card.startsWith("Dust") ? 5 : 3, s.c(bob).counters, card + "\n" + log(s));
        }
    }

    /** "Only usable at long range.", some also not in the first round or only against an action that was blocked. */
    @Test
    void strikesAtLongRange() {
        for (String card : List.of("Stunt Cycle [pot]", "Stunt Cycle [POT]", "No Trace [obf]", "Chameleon's Colors [SPI]")) {
            assertTrue(strikes(card, "Many Gifts", "Middle One", null, "long"), card);
            assertFalse(strikes(card, "Many Gifts", "Middle One", null, ""), card);
        }
        assertTrue(strikes("No Trace [OBF]", "Many Gifts", "Middle One", null, ""));
        // not in the first round; and for the blocker alone
        for (String card : List.of("Ahriman's Demesne [obt]", "Ahriman's Demesne [OBT]", "Collapse the Arches [tha]", "Collapse the Arches [vis]", "Collapse the Arches [VIS]")) {
            assertFalse(strikes(card, "Many Gifts", "Middle One", null, "long"), card);
            assertFalse(strikes(card, "Many Gifts", "Middle One", null, ""), card);
        }
    }

    /** Collapse the Arches is for a vampire who blocked a directed action. */
    @Test
    void collapseTheArchesOfABlocker() {
        Scenario s = table();
        vampire(s, "Anna", "Middle One", 5);
        vampire(s, "Bob", "Many Gifts", 6);
        s.hand("Bob", "Collapse the Arches", "Pursuit");
        s.turn("Anna", Phase.MINION).run("Anna: Middle One bleeds Bob", "Bob: blocks", "Bob: Pursuit [cel]", "Bob: strike with Collapse the Arches [tha]");
        assertTrue(log(s).contains("strikes: strike with Collapse the Arches"), log(s));
    }

    /** "Not usable during the first round of combat" and "Only usable on the first round of combat". */
    @Test
    void strikesOfARound() {
        assertFalse(strikes("Eldritch Glimmer [tha]", "Many Gifts", "Middle One", null, ""));
        assertFalse(strikes("Eldritch Glimmer [THA]", "Many Gifts", "Middle One", null, ""));
        for (String[] c : new String[][]{{"Eldritch Glimmer [tha]", "2"}, {"Eldritch Glimmer [THA]", "2"}, {"Behind You! [OBF]", "1"}}) {
            Scenario s = table();
            vampire(s, "Anna", "Many Gifts", 6);
            vampire(s, "Bob", "Middle One", 5);
            String name = c[0].replaceFirst(" \\[.*", "");
            s.hand("Anna", name, "Relentless Pursuit");
            s.turn("Anna", Phase.MINION).until("Anna: Many Gifts bleeds Bob").until("Bob: blocks").until("Anna: Relentless Pursuit [pot]");
            int from = s.asked.size();
            s.run();
            List<Question> second = s.asked.subList(from, s.asked.size());
            assertTrue(log(s).contains("round 2"), log(s));
            assertEquals(c[1].equals("2"), second.stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains("strike with " + c[0])), c[0] + "\n" + asked(s));
        }
        assertTrue(strikes("Behind You! [OBF]", "Many Gifts", "Middle One", null, ""));
    }

    /** Against an ally, a vampire, a younger or not older vampire, a Toreador, a minion without flight. */
    @Test
    void strikesAgainstAnOpponent() {
        String ally = "War Ghoul";
        String mortal = "Muddled Vampire Hunter";
        String young = "Middle One";
        String old = "Elder One";
        Map<String, List<List<String>>> all = new LinkedHashMap<>(); // against these, not against these
        all.put("Alpha Glint [ani][for]", List.of(List.of(young), List.of(old, ally)));
        all.put("Autonomic Mastery [DOM]", List.of(List.of(young, ally), List.of(old)));
        all.put("Call the Lamprey [obt]", List.of(List.of(ally), List.of(young)));
        all.put("Call the Lamprey [OBT]", List.of(List.of(ally, young), List.of()));
        all.put("Coma [dem]", List.of(List.of(young, old), List.of(ally)));
        all.put("Coma [DEM]", List.of(List.of(young, old), List.of(ally)));
        all.put("Entombment [obt]", List.of(List.of(ally), List.of(young)));
        all.put("Entombment [OBT]", List.of(List.of(young, old), List.of(ally)));
        all.put("The Jones [ser]", List.of(List.of(young, ally), List.of(old)));
        all.put("Scourge of Alecto [cel][pre]", List.of(List.of(young, old), List.of(mortal)));
        all.put("Scourge of Alecto [CEL][PRE]", List.of(List.of(young, old), List.of(mortal)));
        all.put("Still the Mortal Flesh [DOM]", List.of(List.of(young, mortal), List.of(old)));
        for (String t : List.of("[pre]", "[mel]", "[MEL]")) {
            all.put("Toreador's Bane " + t, List.of(List.of(young, ally, "Elder Toreador"), List.of(old)));
        }
        all.put("Devil-Channel: Feet [abo]", List.of(List.of(young, old, ally), List.of("Winged Gifts")));
        all.put("Devil-Channel: Feet [ABO]", List.of(List.of(young, old, ally), List.of("Winged Gifts")));
        all.forEach((card, against) -> {
            String c = card.replace("The Jones", "Jones, The");
            against.get(0).forEach(o -> assertTrue(strikes(c, "Many Gifts", o, null, ""), c + " against " + o));
            against.get(1).forEach(o -> assertFalse(strikes(c, "Many Gifts", o, null, ""), c + " against " + o));
        });
    }

    /** Requirements of the vampire itself: a melee weapon, flight, blood to burn, a strike to play with Blood of the Cobra; Fractura's X of 0. */
    @Test
    void strikesOfItsOwn() {
        for (String card : List.of("Blessed Blade [val]", "Blessed Blade [VAL]")) {
            assertTrue(strikes(card, "Many Gifts", "Middle One", "Bastard Sword", ""), card);
            assertFalse(strikes(card, "Many Gifts", "Middle One", null, ""), card);
            assertFalse(strikes(card, "Many Gifts", "Middle One", "Deer Rifle", ""), card);
        }
        assertTrue(strikes("Pounce", "Winged Gifts", "Middle One", null, ""));
        assertFalse(strikes("Pounce", "Many Gifts", "Middle One", null, ""));
        assertFalse(strikes("Blood of the Cobra [QUI]", "Many Gifts", "Middle One", null, ""));
        assertTrue(strikes("Fractura [cel]", "Many Gifts", "Middle One", null, ""));
        for (int blood : new int[]{0, 1}) {
            Scenario s = table();
            vampire(s, "Anna", "Many Gifts", blood);
            vampire(s, "Bob", "Middle One", 5);
            s.hand("Anna", "Preternatural Evasion");
            s.turn("Bob", Phase.MINION).run("Bob: Middle One bleeds Anna", "Anna: blocks");
            assertTrue(offered(s, "Preternatural Evasion [cel]"), log(s));
            assertEquals(blood == 1, offered(s, "Preternatural Evasion [CEL]"), log(s));
        }
    }

    /** The limits of strike cards: one Dagon's Call in a combat, one Form of Mist at superior in an action, one Hell-for-Leather at each Discipline in a combat. */
    @Test
    void limitsOfStrikeCards() {
        Scenario s = table();
        vampire(s, "Anna", "Many Gifts", 6);
        vampire(s, "Bob", "Elder One", 8);
        s.hand("Anna", "Dagon's Call", "Dagon's Call", "Relentless Pursuit");
        s.turn("Anna", Phase.MINION).until("Anna: Many Gifts bleeds Bob").until("Bob: blocks").until("Anna: strike with Dagon's Call [qui]");
        int from = s.asked.size();
        s.until("Anna: Relentless Pursuit [pot]").run();
        assertTrue(log(s).contains("round 2"), log(s));
        assertTrue(s.asked.subList(from, s.asked.size()).stream().flatMap(q -> q.options().stream()).noneMatch(o -> o.label().contains("strike with Dagon's Call")), asked(s));

        s = table();
        vampire(s, "Anna", "Many Gifts", 6);
        vampire(s, "Bob", "Middle One", 5);
        s.on("Bob", "Raven Spy", vampire(s, "Bob", "Elder One", 5));
        s.hand("Anna", "Form of Mist", "Form of Mist");
        s.turn("Anna", Phase.MINION).until("Anna: Many Gifts bleeds Bob").until("Bob: Middle One blocks").until("Anna: strike with Form of Mist [PRO]")
                .until("Anna: yes");
        from = s.asked.size();
        s.run("Bob: Elder One blocks");
        List<Question.Option> later = s.asked.subList(from, s.asked.size()).stream().flatMap(q -> q.options().stream()).toList();
        assertTrue(later.stream().anyMatch(o -> o.label().contains("strike with Form of Mist [pro]")), log(s) + asked(s));
        assertTrue(later.stream().noneMatch(o -> o.label().contains("strike with Form of Mist [PRO]")), log(s) + asked(s));

        s = table();
        vampire(s, "Anna", "Anarch Gifts", 6);
        int bob = vampire(s, "Bob", "Elder One", 8);
        s.hand("Anna", "Hell-for-Leather", "Hell-for-Leather", "Hell-for-Leather");
        s.turn("Anna", Phase.MINION).until("Anna: Anarch Gifts bleeds Bob").until("Bob: blocks").until("Anna: strike with Hell-for-Leather [ani]");
        from = s.asked.size();
        s.run("Anna: play Hell-for-Leather [cel]");
        assertTrue(s.asked.subList(from, s.asked.size()).stream().flatMap(q -> q.options().stream()).noneMatch(o -> o.label().contains("strike with Hell-for-Leather")), asked(s));
        assertEquals(1, s.asked("Anna", "combat.additional").stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Hell-for-Leather [cel]"))).count(), asked(s));
        assertEquals(6, s.c(bob).counters, "two hand strikes after the dodge: " + log(s));
    }

    /** Haymaker is the initial strike of the round, for either minion, and not in the round after one that it played. */
    @Test
    void haymakerIsTheInitialStrike() {
        Scenario s = table();
        vampire(s, "Anna", "Many Gifts", 6);
        vampire(s, "Bob", "Elder One", 8);
        s.hand("Anna", "Haymaker", "Haymaker", "Lightning Reflexes", "Relentless Pursuit");
        s.hand("Bob", "Haymaker");
        s.turn("Anna", Phase.MINION).run("Anna: Many Gifts bleeds Bob", "Bob: blocks", "Anna: strike with Haymaker", "Bob: strike with Haymaker",
                "Anna: play Lightning Reflexes [cel]", "Anna: Relentless Pursuit [pot]");
        assertTrue(log(s).contains("round 2"), log(s));
        assertEquals(1, s.asked("Anna", null).stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("strike with Haymaker"))).count(), asked(s));
    }

    /** Cards played before range that give a strike are not strike cards themselves (Hunger of Marduk, Mythic Form, Improvised Tactics). */
    @Test
    void theStrikeOfACardPlayedBeforeRange() {
        for (String card : List.of("Mythic Form [PRO]", "Improvised Tactics [pot]", "Hunger of Marduk [tha]")) {
            String clan = card.startsWith("Hunger") ? "Assamite Gifts" : "Anarch Gifts";
            Scenario s = table();
            vampire(s, "Anna", clan, 6);
            vampire(s, "Bob", "Middle One", 5);
            s.hand("Anna", card.replaceFirst(" \\[.*", ""), "Pursuit");
            s.turn("Anna", Phase.MINION).run("Anna: " + clan + " bleeds Bob", "Bob: blocks", "Anna: Pursuit [cel]");
            assertTrue(offered(s, "play " + card), card + "\n" + asked(s));
            assertFalse(offered(s, "strike with " + card.replaceFirst(" \\[.*", "")), card + "\n" + asked(s));
        }
    }

    // ---- the time at which an effect holds --------------------------------------------------------------------------

    /** Vulture's Buffet: a hunt that gave blood unlocks the vampire; one of a full vampire is not successful. */
    @Test
    void vulturesBuffetUnlocks() {
        for (String mode : List.of("[obf]", "[spi]", "[SPI]")) {
            for (int blood : new int[]{3, 8}) {
                Scenario s = table();
                int v = vampire(s, "Anna", "Many Gifts", blood);
                vampire(s, "Bob", "Middle One", 5);
                int dead = s.card("Bob", "Kamaria", Zone.ASH_HEAP);
                s.hand("Anna", "Vulture's Buffet");
                s.turn("Anna", Phase.MINION).run("Anna: Many Gifts plays Vulture's Buffet " + mode, "Anna: Kamaria");
                assertEquals(blood == 8, s.c(v).locked, mode + "\n" + log(s));
                assertEquals(blood == 8 ? 8 : mode.equals("[obf]") ? 4 : 5, s.c(v).counters, mode + "\n" + log(s));
                assertEquals(Zone.REMOVED, s.c(dead).zone, log(s));
                assertEquals(mode.equals("[SPI]") ? 31 : 30, s.pool("Anna"), log(s));
            }
        }
    }

    private static boolean mayBlock(Scenario s, String action, String blocker) {
        s.turn("Anna", Phase.MINION).run(action);
        return s.asked("Bob", null).stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains(blocker + " blocks"));
    }

    /** "Allies cannot block this action" (Slaughtering the Herd), "Minions without Celerity cannot block this action" (Speed of Thought). */
    @Test
    void whoCannotBlockTheAction() {
        for (String[] c : new String[][]{{"Slaughtering the Herd [dom]", "War Ghoul", "Middle One"}, {"Speed of Thought [cel]", "Middle One", "Swift One"},
                {"Speed of Thought [CEL]", "Swift One", "Many Gifts"}}) {
            for (int i = 1; i <= 2; i++) {
                Scenario s = table();
                int v = vampire(s, "Anna", "Many Gifts", 5);
                if (IDS.containsKey(c[i])) {
                    vampire(s, "Bob", c[i], 4);
                } else {
                    s.ready("Bob", c[i], 3);
                }
                s.hand("Anna", c[0].replaceFirst(" \\[.*", ""));
                assertEquals(i == 2, mayBlock(s, "Anna: Many Gifts plays " + c[0], c[i]), c[0] + " and " + c[i] + "\n" + log(s) + asked(s));
                assertEquals(c[0].startsWith("Sl") ? 27 : 29, s.pool("Bob"), log(s));
                assertTrue(s.c(v).locked, log(s));
            }
        }
    }

    /** Visions of Gehenna, an action modifier, holds from when it is played: before a block. */
    @Test
    void visionsOfGehennaAgainstAllies() {
        for (String mode : List.of("[pre]", "[PRE]")) {
            Scenario s = table();
            vampire(s, "Anna", "Ravnos Gifts", 5);
            s.ready("Bob", "War Ghoul", 3);
            s.hand("Anna", "Visions of Gehenna");
            s.turn("Anna", Phase.MINION).run("Anna: Ravnos Gifts bleeds Bob", "Anna: Visions of Gehenna " + mode);
            assertEquals(mode.equals("[pre]") ? 29 : 27, s.pool("Bob"), log(s) + asked(s));
            assertFalse(log(s).contains("blocks"), log(s));
        }
    }

    /** Red List: the chosen minion may not attempt to block the action, another one may. */
    @Test
    void redListsChosenMinionCannotBlock() {
        Scenario s = table();
        vampire(s, "Anna", "Primogen Gifts", 5);
        vampire(s, "Bob", "Middle One", 4);
        vampire(s, "Bob", "Swift One", 4);
        s.hand("Anna", "Red List");
        s.turn("Anna", Phase.MINION).run("Anna: Primogen Gifts plays Red List", "Anna: Bob", "Anna: Middle One");
        List<String> blocks = s.asked("Bob", null).stream().flatMap(q -> q.options().stream()).map(Question.Option::label).filter(l -> l.contains(" blocks")).distinct().toList();
        assertEquals(1, blocks.size(), blocks + "\n" + log(s) + asked(s));
        assertTrue(blocks.getFirst().contains("Swift One"), blocks.toString());
    }

    /** Calebros can't block the action that steals his title; another vampire of his controller, who is no prey here, may. */
    @Test
    void calebrosCannotBlockTheTheft() {
        Scenario s = Scenario.table(REGISTRY, "Anna", "Cid", "Bob", "Dan");
        int thief = vampire(s, "Anna", "Elder One", 5);
        int calebros = s.ready("Bob", "Calebros, The Martyr", 4);
        vampire(s, "Bob", "Middle One", 4);
        vampire(s, "Cid", "Swift One", 4);
        s.turn("Anna", Phase.MINION).run("Anna: steal the title");
        List<String> blocks = s.asked.stream().flatMap(q -> q.options().stream()).map(Question.Option::label).filter(l -> l.contains(" blocks")).distinct().toList();
        assertEquals(List.of("Middle One blocks"), blocks, log(s) + asked(s));
        assertEquals("prince", String.valueOf(s.g.title(thief)).toLowerCase(), log(s));
        assertFalse("prince".equalsIgnoreCase(String.valueOf(s.g.title(calebros))), log(s));
    }

    /** Make the Misere [obf]: the action is at +1 stealth as it is announced, so a minion with no intercept can't block it. */
    @Test
    void makeTheMisereIsStealthy() {
        for (String mode : List.of("[obf]", "[pot]")) {
            Scenario s = table();
            vampire(s, "Anna", "Anarch Gifts", 5);
            int locked = vampire(s, "Bob", "Middle One", 4);
            s.c(locked).locked = true;
            vampire(s, "Bob", "Elder One", 4);
            s.hand("Anna", "Make the Misere");
            s.turn("Anna", Phase.MINION).run("Anna: Anarch Gifts plays Make the Misere " + mode, "Anna: Bob", "Anna: Middle One", "Bob: Elder One blocks");
            assertEquals(mode.equals("[obf]"), log(s).contains("combat: Anarch Gifts and Middle One"), log(s) + asked(s));
        }
    }

    /** Uncontrollable Rage: hand strikes at +1 or +2, not a weapon's. */
    @Test
    void uncontrollableRageIsForHandStrikes() {
        for (String mode : List.of("[pro]", "[PRO]")) {
            for (boolean sword : new boolean[]{false, true}) {
                Scenario s = table();
                int v = vampire(s, "Anna", "Many Gifts", 6);
                if (sword) {
                    s.on("Anna", "Bastard Sword", v);
                }
                int bob = vampire(s, "Bob", "Elder One", 8);
                s.hand("Anna", "Uncontrollable Rage");
                List<String> steps = new ArrayList<>(List.of("Anna: Many Gifts bleeds Bob", "Anna: Uncontrollable Rage " + mode, "Bob: blocks"));
                if (sword) {
                    steps.add("Anna: Bastard Sword");
                }
                s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
                // aggravated damage: wounded, and a blood for each point after the first
                assertEquals(sword ? 6 : mode.equals("[pro]") ? 7 : 6, s.c(bob).counters, mode + " " + sword + "\n" + log(s));
                assertEquals(sword ? Zone.READY : Zone.TORPOR, s.c(bob).zone, log(s));
            }
        }
    }

    /** Swoop: +1 strength on the initial strike of the round, not on an additional one, and nothing for a gun. */
    @Test
    void swoopIsForTheInitialStrike() {
        for (boolean gun : new boolean[]{false, true}) {
            Scenario s = table();
            int v = vampire(s, "Anna", "Winged Gifts", 6);
            if (gun) {
                s.on("Anna", "Deer Rifle", v);
            }
            int bob = vampire(s, "Bob", "Swift One", 5);
            s.hand("Anna", "Swoop", "Lightning Reflexes");
            s.hand("Bob", "Pursuit");
            List<String> steps = new ArrayList<>(List.of("Anna: Winged Gifts bleeds Bob", "Bob: blocks", "Bob: Pursuit [cel]", "Anna: Swoop"));
            if (gun) {
                steps.add("Anna: Deer Rifle");
            }
            steps.add("Anna: play Lightning Reflexes [cel]");
            s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
            assertEquals(5 - (gun ? 2 : 3), s.c(bob).counters, log(s) + asked(s));
        }
    }
}
