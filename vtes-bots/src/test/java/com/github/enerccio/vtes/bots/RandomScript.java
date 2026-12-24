package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Primitive.Place;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A card script written at random from the whole vocabulary of the {@link Catalog}, every argument of the type it takes: what no
 * person would write, to see what a custom card can do to the engine. Most of them compile.
 */
final class RandomScript {

    private static final List<Type> CHOSEN = List.of(Type.CARD, Type.MINION, Type.VAMPIRE, Type.METHUSELAH);

    private final Random random;
    private final StringBuilder out = new StringBuilder();
    private int names;

    private RandomScript(long seed) {
        random = new Random(seed);
    }

    /** The script of a card with that id; the same seed writes the same. */
    static String write(int id, long seed) {
        return new RandomScript(seed).card(id);
    }

    private String card(int id) {
        Map<String, Type> env = new LinkedHashMap<>();
        env.put("you", Type.METHUSELAH);
        env.put("self", Type.CARD);
        String kind = pick(List.of("VAMPIRE", "VAMPIRE", "MASTER", "PERMANENT", "PERMANENT", "ACTION", "ACTION MODIFIER", "REACTION", "COMBAT",
                "STRIKE", "ALLY", "EQUIPMENT", "RETAINER", "POLITICAL ACTION"));
        String type = kind.equals("PERMANENT") ? "MASTER" : kind.equals("STRIKE") ? "COMBAT" : kind;
        out.append("card ").append(id).append(" \"Random Card ").append(id).append("\" {\n  traits { type: [").append(type).append("] text: \"Anything.\"");
        switch (kind) {
            case "VAMPIRE" -> {
                env.put("self", Type.VAMPIRE);
                env.put("this", Type.VAMPIRE);
                out.append(" capacity: 1 clan: Caitiff group: 5 sect: Camarilla");
            }
            case "ALLY" -> {
                env.put("self", Type.MINION);
                env.put("this", Type.MINION);
                out.append(" life: 2 strength: 1 bleed: 1");
            }
            case "MASTER", "PERMANENT" -> env.put("bearer", Type.MINION);
            default -> env.put("this", Type.MINION);
        }
        out.append(" }\n");
        switch (kind) {
            case "MASTER" -> {
                out.append("  tags trifle\n");
                target(env);
                block("effect", env, Place.EFFECT, 2);
            }
            case "PERMANENT" -> {
                out.append("  tags trifle\n  effect { put_in_play(self) }\n");
                members(env);
            }
            case "VAMPIRE" -> members(env);
            case "ALLY", "EQUIPMENT", "RETAINER" -> {
                if (!kind.equals("ALLY")) {
                    env.put("bearer", Type.MINION);
                }
                members(env);
            }
            case "ACTION" -> {
                env.put("action", Type.ACTION);
                target(env);
                out.append("  act ").append(pick(List.of("other", "bleed", "hunt"))).append(random.nextBoolean() ? " directed" : " undirected").append("\n");
                block("effect", env, Place.EFFECT, 2);
            }
            case "POLITICAL ACTION" -> {
                env.put("action", Type.ACTION);
                env.put("referendum", Type.REFERENDUM);
                out.append("  act political undirected\n");
                block("terms", env, Place.EFFECT, 1);
                block("passes", env, Place.EFFECT, 2);
            }
            case "ACTION MODIFIER", "REACTION" -> {
                env.put("action", Type.ACTION);
                target(env);
                block("effect", env, Place.EFFECT, 2);
            }
            case "STRIKE" -> {
                env.put("combat", Type.COMBAT);
                env.put("opponent", Type.MINION);
                out.append("  strike { range any\n");
                block("effect", env, Place.EFFECT, 2);
                out.append("  }\n");
            }
            default -> {
                env.put("combat", Type.COMBAT);
                env.put("opponent", Type.MINION);
                block("effect", env, Place.EFFECT, 2);
            }
        }
        return out.append("}\n").toString();
    }

    private void target(Map<String, Type> env) {
        if (random.nextInt(3) == 0) {
            Type t = pick(CHOSEN);
            String n = "n" + names++;
            out.append("  target ").append(n).append(": ").append(t);
            env.put(n, t);
            if (random.nextBoolean()) {
                out.append(" where ").append(expr(Type.BOOL, env, 2));
            }
            out.append("\n");
        }
    }

    private void members(Map<String, Type> env) {
        for (int i = 1 + random.nextInt(3); i > 0; i--) {
            switch (random.nextInt(4)) {
                case 0 -> block("static" + (random.nextInt(3) == 0 ? " if " + expr(Type.BOOL, env, 2) : ""), env, Place.STATIC, 2);
                case 1, 2 -> {
                    Timing t = pick(Catalog.timings().values().stream().filter(x -> x.usableAsEvent() && !Catalog.ONLY_AWAITED.contains(x.name())).toList());
                    Map<String, Type> inner = new LinkedHashMap<>(env);
                    inner.putAll(t.bindings());
                    block("on " + t.name() + "(" + args(t.params(), env, 1) + ")" + (random.nextInt(3) == 0 ? " if " + expr(Type.BOOL, inner, 2) : ""),
                            inner, Place.EFFECT, 2);
                }
                default -> {
                    out.append("  ability \"use\" {");
                    Map<String, Type> inner = new LinkedHashMap<>(env);
                    if (random.nextBoolean()) {
                        Timing t = pick(Catalog.timings().values().stream().filter(Timing::usableAsWindow).toList());
                        inner.putAll(t.bindings());
                        out.append(" when ").append(t.name()).append("(").append(args(t.params(), env, 1)).append(")\n");
                    } else {
                        inner.put("this", Type.MINION);
                        inner.put("action", Type.ACTION);
                        out.append(" act other ").append(random.nextBoolean() ? "directed\n" : "undirected\n");
                    }
                    block("effect", inner, Place.EFFECT, 2);
                    out.append("  }\n");
                }
            }
        }
    }

    private void block(String head, Map<String, Type> outer, Place place, int depth) {
        Map<String, Type> env = new LinkedHashMap<>(outer);
        out.append("  ").append(head).append(" {\n");
        for (int i = 1 + random.nextInt(3); i > 0; i--) {
            statement(env, place, depth);
        }
        out.append("  }\n");
    }

    private void statement(Map<String, Type> env, Place place, int depth) {
        int what = depth == 0 ? 0 : random.nextInt(place != Place.EFFECT ? 14 : 22);
        switch (what) {
            case 10 -> block("if " + expr(Type.BOOL, env, 2), env, place, depth - 1);
            case 11, 12 -> {
                Type t = pick(CHOSEN);
                String n = "n" + names++;
                Map<String, Type> inner = new LinkedHashMap<>(env);
                inner.put(n, t);
                block("for each " + n + ": " + t + zone(t, env) + (random.nextBoolean() ? " where " + expr(Type.BOOL, inner, 2) : ""), inner, place, depth - 1);
            }
            case 14, 15 -> {
                Type t = pick(CHOSEN);
                String n = "n" + names++;
                Map<String, Type> inner = new LinkedHashMap<>(env);
                inner.put(n, t);
                block("choose " + n + ": " + t + zone(t, env) + (random.nextBoolean() ? " where " + expr(Type.BOOL, inner, 2) : ""), inner, Place.EFFECT, depth - 1);
            }
            case 16 -> block("may", env, Place.EFFECT, depth - 1);
            case 17 -> {
                Timing t = pick(Catalog.timings().values().stream().filter(x -> Catalog.AWAITED.contains(x.name())).toList());
                Map<String, Type> inner = new LinkedHashMap<>(env);
                inner.putAll(t.bindings());
                block("on " + t.name() + "(" + args(t.params(), env, 1) + ")", inner, Place.EFFECT, depth - 1);
            }
            case 18, 19 -> block("lasting " + pick(Catalog.LASTING_SCOPES.stream().sorted().toList()), env, Place.LASTING, depth - 1);
            case 20 -> block("together", env, Place.EFFECT, depth - 1);
            case 21 -> {
                block("either", env, Place.EFFECT, depth - 1);
                block("or", env, Place.EFFECT, depth - 1);
            }
            default -> {
                Primitive p = pick(Catalog.primitives().values().stream()
                        .filter(x -> x.places().contains(place)).toList());
                out.append("    ").append(p.name()).append("(").append(args(p.params(), env, 2)).append(")\n");
            }
        }
    }

    private String zone(Type t, Map<String, Type> env) {
        return t != Type.METHUSELAH && random.nextInt(3) == 0 ? " in " + expr(Type.ZONE, env, 1) : "";
    }

    private String args(List<Param> params, Map<String, Type> env, int depth) {
        List<String> all = new ArrayList<>();
        for (Param p : params) {
            if (!p.optional() || random.nextInt(4) == 0) {
                all.add(p.name() + ": " + expr(p.type(), env, depth));
            }
        }
        return String.join(", ", all);
    }

    private String expr(Type type, Map<String, Type> env, int depth) {
        List<String> plain = new ArrayList<>(env.entrySet().stream().filter(e -> e.getValue().isAssignableTo(type)).map(Map.Entry::getKey).toList());
        Catalog.constants().forEach((n, c) -> {
            if (c.type() == type) {
                plain.add(n);
            }
        });
        switch (type) {
            case INT, ANY -> plain.addAll(List.of("1", "2", "0", "-1", "3", "999", "999 * 999"));
            case BOOL -> plain.addAll(List.of("true", "false"));
            case STRING -> plain.addAll(List.of("\"x\"", "\"Random Card\""));
            case DISCIPLINE -> plain.addAll(List.of("[aus]", "[DOM]", "[cel]"));
            case TAG -> plain.addAll(List.of("#unique", "#location", "#weapon", "#boon"));
            default -> {
            }
        }
        if (depth <= 0 && !plain.isEmpty()) {
            return pick(plain);
        }
        List<Property> properties = Catalog.properties().stream().filter(p -> p.result().isAssignableTo(type)
                && env.values().stream().anyMatch(t -> t.isAssignableTo(p.owner()))).toList();
        List<Primitive> queries = Catalog.primitives().values().stream()
                .filter(p -> p.kind() == Primitive.Kind.QUERY && p.result().isAssignableTo(type)).toList();
        int way = random.nextInt(10);
        if (way < 5 && !properties.isEmpty()) {
            Property p = pick(properties);
            return pick(env.entrySet().stream().filter(e -> e.getValue().isAssignableTo(p.owner())).map(Map.Entry::getKey).toList())
                    + "." + p.name() + (p.callable() ? "(" + args(p.params(), env, depth - 1) + ")" : "");
        }
        if ((way < 7 || plain.isEmpty()) && !queries.isEmpty()) {
            Primitive p = pick(queries);
            return p.name() + "(" + args(p.params(), env, depth - 1) + ")";
        }
        if (way == 7 && type == Type.INT) {
            return "(" + expr(Type.INT, env, depth - 1) + pick(List.of(" + ", " - ", " * ", " / ")) + expr(Type.INT, env, depth - 1) + ")";
        }
        if (way >= 7 && type == Type.BOOL) {
            return expr(Type.INT, env, depth - 1) + pick(List.of(" < ", " >= ", " == ")) + expr(Type.INT, env, depth - 1);
        }
        return plain.isEmpty() ? "you" : pick(plain);
    }

    private <T> T pick(List<T> list) {
        return list.get(random.nextInt(list.size()));
    }
}
