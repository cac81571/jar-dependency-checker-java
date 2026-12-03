package com.jardepcheck;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Build an index of Java import statements via ripgrep. */
public final class ImportIndex {

    private static final Pattern IMPORT_RE = Pattern.compile(
            "^\\s*import\\s+(?:static\\s+)?(?<name>[a-zA-Z_][\\w.]*(?:\\.\\*)?)\\s*;"
    );
    private static final Pattern RG_LINE = Pattern.compile("^(.*):(\\d+):(.*)$");

    public record ImportHit(Path file, String imported, String packageName) {
    }

    private final List<ImportHit> hits = new ArrayList<>();

    public List<ImportHit> hits() {
        return hits;
    }

    public record MatchResult(List<String> matchedPackages, List<String> files) {
    }

    public MatchResult hitsForJarPackages(Set<String> jarPackages, Integer limit) {
        Set<String> matchedPackages = new LinkedHashSet<>();
        List<String> files = new ArrayList<>();
        Set<String> seenFiles = new LinkedHashSet<>();

        for (ImportHit hit : hits) {
            String jarPkg = matchingJarPackage(hit.packageName(), jarPackages);
            if (jarPkg == null) {
                continue;
            }
            matchedPackages.add(jarPkg);
            String key = hit.file().toString();
            if (seenFiles.contains(key)) {
                continue;
            }
            if (limit != null && files.size() >= limit) {
                continue;
            }
            seenFiles.add(key);
            files.add(key);
        }

        List<String> sorted = matchedPackages.stream().sorted().collect(Collectors.toList());
        return new MatchResult(sorted, files);
    }

    public static void ensureRgAvailable() {
        if (findRg() == null) {
            throw new IllegalStateException(
                    "ripgrep (rg) was not found on PATH. Install ripgrep and retry."
            );
        }
    }

    public static ImportIndex collect(Path srcRoot, Path projectRoot, IgnoreRules ignore)
            throws IOException, InterruptedException {
        String rg = findRg();
        if (rg == null) {
            throw new IllegalStateException(
                    "ripgrep (rg) was not found on PATH. Install ripgrep and retry."
            );
        }
        Path src = srcRoot.toAbsolutePath().normalize();
        Path root = projectRoot.toAbsolutePath().normalize();

        ProcessBuilder pb = new ProcessBuilder(
                rg,
                "--no-heading",
                "-N",
                "--line-number",
                "-g",
                "*.java",
                "-e",
                "^\\s*import\\s+",
                src.toString()
        );
        pb.redirectErrorStream(false);
        Process process = pb.start();

        String stdout;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            stdout = reader.lines().collect(Collectors.joining("\n"));
        }
        String stderr;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
            stderr = reader.lines().collect(Collectors.joining("\n"));
        }
        int code = process.waitFor();
        if (code != 0 && code != 1) {
            String err = stderr.isBlank() ? ("exit code " + code) : stderr.trim();
            throw new IllegalStateException("ripgrep failed: " + err);
        }

        ImportIndex index = new ImportIndex();
        if (stdout.isBlank()) {
            return index;
        }
        for (String line : stdout.split("\\R")) {
            ParsedRg parsed = parseRgLine(line, src);
            if (parsed == null) {
                continue;
            }
            String rel;
            try {
                rel = root.relativize(parsed.file().toAbsolutePath().normalize())
                        .toString()
                        .replace('\\', '/');
            } catch (IllegalArgumentException e) {
                rel = parsed.file().toString().replace('\\', '/');
            }
            if (ignore.isIgnored(rel)) {
                continue;
            }
            Matcher match = IMPORT_RE.matcher(parsed.content());
            if (!match.find()) {
                continue;
            }
            String imported = match.group("name");
            String packageName = packageOfImport(imported);
            if (packageName.isEmpty()) {
                continue;
            }
            index.hits.add(new ImportHit(parsed.file(), imported, packageName));
        }
        return index;
    }

    static String packageOfImport(String imported) {
        if (imported.endsWith(".*")) {
            return imported.substring(0, imported.length() - 2);
        }
        int dot = imported.lastIndexOf('.');
        if (dot < 0) {
            return "";
        }
        return imported.substring(0, dot);
    }

    static String matchingJarPackage(String importPackage, Set<String> jarPackages) {
        String best = null;
        for (String jarPkg : jarPackages) {
            if (importPackage.equals(jarPkg) || importPackage.startsWith(jarPkg + ".")) {
                if (best == null || jarPkg.length() > best.length()) {
                    best = jarPkg;
                }
            }
        }
        return best;
    }

    public static boolean packageMatches(String importPackage, String jarPackage) {
        return importPackage.equals(jarPackage) || importPackage.startsWith(jarPackage + ".");
    }

    private record ParsedRg(Path file, String content) {
    }

    private static ParsedRg parseRgLine(String line, Path srcRoot) {
        Matcher m = RG_LINE.matcher(line);
        if (!m.matches()) {
            return null;
        }
        Path path = Path.of(m.group(1));
        if (!path.isAbsolute()) {
            path = srcRoot.resolve(path);
        }
        return new ParsedRg(path, m.group(3));
    }

    private static String findRg() {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) {
            return null;
        }
        String rgName = isWindows() ? "rg.exe" : "rg";
        for (String dir : pathEnv.split(Pattern.quote(java.io.File.pathSeparator))) {
            if (dir.isBlank()) {
                continue;
            }
            Path candidate = Path.of(dir, rgName);
            if (java.nio.file.Files.isExecutable(candidate)
                    || (isWindows() && java.nio.file.Files.isRegularFile(candidate))) {
                return candidate.toString();
            }
            // also accept bare "rg" on PATH via ProcessBuilder search: return "rg"
        }
        // Fallback: let the OS resolve "rg"
        try {
            ProcessBuilder pb = new ProcessBuilder(isWindows() ? "where" : "which", "rg");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String out;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                out = reader.readLine();
            }
            int code = p.waitFor();
            if (code == 0 && out != null && !out.isBlank()) {
                return out.trim();
            }
        } catch (Exception ignored) {
            // fall through
        }
        return null;
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("win");
    }
}
