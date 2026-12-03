package com.jardepcheck;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

@Command(
        name = "jar-dep-check",
        mixinStandardHelpOptions = true,
        version = "0.1.0",
        description = "Collect JARs under an Ant Java project and report which are "
                + "directly referenced by application source imports (via ripgrep)."
)
public final class Cli implements Callable<Integer> {

    @Parameters(index = "0", paramLabel = "PROJECT_ROOT", description = "Root directory of the Ant Java project")
    private Path projectRoot;

    @Option(names = "--config", description = "Path to .jar-dep-ignore (default: <project-root>/.jar-dep-ignore)")
    private Path config;

    @Option(names = "--src", description = "Source root to search for .java imports (default: project root)")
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
        List<Path> jars = JarCollector.collectJars(root, ignore);
        ImportIndex importIndex = ImportIndex.collect(srcRoot, root, ignore);
        Integer limit = maxFiles == 0 ? null : maxFiles;
        UsageAnalyzer.AnalysisResult result = UsageAnalyzer.analyze(jars, importIndex, limit);
        result.setProjectRoot(root);
        ReportWriter.write(result, importIndex, format, root, System.out);
        return 0;
    }

    public static void main(String[] args) {
        int code = new CommandLine(new Cli()).execute(args);
        System.exit(code);
    }
}
