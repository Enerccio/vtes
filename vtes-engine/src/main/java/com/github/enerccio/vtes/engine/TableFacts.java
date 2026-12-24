package com.github.enerccio.vtes.engine;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * What stands on a table at one moment, to be compared with another moment or with another game that began the same: the pool, the cards and
 * where they are, blood, strength, titles, in words for people; and what the engine keeps for later (an effect that waits, a change of the
 * action under way), which has no words but shows that something happened.
 */
public final class TableFacts {

    /**
     * One difference.
     *
     * @param card   the card's number in the game, -1 for one of a player
     * @param about  the player's or the card's name
     * @param what   "pool", "blood", "place"...
     * @param before null when it was not there
     * @param after  null when it is there no more
     */
    public record Change(int card, String about, String what, String before, String after) {
        @Override
        public String toString() {
            return about + ": " + (what.equals("place") ? "" : what + " ") + (before == null ? after : before + " \u2192 " + (after == null ? "none" : after));
        }
    }

    /** What the engine writes down of every play: no effect of the card. */
    private static final Set<String> BOOKKEEPING = Set.of("stack", "struck", "aims", "played", "disciplines", "modifierDisciplines", "id", "key",
            "playedNames", "masterFromHandTurn", "poolBurned", "step", "passed", "attempted", "zones", "pool", "convictionNamed", "burnedTurn", "name", "seat",
            "outOfTurnPlayed", "cardId", "iid", "card", "cardMode", "kind", "usedStrikes", "playedCards", "lastTurn", "previousTurn", "committed");

    private record Key(int card, String about, String what) {
    }

    private final Map<Key, String> facts = new LinkedHashMap<>();
    private final Map<String, String> inner = new TreeMap<>();

    private TableFacts() {
    }

    public static TableFacts of(Game g) {
        TableFacts t = new TableFacts();
        for (PlayerState p : g.players) {
            t.put(-1, p.name, "pool", String.valueOf(p.pool));
            t.put(-1, p.name, "victory points", p.vp.equals(Vp.ZERO) ? null : p.vp.toString());
            t.put(-1, p.name, "hand", p.zone(Zone.HAND).size() + " cards");
            t.put(-1, p.name, "library", p.zone(Zone.LIBRARY).size() + " cards");
            t.put(-1, p.name, "crypt", p.zone(Zone.CRYPT).size() + " cards");
            t.put(-1, p.name, "hand size", String.valueOf(g.handSize(p.seat)));
            t.put(-1, p.name, "the Edge", g.edge == p.seat ? "yes" : null);
            t.put(-1, p.name, "ousted", p.ousted ? "yes" : null);
            t.put(-1, p.name, "transfers", p.transfers == 0 ? null : String.valueOf(p.transfers));
        }
        for (CardInstance c : g.cards) {
            t.card(g, c);
        }
        Map<Integer, Set<String>> statics = new TreeMap<>();
        for (Statics.Effect e : Statics.all(g)) {
            statics.computeIfAbsent(e.source(), k -> new LinkedHashSet<>()).add(e.primitive() + "(" + e.minion() + "," + e.amount() + "," + e.player() + "," + e.target() + "," + e.value() + ")");
        }
        statics.forEach((source, all) -> t.inner.put("statics " + source, all.toString()));
        t.inner.put("lasting", g.lastingAlive().stream().map(l -> l.source() + " " + l.scope() + " " + l.body().hashCode()).toList().toString());
        t.inner.put("waiting", g.triggers.stream().map(x -> x.source() + " " + x.timing()).toList().toString());
        t.inner.put("modifiers", g.modifiers.stream().map(m -> m.stat() + " " + m.minion() + " " + m.amount()).toList().toString());
        t.fields("action", g.action);
        t.fields("combat", g.combat);
        if (g.referendum != null) {
            t.fields("referendum", g.referendum);
        }
        g.players.forEach(p -> t.fields(p.name, p));
        t.inner.put("turn", g.reversed + " " + g.autoPassNext + " " + g.oustReward + " " + g.lastStandNext + " " + g.seating + " " + g.known.size() + " " + g.noEffect + " "
                + g.pendingManeuvers.size() + " " + g.combatsAfter.size() + " " + g.promises.size() + " " + g.redMarks);
        return t;
    }

    private void card(Game g, CardInstance c) {
        String name = g.name(c.iid);
        boolean known = c.zone != Zone.LIBRARY && c.zone != Zone.CRYPT;
        put(c.iid, name, "place", known ? place(g, c) : null);
        if (!known || c.zone == Zone.HAND) {
            return;
        }
        boolean minion = g.isMinion(c.iid);
        put(c.iid, name, g.isVampire(c.iid) ? "blood" : minion ? "life" : "counters", minion || c.counters != 0 ? String.valueOf(c.counters) : null);
        c.kinds.forEach((kind, n) -> put(c.iid, name, kind + " counters", n == 0 ? null : String.valueOf(n)));
        put(c.iid, name, "locked", c.locked ? "yes" : null);
        if (c.stored.size() > 0) {
            put(c.iid, name, "cards stored on it", String.valueOf(c.stored.size()));
        }
        if (minion && (c.zone == Zone.READY || c.zone == Zone.TORPOR)) {
            put(c.iid, name, "controlled by", g.seatName(g.controller(c.iid)));
            put(c.iid, name, "strength", String.valueOf(g.strength(c.iid)));
            put(c.iid, name, "bleed", String.valueOf(g.bleedAmount(c.iid)));
            put(c.iid, name, "stealth", number(g.stealth(c.iid)));
            put(c.iid, name, "intercept", number(g.intercept(c.iid)));
            put(c.iid, name, "votes", number(g.votes(c.iid)));
            if (g.isVampire(c.iid)) {
                put(c.iid, name, "capacity", String.valueOf(g.capacity(c.iid)));
                put(c.iid, name, "title", g.title(c.iid));
                put(c.iid, name, "sect", g.sect(c.iid));
                put(c.iid, name, "clan", String.join(", ", g.clans(c.iid)));
                put(c.iid, name, "Disciplines", disciplines(g, c.iid));
                put(c.iid, name, "path", g.path(c.iid));
            }
        }
        inner.put("card " + c.iid, c.marked + " " + c.markedSeat + " " + c.nextStealth + " " + c.controlReturnsTo + " " + c.chosenClan + " " + c.chosenDiscipline + " "
                + c.chosenDisciplines + " " + c.linked + " " + c.playableBy + " " + c.raised + " " + c.mustBleedPrey + " " + c.asAllyAction + " " + c.freed + " " + c.actedKeys.size());
    }

    private static String number(int n) {
        return n == 0 ? null : n > 0 ? "+" + n : String.valueOf(n);
    }

    private static String disciplines(Game g, int iid) {
        List<String> out = new ArrayList<>();
        for (com.github.enerccio.vtes.cards.Discipline d : com.github.enerccio.vtes.cards.Discipline.values()) {
            for (boolean superior : new boolean[] {true, false}) {
                var level = new com.github.enerccio.vtes.cards.DisciplineLevel(d, superior);
                if (g.has(iid, level)) {
                    out.add(level.toString());
                    break;
                }
            }
        }
        return out.isEmpty() ? null : String.join(" ", out);
    }

    private static String place(Game g, CardInstance c) {
        return switch (c.zone) {
            case ON_CARD -> "on " + g.name(c.host);
            case STORED -> "stored on a card";
            case HAND -> "in " + g.seatName(c.zoneSeat) + "'s hand";
            case UNCONTROLLED -> "uncontrolled";
            case READY -> "ready";
            case TORPOR -> "in torpor";
            case ASH_HEAP -> "in the ash heap";
            case REMOVED -> "out of the game";
            case IN_PLAY -> "in play";
            case SET_ASIDE -> "being played";
            case CONTESTED -> "contested";
            case INCAPACITATED -> "incapacitated";
            case LIBRARY, CRYPT -> null;
        };
    }

    private void put(int card, String about, String what, String value) {
        if (value != null) {
            facts.put(new Key(card, about, what), value);
        }
    }

    private void fields(String of, Object o) {
        if (o == null) {
            return;
        }
        for (Field f : o.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || BOOKKEEPING.contains(f.getName())) {
                continue;
            }
            try {
                f.setAccessible(true);
                inner.put(of + " " + f.getName(), text(f.get(o)));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static String text(Object v) {
        return switch (v) {
            case null -> "";
            case int[] a -> java.util.Arrays.toString(a);
            case boolean[] a -> java.util.Arrays.toString(a);
            case Object[] a -> java.util.Arrays.deepToString(a);
            case List<?> l -> l.stream().map(TableFacts::text).toList().toString();
            case Number n -> n.toString();
            case Boolean b -> b.toString();
            case String s -> s;
            case java.util.Collection<?> c -> c.stream().map(TableFacts::text).sorted().toList().toString();
            case Map<?, ?> m -> new TreeMap<>(m.entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> text(e.getKey()), e -> text(e.getValue()), (a, b) -> a))).toString();
            case Record r -> r.toString();
            case Enum<?> e -> e.name();
            default -> v.getClass().getSimpleName();
        };
    }

    /** What is otherwise in {@code other}, in the order it is looked at. */
    public List<Change> to(TableFacts other) {
        List<Change> out = new ArrayList<>();
        Set<Key> all = new LinkedHashSet<>(facts.keySet());
        all.addAll(other.facts.keySet());
        for (Key k : all) {
            String a = facts.get(k);
            String b = other.facts.get(k);
            if (!Objects.equals(a, b)) {
                out.add(new Change(k.card(), k.about(), k.what(), a, b));
            }
        }
        return out;
    }

    /** What the engine keeps otherwise in {@code other}, by its own names: "action bleedCap", "lasting". */
    public List<String> innerTo(TableFacts other) {
        Set<String> all = new LinkedHashSet<>(inner.keySet());
        all.addAll(other.inner.keySet());
        return all.stream().filter(k -> !Objects.equals(inner.get(k), other.inner.get(k))).toList();
    }
}
