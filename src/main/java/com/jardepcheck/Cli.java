package com.jardepcheck;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;

@Command(
        name = "jar-dep-check",
        mixinStandardHelpOptions = true,
        version = "0.1.0",
        description = "Collect JARs under an Ant Java project and report which are "
                + "directly referenced by .java imports or .xml FQCN-like names (via ripgrep)."
)
public final class Cli implements Callable<Integer> {

    @Parameters(index = "0", paramLabel = "PROJECT_ROOT", description = "Root directory of the Ant Java project")
    private Path projectRoot;

    @Option(names = "--config", description = "Path to .jar-dep-ignore (default: <project-root>/.jar-dep-ignore)")
    private Path config;

    @Option(names = "--src", description = "Source root to search for .java imports and .xml FQCNs (default: project root)")
    private Path src;

    @Option(
            names = "--format",
            defaultValue = "text",
            description = "Output format: text, json, tsv-file, tsv-jar (default: ${DEFAULT-VALUE})"
    )
    private String format;

    @Option(
            names = "--max-files",
            defaultValue = "0",
            description = "Max hit source files per JAR (default: 0 = all)"
    )
    private int maxFiles;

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
        Path srcRoot = (src == null ? root : src.toAbsolutePath().normalize());
        if (!Files.isDirectory(srcRoot)) {
            System.err.println("error: source root is not a directory: " + srcRoot);
            return 2;
        }
        if (maxFiles < 0) {
            System.err.println("error: --max-files must be >= 0");
            return 2;
        }
        if (!List.of("text", "json", "tsv-file", "tsv-jar").contains(format)) {
            System.err.println("error: unsupported --format: " + format);
            return 2;
        }

        ImportIndex.ensureRgAvailable();
        IgnoreRules ignore = IgnoreRules.load(root, config);
        List<Path> collected = JarCollector.collectJars(root, ignore);
        List<Path> jars = (jarPaths == null || jarPaths.isEmpty())
                ? collected
                : resolveExplicitJars(jarPaths, collected);
        ImportIndex importIndex = ImportIndex.collect(srcRoot, root, ignore);
        Integer limit = maxFiles == 0 ? null : maxFiles;
        UsageAnalyzer.AnalysisResult result = UsageAnalyzer.analyze(jars, importIndex, limit);
        result.setProjectRoot(root);
        ReportWriter.write(result, importIndex, format, root, System.out);
        return 0;
    }

    /**
     * Resolve user-specified JAR paths/names (preserve order, dedupe).
     * Bare filenames match by basename among {@code collected} (all hits included).
     */
    static List<Path> resolveExplicitJars(List<Path> paths, List<Path> collected) {
        List<Path> jars = new ArrayList<>();
        Set<Path> seen = new LinkedHashSet<>();
        for (Path raw : paths) {
            if (isBasenameOnly(raw)) {
                String name = raw.getFileName().toString();
                if (!name.toLowerCase(Locale.ROOT).endsWith(".jar")) {
                    throw new IllegalArgumentException("not a .jar file: " + raw);
                }
                String nameLower = name.toLowerCase(Locale.ROOT);
                List<Path> matches = new ArrayList<>();
                for (Path candidate : collected) {
                    if (candidate.getFileName().toString().toLowerCase(Locale.ROOT).equals(nameLower)) {
                        matches.add(candidate);
                    }
                }
                if (matches.isEmpty()) {
                    throw new IllegalArgumentException(
                            "no JAR named '" + name + "' under the project (after ignore rules)"
                    );
                }
                for (Path match : matches) {
                    if (seen.add(match)) {
                        jars.add(match);
                    }
                }
                continue;
            }

            Path path = raw.toAbsolutePath().normalize();
            if (!Files.isRegularFile(path)) {
                throw new IllegalArgumentException("JAR file not found: " + raw);
            }
            String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!fileName.endsWith(".jar")) {
                throw new IllegalArgumentException("not a .jar file: " + raw);
            }
            if (seen.add(path)) {
                jars.add(path);
            }
        }
        return jars;
    }

    static boolean isBasenameOnly(Path path) {
        return !path.isAbsolute() && path.getNameCount() == 1;
    }

    public static void main(String[] args) {
        if (args.length > 0 && "gav".equals(args[0])) {
            String[] rest = new String[args.length - 1];
            System.arraycopy(args, 1, rest, 0, rest.length);
            int code = new CommandLine(new GavCli()).execute(rest);
            System.exit(code);
            return;
        }
        int code = new CommandLine(new Cli()).execute(args);
        System.exit(code);
    }
}
