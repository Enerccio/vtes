package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.dsl.catalog.CatalogExport;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The IntelliJ plugin reads a copy of the catalog; it must be regenerated whenever the catalog changes. */
class CatalogExportTest {
    @Test
    void pluginCatalogIsCurrent() throws IOException {
        Path file = TestData.ROOT.resolve("vtes-intellij/src/main/resources/vtes-catalog.tsv");
        assertEquals(CatalogExport.render(), Files.readString(file, StandardCharsets.UTF_8),
                "vtes-catalog.tsv is stale: run CatalogExport (see docs/dsl.md, Editor support)");
    }
}
