package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * "Move blood, equipment and/or retainers between any two ready vampires you control" (Heidelberg Castle): the
 * controller moves one blood or one card at a time, either way, until done. Blood above the receiving vampire's
 * capacity goes to the blood bank (ANK 20170804). A card goes only where it may be held: a unique equipment its
 * controller already has on the other vampire is not moved twice, and a holding limit is kept (LSJ 19980831).
 */
final class Rearrange extends Task {

    private final int a;
    private final int b;
    private boolean done;
    private int gainer = -2;
    private int start;
    private boolean gainAsked;
    private int inWindow;

    Rearrange(int a, int b) {
        this.a = a;
        this.b = b;
    }

    /**
     * A retainer's (or ally's) starting life: its card's "with N life", or what a static of the card says in its mode
     * (Homunculus [PRO]: 2).
     */
    static int startingLife(Game g, int card) {
        int base = startingLife0(g, card);
        if (base <= 0) {
            return base;
        }
        // "Wraiths come into play with 1 additional life" (Carmine Giovanni)
        String text = g.program(card).traits().text();
        int dot = text.indexOf('.');
        String first = (dot < 0 ? text : text.substring(0, dot)).toLowerCase(java.util.Locale.ROOT);
        for (Statics.Effect e : Statics.of(g, "kind_starting_life")) {
            if (first.contains(String.valueOf(e.value()).toLowerCase(java.util.Locale.ROOT))
                    && (e.player() < 0 || g.controller(card) == e.player())) {
                base += e.amount();
            }
        }
        return base;
    }

    private static int startingLife0(Game g, int card) {
        if (g.asAlly(card)) {
            return 0; // a vampire treated as an ally has no starting life (The Grandest Trick, LSJ 20011214-1)
        }
        for (Statics.Effect e : Statics.of(g, "starting_life")) {
            if (e.minion() == card) {
                return e.amount();
            }
        }
        if (g.isImbued(card)) {
            // an imbued's cost is its starting life, printed like a capacity (the VEKN imbued appendix)
            Integer cap = g.program(card).traits().capacity();
            return cap == null ? 1 : cap;
        }
        Integer life = g.program(card).traits().life();
        if (life != null) {
            return life;
        }
        var m = java.util.regex.Pattern.compile("with (\\d+) life").matcher(g.program(card).traits().text());
        return m.find() ? Integer.parseInt(m.group(1)) : 1;
    }

    /** The minion may hold the card: not a second copy of a unique card, and no more than the card's holding limit. */
    static boolean mayHold(Game g, int card, int minion) {
        var program = g.program(card);
        if (CardRegistry.is(program, CardType.EQUIPMENT) && !program.tags().contains("not_equipment_in_play")
                && Statics.has(g, "cannot_have_equipment", minion)) {
            return false; // Beast, The Leatherface of Detroit: "He cannot have or use equipment"
        }
        for (Statics.Effect e : Statics.of(g, "cannot_have_tagged")) {
            if (e.minion() == minion && program.tags().contains(String.valueOf(e.value()))) {
                return false; // "contracts cannot be placed on Iliana"
            }
        }
        for (Statics.Effect e : Statics.of(g, "cannot_have_ranged_weapons")) {
            if (e.minion() == minion && Prims.rangedWeapon(g, card) && !g.name(card).equals(String.valueOf(e.value()))) {
                return false; // Anachronism: "cannot have or use any ranged weapons except the Ivory Bow"
            }
        }
        if (program.tags().contains("haven")
                && g.card(minion).attached.stream().anyMatch(x -> x != card && g.program(x).tags().contains("haven"))) {
            return false; // "a minion may have only one haven" (Body Bag, Highway Haven: RV)
        }
        var md = Game.masterDisciplineOf(program);
        if (md != null && g.isVampire(minion) && g.card(card).host != minion
                && g.has(minion, new com.github.enerccio.vtes.cards.DisciplineLevel(md.discipline(), true))) {
            return false; // a Master: Discipline card can't go on a vampire with the superior level (Absorb the Mind, LSJ 20011205-2)
        }
        long copies = g.card(minion).attached.stream().filter(x -> g.name(x).equals(g.name(card))).count();
        if (program.tags().contains("unique") && copies > 0) {
            return false;
        }
        var mode = program.modes().isEmpty() ? null : program.modes().get(Math.min(g.card(card).mode, program.modes().size() - 1));
        if (mode == null || mode.holdingLimit() == null) {
            return true;
        }
        String tags = mode.holdingLimit().tag();
        if (tags != null) {
            // "a minion may have only 1 vehicle": cards with the tag, whatever their name (Hawg, Helicopter); each of
            // several tags (Polaris Coach: "only one haven and only one vehicle")
            for (String tag : tags.split(",")) {
                if (g.card(minion).attached.stream().filter(x -> x != card && g.program(x).tags().contains(tag)).count()
                        >= mode.holdingLimit().count()) {
                    return false;
                }
            }
            return true;
        }
        return copies < mode.holdingLimit().count();
    }

    @Override
    protected Step step(Game g) {
        if (gainer == -2) {
            gainer = g.action == null || g.combat != null || !(g.action.acting == a || g.action.acting == b) ? -1 : g.action.acting;
            start = gainer < 0 ? 0 : g.card(gainer).counters;
        }
        if (inWindow > 0) {
            int left = inWindow - g.takeGainCut(gainer);
            g.card(gainer).counters += left;
            inWindow = 0;
        }
        if (done && !gainAsked) {
            gainAsked = true;
            inWindow = openGain(g, gainer, start);
            if (inWindow > 0) {
                return AGAIN;
            }
        }
        if (done || !g.isMinion(a) || !g.isMinion(b) || g.card(a).zone != Zone.READY || g.card(b).zone != Zone.READY) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        for (int[] p : new int[][]{{a, b}, {b, a}}) {
            if (g.card(p[0]).counters > 0) {
                options.add(Question.Option.of("blood:" + p[0], "move 1 blood from " + g.name(p[0]) + " to " + g.name(p[1])));
            }
            for (int on : g.card(p[0]).attached) {
                var program = g.program(on);
                boolean movable = CardRegistry.is(program, CardType.EQUIPMENT) || CardRegistry.is(program, CardType.RETAINER);
                if (movable && mayHold(g, on, p[1])) {
                    options.add(Question.Option.of("card:" + on + ":" + p[1], "move " + g.name(on) + " to " + g.name(p[1])));
                }
            }
        }
        if (options.isEmpty()) {
            done = true; // the gain so far, then
            return AGAIN;
        }
        options.add(Question.Option.pass("done"));
        return ask(new Question(g.controller(a), "effect.rearrange", "move blood and cards between " + g.name(a) + " and "
                + g.name(b), options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            done = true;
            return;
        }
        String[] p = chosen.id().split(":");
        if (p[0].equals("blood")) {
            int from = Integer.parseInt(p[1]);
            int to = from == a ? b : a;
            g.card(from).counters--;
            if (g.card(to).counters < g.capacity(to)) {
                g.card(to).counters++;
            }
        } else {
            int card = Integer.parseInt(p[1]);
            int to = Integer.parseInt(p[2]);
            g.putOn(card, to);
            g.log(g.name(card) + " moves to " + g.name(to));
        }
    }

    /**
     * Blood moved one at a time: once the moves are done, what they leave the acting vampire beyond what it had is one gain,
     * put back while its blood_would_gain window is open. Returns the gain now in the window, 0 for none.
     */
    private static int openGain(Game g, int acting, int start) {
        if (acting < 0 || !Game.inPlay(g.card(acting).zone)) {
            return 0;
        }
        int net = g.card(acting).counters - start;
        if (!GainWindow.applies(g, acting, net)) {
            return 0;
        }
        g.card(acting).counters -= net;
        g.push(new GainWindow(acting, net, false));
        return net;
    }

    /**
     * "Force X vampires to abstain ... The affected vampires cannot be older than this reacting vampire" (Kindred
     * Coercion): the reacting minion's controller picks them one at a time; with [DOM], each one's votes may go a way of
     * their choice instead (RTR 19991001: one that hasn't cast is not forced to vote, but may only vote that way).
     */
    static final class Coerce extends Task {
        private final int minion;
        private final int count;
        private final boolean younger;
        private final boolean change;
        private List<Integer> picked = List.of();
        private int pending = -1;

        Coerce(int minion, int count, boolean change) {
            this(minion, count, change, false);
        }

        /** younger: strictly younger than the minion (Kindred Manipulation), not of its capacity or less. */
        Coerce(int minion, int count, boolean change, boolean younger) {
            this(minion, count, change, younger, null);
        }

        /** title: only vampires with that title, of any age (Ellison Humboldt: "a ready prince"). */
        private final String title;

        /** any_age: of any age; not_acting: not the acting minion (Kateline Nadasdy: "a non-acting vampire"). */
        private boolean anyAge;
        private boolean notActing;

        private String sect;

        Coerce(int minion, int count, boolean change, boolean younger, String title, boolean anyAge, boolean notActing) {
            this(minion, count, change, younger, title);
            this.anyAge = anyAge;
            this.notActing = notActing;
        }

        /** sect: only vampires of that sect (Queen Anne: "a younger Camarilla vampire"). */
        Coerce(int minion, int count, boolean change, boolean younger, String title, boolean anyAge, boolean notActing, String sect) {
            this(minion, count, change, younger, title, anyAge, notActing);
            this.sect = sect;
        }

        Coerce(int minion, int count, boolean change, boolean younger, String title) {
            this.title = title;
            this.younger = younger;
            this.minion = minion;
            this.count = count;
            this.change = change;
        }

        /** "Mustafa": only that vampire may be coerced, -1 for any. */
        private int only = -1;

        Coerce only(int v) {
            this.only = v;
            return this;
        }

        @Override
        protected Step step(Game g) {
            ReferendumState r = g.referendum;
            int seat = g.controller(minion);
            if (r != null && pending >= 0) {
                List<Question.Option> ways = List.of(Question.Option.of("way:abstain", "abstain"),
                        Question.Option.of("way:for", "votes for"), Question.Option.of("way:against", "votes against"));
                return ask(new Question(seat, "effect.coerce", g.name(pending) + ": its votes", ways, false));
            }
            if (r == null || picked.size() >= count) {
                return DONE;
            }
            List<Question.Option> options = new ArrayList<>();
            for (PlayerState p : g.players) {
                for (int v : p.zone(Zone.READY)) {
                    if (g.isVampire(v) && !picked.contains(v) && (only < 0 || v == only) && (g.votes(v) > 0 || g.ballots(v) > 0) // a priscus's ballot too (LSJ 19971001)
                            && !(notActing && g.action != null && g.action.acting == v)
                            && (sect == null || sect.equalsIgnoreCase(String.valueOf(g.sect(v))))
                            && (anyAge || (title != null ? title.equalsIgnoreCase(String.valueOf(g.title(v)))
                            : younger ? g.capacity(v) < g.capacity(minion) : g.capacity(v) <= g.capacity(minion)))) {
                        options.add(Question.Option.of("coerce:" + v, g.name(v)));
                    }
                }
            }
            if (options.isEmpty()) {
                return DONE;
            }
            return ask(new Question(seat, "effect.coerce", "a vampire to coerce", options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            ReferendumState r = g.referendum;
            String id = chosen.id();
            if (id.startsWith("coerce:")) {
                int v = Integer.parseInt(id.substring("coerce:".length()));
                List<Integer> p = new ArrayList<>(picked);
                p.add(v);
                picked = List.copyOf(p);
                if (change) {
                    pending = v;
                } else {
                    abstain(g, r, v);
                }
                return;
            }
            int v = pending;
            pending = -1;
            if (id.equals("way:abstain")) {
                abstain(g, r, v);
                return;
            }
            boolean way = id.equals("way:for");
            String source = "minion:" + v;
            if (r.cast.containsKey(source)) {
                r.cast.put(source, way);
                g.log(g.name(v) + "'s votes now go " + (way ? "for" : "against"));
            } else {
                r.forced.put(v, way);
                g.log(g.name(v) + " may only vote " + (way ? "for" : "against"));
            }
        }

        private static void abstain(Game g, ReferendumState r, int v) {
            r.cast.remove("minion:" + v);
            r.abstained.add(v);
            g.log(g.name(v) + " abstains");
        }
    }

    /**
     * "Change the votes and ballots of a Camarilla vampire to votes and ballots of your choice" (Michael Luther): cast
     * already, they now go that way; not yet, it may only cast them that way (as Kindred Coercion [DOM]).
     */
    static final class ChangeVotes extends Task {
        private final int seat;
        private final int vampire;
        /** Only votes and ballots already cast (Distant Friend [dom][pre]). */
        private final boolean castOnly;
        private boolean done;

        ChangeVotes(int seat, int vampire, boolean castOnly) {
            this.seat = seat;
            this.vampire = vampire;
            this.castOnly = castOnly;
        }

        @Override
        protected Step step(Game g) {
            if (done || g.referendum == null) {
                return DONE;
            }
            if (castOnly && !g.referendum.cast.containsKey("minion:" + vampire)) {
                g.log(g.name(vampire) + " has cast no votes to change");
                return DONE;
            }
            return ask(new Question(seat, "effect.coerce", g.name(vampire) + ": its votes and ballots",
                    List.of(Question.Option.of("way:for", "votes for"), Question.Option.of("way:against", "votes against")), false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            done = true;
            ReferendumState r = g.referendum;
            boolean way = chosen.id().equals("way:for");
            String source = "minion:" + vampire;
            if (r.cast.containsKey(source)) {
                r.cast.put(source, way);
                g.log(g.name(vampire) + "'s votes and ballots now go " + (way ? "for" : "against"));
            } else {
                r.forced.put(vampire, way);
                g.log(g.name(vampire) + " may only vote " + (way ? "for" : "against"));
            }
        }
    }

    /**
     * "Choose a Discipline they have at inferior and get +1 level of the chosen Discipline until their next master
     * phase" (Camarilla Vitae Slave): the minion's controller chooses; the level is the vampire's, so it stays if the
     * retainer is burned or stolen (LSJ 19970224).
     */
    static final class Raise extends Task {
        private final int minion;
        private boolean done;

        /** Any Discipline not at superior, until the next unlock phase (Vial of Elder Vitae). */
        private final boolean any;
        /** One another ready vampire of that Methuselah has at superior, for the rest of the game (Nickolai); -1 if not. */
        private int of = -1;
        /** The Disciplines a victim had, read before it burned (Cloak of Blood), for the rest of the game; null if not. */
        private java.util.Set<Discipline> victim;

        Raise(int minion, java.util.Set<Discipline> victim) {
            this(minion, false);
            this.victim = java.util.Set.copyOf(victim);
        }

        Raise(int minion, int of) {
            this(minion, false);
            this.of = of;
        }

        Raise(int minion) {
            this(minion, false);
        }

        Raise(int minion, boolean any) {
            this.minion = minion;
            this.any = any;
        }

        @Override
        protected Step step(Game g) {
            List<Question.Option> options = new ArrayList<>();
            for (Discipline d : Discipline.values()) {
                boolean source = of >= 0 && g.player(of).zone(Zone.READY).stream().anyMatch(v -> v != minion && g.isVampire(v)
                        && g.has(v, new DisciplineLevel(d, true)));
                if (d.kind() == Discipline.Kind.DISCIPLINE && (victim != null ? victim.contains(d)
                        : of >= 0 ? source : any || g.has(minion, new DisciplineLevel(d, false)))
                        && !g.has(minion, new DisciplineLevel(d, true))) {
                    options.add(Question.Option.of("discipline:" + d.name(), d.abbreviation().toUpperCase()));
                }
            }
            if (done || options.isEmpty() || !g.isMinion(minion)) {
                return DONE;
            }
            return ask(new Question(g.controller(minion), "effect.discipline", g.name(minion) + ": choose a Discipline",
                    options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            Discipline d = Discipline.valueOf(chosen.id().substring("discipline:".length()));
            CardInstance c = g.card(minion);
            List<CardInstance.Raised> r = new ArrayList<>(c.raised);
            PlayerState p = g.player(g.controller(minion));
            r.add(of >= 0 || victim != null ? new CardInstance.Raised(d, Integer.MAX_VALUE) : any ? new CardInstance.Raised(d, p.unlocks + 1, true)
                    : new CardInstance.Raised(d, p.masters + 1));
            c.raised = List.copyOf(r);
            g.log(g.name(minion) + " gets +1 level of " + d.abbreviation() + (of >= 0 || victim != null ? " for the rest of the game" : " until the next "
                    + (any ? "unlock" : "master") + " phase"));
            done = true;
        }
    }

    /** "Choose a clan": the card's controller names one, imprinted on the card as its bearer's clan (Clan Impersonation). */
    /** "Choose a Discipline" (Infernal Pact): any Discipline (not Maleficia or Striga, "not a Discipline"). */
    static final class ChooseDiscipline extends Task {
        private final int card;
        private final int count;
        /** Only a Discipline this minion has at the superior level (Field Training), or -1. */
        private final int superiorOf;
        private int chosen;

        ChooseDiscipline(int card, int count) {
            this(card, count, -1);
        }

        ChooseDiscipline(int card, int count, int superiorOf) {
            this(card, count, superiorOf, -1);
        }

        /** Not a Discipline this minion has at the superior level (Sanguine Instruction), or -1. */
        private final int notSuperiorOn;

        ChooseDiscipline(int card, int count, int superiorOf, int notSuperiorOn) {
            this.card = card;
            this.count = count;
            this.superiorOf = superiorOf;
            this.notSuperiorOn = notSuperiorOn;
        }

        @Override
        protected Step step(Game g) {
            if (chosen >= count || !Game.inPlay(g.card(card).zone) && g.card(card).zone != Zone.ON_CARD) {
                return DONE;
            }
            List<Question.Option> options = new ArrayList<>();
            for (com.github.enerccio.vtes.cards.Discipline d : com.github.enerccio.vtes.cards.Discipline.values()) {
                if (d.kind() == com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE
                        && (chosen == 0 || !g.card(card).chosenDisciplines.contains(d.name()))
                        && (superiorOf < 0 || g.has(superiorOf, new com.github.enerccio.vtes.cards.DisciplineLevel(d, true)))
                        && (notSuperiorOn < 0 || !g.has(notSuperiorOn, new com.github.enerccio.vtes.cards.DisciplineLevel(d, true)))) {
                    options.add(Question.Option.of("discipline:" + d.name(), d.toString()));
                }
            }
            if (options.isEmpty()) {
                return DONE;
            }
            return ask(new Question(g.controller(card), "effect.discipline", g.name(card) + ": choose a Discipline", options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            String d = chosen.id().substring("discipline:".length());
            CardInstance c = g.card(card);
            c.chosenDiscipline = d;
            List<String> all = new ArrayList<>(this.chosen == 0 ? List.of() : c.chosenDisciplines);
            all.add(d);
            c.chosenDisciplines = List.copyOf(all);
            g.log(g.name(card) + ": " + chosen.label() + " is chosen");
            this.chosen++;
        }
    }

    static final class ChooseClan extends Task {
        private static final java.util.Set<String> NOT_CLANS = java.util.Set.of("Caitiff", "Avenger", "Defender", "Innocent",
                "Judge", "Martyr", "Redeemer", "Visionary");
        private final int card;
        private final boolean named;
        private boolean done;

        ChooseClan(int card) {
            this(card, false);
        }

        ChooseClan(int card, boolean named) {
            this.card = card;
            this.named = named;
        }

        @Override
        protected Step step(Game g) {
            if (done || !named && g.card(card).zone != Zone.ON_CARD) {
                return DONE;
            }
            List<Question.Option> options = new ArrayList<>();
            for (String c : com.github.enerccio.vtes.cards.Clans.ALL) {
                if (!NOT_CLANS.contains(c)) {
                    options.add(Question.Option.of("clan:" + c, c));
                }
            }
            return ask(new Question(g.controller(card), "effect.clan", g.name(card) + ": choose a clan", options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            String clan = chosen.id().substring("clan:".length());
            if (named) {
                g.card(card).chosenClan = clan;
            } else {
                g.card(card).imprintClan = clan;
            }
            g.log(g.name(card) + ": " + clan + " is chosen");
            done = true;
        }
    }

    /** New Blood's circle: one of the Blood Brother circles in play, or a new one (its own name). */
    /** "You may cancel a maneuver used by the opposing minion" (Rigor Mortis [THN]): asked once each round. */
    static final class CancelManeuver extends Task {
        private final int side;
        /** The minion's optional presses before the maneuver's card: a press it came with goes with it (ANK 20230114). */
        private final int presses;
        private final int continueOnly;
        private boolean done;

        CancelManeuver(int side, int presses, int continueOnly) {
            this.side = side;
            this.presses = presses;
            this.continueOnly = continueOnly;
        }

        @Override
        protected Step step(Game g) {
            CombatState c = g.combat;
            if (done || c == null) {
                return DONE;
            }
            int other = c.minions[1 - side];
            return ask(new Question(g.controller(other), "combat.cancel_maneuver", g.name(c.minions[side]) + " maneuvers",
                    List.of(Question.Option.of("cancel_maneuver", "cancel the maneuver"),
                            Question.Option.pass("let it be")), false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            CombatState c = g.combat;
            done = true;
            if (!chosen.pass()) {
                c.maneuverCancelRound = c.round;
                c.cancelledManeuverCard = c.maneuverCard;
                c.optionalPresses[side] = Math.min(c.optionalPresses[side], presses);
                c.optionalContinueOnly[side] = Math.min(c.optionalContinueOnly[side], continueOnly);
                g.log(g.name(c.minions[side]) + "'s maneuver is cancelled");
                return;
            }
            c.longRange = !c.longRange;
            c.lastManeuver = side;
            g.log(g.name(c.minions[side]) + " maneuvers to " + (c.longRange ? "long" : "close") + " range");
        }
    }

    static final class ChooseCircle extends Task {
        private final int vampire;
        private boolean done;

        ChooseCircle(int vampire) {
            this.vampire = vampire;
        }

        @Override
        protected Step step(Game g) {
            if (done || !Game.inPlay(g.card(vampire).zone)) {
                return DONE;
            }
            java.util.TreeSet<String> circles = new java.util.TreeSet<>();
            for (int i = 0; i < g.cards.size(); i++) {
                String c = i == vampire ? null : Statics.circle(g, i);
                if (c != null && Game.inPlay(g.card(i).zone)) {
                    circles.add(c);
                }
            }
            List<Question.Option> options = new ArrayList<>();
            for (String c : circles) {
                options.add(Question.Option.of("circle:" + c, c + " Circle"));
            }
            // the "unique circle of one" of any vampire with no circle, another New Blood included (ANK 20211113)
            for (int i = 0; i < g.cards.size(); i++) {
                if (i != vampire && g.isVampire(i) && g.card(i).zone == Zone.READY && Statics.circle(g, i) == null) {
                    options.add(Question.Option.of("one:" + i, g.name(i) + "'s circle of one"));
                }
            }
            options.add(Question.Option.of("circle:" + g.name(vampire), "a circle of " + g.name(vampire) + "'s own"));
            return ask(new Question(g.controller(vampire), "effect.circle", g.name(vampire) + ": choose a circle", options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            String circle;
            if (chosen.id().startsWith("one:")) {
                int other = Integer.parseInt(chosen.id().substring(4));
                circle = g.name(other) + " #" + other;
                g.card(other).circle = circle;
            } else {
                circle = chosen.id().substring("circle:".length());
            }
            g.card(vampire).circle = circle;
            g.log(g.name(vampire) + " joins the " + circle + " Circle");
            done = true;
        }
    }

    /**
     * "Each Methuselah can rearrange the equipment on his or her ready minions" (Nod): one card at a time, to another of
     * their ready minions that may hold it, until done.
     */
    static final class Equipment extends Task {
        private final int seat;
        private boolean done;
        /**
         * "Choose for each equipment which minion will receive it, then transfer all the equipment accordingly"
         * (ANK 20190617-1): the destinations chosen so far, the moves made together once done, so a holding limit is
         * checked against the result (two vehicles swapped).
         */
        private java.util.LinkedHashMap<Integer, Integer> plan = new java.util.LinkedHashMap<>();

        Equipment(int seat) {
            this.seat = seat;
        }

        @Override
        protected Step step(Game g) {
            if (done || g.player(seat).ousted) {
                if (!plan.isEmpty()) {
                    // all at once: each lands where it was sent if that minion may hold it with the rest moved
                    java.util.Map<Integer, Integer> from = new java.util.HashMap<>();
                    for (int on : plan.keySet()) {
                        from.put(on, g.card(on).host);
                        g.card(g.card(on).host).attached.remove(Integer.valueOf(on));
                    }
                    for (var e : plan.entrySet()) {
                        int on = e.getKey();
                        g.card(from.get(on)).attached.add(on); // back in place for the move
                        if (mayHold(g, on, e.getValue())) {
                            g.putOn(on, e.getValue());
                            g.log(g.name(on) + " moves to " + g.name(e.getValue()));
                        }
                    }
                    plan = new java.util.LinkedHashMap<>();
                }
                return DONE;
            }
            List<Integer> ready = g.player(seat).zone(Zone.READY).stream().filter(g::isMinion).toList();
            List<Question.Option> options = new ArrayList<>();
            for (int from : ready) {
                for (int on : g.card(from).attached) {
                    if (!CardRegistry.is(g.program(on), CardType.EQUIPMENT) || g.unmovable(on) || plan.containsKey(on)) {
                        continue;
                    }
                    for (int to : ready) {
                        if (to != from && mayHoldPlanned(g, on, to)) {
                            options.add(Question.Option.of("card:" + on + ":" + to, "move " + g.name(on) + " to " + g.name(to)));
                        }
                    }
                }
            }
            if (options.isEmpty()) {
                done = true;
                return AGAIN;
            }
            options.add(Question.Option.pass("done"));
            return ask(new Question(seat, "effect.rearrange", "rearrange the equipment on your ready minions", options, false));
        }

        /** May the minion hold the card once the moves planned so far are made? */
        private boolean mayHoldPlanned(Game g, int card, int minion) {
            List<Integer> attached = g.card(minion).attached;
            List<Integer> saved = new ArrayList<>(attached);
            // the equipment already there may still be sent elsewhere: only what is planned to arrive counts
            attached.removeIf(on -> CardRegistry.is(g.program(on), CardType.EQUIPMENT) && !g.unmovable(on));
            for (var e : plan.entrySet()) {
                if (e.getValue() == minion) {
                    attached.add(e.getKey());
                }
            }
            try {
                return mayHold(g, card, minion);
            } finally {
                attached.clear();
                attached.addAll(saved);
            }
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            if (chosen.pass()) {
                done = true;
                return;
            }
            String[] p = chosen.id().split(":");
            var next = new java.util.LinkedHashMap<>(plan); // a task's values are replaced, never changed (shallow copies)
            next.put(Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            plan = next;
        }
    }

    /**
     * "Move any amount of blood and equipment among the Blood Brothers in this circle" (Redistribution): its controller's
     * ready Blood Brothers of the minion's circle, one blood or one equipment at a time, until done.
     */
    static final class Circle extends Task {
        private final int minion;
        private boolean done;
        private int gainer = -2;
        private int start;
        private boolean gainAsked;
        private int inWindow;

        Circle(int minion) {
            this.minion = minion;
        }

        private List<Integer> members(Game g) {
            List<Integer> out = new ArrayList<>();
            String circle = Statics.circle(g, minion);
            for (int v : g.player(g.controller(minion)).zone(Zone.READY)) {
                if (g.isVampire(v) && g.clans(v).contains("Blood Brother")
                        && (v == minion || circle != null && circle.equals(Statics.circle(g, v)))) {
                    out.add(v);
                }
            }
            return out;
        }

        @Override
        protected Step step(Game g) {
            if (gainer == -2) {
                gainer = g.action == null || g.combat != null || !(members(g).contains(g.action.acting)) ? -1 : g.action.acting;
                start = gainer < 0 ? 0 : g.card(gainer).counters;
            }
            if (inWindow > 0) {
                int left = inWindow - g.takeGainCut(gainer);
                g.cutMovedBlood(gainer, minion, inWindow - left);
                g.card(gainer).counters += left;
                inWindow = 0;
            }
            if (done && !gainAsked) {
                gainAsked = true;
                inWindow = openGain(g, gainer, start);
                if (inWindow > 0) {
                    return AGAIN;
                }
            }
            if (done || g.card(minion).zone != Zone.READY) {
                return DONE;
            }
            List<Integer> m = members(g);
            List<Question.Option> options = new ArrayList<>();
            for (int from : m) {
                for (int to : m) {
                    if (from == to) {
                        continue;
                    }
                    if (g.card(from).counters > 0) {
                        options.add(Question.Option.of("blood:" + from + ":" + to, "move 1 blood from " + g.name(from) + " to " + g.name(to)));
                    }
                    for (int on : g.card(from).attached) {
                        if (CardRegistry.is(g.program(on), CardType.EQUIPMENT) && mayHold(g, on, to)) {
                            options.add(Question.Option.of("card:" + on + ":" + to, "move " + g.name(on) + " to " + g.name(to)));
                        }
                    }
                }
            }
            if (options.isEmpty()) {
                done = true; // the gain so far, then
                return AGAIN;
            }
            options.add(Question.Option.pass("done"));
            return ask(new Question(g.controller(minion), "effect.redistribute", "move blood and equipment among the circle",
                    options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            if (chosen.pass()) {
                done = true;
                return;
            }
            String[] p = chosen.id().split(":");
            int to = Integer.parseInt(p[2]);
            if (p[0].equals("blood")) {
                int from = Integer.parseInt(p[1]);
                g.card(from).counters--;
                if (g.card(to).counters < g.capacity(to)) {
                    g.card(to).counters++;
                    g.movedBlood(to, minion);
                }
            } else {
                int card = Integer.parseInt(p[1]);
                g.putOn(card, to);
                g.log(g.name(card) + " moves to " + g.name(to));
            }
        }
    }

}
