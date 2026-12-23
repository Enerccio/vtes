package com.github.enerccio.vtes.bots;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckList;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Decks that won tournaments, in memory: the winning deck archive as KRCG keeps it ({@code twda.json}). Only the cards that have a
 * script are kept, and of the rest of an entry the deck's name, the event and its date. The file is somebody else's: an entry
 * that reads otherwise than expected is passed over.
 */
public final class WinningDecks {

    /** A deck needs so many known cards to be one of the archive. */
    private static final int LEAST_CRYPT = 8;
    private static final int LEAST_LIBRARY = 40;
    /** The most copies of a card that are taken for one. */
    private static final int MOST_COPIES = 90;
    private static final int LONGEST = 120;

    /** How much each part of {@link Likeness} counts. */
    private static final double CARDS = 0.5;
    private static final double CLANS = 0.25;
    private static final double DISCIPLINES = 0.25;

    /**
     * A deck: its cards packed, the id above the count's eight bits.
     *
     * @param date as the archive writes it ("2025-11-29"), or empty
     */
    public record Won(String name, String event, String date, int[] crypt, int[] library) {

        public Map<Integer, Integer> cryptCards() {
            return cards(crypt);
        }

        public Map<Integer, Integer> libraryCards() {
            return cards(library);
        }

        private static Map<Integer, Integer> cards(int[] of) {
            Map<Integer, Integer> out = new TreeMap<>();
            for (int c : of) {
                out.put(c >> 8, c & 0xFF);
            }
            return out;
        }

        int librarySize() {
            int n = 0;
            for (int c : library) {
                n += c & 0xFF;
            }
            return n;
        }
    }

    /**
     * How alike two crypts are, each part from 0 to 1.
     *
     * @param cards       the part of the crypt that is the same cards
     * @param clans       the part of it that is of the same clans
     * @param disciplines how much of their Disciplines they share, a superior one counting twice
     */
    public record Likeness(double cards, double clans, double disciplines) {

        public double all() {
            return CARDS * cards + CLANS * clans + DISCIPLINES * disciplines;
        }
    }

    /**
     * A deck of the archive with how alike its crypt is.
     *
     * @param library the part of the library that is the same cards, 0 to 1
     */
    public record Similar(Won deck, Likeness likeness, double library) {
    }

    /** What a crypt is made of, in parts of it: the cards, their clans, and the levels of their Disciplines (0 to 2 a vampire). */
    private record Make(Map<Integer, Double> cards, Map<String, Double> clans, double[] disciplines) {
    }

    private final CardRegistry registry;
    private final List<Won> decks;
    /** In how many decks each library card is. */
    private final Map<Integer, Integer> playing = new HashMap<>();
    private final int passedOver;

    private WinningDecks(CardRegistry registry, List<Won> decks, int passedOver) {
        this.registry = registry;
        this.decks = List.copyOf(decks);
        this.passedOver = passedOver;
        for (Won w : decks) {
            for (int c : w.library) {
                playing.merge(c >> 8, 1, Integer::sum);
            }
        }
    }

    // ---- reading ------------------------------------------------------------------------------------------------------

    /** Reads the archive: an object (or an array) of decks, each with {@code cards} of {@code id} and {@code count}. */
    public static WinningDecks read(InputStream json, CardRegistry registry) throws IOException {
        List<Won> out = new ArrayList<>();
        int passedOver = 0;
        try (JsonParser p = new JsonFactory().createParser(json)) {
            JsonToken first = p.nextToken();
            if (first != JsonToken.START_OBJECT && first != JsonToken.START_ARRAY) {
                throw new IOException("the archive of winning decks is not a list of decks");
            }
            JsonToken end = first == JsonToken.START_OBJECT ? JsonToken.END_OBJECT : JsonToken.END_ARRAY;
            for (JsonToken t = p.nextToken(); t != end; t = p.nextToken()) {
                if (t == null) {
                    throw new IOException("the archive of winning decks breaks off");
                }
                if (t == JsonToken.FIELD_NAME) {
                    continue;
                }
                Won w = t == JsonToken.START_OBJECT ? deck(p, registry) : null;
                if (t == JsonToken.START_ARRAY) {
                    p.skipChildren();
                }
                if (w == null) {
                    passedOver++;
                } else {
                    out.add(w);
                }
            }
        }
        return new WinningDecks(registry, out, passedOver);
    }

    /** One entry; null when it has too few known cards to be a deck. */
    private static Won deck(JsonParser p, CardRegistry registry) throws IOException {
        String name = "";
        String[] event = {"", ""};
        Map<Integer, Integer> crypt = new TreeMap<>();
        Map<Integer, Integer> library = new TreeMap<>();
        while (p.nextToken() == JsonToken.FIELD_NAME) {
            String field = p.currentName();
            JsonToken value = p.nextToken();
            if ("name".equals(field) && value == JsonToken.VALUE_STRING) {
                name = text(p);
            } else if ("event".equals(field) && value == JsonToken.START_OBJECT) {
                event = event(p);
            } else if ("cards".equals(field) && value == JsonToken.START_ARRAY) {
                cards(p, registry, crypt, library);
            } else {
                p.skipChildren();
            }
        }
        return size(crypt) < LEAST_CRYPT || size(library) < LEAST_LIBRARY ? null : new Won(name, event[0], event[1], packed(crypt), packed(library));
    }

    private static String[] event(JsonParser p) throws IOException {
        String[] out = {"", ""};
        while (p.nextToken() == JsonToken.FIELD_NAME) {
            String field = p.currentName();
            JsonToken value = p.nextToken();
            if ("name".equals(field) && value == JsonToken.VALUE_STRING) {
                out[0] = text(p);
            } else if ("date".equals(field) && value == JsonToken.VALUE_STRING) {
                out[1] = p.getText().matches("\\d{4}(-\\d\\d){0,2}") ? p.getText() : "";
            } else {
                p.skipChildren();
            }
        }
        return out;
    }

    private static void cards(JsonParser p, CardRegistry registry, Map<Integer, Integer> crypt, Map<Integer, Integer> library) throws IOException {
        for (JsonToken t = p.nextToken(); t != null && t != JsonToken.END_ARRAY; t = p.nextToken()) {
            if (t != JsonToken.START_OBJECT) {
                p.skipChildren();
                continue;
            }
            int id = 0;
            int count = 0;
            while (p.nextToken() == JsonToken.FIELD_NAME) {
                String field = p.currentName();
                JsonToken value = p.nextToken();
                if ("id".equals(field)) {
                    id = p.getValueAsInt(0);
                } else if ("count".equals(field)) {
                    count = p.getValueAsInt(0);
                }
                if (value.isStructStart()) {
                    p.skipChildren();
                }
            }
            Ir.CardProgram card = registry.find(id).orElse(null);
            if (card != null && count > 0 && count <= MOST_COPIES) {
                (card.traits().crypt() ? crypt : library).merge(id, count, (a, b) -> Math.min(MOST_COPIES, a + b));
            }
        }
    }

    private static String text(JsonParser p) throws IOException {
        String s = p.getText().strip();
        return s.length() <= LONGEST ? s : s.substring(0, LONGEST);
    }

    private static int size(Map<Integer, Integer> cards) {
        return cards.values().stream().mapToInt(x -> x).sum();
    }

    private static int[] packed(Map<Integer, Integer> cards) {
        return cards.entrySet().stream().mapToInt(e -> e.getKey() << 8 | e.getValue()).toArray();
    }

    // ---- asking -------------------------------------------------------------------------------------------------------

    public List<Won> decks() {
        return decks;
    }

    /** How many entries of the file are no deck here: too few cards that have a script, or not to be read. */
    public int passedOver() {
        return passedOver;
    }

    /** In how many of all the decks a library card is. */
    public int playing(int card) {
        return playing.getOrDefault(card, 0);
    }

    /**
     * The decks with an alike crypt, the most alike first. The library has a say only in which come first: a crypt can be played in
     * several ways, and a deck is best compared with those that play it the same way.
     *
     * @param library the deck's library cards with their counts
     * @param least   the {@link Likeness#all} a deck needs
     * @param most    how many decks at the most
     */
    public List<Similar> similar(Map<Ir.CardProgram, Integer> crypt, Map<Integer, Integer> library, double least, int most) {
        Make mine = make(crypt);
        List<Similar> out = new ArrayList<>();
        Map<Integer, Ir.CardProgram> known = new HashMap<>();
        for (Won w : decks) {
            Map<Ir.CardProgram, Integer> theirs = new HashMap<>();
            for (int c : w.crypt) {
                theirs.put(known.computeIfAbsent(c >> 8, registry::get), c & 0xFF);
            }
            Likeness l = likeness(mine, make(theirs));
            if (l.all() >= least) {
                out.add(new Similar(w, l, common(w.library, library)));
            }
        }
        out.sort(Comparator.comparingDouble((Similar s) -> s.likeness().all() + s.library()).thenComparing(s -> s.deck().date()).reversed());
        return List.copyOf(out.subList(0, Math.min(most, out.size())));
    }

    /** The part of the larger library that is in both. */
    private static double common(int[] packed, Map<Integer, Integer> library) {
        int both = 0;
        int size = 0;
        for (int c : packed) {
            size += c & 0xFF;
            both += Math.min(c & 0xFF, library.getOrDefault(c >> 8, 0));
        }
        return both / (double) Math.max(1, Math.max(size, sum(library.values())));
    }

    static Likeness likeness(Map<Ir.CardProgram, Integer> a, Map<Ir.CardProgram, Integer> b) {
        return likeness(make(a), make(b));
    }

    private static Likeness likeness(Make a, Make b) {
        double least = 0;
        double most = 0;
        for (int i = 0; i < a.disciplines.length; i++) {
            least += Math.min(a.disciplines[i], b.disciplines[i]);
            most += Math.max(a.disciplines[i], b.disciplines[i]);
        }
        return new Likeness(common(a.cards, b.cards), common(a.clans, b.clans), most == 0 ? 0 : least / most);
    }

    private static <T> double common(Map<T, Double> a, Map<T, Double> b) {
        double out = 0;
        for (Map.Entry<T, Double> e : a.entrySet()) {
            out += Math.min(e.getValue(), b.getOrDefault(e.getKey(), 0.0));
        }
        return out;
    }

    private static Make make(Map<Ir.CardProgram, Integer> crypt) {
        double size = sum(crypt.values());
        Map<Integer, Double> cards = new HashMap<>();
        Map<String, Double> clans = new HashMap<>();
        double[] disciplines = new double[Discipline.values().length];
        crypt.forEach((p, n) -> {
            cards.put(p.id(), n / size);
            clans.merge(DeckList.clan(p), n / size, Double::sum);
            p.traits().disciplines().forEach(g -> g.forEach(d -> disciplines[d.discipline().ordinal()] += (d.superior() ? 2 : 1) * n / size));
        });
        return new Make(cards, clans, disciplines);
    }

    private static int sum(Collection<Integer> of) {
        return of.stream().mapToInt(x -> x).sum();
    }
}
