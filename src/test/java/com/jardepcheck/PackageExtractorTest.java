package com.jardepcheck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackageExtractorTest {

    @TempDir
    Path temp;

    @Test
    void extractsClassesAndSkipsInnerClasses() throws IOException {
        Path jar = temp.resolve("sample.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("com/example/Api.class"));
            out.closeEntry();
            out.putNextEntry(new JarEntry("com/example/Api$Inner.class"));
            out.closeEntry();
            out.putNextEntry(new JarEntry("com/example/util/Helper.class"));
            out.closeEntry();
            out.putNextEntry(new JarEntry("com/example/package-info.class"));
            out.closeEntry();
            out.putNextEntry(new JarEntry("META-INF/MANIFEST.MF"));
            out.closeEntry();
        }
        Set<String> classes = PackageExtractor.extractClasses(jar);
        assertEquals(Set.of("com.example.Api", "com.example.util.Helper"), classes);
        assertEquals(Set.of("com.example", "com.example.util"), PackageExtractor.extractPackages(jar));
    }

    @Test
    void matchingJarClassExactStaticAndWildcard() {
        Set<String> classes = Set.of("com.acme.Client", "org.junit.Assert");
        Set<String> packages = Set.of("com.acme", "org.junit");
        assertEquals("com.acme.Client", ImportIndex.matchingJarClass("com.acme.Client", classes, packages));
        assertEquals(
                "org.junit.Assert",
                ImportIndex.matchingJarClass("org.junit.Assert.assertEquals", classes, packages)
        );
        assertEquals("org.junit.Assert", ImportIndex.matchingJarClass("org.junit.Assert.*", classes, packages));
        assertEquals("com.acme.*", ImportIndex.matchingJarClass("com.acme.*", classes, packages));
        assertNull(ImportIndex.matchingJarClass("com.other.Missing", classes, packages));
    }

    @Test
    void packageMatchesUsesSegmentBoundary() {
        assertTrue(ImportIndex.packageMatches("com.foo.bar", "com.foo"));
        assertTrue(ImportIndex.packageMatches("com.foo", "com.foo"));
        assertEquals(false, ImportIndex.packageMatches("com.foobar", "com.foo"));
    }
}
