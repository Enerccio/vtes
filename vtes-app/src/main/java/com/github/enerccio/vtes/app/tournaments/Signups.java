package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.Tokens;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.tables.TableService;
import com.github.enerccio.vtes.app.tables.TableSheet.Hand;
import com.github.enerccio.vtes.app.tournaments.Signup.Computer;
import com.github.enerccio.vtes.app.tournaments.Signup.Guest;
import com.github.enerccio.vtes.app.tournaments.StoredTournament.State;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Entry;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.Seatings;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The people of a tournament come together: its host sets it up ({@link #open}) and gives the others the link; they take part ({@link #join}), each with a deck of their own ({@link #choose}), of
 * which the others are told only that it is chosen; and the host begins ({@link #begin}). From then on it is one of the {@link Tournaments}.
 * <p>
 * Every method asks whether the current user takes part, and for the host's part whether they are the host. Who shows such a tournament is told of changes by {@link Tournaments#listen}.
 */
public class Signups {

    static final String NO_LINK = "The link is not good any more: it was withdrawn, or the tournament has begun.";
    static final String HOSTS = "Only the host of the tournament can do that.";
    static final String BEGUN = "The tournament has begun.";
    /** The most that a user has made and not begun. */
    static final int MOST_OPEN = 5;

    /**
     * What a new one is; the current user takes part.
     *
     * @param deck   the user's, null when they choose it later
     * @param places the seats for people, the user's among them
     * @param others the computer players
     */
    public record Request(String name, String deck, int places, List<Entry> others, int rounds, int limit, boolean draft, Times times) {
    }

    /**
     * A person in it.
     *
     * @param user   for the host to take them off
     * @param chosen they have chosen a deck
     */
    public record Person(Long user, String name, boolean you, boolean host, boolean chosen) {
    }

    /**
     * One that has not begun.
     *
     * @param host   the login of the host
     * @param yours  the current user is it
     * @param sits   the current user takes part
     * @param others the names of the computer players, and for the host those of their decks behind them
     * @param deck   what the current user's deck is called, null for none yet
     * @param sizes  with how many players it can begin now
     * @param models the names of the computer players that are played by a model
     * @param token  of the link, for the host alone; null when there is none
     */
    public record Gathering(String uuid, String name, String host, boolean yours, boolean sits, int places, List<Person> people, List<String> others, String deck, int rounds, int limit, boolean draft,
                            Times times, List<Integer> sizes, List<String> models, String token) {
        public boolean free() {
            return people.size() < places;
        }
    }

    private final TournamentService service;
    private final Tournaments tournaments;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private CardLibrary library;

    @Autowired
    private CustomCards customs;

    @Autowired
    private PlayerService players;

    @Autowired
    private TableService users;

    @Autowired
    private User user;

    public Signups(TournamentService service, Tournaments tournaments) {
        this.service = service;
        this.tournaments = tournaments;
    }

    /**
     * Makes one with the current user as its host, and a link to it.
     *
     * @return its uuid
     * @throws IllegalArgumentException saying why it can't be played
     */
    public String open(Request r) throws Exception {
        if (service.own().stream().filter(t -> t.getState() == State.GATHERING && t.getOwner().getId().equals(user.getId())).count() >= MOST_OPEN) {
            throw new IllegalArgumentException("You have " + MOST_OPEN + " tournaments that have not begun: begin or delete one first.");
        }
        if (r.places < 2) {
            throw new IllegalArgumentException("Leave a seat to another person.");
        }
        if (r.limit < Tournaments.LEAST_LIMIT || r.limit > Tournaments.MOST_LIMIT) {
            throw new IllegalArgumentException("A game ends after " + Tournaments.LEAST_LIMIT + " to " + Tournaments.MOST_LIMIT + " rounds of its table.");
        }
        times(r.times);
        new Event.Plan(r.places + r.others.size(), r.rounds, r.limit, 1); // or it says why not
        if (r.rounds < Event.LEAST_ROUNDS) {
            throw new IllegalArgumentException("A tournament has " + Event.LEAST_ROUNDS + " to " + Event.MOST_ROUNDS + " rounds.");
        }
        List<DeckOption> decks = shelf.options();
        List<Computer> others = new ArrayList<>();
        Set<String> sitting = new HashSet<>();
        for (Entry e : r.others) {
            ComputerPlayer p = e.named() == null ? null : players.visible(e.named());
            if (e.named() != null && p == null) {
                throw new IllegalArgumentException("A computer player is not there any more, or not shared with you.");
            }
            if (p != null && !sitting.add(p.getUuid())) {
                throw new IllegalArgumentException(p.getName() + " can take part once only.");
            }
            if (p == null && (e.bot() == null || e.bot().model())) {
                throw new IllegalArgumentException(e.bot() == null ? "You take part once only." : "A model takes part as a computer player with a name.");
            }
            if (e.deck() == null) {
                throw new IllegalArgumentException("Choose a deck for every computer player.");
            }
            others.add(new Computer(p == null ? null : p.getName(), p == null ? e.bot() : p.getBot(), p == null ? null : p.getUuid(), Hand.of(shelf, decks, e.deck())));
        }
        Signup s = new Signup(r.rounds, r.limit, r.draft, r.times, r.places, List.of(new Guest(user.getLogin(), user.getId(), r.deck == null ? null : Hand.of(shelf, decks, r.deck))), others, Set.of());
        tournaments.models(sheet(s, r.places + r.others.size(), 1), Set.of(), new AI[1]); // whether the host may let them play
        return service.gather(r.name, s, Tokens.make()).getUuid();
    }

    /** @throws IllegalArgumentException when nobody would have to go on with these */
    public static void times(Times t) {
        if (t.rest() < 1000 || t.rest() > 20_000 || t.decision() < 10_000 || t.decision() > 600_000 || t.reserve() < 0 || t.reserve() > 7_200_000) {
            throw new IllegalArgumentException("In a tournament every decision has a time limit.");
        }
    }

    private Gathering gathering(StoredTournament t) {
        Signup s = t.signup();
        Long me = user.getId();
        boolean yours = t.getOwner().getId().equals(me);
        Guest mine = s.guest(me);
        List<Integer> sizes = IntStream.rangeClosed(Seatings.LEAST, s.most()).filter(n -> Seatings.players(n) == n && n >= s.people().size() + s.others().size()).boxed().toList();
        return new Gathering(t.getUuid(), t.getName(), t.getOwner().getLogin(), yours, mine != null, s.places(),
                s.people().stream().map(p -> new Person(p.user(), p.name(), p.user().equals(me), p.user().equals(t.getOwner().getId()), p.deck() != null)).toList(),
                s.others().stream().map(c -> (c.name() == null ? c.bot().label() : c.name()) + (yours ? " with " + c.deck().name() : "")).toList(), mine == null || mine.deck() == null ? null : mine.deck().name(),
                s.rounds(), s.limit(), s.draft(), s.times(), sizes, s.others().stream().filter(c -> c.bot().model()).map(Computer::name).toList(), yours ? t.getToken() : null);
    }

    /** One the current user takes part in, before it begins; null when it has, or is not there. */
    public Gathering gathering(String uuid) throws Exception {
        StoredTournament t = service.visible(uuid);
        if (t == null || t.getState() != State.GATHERING || !t.people().contains(user.getId())) {
            return null;
        }
        return gathering(settled(t));
    }

    /** What a link leads to; null when it is no good, or the tournament has begun. */
    public Gathering invited(String token) throws Exception {
        StoredTournament t = service.linked(token);
        return t == null || t.getState() != State.GATHERING ? null : gathering(settled(t));
    }

    /** Those of the current user that have not begun. */
    public List<Gathering> own() throws Exception {
        return service.own().stream().filter(t -> t.getState() == State.GATHERING).map(this::gathering).toList();
    }

    /** Without the users that were deleted; when the host was, the next one is the host, and rule bots play for the computer players they had chosen. */
    private synchronized StoredTournament settled(StoredTournament of) throws Exception {
        Set<Long> there = users.present(of.people());
        if (there.containsAll(of.people()) || there.isEmpty()) {
            return of;
        }
        change(of.getUuid(), (t, s) -> {
            Signup now = s;
            for (Guest g : s.people()) {
                if (!there.contains(g.user())) {
                    now = now.without(g.user(), false);
                }
            }
            if (!there.contains(t.getOwner().getId()) && !now.people().isEmpty()) {
                pass(t, now.people().getFirst().user());
                now = new Signup(now.rounds(), now.limit(), now.draft(), now.times(), now.places(), now.people(),
                        now.others().stream().map(c -> c.named() == null ? c : new Computer(null, Bot.RULES, null, c.deck())).toList(), now.away());
            }
            return now;
        });
        return service.any(of.getUuid());
    }

    private void pass(StoredTournament t, Long to) {
        try {
            t.setOwner(users.user(to));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Changes one that has not begun, as it is now; who may was asked, or is by {@code how}. */
    private void change(String uuid, BiFunction<StoredTournament, Signup, Signup> how) throws Exception {
        boolean there = service.change(uuid, t -> {
            if (t.getState() != State.GATHERING) {
                throw new IllegalArgumentException(BEGUN);
            }
            Signup now = how.apply(t, t.signup());
            t.signup(now);
            t.people(now.people().stream().map(Guest::user).collect(Collectors.toSet()));
        });
        if (!there) {
            throw new IllegalArgumentException(Tournaments.NOT_THERE);
        }
        tournaments.tell();
    }

    /** The same for who takes part, or for the host only. */
    private synchronized void change(String uuid, boolean host, BiFunction<StoredTournament, Signup, Signup> how) throws Exception {
        change(uuid, (t, s) -> {
            if (s.guest(user.getId()) == null) {
                throw new IllegalArgumentException(Tournaments.NOT_THERE);
            }
            if (host && !t.getOwner().getId().equals(user.getId())) {
                throw new IllegalArgumentException(HOSTS);
            }
            return how.apply(t, s);
        });
    }

    /**
     * The current user takes part; who does already stays.
     *
     * @return the uuid of the tournament
     * @throws IllegalArgumentException saying why they can't
     */
    public synchronized String join(String token) throws Exception {
        StoredTournament of = service.linked(token);
        if (of == null) {
            throw new IllegalArgumentException(NO_LINK);
        }
        if (of.people().contains(user.getId())) {
            return of.getUuid();
        }
        change(settled(of).getUuid(), (t, s) -> {
            if (!token.equals(t.getToken())) {
                throw new IllegalArgumentException(NO_LINK);
            }
            if (s.away().contains(user.getId())) {
                throw new IllegalArgumentException("The host has given your seat away. Ask them for a new link.");
            }
            if (s.people().size() >= s.places()) {
                throw new IllegalArgumentException("All seats are taken.");
            }
            return s.with(new Guest(user.getLogin(), user.getId(), null));
        });
        return of.getUuid();
    }

    /** The current user plays that deck, as it is now; the others are told only that they have chosen one. */
    public void choose(String uuid, String deck) throws Exception {
        Hand h = Hand.of(shelf, shelf.options(), deck);
        change(uuid, false, (t, s) -> s.with(new Guest(user.getLogin(), user.getId(), h)));
    }

    /** The current user takes no part after all; not the host, who can delete it. */
    public void leave(String uuid) throws Exception {
        change(uuid, false, (t, s) -> {
            if (t.getOwner().getId().equals(user.getId())) {
                throw new IllegalArgumentException("It is your tournament: delete it instead.");
            }
            return s.without(user.getId(), false);
        });
    }

    /** The host takes somebody off. */
    public void takeOff(String uuid, Long who) throws Exception {
        change(uuid, true, (t, s) -> {
            if (t.getOwner().getId().equals(who) || s.guest(who) == null) {
                throw new IllegalArgumentException("They don\u2019t take part.");
            }
            return s.without(who, true);
        });
    }

    /** The host withdraws the link, or makes a new one in its place; who takes part stays. */
    public void link(String uuid, boolean fresh) throws Exception {
        change(uuid, true, (t, s) -> {
            t.setToken(fresh ? Tokens.make() : null);
            return fresh ? s.forgiven() : s;
        });
    }

    /**
     * The host begins it. Rule bots with bundled decks take part when there are fewer people and computer players than {@code count}.
     *
     * @param count how many play, one of {@link Gathering#sizes}
     * @throws IllegalArgumentException saying why it can't be played
     */
    public synchronized void begin(String uuid, int count) throws Exception {
        change(uuid, true, (t, s) -> s);
        Signup s = settled(service.any(uuid)).signup();
        if (s.people().size() < 2) {
            throw new IllegalArgumentException("Nobody else takes part yet. Send them the link, or make a tournament without other people.");
        }
        if (count < s.people().size() + s.others().size() || count > s.most() || count < Seatings.LEAST || Seatings.players(count) != count) {
            throw new IllegalArgumentException(count + " players can\u2019t take part.");
        }
        List<String> late = s.people().stream().filter(p -> p.deck() == null).map(Guest::name).toList();
        if (!late.isEmpty()) {
            throw new IllegalArgumentException("No deck chosen yet: " + String.join(", ", late) + ".");
        }
        tournaments.gathered(uuid, sheet(s, count, ThreadLocalRandom.current().nextLong(1, 1_000_000_000)));
    }

    /** What is played: the people, the computer players, and bots for the rest. */
    private Sheet sheet(Signup s, int count, long seed) {
        Map<Integer, String> scripts = new TreeMap<>();
        s.others().forEach(c -> scripts.putAll(c.deck().cards()));
        s.people().stream().filter(p -> p.deck() != null).forEach(p -> scripts.putAll(p.deck().cards()));
        var registry = customs.game(scripts).registry();
        List<Sheet.Player> all = new ArrayList<>();
        for (Guest p : s.people()) {
            all.add(new Sheet.Player(p.name(), p.deck() == null ? null : p.deck().deck(), p.deck() == null ? null : p.deck().origin(), null, null, null, p.user()));
        }
        List<Computer> bots = new ArrayList<>(s.others());
        List<DeckOption> bundled = library.decks().stream().filter(DeckOption::playable).toList();
        while (all.size() + bots.size() < count) {
            bots.add(new Computer(null, Bot.RULES, null, Hand.of(shelf, bundled.get(ThreadLocalRandom.current().nextInt(bundled.size())))));
        }
        for (Computer c : bots) {
            all.add(new Sheet.Player(c.name(), c.deck().deck(), c.deck().origin(), c.bot().model() ? null : library.botPlan(c.deck().deck(), registry), c.bot(), c.named()));
        }
        return new Sheet(new Event.Plan(count, s.rounds(), s.limit(), seed), s.draft(), all, scripts, 0, null, s.times());
    }
}
