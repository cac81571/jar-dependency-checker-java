package com.jardepcheck;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Collect JAR files under a project root, honoring ignore rules. */
public final class JarCollector {

    private JarCollector() {
    }

    public static List<Path> collectJars(Path projectRoot, IgnoreRules ignore) throws IOException {
        Path root = projectRoot.toAbsolutePath().normalize();
        List<Path> jars = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".jar"))
                    .sorted(Comparator.comparing(p -> root.relativize(p).toString().replace('\\', '/')))
                    .forEach(path -> {
                        String rel = root.relativize(path).toString().replace('\\', '/');
                        if (ignore.isIgnored(rel) || anyParentIgnored(rel, ignore)) {
                            return;
                        }
                        jars.add(path);
                    });
        }
        return jars;
    }

    private static boolean anyParentIgnored(String rel, IgnoreRules ignore) {
        String[] parts = rel.split("/");
        StringBuilder parent = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            if (i > 0) {
                parent.append('/');
            }
            parent.append(parts[i]);
            String asDir = parent + "/";
            if (ignore.isIgnored(asDir) || ignore.isIgnored(parent.toString())) {
                return true;
            }
        }
        return false;
    }
}
