package com.jardepcheck;

import org.eclipse.jgit.ignore.IgnoreNode;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** gitignore-style exclude rules for JAR / source path filtering. */
public final class IgnoreRules {

    static final List<String> DEFAULT_PATTERNS = List.of(
            ".git/",
            "build/",
            "dist/",
            "out/",
            "bin/",
            "target/"
    );

    private final List<String> patterns;
    private final IgnoreNode node;

    public IgnoreRules(List<String> patterns) {
        this.patterns = List.copyOf(patterns);
        this.node = new IgnoreNode();
        String joined = String.join("\n", this.patterns) + "\n";
        try {
            this.node.parse(new ByteArrayInputStream(joined.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to parse ignore patterns", e);
        }
    }

    public static IgnoreRules load(Path projectRoot, Path configPath) throws IOException {
        List<String> patterns = new ArrayList<>(DEFAULT_PATTERNS);
        Path path = configPath;
        if (path == null) {
            Path candidate = projectRoot.resolve(".jar-dep-ignore");
            if (Files.isRegularFile(candidate)) {
                path = candidate;
            }
        }
        if (path != null) {
            if (!Files.isRegularFile(path)) {
                throw new IOException("Ignore config not found: " + path);
            }
            patterns.addAll(readPatterns(path));
        }
        return new IgnoreRules(patterns);
    }

    public List<String> patterns() {
        return patterns;
    }

    public boolean isIgnored(String relativePath) {
        String text = relativePath.replace('\\', '/');
        boolean isDirectory = text.endsWith("/");
        String check = isDirectory ? text.substring(0, text.length() - 1) : text;
        IgnoreNode.MatchResult result = node.isIgnored(check, isDirectory);
        return result == IgnoreNode.MatchResult.IGNORED;
    }

    private static List<String> readPatterns(Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        for (String raw : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            lines.add(line);
        }
        return lines;
    }
}
