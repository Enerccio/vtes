package com.github.enerccio.vtes.dsl.catalog;

import java.util.Optional;

/** The script type system: a small tree with ANY at the root. A value of a subtype fits where its parent is expected. */
public enum Type {
    ANY("any", null, false),
    VOID("void", null, false),
    INT("int", ANY, true),
    BOOL("bool", ANY, false),
    STRING("string", ANY, false),
    CARD("card", ANY, true),
    MINION("minion", CARD, true),
    VAMPIRE("vampire", MINION, true),
    METHUSELAH("methuselah", ANY, true),
    ACTION("action", ANY, false),
    REFERENDUM("referendum", ANY, false),
    COMBAT("combat", ANY, false),
    STRIKE("strike", ANY, false),
    DAMAGE("damage", ANY, false),
    CLAN("clan", ANY, true),
    SECT("sect", ANY, true),
    TITLE("title", ANY, true),
    DISCIPLINE("discipline", ANY, false),
    TAG("tag", ANY, false),
    ACTION_KIND("action_kind", ANY, false),
    MINION_KIND("minion_kind", ANY, false),
    RANGE("range", ANY, false),
    CARD_TYPE("card_type", ANY, false),
    ZONE("zone", ANY, false),
    ALLOCATION("allocation", ANY, false);

    private final String dslName;
    private final Type parent;
    private final boolean choosable;

    Type(String dslName, Type parent, boolean choosable) {
        this.dslName = dslName;
        this.parent = parent;
        this.choosable = choosable;
    }

    public String dslName() {
        return dslName;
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
