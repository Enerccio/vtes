package com.github.enerccio.vtes.dsl.catalog;

import java.util.Optional;

/** The script type system: a small tree with ANY at the root. A value of a subtype fits where its parent is expected. */
public enum Type {
    ANY("any", "anything", null, false),
    VOID("void", "nothing", null, false),
    INT("int", "a number", ANY, true),
    BOOL("bool", "true or false", ANY, false),
    STRING("string", "text in quotes", ANY, false),
    CARD("card", "a card", ANY, true),
    MINION("minion", "a minion", CARD, true),
    VAMPIRE("vampire", "a vampire", MINION, true),
    METHUSELAH("methuselah", "a player", ANY, true),
    ACTION("action", "an action", ANY, false),
    REFERENDUM("referendum", "a referendum", ANY, false),
    COMBAT("combat", "a combat", ANY, false),
    STRIKE("strike", "a strike", ANY, false),
    DAMAGE("damage", "damage", ANY, false),
    CLAN("clan", "a clan", ANY, true),
    SECT("sect", "a sect", ANY, false),
    TITLE("title", "a title", ANY, false),
    DISCIPLINE("discipline", "a Discipline, as [aus] or [AUS]", ANY, false),
    TAG("tag", "a tag, as #gun", ANY, false),
    ACTION_KIND("action_kind", "a kind of action", ANY, false),
    MINION_KIND("minion_kind", "a kind of minion", ANY, false),
    RANGE("range", "a range", ANY, false),
    CARD_TYPE("card_type", "a card type", ANY, false),
    ZONE("zone", "a place for cards, as hand(you)", ANY, false),
    ALLOCATION("allocation", "points given to players", ANY, false);

    private final String dslName;
    private final String words;
    private final Type parent;
    private final boolean choosable;

    Type(String dslName, String words, Type parent, boolean choosable) {
        this.dslName = dslName;
        this.words = words;
        this.parent = parent;
        this.choosable = choosable;
    }

    public String dslName() {
        return dslName;
    }

    /** For people: "a number", "a kind of minion". */
    public String words() {
        return words;
    }

    public Type parent() {
        return parent;
    }

    /** Usable in {@code target}, {@code choose} and {@code for each}. */
    public boolean choosable() {
        return choosable;
    }

    public boolean isAssignableTo(Type other) {
        if (other == ANY && this != VOID) {
            return true;
        }
        for (Type t = this; t != null; t = t.parent) {
            if (t == other) {
                return true;
            }
        }
        return false;
    }

    public static Optional<Type> byName(String name) {
        for (Type t : values()) {
            if (t.dslName.equals(name)) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }

    @Override
    public String toString() {
        return dslName;
    }
}
