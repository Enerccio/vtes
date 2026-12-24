package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.GameStopped;
import com.github.enerccio.vtes.engine.Phase;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.TableFacts;
import com.github.enerccio.vtes.engine.TableFacts.Change;
import com.github.enerccio.vtes.engine.TableSetup;
import com.github.enerccio.vtes.engine.Zone;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Tries a card at a test table of four and says in words what came of it: whether it is ever offered, by whom and when, and what it does.
 * The table is made to fit: a minion of yours has the Disciplines, clan and title the card asks for, and there is something of everything to aim at. A few
 * {@link Situation}s are played (a turn of yours, a bleed, a block, a referendum...). Wherever the engine offers the card, the game is copied: in one copy
 * the card is used, in the other it isn't, and what differs is what the card did. A card that stays in play, and a crypt card, is then tried from there, against the same table with a card without a text in
 * its place. The answers in between are the rule bot's.
 */
public final class CardCheck {

    private static final int YOU = 0;
    private static final int PREY = 1;
    private static final int ACROSS = 2;
    private static final int PREDATOR = 3;
    private static final List<String> NAMES = List.of("You", "Prey", "Across", "Predator");

    /** Ids of the cards that only the test table has, under those of custom cards. */
    private static final int TESTERS = 990_001;
    private static final int BLANK = 990_100;
    private static final int EASIER = 990_200;
    private static final int PRICED = 990_300;

    private static final int QUESTIONS = 300;
    /** How often a use of the card is carried out until it does something. */
    private static final int TRIES = 6;
    private static final int LINES = 14;

    /** What goes on at the table while the card is tried. */
    enum Situation {
        TURN("in your turn"),
        BLEED("while your minion bleeds"),
        BLOCKED("while your minion's bleed is blocked"),
        BLED("while your predator bleeds you"),
        BLOCKING("while you block your predator's bleed"),
        HUNTED("while you try to block your predator's hunt"),
        VOTE("in a referendum you call"),
        VOTED("in a referendum your predator calls"),
        LONG("in a combat at long range"),
        SECOND("in the second round of a combat"),
        RUSHED("while your minion is shot at"),
        HURT("while your minions are locked or wounded"),
        PAYING("while you pay for a card"),
        ROUND("while the bots play on");

        final String words;

        Situation(String words) {
            this.words = words;
        }

        boolean mine() {
            return this == TURN || this == PAYING || this == BLEED || this == BLOCKED || this == VOTE || fight() || this == ROUND;
        }

        /** A minion of yours acts, blocks or fights: a card in play may do something for it. */
        boolean anothers() {
            return this == BLEED || this == BLOCKED || this == BLOCKING || this == HUNTED || fight();
        }

        /** A combat of your minion with your prey's, for the sake of the combat. */
        boolean fight() {
            return this == LONG || this == SECOND || this == RUSHED;
        }
    }

    /**
     * One way to use the card.
     *
     * @param what    "[dom]", "ability 1", the card's name when it has one way only
     * @param when    the situation, in words
     * @param by      the minion that used it, or null
     * @param log     what the game's log said of it
     * @param changes how the table differs from the one where it was not used
     * @param does    whether anything came of it
     */
    public record Use(String what, String when, String by, List<String> log, List<String> changes, boolean does) {
    }

    /**
     * @param uses    each way to use it that was offered, once
     * @param always  what it does by lying in play
     * @param missing what is wrong or was not seen, in words
     * @param offered it could be played or used, or it needs no playing (a crypt card)
     * @param stopped why it stopped the game, or null
     * @param cut     the check ran out of time
     */
    public record Report(List<Use> uses, List<String> always, List<String> missing, boolean offered, String stopped, boolean cut) {

        /** The card does what it is there for as far as the check can see: nothing is missing. */
        public boolean passed() {
            return offered && stopped == null && !cut && missing.isEmpty();
        }

        /** It is offered and something comes of it, though perhaps not of every part. */
        public boolean works() {
            return offered && stopped == null && (uses.stream().anyMatch(Use::does) || !always.isEmpty());
        }
    }

    private final CardRegistry registry;
    private final Ir.CardProgram program;
    private final List<Ir.CardProgram> testers = new ArrayList<>();
    /** Cards that cost pool and blood, in your hand when the card has something to say as a cost is paid. */
    private final List<Ir.CardProgram> priced = new ArrayList<>();
    private final long deadline;
    private final Map<String, Use> uses = new LinkedHashMap<>();
    private final Map<String, Integer> tried = new LinkedHashMap<>();
    private final Set<String> skipped = new LinkedHashSet<>();
    private final Set<String> always = new LinkedHashSet<>();
    private final Set<String> fired = new LinkedHashSet<>();
    /** What the card in play gives, and when that was first seen. */
    private final Map<String, String> gives = new LinkedHashMap<>();
    /** The first table on which the card stayed in play after it was used. */
    private Game stayed;
    private int stayedAs;
    /** The card lies in play for your prey: only what you may do with it is of interest. */
    private boolean others;

    private CardCheck(CardRegistry registry, Ir.CardProgram program, long deadline) {
        this.program = program;
        this.deadline = deadline;
        testers();
        List<Ir.CardProgram> extra = new ArrayList<>(testers);
        extra.add(blank(program, BLANK, program.name(), program.traits()));
        extra.addAll(priced);
        this.registry = registry.with(extra);
    }

    /**
     * Tries a card.
     *
     * @param registry one that has it
     * @param millis   how long it may take at most
     */
    public static Report run(CardRegistry registry, int id, long millis) {
        CardCheck c = new CardCheck(registry, registry.get(id), System.nanoTime() + millis * 1_000_000);
        return c.report();
    }

    /** Thrown inside when the time is up. */
    private static final class TimeUp extends RuntimeException {
        TimeUp() {
            super(null, null, false, false);
        }
    }

    private Report report() {
        String stopped = null;
        boolean cut = false;
        List<String> missing = new ArrayList<>();
        boolean crypt = program.traits().crypt();
        try {
            if (crypt) {
                inPlay(table(Zone.READY), null);
            } else {
                for (Situation s : Situation.values()) {
                    if (played()) {
                        break;
                    }
                    if (s == Situation.PAYING) { // what has to do with it is an ability of a card in play
                        continue;
                    }
                    Game g = table(Zone.HAND);
                    play(g, s, tested(), true);
                }
                if (program.traits().types().contains(CardType.ALLY) && !modes().isEmpty()) {
                    inPlay(table(Zone.READY), null);
                } else if (stayed != null) {
                    inPlay(null, stayed);
                }
            }
            missing(missing);
        } catch (GameStopped e) {
            stopped = e.getMessage();
        } catch (TimeUp e) {
            cut = true;
        }
        skipped.forEach(s -> missing.add("A part of it could not be run: " + s + "."));
        return new Report(List.copyOf(uses.values()), List.copyOf(always), missing, crypt || uses.keySet().stream().anyMatch(k -> k.startsWith("mode")), stopped, cut);
    }

    // ---- the table ----------------------------------------------------------------------------------------------

    private List<Ir.ModeProgram> modes() {
        return program.modes();
    }

    /** The minions that could play the card: with every Discipline of it at superior, of its clan and path, and one with each title and sect it speaks of. */
    private void testers() {
        Ir.Traits t = program.traits();
        Set<Discipline> known = new TreeSet<>();
        Set<String> titles = new TreeSet<>();
        Set<String> sects = new TreeSet<>();
        Set<String> clans = new TreeSet<>();
        Set<String> traits = new TreeSet<>();
        if (!t.crypt()) {
            t.disciplines().forEach(g -> g.forEach(l -> known.add(l.discipline())));
        }
        modes().forEach(m -> m.selector().disciplines().forEach(l -> known.add(l.discipline())));
        modes().stream().map(Ir.ModeProgram::traits).filter(java.util.Objects::nonNull).forEach(d -> { // a draft effect may be another clan's
            d.disciplines().forEach(g -> g.forEach(l -> known.add(l.discipline())));
            d.clans().forEach(c -> clans.add(c));
        });
        boolean[] pays = {false};
        Set<String> kinds = new TreeSet<>();
        walk(modes(), o -> {
            if (o instanceof Ir.TimingUse w) {
                pays[0] |= w.timing().name().equals("paying_cost");
            } else if (o instanceof Ir.Const c) {
                if (c.value() instanceof DisciplineLevel l) {
                    known.add(l.discipline());
                } else if (c.type() == Type.STRING) {
                    kinds.add(String.valueOf(c.value()));
                } else if (c.type() == Type.TITLE) {
                    titles.add(String.valueOf(c.value()));
                } else if (c.type() == Type.SECT) {
                    sects.add(String.valueOf(c.value()));
                } else if (c.type() == Type.CLAN) {
                    clans.add(String.valueOf(c.value()));
                } else if (c.type() == Type.TAG) {
                    traits.add(String.valueOf(c.value()));
                    gehenna |= "gehenna".equals(c.value());
                } else if (c.value() instanceof CardType k) {
                    traits.add(k.name());
                }
            } else if (o instanceof Ir.Prop p) {
                traits.add(p.property().name());
            } else if (o instanceof Ir.Query q && q.primitive().name().startsWith("gehenna")) {
                gehenna = true;
            }
        });
        boolean imbued = t.types().contains(CardType.POWER) || t.types().contains(CardType.CONVICTION) || known.stream().anyMatch(d -> d.kind() == Discipline.Kind.VIRTUE);
        List<DisciplineLevel> levels = known.stream().map(d -> new DisciplineLevel(d, d.kind() == Discipline.Kind.DISCIPLINE)).toList();
        String clan = !t.crypt() && !t.clans().isEmpty() ? t.clans().getFirst() : imbued ? "Defender" : clans.isEmpty() ? "Caitiff" : clans.iterator().next();
        String sect = !sects.isEmpty() ? sects.iterator().next() : t.path() != null ? "Sabbat" : "Camarilla";
        testers.add(minion("Your " + (imbued ? "imbued" : "vampire"), imbued, clan, 10, sect, null, levels));
        testers.add(minion("Your young " + (imbued ? "imbued" : "vampire"), imbued, clan, 3, sects.isEmpty() ? sect : "Camarilla", null, levels));
        sects.stream().skip(1).limit(4).forEach(s -> testers.add(minion("Your " + s + " vampire", false, clan, 7, s, null, levels)));
        if (traits.contains("titled")) {
            (sects.isEmpty() ? Set.of("Camarilla", "Sabbat") : sects).forEach(s -> testers.add(minion("Your titled " + s, false, clan, 9, s, titleIn(s), levels)));
        }
        if (traits.contains("black_hand") || traits.contains("seraph") || traits.contains("ready_vampires")) {
            testers.add(minion("Your Black Hand", false, clan, 8, "Sabbat", null, levels, "black_hand", "seraph"));
        }
        if (traits.contains("infernal") || known.stream().anyMatch(d -> d.kind() == Discipline.Kind.NOT_A_DISCIPLINE)) {
            testers.add(minion("Your infernal vampire", false, clan, 8, sect, null, levels, "infernal"));
        }
        if (traits.contains("red_list")) {
            testers.add(minion("Your hunted vampire", false, clan, 8, sect, null, levels, "red_list"));
        }
        titles.stream().limit(5).forEach(x -> testers.add(minion("Your " + words(x), false, clan, 9, sectOf(x), x, levels)));
        clans.stream().filter(c -> !c.equals(clan)).limit(3).forEach(c -> testers.add(minion("Your " + c, false, c, 6, sect, null, levels)));
        int own = testers.size();
        arms = traits;
        for (int seat : List.of(PREY, ACROSS, PREDATOR)) {
            String whose = seat == PREY ? "Prey's " : seat == ACROSS ? "The far " : "Predator's ";
            testers.add(minion(whose + "vampire", false, t.crypt() && !clans.isEmpty() && seat != ACROSS ? seat == PREY ? clans.iterator().next() : clans.stream().skip(clans.size() - 1).findFirst().orElseThrow() : "Toreador",
                    seat == PREDATOR ? 3 : 8, seat == PREY ? "Camarilla" : seat == ACROSS ? "Sabbat" : "Anarch",
                    seat == PREY ? "prince" : seat == ACROSS ? "archbishop" : "baron", List.of(new DisciplineLevel(Discipline.AUSPEX, false)),
                    Stream.of("black_hand", "red_list", "infernal").filter(traits::contains).toArray(String[]::new)));
            testers.add(minion(whose + "young vampire", false, "Brujah", 4, "Independent", null, List.of()));
        }
        testersOfYours = own;
        if (pays[0]) {
            priced(known, clans, kinds);
        }
    }

    /** A card of each kind, with a cost, of the Disciplines, clans and kinds the card speaks of; they do next to nothing. */
    private void priced(Set<Discipline> known, Set<String> clans, Set<String> kinds) {
        String d = known.stream().filter(x -> x.kind() == Discipline.Kind.DISCIPLINE).map(x -> "[" + x.abbreviation() + "]").findFirst().orElse("");
        String of = (clans.isEmpty() ? "" : " clan: " + clans.stream().map(c -> c.replace(' ', '_')).collect(Collectors.joining(", ")));
        kinds.retainAll(Catalog.values(Catalog.primitive("kind_starting_life").orElseThrow().params().getFirst()).names());
        String kind = kinds.isEmpty() ? "Mortal" : Character.toUpperCase(kinds.iterator().next().charAt(0)) + kinds.iterator().next().substring(1);
        String mode = d.isEmpty() ? "%s" : "mode " + d + " { %s }";
        String needs = d.isEmpty() ? "" : " disciplines: " + d;
        String icon = d.isEmpty() ? "" : d + " ";
        priced("A location", "type: [MASTER] pool_cost: 2" + of + " text: \"\"\"Haven location. Put this card in play.\"\"\"", "tags location, haven effect { put_in_play(self) }");
        priced("A master card", "type: [MASTER] pool_cost: 2 text: \"\"\"Gain 1 pool.\"\"\"", "effect { gain_pool(you, 1) }");
        priced("Some equipment", "type: [EQUIPMENT] pool_cost: 2 blood_cost: 1" + of + " text: \"\"\"The bearer gets +1 strength.\"\"\"", "static { strength(bearer, +1) }");
        priced("An ally", "type: [ALLY] pool_cost: 2 blood_cost: 1" + of + " life: 1 strength: 0 bleed: 0 text: \"\"\"" + kind + " with 1 life. 0 strength, 0 bleed. This ally gets +1 strength.\"\"\"", "static { strength(self, +1) }");
        priced("A retainer", "type: [RETAINER] pool_cost: 1 blood_cost: 1" + of + " life: 1 text: \"\"\"" + kind + " with 1 life. The employer gets +1 strength.\"\"\"", "static { strength(bearer, +1) }");
        priced("An action", "type: [ACTION] blood_cost: 1" + needs + of + " text: \"\"\"" + icon + "Gain 1 pool.\"\"\"", mode.formatted("act other undirected effect { gain_pool(you, 1) }"));
        priced("An action modifier", "type: [ACTION MODIFIER] blood_cost: 1" + needs + of + " text: \"\"\"" + icon + "+1 stealth.\"\"\"", mode.formatted("effect { stealth(+1) }"));
        priced("A combat card", "type: [COMBAT] blood_cost: 1" + needs + of + " text: \"\"\"" + icon + "Maneuver.\"\"\"", mode.formatted("when maneuver effect { maneuver() }"));
    }

    private void priced(String name, String traits, String rules) {
        CardScripts.Result r = CardScripts.compileCustom(CustomChecks.LAST_ID, "card " + CustomChecks.LAST_ID + " \"" + name + "\" { traits { " + traits + " } " + rules + " }", null);
        if (!r.ok()) {
            throw new IllegalStateException(r.errors().toString());
        }
        Ir.CardProgram p = r.scripts().cards().getFirst();
        priced.add(new Ir.CardProgram(PRICED + priced.size(), name, "check", p.version(), p.traits(), p.tags(), p.modes(), null, List.of()));
    }

    private int testersOfYours;
    /** What the card speaks of: properties, tags and types. */
    private Set<String> arms = Set.of();
    /** The card speaks of Gehenna events: there are some. */
    private boolean gehenna;

    private static String titleIn(String sect) {
        return switch (sect) {
            case "Sabbat" -> "archbishop";
            case "Anarch" -> "baron";
            case "Laibon" -> "magaji";
            case "Independent" -> "two_votes";
            default -> "prince";
        };
    }

    private static String sectOf(String title) {
        return switch (title) {
            case "archbishop", "bishop", "priscus", "cardinal", "regent" -> "Sabbat";
            case "baron" -> "Anarch";
            case "magaji", "kholo" -> "Laibon";
            case "one_vote", "two_votes", "three_votes", "guiding_wisdom", "liaison" -> "Independent";
            default -> "Camarilla";
        };
    }

    private Ir.CardProgram minion(String name, boolean imbued, String clan, int capacity, String sect, String title, List<DisciplineLevel> levels, String... tags) {
        Ir.Traits t = program.traits();
        Ir.Traits mine = new Ir.Traits(List.of(imbued ? CardType.IMBUED : CardType.VAMPIRE), imbued ? "" : sect + (title == null ? "." : " " + words(title) + "."),
                null, null, null, false, List.of(clan), levels.isEmpty() ? List.of() : List.of(levels), null, capacity, imbued ? null : sect, title, null, "ANY", false, null, null,
                null, null, t.crypt() ? null : t.path());
        Ir.CardProgram p = blank(program, TESTERS + testers.size(), name, mine);
        return new Ir.CardProgram(p.id(), p.name(), p.file(), p.version() + " " + String.join(" ", tags), p.traits(), List.of(tags), p.modes(), null, List.of());
    }

    /** A card with these traits that does nothing. */
    private static Ir.CardProgram blank(Ir.CardProgram of, int id, String name, Ir.Traits traits) {
        Ir.ModeProgram mode = new Ir.ModeProgram(Ir.Selector.BASIC, List.of(), null, List.of(), List.of(), List.of(), List.of(), null);
        boolean unique = of.tags().contains("unique") && name.equals(of.name());
        return new Ir.CardProgram(id, name, "check", "blank " + traits.hashCode(), traits, unique ? List.of("unique") : List.of(), List.of(mode), null, List.of());
    }

    /** The table with the card in your hand, or ready; in play or on a minion it is your prey's. */
    private Game table(Zone zone) {
        return table(zone, program.id());
    }

    private Game table(Zone zone, int card) {
        TableSetup t = new TableSetup(registry, NAMES, 7);
        for (int i = 0; i < testers.size(); i++) {
            Ir.CardProgram p = testers.get(i);
            int seat = i < testersOfYours ? YOU : i < testersOfYours + 2 ? PREY : i < testersOfYours + 4 ? ACROSS : PREDATOR;
            t.minion(p.id(), seat, Zone.READY, Math.max(1, p.traits().capacity() - 2));
        }
        if (zone == Zone.HAND) {
            t.card(card, YOU, Zone.HAND);
            priced.forEach(p -> t.card(p.id(), YOU, Zone.HAND));
        } else if (zone == Zone.IN_PLAY) {
            t.card(card, PREY, zone);
        } else if (zone == Zone.ON_CARD) {
            t.on(card, PREY, testersOfYours);
        } else {
            Ir.Traits x = program.traits();
            t.minion(card, YOU, zone, x.capacity() != null ? Math.max(1, x.capacity() - 1) : x.life() == null ? 1 : x.life());
            priced.forEach(p -> t.card(p.id(), YOU, Zone.HAND));
        }
        put(t, PREY, Zone.READY, "Vagabond Mystic", 2);
        put(t, YOU, Zone.READY, "Carlton Van Wyk", 2);
        for (int seat : List.of(YOU, PREY, PREDATOR)) {
            put(t, seat, Zone.TORPOR, "Aabbt Kindred", 1);
            t.game().player(seat).cards(Zone.TORPOR).forEach(v -> t.lock(v, true));
        }
        if (gehenna) {
            registry.cards().stream().filter(p -> p.tags().contains("gehenna") && p.id() != card && p.modes().stream().allMatch(m -> m.statics().isEmpty())).limit(3)
                    .forEach(p -> t.card(p.id(), p.id() % 2 == 0 ? YOU : PREY, Zone.IN_PLAY));
        }
        on(t, YOU, "Leather Jacket", 0);
        if (arms.contains("melee")) {
            on(t, YOU, "Bastard Sword", 0);
        } else if (arms.contains("weapon") || arms.contains("gun") || arms.contains("ranged_weapon")) {
            on(t, YOU, ".44 Magnum", 0);
        }
        if (arms.contains("RETAINER") && !program.traits().types().contains(CardType.RETAINER)) {
            on(t, YOU, "Raven Spy", 0);
        }
        on(t, PREY, ".44 Magnum", testersOfYours);
        on(t, PREY, "Raven Spy", testersOfYours);
        on(t, PREDATOR, "Leather Jacket", testersOfYours + 4);
        put(t, YOU, Zone.IN_PLAY, "Creepshow Casino", 0);
        put(t, PREY, Zone.IN_PLAY, "Elder Library", 0);
        put(t, PREDATOR, Zone.IN_PLAY, "Creepshow Casino", 0);
        for (int seat = 0; seat < NAMES.size(); seat++) {
            put(t, seat, Zone.UNCONTROLLED, "Aabbt Kindred", 2);
            put(t, seat, Zone.UNCONTROLLED, "Gilbert Duane", 1);
            for (String c : List.of("Blood Doll", "Kine Resources Contested", "Leather Jacket", "Vagabond Mystic", "Dodge")) {
                put(t, seat, Zone.HAND, c, 0);
            }
            for (String c : List.of("Dodge", "Blood Doll", "Computer Hacking", "Raven Spy", ".44 Magnum", "Vagabond Mystic", "Wake with Evening's Freshness", "Kine Resources Contested",
                    "Bonding", "Leather Jacket", "Blood Doll", "Dodge", "Computer Hacking", "Taste of Vitae", "Blood Doll")) {
                put(t, seat, Zone.LIBRARY, c, 0);
            }
            for (String c : List.of("Blood Doll", "Dodge", "Computer Hacking", "Leather Jacket", "Vagabond Mystic", "Aabbt Kindred", "Bonding", "Raven Spy")) {
                put(t, seat, Zone.ASH_HEAP, c, 0);
            }
            for (String c : List.of("Aabbt Kindred", "Gilbert Duane", "Aabbt Kindred", "Gilbert Duane")) {
                put(t, seat, Zone.CRYPT, c, 0);
            }
            t.pool(seat, 20);
        }
        t.edge(YOU);
        return t.game();
    }

    private void put(TableSetup t, int seat, Zone zone, String name, int counters) {
        find(name).filter(p -> !p.name().equals(program.name())).ifPresent(p -> t.minion(p.id(), seat, zone, counters));
    }

    private void on(TableSetup t, int seat, String name, int host) {
        find(name).filter(p -> !p.name().equals(program.name())).ifPresent(p -> {
            int iid = t.on(p.id(), seat, host);
            if (p.traits().life() != null) {
                t.counters(iid, p.traits().life());
            }
        });
    }

    private java.util.Optional<Ir.CardProgram> find(String name) {
        return Stream.of(false, true).flatMap(crypt -> registry.names().find(name, null, crypt).stream()).filter(p -> !CardRegistry.custom(p.id())).findFirst();
    }

    /** The number in the game of the card that is tried: it is put on the table after them. */
    private int tested() {
        return testers.size();
    }

    // ---- the situations -----------------------------------------------------------------------------------------

    /** Sits at the table for everyone in one situation: who acts, who blocks, and the rule bot for what has to be answered. */
    private final class Driver {
        final Situation s;
        /** The minion of yours that acts and blocks. */
        final int actor;
        final List<RuleBot> bots = new ArrayList<>();
        boolean acted;
        int lastBlock = -1;
        /** The card is being used for an action of its own. */
        boolean cardsAction;
        /** Your minion was given a maneuver and a press. */
        boolean readied;
        /** The card that is paid for, null when there is none, or none left. */
        Ir.CardProgram buys;

        Driver(Situation s, int actor) {
            this.s = s;
            this.actor = actor;
            for (int i = 0; i < NAMES.size(); i++) {
                bots.add(new RuleBot(11 + i));
            }
        }

        void begin(Game g) {
            TableSetup t = new TableSetup(g);
            int turn = g.turnNumber() + 5;
            switch (s) {
                case TURN, ROUND -> t.turn(YOU, Phase.UNLOCK, turn);
                case PAYING -> t.turn(YOU, buys.traits().types().contains(CardType.MASTER) ? Phase.MASTER : Phase.MINION, turn);
                case BLEED, BLOCKED, VOTE, RUSHED, LONG, SECOND -> t.turn(YOU, Phase.MINION, turn);
                case BLED, BLOCKING, HUNTED, VOTED -> t.turn(PREDATOR, Phase.MINION, turn);
                case HURT -> {
                    for (int i = 0; i < testersOfYours; i++) {
                        t.lock(i, true);
                    }
                    t.turn(PREDATOR, Phase.MINION, turn);
                }
            }
            if (s == Situation.ROUND) {
                g.turnLimit(turn + 3);
            }
        }

        /** @param used the card is being used: its choices are made, not declined */
        String answer(Game g, Question q, boolean used) {
            String pass = q.options().stream().filter(Question.Option::pass).map(Question.Option::id).findFirst().orElse(null);
            if (s == Situation.ROUND && !(used && q.seat() == YOU)) {
                return bot(g, q);
            }
            if (buys != null && q.seat() == YOU) {
                List<String> buy = q.options().stream().map(Question.Option::id).filter(id -> buys(g, id)).toList();
                if (!buy.isEmpty()) {
                    acted = true;
                    buys = null;
                    return buy.stream().filter(id -> id.startsWith("strike") || id.split(":").length > 3 && id.split(":")[3].equals(String.valueOf(actor))).findFirst().orElse(buy.getFirst());
                }
            }
            boolean mine = s.mine();
            int acting = mine ? YOU : PREDATOR;
            int who = mine ? actor : testersOfYours + 4;
            if (q.kind().equals("minion.action") && q.seat() == acting && !acted) {
                String act = switch (s) {
                    case BLEED, BLOCKED, BLED, BLOCKING, RUSHED, LONG, SECOND, HURT, PAYING -> "bleed:" + who;
                    case HUNTED -> "hunt:" + who;
                    case VOTE, VOTED -> q.options().stream().map(Question.Option::id).filter(id -> id.startsWith("act:") && id.split(":")[3].equals(String.valueOf(who))
                            && g.name(Integer.parseInt(id.split(":")[1])).equals("Kine Resources Contested")).findFirst().orElse(null);
                    default -> null;
                };
                if (act != null && q.options().stream().anyMatch(o -> o.id().equals(act))) {
                    acted = true;
                    return act;
                }
            }
            // the situation's own action is blocked, not the card's: a combat of any blocked action is no effect of the card
            if (q.kind().equals("action.block") && !(used && cardsAction) && g.action() != null && lastBlock != g.action().id()) {
                int blocker = switch (s) {
                    case BLOCKED, RUSHED, LONG, SECOND -> testersOfYours;
                    case PAYING -> buys == null ? -1 : testersOfYours; // for the combat card
                    case BLOCKING, HUNTED -> actor;
                    default -> -1;
                };
                if (q.options().stream().anyMatch(o -> o.id().equals("block:" + blocker))) {
                    lastBlock = g.action().id();
                    return "block:" + blocker;
                }
            }
            if (q.kind().equals("referendum.polling") && q.seat() == YOU) {
                String yes = q.options().stream().map(Question.Option::id).filter(id -> id.startsWith("vote:") && id.endsWith(s == Situation.VOTED ? ":against" : ":for")).findFirst().orElse(null);
                if (yes != null) {
                    return yes;
                }
            }
            if ((s == Situation.LONG || s == Situation.SECOND) && q.seat() == YOU && q.kind().startsWith("combat")) {
                if (!readied) {
                    readied = new TableSetup(g).ready(actor);
                }
                String go = s == Situation.LONG ? "optional_maneuver" : "optional_press";
                if (q.options().stream().anyMatch(o -> o.id().equals(go)) && readied) {
                    return go;
                }
            }
            if (s == Situation.RUSHED && q.kind().startsWith("combat") && q.seat() == PREY) {
                return bot(g, q); // it shoots, maneuvers and presses
            }
            if (pass != null && !(used && q.seat() == YOU && chooses(q))) {
                return pass;
            }
            String a = bot(g, q);
            if (a.equals(pass)) { // what the card lets one do is done
                return q.options().stream().filter(o -> !o.pass()).map(Question.Option::id).findFirst().orElse(a);
            }
            return a;
        }

        /** Whether the option plays the card that is to be paid for. */
        private boolean buys(Game g, String option) {
            String[] p = option.split(":");
            int at = p[0].equals("play") || p[0].equals("act") ? 1 : p[0].equals("strike") && p[1].equals("card") ? 2 : -1;
            return at > 0 && p.length > at && p[at].matches("\\d+") && g.name(Integer.parseInt(p[at])).equals(buys.name());
        }

        private boolean chooses(Question q) {
            return q.kind().startsWith("effect.") || q.kind().startsWith("play.") || q.kind().startsWith("ability.") || q.kind().startsWith("numbers.") || q.kind().equals("action.target");
        }

        private String bot(Game g, Question q) {
            try {
                return bots.get(q.seat()).choose(g.view(q.seat()), q);
            } catch (GameStopped e) {
                throw e;
            } catch (RuntimeException e) {
                return q.options().getFirst().id();
            }
        }
    }

    // ---- playing it ---------------------------------------------------------------------------------------------

    /** Every way to play the card was seen and did something. */
    private boolean played() {
        for (int i = 0; i < program.modes().size(); i++) {
            Use u = uses.get("mode " + i);
            if (u == null || !u.does()) {
                return false;
            }
        }
        return !program.modes().isEmpty() || uses.containsKey("mode 0");
    }

    /** Which way to use the card an option is, null when it is none. */
    private static String use(String option, int card) {
        String[] p = option.split(":");
        String c = String.valueOf(card);
        return switch (p[0]) {
            case "play", "act" -> p[1].equals(c) ? "mode " + number(p[2].replaceFirst("\\D.*", "")) : null;
            case "strike" -> p.length > 3 && p[2].equals(c) ? (p[1].equals("card") ? "mode " : "strike ") + number(p[3].replaceFirst("\\D.*", "")) : null;
            case "use", "useact" -> p[1].equals(c) ? "ability " + number(p[2].replaceFirst("\\D.*", "")) : null;
            case "sability" -> p[1].equals(c) ? "strike " + number(p[2].replaceFirst("\\D.*", "")) : null;
            default -> null;
        };
    }

    /**
     * Plays a situation to its end, and tries each use of the card that comes up in it.
     *
     * @return the log, without what was tried
     */
    private Game play(Game g, Situation s, int card, boolean use) {
        return play(g, s, card, use, null);
    }

    /** @param buys what is paid for, null for nothing */
    private Game play(Game g, Situation s, int card, boolean use, Ir.CardProgram buys) {
        return play(g, s, card, use, buys, actor(g, card));
    }

    /** @param actor the minion of yours that acts and blocks */
    private Game play(Game g, Situation s, int card, boolean use, Ir.CardProgram buys, int actor) {
        Driver d = new Driver(s, actor);
        d.buys = buys;
        d.begin(g);
        return go(g, d, use ? card : -1, false, null);
    }

    /** The card itself when it is a minion of yours, or the minion it is on; your first vampire otherwise. */
    private int actor(Game g, int card) {
        int c = card >= 0 && g.card(card).zone() == Zone.ON_CARD ? g.card(card).host() : card;
        return c >= 0 && g.card(c).zone() == Zone.READY && g.controller(c) == YOU ? c : 0;
    }

    /**
     * @param card  whose uses are tried, -1 for none
     * @param used  the card is being used from here on
     * @param first told the table at the first question
     */
    private Game go(Game g, Driver d, int card, boolean used, Consumer<Game> first) {
        for (int n = 0; n < QUESTIONS; n++) {
            if (System.nanoTime() > deadline) {
                throw new TimeUp();
            }
            Question q = g.next();
            if (first != null) {
                first.accept(g);
                first = null;
            }
            if (q == null) {
                break;
            }
            if (card >= 0 && inPlay(g, card) && !others) {
                for (String x : new TableSetup(g).statics().getOrDefault(card, List.of())) {
                    gives.putIfAbsent(x.replace('_', ' '), d.s.words);
                }
            }
            if (card >= 0 && q.seat() == YOU) {
                for (Question.Option o : List.copyOf(q.options())) {
                    String key = use(o.id(), card);
                    if (key != null && (!uses.containsKey(key) || !uses.get(key).does()) && tried.merge(key, 1, Integer::sum) <= TRIES) {
                        carryOut(g, q, o, key, d, card);
                    }
                }
            }
            used &= !q.main();
            g.answer(d.answer(g, q, used));
        }
        return g;
    }

    /** Uses the card on one copy of the table and not on another, and writes down what differs. */
    private void carryOut(Game g, Question q, Question.Option o, String key, Driver d, int card) {
        Game with = g.copy();
        Game without = g.copy();
        int from = g.log().size();
        TableFacts now = TableFacts.of(g);
        TableFacts[] soon = new TableFacts[2];
        int[] resolved = {-1};
        with.answer(o.id());
        Driver one = again(d);
        one.cardsAction = o.id().startsWith("act:") || o.id().startsWith("useact:");
        Driver other = again(d);
        go(with, one, -1, true, x -> soon[0] = TableFacts.of(x));
        Question.Option pass = q.options().stream().filter(Question.Option::pass).findFirst().orElse(null);
        String[] p = o.id().split(":");
        int minion = minion(o.id(), with, d);
        boolean action = p[0].equals("act") || p[0].equals("useact");
        // the situation's own action is still taken, unless its minion takes the card's
        String next = !(action && minion == d.actor) && d.s != Situation.ROUND ? other.answer(without, q, false) : null;
        without.answer(next != null && use(next, card) == null ? next : pass != null ? pass.id() : q.options().stream().filter(x -> use(x.id(), card) == null).map(Question.Option::id).findFirst().orElse(o.id()));
        go(without, other, -1, false, x -> soon[1] = TableFacts.of(x));
        if (q.main()) {
            soon[1] = now; // passing is the end of the phase
        }
        TableFacts end = TableFacts.of(with);
        TableFacts end2 = TableFacts.of(without);
        with.skipped().forEach(x -> skipped.add(x.why()));

        Set<String> changes = new LinkedHashSet<>();
        Paid paid = paid(key);
        // an action takes the time of another one or of none: only what is left of it can be compared
        Set<String> told = new HashSet<>(); // the same fact at the end and right after is one change
        for (List<Change> some : action ? List.of(end2.to(end)) : List.of(end2.to(end), soon[1].to(soon[0]))) {
            for (Change c : some) {
                if (!incidental(c, card, minion, action, p, paid) && told.add(c.card() + c.about() + "/" + c.what())) {
                    changes.add(yours(c.toString()));
                }
            }
        }
        List<String> inner = soon[1].innerTo(soon[0]).stream().filter(x -> !x.startsWith("card " + card)).filter(x -> !action).toList();
        List<String> later = end2.innerTo(end).stream().filter(x -> x.equals("lasting") || x.equals("waiting") || x.startsWith("statics")).toList();
        if (!later.isEmpty()) {
            changes.add("something that lasts stays behind");
        } else if (changes.isEmpty() && !inner.isEmpty()) {
            changes.add("what happens next is changed (" + inner.stream().map(x -> x.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT)).limit(3).collect(Collectors.joining(", ")) + ")");
        }
        List<String> lines = new ArrayList<>(with.log().subList(Math.min(from, with.log().size()), with.log().size()));
        Set<String> anyway = new LinkedHashSet<>(without.log().subList(Math.min(from, without.log().size()), without.log().size()));
        lines.removeIf(anyway::contains);
        if (changes.isEmpty() && g.controller(card) != YOU && with.controller(card) == YOU) {
            changes.add("the card is yours now");
        }
        if (changes.isEmpty()) { // what leaves no trace on the table
            Map.of("You look at ", "you look at cards", "You take control of ", "you control something for a while").forEach((line, what) -> {
                if (lines.stream().map(CardCheck::yours).anyMatch(l -> l.startsWith(line))) {
                    changes.add(what);
                }
            });
        }
        boolean does = !changes.isEmpty();
        Use u = new Use(label(key), when(g, d.s), minion < 0 ? null : with.name(minion), lines.stream().limit(LINES).map(CardCheck::yours).toList(), List.copyOf(changes), does);
        if (does || !uses.containsKey(key)) {
            uses.put(key, u);
        }
        if (stayed == null && !program.traits().crypt() && !program.traits().types().contains(CardType.ALLY) && inPlay(with, card)) {
            stayed = with;
            stayedAs = card;
        }
    }

    private static String when(Game g, Situation s) {
        return s == Situation.TURN ? "in your " + g.phase().name().toLowerCase(Locale.ROOT) + " phase" : s.words;
    }

    private Driver again(Driver d) {
        Driver x = new Driver(d.s, d.actor);
        x.acted = d.acted;
        x.lastBlock = d.lastBlock;
        x.readied = d.readied;
        x.buys = d.buys;
        return x;
    }

    /** The seat that is called "You" in a sentence of the game. */
    private static String yours(String line) {
        return line.replaceAll("\\bin You's\\b", "in your").replaceAll("\\bYou's\\b", "your").replace("You has ", "You have ").replace("You is ", "You are ").replace("You passes", "You pass")
                .replaceAll("\\bYou ([a-z]+[a-rt-z])s\\b", "You $1").replaceAll("\\bYou: (use|play) ", "You $1 ");
    }

    private static boolean inPlay(Game g, int card) {
        return switch (g.card(card).zone()) {
            case READY, TORPOR, IN_PLAY, ON_CARD -> true;
            default -> false;
        };
    }

    private static int minion(String option, Game g, Driver d) {
        String[] p = option.split(":");
        if (p[0].equals("strike") || p[0].equals("sability")) {
            return d.actor;
        }
        try {
            return p.length > 3 ? Integer.parseInt(p[3]) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * The cost in the text of a way to use the card, as far as it is a fixed one.
     *
     * @param blood by "this" and by "self"
     * @param locks "this", "self"
     * @param leaves the card itself is burned or removed
     */
    private record Paid(int pool, Map<String, Integer> blood, Set<String> locks, boolean edge, boolean leaves) {
    }

    private Paid paid(String key) {
        String[] k = key.split(" ");
        int i = Integer.parseInt(k[1]);
        List<Ir.Play> of = switch (k[0]) {
            case "mode" -> modes().stream().map(Ir.ModeProgram::play).toList();
            case "ability" -> modes().stream().flatMap(m -> m.abilities().stream()).map(Ir.Ability::play).toList();
            default -> modes().stream().flatMap(m -> m.strikes().stream()).map(Ir.Strike::play).toList();
        };
        int[] pool = {0};
        boolean[] edge = {false};
        boolean[] leaves = {false};
        Map<String, Integer> blood = new HashMap<>();
        Set<String> locks = new HashSet<>();
        pay(i < of.size() && of.get(i) != null ? of.get(i).cost() : null, (what, args) -> {
            String who = args.getFirst() instanceof Ir.Var v ? v.name() : "";
            int n = args.size() > 1 && args.get(1) instanceof Ir.Const c && c.value() instanceof Integer x ? x : 0;
            switch (what) {
                case "burn_pool" -> pool[0] += who.equals("you") ? n : 0;
                case "burn_blood" -> blood.merge(who, n, Integer::sum);
                case "lock" -> locks.add(who);
                case "burn_edge" -> edge[0] = true;
                case "burn", "remove_from_game" -> leaves[0] |= who.equals("self");
                default -> {
                }
            }
        });
        return new Paid(pool[0], blood, locks, edge[0], leaves[0]);
    }

    /** What is paid whatever is chosen. */
    private static void pay(Ir.Effect cost, BiConsumer<String, List<Ir.Expr>> each) {
        switch (cost) {
            case Ir.Seq x -> x.steps().forEach(e -> pay(e, each));
            case Ir.Together x -> x.parts().forEach(e -> pay(e, each));
            case Ir.Invoke x when !x.args().isEmpty() -> each.accept(x.primitive().name(), x.args());
            case null, default -> {
            }
        }
    }

    /** What comes of any use of any card: the card leaves the hand and is replaced, the cost is paid, the minion locks. */
    private boolean incidental(Change c, int card, int minion, boolean action, String[] option, Paid paid) {
        int lost = number(c.before()) - number(c.after());
        boolean blood = c.what().equals("blood") || c.what().equals("life");
        if (c.card() < 0) {
            boolean count = c.what().equals("hand") || c.what().equals("library");
            return c.about().equals("You") && (count && Math.abs(lost) <= 1
                    || c.what().equals("pool") && lost == (played(option) ? cost(program.traits().poolCost(), option) : 0) + paid.pool()
                    || c.what().equals("the Edge") && c.after() == null && paid.edge());
        }
        if (c.card() == card && (c.what().equals("place") && !stays(c.after()) && (!stays(c.before()) || paid.leaves()) || c.what().equals("locked") && paid.locks().contains("self")
                || blood && lost > 0 && lost == paid.blood().getOrDefault("self", 0) + (card == minion ? paid.blood().getOrDefault("this", 0) : 0))) {
            return true;
        }
        if (c.what().equals("place") && c.after() != null && c.after().endsWith("hand") && c.before() == null) {
            return true; // the card drawn for it
        }
        if (c.card() == minion) {
            return c.what().equals("locked") && (action || paid.locks().contains("this"))
                    || blood && lost == (played(option) ? cost(program.traits().bloodCost(), option) : 0) + paid.blood().getOrDefault("this", 0)
                    || action && c.what().equals("stealth");
        }
        return false;
    }

    /** Whether the option plays the card, at its printed cost, and does not use it in play. */
    private static boolean played(String[] option) {
        return option[0].equals("play") || option[0].equals("act") || option[0].equals("strike");
    }

    private static boolean stays(String place) {
        return place != null && !place.endsWith("hand") && !place.endsWith("ash heap") && !place.equals("being played");
    }

    private static int number(String s) {
        String n = s == null ? "" : s.replaceAll("[^0-9-]", "");
        return n.isEmpty() ? 0 : Integer.parseInt(n);
    }

    private static int cost(String cost, String[] option) {
        return cost == null ? 0 : cost.equals("X") ? option.length > 4 && option[4].matches("\\d+") ? Integer.parseInt(option[4]) : 0 : Integer.parseInt(cost);
    }

    /** "[DOM]", "ability 2"; the card's own name when there is only one way to use it. */
    private String label(String key) {
        String[] k = key.split(" ");
        int i = Integer.parseInt(k[1]);
        if (k[0].equals("mode")) {
            if (modes().size() < 2) {
                return "Played";
            }
            Ir.Selector s = i < modes().size() ? modes().get(i).selector() : Ir.Selector.BASIC;
            String d = s.disciplines().stream().map(DisciplineLevel::toString).collect(Collectors.joining());
            String t = s.type() == null ? "" : "[" + s.type() + "]";
            String all = d + (d.isEmpty() || t.isEmpty() ? "" : " ") + t + (s.label() == null ? "" : " \u201c" + s.label() + "\u201d");
            return all.isBlank() ? "Without a Discipline" : all.strip();
        }
        List<Ir.Ability> abilities = modes().stream().flatMap(m -> m.abilities().stream()).toList();
        List<Ir.Strike> strikes = modes().stream().flatMap(m -> m.strikes().stream()).toList();
        String name = k[0].equals("ability") ? i < abilities.size() ? abilities.get(i).label() : null : i < strikes.size() ? strikes.get(i).label() : null;
        int of = k[0].equals("ability") ? abilities.size() : strikes.size();
        return "Its " + k[0] + (name != null ? " \u201c" + name + "\u201d" : of > 1 ? " " + (i + 1) : "");
    }

    // ---- in play ------------------------------------------------------------------------------------------------

    /**
     * Tries the card from where it lies in play, and compares each situation with one where it isn't there.
     *
     * @param minion a table with the card ready, or null
     * @param stayed the table it was played on, or null
     */
    private void inPlay(Game minion, Game stayed) {
        int card = minion != null ? testers.size() : stayedAs;
        Game bare;
        Game base;
        if (minion != null) {
            base = minion;
            bare = table(Zone.READY, BLANK);
        } else {
            base = stayed;
            bare = stayed.copy();
            try {
                new TableSetup(bare).remove(card);
            } catch (GameStopped e) {
                throw e;
            } catch (RuntimeException e) {
                return; // it is on something that goes with it
            }
            // the minion that took the card's action is ready for the next one, as after its next unlock phase
            int actor = actor(base, card);
            new TableSetup(base).lock(actor, false);
            new TableSetup(bare).lock(actor, false);
        }
        for (Change c : TableFacts.of(bare).to(TableFacts.of(base))) {
            if (c.card() != card || !c.what().equals("place")) {
                always.add(yours(c.toString()));
            }
        }
        for (Ir.CardProgram p : priced) {
            play(base.copy(), Situation.PAYING, card, true, p);
        }
        for (Situation s : Situation.values()) {
            if (s == Situation.PAYING) {
                continue;
            }
            Game with = base.copy();
            Game without = bare.copy();
            int lines = with.log().size();
            int others = without.log().size();
            play(with, s, card, true);
            play(without, s, card, false);
            with.skipped().forEach(x -> skipped.add(x.why()));
            List<String> now = new ArrayList<>(with.log().subList(lines, with.log().size()));
            now.removeAll(without.log().subList(others, without.log().size()));
            if (!now.isEmpty() && s != Situation.ROUND) {
                fired.add("Changes what happens " + (s == Situation.TURN ? "in your turn" : s.words) + ": " + yours(String.join("; ", now.subList(0, Math.min(4, now.size())))));
            } else if (s != Situation.ROUND) {
                List<Change> end = TableFacts.of(without).to(TableFacts.of(with)).stream().filter(c -> c.card() != card || !c.what().equals("place")).filter(c -> !always.contains(yours(c.toString()))).toList();
                if (!end.isEmpty()) {
                    fired.add("Changes how things stand after what happens " + (s == Situation.TURN ? "in your turn" : s.words) + ": "
                            + end.stream().limit(4).map(c -> yours(c.toString())).collect(Collectors.joining("; ")));
                }
            }
            if (!now.isEmpty() && s == Situation.ROUND && fired.isEmpty() && always.isEmpty() && uses.isEmpty()) {
                fired.add("Changes what the bots do in the next turns: " + String.join("; ", now.subList(0, Math.min(3, now.size()))));
            }
        }
        fired.stream().limit(3).forEach(always::add);
        if (actor(base, card) != 0 && !allUsed()) { // what the card does for another minion of yours: that one acts, blocks and is hurt
            for (Situation s : Situation.values()) {
                if (s.anothers() && !allUsed()) {
                    play(base.copy(), s, card, true, null, 0);
                }
            }
        }
        if (minion == null && !allUsed()) {
            // what the others may do with it, stealing it above all: it is your prey's
            Zone zone = stayed.card(card).zone() == Zone.ON_CARD ? Zone.ON_CARD : Zone.IN_PLAY;
            others = true;
            play(table(zone), Situation.TURN, tested(), true);
        }
        if (always.isEmpty()) {
            gives.forEach((what, when) -> always.add("It has an effect " + when + ": " + what));
        }
    }

    /** Every ability was seen and did something. */
    private boolean allUsed() {
        return uses.keySet().stream().filter(k -> k.startsWith("ability") && uses.get(k).does()).count() == abilities().size();
    }

    // ---- what is missing ----------------------------------------------------------------------------------------

    private List<Ir.Ability> abilities() {
        return modes().stream().flatMap(m -> m.abilities().stream()).toList();
    }

    private void missing(List<String> out) {
        boolean crypt = program.traits().crypt();
        java.util.Optional<String> cant = TableSetup.unsupported(program);
        if (!crypt && uses.keySet().stream().noneMatch(k -> k.startsWith("mode"))) {
            out.add(cant.map(c -> "Nobody can play it: the game can't run a part of its script (" + c + ").").orElseGet(this::why));
            return;
        }
        cant.ifPresent(c -> out.add("The game can't run a part of its script (" + c + ")."));
        if (!crypt) {
            for (int i = 0; i < modes().size(); i++) {
                Use u = uses.get("mode " + i);
                if (u == null) {
                    out.add(label("mode " + i) + " was never offered at the test table.");
                } else if (!u.does() && always.isEmpty()) {
                    out.add(modes().size() < 2 ? "It can be played, but nothing comes of it." : label("mode " + i) + " can be played, but nothing comes of it.");
                }
            }
        }
        List<Ir.Ability> abilities = abilities();
        for (int i = 0; i < abilities.size() && modes().size() < 2; i++) {
            Use u = uses.get("ability " + i);
            if (u == null) {
                out.add(label("ability " + i) + " was never offered at the test table.");
            } else if (!u.does()) {
                out.add(label("ability " + i) + " can be used, but nothing comes of it.");
            }
        }
        if (modes().size() > 1 && !abilities.isEmpty() && uses.keySet().stream().noneMatch(k -> k.startsWith("ability"))) {
            // each mode has its own copy of what the card says once, so they are not told apart
            out.add((abilities.stream().map(Ir.Ability::label).distinct().count() == 1 && abilities.getFirst().label() != null ? "Its ability \u201c" + abilities.getFirst().label() + "\u201d" : "What it can do in play")
                    + " was never offered at the test table.");
        }
        boolean rules = modes().stream().anyMatch(m -> !m.statics().isEmpty() || !m.triggers().isEmpty());
        if (rules && always.isEmpty() && (crypt || stayed != null || program.traits().types().contains(CardType.ALLY))) {
            out.add("What it does by being in play changed nothing at the test table.");
        }
    }

    /** Why nobody could play it: the card is tried again without one of its conditions at a time. */
    private String why() {
        List<Ir.Expr> requires = Stream.concat(modes().stream().map(Ir.ModeProgram::play), modes().stream().flatMap(m -> m.strikes().stream()).map(Ir.Strike::play))
                .filter(p -> p != null && p.requires() != null).map(Ir.Play::requires).distinct().toList();
        if (!requires.isEmpty() && offered("requirement", p -> new Ir.Play(p.when(), p.condition(), null, p.targets(), p.cost(), p.effect(), p.act(), p.terms(), p.passes(), p.replaceUntil(), p.limits()))) {
            return "Nobody at the test table can play it: it needs " + requires.stream().map(CardWords::requirement).distinct().collect(Collectors.joining(", or ")) + ".";
        }
        List<Ir.Target> targets = modes().stream().filter(m -> m.play() != null).flatMap(m -> m.play().targets().stream()).toList();
        if (!targets.isEmpty() && offered("targets", p -> new Ir.Play(p.when(), p.condition(), p.requires(), List.of(), p.cost(), p.effect(), p.act(), p.terms(), p.passes(), p.replaceUntil(), p.limits()))) {
            return "Nobody at the test table can play it: there is nothing it could be aimed at. It needs " + targets.stream().map(CardWords::target).distinct().collect(Collectors.joining(" and ")) + ".";
        }
        List<Ir.Expr> conditions = modes().stream().filter(m -> m.play() != null && m.play().condition() != null).map(m -> m.play().condition()).distinct().toList();
        if (!conditions.isEmpty() && offered("condition", p -> new Ir.Play(p.when(), null, p.requires(), p.targets(), p.cost(), p.effect(), p.act(), p.terms(), p.passes(), p.replaceUntil(), p.limits()))) {
            return "It is never the moment to play it at the test table: it waits for " + conditions.stream().map(CardWords::source).collect(Collectors.joining(", or ")) + ".";
        }
        List<String> when = modes().stream().filter(m -> m.play() != null && m.play().when() != null).map(m -> m.play().when().timing().name().replace('_', ' ')).distinct().toList();
        List<String> all = new ArrayList<>();
        if (!when.isEmpty()) {
            all.add("it waits for: " + String.join(", ", when));
        }
        if (!requires.isEmpty()) {
            all.add("it needs " + requires.stream().map(CardWords::requirement).distinct().collect(Collectors.joining(", or ")));
        }
        if (!targets.isEmpty()) {
            all.add("it is aimed at " + targets.stream().map(CardWords::target).distinct().collect(Collectors.joining(" and ")));
        }
        if (modes().stream().allMatch(m -> m.play() == null && m.strikes().isEmpty())) {
            return "Nobody can play it: its script has no effect yet.";
        }
        return "Nobody at the test table could play it" + (all.isEmpty() ? "." : ": " + String.join("; ", all) + ".");
    }

    /** @param without what the easier card does without */
    private boolean offered(String without, java.util.function.UnaryOperator<Ir.Play> less) {
        List<Ir.ModeProgram> easier = modes().stream().map(m -> m.play() == null && m.strikes().isEmpty() ? m
                : new Ir.ModeProgram(m.selector(), m.tags(), m.play() == null ? null : less.apply(m.play()), m.statics(), m.triggers(), m.abilities(),
                m.strikes().stream().map(s -> s.play() == null ? s : new Ir.Strike(s.label(), s.range(), less.apply(s.play()), s.abilities())).toList(), m.holdingLimit())).toList();
        Ir.CardProgram p = new Ir.CardProgram(EASIER, program.name(), program.file(), program.version() + " without " + without, program.traits(), program.tags(), easier, null, List.of());
        CardCheck c = new CardCheck(this, p);
        try {
            for (Situation s : Situation.values()) {
                if (s == Situation.PAYING) {
                    continue;
                }
                Game g = c.table(Zone.HAND);
                Driver d = c.new Driver(s, 0);
                d.begin(g);
                for (int n = 0; n < QUESTIONS; n++) {
                    Question q = g.next();
                    if (q == null) {
                        break;
                    }
                    if (System.nanoTime() > deadline) {
                        return false;
                    }
                    if (q.seat() == YOU && q.options().stream().anyMatch(o -> use(o.id(), testers.size()) != null)) {
                        return true;
                    }
                    g.answer(d.answer(g, q, false));
                }
            }
        } catch (GameStopped e) {
            return false;
        }
        return false;
    }

    /** The same check with a card that asks for less. */
    private CardCheck(CardCheck of, Ir.CardProgram easier) {
        this.program = easier;
        this.deadline = of.deadline;
        this.testers.addAll(of.testers);
        this.testersOfYours = of.testersOfYours;
        this.arms = of.arms;
        this.gehenna = of.gehenna;
        this.registry = of.registry.with(List.of(easier));
    }

    static String words(String constant) {
        return constant.replace('_', ' ');
    }

    /** Every part of a program, whatever it is in. */
    private static void walk(Object o, Consumer<Object> each) {
        if (o == null || o.getClass().getName().contains(".catalog.")) {
            return;
        }
        each.accept(o);
        if (o instanceof Collection<?> c) {
            c.forEach(x -> walk(x, each));
        } else if (o instanceof Record r) {
            for (var part : r.getClass().getRecordComponents()) {
                try {
                    walk(part.getAccessor().invoke(r), each);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }
}
