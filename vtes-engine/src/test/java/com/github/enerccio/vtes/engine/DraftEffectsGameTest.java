package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Draft effects in play (docs/draft.md): a scenario for each kind of text, and nothing of them in a game without them. */
class DraftEffectsGameTest {

    /** Vampires with no text, so that a draft mode is all they can use: name, clan, sect, capacity, Disciplines. */
    private static final List<List<String>> VAMPIRES = List.of(
            List.of("Dom Only", "Caitiff", "Camarilla", "5", "[dom]"),
            List.of("Dom Elder", "Caitiff", "Camarilla", "9", "[DOM]"),
            List.of("Cel Only", "Caitiff", "Camarilla", "5", "[cel]"),
            List.of("Plain One", "Caitiff", "Camarilla", "5", "none"),
            List.of("Tha Only", "Caitiff", "Camarilla", "5", "[tha]"),
            List.of("A Tzimisce", "Tzimisce", "Sabbat", "5", "none"),
            List.of("A Laibon", "Akunanse", "Laibon", "5", "none"),
            List.of("A Kiasyd", "Kiasyd", "Sabbat", "5", "none"),
            List.of("All Round", "Caitiff", "Camarilla", "8", "[ani] [aus] [cel] [chi] [dem] [dom] [for] [nec] [obf] [obt] [pot] [pre] [pro] [qui] [san]"),
            List.of("Young One", "Caitiff", "Camarilla", "3", "none"),
            List.of("Old One", "Caitiff", "Camarilla", "10", "none"),
            List.of("A Haqim", "Banu_Haqim", "Independent", "8", "none"),
            List.of("A Giovanni", "Giovanni", "Independent", "5", "none"),
            List.of("A Daughter", "Daughter_of_Cacophony", "Independent", "5", "none"),
            List.of("A Hand", "Caitiff", "Sabbat", "5", "none", "tags black_hand", " Black Hand."),
            List.of("A Brother", "Blood_Brother", "Sabbat", "4", "[pot] [san]", "static { circle(self, \"Chicago\") }", " Chicago Circle."));

    private static final Map<String, Integer> IDS = new LinkedHashMap<>();
    private static final CardRegistry PLAIN = registry();
    private static final CardRegistry DRAFT = PLAIN.withDraft();

    private static CardRegistry registry() {
        Map<String, String> files = new LinkedHashMap<>();
        for (List<String> v : VAMPIRES) {
            int id = 999100 + IDS.size();
            IDS.put(v.getFirst(), id);
            files.put("crypt/" + id + "-" + v.getFirst().toLowerCase().replace(' ', '-') + ".vtes", "card " + id + " \"" + v.getFirst() + "\" { traits { type: [VAMPIRE] clan: " + v.get(1)
                    + " capacity: " + v.get(3) + " disciplines: " + v.get(4) + " sect: " + v.get(2) + " group: 4 text: \"\"\"" + v.get(2) + (v.size() > 6 ? v.get(6) : ".") + "\"\"\" } "
                    + (v.size() > 5 ? v.get(5) : "") + " }");
        }
        CardScripts.Result r = CardScripts.compileCardFiles(files, null);
        assertTrue(r.ok(), r.errors().toString());
        return Scenario.REGISTRY.with(r.scripts().cards());
    }

    static Scenario table(boolean draft) {
        return Scenario.table(draft ? DRAFT : PLAIN, "Anna", "Bob", "Cid");
    }

    static int vampire(Scenario s, String player, String name, Zone zone, int blood) {
        return new TableSetup(s.g).minion(IDS.get(name), s.seat(player), zone, blood);
    }

    static boolean offered(Scenario s, String card) {
        return s.asked.stream().flatMap(q -> q.options().stream()).map(Question.Option::label).anyMatch(l -> l.contains(card) && !l.startsWith("discard") && !l.startsWith("burn"));
    }

    /** "[dom] As [obt] above.": the mode with its own conditions, for another Discipline; without draft effects it is not there. */
    @Test
    void aModeForAnotherDiscipline() {
        for (boolean draft : List.of(true, false)) {
            Scenario s = table(draft);
            vampire(s, "Anna", "Dom Only", Zone.READY, 3);
            s.ready("Bob", "Vagabond Mystic", 1);
            s.hand("Anna", "Shroud of Night");
            s.turn("Anna", Phase.MINION);
            if (draft) {
                s.run("Anna: Dom Only hunts", "Anna: Shroud of Night");
                assertTrue(log(s).contains("Shroud of Night"), log(s));
            } else {
                s.run("Anna: Dom Only hunts");
                assertFalse(offered(s, "Shroud of Night"), log(s));
            }
            assertEquals(draft, s.g.draftEffects());
        }
        Scenario s = table(true);
        vampire(s, "Anna", "Dom Only", Zone.READY, 3);
        s.hand("Anna", "Shroud of Night");
        s.turn("Anna", Phase.MINION).run("Anna: Dom Only bleeds Bob");
        assertFalse(offered(s, "Shroud of Night"), "[obt]: not during a bleed action\n" + log(s));
    }

    /** "[Tzimisce] As above.": the clan of the draft effect in the place of the printed one; the rest of the text stays. */
    @Test
    void anotherClan() {
        for (boolean draft : List.of(true, false)) {
            Scenario s = table(draft);
            int v = vampire(s, "Anna", "A Tzimisce", Zone.TORPOR, 1);
            vampire(s, "Anna", "A Tzimisce", Zone.READY, 1);
            s.hand("Anna", "Recure of the Homeland");
            s.turn("Anna", Phase.MINION);
            if (draft) {
                assertEquals(1, s.labels().stream().filter(l -> l.contains("Recure")).count(), "the one in torpor: " + s.labels());
                s.run("Anna: Recure of the Homeland");
                assertEquals(Zone.READY, s.c(v).zone, log(s));
            } else {
                assertTrue(s.labels().stream().noneMatch(l -> l.contains("Recure")), s.labels().toString());
            }
        }
    }

    /** "As above." alone: anyone plays it (ENGINE-CONV-045). */
    @Test
    void anyClan() {
        for (boolean draft : List.of(true, false)) {
            Scenario s = table(draft);
            vampire(s, "Anna", "Plain One", Zone.READY, 3);
            int k = vampire(s, "Anna", "A Kiasyd", Zone.UNCONTROLLED, 0);
            s.hand("Anna", "Great Symposium");
            s.turn("Anna", Phase.MASTER);
            assertEquals(draft, s.labels().stream().anyMatch(l -> l.contains("Great Symposium")), s.labels().toString());
            if (draft) {
                s.run("Anna: Great Symposium", "Anna: A Kiasyd", "Anna: A Kiasyd", "Anna: A Kiasyd");
                assertEquals(3, s.c(k).counters, log(s));
            }
        }
    }

    /** Recruiting Party for anyone, whose uncontrolled Ventrue antitribu gain the blood. */
    @Test
    void theTextKeepsItsOwnClan() {
        Scenario s = table(true);
        vampire(s, "Anna", "Plain One", Zone.READY, 3);
        int v = s.uncontrolled("Anna", "Billy", 0);
        int other = vampire(s, "Anna", "A Kiasyd", Zone.UNCONTROLLED, 0);
        s.hand("Anna", "Recruiting Party");
        s.turn("Anna", Phase.MINION).run("Anna: Plain One plays Recruiting Party");
        assertEquals(1, s.c(v).counters, log(s));
        assertEquals(0, s.c(other).counters, log(s));
    }

    /** "As above, but requires (and you tap) only two Aye." */
    @Test
    void anotherRequirementInTheText() {
        for (boolean draft : List.of(true, false)) {
            Scenario s = table(draft);
            int v = vampire(s, "Anna", "A Laibon", Zone.READY, 3);
            int a = s.on("Anna", "Aye", v);
            int b = s.on("Anna", "Aye", v);
            s.hand("Anna", "Dusk Work");
            s.turn("Anna", Phase.MINION);
            if (draft) {
                s.run("Anna: A Laibon hunts", "Anna: Dusk Work");
                assertFalse(s.c(v).locked, log(s));
                assertTrue(s.c(a).locked && s.c(b).locked, log(s));
            } else {
                s.run("Anna: A Laibon hunts");
                assertFalse(offered(s, "Dusk Work"), log(s));
            }
        }
    }

    /** Neebi, Supernatural Resistance and Unholy Radiance with two Aye or Orun. */
    @Test
    void twoAreEnough() {
        Scenario s = table(true);
        int v = vampire(s, "Anna", "A Laibon", Zone.READY, 3);
        s.on("Anna", "Aye", v);
        s.on("Anna", "Aye", v);
        s.on("Anna", "Orun", v);
        s.on("Anna", "Orun", v);
        s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Neebi", "Supernatural Resistance");
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: A Laibon bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Neebi", "Anna: option:1", "Bob: strike with Theft of Vitae",
                "Anna: Supernatural Resistance");
        assertTrue(log(s).contains("cancel"), log(s));
        s = table(true);
        v = vampire(s, "Anna", "A Laibon", Zone.READY, 3);
        s.on("Anna", "Orun", v);
        s.on("Anna", "Orun", v);
        s.hand("Anna", "Kine Resources Contested", "Unholy Radiance");
        s.turn("Anna", Phase.MINION).run("Anna: A Laibon plays Kine Resources Contested", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: 1 point to Anna", "Anna: Unholy Radiance", "Anna: A Laibon: 4 votes for");
    }

    /** "As above, but with 1 life.": the numbers of the card as it is in that mode, wherever it lies. */
    @Test
    void theNumbersOfTheMode() {
        Scenario s = table(true);
        int v = vampire(s, "Anna", "Tha Only", Zone.READY, 5);
        int f = s.card("Anna", "Infernal Familiar", Zone.HAND);
        s.turn("Anna", Phase.MINION);
        List<String> both = s.labels().stream().filter(l -> l.contains("Infernal Familiar")).toList();
        assertEquals(2, both.size(), both.toString());
        assertEquals(1, both.stream().filter(l -> l.contains("draft")).count(), both.toString());
        s.run("Anna: " + both.stream().filter(l -> l.contains("draft")).findFirst().orElseThrow());
        assertEquals(1, s.c(f).counters, log(s));
        assertEquals(3, s.c(v).counters, "its cost is the printed one\n" + log(s));
        assertEquals(1, s.g.program(f).traits().life());
    }

    /** Forger's Hammer for [cel]: a card that stays in play, with what the card says once. */
    @Test
    void itStaysInPlay() {
        Scenario s = table(true);
        vampire(s, "Anna", "Cel Only", Zone.READY, 5);
        int sword = s.card("Anna", "Bastard Sword", Zone.HAND);
        int hammer = s.card("Anna", "Forger's Hammer", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Bastard Sword", "Anna: Forger's Hammer");
        assertEquals(Zone.ON_CARD, s.c(hammer).zone, log(s));
        assertEquals(sword, s.c(hammer).host, log(s));
        assertEquals(2, s.c(hammer).mode, "after its two own modes");
        assertEquals(1, s.g.program(hammer).modes().get(2).statics().size());
    }

    /** "but do not replace until your untap phase": only the replacement differs. */
    @Test
    void replacedLater() {
        Scenario s = table(true);
        vampire(s, "Anna", "Plain One", Zone.READY, 3);
        vampire(s, "Bob", "Dom Elder", Zone.READY, 5);
        s.hand("Bob", "Obedience");
        s.library("Bob", "Deflection", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Plain One bleeds Bob", "Bob: Dom Elder blocks", "Bob: draft");
        assertTrue(log(s).contains("Obedience"), log(s));
        assertEquals(0, s.g.player(1).zone(Zone.HAND).size(), log(s));
    }

    /** Narrow Minds: action modifiers that raise the bleed cost 1 more; without draft effects only redirection does. */
    @Test
    void somethingMore() {
        for (boolean draft : List.of(true, false)) {
            Scenario s = table(draft);
            int v = vampire(s, "Anna", "Dom Only", Zone.READY, 3);
            s.hand("Anna", "Narrow Minds", "Conditioning");
            s.turn("Anna", Phase.DISCARD).run("Anna: " + (draft ? "draft" : "play Narrow Minds"));
            s.turn("Anna", Phase.MINION).run("Anna: Dom Only bleeds Bob", "Anna: Conditioning");
            assertEquals(draft ? 1 : 2, s.c(v).counters, log(s));
        }
    }

    /** Urban Jungle: 2 more votes for a vampire who calls a referendum. */
    @Test
    void votesForTheCaller() {
        Scenario s = table(true);
        vampire(s, "Anna", "Plain One", Zone.READY, 3);
        s.hand("Anna", "Urban Jungle", "Kine Resources Contested");
        s.turn("Anna", Phase.DISCARD).run("Anna: draft");
        s.turn("Anna", Phase.MINION).run("Anna: Plain One plays Kine Resources Contested", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: Plain One: 2 votes for");
    }

    /** What a card is asked about before it is played: "a card that requires a Discipline" counts the draft modes, the text is there only with the switch. */
    @Test
    void theCardAsItIs() {
        Ir.CardProgram off = PLAIN.byName("Shroud of Night");
        Ir.CardProgram on = DRAFT.byName("Shroud of Night");
        assertEquals(off.version(), PLAIN.byName("Shroud of Night").version());
        assertEquals(2, off.modes().size());
        assertEquals(3, on.modes().size());
        assertFalse(off.says().contains("Draft"));
        assertTrue(on.says().endsWith("Draft effect: [dom] As [obt] above."), on.says());
        assertNull(on.modes().getFirst().traits());
        assertEquals(PLAIN.version(), DRAFT.version());
        assertFalse(PLAIN.draftEffects());
        assertTrue(DRAFT.with(List.of()).draftEffects());
    }
}
