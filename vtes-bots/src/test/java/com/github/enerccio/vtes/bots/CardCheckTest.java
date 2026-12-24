package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The check of a card at the test table: what it says of cards that work and of cards that don't, and how many of the official ones it sees at work. */
class CardCheckTest {

    private static CardCheck.Report check(String name) {
        Ir.CardProgram p = BotGamesTest.REGISTRY.names().find(name, null, false).getFirst();
        return CardCheck.run(BotGamesTest.REGISTRY, p.id(), 60_000);
    }

    /** What a card does is told by how the table differs from the one where it was not used. */
    @Test
    void whatACardDoes() {
        CardCheck.Report r = check("Computer Hacking");
        assertTrue(r.passed(), r.toString());
        CardCheck.Use u = r.uses().getFirst();
        assertEquals("in your minion phase", u.when());
        assertTrue(u.changes().stream().anyMatch(c -> c.contains("Prey") && c.contains("pool")), u.toString());
        r = check("Enhanced Senses");
        assertEquals(List.of("[aus]", "[AUS]"), r.uses().stream().map(CardCheck.Use::what).toList());
        assertTrue(r.passed(), r.toString());
    }

    /** Why a card can't be played, in words. */
    @Test
    void whatIsMissing() {
        CardCheck.Report r = check("Abomination");
        assertFalse(r.offered());
        assertTrue(r.missing().getFirst().contains("nothing it could be aimed at"), r.toString());
        r = check("Drop Point Network");
        assertTrue(r.offered() || r.missing().getFirst().contains("needs"), r.toString());
        CardScripts.Result s = CardScripts.compileCustom(1_000_001, """
                card 1000001 "Nothing Yet" { traits { type: [MASTER] text: \"""Gain 1 pool.\""" } }
                """, null);
        r = CardCheck.run(BotGamesTest.REGISTRY.with(s.scripts().cards()), 1_000_001, 60_000);
        assertFalse(r.passed());
        assertEquals(1, r.missing().size(), r.toString());
    }

    private static CardCheck.Report custom(String body) {
        CardScripts.Result s = CardScripts.compileCustom(1_000_001, "card 1000001 \"Tried\" { " + body + " }", null);
        assertTrue(s.ok(), s.diagnostics().toString());
        return CardCheck.run(BotGamesTest.REGISTRY.with(s.scripts().cards()), 1_000_001, 60_000);
    }

    /** A condition reads as it is written, with the brackets that make a difference. */
    @Test
    void aConditionKeepsItsBrackets() {
        CardCheck.Report r = custom("""
                traits { type: [MASTER] text: \"""Burn a vampire.\""" }
                target v: vampire where v.capacity > 99 and not (v.locked or v.titled) and (v.blood + 1) * 2 == 4
                effect { burn(v) }""");
        assertTrue(r.missing().getFirst().contains("v.capacity > 99 and not (v.locked or v.titled) and (v.blood + 1) * 2 == 4"), r.toString());
    }

    /** A cost that is paid is no effect, also one of the card's text. */
    @Test
    void theCostIsNoEffect() {
        String action = "traits { type: [ACTION] text: \"\"\"Burn 1 blood to gain %d pool.\"\"\" } act other undirected cost { burn_blood(this, 1) } effect { gain_pool(you, %d) }";
        String location = "traits { type: [MASTER] text: \"\"\"Unique location. Lock to gain %d pool.\"\"\" } tags location, unique effect { put_in_play(self) } "
                + "ability { when minion_phase(you) cost { lock(self) } effect { gain_pool(you, %d) } }";
        String vampire = "traits { type: [VAMPIRE] clan: Caitiff capacity: 5 group: 2 sect: Camarilla text: \"\"\"Camarilla: As an action, burn 1 blood to gain %d pool.\"\"\" } "
                + "ability { act other undirected requires this == self cost { burn_blood(self, 1) } effect { gain_pool(you, %d) } }";
        for (String card : List.of(action, location, vampire)) {
            CardCheck.Report nothing = custom(card.formatted(0, 0));
            String key = card.equals(action) ? "Played" : "Its ability";
            assertEquals(List.of(false), nothing.uses().stream().filter(u -> u.what().equals(key)).map(CardCheck.Use::does).toList(), nothing.toString());
            assertFalse(nothing.passed(), nothing.toString());
            CardCheck.Report gain = custom(card.formatted(2, 2));
            assertTrue(gain.passed(), gain.toString());
        }
        String burned = "traits { type: [MASTER] text: \"\"\"Unique location. Burn this card.\"\"\" } tags location, unique effect { put_in_play(self) } ability { when minion_phase(you) %s }";
        assertTrue(custom(burned.formatted("effect { burn(self) }")).passed());
        assertFalse(custom(burned.formatted("cost { burn(self) } effect { gain_pool(you, 0) }")).passed());
    }

    /** What is done as a cost is paid, and what others do with the card: they need cards that cost something, and a table where it is another's. */
    @Test
    void costsArePaidAndLocationsStolen() {
        CardCheck.Report r = custom("""
                traits { type: [MASTER] text: \"""Unique location. During your master phase, lock this card to reduce the cost of a master card you play by 1 pool. Any vampire can steal this location as a (D) action.\""" }
                tags unique, location
                ability "discount" {
                  when paying_cost if played.controller == you and played.card_type == Master and played.pool_cost >= 1 and in_phase("master", you)
                  cost { lock(self) }
                  effect { reduce_cost(played, 1) }
                }
                ability "steal" { act other directed { cannot_be_blocked(this, by: allies) } requires this.is_vampire and self.controller != you effect { take_control(self, you) } }""");
        assertTrue(r.passed(), r.toString());
        CardCheck.Use discount = r.uses().stream().filter(u -> u.what().contains("discount")).findFirst().orElseThrow();
        assertEquals("while you pay for a card", discount.when());
        assertTrue(discount.changes().stream().anyMatch(c -> c.contains("pool")), discount.toString());
        assertEquals(List.of("the card is yours now"), r.uses().stream().filter(u -> u.what().contains("steal")).findFirst().orElseThrow().changes());
        for (String name : List.of("Powerbase: Tshwane", "Skaald")) {
            r = check(name);
            assertTrue(r.passed(), r.toString());
        }
        String blood = "traits { type: [VAMPIRE] clan: Caitiff capacity: 5 group: 2 sect: Camarilla text: \"\"\"Camarilla.\"\"\" } ability \"less\" { when paying_cost if played.played_by == self "
                + "and played.card_type == %s and played.blood_cost >= 1 effect { reduce_cost(played, 1) } }";
        for (String type : List.of("Combat", "Action", "Action_Modifier", "Equipment", "Retainer")) {
            r = custom(blood.formatted(type));
            assertTrue(r.passed(), type + r);
        }
    }

    /** The minion that took an action for its equipment or retainer is hurt with it, blocks and pays; an ally helps another minion. */
    @Test
    void aBearerFightsAndAnAllyHelps() {
        for (String name : List.of("Flak Jacket", "Resplendent Protector", "Shaman", "Szlachta Assistant", "Draeven Softfoot", "Survivalist", "City Star Taxi")) {
            CardCheck.Report r = check(name);
            assertTrue(r.passed(), name + r);
        }
        CardCheck.Report copy = custom("""
                traits { type: [EQUIPMENT] pool_cost: 1 text: \"""Equipment. The minion with this equipment may prevent 1 damage each combat.\""" }
                ability "prevent" { when damage_prevention if damage.target == bearer limit 1 per combat effect { prevent(damage, 1) } }""");
        assertTrue(copy.passed(), copy.toString());
        copy = custom("""
                traits { type: [EQUIPMENT] pool_cost: 1 text: \"""Equipment. The bearer gets 1 optional maneuver each combat.\""" }
                ability "maneuver" { when maneuver if combat.involves(bearer) limit 1 per combat effect { maneuver() } }""");
        assertTrue(copy.passed(), copy.toString());
    }

    /** A card that only shows other cards, or gives one for a turn, does something. */
    @Test
    void whatLeavesNoTraceCounts() {
        CardCheck.Report r = check("Celestial Harmony");
        assertTrue(r.passed(), r.toString());
        assertEquals(List.of("you look at cards"), r.uses().getFirst().changes());
        r = CardCheck.run(BotGamesTest.REGISTRY, 200390, 60_000); // Drusilla Euphemia
        assertEquals(List.of("you control something for a while"), r.uses().getFirst().changes());
    }

    /**
     * Every eighth official card, or all of them with {@code -Dcheck.all} (three minutes on ten cores). With {@code -Dcheck.out=<file>} each card's
     * result is written there. What the check doesn't see is what needs a
     * table of its own: a certain card in play, an event of the game that none of the situations has.
     */
    @Test
    void theOfficialCards() throws Exception {
        CardRegistry r = BotGamesTest.REGISTRY;
        List<String> out = Collections.synchronizedList(new ArrayList<>());
        Map<String, int[]> count = Collections.synchronizedMap(new TreeMap<>());
        long begun = System.nanoTime();
        List<Integer> only = Integer.getInteger("check.card") == null ? List.of() : List.of(Integer.getInteger("check.card"));
        int step = Boolean.getBoolean("check.all") || !only.isEmpty() ? 1 : 8;
        r.cards().parallelStream().filter(p -> step == 1 || p.id() % step == 0).filter(p -> only.isEmpty() || only.contains(p.id())).forEach(p -> {
            long t = System.nanoTime();
            CardCheck.Report c;
            try {
                c = CardCheck.run(r, p.id(), 60_000);
            } catch (RuntimeException e) {
                throw new AssertionError(p.name(), e);
            }
            String type = p.traits().types().stream().map(CardType::csvName).findFirst().orElse("");
            int[] n = count.computeIfAbsent(type, k -> new int[5]);
            synchronized (n) {
                n[0]++;
                n[1] += c.offered() ? 1 : 0;
                n[2] += c.works() || p.traits().crypt() && c.passed() ? 1 : 0;
                n[3] += c.passed() ? 1 : 0;
                n[4] += c.stopped() != null || c.cut() ? 1 : 0;
            }
            out.add(p.id() + "\t" + p.name() + "\t" + type + "\t" + (c.passed() ? "PASSED" : c.works() ? "WORKS" : c.offered() ? "OFFERED" : "NO") + "\t" + (System.nanoTime() - t) / 1_000_000 + "\t" + c.stopped()
                    + "\t" + c.missing() + (only.isEmpty() ? "" : "\n" + c));
        });
        StringBuilder b = new StringBuilder("seconds " + (System.nanoTime() - begun) / 1_000_000_000 + "\ntype\tcards\toffered\tworks\tpassed\tstopped\n");
        count.forEach((k, n) -> b.append(k).append('\t').append(n[0]).append('\t').append(n[1]).append('\t').append(n[2]).append('\t').append(n[3]).append('\t').append(n[4]).append('\n'));
        System.out.println(b);
        if (System.getProperty("check.out") != null) {
            Collections.sort(out);
            Files.writeString(Path.of(System.getProperty("check.out")), b + String.join("\n", out));
        }
        if (only.isEmpty()) {
            int[] library = new int[5];
            count.entrySet().stream().filter(e -> !e.getKey().equals("Vampire") && !e.getKey().equals("Imbued")).forEach(e -> java.util.Arrays.setAll(library, i -> library[i] + e.getValue()[i]));
            assertTrue(library[1] > 0.87 * library[0], "library cards that could be played: " + b);
            assertTrue(library[3] > 0.66 * library[0], "library cards seen at work in every part: " + b);
            assertTrue(count.get("Vampire")[3] > 0.76 * count.get("Vampire")[0], "vampires: " + b);
            assertEquals(0, count.values().stream().mapToInt(n -> n[4]).sum(), "games that stopped, or took too long: " + b);
        }
    }
}
