package com.github.enerccio.vtes.scripts;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CardScriptSourcesTest {

    @Test
    void loadsFromTheClassesFolder() {
        Map<String, String> files = CardScriptSources.load();
        assertTrue(files.containsKey("library/101654-rotschreck.vtes"));
        assertTrue(files.containsKey("crypt/201540-catalina-vega.vtes"));
        assertTrue(files.keySet().stream().allMatch(f -> f.endsWith(".vtes")));
    }

    /** The build's cards/index.txt names every script: reading by the index gives what walking the folder gives. */
    @Test
    void theIndexNamesEveryScript() {
        assertNotNull(CardScriptSources.class.getClassLoader().getResource(CardScriptSources.INDEX),
                "the build writes " + CardScriptSources.INDEX);
        assertEquals(CardScriptSources.walk(), CardScriptSources.load());
    }

    /** The engine gets the scripts from this module's jar. */
    @Test
    @SuppressWarnings("unchecked")
    void loadsFromAJar(@TempDir Path tmp) throws Exception {
        Path classes = Path.of(CardScriptSources.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path jar = tmp.resolve("vtes-scripts.jar");
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream j = new JarOutputStream(out);
             Stream<Path> walk = Files.walk(classes)) {
            for (Path p : walk.sorted().toList()) {
                String name = classes.relativize(p).toString().replace('\\', '/');
                if (name.isEmpty()) {
                    continue;
                }
                if (Files.isDirectory(p)) {
                    j.putNextEntry(new JarEntry(name + "/"));
                } else {
                    j.putNextEntry(new JarEntry(name));
                    Files.copy(p, j);
                }
                j.closeEntry();
            }
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null)) {
            Class<?> sources = loader.loadClass(CardScriptSources.class.getName());
            Map<String, String> fromJar = (Map<String, String>) sources.getMethod("load").invoke(null);
            assertEquals(List.copyOf(CardScriptSources.load().keySet()), List.copyOf(fromJar.keySet()));
        }
    }
}
