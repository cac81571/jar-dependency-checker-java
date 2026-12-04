package com.jardepcheck;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImportIndexXmlTest {

    @Test
    void extractXmlFqcnsKeepsClassRefs() {
        assertEquals(
                List.of("org.jboss.seam.bpm.Jbpm"),
                ImportIndex.extractXmlFqcns("<component class=\"org.jboss.seam.bpm.Jbpm\"/>")
        );
        assertEquals(
                List.of("org.springframework.batch.item.file.FlatFileItemReader"),
                ImportIndex.extractXmlFqcns(
                        "<bean class=\"org.springframework.batch.item.file.FlatFileItemReader\"/>"
                )
        );
    }

    @Test
    void extractXmlFqcnsSkipsUrls() {
        String line = "xmlns:batch=\"http://www.springframework.org/schema/batch\" "
                + "xsi:schemaLocation=\"http://www.springframework.org/schema/batch "
                + "http://www.springframework.org/schema/batch/spring-batch.xsd\"";
        assertTrue(ImportIndex.extractXmlFqcns(line).isEmpty());
    }

    @Test
    void collectFindsXmlFqcn(@TempDir Path tmp) throws Exception {
        Assumptions.assumeTrue(rgAvailable(), "ripgrep (rg) not on PATH");

        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("WEB-INF"));
        Files.writeString(
                src.resolve("WEB-INF/components.xml"),
                String.join("\n",
                        "<?xml version=\"1.0\"?>",
                        "<components",
                        "  xmlns=\"http://jboss.org/schema/seam/components\"",
                        "  xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">",
                        "  <component class=\"org.jboss.seam.bpm.Jbpm\"/>",
                        "</components>",
                        ""
                ),
                StandardCharsets.UTF_8
        );
        Files.writeString(src.resolve("App.java"), "public class App {}\n", StandardCharsets.UTF_8);

        IgnoreRules ignore = IgnoreRules.load(tmp, null);
        ImportIndex index = ImportIndex.collect(tmp, tmp, ignore);
        assertTrue(index.hits().stream()
                .anyMatch(h -> "org.jboss.seam.bpm.Jbpm".equals(h.imported())));
        assertTrue(index.hits().stream()
                .anyMatch(h -> "org.jboss.seam.bpm".equals(h.packageName())));
    }

    private static boolean rgAvailable() {
        try {
            ImportIndex.ensureRgAvailable();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
