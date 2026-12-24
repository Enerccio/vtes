package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.CardMarkup;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.grammar.VtesLexer;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What a custom card's script may not do, beyond the {@link ScriptChecks} of every card: it comes from a user of the server and
 * runs in the server's process (docs/custom-cards.md, Trust). {@link #before} reads the tokens only, and stops what the parser
 * itself could not take; {@link #check} looks at the parsed card. What no check foresees is left to the engine's work limit.
 */
public final class CustomChecks {

    /** Custom cards have ids from here on: VEKN's go up to 2xxxxx, the tests' are 999xxx. */
    public static final int FIRST_ID = 1_000_000;
    /** The last one: a deck's card and count are packed into one int in places (id times 256). */
    public static final int LAST_ID = (1 << 23) - 1;

    static final int CHARACTERS = 20_000;
    /** More of them help nobody. */
    static final int MESSAGES = 20;
    static final int BRACKETS = 40;
    static final int OPERATORS = 200;
    static final int ELSE_IFS = 40;
    static final int NUMBER = 999;
    static final int NAME = 60;
    static final int STRING = 200;
    static final int TEXT = 2_000;
    static final int MODES = 12;
    static final int COMBINED_MODES = 4;
    static final int PARTS = 20;
    static final int STATEMENTS = 300;
    /** Each {@code for each} multiplies the work; a {@code choose} asks. */
    static final int NESTED_EACH = 3;
    static final int NESTED_CHOICES = 6;
    static final int TARGETS = 4;
    static final int TAGS = 20;
    static final int DISCIPLINES = 12;
    static final int CLANS = 12;
    static final int CAPACITY = 11;
    static final int PRINTED = 20;

    /** The types an {@code act} can stand on; an action modifier can have a mode that is an action (Consign to Oblivion). */
    private static final Set<CardType> PLAYED_BY_ACTION = Set.of(CardType.ACTION, CardType.ACTION_MODIFIER, CardType.POLITICAL_ACTION, CardType.EQUIPMENT, CardType.ALLY, CardType.RETAINER);
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d{5,}");

    private CustomChecks() {
    }

    // ---- before parsing -----------------------------------------------------------------------------------------

    /** What the tokens show already; with an error among them the script must not be parsed. */
    public static List<Diagnostic> before(String file, String source) {
        List<Diagnostic> out = new ArrayList<>();
        if (source.length() > CHARACTERS) {
            out.add(Diagnostic.error(new Ast.Pos(file, 1, 1), "the script has " + source.length() + " characters, at most "
                    + CHARACTERS + " are allowed"));
            return out;
        }
        return tokens(file, source, true);
    }

    /** What the parser itself could not take: brackets, operators and 'else if' in too great numbers. */
    static List<Diagnostic> shape(String file, String source) {
        return tokens(file, source, false);
    }

    /** @param words whether the numbers and the texts in quotes are looked at too */
    private static List<Diagnostic> tokens(String file, String source, boolean words) {
        List<Diagnostic> out = new ArrayList<>();
        VtesLexer lexer = new VtesLexer(CharStreams.fromString(source, file));
        lexer.removeErrorListeners();
        int depth = 0;
        int operators = 0;
        int elseIfs = 0;
        String last = "";
        String beforeLast = "";
        boolean ended = false; // the last token can end an expression
        for (Token t = lexer.nextToken(); t.getType() != Token.EOF; t = lexer.nextToken()) {
            String s = t.getText();
            boolean operator = isOperator(s);
            boolean begins = !operator && !isPunctuation(s);
            if (begins && ended || s.equals("{") || s.equals("}") || s.equals(";")) {
                operators = 0; // no operator between two operands: another expression
            }
            if (operator && ++operators == OPERATORS + 1) {
                out.add(error(file, t, "the expression is too long: at most " + OPERATORS + " operators"));
                return out;
            }
            switch (s) {
                case "(", "{" -> {
                    if (++depth > BRACKETS) {
                        out.add(error(file, t, "brackets are nested more than " + BRACKETS + " deep"));
                        return out;
                    }
                }
                case ")", "}" -> depth--;
                case "if" -> {
                    if (last.equals("else") && ++elseIfs > ELSE_IFS) {
                        out.add(error(file, t, "more than " + ELSE_IFS + " 'else if'"));
                        return out;
                    }
                }
                default -> {
                }
            }
            if (words && t.getType() == VtesLexer.INT && !last.equals("card") && (s.length() > 9 || Integer.parseInt(s) > NUMBER)) {
                out.add(error(file, t, "the number " + shortened(s) + " is too large: at most " + NUMBER));
            }
            if (words && t.getType() == VtesLexer.STRING && s.length() > STRING + 2) {
                out.add(error(file, t, "the text in quotes is too long: at most " + STRING + " characters"));
            }
            // the engine joins these to a counter's kind and to what a card does
            if (words && t.getType() == VtesLexer.STRING && (s.contains("@") || s.contains("|"))) {
                out.add(error(file, t, "'@' and '|' are not allowed in quotes"));
            }
            if (words && t.getType() == VtesLexer.TEXT && !(depth == 2 && last.equals(":") && beforeLast.equals("text"))) {
                out.add(error(file, t, "only the card's text stands in three quotes"));
            }
            if (out.size() >= MESSAGES) {
                return out;
            }
            ended = begins || s.equals(")");
            beforeLast = last;
            last = s;
        }
        return out;
    }

    private static boolean isOperator(String s) {
        return switch (s) {
            case "+", "-", "*", "/", "<", "<=", ">", ">=", "==", "!=", ".", "and", "or", "not", "in" -> true;
            default -> false;
        };
    }

    private static boolean isPunctuation(String s) {
        return switch (s) {
            case "(", ")", "{", "}", ",", ":", ";", "=", "#" -> true;
            default -> false;
        };
    }

    private static Diagnostic error(String file, Token t, String message) {
        return Diagnostic.error(new Ast.Pos(file, t.getLine(), t.getCharPositionInLine() + 1), message);
    }

    private static String shortened(String s) {
        return s.length() > 20 ? s.substring(0, 20) + "..." : s;
    }

    // ---- the parsed card ----------------------------------------------------------------------------------------

    /**
     * @param id    the card's own number, which the script's first line must have
     * @param crypt whether the card was begun as a crypt card, null when that is open
     */
    public static void check(Ast.CardDecl decl, Ir.CardProgram program, int id, Boolean crypt, List<Diagnostic> out) {
        if (decl.id() != id) {
            out.add(Diagnostic.error(decl.pos(), "the card's number is " + id + ", not " + decl.id()));
        }
        nameProblem(decl.name()).ifPresent(p -> out.add(Diagnostic.error(decl.pos(), p)));
        traits(decl, program.traits(), crypt, out);
        List<Ast.Mode> modes = new ArrayList<>(decl.members().stream().filter(Ast.Mode.class::isInstance).map(Ast.Mode.class::cast).toList());
        draft(decl, program, modes, out);
        int allowed = program.tags().contains("combine_modes") || program.modes().stream().anyMatch(m -> m.tags().contains("combine_modes"))
                ? COMBINED_MODES : MODES;
        if (modes.size() > allowed) {
            out.add(Diagnostic.error(modes.get(allowed).pos(), "the card has " + modes.size() + " modes, at most " + allowed
                    + (allowed == MODES ? " are allowed" : " are allowed with combine_modes")));
        }
        for (Ast.Mode m : modes) {
            if (m.selectors().size() > DISCIPLINES) {
                out.add(Diagnostic.error(m.pos(), "a mode has at most " + DISCIPLINES + " markers"));
            }
        }
        long tags = program.modes().stream().flatMap(m -> m.tags().stream()).distinct().count();
        if (tags > TAGS || program.tags().size() > TAGS) {
            out.add(Diagnostic.error(decl.pos(), "the card has too many tags: at most " + TAGS));
        }
        if (Collections.disjoint(program.traits().types(), PLAYED_BY_ACTION) && !program.traits().types().isEmpty()) {
            act(decl.members()).ifPresent(a -> out.add(Diagnostic.warning(a.pos(), "'act' says that playing the card is an action, but its type is "
                    + String.join(" and ", program.traits().types().stream().map(t -> "[" + t.csvName().toUpperCase(Locale.ROOT) + "]").toList()) + ": nobody can play it so")));
        }
        new Walk(out).members(decl.members(), 0, 0);
        neverUsed(decl, program, out);
    }

    /** Cards that are used once and gone: a master card or an event with something to do later stays in play by itself. */
    private static final Set<CardType> USED_ONCE = Set.of(CardType.ACTION, CardType.ACTION_MODIFIER, CardType.REACTION, CardType.COMBAT, CardType.POLITICAL_ACTION);
    /** What keeps the card that does it in play. */
    private static final Set<String> STAYS = Set.of("put_in_play", "put_on", "become_ally", "become_vampire");

    /**
     * Warns of an ability, a static or a trigger that needs the card in play, on a card that never stays there: one that speaks of its bearer, is an
     * action of its own, or waits for a phase. What works during the card's own action or combat is right without that (False Resonance).
     */
    private static void neverUsed(Ast.CardDecl decl, Ir.CardProgram program, List<Diagnostic> out) {
        if (program.traits().types().isEmpty() || !USED_ONCE.containsAll(program.traits().types())) {
            return;
        }
        boolean[] stays = {false};
        look(program.modes(), o -> stays[0] |= o instanceof Ir.Invoke i && STAYS.contains(i.primitive().name()) && i.args().contains(new Ir.Var("self", Type.CARD)));
        if (stays[0]) {
            return;
        }
        for (Ir.ModeProgram m : program.modes()) {
            String what = Stream.of(m.abilities().stream().filter(a -> a.play().act() != null || later(a.play().when()) || bearer(a)).map(a -> a.label() == null ? "its ability" : "the ability \"" + a.label() + "\""),
                            m.statics().stream().filter(x -> later(x.during()) || bearer(x)).map(x -> "its 'static'"),
                            m.triggers().stream().filter(x -> later(x.on()) || bearer(x)).map(x -> "its 'on'")).flatMap(x -> x).findFirst().orElse(null);
            if (what != null) {
                out.add(Diagnostic.warning(decl.pos(), "the card goes to the ash heap once it is used, so " + what + " never does anything: put_in_play(self) in its effect keeps it in play, put_on(self, this) puts it on the minion"));
                return;
            }
        }
    }

    private static boolean later(Ir.TimingUse t) {
        return t != null && (t.timing().name().contains("_phase") || t.timing().name().startsWith("turn_"));
    }

    private static boolean bearer(Record of) {
        boolean[] found = {false};
        look(of, o -> found[0] |= o instanceof Ir.Var v && v.name().equals("bearer"));
        return found[0];
    }

    /** Every part of a compiled card, the whole ones first. */
    private static void look(Object at, Consumer<Object> each) {
        if (at instanceof Collection<?> all) {
            all.forEach(x -> look(x, each));
        } else if (at instanceof Record r && r.getClass().getName().startsWith(Ir.class.getName())) {
            each.accept(r);
            for (RecordComponent c : r.getClass().getRecordComponents()) {
                try {
                    look(c.getAccessor().invoke(r), each);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    /** The draft block's text and the changes of its modes; the modes count among those of the card. */
    private static void draft(Ast.CardDecl decl, Ir.CardProgram program, List<Ast.Mode> modes, List<Diagnostic> out) {
        for (Ast.Member m : decl.members()) {
            if (!(m instanceof Ast.Draft d)) {
                continue;
            }
            for (Ast.Member x : d.members()) {
                switch (x) {
                    case Ast.Mode mode -> modes.add(mode);
                    case Ast.Repeat r -> modes.add(new Ast.Mode(r.pos(), r.selectors(), r.label(), r.members()));
                    default -> {
                    }
                }
            }
            if (program.draft() == null) {
                continue;
            }
            text(d.pos(), "the draft text", program.draft().text(), out);
            program.draft().modes().stream().map(Ir.ModeProgram::traits).filter(java.util.Objects::nonNull).distinct().forEach(t -> numbers(d.pos(), t, out));
        }
    }

    private static void text(Ast.Pos pos, String what, String written, List<Diagnostic> out) {
        if (written.length() > TEXT) {
            out.add(Diagnostic.error(pos, what + " is too long: at most " + TEXT + " characters"));
        }
        if (written.codePoints().anyMatch(CustomChecks::hidden)) {
            out.add(Diagnostic.error(pos, what + " has a character that can't be seen"));
        }
        if (LONG_NUMBER.matcher(written).find()) {
            out.add(Diagnostic.error(pos, what + " has a number of more than 4 digits"));
        }
    }

    private static Optional<Ast.Act> act(List<Ast.Member> members) {
        return members.stream().flatMap(m -> m instanceof Ast.Mode mode ? mode.members().stream() : Stream.of(m))
                .filter(Ast.Act.class::isInstance).map(Ast.Act.class::cast).findFirst();
    }

    /** What is wrong with a card's name, if anything. */
    public static Optional<String> nameProblem(String name) {
        if (name.isBlank() || !name.equals(name.strip())) {
            return Optional.of("the card needs a name, without spaces around it");
        }
        if (name.codePointCount(0, name.length()) > NAME) {
            return Optional.of("the name is too long: at most " + NAME + " characters");
        }
        if (name.codePoints().anyMatch(c -> hidden(c) || c == '\n') || name.contains("|") || name.contains("@")) {
            return Optional.of("the name has a character that is not allowed in names");
        }
        return Optional.empty();
    }

    /** Characters that can't be seen or that turn the text around them, the line break aside. */
    private static boolean hidden(int c) {
        return c != '\n' && switch (Character.getType(c)) {
            case Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
                 Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
            default -> false;
        };
    }

    private static void traits(Ast.CardDecl decl, Ir.Traits t, Boolean crypt, List<Diagnostic> out) {
        Ast.Pos pos = decl.pos();
        for (Ast.Member m : decl.members()) {
            if (m instanceof Ast.Traits traits) {
                pos = traits.pos();
                traits.traits().stream().filter(x -> x.name().equals("text") && x.values() != null && !x.values().isEmpty()).findFirst()
                        .ifPresent(x -> brackets(x.values().getFirst().pos(), t.written(), out));
            }
        }
        if (crypt != null && !t.types().isEmpty() && t.crypt() != crypt) {
            out.add(Diagnostic.error(pos, crypt ? "the card is a crypt card, and stays one" : "the card is a library card, and stays one"));
        }
        if (t.types().size() > 2 || new HashSet<>(t.types()).size() < t.types().size()) {
            out.add(Diagnostic.error(pos, "a card has one type, or two different ones"));
        }
        text(pos, "the card text", t.written(), out);
        if (t.requirement() != null && !requires(decl.members())) {
            out.add(Diagnostic.warning(pos, "a card with a 'requirement' is not offered until 'requires' says what must hold"));
        }
        if (("X".equals(t.poolCost()) || "X".equals(t.bloodCost())) && (t.types().contains(CardType.EQUIPMENT) || t.types().contains(CardType.RETAINER))) {
            out.add(Diagnostic.warning(pos, "equipment and retainers with a cost of X are not offered: give the card a number as its cost"));
        }
        if (t.clans().size() > CLANS) {
            out.add(Diagnostic.error(pos, "at most " + CLANS + " clans"));
        }
        if (t.disciplines().stream().mapToInt(List::size).sum() > DISCIPLINES) {
            out.add(Diagnostic.error(pos, "at most " + DISCIPLINES + " disciplines"));
        }
        if (t.city() != null && nameProblem(t.city()).isPresent()) {
            out.add(Diagnostic.error(pos, "the city's name is too long or has a character that is not allowed"));
        }
        range(pos, "capacity", t.capacity(), 1, CAPACITY, out);
        range(pos, "plays_as_capacity", t.playsAsCapacity(), 1, CAPACITY, out);
        numbers(pos, t, out);
    }

    private static void numbers(Ast.Pos pos, Ir.Traits t, List<Diagnostic> out) {
        range(pos, "life", t.life(), t.types().contains(CardType.ALLY) || t.types().contains(CardType.RETAINER) ? 1 : 0, PRINTED, out);
        range(pos, "strength", t.strength(), 0, PRINTED, out);
        range(pos, "bleed", t.bleed(), 0, PRINTED, out);
        range(pos, "pool_cost", cost(t.poolCost()), 0, PRINTED, out);
        range(pos, "blood_cost", cost(t.bloodCost()), 0, PRINTED, out);
        range(pos, "conviction_cost", cost(t.convictionCost()), 0, PRINTED, out);
    }

    /** Warns of marks that don't close and of icons that don't exist, where they stand. */
    private static void brackets(Ast.Pos text, String written, List<Diagnostic> out) {
        List<CardMarkup.Problem> all = CardMarkup.problems(written);
        for (CardMarkup.Problem p : all.subList(0, Math.min(all.size(), MESSAGES))) {
            int begin = written.lastIndexOf('\n', p.at() - 1) + 1;
            int line = (int) written.substring(0, begin).chars().filter(c -> c == '\n').count();
            // the text begins behind its three quotes
            out.add(Diagnostic.warning(new Ast.Pos(text.file(), text.line() + line, (line == 0 ? text.column() + 3 : 1) + written.codePointCount(begin, p.at())), p.message()));
        }
    }

    private static boolean requires(List<Ast.Member> members) {
        return members.stream().anyMatch(m -> m instanceof Ast.Requires || m instanceof Ast.Mode mode && requires(mode.members()));
    }

    private static Integer cost(String c) {
        return c == null || c.equals("X") ? null : Integer.valueOf(c);
    }

    private static void range(Ast.Pos pos, String trait, Integer value, int least, int most, List<Diagnostic> out) {
        if (value != null && (value < least || value > most)) {
            out.add(Diagnostic.error(pos, trait + " " + value + ": it goes from " + least + " to " + most));
        }
    }

    /** Counts through the card's members and statements; each limit is reported once, where it is passed. */
    private static final class Walk {
        private final List<Diagnostic> out;
        private int parts;
        private int statements;
        private boolean tooDeep;

        Walk(List<Diagnostic> out) {
            this.out = out;
        }

        void members(List<Ast.Member> members, int each, int choices) {
            int targets = 0;
            for (Ast.Member m : members) {
                switch (m) {
                    case Ast.Native n -> out.add(Diagnostic.error(n.pos(), "'native' is not for custom cards"));
                    case Ast.Ruling r -> out.add(Diagnostic.error(r.pos(), "'ruling' is not for custom cards: write a comment"));
                    case Ast.Mode mode -> members(mode.members(), each, choices);
                    case Ast.Draft d -> members(d.members(), each, choices);
                    case Ast.Repeat r -> members(r.members(), each, choices);
                    case Ast.Ability a -> {
                        part(a.pos());
                        members(a.members(), each, choices);
                    }
                    case Ast.Strike s -> {
                        part(s.pos());
                        members(s.members(), each, choices);
                    }
                    case Ast.Static s -> {
                        part(s.pos());
                        block(s.block(), each, choices);
                    }
                    case Ast.Trigger t -> {
                        part(t.pos());
                        block(t.block(), each, choices);
                    }
                    case Ast.Target t -> {
                        if (++targets == TARGETS + 1) {
                            out.add(Diagnostic.error(t.pos(), "at most " + TARGETS + " targets"));
                        }
                    }
                    case Ast.Cost c -> block(c.block(), each, choices);
                    case Ast.Effect e -> block(e.block(), each, choices);
                    case Ast.Terms t -> block(t.block(), each, choices);
                    case Ast.Passes p -> block(p.block(), each, choices);
                    case Ast.Act a -> block(a.modifiers(), each, choices);
                    default -> {
                    }
                }
            }
        }

        private void part(Ast.Pos pos) {
            if (++parts == PARTS + 1) {
                out.add(Diagnostic.error(pos, "the card has more than " + PARTS + " abilities, strikes, triggers and statics"));
            }
        }

        private void block(Ast.Block block, int each, int choices) {
            if (block != null) {
                block.statements().forEach(s -> statement(s, each, choices));
            }
        }

        private void statement(Ast.Stmt s, int each, int choices) {
            if (++statements == STATEMENTS + 1) {
                out.add(Diagnostic.error(s.pos(), "the card has more than " + STATEMENTS + " statements"));
            }
            switch (s) {
                case Ast.CallStmt c -> {
                }
                case Ast.Let l -> {
                }
                case Ast.Together t -> block(t.block(), each, choices);
                case Ast.If i -> {
                    block(i.then(), each, choices);
                    block(i.otherwise(), each, choices);
                }
                case Ast.Choose c -> {
                    if (c.body() != null) {
                        deeper(c.pos(), choices, NESTED_CHOICES, "'choose'");
                        block(c.body(), each, choices + 1);
                    }
                }
                case Ast.ForEach f -> {
                    deeper(f.pos(), each, NESTED_EACH, "'for each'");
                    block(f.body(), each + 1, choices);
                }
                case Ast.May m -> block(m.block(), each, choices);
                case Ast.Either e -> e.options().forEach(b -> block(b, each, choices));
                case Ast.Lasting l -> block(l.block(), each, choices);
                case Ast.On o -> block(o.block(), each, choices);
                case Ast.Grant g -> members(g.members(), each, choices);
            }
        }

        private void deeper(Ast.Pos pos, int nested, int most, String what) {
            if (nested == most && !tooDeep) {
                tooDeep = true;
                out.add(Diagnostic.error(pos, what + " stands at most " + most + " deep in itself"));
            }
        }
    }
}
