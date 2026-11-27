package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Milestone 4, the "Arika Turbo" deck (docs/design.md, Milestones 2-4): Soul Gem of Etrius on Arika, Praxis Seizure for
 * the capacity that makes the next Arika younger, Awe to burn her blood, then Force of Will as a locked vampire with
 * Daring the Dawn and Conditioning for a bleed of 8, after which she burns and the Gem brings the next one.
 */
class ArikaTurboTest {

    static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    /** Anna's Arika, with 11 blood and the Soul Gem; another Arika in Anna's crypt. */
    private static int[] arika(Scenario s) {
        int arika = s.ready("Anna", "Arika", 11);
        int gem = s.on("Anna", "Soul Gem of Etrius", arika);
        int next = s.card("Anna", "Arika", Zone.CRYPT);
        return new int[]{arika, gem, next};
    }

    /**
     * The political half: Praxis Seizure passed with Awe [PRE] burning 9 blood. 24 votes: 19 from Awe, 4 from her Inner
     * Circle title (she is a prince only once it has passed), 1 from the calling card. The deck's notes say 22, counting
     * her as a prince already.
     */
    private static void praxis(Scenario s) {
        s.run("Anna: Arika plays Praxis Seizure: Berlin", "Anna: play Awe [PRE] with Arika (X = 9)",
                "Anna: Arika: 23 votes for", "Anna: Praxis Seizure: Berlin: 1 vote for");
    }

    @Test
    void theWholeLoop() {
        Scenario s = Scenario.table("Anna", "Bob");
        int[] a = arika(s);
        s.hand("Anna", "Praxis Seizure: Berlin", "Awe", "Force of Will", "Daring the Dawn", "Conditioning");
        s.turn("Anna", Phase.MINION);
        praxis(s);
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("the referendum passes, 24 to 0")), log(s));
        assertEquals(a[0], s.c(find(s, "Praxis Seizure: Berlin")).host());
        assertEquals("prince", s.g.title(a[0]), "Prince of Berlin replaces her Inner Circle title (Rulebook p. 39)");
        assertEquals(12, s.g.capacity(a[0]), "a Ventrue prince: +1 capacity");
        assertEquals(2, s.c(a[0]).counters());
        assertTrue(s.c(a[0]).locked());

        s.run("Anna: Arika plays Force of Will [FOR]", "Anna: play Daring the Dawn [for] with Arika",
                "Anna: play Conditioning [DOM] with Arika");
        assertEquals(22, s.pool("Bob"), "bleed 1 + 2 (Arika) + 2 (Force of Will) + 3 (Conditioning)\n" + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(a[0]).zone(), "1 + 2 unpreventable aggravated damage with no blood left\n" + log(s));
        assertEquals(Zone.READY, s.c(a[2]).zone(), "the next Arika (11 < 12) comes in ready");
        assertEquals(11, s.c(a[2]).counters(), "with blood equal to her capacity");
        assertEquals(a[2], s.c(a[1]).host(), "with the Soul Gem");
        assertFalse(s.c(a[2]).locked());
    }

    /** The new Arika is a new vampire (LSJ 20100213): she may call a political action and take Force of Will again this turn. */
    @Test
    void theNextArikaGoesAgain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int[] a = arika(s);
        s.card("Anna", "Arika", Zone.CRYPT);
        s.hand("Anna", "Praxis Seizure: Berlin", "Awe", "Force of Will", "Daring the Dawn", "Conditioning",
                "Praxis Seizure: Geneva", "Force of Will");
        s.turn("Anna", Phase.MINION);
        praxis(s);
        s.run("Anna: Arika plays Force of Will [FOR]", "Anna: play Daring the Dawn [for] with Arika",
                "Anna: play Conditioning [DOM] with Arika");
        assertEquals(Zone.READY, s.c(a[2]).zone(), log(s));
        List<String> labels = s.labels();
        assertTrue(labels.contains("Arika plays Praxis Seizure: Geneva"), labels.toString());
        assertFalse(labels.stream().anyMatch(l -> l.contains("Force of Will")), "only usable by a locked vampire");
    }

    /**
     * A contested title counts as none (Rulebook p. 18), so it gives no capacity (G00038, TOM 19960210): the next Arika
     * is not younger, goes to the uncontrolled region, and the Gem is burned (docs/design.md, Milestone 4).
     */
    @Test
    void aContestedPraxisBreaksTheLoop() {
        Scenario s = Scenario.table("Anna", "Bob");
        int[] a = arika(s);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Praxis Seizure: Berlin", ayelech);
        s.hand("Anna", "Praxis Seizure: Berlin", "Awe", "Force of Will", "Daring the Dawn", "Conditioning");
        s.turn("Anna", Phase.MINION);
        s.run("Anna: Arika plays Praxis Seizure: Berlin", "Bob: no block", "Anna: play Awe [PRE] with Arika (X = 9)",
                "Anna: Arika: 23 votes for", "Anna: Praxis Seizure: Berlin: 1 vote for");
        assertEquals(null, s.g.title(a[0]), "both claim Berlin: treated as having no title");
        assertEquals(null, s.g.title(ayelech));
        assertEquals(11, s.g.capacity(a[0]));
        s.run("Anna: Arika plays Force of Will [FOR]", "Anna: play Daring the Dawn [for] with Arika",
                "Anna: play Conditioning [DOM] with Arika");
        assertEquals(Zone.ASH_HEAP, s.c(a[0]).zone(), log(s));
        assertEquals(Zone.UNCONTROLLED, s.c(a[2]).zone(), "11 is not younger than 11");
        assertEquals(Zone.ASH_HEAP, s.c(a[1]).zone(), "the Gem is burned");
    }

    /** A second title replaces the first (Rulebook p. 39): only the newer card's capacity counts. */
    @Test
    void aSecondPraxisReplacesTheFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 11);
        assertEquals("inner_circle", s.g.title(arika));
        s.on("Anna", "Praxis Seizure: Berlin", arika);
        s.on("Anna", "Praxis Seizure: Cairo", arika);
        assertEquals("prince", s.g.title(arika));
        assertEquals(12, s.g.capacity(arika));
        assertEquals(2, s.g.votes(arika), "a prince's 2 votes, not the Inner Circle's 4");
        assertEquals(Zone.ASH_HEAP, s.c(find(s, "Praxis Seizure: Berlin")).zone(), "a lost title's card is burned (glossary)");
    }

    /**
     * A contested title costs 1 blood in each unlock phase, or the vampire yields it (Rulebook p. 18); once the others
     * have yielded, it acquires the title in its controller's next unlock phase.
     */
    @Test
    void aContestedTitleCostsBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        int berlin = s.on("Anna", "Praxis Seizure: Berlin", arika);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        int bobs = s.on("Bob", "Praxis Seizure: Berlin", ayelech);
        assertEquals(null, s.g.title(arika));
        s.turn("Anna", Phase.UNLOCK).run("Anna: Arika pays 1 blood to contest the title");
        assertEquals(4, s.c(arika).counters());
        s.turn("Bob", Phase.UNLOCK).run("Bob: Ayelech yields the title");
        assertEquals(Zone.ASH_HEAP, s.c(bobs).zone(), "a yielded title's card is burned (glossary)");
        assertEquals(null, s.g.title(ayelech), "her printed Prince of Addis Ababa was lost to Berlin (p. 39)");
        assertEquals(null, s.g.title(arika), "not until Anna's next unlock phase");
        assertEquals(11, s.g.capacity(arika));
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals("prince", s.g.title(arika), log(s));
        assertEquals(12, s.g.capacity(arika));
        assertEquals(4, s.c(arika).counters(), "nothing more to pay");
        assertEquals(arika, s.c(berlin).host());
    }

    /** A vampire in torpor must yield (Rulebook p. 18). */
    @Test
    void aVampireInTorporYields() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.on("Anna", "Praxis Seizure: Berlin", arika);
        int ayelech = s.torpor("Bob", "Ayelech", 3);
        int bobs = s.on("Bob", "Praxis Seizure: Berlin", ayelech);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(Zone.ASH_HEAP, s.c(bobs).zone(), log(s));
        assertTrue(s.asked("Bob", "unlock.contest").isEmpty(), "no choice to make");
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals("prince", s.g.title(arika));
    }

    /** Losing a title card brings no printed title back: it was lost as she gained the new one (Rulebook p. 39). */
    @Test
    void aYieldedPraxisLeavesNoTitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.on("Anna", "Praxis Seizure: Berlin", arika);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Praxis Seizure: Berlin", ayelech);
        s.turn("Anna", Phase.UNLOCK).run("Anna: Arika yields the title");
        assertEquals(null, s.g.title(arika), "not Inner Circle again");
        assertEquals(0, s.g.votes(arika));
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals("prince", s.g.title(ayelech));
    }

    /** Force of Will's damage comes "even if the action is blocked": after the combat (RTR 19980623). */
    @Test
    void forceOfWillDamageAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 3);
        s.c(arika).locked = true;
        s.ready("Bob", "Test Ally", 2);
        s.hand("Anna", "Force of Will");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [for]", "Bob: Test Ally blocks");
        List<String> log = s.g.log();
        int blocked = log.indexOf("Arika is blocked by Test Ally");
        int damage = log.indexOf("Arika takes 2 unpreventable damage");
        assertTrue(blocked >= 0 && damage > blocked, log(s));
        assertEquals(30, s.pool("Bob"));
    }

    /**
     * Cards usable after resolution (Freak Drive) can be played before or after Force of Will's damage (LSJ 20010715): the
     * acting Methuselah chooses. Before it, Arika unlocks and then goes to torpor.
     */
    @Test
    void freakDriveBeforeTheDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.c(arika).locked = true;
        s.hand("Anna", "Force of Will", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [for]", "Anna: play Freak Drive [for] with Arika");
        List<String> log = s.g.log();
        int drive = indexOf(log, "Freak Drive");
        int damage = indexOf(log, "Arika takes 2 unpreventable damage");
        assertTrue(drive >= 0 && damage > drive, log(s));
        assertEquals(Zone.TORPOR, s.c(arika).zone());
        assertEquals(Zone.ASH_HEAP, s.c(find(s, "Freak Drive")).zone());
    }

    /** ... or after it: then Arika is in torpor and Freak Drive can't be played. */
    @Test
    void freakDriveAfterTheDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.c(arika).locked = true;
        s.hand("Anna", "Force of Will", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [for]", "Anna: resolve the effect of Force of Will");
        assertEquals(Zone.TORPOR, s.c(arika).zone(), log(s));
        assertEquals(Zone.HAND, s.c(find(s, "Freak Drive")).zone(), "no longer usable");
    }

    private static int indexOf(List<String> log, String part) {
        for (int i = 0; i < log.size(); i++) {
            if (log.get(i).contains(part)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Blocked, then ended before block resolution (Change of Target): the action reached resolution, so Force of Will's
     * and Daring the Dawn's damage still comes (ANK 20220331), and Freak Drive [FOR] is not usable on an ended action
     * (RTR 20180719).
     */
    @Test
    void theDamageComesWhenTheActionIsEnded() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.c(arika).locked = true;
        s.ready("Bob", "Test Ally", 2);
        s.hand("Anna", "Force of Will", "Daring the Dawn", "Change of Target", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [FOR]", "Anna: play Daring the Dawn [FOR] with Arika",
                "Bob: Test Ally blocks", "Anna: play Change of Target");
        List<String> log = s.g.log();
        assertEquals(2, log.stream().filter(l -> l.startsWith("Arika takes 1 unpreventable")).count(), log(s));
        assertEquals(Zone.TORPOR, s.c(arika).zone(), "two points of aggravated damage\n" + log(s));
        assertFalse(log.stream().anyMatch(l -> l.startsWith("combat")), "no combat");
        assertEquals(Zone.HAND, s.c(find(s, "Freak Drive")).zone(), "not usable after an ended action");
        assertTrue(s.asked("Anna", "action.after").isEmpty());
    }

    /** Ended before it reached resolution (The Kiss of Ra on the block attempt): no damage (ANK 20220401). */
    @Test
    void noDamageWhenEndedBeforeResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.c(arika).locked = true;
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Force of Will", "Kiss of Ra, The");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [for]", "Bob: Ayelech blocks",
                "Anna: play Kiss of Ra, The [for]");
        assertTrue(s.g.log().stream().noneMatch(l -> l.contains("unpreventable")), log(s));
        assertEquals(Zone.READY, s.c(arika).zone());
        assertEquals(30, s.pool("Bob"));
    }

    /**
     * A fizzled action (G00077): unblocked, but Force of Will's 1 blood can't be paid in full once Conditioning has
     * taken her last one. It has no effect (no bleed, no Edge), its cost isn't paid (ENGINE-CONV-025), and its own
     * damage still comes: it reached resolution (ANK 20220331, "or has no effect").
     */
    @Test
    void forceOfWillFizzlesWithNoBloodToPay() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 1);
        s.c(arika).locked = true;
        s.hand("Anna", "Force of Will", "Conditioning");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [for]", "Anna: play Conditioning [dom] with Arika");
        assertTrue(s.g.log().contains("Arika's action fizzles: its cost can't be paid in full"), log(s));
        assertEquals(30, s.pool("Bob"), "no bleed");
        assertEquals(null, s.edge(), "not a successful bleed");
        assertTrue(indexOf(s.g.log(), "Arika takes 2 unpreventable damage") >= 0, "the damage still comes\n" + log(s));
    }

    /**
     * Fizzled because its target is gone (G00078: a target no longer met when it resolves), with the cost paid; it is
     * still a successful action, so Freak Drive [for] can be played after it (G00077).
     */
    @Test
    void aFizzledActionIsSuccessful() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        int younger = s.uncontrolled("Anna", "Ayelech", 0);
        s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Govern the Unaligned", "Freak Drive");
        s.turn("Anna", Phase.MINION).answer("Anna: Arika plays Govern the Unaligned [DOM]").answer("Anna: Ayelech");
        s.pending(); // Bob's block question: the action is under way
        s.g.move(younger, Zone.ASH_HEAP, 0); // an effect burns the target before resolution
        s.run("Bob: no block", "Anna: play Freak Drive [for] with Arika");
        assertTrue(s.g.log().contains("Arika's action fizzles: Ayelech is no longer a target it can have"), log(s));
        assertEquals(0, s.c(younger).counters());
        assertFalse(s.c(arika).locked(), "Freak Drive [for]: the action was successful");
        assertEquals(3, s.c(arika).counters(), "Govern's 1 blood, paid as it fizzled, and Freak Drive's 1");
    }

    /** Daring the Dawn's damage, when an ally blocks, comes after the combat (RTR 19980623). */
    @Test
    void daringTheDawnAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Test Ally", 2);
        s.hand("Anna", "Daring the Dawn");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Daring the Dawn [for] with Arika",
                "Bob: Test Ally blocks");
        List<String> log = s.g.log();
        int blocked = log.indexOf("Arika is blocked by Test Ally");
        int damage = indexOf(log, "Arika takes 2 unpreventable damage");
        assertTrue(blocked >= 0 && damage > blocked, log(s));
        assertTrue(log.subList(blocked, damage).stream().anyMatch(l -> l.startsWith("combat")), "after the combat\n" + log(s));
    }

    /** Daring the Dawn: vampires cannot block; the bearer takes the damage after resolution. */
    @Test
    void daringTheDawn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Daring the Dawn");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Daring the Dawn [for] with Arika");
        assertTrue(s.asked("Bob", "action.block").isEmpty(), "Ayelech, a vampire, cannot block\n" + log(s));
        assertEquals(27, s.pool("Bob"));
        assertEquals(Zone.TORPOR, s.c(arika).zone(), "2 aggravated: wounded by the first, 1 blood for the second");
        assertEquals(4, s.c(arika).counters());
    }

    /** Elder Impersonation [OBF]: the block attempt fails and that minion can't try again this action. */
    @Test
    void elderImpersonation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Elder Impersonation");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Elder Impersonation [OBF] with Arika");
        assertTrue(s.g.log().contains("Ayelech's block attempt fails"), log(s));
        assertEquals(27, s.pool("Bob"), "the bleed goes on: 1 + 2");
        assertEquals(1, s.asked("Bob", "action.block").size());
    }

    /** Seduction [dom]: a younger vampire, chosen as the action is announced, cannot block it. */
    @Test
    void seduction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Seduction");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Seduction [dom] with Arika", "Anna: Ayelech");
        assertTrue(s.asked("Bob", "action.block").isEmpty(), log(s));
        assertEquals(27, s.pool("Bob"));
    }

    /**
     * "As the action is announced" modifiers come before the others (ANK 20190425): once Conditioning is played,
     * Seduction is no longer offered.
     */
    @Test
    void seductionComesFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Seduction", "Conditioning");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Conditioning [DOM] with Arika");
        assertTrue(s.asked("Anna", "action.announced").getFirst().options().stream()
                .anyMatch(o -> o.label().contains("Seduction")), log(s));
        assertTrue(s.asked("Anna", "action.modifiers").stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Seduction")), "not after the announcement");
    }

    /** The action card is replaced before an "as announced" modifier is played (ANK 20181208). */
    @Test
    void theActionCardIsReplacedFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.c(arika).locked = true;
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Force of Will", "Seduction");
        s.library("Anna", "Awe");
        s.turn("Anna", Phase.MINION).answer("Anna: Arika plays Force of Will [for]");
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Seduction")), String.valueOf(s.labels()));
        assertTrue(s.g.player(0).cards(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Awe")),
                "Force of Will already replaced");
    }

    /** Distraction [CEL] (Arika has only [cel]) locks a minion of the prey or predator, directed at them; [cel] draws 5 and discards down. */
    @Test
    void distraction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Distraction");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Distraction [CEL]", "Anna: Bob", "Anna: Ayelech", "Bob: no block");
        assertTrue(s.c(ayelech).locked(), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Arika", 5);
        t.hand("Anna", "Distraction", "Awe", "Awe", "Awe", "Awe", "Awe", "Awe");
        t.library("Anna", "Conditioning", "Conditioning", "Conditioning", "Conditioning", "Conditioning", "Conditioning");
        t.turn("Anna", Phase.MINION).run("Anna: Arika plays Distraction [cel]", "Anna: discard Awe",
                "Anna: discard Awe", "Anna: discard Awe", "Anna: discard Awe", "Anna: discard Awe");
        assertEquals(7, t.g.player(0).cards(Zone.HAND).size(), "6 + 1 replacement + 5, down to 7\n" + log(t));
        assertEquals(0, t.g.player(0).cards(Zone.LIBRARY).size());
    }

    /** Forgotten Labyrinth is not usable during a bleed. */
    @Test
    void forgottenLabyrinthNotInABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Forgotten Labyrinth");
        s.turn("Anna", Phase.MINION).answer("Anna: Arika bleeds Bob");
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Forgotten Labyrinth")), s.labels().toString());
    }

    /** Awe [pre] at X = 0 is +1 vote, and X can't go above the blood she has. */
    @Test
    void aweCostsX() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 2);
        s.hand("Anna", "Praxis Seizure: Berlin", "Awe");
        s.turn("Anna", Phase.MINION).answer("Anna: Arika plays Praxis Seizure: Berlin");
        List<String> labels = s.labels();
        assertTrue(labels.contains("play Awe [pre] with Arika (X = 0)"), labels.toString());
        assertTrue(labels.contains("play Awe [PRE] with Arika (X = 2)"), labels.toString());
        assertFalse(labels.stream().anyMatch(l -> l.contains("X = 3")), "Arika has 2 blood");
    }

    /** Monkey Wrench, a cost of X the kernel never offered before: X from 1 to 3. */
    @Test
    void monkeyWrenchIsOffered() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ember = s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Monkey Wrench");
        s.turn("Anna", Phase.MINION).answer("Anna: Leumeah bleeds Bob");
        List<String> labels = s.labels();
        assertTrue(labels.stream().anyMatch(l -> l.contains("Monkey Wrench") && l.contains("X = 3")), labels.toString());
        assertFalse(labels.stream().anyMatch(l -> l.contains("X = 0") || l.contains("X = 4")), labels.toString());
        s.run("Anna: (X = 3)");
        assertEquals(26, s.pool("Bob"));
        assertEquals(2, s.c(ember).counters());
    }

    /** Arika: in her prey's unlock phase, the prey burns 1 pool or the location, for each location they control. */
    @Test
    void arikaTaxesLocations() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Ayelech", 3);
        int museum = s.card("Bob", "Art Museum", Zone.IN_PLAY);
        int library = s.card("Bob", "Arcane Library", Zone.IN_PLAY);
        s.turn("Bob", Phase.UNLOCK).run("Bob: burn_pool", "Bob: burn");
        assertEquals(29, s.pool("Bob"), log(s));
        assertEquals(1, (s.c(museum).zone() == Zone.ASH_HEAP ? 1 : 0) + (s.c(library).zone() == Zone.ASH_HEAP ? 1 : 0));
    }

    /** Arika's effect triggers once each unlock phase (ANK 20250121): one choice per location, once. */
    @Test
    void arikaTaxesOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Ayelech", 3);
        s.card("Bob", "Art Museum", Zone.IN_PLAY);
        s.turn("Bob", Phase.UNLOCK).run("Bob: burn_pool");
        assertEquals(1, s.asked("Bob", "effect.either").size(), log(s));
        assertEquals(29, s.pool("Bob"));
    }

    /** Arika's prey can use a location during her unlock phase before burning it (ANK 20200629). */
    @Test
    void arikasPreyUsesALocationFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 5);
        int tamoszius = s.ready("Bob", "Tamoszius", 1);
        int ground = s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        s.turn("Bob", Phase.UNLOCK).run("Bob: use Academic Hunting Ground", "Bob: Tamoszius", "Bob: burn");
        assertTrue(s.asked("Bob", "unlock").getFirst().options().stream()
                .anyMatch(o -> o.label().equals("resolve the effect of Arika")), "Bob orders it with the hunting ground");
        assertEquals(2, s.c(tamoszius).counters(), "the hunting ground was used\n" + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(ground).zone(), "then burned");
        assertEquals(30, s.pool("Bob"));
    }

    /** The Soul Gem's chain: a drawn vampire burned as it comes in (a unique copy you control) sets it off again (RTR 20010711). */
    @Test
    void soulGemChain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 1);
        int gem = s.on("Anna", "Soul Gem of Etrius", arika);
        s.ready("Anna", "Ayelech", 3);
        int copy = s.card("Anna", "Ayelech", Zone.CRYPT);
        int lauren = s.card("Anna", "Lauren", Zone.CRYPT);
        s.turn("Anna", Phase.MINION);
        s.g.burn(arika);
        s.run();
        assertEquals(Zone.ASH_HEAP, s.c(copy).zone(), "a second Ayelech you control: burned instead\n" + log(s));
        assertEquals(Zone.READY, s.c(lauren).zone(), "4 < 7: younger than the burned Ayelech");
        assertEquals(4, s.c(lauren).counters());
        assertEquals(lauren, s.c(gem).host());
    }

    /** An empty crypt draws nothing (LSJ 20060620): the Gem is burned. Removed from the game, the bearer isn't burned (LSJ 20000113). */
    @Test
    void soulGemWithNothingToDraw() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 1);
        int gem = s.on("Anna", "Soul Gem of Etrius", arika);
        s.turn("Anna", Phase.MINION);
        s.g.burn(arika);
        s.run();
        assertEquals(Zone.ASH_HEAP, s.c(gem).zone(), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int a2 = t.ready("Anna", "Arika", 1);
        int g2 = t.on("Anna", "Soul Gem of Etrius", a2);
        int next = t.card("Anna", "Lauren", Zone.CRYPT);
        t.turn("Anna", Phase.MINION);
        t.g.removeFromGame(a2);
        t.run();
        assertEquals(Zone.ASH_HEAP, t.c(g2).zone());
        assertEquals(Zone.CRYPT, t.c(next).zone());
    }

    /** The diablerist cannot take the Soul Gem; the victim is burned, so it brings the next vampire. */
    @Test
    void soulGemAndDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.torpor("Anna", "Arika", 1);
        int gem = s.on("Anna", "Soul Gem of Etrius", arika);
        int lauren = s.card("Anna", "Lauren", Zone.CRYPT);
        s.ready("Bob", "Trevon Parker", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Trevon Parker diablerises Arika");
        assertTrue(s.asked("Bob", "diablerie.equipment").isEmpty(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(arika).zone());
        assertEquals(Zone.READY, s.c(lauren).zone(), log(s));
        assertEquals(lauren, s.c(gem).host());
    }

    /** A unique equipment you control already is not offered again (no self-contest, p. 17). */
    @Test
    void oneSoulGem() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 11);
        s.on("Anna", "Soul Gem of Etrius", arika);
        s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Soul Gem of Etrius");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("equips with Soul Gem")), s.labels().toString());
    }

    /**
     * Wormwood stops the loop (ENGINE-CONV-017): at 10 counters the burned prince Arika counts as capacity 10, and the
     * drawn Arika is not younger, capped or not (docs/design.md, Soul Gem of Etrius).
     */
    @Test
    void wormwoodStopsTheLoop() {
        Scenario s = Scenario.table("Anna", "Bob");
        int[] a = arika(s);
        s.on("Anna", "Praxis Seizure: Berlin", a[0]);
        int wormwood = s.card("Bob", "Wormwood", Zone.IN_PLAY);
        s.c(wormwood).counters = 10;
        assertEquals(10, s.g.capacity(a[0]), "12, capped at 10");
        s.turn("Anna", Phase.MINION);
        s.g.burn(a[0]);
        s.run();
        assertEquals(Zone.UNCONTROLLED, s.c(a[2]).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(a[1]).zone());
    }

    static int find(Scenario s, String name) {
        for (int i = 0; i < s.g.cards.size(); i++) {
            if (s.g.name(i).equals(name)) {
                return i;
            }
        }
        return -1;
    }
}
