package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The {@code draft} block: modes that repeat a mode, with differences; effects of its own; the empty one; what it can't hold. */
class DraftBlockTest {

    private static final String BOLT = """
            traits { type: [COMBAT] blood_cost: 1 disciplines: [aus] text: \"""[aus] Maneuver.
            [AUS] Strike: 2R damage.\""" }
            mode [aus] { when maneuver effect { maneuver() } }
            mode [AUS] { strike { range ranged effect { damage(opponent, 2) } } }
            """;
    private static final String LOCATION = """
            traits { type: [MASTER] clan: Tremere pool_cost: 2 text: \"""Unique location. Requires a ready Camarilla vampire. Lock to gain 1 pool.\""" }
            tags unique, location
            requires you.ready_vampires(sect: Camarilla) >= 1
            ability "gain" { when minion_phase(you) cost { lock(self) } effect { gain_pool(you, 1) } }
            """;

    private static CardScripts.Result compile(String body) {
        return CardScripts.compileCustom(CustomChecks.FIRST_ID, "card " + CustomChecks.FIRST_ID + " \"Tried\" { " + body + " }", null);
    }

    private static Ir.CardProgram card(String body) {
        CardScripts.Result r = compile(body);
        assertTrue(r.ok(), r.errors().toString());
        return r.scripts().cards().getFirst();
    }

    private static void refused(String body, String why) {
        String all = compile(body).errors().stream().map(Diagnostic::toString).collect(Collectors.joining("\n"));
        assertTrue(all.contains(why), "expected \"" + why + "\", got:\n" + all);
    }

    @Test
    void aModeForAnotherDiscipline() {
        Ir.CardProgram p = card(BOLT + "draft { text: \"[dom] As [aus] above.\" mode [dom] as [aus] }");
        assertEquals(2, p.modes().size(), "the card alone doesn't have it");
        Ir.ModeProgram m = p.draft().modes().getFirst();
        assertEquals("[dom]", m.selector().disciplines().getFirst().toString());
        assertEquals("draft", m.selector().label());
        assertEquals(p.modes().getFirst().play(), m.play());
        assertEquals("1", m.traits().bloodCost());
        assertEquals(3, p.withDraft().modes().size());
        assertEquals(p.modes(), p.withDraft().modes().subList(0, 2));
    }

    @Test
    void anotherClanAndNone() {
        Ir.CardProgram p = card(LOCATION + "draft { text: \"[Tremere antitribu] As above.\" mode [Tremere antitribu] as above mode \"anyone\" as above }");
        assertEquals(List.of("Tremere antitribu"), p.draft().modes().getFirst().traits().clans());
        assertEquals(List.of(), p.draft().modes().get(1).traits().clans());
        assertEquals("anyone", p.draft().modes().get(1).selector().label());
        assertEquals(p.modes().getFirst().abilities(), p.draft().modes().getFirst().abilities());
        assertEquals(p.modes().getFirst().play().requires(), p.draft().modes().getFirst().play().requires(), "what the text requires stays");
    }

    @Test
    void whatIsWrittenStandsInPlaceOfTheSame() {
        Ir.CardProgram p = card(LOCATION + """
                draft {
                  text: "As above, but it costs 1 pool, isn't unique and gains 2."
                  mode as above {
                    traits { pool_cost: 1 }
                    tags location
                    requires true
                    ability "gain" { when minion_phase(you) cost { lock(self) } effect { gain_pool(you, 2) } }
                    ability "more" { when minion_phase(you) effect { burn(self) } }
                  }
                }""");
        Ir.ModeProgram m = p.draft().modes().getFirst();
        assertEquals("1", m.traits().poolCost());
        assertEquals(List.of("location"), m.tags());
        assertEquals(List.of("gain", "more"), m.abilities().stream().map(Ir.Ability::label).toList());
        assertFalse(m.abilities().getFirst().equals(p.modes().getFirst().abilities().getFirst()));
        Ir.CardProgram as = p.withDraft().as(1);
        assertEquals("1", as.traits().poolCost());
        assertEquals(List.of("location"), as.tags());
        assertEquals("2", as.as(0).traits().poolCost());
        p = card(LOCATION + "draft { text: \"As above, but it does nothing.\" mode as above { ability \"gain\" { } } }");
        assertEquals(List.of(), p.draft().modes().getFirst().abilities());
    }

    @Test
    void anEffectOfItsOwn() {
        Ir.CardProgram p = card(LOCATION + "draft { text: \"Gain 1 pool.\" mode { effect { gain_pool(you, 1) } } }");
        Ir.ModeProgram m = p.draft().modes().getFirst();
        assertEquals(List.of(), m.abilities());
        assertEquals(List.of(), m.tags());
        assertNull(m.play().requires());
        assertEquals("2", m.traits().poolCost(), "the printed cost");
        assertEquals("Gain 1 pool.", m.traits().text());
    }

    @Test
    void anEmptyBlockDropsTheRequirements() {
        Ir.CardProgram p = card(LOCATION + "draft { }");
        Ir.ModeProgram m = p.draft().modes().getFirst();
        assertEquals(List.of(), m.traits().clans());
        assertEquals("2", m.traits().poolCost());
        assertTrue(m.play() == null || m.play().requires() == null);
        assertEquals(p.modes().getFirst().abilities(), m.abilities());
        assertTrue(p.withDraft().says().contains("playable as printed without its requirements"));
        refused(BOLT + "draft { }", "only a master card can have one");
        refused("traits { type: [MASTER] text: \"Gain 1 pool.\" } effect { gain_pool(you, 1) } draft { }", "changes nothing");
    }

    @Test
    void whatIsWrongIsSaid() {
        refused(BOLT + "draft { text: \"[dom] As [pot] above.\" mode [dom] as [pot] }", "the card has no mode [pot]: write as [AUS] or [aus]");
        refused(BOLT + "draft { text: \"As above.\" mode as above }", "say which, as [AUS] or [aus]");
        refused(BOLT + "draft { text: \"As above.\" mode as below }", "write 'as above'");
        refused(BOLT + "draft { mode [dom] as [aus] }", "the draft block needs its text");
        refused(BOLT + "draft { text: \"Maneuver.\" }", "the draft text needs a mode");
        refused(BOLT + "draft { text: \"Maneuver.\" effect { maneuver() } }", "a draft block has a text and modes");
        refused(BOLT + "draft { text: \"a\" blood_cost: 2 mode [dom] as [aus] }", "as traits { blood_cost: ... }");
        refused(BOLT + "draft { text: \"a\" mode [dom] as [aus] { traits { clan: Tremere } } }", "change bleed, blood_cost, conviction_cost, life, pool_cost or strength");
        refused(BOLT + "draft { text: \"a\" mode [dom] as [aus] } draft { text: \"a\" mode [dom] as [aus] }", "draft given twice");
        refused(BOLT + "mode [dom] as [aus]", "it stands in draft { }");
        refused(BOLT + "draft { text: \"a\" mode [xyz] as [aus] }", "xyz");
        refused("traits { type: [VAMPIRE] clan: Caitiff capacity: 5 group: 5 sect: Camarilla text: \"Camarilla.\" } draft { text: \"a\" mode as above }", "for library cards");
    }

    /** The limits for custom cards hold in the block too. */
    @Test
    void itCountsForACustomCard() {
        refused(BOLT + "draft { text: \"a\" mode [dom] { effect { " + "gain_pool(you, 1) ".repeat(301) + "} } }", "300");
        refused(BOLT + "draft { text: \"" + "x".repeat(5000) + "\" mode [dom] as [aus] }", "characters");
        refused(BOLT + "draft { text: \"a\" mode [dom] as [aus] { traits { blood_cost: 21 } } }", "cost");
    }

    @Test
    void aTypeIsInheritedOrChosen() {
        String both = "traits { type: [ACTION MODIFIER] [COMBAT] disciplines: [obf] text: \"\"\"[obf] [ACTION MODIFIER] +1 stealth.\n[obf] [COMBAT] Maneuver.\"\"\" } "
                + "mode [obf] [ACTION MODIFIER] { effect { stealth(+1) } } mode [obf] [COMBAT] { when maneuver effect { maneuver() } } ";
        Ir.CardProgram p = card(both + "draft { text: \"[cel] As [obf] above.\" mode [cel] as [obf][COMBAT] mode [cel] as [obf][ACTION MODIFIER] }");
        assertEquals(List.of(CardType.COMBAT, CardType.ACTION_MODIFIER), p.draft().modes().stream().map(m -> m.selector().type()).toList());
    }
}
