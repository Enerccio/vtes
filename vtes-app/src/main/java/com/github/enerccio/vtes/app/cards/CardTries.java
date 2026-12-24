package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.Replay;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.TableSnapshot;
import com.github.enerccio.vtes.bots.CardCheck;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.GameStopped;
import com.github.enerccio.vtes.engine.Zone;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Tries a custom card as it is written now, published or not: at the test table of {@link CardCheck}, and in a game. For a game a few cards of a
 * bundled deck that suits it are replaced by it, and the deal is one in which it is in the first player's opening hand, or uncontrolled region.
 */
public class CardTries {

    private static final long CHECK = 20_000;
    private static final int SEATS = 4;
    private static final int TURNS = 40;
    private static final int DEALS = 8;
    private static final int LIBRARY = 6;
    private static final int CRYPT = 4;
    /** Seeds looked at for a deal that has the card in the right place. */
    private static final int SEEDS = 500;

    /**
     * A table with the card in the first player's deck.
     *
     * @param note what is to know of the deck
     */
    public record Table(CardRegistry registry, Ir.CardProgram card, List<Deck> decks, long seed, String note) {
    }

    /**
     * A game of bots with the card.
     *
     * @param step where the card first matters, 0 when it never does
     * @param used the card was played or came into play
     * @param note what is to know of the game
     */
    public record Shown(Table table, Replay replay, int step, boolean used, String note) {
    }

    /** What the player with the card is called: not after the card, whose name in the log says that it is used. */
    private static final String SEAT = "Your deck";

    private final CustomCardService service;
    private final CustomCards cards;
    private final ReplayService replays;

    public CardTries(CustomCardService service, CustomCards cards, ReplayService replays) {
        this.service = service;
        this.cards = cards;
        this.replays = replays;
    }

    private CardLibrary library() {
        return replays.library();
    }

    /**
     * The draft of a card of the current user, compiled.
     *
     * @throws IllegalArgumentException when it has errors or is not theirs, with the reason for people
     */
    public Ir.CardProgram draft(String uuid) throws Exception {
        CustomCardService.Own own = service.own(uuid);
        if (own == null) {
            throw new IllegalArgumentException("The card is not there any more, or it is not yours.");
        }
        CardScripts.Result r = CardScripts.compileCustom(own.card().getNumber(), own.card().getDraft(), null);
        if (!r.ok()) {
            throw new IllegalArgumentException("The script has an error in line " + r.errors().getFirst().pos().line() + ": " + r.errors().getFirst().message());
        }
        return r.scripts().cards().getFirst();
    }

    /** What the card does at the test table; takes a second or two, and twenty at most. */
    public CardCheck.Report check(Ir.CardProgram card) {
        return check(card, CHECK);
    }

    /** @param millis how long it may take, twenty seconds at most */
    public CardCheck.Report check(Ir.CardProgram card, long millis) {
        return CardCheck.run(cards.with(List.of(card)), card.id(), Math.min(CHECK, millis));
    }

    /** A table where the card is at hand from the start. */
    public Table table(Ir.CardProgram card, long from) {
        CardRegistry registry = cards.with(List.of(card));
        List<Deck> all = library().decks().stream().filter(d -> d.playable() && CardLibrary.precon(d.name())).map(DeckOption::deck).toList();
        if (all.isEmpty()) {
            all = library().decks().stream().filter(DeckOption::playable).map(DeckOption::deck).toList();
        }
        if (all.isEmpty()) {
            throw new IllegalStateException("There is no deck to try it in.");
        }
        Deck best = Collections.max(all, Comparator.comparingInt(d -> fits(card, d, registry)));
        String note = fits(card, best, registry) == 0 ? "No bundled deck has a vampire that could use it: it is in " + best.name() + "." : null;
        List<Deck> decks = new ArrayList<>();
        decks.add(with(card, best, registry));
        // the other seats: decks far from each other in the list, so that they differ
        for (int i = 1; decks.size() < SEATS; i++) {
            decks.add(all.get((all.indexOf(best) + i * Math.max(1, all.size() / SEATS)) % all.size()));
        }
        for (long seed = from; seed < from + SEEDS; seed++) {
            Game g = Game.start(registry, decks, seed);
            Zone where = card.traits().crypt() ? Zone.UNCONTROLLED : Zone.HAND;
            try {
                g.next();
            } catch (GameStopped e) {
                return new Table(registry, card, decks, seed, note); // the game shows why
            }
            if (g.player(0).cards(where).stream().anyMatch(c -> g.card(c).cardId() == card.id())) {
                return new Table(registry, card, decks, seed, note);
            }
        }
        throw new IllegalStateException("No deal was found with the card at hand.");
    }

    /** How many cards of the deck go with the card: vampires that can play it, or the cards a vampire can play. */
    private static int fits(Ir.CardProgram card, Deck deck, CardRegistry registry) {
        Ir.Traits t = card.traits();
        if (t.crypt()) {
            Set<Object> has = new HashSet<>();
            t.disciplines().forEach(g -> g.forEach(l -> has.add(l.discipline())));
            int n = 0;
            for (int id : deck.library()) {
                Ir.Traits x = registry.get(id).traits();
                n += x.disciplines().stream().flatMap(List::stream).anyMatch(l -> has.contains(l.discipline())) ? 1 : 0;
            }
            for (int id : deck.crypt()) {
                n += registry.get(id).traits().clans().equals(t.clans()) ? 5 : 0;
            }
            return n;
        }
        int n = 0;
        for (int id : deck.crypt()) {
            Ir.Traits x = registry.get(id).traits();
            boolean clan = t.clans().isEmpty() || t.clans().stream().anyMatch(x.clans()::contains);
            List<DisciplineLevel> has = x.disciplines().stream().flatMap(List::stream).toList();
            if (clan && (t.disciplines().isEmpty() || t.disciplines().stream().anyMatch(g -> g.stream().allMatch(l -> has.stream().anyMatch(h -> h.discipline() == l.discipline()))))) {
                n++;
            }
        }
        return n;
    }

    /** The deck with some copies of the card in the place of its cards most like it. */
    private static Deck with(Ir.CardProgram card, Deck deck, CardRegistry registry) {
        boolean crypt = card.traits().crypt();
        List<Integer> of = new ArrayList<>(crypt ? deck.crypt() : deck.library());
        Comparator<Integer> like;
        if (crypt) {
            int capacity = card.traits().capacity() == null ? 5 : card.traits().capacity();
            like = Comparator.comparingInt(id -> registry.get(id).traits().capacity() == null ? 20 : Math.abs(registry.get(id).traits().capacity() - capacity));
        } else {
            Set<CardType> types = Set.copyOf(card.traits().types());
            like = Comparator.comparingInt(id -> registry.get(id).traits().types().stream().anyMatch(types::contains) ? 0 : 1);
        }
        of.stream().sorted(like).limit(crypt ? CRYPT : LIBRARY).toList().forEach(id -> of.set(of.indexOf(id), card.id()));
        return new Deck(SEAT, crypt ? of : deck.crypt(), crypt ? deck.library() : of);
    }

    /**
     * A game of bots in which the card is used, or the last of a few in which it never was.
     *
     * @param from the first deal's seed
     * @param stop asked between the games: true gives up, with null
     */
    public Shown watch(Ir.CardProgram card, long from, BooleanSupplier stop) {
        Table t = null;
        Replay last = null;
        for (int deal = 0; deal < DEALS; deal++) {
            if (stop.getAsBoolean()) {
                return null;
            }
            t = table(card, t == null ? from : t.seed() + 1);
            last = replays.play(t.registry(), t.decks(), Collections.nCopies(SEATS, Bot.RULES), t.seed(), TURNS);
            boolean stopped = last.result().startsWith(ReplayService.STOPPED);
            int step = stopped ? last.steps().size() - 1 : matters(card, last);
            if (step > 0 || stopped) {
                return new Shown(t, last, step, true, t.note());
            }
        }
        return new Shown(t, last, 0, false, (t.note() == null ? "" : t.note() + " ") + "The bots never " + (card.traits().crypt() ? "brought it into play" : "played it") + " in " + DEALS
                + " games, though they had it from the start. This is the last of them.");
    }

    /** The first step in which the card is played or comes into play. */
    private static int matters(Ir.CardProgram card, Replay r) {
        for (int i = 1; i < r.steps().size(); i++) {
            Replay.Step s = r.steps().get(i);
            if (card.traits().crypt()) {
                if (s.table().seats().stream().flatMap(x -> x.ready().stream()).map(TableSnapshot.Card::cardId).anyMatch(id -> id == card.id())) {
                    return i;
                }
            } else if (r.log().subList(s.logFrom(), s.logTo()).stream().anyMatch(l -> l.replace(SEAT, "").contains(card.name()) && !l.contains(" discards "))) {
                return i;
            }
        }
        return 0;
    }
}
