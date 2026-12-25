package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.vtes.app.drafts.DraftSheet.Seat;
import com.github.enerccio.vtes.app.replay.Bot;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * A draft of several people before it begins: what is to be opened, and who has sat down. No booster is opened yet.
 *
 * @param product the id of the product
 * @param opened  what it is called
 * @param each    how many boosters each opens
 * @param places  the seats for people, the host's among them
 * @param people  who sits on them, the host first
 * @param others  the computer players
 * @param rest    who gets the seats for people that are still free when it begins
 * @param away    the ids of those the host has taken off: they can't sit down again with this link
 */
record DraftPlan(String product, String opened, int each, int seconds, boolean effects, int places, List<Seat> people, List<Seat> others, Bot rest, Set<Long> away) {

    DraftPlan {
        people = List.copyOf(people);
        others = List.copyOf(others);
        away = new TreeSet<>(away);
    }

    int players() {
        return places + others.size();
    }

    boolean sits(Long user) {
        return people.stream().anyMatch(p -> p.user().equals(user));
    }

    DraftPlan with(String name, Long user) {
        List<Seat> all = new ArrayList<>(people);
        all.add(new Seat(name, user, null, null));
        return new DraftPlan(product, opened, each, seconds, effects, places, all, others, rest, away);
    }

    /** @param off by the host */
    DraftPlan without(Long user, boolean off) {
        Set<Long> gone = new TreeSet<>(away);
        if (off) {
            gone.add(user);
        }
        return new DraftPlan(product, opened, each, seconds, effects, places, people.stream().filter(p -> !p.user().equals(user)).toList(), others, rest, gone);
    }

    /** With a new link everybody can sit down who has it. */
    DraftPlan forgiven() {
        return new DraftPlan(product, opened, each, seconds, effects, places, people, others, rest, Set.of());
    }
}
