package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardSets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Which names a custom card can't have: those of official cards, as deck lists could not tell them apart. */
final class CustomNames {

    private static final Pattern ADVANCED = Pattern.compile("(?i)\\s*\\(adv\\)$");
    /** What deck lists write behind a name. */
    private static final Pattern BEHIND = Pattern.compile("(?i).*\\((?:adv(?:anced)?\\.?|g\\s*\\d+|group\\s*\\d+|g?\\s*any|custom\\s*\\d*)\\)$");

    private static final Map<String, List<CardSets.Official>> OFFICIAL = new HashMap<>();

    static {
        for (CardSets.Official o : CardSets.cards()) {
            OFFICIAL.computeIfAbsent(CardNames.key(ADVANCED.matcher(o.name()).replaceFirst("")), k -> new ArrayList<>()).add(o);
        }
    }

    private CustomNames() {
    }

    /**
     * Why a card can't have this name, null when it can. An advanced version of an official vampire has the vampire's name, once in a
     * group.
     */
    static String problem(String name, Ir.Traits traits) {
        if (BEHIND.matcher(name).matches()) {
            return "The name can't end in \"" + name.substring(name.lastIndexOf('(')) + "\": deck lists write that behind names.";
        }
        List<CardSets.Official> same = OFFICIAL.getOrDefault(CardNames.key(name), List.of());
        if (same.isEmpty()) {
            return null;
        }
        if (traits.crypt() && traits.advanced() && same.stream().allMatch(CardSets.Official::crypt)) {
            boolean there = same.stream().anyMatch(o -> ADVANCED.matcher(o.name()).find() && o.group().equalsIgnoreCase(String.valueOf(traits.group())));
            return there ? "There is an official advanced " + name + " in this group already." : null;
        }
        return "There is an official card named " + same.getFirst().name() + ": give yours another name.";
    }
}
