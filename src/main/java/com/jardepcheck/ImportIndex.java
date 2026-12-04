package com.jardepcheck;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Build an index of Java imports and XML FQCN-like references via ripgrep. */
public final class ImportIndex {

    private static final Pattern IMPORT_RE = Pattern.compile(
            "^\\s*import\\s+(?:static\\s+)?(?<name>[a-zA-Z_][\\w.]*(?:\\.\\*)?)\\s*;"
    );
    private static final Pattern FQCN_RE = Pattern.compile(
            "\\b(?<name>[a-z][\\w]*(?:\\.[A-Za-z_][\\w]*){2,})\\b"
    );
    private static final String RG_XML_FQCN = "[a-z][\\w]*(\\.[A-Za-z_][\\w]*){2,}";
    private static final Pattern RG_LINE = Pattern.compile("^(.*):(\\d+):(.*)$");

    public record ImportHit(Path file, String imported, String packageName) {
    }

    private final List<ImportHit> hits = new ArrayList<>();

    public List<ImportHit> hits() {
        return hits;
    }

    public record MatchResult(List<String> matchedClasses, List<String> files) {
    }

    public MatchResult hitsForJarClasses(Set<String> jarClasses, Integer limit) {
        Set<String> jarPackages = jarClasses.stream()
                .map(PackageExtractor::packageOfClass)
                .collect(Collectors.toCollection(HashSet::new));
        Set<String> matched = new LinkedHashSet<>();
        List<String> files = new ArrayList<>();
        Set<String> seenFiles = new LinkedHashSet<>();

        for (ImportHit hit : hits) {
            String keyMatch = matchingJarClass(hit.imported(), jarClasses, jarPackages);
            if (keyMatch == null) {
                continue;
            }
            matched.add(keyMatch);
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

        List<String> sorted = matched.stream().sorted().collect(Collectors.toList());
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

        ImportIndex index = new ImportIndex();
        collectJavaImports(index, rg, src, root, ignore);
        collectXmlFqcns(index, rg, src, root, ignore);
        return index;
    }

    private static void collectJavaImports(
            ImportIndex index,
            String rg,
            Path src,
            Path root,
            IgnoreRules ignore
    ) throws IOException, InterruptedException {
        String stdout = runRg(rg, List.of(
                "--no-heading",
                "-N",
                "--line-number",
                "-g",
                "*.java",
                "-e",
                "^\\s*import\\s+",
                src.toString()
        ));
        if (stdout.isBlank()) {
            return;
        }
        for (String line : stdout.split("\\R")) {
            ParsedRg parsed = parseRgLine(line, src);
            if (parsed == null) {
                continue;
            }
            if (ignore.isIgnored(relativePath(parsed.file(), root))) {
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
    }

    private static void collectXmlFqcns(
            ImportIndex index,
            String rg,
            Path src,
            Path root,
            IgnoreRules ignore
    ) throws IOException, InterruptedException {
        String stdout = runRg(rg, List.of(
                "--no-heading",
                "-N",
                "--line-number",
                "-g",
                "*.xml",
                "-e",
                RG_XML_FQCN,
                src.toString()
        ));
        if (stdout.isBlank()) {
            return;
        }
        for (String line : stdout.split("\\R")) {
            ParsedRg parsed = parseRgLine(line, src);
            if (parsed == null) {
                continue;
            }
            if (ignore.isIgnored(relativePath(parsed.file(), root))) {
                continue;
            }
            for (String fqcn : extractXmlFqcns(parsed.content())) {
                String packageName = packageOfImport(fqcn);
                if (packageName.isEmpty()) {
                    continue;
                }
                index.hits.add(new ImportHit(parsed.file(), fqcn, packageName));
            }
        }
    }

    /** Extract FQCN-like names from an XML line, skipping URL/URI noise. */
    static List<String> extractXmlFqcns(String content) {
        List<String> found = new ArrayList<>();
        Matcher matcher = FQCN_RE.matcher(content);
        while (matcher.find()) {
            String name = matcher.group("name");
            if (name.contains("/")) {
                continue;
            }
            int start = matcher.start("name");
            String before = content.substring(0, start);
            if (before.endsWith("://") || before.endsWith("/")) {
                continue;
            }
            if (looksLikeUriHost(name)) {
                continue;
            }
            found.add(name);
        }
        return found;
    }

    private static boolean looksLikeUriHost(String name) {
        String[] parts = name.split("\\.");
        if (parts.length == 0) {
            return true;
        }
        String last = parts[parts.length - 1];
        if (!last.isEmpty() && Character.isUpperCase(last.charAt(0))) {
            return false;
        }
        for (String part : parts) {
            if (!part.isEmpty() && !Character.isLowerCase(part.charAt(0))) {
                return false;
            }
        }
        return true;
    }

    private static String runRg(String rg, List<String> args)
            throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add(rg);
        cmd.addAll(args);
        ProcessBuilder pb = new ProcessBuilder(cmd);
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
        return stdout;
    }

    private static String relativePath(Path file, Path root) {
        try {
            return root.relativize(file.toAbsolutePath().normalize())
                    .toString()
                    .replace('\\', '/');
        } catch (IllegalArgumentException e) {
            return file.toString().replace('\\', '/');
        }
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

    /**
     * Match an import / FQCN against JAR classes.
     *
     * <ul>
     *   <li>Exact class: {@code com.foo.Bar}</li>
     *   <li>Static member: {@code com.foo.Bar.method} → {@code com.foo.Bar}</li>
     *   <li>Static class wildcard: {@code com.foo.Bar.*} → {@code com.foo.Bar}</li>
     *   <li>Package wildcard: {@code com.foo.*} → {@code com.foo.*}</li>
     * </ul>
     */
    static String matchingJarClass(String imported, Set<String> jarClasses, Set<String> jarPackages) {
        if (imported.endsWith(".*")) {
            String prefix = imported.substring(0, imported.length() - 2);
            if (jarClasses.contains(prefix)) {
                return prefix;
            }
            if (jarPackages.contains(prefix)) {
                return imported;
            }
            return null;
        }
        if (jarClasses.contains(imported)) {
            return imported;
        }
        int dot = imported.lastIndexOf('.');
        if (dot > 0) {
            String parent = imported.substring(0, dot);
            if (jarClasses.contains(parent)) {
                return parent;
            }
        }
        return null;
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
        }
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
