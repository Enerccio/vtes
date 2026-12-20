package com.github.enerccio.vtes.scripts;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the engine will see: the compiled programs of a few cards that exercise the hard parts. */
class IrShapeTest {

    static Ir.ScriptSet scripts;

    @BeforeAll
    static void compile() {
        CardScripts.Result r = TestData.compileShipped();
        assertTrue(r.ok(), r.diagnostics().toString());
        scripts = r.scripts();
    }

    static Ir.CardProgram card(int id) {
        return scripts.cards().stream().filter(c -> c.id() == id).findFirst().orElseThrow();
    }

    static String invoked(Ir.Effect e) {
        return ((Ir.Invoke) e).primitive().name();
    }

    /** docs/design.md: "if Rötschreck is clean, the primitives are right". */
    @Test
    void rotschreck() {
        Ir.CardProgram card = card(101654);
        assertEquals(List.of("out_of_turn", "frenzy"), card.tags());
        Ir.ModeProgram mode = card.modes().getFirst();
        assertEquals("strike_declared", mode.play().when().timing().name());

        // three sentences, in order: put on, combat ends (a replaceable abort), then lock and torpor together once
        // combat has ended (skipped if it goes on or a new one begins)
        Ir.Seq effect = (Ir.Seq) mode.play().effect();
        assertEquals("put_on", invoked(effect.steps().get(0)));
        Ir.Invoke end = (Ir.Invoke) effect.steps().get(1);
        assertEquals("end_combat", end.primitive().name());
        assertEquals(new Ir.Const(true, com.github.enerccio.vtes.dsl.catalog.Type.BOOL), end.args().getFirst());
        Ir.On after = (Ir.On) effect.steps().get(2);
        assertEquals("combat_ends", after.timing().timing().name());
        Ir.Together lockAndTorpor = (Ir.Together) after.body();
        assertEquals(List.of("lock", "send_to_torpor"), lockAndTorpor.parts().stream().map(IrShapeTest::invoked).toList());

        // continuous effect tied to the card in play, and the delayed burn
        assertEquals("does_not_unlock", invoked(mode.statics().getFirst().body()));
        assertEquals("unlock_phase", mode.triggers().getFirst().on().timing().name());
        assertEquals(9, card.rulings().size());
    }

    @Test
    void modesCarryDisciplineAndType() {
        Ir.CardProgram reg = card(101610); // Resist Earth's Grasp
        assertEquals(new Ir.Selector(List.of(new DisciplineLevel(Discipline.CELERITY, false)), CardType.COMBAT, null),
                reg.modes().get(0).selector());
        assertEquals(CardType.ACTION_MODIFIER, reg.modes().get(1).selector().type());

        Ir.CardProgram scalpel = card(101686);
        assertEquals(2, scalpel.modes().get(1).selector().disciplines().size());
        // card-level `when polling` is merged into both modes
        assertEquals("polling", scalpel.modes().get(1).play().when().timing().name());
    }

    @Test
    void lockAsCostIsSeparateFromLockAsStep() {
        // Second Tradition: "burns 1 blood to unlock and attempt to block": cost, then one "and" group
        Ir.ModeProgram unlockAndBlock = card(101706).modes().get(1);
        assertEquals("unlock and block", unlockAndBlock.selector().label());
        assertEquals("burn_blood", invoked(unlockAndBlock.play().cost()));
        assertInstanceOf(Ir.Together.class, unlockAndBlock.play().effect());
        // Deflection [dom]: "Lock this reacting vampire. Change the target ...": two sentences, two steps; the new
        // target is chosen as the card is played (PIB 20130711)
        Ir.Seq deflection = (Ir.Seq) card(100518).modes().get(0).play().effect();
        assertEquals("lock", invoked(deflection.steps().get(0)));
        assertEquals("change_target", invoked(deflection.steps().get(1)));
        assertEquals("m", card(100518).modes().get(0).play().targets().getFirst().name());
    }

    @Test
    void namedAndPositionalArgumentsLandInParameterOrder() {
        // stealth(action.acting, +1, even_if_not_needed: true) on Creepshow Casino
        Ir.Invoke stealth = (Ir.Invoke) card(100444).modes().getFirst().abilities().getFirst().play().effect();
        assertEquals(3, stealth.args().size());
        assertInstanceOf(Ir.Prop.class, stealth.args().get(0));
        assertEquals(new Ir.Const(true, com.github.enerccio.vtes.dsl.catalog.Type.BOOL), stealth.args().get(2));
        // bleed(+1): the optional minion is left out (null), the engine defaults it to this minion
        Ir.Invoke bleed = (Ir.Invoke) card(100236).modes().get(0).play().effect();
        assertNull(bleed.args().get(0));
        assertEquals(new Ir.Const(1, com.github.enerccio.vtes.dsl.catalog.Type.INT), bleed.args().get(1));
    }

    @Test
    void politicalTermsBindForPasses() {
        Ir.Play kine = card(101056).modes().getFirst().play();
        assertInstanceOf(Ir.Let.class, kine.terms());
        Ir.ForEach each = (Ir.ForEach) kine.passes();
        assertEquals("burn_pool", invoked(each.body()));
    }

    @Test
    void abilitiesAndLimits() {
        Ir.Ability maneuver = card(100001).modes().getFirst().strikes().getFirst().abilities().getFirst();
        assertEquals(new Ir.Limit(1, "combat", "card", null), maneuver.play().limits().getFirst());
        Ir.Ability hunting = card(101821).modes().getFirst().abilities().getFirst();
        assertEquals(List.of(new Ir.Limit(1, "turn", "card", null), new Ir.Limit(1, "turn", "minion", "hunting_ground")),
                hunting.play().limits());
        Ir.Ability burnBall = card(101989).modes().getFirst().abilities().getFirst();
        assertNotNull(burnBall.play().act());
        assertTrue(burnBall.play().act().directed());
    }

    @Test
    void hiddenTargetAndDelayedReplacement() {
        Ir.Target govern = card(100845).modes().get(1).play().targets().getFirst();
        assertTrue(govern.hidden());
        assertEquals("discard_phase", card(101223).modes().getFirst().play().replaceUntil().timing().name());
    }

    @Test
    void bleedAnyMethuselah() {
        for (Ir.ModeProgram mode : card(101055).modes()) { // Kindred Spirits
            Ir.Act act = mode.play().act();
            assertTrue(act.directed());
            assertEquals("m", act.at().name());
            assertNotNull(act.at().where());
        }
        assertNull(card(100845).modes().getFirst().play().act().at()); // Govern: the default target, your prey
    }

    @Test
    void vampireTreatedAsAlly() {
        Ir.Play trick = card(100849).modes().getFirst().play(); // The Grandest Trick
        assertEquals("action_announced", trick.when().timing().name());
        assertNotNull(trick.requires());
        List<Ir.Effect> steps = ((Ir.Seq) trick.effect()).steps();
        assertEquals(List.of("cannot_be_blocked", "treated_as_ally"), steps.stream().map(IrShapeTest::invoked).toList());
    }

    /** A maneuver or range setting that comes with a strike sits inside it: using it chooses the strike. */
    @Test
    void strikeChoosingAbilities() {
        assertTrue(card(100001).modes().getFirst().abilities().isEmpty()); // .44 Magnum
        Ir.Strike magnum = card(100001).modes().getFirst().strikes().getFirst();
        assertEquals("maneuver", magnum.abilities().getFirst().play().when().timing().name());
        Ir.Strike rifle = card(101816).modes().getFirst().strikes().getFirst(); // Sniper Rifle
        assertNotNull(rifle.play().requires());
        Ir.Ability setRange = rifle.abilities().getFirst();
        assertEquals("before_range", setRange.play().when().timing().name());
        assertEquals("set_range", invoked(setRange.play().effect()));
    }

    @Test
    void strikeTaxAndDecline() {
        Ir.StaticEffect inCombat = card(200871).modes().getFirst().statics().getFirst(); // Lucian, the Perfect
        assertEquals("combat", inCombat.during().timing().name());
        List<Ir.Effect> mods = ((Ir.Seq) inCombat.body()).steps();
        assertEquals(List.of("strike_cost", "may_decline_strike"), mods.stream().map(IrShapeTest::invoked).toList());
        assertNotNull(((Ir.Invoke) mods.getFirst()).args().get(2)); // against: Lucian, not cards on him
    }
}
