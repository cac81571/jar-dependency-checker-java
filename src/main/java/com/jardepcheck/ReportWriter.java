package com.jardepcheck;

import com.google.gson.GsonBuilder;
import com.jardepcheck.UsageAnalyzer.AnalysisResult;
import com.jardepcheck.UsageAnalyzer.JarUsage;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Render analysis results as text, JSON, or TSV. */
public final class ReportWriter {

    private ReportWriter() {
    }

    public static void write(
            AnalysisResult result,
            ImportIndex importIndex,
            String fmt,
            Path projectRoot,
            PrintStream out
    ) {
        switch (fmt) {
            case "json" -> out.println(new GsonBuilder().setPrettyPrinting().create()
                    .toJson(toMap(result, importIndex, projectRoot)));
            case "tsv-file" -> writeTsv(result, projectRoot, out, "file");
            case "tsv-jar" -> writeTsv(result, projectRoot, out, "jar");
            default -> writeText(result, importIndex, projectRoot, out);
        }
    }

    private static Map<String, Object> toMap(
            AnalysisResult result,
            ImportIndex importIndex,
            Path projectRoot
    ) {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("jars_total", result.used().size() + result.unused().size() + result.errors().size());
        summary.put("used", result.used().size());
        summary.put("unused", result.unused().size());
        summary.put("errors", result.errors().size());
        summary.put("imports", importIndex.hits().size());
        root.put("summary", summary);
        root.put("used", jarMaps(result.used(), projectRoot));
        root.put("unused", jarMaps(result.unused(), projectRoot));
        root.put("errors", jarMaps(result.errors(), projectRoot));
        return root;
    }

    private static List<Map<String, Object>> jarMaps(List<JarUsage> entries, Path projectRoot) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (JarUsage u : entries) {
            Map<String, Object> obj = new LinkedHashMap<>();
            obj.put("jar", rel(u.jar(), projectRoot));
            obj.put("used", u.used());
            obj.put("package_count", u.packages().size());
            obj.put("matched_packages", u.matchedPackages());
            List<String> files = new ArrayList<>();
            for (String f : u.exampleFiles()) {
                files.add(fileRel(f, projectRoot));
            }
            obj.put("example_files", files);
            if (u.error() != null) {
                obj.put("error", u.error());
            }
            list.add(obj);
        }
        return list;
    }

    private static void writeTsv(AnalysisResult result, Path projectRoot, PrintStream out, String rows) {
        out.println("jar_file\tjar_dir\tstatus\tmatched_packages\tfiles\terror");
        writeTsvGroup("used", result.used(), projectRoot, out, rows);
        writeTsvGroup("unused", result.unused(), projectRoot, out, rows);
        writeTsvGroup("error", result.errors(), projectRoot, out, rows);
    }

    private static void writeTsvGroup(
            String status,
            List<JarUsage> entries,
            Path projectRoot,
            PrintStream out,
            String rows
    ) {
        for (JarUsage u : entries) {
            String[] parts = jarFileAndDir(u.jar(), projectRoot);
            String packages = String.join(",", u.matchedPackages());
            String err = u.error() == null ? "" : u.error();
            List<String> files = new ArrayList<>();
            for (String f : u.exampleFiles()) {
                files.add(fileRel(f, projectRoot));
            }
            if ("jar".equals(rows)) {
                out.printf("%s\t%s\t%s\t%s\t%s\t%s%n",
                        parts[0], parts[1], status, packages, String.join(",", files), err);
                continue;
            }
            if (files.isEmpty()) {
                out.printf("%s\t%s\t%s\t%s\t%s\t%s%n",
                        parts[0], parts[1], status, packages, "", err);
                continue;
            }
            for (String filePath : files) {
                out.printf("%s\t%s\t%s\t%s\t%s\t%s%n",
                        parts[0], parts[1], status, packages, filePath, err);
            }
        }
    }

    private static void writeText(
            AnalysisResult result,
            ImportIndex importIndex,
            Path projectRoot,
            PrintStream out
    ) {
        int total = result.used().size() + result.unused().size() + result.errors().size();
        out.println("JAR Dependency Check");
        out.println("  project : .");
        out.println("  jars    : " + total);
        out.println("  used    : " + result.used().size());
        out.println("  unused  : " + result.unused().size());
        out.println("  errors  : " + result.errors().size());
        out.println("  imports : " + importIndex.hits().size());
        out.println();

        if (!result.used().isEmpty()) {
            out.println("=== USED ===");
            for (JarUsage u : result.used()) {
                out.println("  " + rel(u.jar(), projectRoot));
                if (!u.matchedPackages().isEmpty()) {
                    List<String> pkgs = u.matchedPackages();
                    String shown = String.join(", ", pkgs.subList(0, Math.min(8, pkgs.size())));
                    if (pkgs.size() > 8) {
                        shown += ", ...";
                    }
                    out.println("    packages: " + shown);
                }
                for (String f : u.exampleFiles()) {
                    out.println("    import in: " + fileRel(f, projectRoot));
                }
            }
            out.println();
        }

        if (!result.unused().isEmpty()) {
            out.println("=== UNUSED ===");
            for (JarUsage u : result.unused()) {
                out.println("  " + rel(u.jar(), projectRoot));
            }
            out.println();
        }

        if (!result.errors().isEmpty()) {
            out.println("=== ERRORS ===");
            for (JarUsage u : result.errors()) {
                out.println("  " + rel(u.jar(), projectRoot) + ": " + u.error());
            }
            out.println();
        }
    }

    static String rel(Path path, Path root) {
        try {
            return root.toAbsolutePath().normalize()
                    .relativize(path.toAbsolutePath().normalize())
                    .toString()
                    .replace('\\', '/');
        } catch (IllegalArgumentException e) {
            return path.toString().replace('\\', '/');
        }
    }

    static String fileRel(String pathStr, Path projectRoot) {
        Path p = Path.of(pathStr);
        if (!p.isAbsolute()) {
            return pathStr.replace('\\', '/');
        }
        return rel(p, projectRoot);
    }

    static String[] jarFileAndDir(Path jar, Path projectRoot) {
        Path relPath = Path.of(rel(jar, projectRoot));
        String jarFile = relPath.getFileName().toString();
        Path parent = relPath.getParent();
        String jarDir = (parent == null) ? "" : parent.toString().replace('\\', '/') + "/";
        return new String[]{jarFile, jarDir};
    }
}
