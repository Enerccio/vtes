package com.github.enerccio.vtes.cards;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Canonical discipline ids. The crypt CSV uses the three-letter abbreviation (lowercase inferior, UPPERCASE superior),
 * the library CSV and card text use full names. Renamed disciplines keep one id with alias names: the CSV and old cards
 * say Thaumaturgy, V5 says Blood Sorcery (see docs/design.md, Treaty of Laibach).
 */
public enum Discipline {
    ABOMBWE("abo", "Abombwe"),
    ANIMALISM("ani", "Animalism"),
    AUSPEX("aus", "Auspex"),
    CELERITY("cel", "Celerity"),
    CHIMERSTRY("chi", "Chimerstry"),
    DAIMOINON("dai", "Daimoinon"),
    DEFENSE("def", "Defense"),
    DEMENTATION("dem", "Dementation"),
    DOMINATE("dom", "Dominate"),
    FLIGHT("fli", "Flight"),
    FORTITUDE("for", "Fortitude"),
    INNOCENCE("inn", "Innocence"),
    JUDGMENT("jud", "Judgment"),
    MALEFICIA("mal", "Maleficia"),
    MARTYRDOM("mar", "Martyrdom"),
    MELPOMINEE("mel", "Melpominee"),
    MYTHERCERIA("myt", "Mytherceria"),
    NECROMANCY("nec", "Necromancy"),
    OBEAH("obe", "Obeah"),
    OBFUSCATE("obf", "Obfuscate"),
    OBLIVION("obl", "Oblivion"),
    OBTENEBRATION("obt", "Obtenebration"),
    POTENCE("pot", "Potence"),
    PRESENCE("pre", "Presence"),
    PROTEAN("pro", "Protean"),
    QUIETUS("qui", "Quietus"),
    REDEMPTION("red", "Redemption"),
    SANGUINUS("san", "Sanguinus"),
    SERPENTIS("ser", "Serpentis"),
    SPIRITUS("spi", "Spiritus"),
    STRIGA("str", "Striga"),
    TEMPORIS("tem", "Temporis"),
    THANATOSIS("thn", "Thanatosis"),
    THAUMATURGY("tha", "Thaumaturgy", "Blood Sorcery"),
    VALEREN("val", "Valeren"),
    VENGEANCE("ven", "Vengeance"),
    VICISSITUDE("vic", "Vicissitude"),
    VISCERATIKA("vis", "Visceratika"),
    VISION("viz", "Vision");

    private static final Map<String, Discipline> BY_KEY = new HashMap<>();

    static {
        for (Discipline d : values()) {
            BY_KEY.put(d.abbreviation, d);
            for (String name : d.names) {
                BY_KEY.put(name.toLowerCase(Locale.ROOT), d);
            }
        }
    }

    private final String abbreviation;
    private final List<String> names;

    Discipline(String abbreviation, String... names) {
        this.abbreviation = abbreviation;
        this.names = List.of(names);
    }

    public String abbreviation() {
        return abbreviation;
    }

    /** The first name is the CSV's, the others are aliases. */
    public List<String> names() {
        return names;
    }

    /**
     * What the symbol is. Only {@link Kind#DISCIPLINE} counts where the rules or a card say "Discipline" (The Grandest
     * Trick's "require a ... Discipline", Ian Forestal's "any Discipline", Call the Great Beast's chosen Disciplines).
     */
    public enum Kind {
        /** A vampire Discipline. */
        DISCIPLINE,
        /** An imbued virtue: "like Disciplines, but only one level" (VEKN appendix, Imbued rules). */
        VIRTUE,
        /**
         * Maleficia and Striga: a requirement met through master trifles on an infernal vampire, one copy for the basic
         * level and two for superior; the cards say "(not a Discipline)".
         */
        NOT_A_DISCIPLINE,
        /** Flight: a trait (Rulebook p. 41), not a Discipline. */
        TRAIT
    }

    public Kind kind() {
        return switch (this) {
            case DEFENSE, INNOCENCE, JUDGMENT, MARTYRDOM, REDEMPTION, VENGEANCE, VISION -> Kind.VIRTUE;
            case MALEFICIA, STRIGA -> Kind.NOT_A_DISCIPLINE;
            case FLIGHT -> Kind.TRAIT;
            default -> Kind.DISCIPLINE;
        };
    }

    /** By abbreviation or any name, case-insensitive. */
    public static Optional<Discipline> find(String key) {
        return Optional.ofNullable(BY_KEY.get(key.trim().toLowerCase(Locale.ROOT)));
    }
}
