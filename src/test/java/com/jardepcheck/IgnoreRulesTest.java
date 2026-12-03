package com.jardepcheck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IgnoreRulesTest {

    @TempDir
    Path temp;

    @Test
    void defaultIgnoresBuild() throws Exception {
        IgnoreRules rules = IgnoreRules.load(temp, null);
        assertTrue(rules.isIgnored("build/lib/foo.jar") || rules.isIgnored("build/"));
        assertTrue(rules.isIgnored("target/foo.jar") || rules.isIgnored("target/"));
        assertFalse(rules.isIgnored("lib/foo.jar"));
    }

    @Test
    void customIgnoreFile() throws Exception {
        Path config = temp.resolve(".jar-dep-ignore");
        Files.writeString(config, "# comment\nlib/vendor/\n");
        IgnoreRules rules = IgnoreRules.load(temp, null);
        assertTrue(rules.isIgnored("lib/vendor/a.jar") || rules.isIgnored("lib/vendor/"));
        assertFalse(rules.isIgnored("lib/other/a.jar"));
    }
}
