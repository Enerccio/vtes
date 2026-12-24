package com.github.enerccio.vtes.scripts;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.CardMarkup;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.catalog.Values;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The words that the catalog names for its parameters ({@link Values}) and those that the official cards use are the same. */
class ParameterWordsTest {

    private static final List<Ir.CardProgram> CARDS = TestData.compileShipped().scripts().cards();

    /** Every part of a compiled card. */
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

    /** What the official scripts give each parameter that takes certain words: "in_phase phase" -> its words. */
    private static Map<String, Set<String>> used(boolean closed) {
        Map<String, Set<String>> out = new TreeMap<>();
        CARDS.forEach(p -> look(p.modes(), o -> {
            if (o instanceof Ir.Invoke i) {
                used(i.primitive().name(), i.primitive().params(), i.args(), closed, out);
            } else if (o instanceof Ir.Query q) {
                used(q.primitive().name(), q.primitive().params(), q.args(), closed, out);
            } else if (o instanceof Ir.Prop q && q.property().callable()) {
                used("." + q.property().name(), q.property().params(), q.args(), closed, out);
            }
        }));
        return out;
    }

    private static void used(String call, List<Param> params, List<Ir.Expr> args, boolean closed, Map<String, Set<String>> out) {
        for (int i = 0; i < args.size(); i++) {
            Values v = Catalog.values(params.get(i));
            if (v != null && !v.words().isEmpty() && v.closed() == closed && args.get(i) instanceof Ir.Const c) {
                // a range is named close_range and is "close"
                String word = params.get(i).type() == Type.RANGE ? c.value() + "_range" : String.valueOf(c.value());
                out.computeIfAbsent(call + " " + params.get(i).name(), k -> new TreeSet<>()).add(word);
                assertTrue(!closed || v.names().contains(word), call + " " + params.get(i).name() + ": " + word);
            }
        }
    }

    @Test
    void everyWordOfAScriptIsKnown() {
        Map<String, Set<String>> used = used(true);
        assertTrue(used.keySet().containsAll(Set.of("in_phase phase", "cannot_be_blocked by", "intercept against", "kind_cost of", "sees_top zone", ".follows path", "set_range range")), used.keySet().toString());
        assertEquals(Set.of("unlock", "master", "minion", "influence", "discard"), used.get("in_phase phase"));
        // the kinds of ally are the usual ones, and the official cards know no others
        used(false).forEach((where, words) -> assertTrue(Catalog.values(param(where)).names().containsAll(words), where + ": " + words));
    }

    private static Param param(String where) {
        String[] s = where.split(" ");
        List<Param> of = s[0].startsWith(".") ? Catalog.properties().stream().filter(p -> p.callable() && p.name().equals(s[0].substring(1))).findFirst().orElseThrow().params()
                : Catalog.primitive(s[0]).orElseThrow().params();
        return of.stream().filter(p -> p.name().equals(s[1])).findFirst().orElseThrow();
    }

    /** Each kind of ally that is offered stands at the beginning of an official card's text, where the engine looks for it. */
    @Test
    void everyKindIsOnACard() {
        List<String> texts = CARDS.stream().filter(p -> p.traits().types().contains(CardType.ALLY) || p.traits().types().contains(CardType.RETAINER))
                .map(p -> p.traits().text().split("\\.", 2)[0].toLowerCase()).toList();
        for (String kind : Catalog.values(Catalog.primitive("kind_starting_life").orElseThrow().params().getFirst()).names()) {
            assertTrue(texts.stream().anyMatch(t -> t.contains(kind)), kind);
        }
        for (String path : Catalog.PATHS) {
            assertTrue(CARDS.stream().anyMatch(p -> path.equals(p.traits().path())), path);
        }
    }

    /** No official text has a bracket that is no icon, and none of the cards has a part that is never used. */
    @Test
    void theWarningsOfCustomCardsAreRight() {
        List<String> wrong = new ArrayList<>();
        Map<String, String> scripts = CardScriptSources.load();
        for (Ir.CardProgram p : CARDS) {
            CardMarkup.problems(p.traits().text()).forEach(x -> wrong.add(p.name() + ": " + x.message()));
            assertEquals(p.traits().text(), p.traits().written());
            if (!p.traits().crypt()) {
                String s = scripts.get(p.file()).replaceFirst("card " + p.id(), "card 1000000");
                CardScripts.compileCustom(1_000_000, s, null).diagnostics().stream().map(Diagnostic::message).filter(m -> m.contains("never does anything")).forEach(m -> wrong.add(p.name() + ": " + m));
            }
        }
        assertEquals(List.of(), wrong);
    }
}
