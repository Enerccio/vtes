package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.cards.CustomCardService.Origin;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.ImportFile.Group;
import com.github.enerccio.vtes.app.cards.ImportFile.Incoming;
import com.github.enerccio.vtes.app.cards.draw.ArtReader;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.engine.Rarity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * Makes cards and sets of the current user of what is in an {@link ImportFile}. Nothing is published. Each card remembers the id it had in the file, so that
 * the next import finds it again: it can update it, but takes what was changed here since only when the user says so.
 */
public class CardImport {

    private static final Logger log = LoggerFactory.getLogger(CardImport.class);

    /** What the app has of a card in the file. */
    public enum Status {
        /** Nothing: it becomes a new card. */
        NEW,
        /** The card as it is in the file. */
        SAME,
        /** The card as an earlier import left it, and the file has another one now. */
        UPDATED,
        /** A card whose draft was changed here since the last import. */
        CHANGED_HERE,
        /** The card is in the trash. */
        IN_TRASH
    }

    /**
     * What would become of a card in the file.
     *
     * @param there  the card of the user that it is already, or null
     * @param errors of its script, for people
     * @param clash  another card has its name, for people, or null
     */
    public record Row(Group group, Incoming card, Status status, Own there, List<String> errors, String clash) {

        /** Whether it is imported unless the user says otherwise. */
        public boolean wanted() {
            return status == Status.NEW || status == Status.UPDATED;
        }

        public boolean possible() {
            return status != Status.SAME && status != Status.IN_TRASH;
        }

        /** It could be published as it is. */
        public boolean ready() {
            return errors.isEmpty() && clash == null && card.unfinished() == null;
        }
    }

    /** The cards of a file, and where they would go. */
    public record Preview(ImportFile file, List<Row> rows) {
    }

    /** Something that went wrong or is missing with a card. */
    public record Trouble(String uuid, String name, String what) {
    }

    /**
     * What came of an import.
     *
     * @param sets the uuids of the sets by their names
     */
    public record Result(int made, int updated, Map<String, String> sets, List<Trouble> troubles, String single) {
    }

    private final CustomCardService service;
    private final CustomSetService sets;
    private final CustomCardImages images;

    public CardImport(CustomCardService service, CustomSetService sets, CustomCardImages images) {
        this.service = service;
        this.sets = sets;
        this.images = images;
    }

    /** What an import of the file would do for the current user. */
    public Preview preview(ImportFile file) throws Exception {
        Map<String, Own> known = new HashMap<>();
        Map<String, List<Own>> names = new HashMap<>();
        for (Own o : service.own()) {
            known.put(o.card().getUuid(), o);
            names.computeIfAbsent(CardNames.key(o.card().getName()), _ -> new ArrayList<>()).add(o);
        }
        for (Own o : List.copyOf(known.values())) { // where it came from counts before what it is
            if (o.card().getSource() != null) {
                known.put(o.card().getSource(), o);
            }
        }
        Set<String> thrown = new java.util.HashSet<>();
        for (CustomCard c : service.thrown()) {
            thrown.add(c.getUuid());
            thrown.add(String.valueOf(c.getSource()));
        }
        List<Row> rows = new ArrayList<>();
        Set<String> inFile = new java.util.HashSet<>();
        for (Group g : file.groups()) {
            for (Incoming c : g.cards()) {
                Own there = c.id() == null ? null : known.get(c.id());
                Status status = there != null ? status(there, c) : c.id() != null && thrown.contains(c.id()) ? Status.IN_TRASH : Status.NEW;
                CardScripts.Result r = CardScripts.compileCustom(CustomChecks.FIRST_ID, ScriptText.copied(c.script(), CustomChecks.FIRST_ID, c.name()), there == null || there.published() == null ? null : there.card().isCrypt());
                List<String> errors = r.errors().stream().map(d -> "Line " + d.pos().line() + ": " + d.message()).toList();
                rows.add(new Row(g, c, status, there, errors, clash(c, there, r, names, inFile)));
            }
        }
        return new Preview(file, List.copyOf(rows));
    }

    private static Status status(Own there, Incoming c) {
        boolean here = !there.state().equals(there.card().getSourceState());
        return here ? Status.CHANGED_HERE : c.hash().equals(there.card().getSourceHash()) ? Status.SAME : Status.UPDATED;
    }

    private static String clash(Incoming c, Own there, CardScripts.Result r, Map<String, List<Own>> names, Set<String> inFile) {
        String key = CardNames.key(c.name());
        String official = r.scripts().cards().isEmpty() ? null : CustomNames.problem(c.name(), r.scripts().cards().getFirst().traits());
        boolean twice = !inFile.add(key);
        return official != null ? official
                : names.getOrDefault(key, List.of()).stream().anyMatch(o -> there == null || o.card().getNumber() != there.card().getNumber()) ? "You have another card of this name."
                : twice ? "The file has another card of this name." : null;
    }

    /**
     * Imports these rows of a preview, card by card, until it is told to stop; what is done by then stays. One that fails doesn't hold up the others.
     *
     * @param done told how many cards are done
     */
    public Result run(Preview preview, List<Row> chosen, BooleanSupplier stop, IntConsumer done) throws Exception {
        int made = 0;
        int updated = 0;
        int n = 0;
        String single = null;
        Map<String, String> into = new LinkedHashMap<>();
        List<Trouble> troubles = new ArrayList<>();
        for (Group g : preview.file().groups()) {
            List<String> cards = new ArrayList<>();
            for (Row row : chosen) {
                if (row.group() != g || !row.possible()) {
                    continue;
                }
                if (stop.getAsBoolean()) {
                    break;
                }
                try {
                    String uuid = take(preview.file(), row, troubles);
                    cards.add(uuid);
                    single = uuid;
                    if (row.there() == null) {
                        made++;
                    } else {
                        updated++;
                    }
                } catch (IllegalArgumentException e) {
                    troubles.add(new Trouble(null, row.card().name(), "It was not imported: " + e.getMessage()));
                } catch (Exception e) {
                    log.error("A card could not be imported", e);
                    troubles.add(new Trouble(null, row.card().name(), "It was not imported: something went wrong on the server."));
                }
                done.accept(++n);
            }
            if (g.name() != null && !cards.isEmpty()) {
                CustomSet s = set(preview, g, troubles);
                sets.add(s.getUuid(), cards.stream().filter(new java.util.HashSet<>(free(cards, s))::contains).toList());
                into.put(s.getName(), s.getUuid());
            }
        }
        return new Result(made, updated, into, List.copyOf(troubles), made + updated == 1 ? single : null);
    }

    /** Of these cards, those that are in no set yet: one that the user has put into another set stays there. */
    private List<String> free(List<String> cards, CustomSet s) throws Exception {
        List<String> out = new ArrayList<>();
        for (String uuid : cards) {
            Own o = service.own(uuid);
            if (o.place() == null || o.place().set().equals(s.getUuid())) {
                out.add(uuid);
            }
        }
        return out;
    }

    /** The set the group's cards went into before, or one of its name, or a new one. */
    private CustomSet set(Preview preview, Group g, List<Trouble> troubles) throws Exception {
        for (Row r : preview.rows()) {
            if (r.group() == g && r.there() != null && r.there().card().getSource() != null && r.there().place() != null) {
                CustomSet s = sets.own(r.there().place().set());
                if (s != null) {
                    return s;
                }
            }
        }
        for (CustomSetService.Counted c : sets.own()) {
            if (c.set().getName().equalsIgnoreCase(g.name())) {
                return c.set();
            }
        }
        CustomSet s = sets.create(g.name());
        sets.change(s.getUuid(), g.name(), g.abbreviation(), g.format());
        try {
            byte[] symbol = preview.file().bytes(g.symbol(), ArtReader.BYTES);
            if (symbol != null) {
                images.symbol(s.getUuid(), symbol);
            }
        } catch (IllegalArgumentException e) {
            troubles.add(new Trouble(null, g.name(), "The symbol of the set is left out: " + e.getMessage()));
        }
        return s;
    }

    private String take(ImportFile file, Row row, List<Trouble> troubles) throws Exception {
        Incoming c = row.card();
        String missing = null;
        byte[] art = null;
        Look look = c.look();
        try {
            art = file.bytes(c.art(), ArtReader.BYTES);
            Dimension size = art == null || c.box() == null ? null : ArtReader.size(art);
            look = size == null ? look : look.crop(crop(c.box(), size));
        } catch (IllegalArgumentException e) {
            missing = e.getMessage();
        }
        Own there = row.there();
        String uuid = service.arrive(there == null ? null : there.card().getUuid(), c.script(), look, new Origin(c.id(), c.hash(), c.rarity(), c.unfinished())).card().getUuid();
        try {
            if (art != null) {
                images.art(uuid, art);
            }
        } catch (IllegalArgumentException e) {
            missing = e.getMessage();
        }
        try {
            byte[] clan = file.bytes(c.clan(), ArtReader.BYTES);
            if (clan != null) {
                images.clan(uuid, clan);
            }
        } catch (IllegalArgumentException e) {
            troubles.add(new Trouble(uuid, c.name(), "Its clan symbol is left out: " + e.getMessage()));
        }
        if (missing != null) {
            troubles.add(new Trouble(uuid, c.name(), "It is imported without its picture: " + missing));
        }
        service.arrived(uuid);
        return uuid;
    }

    /** The part of a picture in its pixels as a part of the whole, null when that makes no sense. */
    static Look.Crop crop(double[] box, Dimension size) {
        double x = Math.clamp(box[0] / size.width, 0, 1);
        double y = Math.clamp(box[1] / size.height, 0, 1);
        double w = Math.clamp(box[2] / size.width, 0, 1) - x;
        double h = Math.clamp(box[3] / size.height, 0, 1) - y;
        return w < 0.01 || h < 0.01 ? null : new Look.Crop(x, y, w, h);
    }
}
