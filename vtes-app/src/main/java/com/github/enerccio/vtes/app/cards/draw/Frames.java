package com.github.enerccio.vtes.app.cards.draw;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Clans;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Which file of the {@link CardAssets} shows what: the frames, and the icons of clans, types, disciplines and paths. Null for what has no picture. */
public final class Frames {

    /**
     * @param frame    its frame, {@link #ANY_CLAN} when it has none of its own
     * @param icon     its icon, null when it has none
     * @param inFrame  whether the frame shows the icon already
     * @param x        where its icon stands on a crypt card
     * @param libraryX the same on a library card
     */
    record Clan(String frame, String icon, boolean inFrame, int x, int libraryX, int width, int height) {
    }

    static final String ANY_CLAN = "Classic Vampire/AltClanFrame.png";
    /** A frame whose column of icons is empty, to cover the Caitiff's icon in the one for any clan. */
    static final String EMPTY_COLUMN = "Classic Vampire/AltTzimisceFrame.png";
    private static final Map<String, Clan> CLANS = new TreeMap<>();
    /** The frames of the library by the maker's name. */
    private static final Map<String, String> TYPES = new TreeMap<>();
    private static final Map<String, List<CardType>> OF_TYPES = new java.util.LinkedHashMap<>();
    private static final Map<Discipline, String> DISCIPLINES = new java.util.EnumMap<>(Discipline.class);

    private static void modern(String clan, String file, int x, int libraryX, int w, int h) {
        CLANS.put(clan, new Clan("Classic Vampire/Alt" + file + "Frame.png", "Vampire/" + file + "Icon.png", false, x, libraryX, w, h));
    }

    /** One of the older clans, whose frame shows its icon. */
    private static void older(String clan, String frame, String icon, int w, int h) {
        CLANS.put(clan, new Clan("Custom/Classic Vampire/" + frame + ".png", icon == null ? null : "Vampire/" + icon + "Icon.png", true, 38, 38, w, h));
    }

    private static void type(String name, CardType... types) {
        TYPES.put(name, "Classic Minion/Alt" + name + "Frame.png");
        OF_TYPES.put(name, List.of(types));
    }

    static {
        for (String c : Clans.ALL) {
            CLANS.put(c, new Clan(ANY_CLAN, null, false, 38, 38, 80, 80));
        }
        for (String c : List.of("Assamite", "Banu Haqim")) {
            modern(c, "BanuHaquim", 38, 38, 90, 90);
        }
        for (String c : List.of("Brujah", "Ravnos", "Toreador", "Tremere", "Ventrue")) {
            modern(c, c, 38, 38, 90, 90);
        }
        modern("Gangrel", "Gangrel", 35, 35, 95, 84);
        modern("Hecata", "Hecata", 35, 35, 99, 88);
        modern("Lasombra", "Lasombra", 44, 39, 77, 66);
        modern("Malkavian", "Malkavian", 54, 54, 56, 110);
        modern("Ministry", "Ministry", 30, 30, 110, 56);
        modern("Nosferatu", "Nosferatu", 50, 50, 67, 100);
        modern("Salubri", "Salubri", 38, 38, 85, 70);
        modern("Tzimisce", "Tzimisce", 43, 38, 77, 77);
        for (String c : List.of("Brujah", "Gangrel", "Malkavian", "Nosferatu", "Salubri", "Toreador", "Tremere", "Ventrue")) {
            older(c + " antitribu", c + "Anti", "A" + c, 80, 80);
        }
        older("Ahrimane", "Ahrimane", "Ahrimanes", 90, 74);
        older("Baali", "Baali", "Baali", 80, 80);
        older("Blood Brother", "BloodBrothers", "BB", 80, 80);
        older("Daughter of Cacophony", "DoC", "Daughters", 85, 50);
        older("Gargoyle", "Gargoyle", null, 80, 80);
        older("Giovanni", "Giovanni", "Giovanni", 80, 80);
        older("Guruhi", "guruhi", "Guruhi", 80, 80);
        older("Harbinger of Skulls", "HoS", "Harbingers", 80, 80);
        older("Ishtarri", "ishtarri", null, 80, 80);
        older("Kiasyd", "Kiasyd", "Kiasyd", 80, 80);
        older("Nagaraja", "Nagaraja", "Nagaraja", 85, 50);
        older("Pander", "Pander", "Pander", 80, 80);
        older("Samedi", "Samedi", "Samedi", 80, 84);
        older("True Brujah", "TrueBrujah", null, 80, 80);
        CLANS.put("Caitiff", new Clan(ANY_CLAN, null, true, 38, 38, 80, 80)); // the frame for any clan shows theirs
        CLANS.put("Abomination", new Clan(ANY_CLAN, "Vampire/AbominationIcon.png", false, 38, 38, 80, 84));

        type("Action", CardType.ACTION);
        type("Modifier", CardType.ACTION_MODIFIER);
        type("Reaction", CardType.REACTION);
        type("Combat", CardType.COMBAT);
        type("Political", CardType.POLITICAL_ACTION);
        type("Equipment", CardType.EQUIPMENT);
        type("Ally", CardType.ALLY);
        type("Retainer", CardType.RETAINER);
        type("Master", CardType.MASTER);
        type("Event", CardType.EVENT);
        type("ActionCombat", CardType.ACTION, CardType.COMBAT);
        type("ActionReaction", CardType.ACTION, CardType.REACTION);
        type("ModifierCombat", CardType.ACTION_MODIFIER, CardType.COMBAT);
        type("ModifierReaction", CardType.ACTION_MODIFIER, CardType.REACTION);
        type("CombatReaction", CardType.COMBAT, CardType.REACTION);
        type("CombatEquipment", CardType.COMBAT, CardType.EQUIPMENT);
        type("CombatRetainer", CardType.COMBAT, CardType.RETAINER);
        type("ModifierAlly", CardType.ACTION_MODIFIER, CardType.ALLY);
        type("ReactionRetainer", CardType.REACTION, CardType.RETAINER);

        for (Discipline d : Discipline.values()) {
            if (d.kind() == Discipline.Kind.DISCIPLINE) {
                DISCIPLINES.put(d, d.names().getFirst());
            }
        }
        // the maker's own spellings, and the name of today
        DISCIPLINES.put(Discipline.THAUMATURGY, "BloodSorcery");
        DISCIPLINES.put(Discipline.DAIMOINON, "Daimonion");
        DISCIPLINES.put(Discipline.MELPOMINEE, "Melopomine");
    }

    private Frames() {
    }

    /** The names a {@code Look} may give its frame: the clans, and the types of the library as "Action" and "ActionCombat". */
    public static Set<String> known() {
        Set<String> out = new TreeSet<>(CLANS.keySet());
        out.addAll(TYPES.keySet());
        return out;
    }

    static Clan clan(String clan) {
        return CLANS.getOrDefault(clan, new Clan(ANY_CLAN, null, false, 38, 38, 80, 80));
    }

    /** The name of the frame of a card: its clan's, or that of its types. */
    static String name(Ir.Traits traits) {
        if (traits.crypt()) {
            return traits.clans().isEmpty() ? "" : traits.clans().getFirst();
        }
        List<CardType> types = traits.types();
        for (Map.Entry<String, List<CardType>> e : OF_TYPES.entrySet()) {
            if (e.getValue().size() == types.size() && e.getValue().containsAll(types)) {
                return e.getKey();
            }
        }
        for (Map.Entry<String, List<CardType>> e : OF_TYPES.entrySet()) {
            if (!types.isEmpty() && e.getValue().equals(List.of(types.getFirst()))) {
                return e.getKey();
            }
        }
        return "Event"; // powers and convictions
    }

    /** The file of a frame of that name for a crypt or a library card; a name of the other side is none of them. */
    static String frame(String name, boolean crypt) {
        return crypt ? clan(name).frame() : TYPES.getOrDefault(name, TYPES.get("Event"));
    }

    static boolean fits(String name, boolean crypt) {
        return crypt ? CLANS.containsKey(name) : TYPES.containsKey(name);
    }

    static String discipline(DisciplineLevel level) {
        if (level.discipline() == Discipline.FLIGHT) {
            return "Discipline Icons/Flight.png";
        }
        String name = DISCIPLINES.get(level.discipline());
        return name == null ? null : "Discipline Icons/" + (level.superior() ? "Superior" : "Inferior") + name + ".png";
    }

    static String type(CardType type) {
        return switch (type) {
            case ACTION -> "Minion/Action.png";
            case ACTION_MODIFIER -> "Minion/Modifier.png";
            case REACTION -> "Minion/Reaction.png";
            case COMBAT -> "Minion/Combat.png";
            case POLITICAL_ACTION -> "Minion/Political.png";
            case EQUIPMENT -> "Minion/Equipment.png";
            case ALLY -> "Minion/Ally.png";
            case RETAINER -> "Minion/Retainer.png";
            case EVENT -> "Minion/Event.png";
            case MASTER, POWER, CONVICTION, VAMPIRE, IMBUED -> null;
        };
    }

    /** @param libraryX where it stands on a library card, {@code x} and so on on a crypt card */
    record Path(String icon, int x, int y, int width, int height, int libraryX, int libraryY, int libraryWidth, int libraryHeight) {
    }

    static Path path(String path) {
        return switch (path) {
            case "Caine" -> new Path("Discipline Icons/ACaine.png", 44, 269, 78, 107, 51, 372, 60, 82);
            case "Cathari" -> new Path("Discipline Icons/ACathari.png", 36, 281, 90, 75, 41, 384, 80, 67);
            case "Death and the Soul" -> new Path("Discipline Icons/ADeath.png", 43, 278, 80, 88, 46, 381, 73, 81);
            case "Power and the Inner Voice" -> new Path("Discipline Icons/AInner.png", 43, 278, 78, 89, 46, 381, 72, 82);
            default -> null;
        };
    }

    static final String REFLEX = "Minion/Reflex.png";
    static final String DIRECTED = "Discipline Icons/Directed.png";
    static final String MERGED = "Discipline Icons/Merged.png";
    static final String BURN_OPTION = "Discipline Icons/Burn.png";
    static final String ADVANCED = "Vampire/Advanced.png";
    static final String CAPACITY = "Vampire/Capacity.png";
    static final String BLOOD = "Minion/Blood.png";
    static final String POOL = "Minion/Pool.png";
    static final String BACKGROUND = "Border/Border Background.png";
    static final String EDGE = "Border/Border.png";

    static final String TEXT = "Fonts/Latin/Gill Sans Medium.otf";
    static final String TEXT_BOLD = "Fonts/Latin/Gill Sans Bold.otf";
    static final String TEXT_ITALIC = "Fonts/Latin/Gill Sans Italic.otf";
    static final String TEXT_BOLD_ITALIC = "Fonts/Latin/Gill Sans Bold Italic.otf";
    static final String SMALL = "Fonts/Latin/GillSans Condensed.otf";
    static final String NAME = "Fonts/Latin/Matrix-Bold.ttf";
    static final String NUMBER = "Fonts/Latin/quorum_black_bt.ttf";

    /** Every picture a card can need, by its name in the maker's folder. */
    static List<String> pictures() {
        Set<String> out = new TreeSet<>(TYPES.values());
        for (Clan c : CLANS.values()) {
            out.add(c.frame());
            if (c.icon() != null) {
                out.add(c.icon());
            }
        }
        for (Discipline d : DISCIPLINES.keySet()) {
            out.add(discipline(new DisciplineLevel(d, false)));
            out.add(discipline(new DisciplineLevel(d, true)));
        }
        out.add(discipline(new DisciplineLevel(Discipline.FLIGHT, false)));
        for (CardType t : CardType.values()) {
            if (type(t) != null) {
                out.add(type(t));
            }
        }
        for (String p : com.github.enerccio.vtes.dsl.catalog.Catalog.PATHS) {
            if (path(p) != null) {
                out.add(path(p).icon());
            }
        }
        for (String w : List.of("Action", "Modifier", "Reaction", "Combat", "Political", "Equip", "Recruit", "Employ", "Event", "Master", "1Vote")) {
            out.add(word(w));
        }
        out.addAll(List.of(REFLEX, DIRECTED, MERGED, BURN_OPTION, ADVANCED, CAPACITY, BLOOD, POOL, BACKGROUND, EDGE));
        return new ArrayList<>(out);
    }

    /** The picture of a word under an icon. */
    static String word(String word) {
        return "Minion/" + word + "Text.png";
    }

    static List<String> fonts() {
        return List.of(TEXT, TEXT_BOLD, TEXT_ITALIC, TEXT_BOLD_ITALIC, SMALL, NAME, NUMBER);
    }
}
