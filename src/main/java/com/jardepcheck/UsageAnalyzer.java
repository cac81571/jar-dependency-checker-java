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
        private final Set<String> packages;
        private final List<String> matchedPackages;
        private final List<String> exampleFiles;
        private final String error;

        public JarUsage(
                Path jar,
                boolean used,
                Set<String> packages,
                List<String> matchedPackages,
                List<String> exampleFiles,
                String error
        ) {
            this.jar = jar;
            this.used = used;
            this.packages = packages;
            this.matchedPackages = matchedPackages;
            this.exampleFiles = exampleFiles;
            this.error = error;
        }

        public Path jar() {
            return jar;
        }

        public boolean used() {
            return used;
        }

        public Set<String> packages() {
            return packages;
        }

        public List<String> matchedPackages() {
            return matchedPackages;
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
            Set<String> packages;
            try {
                packages = PackageExtractor.extractPackages(jar);
            } catch (IOException e) {
                errors.add(new JarUsage(jar, false, Set.of(), List.of(), List.of(), e.getMessage()));
                continue;
            }
            ImportIndex.MatchResult match = importIndex.hitsForJarPackages(packages, exampleLimit);
            JarUsage entry = new JarUsage(
                    jar,
                    !match.matchedPackages().isEmpty(),
                    packages,
                    match.matchedPackages(),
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
