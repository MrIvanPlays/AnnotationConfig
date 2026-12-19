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

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.yaml.YamlConfig;
import java.util.Map;
import org.junit.jupiter.api.Assertions;

/// The base of the tests of what `core` does before a format writes a config or after it read one, so
/// one format is enough: YAML, which has sections, comments and nulls. What depends on the format is a
/// scenario (`scenarios.Scenario`).
abstract class YamlTesting {

    static final ConfigResolver RESOLVER = YamlConfig.getConfigResolver();

    static Settings generateNewOptions() {
        return new Settings().put(ACDefaultSettings.GENERATE_NEW_OPTIONS, true);
    }

    static String dump(Object config) {
        return RESOLVER.dumpToString(config);
    }

    static String dump(Object config, Settings settings) {
        return RESOLVER.dumpToString(config, settings);
    }

    /// Dumps `config`, asserts that it is written as `expected` and returns it.
    static String assertDump(String expected, Object config) {
        String written = dump(config);
        Assertions.assertEquals(expected, written);
        return written;
    }

    static <T> T load(T config, String text) {
        RESOLVER.loadFromString(config, text);
        return config;
    }

    static <T> T load(T config, String text, Settings settings) {
        RESOLVER.loadFromString(config, text, settings);
        return config;
    }

    /// Dumps `config` and loads what was written into `target`.
    static <T> T roundTrip(Object config, T target) {
        return load(target, dump(config));
    }

    /// The message of the error loading `text` into `config` fails with.
    static String rejected(Object config, String text) {
        return Assertions.assertThrows(IllegalArgumentException.class, () -> load(config, text))
                .getMessage();
    }

    /// Loads `text` into `config`, which must fail with a message that holds every one of `parts`.
    static void assertRejected(Object config, String text, String... parts) {
        String message = rejected(config, text);
        for (String part : parts) {
            Assertions.assertTrue(message.contains(part), message);
        }
    }

    /// The `properties` of the schema of `config`.
    @SuppressWarnings("unchecked")
    static Map<String, Object> schemaOf(Object config) {
        return (Map<String, Object>) RESOLVER.schema(config).asMap().get("properties");
    }
}
