package com.jardepcheck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliResolveJarsTest {

    @TempDir
    Path tmp;

    @Test
    void resolvesExistingJarAndDedupes() throws Exception {
        Path jar = tmp.resolve("lib/acme.jar");
        Files.createDirectories(jar.getParent());
        Files.write(jar, new byte[]{'P', 'K'});

        List<Path> resolved = Cli.resolveExplicitJars(List.of(jar, jar), List.of());
        assertEquals(1, resolved.size());
        assertEquals(jar.toAbsolutePath().normalize(), resolved.get(0));
    }

    @Test
    void rejectsMissingFile() {
        Path missing = tmp.resolve("nope.jar");
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> Cli.resolveExplicitJars(List.of(missing), List.of())
        );
        assertTrue(ex.getMessage().contains("JAR file not found"));
    }

    @Test
    void rejectsNonJar() throws Exception {
        Path txt = tmp.resolve("notes.txt");
        Files.writeString(txt, "x");
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> Cli.resolveExplicitJars(List.of(txt), List.of())
        );
        assertTrue(ex.getMessage().contains("not a .jar file"));
    }

    @Test
    void basenameMatchesAllCollected() throws Exception {
        Path a = tmp.resolve("lib/acme.jar");
        Path b = tmp.resolve("vendor/acme.jar");
        Files.createDirectories(a.getParent());
        Files.createDirectories(b.getParent());
        Files.write(a, new byte[]{'P', 'K'});
        Files.write(b, new byte[]{'P', 'K'});

        List<Path> resolved = Cli.resolveExplicitJars(
                List.of(Path.of("acme.jar")),
                List.of(a, b)
        );
        assertEquals(List.of(a, b), resolved);
    }

    @Test
    void basenameMissingRaises() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> Cli.resolveExplicitJars(List.of(Path.of("missing.jar")), List.of())
        );
        assertTrue(ex.getMessage().contains("no JAR named 'missing.jar'"));
    }
}
