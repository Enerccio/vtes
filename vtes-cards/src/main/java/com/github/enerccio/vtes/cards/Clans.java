package com.github.enerccio.vtes.cards;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Canonical clan names with aliases. Only renames the design notes document are folded together (Follower of Set is
 * the Ministry in V5); every other CSV clan name is its own clan until a source says otherwise.
 */
public final class Clans {

    public static final List<String> ALL = List.of(
            "Abomination", "Ahrimane", "Akunanse", "Assamite", "Avenger", "Baali", "Banu Haqim", "Blood Brother", "Brujah",
            "Brujah antitribu", "Caitiff", "Daughter of Cacophony", "Defender", "Gangrel", "Gangrel antitribu", "Gargoyle",
            "Giovanni", "Guruhi", "Harbinger of Skulls", "Hecata", "Innocent", "Ishtarri", "Judge", "Kiasyd", "Lasombra",
            "Malkavian", "Malkavian antitribu", "Martyr", "Ministry", "Nagaraja", "Nosferatu", "Nosferatu antitribu",
            "Osebo", "Pander", "Ravnos", "Redeemer", "Salubri", "Salubri antitribu", "Samedi", "Toreador",
            "Toreador antitribu", "Tremere", "Tremere antitribu", "True Brujah", "Tzimisce", "Ventrue",
            "Ventrue antitribu", "Visionary");

    private static final Map<String, String> BY_KEY = new LinkedHashMap<>();

    static {
        for (String c : ALL) {
            BY_KEY.put(key(c), c);
        }
        BY_KEY.put(key("Follower of Set"), "Ministry");
    }

    private Clans() {
    }

    private static String key(String name) {
        return name.trim().replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    /** "Toreador", "toreador", "Toreador_antitribu", "Follower of Set" (as Ministry). */
    public static Optional<String> canonical(String name) {
        return Optional.ofNullable(BY_KEY.get(key(name)));
    }
}
