package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.catalog.Catalog;

import java.util.ArrayList;
import java.util.List;

/**
 * Transfers (Rulebook pp. 35-36): 4 each influence phase, but 1, 2 and 3 in the first three turns of the game. 1
 * transfer moves 1 pool to a vampire in your uncontrolled region; 2 move 1 blood from it back to your pool; 4 and 1
 * pool move a crypt card to the uncontrolled region. At any time a vampire with blood at least equal to its capacity
 * can move to the ready region, unlocked; the excess drains. You cannot voluntarily contest your own unique card
 * (p. 17), so a second copy of a vampire you control cannot be moved. Each Sabbat vampire not following a path can burn
 * 1 blood to follow one (VEKN rulebook 1.1, 6 Vampire Sects).
 */
final class InfluencePhase extends Task {

    private boolean finished;

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        PlayerState p = g.player(seat);
        // the transfers were set as the phase started (TurnTask)
        if (finished || p.ousted) {
            p.transfers = 0;
            return p.ousted ? DONE : end(g);
        }
        List<Question.Option> options = new ArrayList<>();
        for (int v : p.zone(Zone.UNCONTROLLED)) {
            String n = g.name(v);
            CardInstance c = g.card(v);
            // "no transfers can be used to move blood to or from that card" (Brainwash); other moves still can (LSJ 20010211)
            if (c.attached.stream().anyMatch(x -> g.program(x).tags().contains("no_transfers"))
                    || Statics.of(g, "no_uncontrolled_transfers").stream().anyMatch(e -> e.player() == p.seat)) {
                continue;
            }
            if (p.transfers >= 1 && p.pool >= 1) {
                options.add(Question.Option.of("transfer:" + v, "move 1 pool to " + n));
            }
            if (p.transfers >= 2 && c.counters >= 1) {
                options.add(Question.Option.of("withdraw:" + v, "move 1 blood from " + n + " to your pool"));
            }
            // a second copy burns the first instead of contesting it (Jimmy Dunn): it may come in (RTR 20180303)
            if ((g.isVampire(v) || g.isImbued(v)) && c.counters >= g.capacity(v) && (!controlsSameName(g, seat, n)
                    || g.program(v).modes().stream().flatMap(m -> m.statics().stream()).anyMatch(st -> Prims.contains(st.body(), "burned_instead_of_contest")))
                    && p.pool >= surcharge(g)) {
                options.add(Question.Option.of("ready:" + v, "move " + n + " to the ready region"));
            }
        }
        // "each of your Sabbat vampires not following a Path can burn 1 blood to follow a Sabbat Path"
        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
            for (int v : p.zone(z)) {
                if (g.isVampire(v) && "Sabbat".equals(g.sect(v)) && g.path(v) == null && g.card(v).counters >= 1) {
                    for (int i = 0; i < Catalog.PATHS.size(); i++) {
                        options.add(Question.Option.of("path:" + v + ":" + i,
                                g.name(v) + " burns 1 blood to follow the Path of " + Catalog.PATHS.get(i)));
                    }
                }
            }
        }
        // merging advanced vampires: 4 transfers and 1 pool to move the other version from your uncontrolled region onto
        // the one you control (Rulebook p. 36)
        if (p.transfers >= 4 && p.pool >= 1) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                for (int v : p.zone(z)) {
                    for (int u : p.zone(Zone.UNCONTROLLED)) {
                        if (g.mergesWith(v, u)) {
                            options.add(Question.Option.of("merge:" + u + ":" + v, "merge " + g.name(u) + " with " + g.name(v)));
                        }
                    }
                }
            }
        }
        if (p.transfers >= 4 && p.pool >= 1 && !p.zone(Zone.CRYPT).isEmpty()) {
            options.add(Question.Option.of("crypt", "move a crypt card to your uncontrolled region"));
        }
        options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
        // out-of-turn master cards "only usable during your influence phase" (Hanging Fermata)
        options.addAll(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.INFLUENCE)));
        if (options.isEmpty()) {
            finished = true;
            return AGAIN;
        }
        options.add(Question.Option.pass("end the influence phase"));
        return ask(new Question(seat, "influence", "Influence phase: " + p.transfers + " transfers left", options, true));
    }

    private static boolean controlsSameName(Game g, int seat, String name) {
        for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.INCAPACITATED)) {
            for (int iid : g.player(seat).zone(z)) {
                if (g.name(iid).equals(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        PlayerState p = g.player(q.seat());
        String[] parts = chosen.id().split(":");
        switch (parts[0]) {
            case "pass" -> finished = true;
            case "path" -> {
                int v = Integer.parseInt(parts[1]);
                String path = Catalog.PATHS.get(Integer.parseInt(parts[2]));
                g.card(v).counters -= 1;
                g.card(v).path = path;
                g.log(g.name(v) + " burns 1 blood to follow the Path of " + path);
            }
            case "use" -> g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            case "play" -> g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
            case "transfer" -> {
                int v = Integer.parseInt(parts[1]);
                p.transfers -= 1;
                g.card(v).counters += 1;
                g.burnPool(q.seat(), 1);
            }
            case "withdraw" -> {
                int v = Integer.parseInt(parts[1]);
                p.transfers -= 2;
                g.card(v).counters -= 1;
                g.gainPool(q.seat(), 1);
            }
            case "merge" -> {
                p.transfers -= 4;
                g.burnPool(q.seat(), 1, "merging " + g.name(Integer.parseInt(parts[2])));
                g.merge(Integer.parseInt(parts[2]), Integer.parseInt(parts[1]));
            }
            case "crypt" -> {
                p.transfers -= 4;
                g.drawCrypt(q.seat());
                g.burnPool(q.seat(), 1);
            }
            case "ready" -> {
                int v = Integer.parseInt(parts[1]);
                // "when any Methuselah moves a vampire from uncontrolled to controlled, he or she burns 1 additional
                // pool" (Masquerade Enforcement)
                if (surcharge(g) > 0) {
                    g.burnPool(q.seat(), surcharge(g));
                }
                // "Scarce: ... they must burn 3 pool for each vampire of the same clan they already control" (Rulebook,
                // glossary), counted before it comes in, by the clans the controlled vampires have now (LSJ 20011015)
                if (g.program(v).tags().contains("scarce")) {
                    List<String> clans = g.clans(v);
                    int same = 0;
                    for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                        for (int o : p.zone(z)) {
                            if (g.isVampire(o) && g.clans(o).stream().anyMatch(clans::contains)) {
                                same++;
                            }
                        }
                    }
                    if (same > 0) {
                        g.burnPool(q.seat(), 3 * same, g.name(v) + " is scarce");
                    }
                    g.card(v).scarcePaid = 3 * same;
                }
                g.enterReady(v, q.seat());
                g.card(v).influencedTurn = g.turnNumber;
                g.gainBlood(v, 0);
                g.log(p.name + " influences " + g.name(v));
                // "only usable after you move a Giovanni from your uncontrolled region to your ready region during your
                // influence phase" (Proxy Kissed)
                g.influenced = v;
                boolean any = SoloWindow.any(g, q.seat(), CardPlays.Window.INFLUENCED);
                g.influenced = -1;
                if (any) {
                    g.push(new InfluencedWindow(q.seat(), v));
                }
            }
            default -> throw new IllegalStateException(chosen.id());
        }
    }

    private boolean others;

    /** The turn player is done: the others may use the phase's effects (OthersInPhase), then the phase ends. */
    private Step end(Game g) {
        if (!others) {
            others = true;
            g.push(new OthersInPhase());
            return AGAIN;
        }
        // "burn this card during your influence phase" (Choir): as the phase ends, after Hanging Fermata (ENGINE-CONV-037)
        g.raise("influence_phase_ends", g.turnPlayer, -1, java.util.Map.of());
        return DONE;
    }

    /** The additional pool burned to move a vampire from the uncontrolled region to the ready region. */
    static int surcharge(Game g) {
        return Statics.of(g, "influence_surcharge").stream().mapToInt(Statics.Effect::amount).sum();
    }
}
