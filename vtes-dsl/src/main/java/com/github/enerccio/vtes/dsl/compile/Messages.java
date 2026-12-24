package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.dsl.Near;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.catalog.Values;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What to write instead of a word that is wrong where it stands: the other way to say it, or the words that are nearest to it. */
final class Messages {

    /** With more than these a list helps nobody: only the near ones are named. */
    private static final int LISTED = 12;

    private Messages() {
    }

    // ---- words in expressions -----------------------------------------------------------------------------------

    /**
     * A name that is no value here.
     *
     * @param args those it is called with, null without brackets
     * @param here the names that are known where it stands
     */
    static String unknownName(String name, List<Ast.Arg> args, Collection<String> here) {
        Timing t = Catalog.timing(name).orElse(null);
        if (t != null) {
            String phase = phase(name);
            if (phase != null) {
                String who = args != null && args.size() == 1 && args.getFirst().value() instanceof Ast.Name n ? n.name() : "you";
                return "'" + name + "' is a moment, for 'when' and 'on'. Whether it is that phase is asked with in_phase(\"" + phase + "\", " + who + ")";
            }
            return "'" + name + "' is a moment, not something that is true or false: it stands after " + where(t);
        }
        Primitive p = Catalog.primitive(name).orElse(null);
        if (p != null) {
            return p.kind() == Primitive.Kind.QUERY ? "'" + name + "' needs its brackets: " + call(p) : "'" + name + "' is an effect, not a value";
        }
        if (args != null && here.contains(name)) {
            return "'" + name + "' takes no brackets";
        }
        List<String> names = new ArrayList<>(here);
        names.addAll(Catalog.constants().keySet());
        Catalog.primitives().values().stream().filter(q -> q.kind() == Primitive.Kind.QUERY).map(Primitive::name).forEach(names::add);
        List<String> near = Near.of(name, names);
        if (near.isEmpty() || !Near.isSlip(name, near.getFirst())) {
            // a property of something: "ready" for this.ready
            List<Property> its = Catalog.properties().stream().filter(x -> x.name().equals(name)).toList();
            if (!its.isEmpty()) {
                return "'" + name + "' alone says nothing: it belongs to something, as in " + example(its.getFirst());
            }
        }
        if (near.isEmpty()) {
            Timing like = Near.of(name, Catalog.timings().keySet()).stream().findFirst().flatMap(Catalog::timing).orElse(null);
            if (like != null) {
                return "unknown name '" + name + "'; '" + like.name() + "' is a moment and stands after " + where(like);
            }
        }
        return "unknown name '" + name + "'" + (near.isEmpty() ? "" : ": did you mean "
                + Near.or(near.stream().map(n -> !here.contains(n) && Catalog.primitive(n).isPresent() ? n + "(\u2026)" : n).map(n -> "'" + n + "'").toList()) + "?");
    }

    private static String example(Property p) {
        String of = switch (p.owner()) {
            case CARD, ANY -> "self";
            case MINION, VAMPIRE -> "this";
            case METHUSELAH -> "you";
            default -> p.owner().dslName();
        };
        return of + "." + p.name() + (p.callable() ? "(\u2026)" : "");
    }

    /** "master" for master_phase; null for the moments that are no phase. */
    private static String phase(String timing) {
        String s = timing.endsWith("_phase") ? timing.substring(0, timing.length() - "_phase".length()) : "";
        return Catalog.values(Catalog.primitive("in_phase").orElseThrow().params().getFirst()).names().contains(s) ? s : null;
    }

    private static String where(Timing t) {
        return t.usableAsWindow() && t.usableAsEvent() ? "'when' or 'on'" : t.usableAsWindow() ? "'when'" : "'on'";
    }

    private static String call(Primitive p) {
        return p.name() + p.params().stream().map(Param::name).collect(Collectors.joining(", ", "(", ")"));
    }

    static String unknownTiming(Ast.TimingRef ref, boolean window) {
        String name = ref.name();
        String word = window ? "'when'" : "'on'";
        Primitive p = Catalog.primitive(name).orElse(null);
        if (p != null && p.kind() == Primitive.Kind.QUERY) {
            return "'" + name + "' is a condition, not a moment: it stands after 'if', behind the moment, as in " + (window ? "when any_time" : "on turn_begins") + " if " + name + "(\u2026)";
        }
        List<String> fit = Catalog.timings().values().stream().filter(t -> window ? t.usableAsWindow() : t.usableAsEvent()).map(Timing::name).toList();
        List<String> near = Near.of(name, fit);
        return "unknown timing '" + name + "'" + (near.isEmpty() ? ": after " + word + " stands a moment, such as " + (window ? "during_action or master_phase(you)" : "unlock_phase(you) or successful_bleed")
                : ": did you mean " + Near.or(near.stream().map(n -> "'" + n + "'").toList()) + "?");
    }

    /** @param place only the modifiers that work there are allowed, null for everything */
    static String unknownEffect(String name, Primitive.Place place) {
        if (Catalog.timing(name).isPresent()) {
            return "'" + name + "' is a moment, not an effect: it stands after " + where(Catalog.timing(name).orElseThrow());
        }
        List<String> fit = Catalog.primitives().values().stream().filter(p -> place != null ? p.kind() == Primitive.Kind.MODIFIER && p.places().contains(place) : p.kind() != Primitive.Kind.QUERY).map(Primitive::name).toList();
        return "unknown primitive '" + name + "'" + Near.question(name, fit);
    }

    /** A modifier where the engine doesn't look for it. */
    static String wrongPlace(Primitive p, Primitive.Place at) {
        String it = p.name() + (p.params().isEmpty() ? "()" : "(\u2026)");
        if (!p.places().contains(Primitive.Place.EFFECT)) {
            return "'" + p.name() + "' holds as long as a card is in play, not for a time: write static { " + it + " } on the card itself, outside of its effect";
        }
        return p.places().contains(Primitive.Place.LASTING)
                ? "'" + p.name() + "' is given by an effect: write effect { " + it + " } for the action under way, or lasting turn { " + it + " } in the effect, not static"
                : "'" + p.name() + "' is for what is under way: write it straight in the effect (or in act), " + it + ", not in " + (at == Primitive.Place.STATIC ? "static" : "lasting");
    }

    /** An event that is not told where it stands: which ones are, the nearest of them first. */
    static String notTold(Timing t, Compiler.Event at) {
        String it = "'" + t.name() + "'";
        return switch (at) {
            case CARD -> it + " is told inside an effect only: write on " + t.name() + " { \u2026 } in the effect that waits for it";
            case AWAITED -> "an effect can't wait for " + it + ", only for " + oneOf(Catalog.AWAITED) + "; on the card itself, outside of its effects, on " + t.name() + " { \u2026 } works while the card is in play";
            case RELEASE -> "'replace until' can't wait for " + it + ", only for " + oneOf(Catalog.RELEASES);
        };
    }

    static String oneOf(Collection<String> words) {
        return Near.or(words.stream().sorted().toList());
    }

    /** What asks for a phase where its moment can't stand. */
    static String phaseInstead(String timing) {
        String phase = phase(timing);
        return phase == null ? "" : "; for the phase write static if in_phase(\"" + phase + "\", you) { \u2026 }";
    }

    static String properties(Type of, String name) {
        List<String> names = Catalog.properties().stream().filter(p -> of.isAssignableTo(p.owner())).map(Property::name).toList();
        return Near.question(name, names);
    }

    // ---- the words of parameters --------------------------------------------------------------------------------

    /** The word when it stands without quotes and brackets, else null. */
    static String bareWord(Ast.Expr e) {
        return e instanceof Ast.Name n ? n.name() : null;
    }

    /** A word without quotes where a text belongs. */
    static String quotes(String word, Values words) {
        String s = word;
        if (words != null && words.closed() && !words.names().contains(s)) {
            // "master_phase", "Master"
            String fits = words.names().stream().filter(w -> w.equalsIgnoreCase(word) || word.equals(w + "_phase")).findFirst().orElse(null);
            if (fits == null) {
                return "takes " + words.what() + " in quotes, one of " + list(words, true);
            }
            s = fits;
        }
        String what = words == null || words.names().isEmpty() ? "the name" : words.what().replaceFirst("^an? ", "the ").replaceFirst(" of .*|, .*", "");
        return what + " goes in quotes: \"" + s.replace("_", words != null && words.closed() ? "_" : " ") + "\"";
    }

    /** A text in quotes where a word of the language belongs. */
    static String noQuotes(String s, Values words) {
        String word = s.replace(' ', '_');
        return words.names().contains(word) ? "without quotes: " + word : "takes " + words.what() + " without quotes, " + choice(s, words, false);
    }

    static String unknownWord(String s, Values words) {
        return "\"" + s + "\" is not " + words.what() + ": " + choice(s, words, true);
    }

    private static String choice(String asked, Values words, boolean quoted) {
        List<String> near = Near.of(asked, words.names());
        return words.names().size() <= LISTED || near.isEmpty() ? "one of " + list(words, quoted) : "did you mean " + Near.or(near.stream().map(n -> quoted ? "\"" + n + "\"" : n).toList()) + "?";
    }

    private static String list(Values words, boolean quoted) {
        return words.names().stream().filter(w -> !w.isEmpty()).map(w -> quoted ? "\"" + w + "\"" : w).collect(Collectors.joining(", "));
    }

    /** The usual word that this one is a slip of a letter or two for, or null. */
    static String slip(String s, Values words) {
        List<String> near = Near.of(s, words.names());
        return !near.isEmpty() && Near.isSlip(s, near.getFirst()) ? near.getFirst() : null;
    }

    /** What to write for a text in quotes that is compared with something else: {@code action.kind == "bleed"}. */
    static String instead(Ir.Expr with, Ast.Expr text) {
        if (!(text instanceof Ast.StrLit s) || with.type() == Type.STRING) {
            return "";
        }
        String word = s.value().replace(' ', '_');
        Stream<String> names = Catalog.constants().values().stream().filter(c -> c.type() == with.type()).map(Catalog.Const::name);
        Map<Boolean, List<String>> same = names.collect(Collectors.partitioningBy(n -> n.equalsIgnoreCase(word)));
        return same.get(true).isEmpty() ? Near.question(word, same.get(false)) : ": write " + same.get(true).getFirst() + ", without quotes";
    }
}
