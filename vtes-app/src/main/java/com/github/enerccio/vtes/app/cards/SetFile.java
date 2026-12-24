package com.github.enerccio.vtes.app.cards;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.engine.Rarity;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A set of custom cards as a file, to take it from one copy of the app to another: a zip with what the set is ({@code set.json}), its symbol
 * ({@code symbol.png}) and a folder for each card that has what the file of a single card has ({@link CardFile}). {@link ImportFile} reads it.
 */
public class SetFile {

    static final String SET = "set.json";
    static final String SYMBOL = "symbol.png";

    /**
     * The set's {@code set.json}.
     *
     * @param vtes  1, which also says what the file is
     * @param cards in their order
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Head(int vtes, String name, String abbreviation, String format, List<Card> cards) {
    }

    /**
     * @param folder     where in the zip its files are
     * @param id         tells the card again when the file is imported twice
     * @param unfinished {@link CustomCard#getUnfinished}
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Card(String folder, String id, Rarity rarity, String unfinished) {
    }

    private final CustomSetService sets;
    private final CustomCardImages images;

    public SetFile(CustomSetService sets, CustomCardImages images) {
        this.sets = sets;
        this.images = images;
    }

    /** Writes a set of the current user, its cards' drafts as they are now. The stream stays open. */
    public void write(String set, OutputStream out) throws Exception {
        CustomSet s = sets.own(set);
        if (s == null) {
            throw new IllegalArgumentException("The set is not there any more, or it is not yours.");
        }
        List<Own> cards = sets.cards(set);
        List<Card> heads = new ArrayList<>();
        for (Own o : cards) {
            CustomCard c = o.card();
            heads.add(new Card("cards/%03d".formatted(heads.size() + 1), c.getSource() == null ? c.getUuid() : c.getSource(), c.getRarity(), c.getUnfinished()));
        }
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        entry(zip, SET, new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsBytes(new Head(1, s.getName(), s.getAbbreviation(), s.getFormat(), heads)));
        byte[] symbol = images.symbol(s.getSymbol());
        if (symbol != null) {
            entry(zip, SYMBOL, symbol);
        }
        for (int i = 0; i < cards.size(); i++) {
            for (var f : images.content(cards.get(i).card().getUuid()).files().entrySet()) {
                entry(zip, heads.get(i).folder() + "/" + f.getKey(), f.getValue());
            }
        }
        zip.finish();
    }

    private static void entry(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }
}
