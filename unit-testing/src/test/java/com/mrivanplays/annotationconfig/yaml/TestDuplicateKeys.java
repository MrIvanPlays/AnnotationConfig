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

package com.mrivanplays.annotationconfig.yaml;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.AbstractConstruct;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;

class TestDuplicateKeys {

    private static Settings strict() {
        return new Settings().put(YamlConfig.REJECT_DUPLICATE_KEYS, true);
    }

    private static Map<String, Object> read(String yaml, Settings settings) {
        return YamlConfig.HANDLER.read(new StringReader(yaml), settings);
    }

    @Test
    void failsBeforeVersionChecksBindingOrRewriting(@TempDir Path dir) throws IOException {
        Path path = dir.resolve("config.yml");
        String text = "config-version: 99\nworkers: 7\nother: {port: null, port: 8}\n";
        Files.writeString(path, text);
        Subject subject = new Subject();
        Settings settings = strict().put(ACDefaultSettings.REPORT_ALL_ERRORS, true);
        IllegalArgumentException failure = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> YamlConfig.getConfigResolver().load(subject, path, settings));
        Assertions.assertInstanceOf(DuplicateKeyException.class, failure.getCause());
        Assertions.assertEquals(
                "Could not read the configuration " + path + ": Duplicate key 'port' at line 3, column 21",
                failure.getMessage());
        Assertions.assertEquals(1, subject.workers);
        Assertions.assertEquals(text, Files.readString(path));
    }

    @ConfigVersion(1)
    static class Subject {
        int workers = 1;
    }

    @Test
    void strictReadsDoNotChangeTheDefaultReader() {
        String text = "db: {host: prod}\ndb: {port: 3306}\n";
        Assertions.assertThrows(DuplicateKeyException.class, () -> read(text, strict()));
        Assertions.assertEquals(Map.of("db", Map.of("port", 3306)), read(text, new Settings()));
        Assertions.assertThrows(DuplicateKeyException.class, () -> read("items: [{a: 1, a: 2}]", strict()));
        Assertions.assertThrows(DuplicateKeyException.class, () -> read("1: first\n01: second", strict()));
    }

    @Test
    void overridesAreLegalButTwoExplicitKeysAreNot() {
        String base = "base: &base {port: 1}\nserver: ";
        Assertions.assertEquals(
                Map.of("port", 2), read(base + "{<<: *base, port: 2}", strict()).get("server"));
        Assertions.assertThrows(
                DuplicateKeyException.class, () -> read(base + "{port: 2, <<: *base, port: 3}", strict()));
        Assertions.assertThrows(
                DuplicateKeyException.class, () -> read(base + "{<<: *base, port: 2, port: 3}", strict()));
    }

    @Test
    void fallbackChecksMappingsBeforeFlatteningThem() {
        String text = "server: {<<: {port: 1, port: 2}}";
        Assertions.assertNull(YamlConfig.HANDLER.readEvents(text));
        Assertions.assertThrows(DuplicateKeyException.class, () -> read(text, strict()));
        Assertions.assertEquals(
                Map.of("port", 2),
                read("server: {<<: {port: 1}, port: 2}", strict()).get("server"));
    }

    @Test
    void keysAreComparedAsText() {
        Assertions.assertThrows(DuplicateKeyException.class, () -> read("m: {1: a, '1': b}", strict()));
        Settings configured = strict().put(YamlConfig.YAML_INSTANCE, new Yaml());
        Assertions.assertThrows(DuplicateKeyException.class, () -> read("m: {1: a, '1': b}", configured));
    }

    @Test
    void keysWithTagsOfAConfiguredInstanceAreRead() {
        Settings settings = strict().put(YamlConfig.YAML_INSTANCE, new Yaml(new KeyTagConstructor()));
        Assertions.assertEquals(Map.of("k1", "a", "k2", "b"), read("!k 1: a\n!k 2: b\n", settings));
        Assertions.assertThrows(DuplicateKeyException.class, () -> read("!k 1: a\n!k 1: b\n", settings));
        Assertions.assertThrows(DuplicateKeyException.class, () -> read("? !k [1]\n: a\n? !k [1]\n: b\n", settings));
    }

    /// Reads `!k 1` as `k1`.
    static class KeyTagConstructor extends Constructor {

        KeyTagConstructor() {
            super(new LoaderOptions());
            this.yamlConstructors.put(new Tag("!k"), new AbstractConstruct() {
                @Override
                public Object construct(Node node) {
                    return "k" + ((ScalarNode) node).getValue();
                }
            });
        }
    }

    @Test
    void aRecursiveKeyIsLeftToSnakeYaml() {
        String text = "? &a [[*a]]\n: 1\n";
        Class<?> expected = Assertions.assertThrows(Throwable.class, () -> read(text, new Settings()))
                .getClass();
        Assertions.assertEquals(
                expected,
                Assertions.assertThrows(Throwable.class, () -> read(text, strict()))
                        .getClass());
    }

    @Test
    void leavesAnUnversionedConfigUntouchedOnFailure(@TempDir Path dir) throws IOException {
        Path path = dir.resolve("config.yml");
        String text = "workers: 7\nworkers: 8\n";
        Files.writeString(path, text);
        Subject subject = new Subject();
        Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> YamlConfig.getConfigResolver().loadOrDump(subject, path, strict()));
        Assertions.assertEquals(1, subject.workers);
        Assertions.assertEquals(text, Files.readString(path));
    }

    @Test
    void configuredInstanceKeepsItsOwnPolicyForSubsequentLoads() {
        Settings settings = new Settings().put(YamlConfig.YAML_INSTANCE, new Yaml());
        String text = "a: 1\na: 2";
        Settings checked = settings.copy().put(YamlConfig.REJECT_DUPLICATE_KEYS, true);
        Assertions.assertThrows(DuplicateKeyException.class, () -> read(text, checked));
        Assertions.assertEquals(Map.of("a", 2), read(text, settings));
    }
}
