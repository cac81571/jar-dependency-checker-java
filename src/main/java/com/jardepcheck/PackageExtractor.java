package com.jardepcheck;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipException;
import java.util.stream.Collectors;

/** Extract Java class (FQCN) and package names from JAR files. */
public final class PackageExtractor {

    private PackageExtractor() {
    }

    public static Set<String> extractClasses(Path jarPath) throws IOException {
        Set<String> classes = new HashSet<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                String fqcn = classFromEntry(entries.nextElement().getName());
                if (fqcn != null) {
                    classes.add(fqcn);
                }
            }
        } catch (ZipException e) {
            throw new IOException("Not a valid JAR/ZIP: " + jarPath, e);
        }
        return classes;
    }

    public static Set<String> extractPackages(Path jarPath) throws IOException {
        return extractClasses(jarPath).stream()
                .map(PackageExtractor::packageOfClass)
                .collect(Collectors.toSet());
    }

    static String classFromEntry(String entry) {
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
        String simpleName = pathNoExt.substring(slash + 1);
        if ("package-info".equals(simpleName) || "module-info".equals(simpleName)) {
            return null;
        }
        return pathNoExt.replace('/', '.');
    }

    static String packageOfClass(String fqcn) {
        int dot = fqcn.lastIndexOf('.');
        return dot < 0 ? "" : fqcn.substring(0, dot);
    }
}
