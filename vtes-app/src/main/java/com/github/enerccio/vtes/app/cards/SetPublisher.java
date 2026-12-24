package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.cards.CustomCardService.Own;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Publishes the cards of a set, each by itself: one that can't be published doesn't hold up the others. */
public class SetPublisher {

    /** A card that can't be published, and why, for people. */
    public record Held(Own card, List<String> why) {
    }

    /**
     * What publishing a set would do.
     *
     * @param ready      drafts that differ from their last version and can be published
     * @param renumbered the last version is as the draft, but its picture shows another number or symbol than the set gives the card now
     * @param held       drafts that can't be published
     * @param published  cards whose last version is as it should be
     */
    public record Plan(List<Own> ready, List<Own> renumbered, List<Held> held, int published) {
    }

    /** What came of it. */
    public record Result(int published, List<Held> held) {
    }

    private final CustomSetService sets;
    private final CustomCardService cards;

    public SetPublisher(CustomSetService sets, CustomCardService cards) {
        this.sets = sets;
        this.cards = cards;
    }

    /** @param done told how many cards have been looked at */
    public Plan plan(String set, IntConsumer done) throws Exception {
        List<Own> ready = new ArrayList<>();
        List<Own> renumbered = new ArrayList<>();
        List<Held> held = new ArrayList<>();
        int published = 0;
        int n = 0;
        for (Own o : sets.cards(set)) {
            if (o.changed()) {
                List<String> why = cards.obstacles(o.card().getUuid());
                if (why.isEmpty()) {
                    ready.add(o);
                } else {
                    held.add(new Held(o, why));
                }
            } else if (o.renumbered()) {
                renumbered.add(o);
            } else {
                published++;
            }
            done.accept(++n);
        }
        return new Plan(List.copyOf(ready), List.copyOf(renumbered), List.copyOf(held), published);
    }

    /** Publishes these cards of the current user one after another until it is told to stop. */
    public Result publish(Collection<Own> which, String label, BooleanSupplier stop, IntConsumer done) {
        List<Held> held = new ArrayList<>();
        int n = 0;
        for (Own o : which) {
            if (stop.getAsBoolean()) {
                break;
            }
            try {
                cards.publish(o.card().getUuid(), label);
            } catch (Exception e) {
                held.add(new Held(o, List.of(String.valueOf(e.getMessage()))));
            }
            done.accept(++n);
        }
        return new Result(n - held.size(), List.copyOf(held));
    }
}
