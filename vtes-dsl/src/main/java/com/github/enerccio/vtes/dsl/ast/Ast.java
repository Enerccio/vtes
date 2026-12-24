package com.github.enerccio.vtes.dsl.ast;

import java.util.List;

/**
 * The parsed, unchecked form of a script: one record per grammar construct, each with its source position. Names are
 * plain strings here; the {@link com.github.enerccio.vtes.dsl.compile.Compiler} resolves and type-checks them into the IR.
 */
public final class Ast {

    private Ast() {
    }

    public record Pos(String file, int line, int column) {
        @Override
        public String toString() {
            return file + ":" + line + ":" + column;
        }
    }

    /** {@code source} is the exact text of the declaration, hashed into the card's script version. */
    public record CardDecl(Pos pos, int id, String name, List<Member> members, String source) {
    }

    // ---- members ------------------------------------------------------------------------------------------------

    public sealed interface Member {
        Pos pos();
    }

    public record Tags(Pos pos, List<String> tags) implements Member {
    }

    /** The card's data: {@code traits { type: [COMBAT] capacity: 8 ... }}. */
    public record Traits(Pos pos, List<Trait> traits) implements Member {
    }

    /**
     * One trait. Either {@code brackets} (groups of brackets side by side, the groups separated by commas) or
     * {@code values} (comma-separated expressions) is set, the other is null.
     */
    public record Trait(Pos pos, String name, List<List<String>> brackets, List<Expr> values) {
    }

    /** {@code mode [cel][pre] "label" { ... }}: selectors are the bracket texts without the brackets. */
    public record Mode(Pos pos, List<String> selectors, String label, List<Member> members) implements Member {
    }

    /**
     * {@code mode [cel] as [aus] { ... }} in a draft block: the mode with the {@code base} markers once more, for another requirement.
     *
     * @param base    the markers (and {@code baseLabel}) of the mode it repeats; empty with {@code word}
     * @param word    {@code above}: the card's only mode, null when the mode is named
     * @param members what is different
     */
    public record Repeat(Pos pos, List<String> selectors, String label, List<String> base, String baseLabel, String word,
                         List<Member> members) implements Member {
    }

    /** {@code draft { text: """...""" mode ... }}: what the card can do besides in a game with draft effects. */
    public record Draft(Pos pos, List<Trait> traits, List<Member> members) implements Member {
    }

    public record Requires(Pos pos, Expr condition) implements Member {
    }

    public record When(Pos pos, TimingRef timing, Expr condition) implements Member {
    }

    public record Target(Pos pos, String name, String type, Expr zone, Expr where, boolean hidden) implements Member {
    }

    public record Cost(Pos pos, Block block) implements Member {
    }

    public record Effect(Pos pos, Block block) implements Member {
    }

    public record Terms(Pos pos, Block block) implements Member {
    }

    public record Passes(Pos pos, Block block) implements Member {
    }

    /**
     * {@code act bleed directed { bleed(+1) }}: the card (or ability) is an action of that kind. {@code at}: the target
     * Methuselah of a directed action, when it is not the default (Kindred Spirits: {@code at m: methuselah where m != you}).
     */
    public record Act(Pos pos, String kind, String direction, Target at, Block modifiers) implements Member {
    }

    public record Replace(Pos pos, TimingRef until) implements Member {
    }

    public record Limit(Pos pos, int count, String scope, String subject, String sharedTag) implements Member {
    }

    public record HoldingLimit(Pos pos, int count, String tag) implements Member {
    }

    public record Static(Pos pos, TimingRef during, Expr condition, Block block) implements Member {
    }

    public record Trigger(Pos pos, TimingRef timing, Expr condition, Block block) implements Member {
    }

    public record Ability(Pos pos, String label, List<Member> members) implements Member {
    }

    public record Strike(Pos pos, String label, List<Member> members) implements Member {
    }

    public record Range(Pos pos, String range) implements Member {
    }

    public record By(Pos pos, Expr who) implements Member {
    }

    public record Ruling(Pos pos, String reference, String note) implements Member {
    }

    public record Native(Pos pos, String id) implements Member {
    }

    public record TimingRef(Pos pos, String name, List<Arg> args) {
    }

    // ---- statements ---------------------------------------------------------------------------------------------

    public record Block(Pos pos, List<Stmt> statements) {
    }

    public sealed interface Stmt {
        Pos pos();
    }

    public record CallStmt(Pos pos, Call call) implements Stmt {
    }

    public record Together(Pos pos, Block block) implements Stmt {
    }

    /** {@code otherwise} is null, or a block (an else-if is a block holding one If). */
    public record If(Pos pos, Expr condition, Block then, Block otherwise) implements Stmt {
    }

    /** {@code body} null: the choice binds for the rest of the enclosing block. */
    public record Choose(Pos pos, String name, String type, Expr zone, Expr where, Expr by, Block body) implements Stmt {
    }

    public record ForEach(Pos pos, String name, String type, Expr zone, Expr where, Block body) implements Stmt {
    }

    public record Let(Pos pos, String name, Expr value) implements Stmt {
    }

    /** {@code by}: who decides (null: the card's controller). */
    public record May(Pos pos, Expr by, Block block) implements Stmt {
    }

    public record Either(Pos pos, Expr by, List<Block> options) implements Stmt {
    }

    public record Lasting(Pos pos, String scope, Block block) implements Stmt {
    }

    public record On(Pos pos, TimingRef timing, Expr condition, Block block) implements Stmt {
    }

    public record Grant(Pos pos, String label, List<Member> members) implements Stmt {
    }

    // ---- expressions --------------------------------------------------------------------------------------------

    public record Call(Pos pos, String name, List<Arg> args) {
    }

    /** {@code name} is null for a positional argument. */
    public record Arg(Pos pos, String name, Expr value) {
    }

    public sealed interface Expr {
        Pos pos();
    }

    public record IntLit(Pos pos, int value) implements Expr {
    }

    public record StrLit(Pos pos, String value) implements Expr {
    }

    public record BoolLit(Pos pos, boolean value) implements Expr {
    }

    /** {@code [aus]}: a discipline level (the only bracket allowed in expressions). */
    public record BracketLit(Pos pos, String text) implements Expr {
    }

    public record TagLit(Pos pos, String tag) implements Expr {
    }

    public record Name(Pos pos, String name) implements Expr {
    }

    public record CallExpr(Pos pos, Call call) implements Expr {
    }

    /** {@code target.name} or {@code target.name(args)}; {@code args} is null for a plain property. */
    public record Access(Pos pos, Expr target, String name, List<Arg> args) implements Expr {
    }

    public record Unary(Pos pos, String op, Expr operand) implements Expr {
    }

    public record Binary(Pos pos, String op, Expr left, Expr right) implements Expr {
    }

    public record In(Pos pos, Expr value, List<Expr> options) implements Expr {
    }
}
