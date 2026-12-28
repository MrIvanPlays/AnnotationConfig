/*
 * Copyright (c) Ivan Pekov 2026
 * Copyright (c) Contributors 2026
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// `resolveMultiple`: which files of a directory it reads, and the defaults it writes.
class TestResolveMultiple extends YamlTesting {

    /// A file name with the extension of YAML.
    private static String file(String name) {
        return name + ".yml";
    }

    /// The text of a config whose option foo is `value`.
    private static String foo(int value) {
        return "foo: " + value + "\n";
    }

    private static Map<String, Subject> resolve(Path dir, Path defaultFile) {
        return RESOLVER.resolveMultiple(dir, Subject::new, WritableObject.createFromPath(defaultFile));
    }

    @Test
    void createsAMissingDirectoryAndDumpsTheDefaults(@TempDir Path dir) throws IOException {
        Path configs = dir.resolve("configs");
        Path defaultFile = configs.resolve(file("default"));

        Map<String, Subject> loaded = resolve(configs, defaultFile);

        Assertions.assertTrue(loaded.isEmpty());
        Assertions.assertTrue(Files.isDirectory(configs));
        Assertions.assertEquals("foo: 2000\n", Files.readString(defaultFile));
    }

    @Test
    void ignoresOtherFilesAndDirectories(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("README.txt"), "not a config");
        Files.createDirectory(dir.resolve(file("nested")));
        Path defaultFile = dir.resolve(file("default"));

        Map<String, Subject> loaded = resolve(dir, defaultFile);

        // no configs found, so the defaults are dumped as for an empty directory
        Assertions.assertTrue(loaded.isEmpty());
        Assertions.assertEquals("foo: 2000\n", Files.readString(defaultFile));
    }

    @Test
    void ignoresTheCaseOfExtensions(@TempDir Path dir) throws IOException {
        String upper = "UPPER.yml".toUpperCase(Locale.ROOT);
        Files.writeString(dir.resolve(upper), foo(2));
        Files.writeString(dir.resolve(file("lower")), foo(3));
        Files.writeString(dir.resolve("noyml"), foo(4));
        Map<String, Subject> read =
                RESOLVER.resolveMultiple(dir, Subject::new, WritableObject.createFromWriter(new StringWriter()));
        // UPPER.PROPERTIES was not found before
        Assertions.assertEquals(Set.of(upper, file("lower")), read.keySet());
        Assertions.assertEquals(2, read.get(upper).foo);
    }

    @Test
    void everyFileThatFailsIsReportedWithReportAllErrors(@TempDir Path dir) throws IOException {
        for (String name : List.of("a", "b", "c")) {
            Files.writeString(dir.resolve(file(name)), "foo: " + (name.equals("b") ? "1" : "oops") + "\n");
        }
        WritableObject defaults = WritableObject.createFromWriter(new StringWriter());
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class,
                () -> RESOLVER.resolveMultiple(dir, Subject::new, defaults, TestReportAllErrors.reportAll()));
        Assertions.assertTrue(e.getMessage().contains(file("a")), e.getMessage());
        // after the problems of its own file
        Throwable other = e.getSuppressed()[1];
        Assertions.assertTrue(other.getMessage().contains(file("c")), other.getMessage());
    }

    @Test
    void rejectsAFileInsteadOfADirectory(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve(file("file")), foo(1));
        Assertions.assertThrows(IllegalArgumentException.class, () -> resolve(file, dir.resolve(file("default"))));
    }

    static class Subject {

        int foo = 2000;
    }
}
