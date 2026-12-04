package com.jardepcheck;

import com.google.gson.GsonBuilder;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

@Command(
        name = "gav",
        mixinStandardHelpOptions = true,
        version = "0.1.0",
        description = "Collect JARs under an Ant Java project and print Maven GAV "
                + "coordinates from META-INF/maven/**/pom.properties, plus SHA-1 "
                + "(for Maven Central checksum search)."
)
public final class GavCli implements Callable<Integer> {

    @Parameters(index = "0", paramLabel = "PROJECT_ROOT", description = "Root directory of the Ant Java project")
    private Path projectRoot;

    @Option(names = "--config", description = "Path to .jar-dep-ignore (default: <project-root>/.jar-dep-ignore)")
    private Path config;

    @Option(
            names = "--format",
            defaultValue = "text",
            description = "Output format: text, json, tsv (default: ${DEFAULT-VALUE})"
    )
    private String format;

    @Option(
            names = "--jar",
            paramLabel = "PATH",
            description = "Analyze only this JAR (repeatable). A bare filename (e.g. acme.jar) "
                    + "matches all collected JARs with that name. Paths with a directory "
                    + "component resolve from the current working directory."
    )
    private List<Path> jarPaths;

    @Override
    public Integer call() {
        try {
            return run();
        } catch (Exception e) {
            System.err.println("error: " + e.getMessage());
            return 2;
        }
    }

    private int run() throws Exception {
        Path root = projectRoot.toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            System.err.println("error: project root is not a directory: " + root);
            return 2;
        }
        if (!List.of("text", "json", "tsv").contains(format)) {
            System.err.println("error: unsupported --format: " + format);
            return 2;
        }

        IgnoreRules ignore = IgnoreRules.load(root, config);
        List<Path> collected = JarCollector.collectJars(root, ignore);
        List<Path> jars = (jarPaths == null || jarPaths.isEmpty())
                ? collected
                : Cli.resolveExplicitJars(jarPaths, collected);
        List<GavExtractor.JarGavResult> results = GavExtractor.analyze(jars);
        writeReport(results, format, root, System.out);
        return 0;
    }

    static void writeReport(
            List<GavExtractor.JarGavResult> results,
            String format,
            Path projectRoot,
            PrintStream out
    ) {
        if ("json".equals(format)) {
            out.println(new GsonBuilder().setPrettyPrinting().create().toJson(toMap(results, projectRoot)));
            return;
        }
        if ("tsv".equals(format)) {
            writeTsv(results, projectRoot, out);
            return;
        }
        writeText(results, projectRoot, out);
    }

    private static Map<String, Object> toMap(List<GavExtractor.JarGavResult> results, Path projectRoot) {
        int withGav = 0;
        int withoutGav = 0;
        int errors = 0;
        List<Map<String, Object>> jars = new ArrayList<>();
        for (GavExtractor.JarGavResult r : results) {
            Map<String, Object> obj = new LinkedHashMap<>();
            obj.put("jar", rel(r.jar(), projectRoot));
            obj.put("sha1", r.sha1());
            List<Map<String, String>> gavs = new ArrayList<>();
            for (GavExtractor.Gav g : r.gavs()) {
                Map<String, String> gObj = new LinkedHashMap<>();
                gObj.put("groupId", g.groupId());
                gObj.put("artifactId", g.artifactId());
                gObj.put("version", g.version());
                gavs.add(gObj);
            }
            obj.put("gavs", gavs);
            if (r.error() != null) {
                obj.put("error", r.error());
                errors++;
            } else if (r.gavs().isEmpty()) {
                withoutGav++;
            } else {
                withGav++;
            }
            jars.add(obj);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("jars_total", results.size());
        summary.put("with_gav", withGav);
        summary.put("without_gav", withoutGav);
        summary.put("errors", errors);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("summary", summary);
        root.put("jars", jars);
        return root;
    }

    private static void writeTsv(
            List<GavExtractor.JarGavResult> results,
            Path projectRoot,
            PrintStream out
    ) {
        out.println("jar_file\tjar_dir\tsha1\tgroupId\tartifactId\tversion\terror");
        for (GavExtractor.JarGavResult r : results) {
            String[] parts = jarFileAndDir(r.jar(), projectRoot);
            String err = r.error() == null ? "" : r.error();
            if (r.error() != null) {
                out.printf("%s\t%s\t%s\t\t\t\t%s%n", parts[0], parts[1], r.sha1(), err);
                continue;
            }
            if (r.gavs().isEmpty()) {
                out.printf("%s\t%s\t%s\t\t\t\t%n", parts[0], parts[1], r.sha1());
                continue;
            }
            for (GavExtractor.Gav g : r.gavs()) {
                out.printf(
                        "%s\t%s\t%s\t%s\t%s\t%s\t%n",
                        parts[0],
                        parts[1],
                        r.sha1(),
                        g.groupId(),
                        g.artifactId(),
                        g.version()
                );
            }
        }
    }

    private static void writeText(
            List<GavExtractor.JarGavResult> results,
            Path projectRoot,
            PrintStream out
    ) {
        int withGav = 0;
        int withoutGav = 0;
        int errors = 0;
        for (GavExtractor.JarGavResult r : results) {
            if (r.error() != null) {
                errors++;
            } else if (r.gavs().isEmpty()) {
                withoutGav++;
            } else {
                withGav++;
            }
        }
        out.println("JAR GAV Report");
        out.println("  project     : .");
        out.println("  jars        : " + results.size());
        out.println("  with GAV    : " + withGav);
        out.println("  without GAV : " + withoutGav);
        out.println("  errors      : " + errors);
        out.println();
        for (GavExtractor.JarGavResult r : results) {
            out.println("  " + rel(r.jar(), projectRoot));
            if (r.sha1() != null && !r.sha1().isEmpty()) {
                out.println("    sha1: " + r.sha1());
            }
            if (r.error() != null) {
                out.println("    error: " + r.error());
                continue;
            }
            if (r.gavs().isEmpty()) {
                out.println("    (no pom.properties GAV)");
                continue;
            }
            for (GavExtractor.Gav g : r.gavs()) {
                out.println("    " + g.groupId() + ":" + g.artifactId() + ":" + g.version());
            }
        }
    }

    private static String rel(Path path, Path root) {
        try {
            return root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/');
        } catch (IllegalArgumentException e) {
            return path.toString().replace('\\', '/');
        }
    }

    private static String[] jarFileAndDir(Path jar, Path projectRoot) {
        String rel = rel(jar, projectRoot);
        Path p = Path.of(rel);
        String jarFile = p.getFileName().toString();
        Path parent = p.getParent();
        String jarDir = (parent == null) ? "" : parent.toString().replace('\\', '/') + "/";
        return new String[]{jarFile, jarDir};
    }

    public static void main(String[] args) {
        int code = new CommandLine(new GavCli()).execute(args);
        System.exit(code);
    }
}
