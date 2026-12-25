package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.vtes.bots.draft.ProductRuns.Run;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The runs of the tests of products, a file for each test in {@code product-tests} of the data folder: a line of JSON for each run, compressed one by one and written behind the others
 * as soon as it is played. A run has the picks, decks and results; its games are not kept, because they can be played again from these.
 */
public class RunFiles {

    private static final Logger log = LoggerFactory.getLogger(RunFiles.class);
    private static final String EXT = ".runs.gz";

    private final Configuration configuration;

    public RunFiles(Configuration configuration) {
        this.configuration = configuration;
    }

    public Path folder() {
        return configuration.getFolder().toPath().resolve("product-tests").toAbsolutePath().normalize();
    }

    private Path file(String test) {
        if (!test.matches("[\\w-]+")) {
            throw new IllegalArgumentException("no test is called " + test);
        }
        return folder().resolve(test + EXT);
    }

    private static byte[] pack(Run run) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (OutputStream out = new GZIPOutputStream(packed)) {
            out.write((TestSheet.write(run) + "\n").getBytes(StandardCharsets.UTF_8));
        }
        return packed.toByteArray();
    }

    synchronized void add(String test, Run run) throws IOException {
        Files.createDirectories(folder());
        Files.write(file(test), pack(run), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    boolean there(String test) {
        return Files.isRegularFile(file(test));
    }

    /** The runs by their numbers. What was being written as the app went down is left out, and with it whatever is behind it. */
    synchronized Map<Integer, Run> read(String test) throws IOException {
        Map<Integer, Run> out = new TreeMap<>();
        if (!there(test)) {
            return out;
        }
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(file(test))), StandardCharsets.UTF_8))) {
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                Run r = TestSheet.read(line, Run.class);
                out.putIfAbsent(r.number(), r);
            }
        } catch (IOException | IllegalStateException e) {
            log.warn("The runs of the test {} end with one that can't be read: {}", test, e.toString());
        }
        return out;
    }

    /** The runs, before others are written behind them: the file has nothing but them then, so that no rest of a run hides the next ones. */
    synchronized Map<Integer, Run> open(String test) throws IOException {
        Map<Integer, Run> out = read(test);
        if (there(test)) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            for (Run r : out.values()) {
                all.write(pack(r));
            }
            Path next = folder().resolve(test + ".new");
            Files.write(next, all.toByteArray());
            Files.move(next, file(test), StandardCopyOption.REPLACE_EXISTING);
        }
        return out;
    }

    synchronized void clear(String test) throws IOException {
        Files.deleteIfExists(file(test));
    }

    /** The tests that have runs here. */
    List<String> tests() throws IOException {
        if (!Files.isDirectory(folder())) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(EXT)).map(n -> n.substring(0, n.length() - EXT.length())).toList();
        }
    }
}
