package com.jardepcheck;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Decide which JARs are directly used by application imports. */
public final class UsageAnalyzer {

    public static final class JarUsage {
        private final Path jar;
        private final boolean used;
        private final Set<String> classes;
        private final List<String> matchedClasses;
        private final List<String> exampleFiles;
        private final String error;

        public JarUsage(
                Path jar,
                boolean used,
                Set<String> classes,
                List<String> matchedClasses,
                List<String> exampleFiles,
                String error
        ) {
            this.jar = jar;
            this.used = used;
            this.classes = classes;
            this.matchedClasses = matchedClasses;
            this.exampleFiles = exampleFiles;
            this.error = error;
        }

        public Path jar() {
            return jar;
        }

        public boolean used() {
            return used;
        }

        public Set<String> classes() {
            return classes;
        }

        public List<String> matchedClasses() {
            return matchedClasses;
        }

        public List<String> exampleFiles() {
            return exampleFiles;
        }

        public String error() {
            return error;
        }
    }

    public static final class AnalysisResult {
        private Path projectRoot;
        private final List<JarUsage> used;
        private final List<JarUsage> unused;
        private final List<JarUsage> errors;

        public AnalysisResult(List<JarUsage> used, List<JarUsage> unused, List<JarUsage> errors) {
            this.projectRoot = Path.of(".");
            this.used = used;
            this.unused = unused;
            this.errors = errors;
        }

        public Path projectRoot() {
            return projectRoot;
        }

        public void setProjectRoot(Path projectRoot) {
            this.projectRoot = projectRoot;
        }

        public List<JarUsage> used() {
            return used;
        }

        public List<JarUsage> unused() {
            return unused;
        }

        public List<JarUsage> errors() {
            return errors;
        }
    }

    private UsageAnalyzer() {
    }

    public static AnalysisResult analyze(
            List<Path> jars,
            ImportIndex importIndex,
            Integer exampleLimit
    ) {
        List<JarUsage> used = new ArrayList<>();
        List<JarUsage> unused = new ArrayList<>();
        List<JarUsage> errors = new ArrayList<>();

        for (Path jar : jars) {
            Set<String> classes;
            try {
                classes = PackageExtractor.extractClasses(jar);
            } catch (IOException e) {
                errors.add(new JarUsage(jar, false, Set.of(), List.of(), List.of(), e.getMessage()));
                continue;
            }
            ImportIndex.MatchResult match = importIndex.hitsForJarClasses(classes, exampleLimit);
            JarUsage entry = new JarUsage(
                    jar,
                    !match.matchedClasses().isEmpty(),
                    classes,
                    match.matchedClasses(),
                    match.files(),
                    null
            );
            if (entry.used()) {
                used.add(entry);
            } else {
                unused.add(entry);
            }
        }
        return new AnalysisResult(used, unused, errors);
    }
}
