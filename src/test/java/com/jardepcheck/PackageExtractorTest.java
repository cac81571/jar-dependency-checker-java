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
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackageExtractorTest {

    @TempDir
    Path temp;

    @Test
    void extractsPackagesAndSkipsInnerClasses() throws IOException {
        Path jar = temp.resolve("sample.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("com/example/Api.class"));
            out.closeEntry();
            out.putNextEntry(new JarEntry("com/example/Api$Inner.class"));
            out.closeEntry();
            out.putNextEntry(new JarEntry("com/example/util/Helper.class"));
            out.closeEntry();
            out.putNextEntry(new JarEntry("META-INF/MANIFEST.MF"));
            out.closeEntry();
        }
        Set<String> packages = PackageExtractor.extractPackages(jar);
        assertEquals(Set.of("com.example", "com.example.util"), packages);
    }

    @Test
    void packageMatchesUsesSegmentBoundary() {
        assertTrue(ImportIndex.packageMatches("com.foo.bar", "com.foo"));
        assertTrue(ImportIndex.packageMatches("com.foo", "com.foo"));
        assertEquals(false, ImportIndex.packageMatches("com.foobar", "com.foo"));
    }
}
