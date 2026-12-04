package com.jardepcheck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GavExtractorTest {

    @TempDir
    Path temp;

    @Test
    void extractGavsReadsPomProperties() throws IOException {
        Path jar = temp.resolve("acme.jar");
        writeJar(
                jar,
                List.of("com/acme/Client.class"),
                List.of(prop(
                        "META-INF/maven/com.acme/acme-client/pom.properties",
                        "groupId=com.acme\nartifactId=acme-client\nversion=1.2.3\n"
                ))
        );
        List<GavExtractor.Gav> gavs = GavExtractor.extractGavs(jar);
        assertEquals(1, gavs.size());
        assertEquals("com.acme", gavs.get(0).groupId());
        assertEquals("acme-client", gavs.get(0).artifactId());
        assertEquals("1.2.3", gavs.get(0).version());
    }

    @Test
    void extractGavsMultipleUberJar() throws IOException {
        Path jar = temp.resolve("uber.jar");
        writeJar(
                jar,
                List.of(),
                List.of(
                        prop(
                                "META-INF/maven/com.acme/a/pom.properties",
                                "groupId=com.acme\nartifactId=a\nversion=1.0\n"
                        ),
                        prop(
                                "META-INF/maven/org.other/b/pom.properties",
                                "groupId=org.other\nartifactId=b\nversion=2.0\n"
                        )
                )
        );
        List<GavExtractor.Gav> gavs = GavExtractor.extractGavs(jar);
        assertEquals(2, gavs.size());
    }

    @Test
    void extractGavsEmptyWhenMissing() throws IOException {
        Path jar = temp.resolve("plain.jar");
        writeJar(jar, List.of("com/x/Y.class"), List.of());
        assertTrue(GavExtractor.extractGavs(jar).isEmpty());
    }

    @Test
    void analyzeBadZipStillHasSha1() throws IOException {
        Path bad = temp.resolve("bad.jar");
        byte[] content = "not a zip".getBytes(StandardCharsets.UTF_8);
        Files.write(bad, content);
        String expected = GavExtractor.sha1File(bad);
        List<GavExtractor.JarGavResult> results = GavExtractor.analyze(List.of(bad));
        assertEquals(1, results.size());
        assertTrue(results.get(0).error() != null);
        assertTrue(results.get(0).gavs().isEmpty());
        assertEquals(expected, results.get(0).sha1());
    }

    @Test
    void writeTsvReportIncludesSha1() throws IOException {
        Path jar = temp.resolve("lib").resolve("acme.jar");
        Files.createDirectories(jar.getParent());
        writeJar(
                jar,
                List.of(),
                List.of(prop(
                        "META-INF/maven/com.acme/acme/pom.properties",
                        "groupId=com.acme\nartifactId=acme\nversion=9.9.9\n"
                ))
        );
        String sha1 = GavExtractor.sha1File(jar);
        List<GavExtractor.JarGavResult> results = GavExtractor.analyze(List.of(jar));
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        GavCli.writeReport(results, "tsv", temp, new PrintStream(buf, true, StandardCharsets.UTF_8));
        String out = buf.toString(StandardCharsets.UTF_8);
        assertTrue(out.contains("jar_file\tjar_dir\tsha1\tgroupId\tartifactId\tversion\terror"));
        assertTrue(out.contains("acme.jar\tlib/\t" + sha1 + "\tcom.acme\tacme\t9.9.9\t"));
        assertFalse(sha1.isBlank());
    }

    private record Prop(String path, String text) {
    }

    private static Prop prop(String path, String text) {
        return new Prop(path, text);
    }

    private static void writeJar(Path jar, List<String> classes, List<Prop> props) throws IOException {
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String name : classes) {
                out.putNextEntry(new JarEntry(name));
                out.closeEntry();
            }
            for (Prop prop : props) {
                out.putNextEntry(new JarEntry(prop.path()));
                out.write(prop.text().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }
}
