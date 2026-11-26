package com.github.enerccio.vtes.scripts;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The card scripts shipped in this module ({@code cards/} on the classpath). Compile them with
 * {@code CardScripts.compileCardFiles}. The build writes {@code cards/index.txt}, one script path per line, so they are
 * read one by one as resources, in any class loader (a jar, a WAR in a servlet container); only when the index is
 * missing (an IDE build that skipped the Maven step) is the folder walked.
 */
public final class CardScriptSources {

    private static final String MARKER = "cards/README.md";
    static final String INDEX = "cards/index.txt";

    private CardScriptSources() {
    }

    /** Path relative to {@code cards/} (e.g. {@code library/100236-bonding.vtes}) → script text, in path order. */
    public static Map<String, String> load() {
        ClassLoader cl = CardScriptSources.class.getClassLoader();
        try (InputStream index = cl.getResourceAsStream(INDEX)) {
            if (index != null) {
                return fromIndex(cl, new String(index.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return walk();
    }

    private static Map<String, String> fromIndex(ClassLoader cl, String index) throws IOException {
        Map<String, String> out = new TreeMap<>();
        for (String line : index.lines().map(String::strip).filter(l -> !l.isEmpty()).toList()) {
            String path = line.replace('\\', '/');
            try (InputStream in = cl.getResourceAsStream("cards/" + path)) {
                if (in == null) {
                    throw new IllegalStateException(INDEX + " names " + path + ", which is not on the classpath");
                }
                out.put(path, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return new LinkedHashMap<>(out);
    }

    /** Without an index: the folder of the scripts, or the jar as a file system. */
    static Map<String, String> walk() {
        URL marker = CardScriptSources.class.getClassLoader().getResource(MARKER);
        if (marker == null) {
            throw new IllegalStateException(MARKER + " is not on the classpath");
        }
        try {
            URI uri = marker.toURI();
            if ("jar".equals(uri.getScheme())) {
                try (FileSystem fs = FileSystems.newFileSystem(uri, Map.of())) {
                    return read(fs.getPath(MARKER).getParent());
                }
            }
            return read(Path.of(uri).getParent());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, String> read(Path root) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".vtes")).sorted(Comparator.comparing(Path::toString)).toList()) {
                out.put(root.relativize(f).toString().replace('\\', '/'), Files.readString(f, StandardCharsets.UTF_8));
            }
        }
        return out;
    }
}
