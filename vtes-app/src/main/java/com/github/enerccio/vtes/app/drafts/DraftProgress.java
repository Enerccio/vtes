package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.vtes.engine.Deck;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * How far a draft is.
 *
 * @param picks by seat, the cards it took in their order
 * @param decks by seat, null for one that has none yet
 * @param open  everybody's picks may be looked at
 * @param games the uuids of the tournaments, or single games, that its decks have played, the first one first
 */
public record DraftProgress(List<List<Integer>> picks, List<Deck> decks, boolean open, List<String> games) {

    public DraftProgress {
        picks = picks.stream().map(List::copyOf).toList();
        decks = Collections.unmodifiableList(new ArrayList<>(decks));
        games = List.copyOf(games);
    }

    static DraftProgress none(int seats) {
        return new DraftProgress(Collections.nCopies(seats, List.of()), Collections.nCopies(seats, null), false, List.of());
    }
}
