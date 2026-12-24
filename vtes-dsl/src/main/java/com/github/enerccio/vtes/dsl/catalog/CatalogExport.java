package com.github.enerccio.vtes.dsl.catalog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Writes the catalog as a tab-separated file that the IntelliJ plugin ({@code vtes-intellij}) reads for completion,
 * documentation and parameter hints. Run after changing {@link Catalog}:
 * {@code java -cp vtes-dsl/target/classes:vtes-cards/target/classes com.github.enerccio.vtes.dsl.catalog.CatalogExport
 * vtes-intellij/src/main/resources/vtes-catalog.tsv}. One record per line; docs have tabs and newlines escaped.
 */
public final class CatalogExport {

    private CatalogExport() {
    }

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : "vtes-catalog.tsv");
        Files.writeString(out, render(), StandardCharsets.UTF_8);
    }

    public static String render() {
        List<String> lines = new ArrayList<>();
        for (Type t : Type.values()) {
            lines.add(row("TYPE", t.dslName(), String.valueOf(t.choosable()), t.parent() == null ? "" : t.parent().dslName()));
        }
        for (Primitive p : Catalog.primitives().values()) {
            lines.add(row("PRIM", p.name(), p.kind().name(), p.result().dslName(), String.valueOf(p.costable()),
                    params(p.params()), p.where().isEmpty() ? p.doc() : p.doc() + " " + p.where()));
        }
        for (Property p : Catalog.properties()) {
            lines.add(row("PROP", p.owner().dslName(), p.name(), p.result().dslName(),
                    p.callable() ? params(p.params()) : "-", p.doc()));
        }
        for (Timing t : Catalog.timings().values()) {
            String bindings = t.bindings().entrySet().stream().map(e -> e.getKey() + ":" + e.getValue().dslName())
                    .collect(Collectors.joining(","));
            lines.add(row("TIM", t.name(), t.kind().name(), params(t.params()), bindings, t.doc()));
        }
        for (Catalog.Const c : Catalog.constants().values().stream()
                .sorted(java.util.Comparator.comparing(Catalog.Const::name)).toList()) {
            lines.add(row("CONST", c.name(), c.type().dslName()));
        }
        lines.add(words("lasting_scopes", Catalog.LASTING_SCOPES));
        lines.add(words("limit_scopes", Catalog.LIMIT_SCOPES));
        lines.add(words("limit_subjects", Catalog.LIMIT_SUBJECTS));
        lines.add(words("ranges", Catalog.RANGES));
        lines.add(words("action_kinds", Catalog.ACTION_KINDS));
        lines.add(words("directions", Catalog.DIRECTIONS));
        lines.add(words("minion_kinds", Catalog.MINION_KINDS));
        lines.add(words("tags", Catalog.TAGS));
        return String.join("\n", lines) + "\n";
    }

    private static String words(String name, Iterable<String> values) {
        TreeSet<String> sorted = new TreeSet<>();
        values.forEach(sorted::add);
        return row("WORDS", name, String.join(",", sorted));
    }

    private static String params(List<Param> params) {
        return params.stream().map(p -> p.name() + ":" + p.type().dslName() + ":" + (p.optional() ? "o" : "r"))
                .collect(Collectors.joining(","));
    }

    private static String row(String... cells) {
        return java.util.Arrays.stream(cells).map(CatalogExport::escape).collect(Collectors.joining("\t"));
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
    }
}
