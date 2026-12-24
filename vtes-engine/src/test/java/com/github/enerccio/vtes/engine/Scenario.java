package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.scripts.CardScriptSources;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * The scenario DSL: set up a table in a few lines, run a script of answers, assert on the result.
 * <pre>
 * Scenario s = Scenario.table("Anna", "Bob");
 * int ayelech = s.ready("Anna", "Ayelech", 3);
 * s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
 * </pre>
 * Each step is {@code "<player>: <option>"}, matched against the labels of the options offered (exact, then a unique
 * substring, case-sensitive so [dom] and [DOM] differ, then case-insensitive). A question the next step does not
 * answer gets its pass option ("no block", "pass", "end the minion phase"); one without a pass option fails the run.
 * Once every step is used the run continues on passes and stops at the next phase-level question of the turn player
 * (the game is "settled"), or when the turn ends.
 */
final class Scenario {

    final Game g;
    /** Every question asked during the runs, in order. */
    final List<Question> asked = new ArrayList<>();

    private Scenario(Game g) {
        this.g = g;
    }

    /**
     * Test-only cards, for rules no scripted card can reach yet (ids above the VEKN range). A vampire with superior
     * Obeah, so Anesthetic Touch [obe]/[OBE] can be played: every real Obeah vampire has text needing triggers. An ally
     * with no text, for the rules about allies (the precons have none). An action card that targets any vampire (Secure
     * Haven: no scripted action targets another Methuselah's minion), and a grapple strike card (Bollix [pre]). A vampire with superior Obtenebration (Entombment: no scripted vampire
     * has it), and a Fortitude combat card costing 3 blood (Una's reduction with The Ankara Citadel's halving).
     */
    static final Map<String, String> TEST_CARDS = Map.of("library/999010-test-absolution.vtes",
            "card 999010 \"Test Absolution\" {\n"
            + "  traits {\n"
            + "    type: [MASTER]\n"
            + "    text: \"\"\"Put this card on a vampire. This vampire is not infernal.\"\"\"\n"
            + "  }\n"
            + "  target v: vampire\n"
            + "  effect { put_on(self, v) }\n"
            + "  static { not_infernal(bearer) }\n"
            + "}\n",
            "library/999004-test-hex.vtes",
            "card 999004 \"Test Hex\" {\n"
            + "  traits {\n"
            + "    type: [ACTION]\n"
            + "    text: \"\"\"+1 stealth action.\nBurn 1 blood from a vampire.\"\"\"\n"
            + "  }\n"
            + "  target v: vampire\n"
            + "  act other undirected { stealth(+1) }\n"
            + "  effect { burn_blood(v, 1) }\n"
            + "}\n",
            "library/999005-test-grapple.vtes",
            "card 999005 \"Test Grapple\" {\n"
            + "  traits {\n"
            + "    type: [COMBAT]\n"
            + "    text: \"\"\"Grapple.\nStrike: hand strike at +1 damage.\"\"\"\n"
            + "  }\n"
            + "  tags grapple\n"
            + "  strike { effect { hand_strike(bonus: 1) } }\n"
            + "}\n",
            "crypt/999003-test-bleeder.vtes",
            "card 999003 \"Test Bleeder\" {\n"
            + "  traits {\n"
            + "    type: [VAMPIRE]\n"
            + "    clan: Caitiff\n"
            + "    capacity: 4\n"
            + "    sect: Independent\n"
            + "    group: 4\n"
            + "    text: \"\"\"Independent: +3 bleed.\"\"\"\n"
            + "  }\n"
            + "  static { bleed(self, +3) }\n"
            + "}\n",
            "library/999006-test-blood-mage.vtes",
            "card 999006 \"Test Blood Mage\" {\n"
            + "  traits {\n"
            + "    type: [ALLY]\n"
            + "    pool_cost: 3\n"
            + "    blood_cost: 1\n"
            + "    life: 2\n"
            + "    strength: 0\n"
            + "    bleed: 1\n"
            + "    text: \"\"\"Mage wraith.\"\"\"\n"
            + "  }\n"
            + "  static { bleed(self, +0) }\n" // the kind is in the text, and text needs a rule
            + "}\n",
            "library/999002-test-ally.vtes",
            "card 999002 \"Test Ally\" {\n"
            + "  traits {\n"
            + "    type: [ALLY]\n"
            + "    life: 2\n"
            + "    strength: 1\n"
            + "    bleed: 1\n"
            + "    text: \"\"\n"
            + "  }\n"
            + "}\n",
            "crypt/999007-test-shadow.vtes",
            "card 999007 \"Test Shadow\" {\n"
            + "  traits {\n"
            + "    type: [VAMPIRE]\n"
            + "    clan: Lasombra\n"
            + "    capacity: 6\n"
            + "    disciplines: [OBT] [pot]\n"
            + "    sect: Sabbat\n"
            + "    group: 4\n"
            + "    text: \"\"\"Sabbat.\"\"\"\n"
            + "  }\n"
            + "}\n",
            "library/999008-test-endurance.vtes",
            "card 999008 \"Test Endurance\" {\n"
            + "  traits {\n"
            + "    type: [COMBAT]\n"
            + "    blood_cost: 3\n"
            + "    disciplines: [for]\n"
            + "    text: \"\"\"[for] Strike: dodge.\"\"\"\n"
            + "  }\n"
            + "  mode [for] { strike { effect { dodge() } } }\n"
            + "}\n",
            "library/999011-test-annul.vtes",
            "card 999011 \"Test Annul\" {\n"
            + "  traits {\n"
            + "    type: [COMBAT]\n"
            + "    text: \"\"\"Cancel a combat card as it is played by the opposing minion, and its cost is not paid.\"\"\"\n"
            + "  }\n"
            + "  tags cancel_as_played\n"
            + "  when as_played if played.played_by == opponent and played.card_type == Combat\n"
            + "  effect { cancel(played, cost_paid: false) }\n"
            + "}\n",
            "crypt/999001-test-obeah.vtes",
            "card 999001 \"Test Obeah\" {\n"
            + "  traits {\n"
            + "    type: [VAMPIRE]\n"
            + "    clan: Salubri\n"
            + "    capacity: 5\n"
            + "    disciplines: [aus] [OBE]\n"
            + "    sect: Independent\n"
            + "    group: 4\n"
            + "    text: \"\"\"Independent.\"\"\"\n"
            + "  }\n"
            + "}\n");

    static final CardRegistry REGISTRY = load();

    private static CardRegistry load() {
        Map<String, String> sources = new LinkedHashMap<>(CardScriptSources.load());
        sources.putAll(TEST_CARDS);
        CardScripts.Result r = CardScripts.compileCardFiles(sources, null);
        if (!r.ok()) {
            throw new IllegalStateException("the card scripts do not compile: " + r.errors());
        }
        return new CardRegistry(r.scripts());
    }

    static Scenario table(String... names) {
        return table(REGISTRY, names);
    }

    /** A table whose games know other cards too (custom ones); those are put on it by id, {@code g.newCard}. */
    static Scenario table(CardRegistry registry, String... names) {
        return new Scenario(Game.table(registry, Arrays.asList(names), 1));
    }

    int seat(String name) {
        for (PlayerState p : g.players) {
            if (p.name.equals(name)) {
                return p.seat;
            }
        }
        throw new IllegalArgumentException("no player " + name);
    }

    // ---- setup ----------------------------------------------------------------------------------------------------

    /** The script with that name; for an advanced vampire and its base, which share it, the base one. */
    static com.github.enerccio.vtes.dsl.ir.Ir.CardProgram byName(String name) {
        List<com.github.enerccio.vtes.dsl.ir.Ir.CardProgram> all = REGISTRY.cards().stream().filter(p -> p.name().equals(name)).toList();
        if (all.size() > 1) {
            List<com.github.enerccio.vtes.dsl.ir.Ir.CardProgram> base = all.stream().filter(p -> !p.traits().advanced()).toList();
            if (base.size() == 1) {
                return base.getFirst();
            }
        }
        return REGISTRY.byName(name);
    }

    int card(String player, String card, Zone zone) {
        return g.newCard(byName(card).id(), seat(player), zone);
    }

    /** A card the player put on {@code host} (equipment, a master card played on a minion). */
    int on(String player, String card, int host) {
        int iid = card(player, card, Zone.SET_ASIDE);
        g.putOn(iid, host);
        return iid;
    }

    int ready(String player, String card, int blood) {
        int iid = card(player, card, Zone.READY);
        g.card(iid).counters = blood;
        return iid;
    }

    int torpor(String player, String card, int blood) {
        int iid = card(player, card, Zone.TORPOR);
        g.card(iid).counters = blood;
        return iid;
    }

    int uncontrolled(String player, String card, int blood) {
        int iid = card(player, card, Zone.UNCONTROLLED);
        g.card(iid).counters = blood;
        return iid;
    }

    Scenario hand(String player, String... cards) {
        for (String c : cards) {
            card(player, c, Zone.HAND);
        }
        return this;
    }

    /** Top card first. */
    Scenario library(String player, String... cards) {
        for (String c : cards) {
            card(player, c, Zone.LIBRARY);
        }
        return this;
    }

    Scenario crypt(String player, String... cards) {
        for (String c : cards) {
            card(player, c, Zone.CRYPT);
        }
        return this;
    }

    Scenario pool(String player, int pool) {
        g.player(seat(player)).pool = pool;
        return this;
    }

    Scenario edge(String player) {
        g.edge = seat(player);
        return this;
    }

    /** Starts the player's turn at the phase, as the game's turn {@code turnNumber} (default 4: full transfers). */
    Scenario turn(String player, Phase phase, int turnNumber) {
        g.turnNumber = turnNumber;
        g.turnLimit(turnNumber);
        g.beginTurn(seat(player), phase);
        return this;
    }

    Scenario turn(String player, Phase phase) {
        return turn(player, phase, 4);
    }

    // ---- running --------------------------------------------------------------------------------------------------

    private record Step(int seat, String text) {
    }

    Scenario run(String... steps) {
        Deque<Step> queue = new ArrayDeque<>();
        for (String s : steps) {
            int colon = s.indexOf(':');
            queue.add(new Step(seat(s.substring(0, colon).trim()), s.substring(colon + 1).trim()));
        }
        for (int guard = 0; guard < 2000; guard++) {
            Question q = g.next();
            if (q == null) {
                if (!queue.isEmpty()) {
                    StringBuilder qs = new StringBuilder();
                    for (Question a : asked.subList(Math.max(0, asked.size() - 12), asked.size())) {
                        qs.append(g.seatName(a.seat())).append(' ').append(a.kind()).append(": ")
                                .append(a.options().stream().map(Question.Option::label).toList()).append('\n');
                    }
                    fail("the game stopped with steps left: " + queue + "\nlog:\n" + String.join("\n", g.log)
                            + "\nlast questions:\n" + qs);
                }
                return this;
            }
            Step step = queue.peek();
            if (step != null && step.seat == q.seat()) {
                Question.Option o = match(q, step.text);
                if (o != null) {
                    asked.add(q);
                    queue.pop();
                    g.answer(o.id());
                    continue;
                }
            }
            if (step == null && q.main()) {
                return this;
            }
            Question.Option pass = q.options().stream().filter(Question.Option::pass).findFirst().orElse(null);
            if (pass == null) {
                if (step == null) {
                    return this;
                }
                fail("no option matches \"" + step.text + "\" for " + g.seatName(step.seat) + ", and this has no pass:\n" + q);
            }
            asked.add(q);
            g.answer(pass.id());
        }
        fail("the run did not settle; steps left: " + queue);
        return this;
    }

    /** Passes every question until one matches the step, answers it, and stops there (its effect not yet run). */
    Scenario until(String step) {
        int colon = step.indexOf(':');
        int seat = seat(step.substring(0, colon).trim());
        String text = step.substring(colon + 1).trim();
        for (int guard = 0; guard < 2000; guard++) {
            Question q = g.next();
            if (q == null) {
                fail("the game stopped before \"" + step + "\"\nlog:\n" + String.join("\n", g.log));
            }
            Question.Option o = q.seat() == seat ? match(q, text) : null;
            asked.add(q);
            if (o != null) {
                g.answer(o.id());
                return this;
            }
            Question.Option pass = q.options().stream().filter(Question.Option::pass).findFirst().orElse(null);
            if (pass == null) {
                fail("no option matches \"" + step + "\", and this has no pass:\n" + q);
            }
            g.answer(pass.id());
        }
        fail("\"" + step + "\" never came");
        return this;
    }

    /** Answers the pending question with one step, nothing automatic before or after. */
    Scenario answer(String step) {
        int colon = step.indexOf(':');
        int seat = seat(step.substring(0, colon).trim());
        Question q = g.next();
        if (q == null || q.seat() != seat) {
            fail("expected a question for " + g.seatName(seat) + ", got " + q);
        }
        Question.Option o = match(q, step.substring(colon + 1).trim());
        if (o == null) {
            fail("no option matches \"" + step + "\":\n" + q);
        }
        asked.add(q);
        g.answer(o.id());
        return this;
    }

    private static Question.Option match(Question q, String text) {
        for (Question.Option o : q.options()) {
            if (o.label().equals(text) || o.id().equals(text)) {
                return o;
            }
        }
        List<Question.Option> found = q.options().stream().filter(o -> o.label().contains(text)).toList();
        if (found.isEmpty()) {
            String lower = text.toLowerCase();
            found = q.options().stream().filter(o -> o.label().toLowerCase().contains(lower)).toList();
        }
        if (found.size() > 1) {
            fail("\"" + text + "\" is ambiguous:\n" + q);
        }
        return found.isEmpty() ? null : found.getFirst();
    }

    /** The question the game is waiting on, or null. */
    Question pending() {
        return g.next();
    }

    List<String> labels() {
        Question q = pending();
        return q == null ? List.of() : q.options().stream().map(Question.Option::label).toList();
    }

    /** Questions asked of a player, by kind. */
    List<Question> asked(String player, String kind) {
        int seat = seat(player);
        return asked.stream().filter(q -> q.seat() == seat && (kind == null || q.kind().equals(kind))).toList();
    }

    // ---- reading --------------------------------------------------------------------------------------------------

    int pool(String player) {
        return g.player(seat(player)).pool;
    }

    Vp vp(String player) {
        return g.player(seat(player)).vp;
    }

    boolean ousted(String player) {
        return g.player(seat(player)).ousted;
    }

    String edge() {
        return g.edge < 0 ? null : g.seatName(g.edge);
    }

    CardInstance c(int iid) {
        return g.card(iid);
    }

    /** Several Methuselahs burn pool at once, as a card's "each Methuselah burns" does (ENGINE-CONV-008). */
    Scenario burnPool(Object... playerAmountPairs) {
        Map<Integer, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < playerAmountPairs.length; i += 2) {
            m.put(seat((String) playerAmountPairs[i]), (Integer) playerAmountPairs[i + 1]);
        }
        g.burnPool(m);
        return this;
    }
}
