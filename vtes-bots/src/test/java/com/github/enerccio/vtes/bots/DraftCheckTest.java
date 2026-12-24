package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Every card with a draft effect at the test table, in a game with draft effects: each of its draft modes is offered and does something. */
class DraftCheckTest {

    /** What the test table lacks: Aye and Orun, a vampire in torpor who acts, cards in the crypt or the uncontrolled region, a vampire that has bled. DraftEffectsGameTest and DraftOwnEffectsTest have them. */
    private static final java.util.Set<String> ELSEWHERE = java.util.Set.of("Dusk Work", "Neebi", "Supernatural Resistance", "Unholy Radiance", "Forger's Hammer", "Great Symposium", "Recruiting Party",
            "Recure of the Homeland", "Shroud of Night", "Community Justice");

    @Test
    void everyDraftModeCanBePlayed() {
        CardRegistry draft = BotGamesTest.REGISTRY.withDraft();
        List<Ir.CardProgram> cards = draft.cards().stream().filter(Ir.CardProgram::drafted).toList();
        String only = System.getProperty("check.card");
        TreeMap<Integer, String> wrong = new TreeMap<>();
        cards.parallelStream().filter(p -> only == null && !ELSEWHERE.contains(p.name()) || only != null && only.equals("" + p.id())).forEach(p -> {
            CardCheck.Report r = CardCheck.run(draft, p.id(), 120_000);
            List<String> not = r.missing().stream().filter(m -> m.contains("draft") || !r.offered()).toList();
            List<CardCheck.Use> uses = r.uses().stream().filter(u -> u.what().contains("draft")).toList();
            if (r.stopped() != null || r.cut() || !not.isEmpty() || uses.size() < p.modes().size() - p.ownModes()) {
                String all = p.id() + " " + p.name() + ": " + (r.stopped() == null ? "" : r.stopped()) + not + uses.stream().map(CardCheck.Use::what).collect(Collectors.toList());
                synchronized (wrong) {
                    wrong.put(p.id(), all);
                }
            } else if (only != null) {
                System.out.println(r);
            }
        });
        assertEquals("", String.join("\n", wrong.values()));
    }
}
