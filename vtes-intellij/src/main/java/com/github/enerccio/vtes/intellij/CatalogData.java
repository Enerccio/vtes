package com.github.enerccio.vtes.intellij;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The language's vocabulary, loaded from {@code vtes-catalog.tsv}, which {@code CatalogExport} (in vtes-dsl) writes from
 * the compiler's own catalog. So completion and documentation always list what the compiler accepts.
 */
public final class CatalogData {
    public record Param(String name, String type, boolean optional) {
        @Override
        public String toString() {
            return name + ": " + type + (optional ? "?" : "");
        }
    }

    public record Primitive(String name, String kind, String result, boolean costable, List<Param> params, String doc) {
    }

    public record Property(String owner, String name, String result, List<Param> params, String doc) {
        public boolean callable() {
            return params != null;
        }
    }

    public record Timing(String name, String kind, List<Param> params, Map<String, String> bindings, String doc) {
    }

    public record Constant(String name, String type) {
    }

    public record TypeInfo(String name, boolean choosable, String parent) {
    }

    public final Map<String, Primitive> primitives = new LinkedHashMap<>();
    /** Properties by name; the same name may exist on several owner types. */
    public final Map<String, List<Property>> properties = new LinkedHashMap<>();
    public final Map<String, Timing> timings = new LinkedHashMap<>();
    public final Map<String, Constant> constants = new LinkedHashMap<>();
    public final Map<String, TypeInfo> types = new LinkedHashMap<>();
    public final Map<String, List<String>> words = new LinkedHashMap<>();

    private static volatile CatalogData instance;

    public static CatalogData get() {
        CatalogData d = instance;
        if (d == null) {
            synchronized (CatalogData.class) {
                d = instance;
                if (d == null) {
                    d = load();
                    instance = d;
                }
            }
        }
        return d;
    }

    public List<String> words(String name) {
        return words.getOrDefault(name, List.of());
    }

    private static CatalogData load() {
        CatalogData d = new CatalogData();
        try (InputStream in = CatalogData.class.getResourceAsStream("/vtes-catalog.tsv")) {
            if (in == null) {
                return d;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                if (!line.isEmpty()) {
                    d.add(line.split("\t", -1));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return d;
    }

    private void add(String[] c) {
        for (int i = 0; i < c.length; i++) {
            c[i] = unescape(c[i]);
        }
        switch (c[0]) {
            case "TYPE" -> types.put(c[1], new TypeInfo(c[1], Boolean.parseBoolean(c[2]), c[3]));
            case "PRIM" -> primitives.put(c[1], new Primitive(c[1], c[2], c[3], Boolean.parseBoolean(c[4]), params(c[5]), c[6]));
            case "PROP" -> properties.computeIfAbsent(c[2], k -> new ArrayList<>())
                    .add(new Property(c[1], c[2], c[3], c[4].equals("-") ? null : params(c[4]), c[5]));
            case "TIM" -> timings.put(c[1], new Timing(c[1], c[2], params(c[3]), bindings(c[4]), c[5]));
            case "CONST" -> constants.put(c[1], new Constant(c[1], c[2]));
            case "WORDS" -> words.put(c[1], c[2].isEmpty() ? List.of() : List.of(c[2].split(",")));
            default -> {
            }
        }
    }

    private static List<Param> params(String s) {
        List<Param> out = new ArrayList<>();
        if (!s.isEmpty()) {
            for (String p : s.split(",")) {
                String[] f = p.split(":");
                out.add(new Param(f[0], f[1], f[2].equals("o")));
            }
        }
        return out;
    }

    private static Map<String, String> bindings(String s) {
        Map<String, String> out = new LinkedHashMap<>();
        if (!s.isEmpty()) {
            for (String p : s.split(",")) {
                String[] f = p.split(":");
                out.put(f[0], f[1]);
            }
        }
        return out;
    }

    private static String unescape(String s) {
        if (s.indexOf('\\') < 0) {
            return s;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
            } else {
                b.append(ch);
            }
        }
        return b.toString();
    }

    public static String signature(String name, List<Param> params) {
        StringBuilder b = new StringBuilder(name).append('(');
        for (int i = 0; i < params.size(); i++) {
            b.append(i > 0 ? ", " : "").append(params.get(i));
        }
        return b.append(')').toString();
    }
}
