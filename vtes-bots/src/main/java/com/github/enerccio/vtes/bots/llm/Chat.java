package com.github.enerccio.vtes.bots.llm;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * What passed between the game and its models, word for word: what each was sent, what it looked up, what it answered and why.
 * Kept in a file beside the saved game (gzipped, one JSON object a line), to see afterwards why a seat played as it did.
 */
public final class Chat {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** What an entry is: the system prompt, a question, a cycle's summary, the lessons of the game, or a call that failed. */
    public enum Kind { SYSTEM, QUESTION, SUMMARY, LESSONS, FAILURE }

    /** A tool the model called before it answered, with what it was told. */
    public record Lookup(String tool, String input, String output) {
    }

    /**
     * @param seat     the model's seat
     * @param turn     the turn number
     * @param answer   the number of answers the game had when it was asked: the answer it led to is the next one; -1 for none
     * @param question the kind of question ("action.block"), empty for the other kinds of entries
     * @param sent     what the model was sent, whole
     * @param reply    what it chose (the option's label), or wrote
     * @param reason   the reason it gave
     */
    public record Entry(Kind kind, int seat, int turn, int answer, String question, String sent, List<Lookup> lookups, String reply,
                        String reason, long millis) {
        public Entry {
            lookups = lookups == null ? List.of() : List.copyOf(lookups);
        }

        public Entry at(int answer) {
            return new Entry(kind, seat, turn, answer, question, sent, lookups, reply, reason, millis);
        }
    }

    private Chat() {
    }

    public static void write(Path file, List<Entry> entries) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(tmp)),
                StandardCharsets.UTF_8))) {
            for (Entry e : entries) {
                w.write(JSON.writeValueAsString(e));
                w.write('\n');
            }
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** The entries of a file, none when there is no file. */
    public static List<Entry> read(Path file) throws IOException {
        List<Entry> out = new ArrayList<>();
        if (Files.exists(file)) {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(file)),
                    StandardCharsets.UTF_8))) {
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    out.add(JSON.readValue(l, Entry.class));
                }
            }
        }
        return out;
    }
}
