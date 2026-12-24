package com.github.enerccio.vtes.dsl.ir;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;

import java.util.List;

/**
 * The compiled card program: what the engine interprets. Every name is resolved to a catalog entry, every expression
 * is typed, named arguments are in parameter order (null for a left-out optional one), and card-level members are
 * merged into each mode. Immutable; safe to share between engine copies.
 */
public final class Ir {

    private Ir() {
    }

    /** All compiled cards plus the script-set version, recorded in game logs so a replay can detect script changes. */
    public record ScriptSet(List<CardProgram> cards, String version) {
    }

    /**
     * @param version  hash of the card's script text; changes whenever the script does
     * @param nativeId the Java implementation that replaces the script (escape hatch), or null
     * @param draft    its draft effect, null for none; the modes are among {@code modes} only in a program {@link #withDraft}
     */
    public record CardProgram(int id, String name, String file, String version, Traits traits, List<String> tags,
                              List<ModeProgram> modes, String nativeId, List<RulingNote> rulings, Draft draft) {

        public CardProgram(int id, String name, String file, String version, Traits traits, List<String> tags,
                           List<ModeProgram> modes, String nativeId, List<RulingNote> rulings) {
            this(id, name, file, version, traits, tags, modes, nativeId, rulings, null);
        }

        /** The card in a game with draft effects: the modes of its draft block after its own. The card itself when it has none. */
        public CardProgram withDraft() {
            if (draft == null || drafted()) {
                return this;
            }
            List<ModeProgram> all = new java.util.ArrayList<>(modes);
            all.addAll(draft.modes());
            return new CardProgram(id, name, file, version + "+draft", traits, tags, List.copyOf(all), nativeId, rulings,
                    new Draft(draft.text(), draft.modes(), traits, tags));
        }

        /** Whether its draft effect can be used. */
        public boolean drafted() {
            return draft != null && draft.printed() != null;
        }

        /** The number of modes the card has without its draft effect: they come first. */
        public int ownModes() {
            return drafted() ? modes.size() - draft.modes().size() : modes.size();
        }

        /** The card as it is played, or in play, in the mode with that index: a draft mode has its own requirement, costs and tags. */
        public CardProgram as(int mode) {
            return drafted() ? as(mode < 0 || mode >= modes.size() ? null : modes.get(mode)) : this;
        }

        /** The same for one of its modes. */
        public CardProgram as(ModeProgram mode) {
            if (!drafted()) {
                return this;
            }
            boolean own = mode == null || mode.traits() == null;
            Traits t = own ? draft.printed() : mode.traits();
            return t == traits ? this : new CardProgram(id, name, file, version, t, own ? draft.printedTags() : mode.tags(), modes, nativeId, rulings, draft);
        }

        /** What the card says in this game: its text, and its draft text when that can be used. */
        public String says() {
            String own = drafted() ? draft.printed().text() : traits.text();
            return drafted() ? own + "\nDraft effect: " + draftText() : own;
        }

        /** What the draft block says; in words for an empty one. */
        public String draftText() {
            return draft.text().isEmpty() ? "playable as printed without its requirements." : draft.text();
        }
    }

    /**
     * A card's {@code draft} block: an effect printed for limited play, used only in a game with draft effects.
     *
     * @param text        what the card says, empty for a card with the mark and no text
     * @param modes       each with its {@link ModeProgram#traits}
     * @param printed     the card's own traits in a program {@link CardProgram#withDraft}, else null
     * @param printedTags the card's own tags there, else null
     */
    public record Draft(String text, List<ModeProgram> modes, Traits printed, List<String> printedTags) {
    }

    /**
     * The card's data, from its {@code traits} block. The script is the source of truth; the CSV is only imported.
     * Unset fields are null (or empty).
     *
     * @param text         what the card says, without the marks that only say how it is drawn ({@link com.github.enerccio.vtes.dsl.CardMarkup})
     * @param poolCost     "2", "X", or null; likewise blood and conviction
     * @param clans        library: the required clan, any of them; crypt: the vampire's clan
     * @param disciplines  library: the required disciplines, any one group (each group needed together); crypt and
     *                     allies: one group, the disciplines it has
     * @param requirement  a play requirement not yet written as {@code requires} (raw CSV wording)
     * @param group        crypt group, "ANY" for any group
     * @param marked       the text as it is written, when that has marks or {@code [D]}; null when it is {@code text}
     */
    public record Traits(List<CardType> types, String text, String poolCost, String bloodCost, String convictionCost,
                         boolean burnOption, List<String> clans, List<List<DisciplineLevel>> disciplines, String requirement,
                         Integer capacity, String sect, String title, String city, String group, boolean advanced,
                         Integer life, Integer strength, Integer bleed, Integer playsAsCapacity, String path, String marked) {

        public Traits(List<CardType> types, String text, String poolCost, String bloodCost, String convictionCost,
                      boolean burnOption, List<String> clans, List<List<DisciplineLevel>> disciplines, String requirement,
                      Integer capacity, String sect, String title, String city, String group, boolean advanced,
                      Integer life, Integer strength, Integer bleed, Integer playsAsCapacity, String path) {
            this(types, text, poolCost, bloodCost, convictionCost, burnOption, clans, disciplines, requirement, capacity, sect, title, city,
                    group, advanced, life, strength, bleed, playsAsCapacity, path, null);
        }

        /** The text as the script has it, with its marks: only for drawing the card and for writing it. */
        public String written() {
            return marked == null ? text : marked;
        }

        public boolean crypt() {
            return types.stream().anyMatch(CardType::crypt);
        }
    }

    public record RulingNote(String reference, String note) {
    }

    /**
     * Which mode of the card is played: the discipline levels it requires (all of them), the card type it is played as
     * (null: any of the card's types), and a label to tell same-selector modes apart.
     */
    public record Selector(List<DisciplineLevel> disciplines, CardType type, String label) {
        public static final Selector BASIC = new Selector(List.of(), null, null);
    }

    /** @param traits the card's data in this mode of a draft block (its requirement, costs, life); null for a mode of the card's own */
    public record ModeProgram(Selector selector, List<String> tags, Play play, List<StaticEffect> statics,
                              List<Trigger> triggers, List<Ability> abilities, List<Strike> strikes, HoldingLimit holdingLimit, Traits traits) {

        public ModeProgram(Selector selector, List<String> tags, Play play, List<StaticEffect> statics,
                           List<Trigger> triggers, List<Ability> abilities, List<Strike> strikes, HoldingLimit holdingLimit) {
            this(selector, tags, play, statics, triggers, abilities, strikes, holdingLimit, null);
        }
    }

    /**
     * How a card (or ability, or strike) is used.
     *
     * @param when      the window it is used in, null for the card type's default window
     * @param condition the {@code when ... if} condition, checked in the window
     * @param requires  extra requirements beyond the CSV's (disciplines, clan and vteslibmeta requirements come from data)
     * @param act       non-null when using it is an action of its own
     * @param terms     political action: choosing the terms (after the action succeeds, Rulebook p. 27)
     * @param passes    political action: what a successful referendum does; sees the bindings of {@code terms}
     */
    public record Play(TimingUse when, Expr condition, Expr requires, List<Target> targets, Effect cost, Effect effect,
                       Act act, Effect terms, Effect passes, TimingUse replaceUntil, List<Limit> limits) {
    }

    public record Ability(String label, Expr by, Play play, List<StaticEffect> statics) {
    }

    /**
     * A strike a card provides.
     *
     * @param abilities abilities that come with this strike, used before strikes are chosen: a maneuver (".44 Magnum: 2R
     *                  damage, with 1 optional maneuver each combat") or setting the range (Sniper Rifle). Using one chooses
     *                  this strike: the minion is committed to it as its initial strike of the round, can't use another strike
     *                  card or weapon's maneuver that round (Rulebook pp. 29-30), and does not strike at all if the strike
     *                  then becomes unusable (FAQ p. 47, .44 Magnum: Immortal Grapple). An effect played later that allows not
     *                  striking still applies (Sniper Rifle, LSJ 20071017). Such an ability is unusable when the strike
     *                  could not be used this round, the range aside (G00024, LSJ 20021028). Additional strikes are free.
     */
    public record Strike(String label, String range, Play play, List<Ability> abilities) {
    }

    public record StaticEffect(TimingUse during, Expr condition, Effect body) {
    }

    public record Trigger(TimingUse on, Expr condition, Effect body) {
    }

    public record TimingUse(Timing timing, List<Expr> args) {
    }

    /** Chosen as the card is played. {@code hidden}: not revealed to the other players (Govern the Unaligned). */
    public record Target(String name, Type type, Expr zone, Expr where, boolean hidden) {
    }

    /**
     * @param at the target Methuselah of a directed action, chosen as the action is announced; null for the default
     *           (a bleed: your prey, Rulebook p. 20). Never yourself ("You can never bleed yourself", p. 20).
     */
    public record Act(String kind, boolean directed, Target at, Effect modifiers) {
    }

    public record Limit(int count, String scope, String subject, String sharedTag) {
    }

    public record HoldingLimit(int count, String tag) {
    }

    // ---- effects ------------------------------------------------------------------------------------------------

    public sealed interface Effect {
    }

    /** Separate sentences: in order, each a full event through the pipeline (ENGINE-CONV-002). */
    public record Seq(List<Effect> steps) implements Effect {
        public static final Seq EMPTY = new Seq(List.of());
    }

    /** Effects joined by "and": one event batch, all or nothing if the scope ends first (ENGINE-CONV-002). */
    public record Together(List<Effect> parts) implements Effect {
    }

    public record If(Expr condition, Effect then, Effect otherwise) implements Effect {
    }

    /** A decision. {@code by}: who chooses (null: the card's controller). {@code body} null: binds for the rest. */
    public record Choose(String name, Type type, Expr zone, Expr where, Expr by, Effect body) implements Effect {
    }

    /** Over every matching object at once (one batch). */
    public record ForEach(String name, Type type, Expr zone, Expr where, Effect body) implements Effect {
    }

    public record Let(String name, Expr value) implements Effect {
    }

    /**
     * An optional effect ("may", "can"): a decision of the controller (docs/design.md, Optional effects), or of
     * {@code by} when it is not null ("that Methuselah can ...").
     */
    public record May(Effect body, Expr by) implements Effect {
        public May(Effect body) {
            this(body, null);
        }
    }

    /** The controller (or {@code by}, when not null: "that Methuselah burns 1 pool unless ...") picks one option. */
    public record Either(List<Effect> options, Expr by) implements Effect {
        public Either(List<Effect> options) {
            this(options, null);
        }
    }

    /** Modifiers, triggers and grants that hold for the scope. */
    public record Lasting(String scope, Effect body) implements Effect {
    }

    /** A delayed trigger, alive while the enclosing scope is. */
    public record On(TimingUse timing, Expr condition, Effect body) implements Effect {
    }

    public record Grant(Ability ability) implements Effect {
    }

    public record Invoke(Primitive primitive, List<Expr> args) implements Effect {
    }

    // ---- expressions --------------------------------------------------------------------------------------------

    public sealed interface Expr {
        Type type();
    }

    /** A literal or a named constant: Integer, Boolean, String, DisciplineLevel, CardType, or a tag/clan/... name. */
    public record Const(Object value, Type type) implements Expr {
    }

    /** A bound name: {@code self}, {@code you}, {@code this}, window bindings, targets, choices, lets. */
    public record Var(String name, Type type) implements Expr {
    }

    public record Prop(Expr target, Property property, List<Expr> args) implements Expr {
        @Override
        public Type type() {
            return property.result();
        }
    }

    public record Query(Primitive primitive, List<Expr> args) implements Expr {
        @Override
        public Type type() {
            return primitive.result();
        }
    }

    /** {@code op}: "-" (INT) or "not" (BOOL). */
    public record Unary(String op, Expr operand, Type type) implements Expr {
    }

    /** {@code op}: + - * / (INT), == != < <= > >= (BOOL), and / or (BOOL). */
    public record Binary(String op, Expr left, Expr right, Type type) implements Expr {
    }

    public record In(Expr value, List<Expr> options) implements Expr {
        @Override
        public Type type() {
            return Type.BOOL;
        }
    }
}
