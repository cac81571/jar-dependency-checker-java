package com.jardepcheck;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Extract Maven GAV coordinates and SHA-1 from JAR files. */
public final class GavExtractor {

    public record Gav(String groupId, String artifactId, String version) {
        public boolean isEmpty() {
            return isBlank(groupId) && isBlank(artifactId) && isBlank(version);
        }

        private static boolean isBlank(String s) {
            return s == null || s.isBlank();
        }
    }

    public record JarGavResult(Path jar, List<Gav> gavs, String sha1, String error) {
        public JarGavResult {
            gavs = List.copyOf(gavs);
            sha1 = sha1 == null ? "" : sha1;
        }
    }

    private GavExtractor() {
    }

    /** Lowercase hex SHA-1 of the file contents (Maven Central checksum). */
    public static String sha1File(Path path) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 not available", e);
        }
        try (InputStream in = Files.newInputStream(path);
             DigestInputStream din = new DigestInputStream(in, digest)) {
            byte[] buf = new byte[1024 * 1024];
            while (din.read(buf) != -1) {
                // drain
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    public static List<Gav> extractGavs(Path jarPath) throws IOException {
        List<Gav> gavs = new ArrayList<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName().replace('\\', '/');
                if (!isPomProperties(name)) {
                    continue;
                }
                try (InputStream in = jar.getInputStream(entry)) {
                    Gav gav = parsePomProperties(in);
                    if (gav != null && !gav.isEmpty()) {
                        gavs.add(gav);
                    }
                }
            }
        }
        return gavs;
    }

    public static List<JarGavResult> analyze(List<Path> jars) {
        List<JarGavResult> results = new ArrayList<>();
        for (Path jar : jars) {
            String sha1;
            try {
                sha1 = sha1File(jar);
            } catch (IOException e) {
                results.add(new JarGavResult(
                        jar,
                        List.of(),
                        "",
                        "cannot read JAR: " + (e.getMessage() != null ? e.getMessage() : e)
                ));
                continue;
            }
            try {
                results.add(new JarGavResult(jar, extractGavs(jar), sha1, null));
            } catch (IOException e) {
                results.add(new JarGavResult(
                        jar,
                        List.of(),
                        sha1,
                        "Not a valid JAR/ZIP: " + jar
                                + (e.getMessage() != null ? " (" + e.getMessage() + ")" : "")
                ));
            }
        }
        return results;
    }

    static boolean isPomProperties(String entry) {
        if (!entry.startsWith("META-INF/maven/")) {
            return false;
        }
        return entry.endsWith("/pom.properties") || entry.equals("META-INF/maven/pom.properties");
    }

    static Gav parsePomProperties(InputStream in) throws IOException {
        Properties props = new Properties();
        props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        String groupId = Objects.toString(props.getProperty("groupId"), "").trim();
        String artifactId = Objects.toString(props.getProperty("artifactId"), "").trim();
        String version = Objects.toString(props.getProperty("version"), "").trim();
        if (groupId.isEmpty() && artifactId.isEmpty() && version.isEmpty()) {
            return null;
        }
        return new Gav(groupId, artifactId, version);
    }
}
