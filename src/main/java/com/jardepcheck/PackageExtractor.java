package com.jardepcheck;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipException;

/** Extract Java package names from JAR files. */
public final class PackageExtractor {

    private PackageExtractor() {
    }

    public static Set<String> extractPackages(Path jarPath) throws IOException {
        Set<String> packages = new HashSet<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                String pkg = packageFromEntry(entries.nextElement().getName());
                if (pkg != null) {
                    packages.add(pkg);
                }
            }
        } catch (ZipException e) {
            throw new IOException("Not a valid JAR/ZIP: " + jarPath, e);
        }
        return packages;
    }

    static String packageFromEntry(String entry) {
        String name = entry.replace('\\', '/');
        if (!name.endsWith(".class") || name.startsWith("META-INF/")) {
            return null;
        }
        String simple = name.substring(name.lastIndexOf('/') + 1);
        if (simple.contains("$")) {
            return null;
        }
        String pathNoExt = name.substring(0, name.length() - ".class".length());
        int slash = pathNoExt.lastIndexOf('/');
        if (slash < 0) {
            return null;
        }
        return pathNoExt.substring(0, slash).replace('/', '.');
    }
}
