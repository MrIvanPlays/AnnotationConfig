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

package com.mrivanplays.annotationconfig.scenarios;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;

/// The base of the scenario classes: a topic run in one [Format]. A scenario class is a
/// `@ParameterizedClass` with a [Sources] `@MethodSource`, and passes the format it gets to this
/// constructor:
///
/// ```
/// @ParameterizedClass(name = "{0}")
/// @MethodSource(Sources.WITH_SECTIONS)
/// class TestSections extends Scenario {
///   TestSections(Format format) {
///     super(format, "sections");
///   }
/// }
/// ```
///
/// Inputs and expected outputs are named by scenario; see [Format#text(String,String)].
public abstract class Scenario {

    protected final Format format;
    protected final ConfigResolver resolver;
    private final String topic;

    protected Scenario(Format format, String topic) {
        this.format = format;
        this.resolver = format.resolver();
        this.topic = topic;
    }

    /// New settings that turn `GENERATE_NEW_OPTIONS` on, which TOML keeps off by default.
    protected static Settings generateNewOptions() {
        return new Settings().put(ACDefaultSettings.GENERATE_NEW_OPTIONS, true);
    }

    /// `value` with every number, also in maps and lists, as a [BigDecimal]: the parsers of the
    /// formats read the same number as different types.
    protected static Object numbersAsDecimals(Object value) {
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> converted = new LinkedHashMap<>();
            map.forEach((key, entry) -> converted.put(key, numbersAsDecimals(entry)));
            return converted;
        }
        if (value instanceof List<?> list) {
            List<Object> converted = new ArrayList<>();
            list.forEach(entry -> converted.add(numbersAsDecimals(entry)));
            return converted;
        }
        return value;
    }

    /// Dumps `config` with the resolver's settings.
    protected String dump(Object config) {
        return this.resolver.dumpToString(config);
    }

    /// Dumps `config` with `settings`.
    protected String dump(Object config, Settings settings) {
        return this.resolver.dumpToString(config, settings);
    }

    /// The text of scenario `name` of this topic in this format.
    protected String text(String name) {
        return this.format.text(this.topic, name);
    }

    /// Loads the input `name` into `config`.
    protected <T> T load(T config, String name) {
        return this.loadText(config, this.text(name));
    }

    /// Loads the input `name` into `config` with `settings`.
    protected <T> T load(T config, String name, Settings settings) {
        this.resolver.loadFromString(config, this.text(name), settings);
        return config;
    }

    /// Loads `text` into `config`.
    protected <T> T loadText(T config, String text) {
        this.resolver.loadFromString(config, text);
        return config;
    }

    /// Loads `text` into `config` with `settings`.
    protected <T> T loadText(T config, String text, Settings settings) {
        this.resolver.loadFromString(config, text, settings);
        return config;
    }

    /// The message of the error loading the input `name` into `config` fails with.
    protected String rejected(Object config, String name) {
        return Assertions.assertThrows(IllegalArgumentException.class, () -> load(config, name))
                .getMessage();
    }

    /// Asserts that `actual` is the expected output `name`.
    protected void assertOutput(String name, String actual) {
        this.format.assertText(this.topic, name, actual);
    }

    /// Dumps `config`, asserts that it is the expected output `name` and returns it.
    protected String assertDump(String name, Object config) {
        String written = this.dump(config);
        this.assertOutput(name, written);
        return written;
    }

    /// Dumps `config` and loads what was written into `target`.
    protected <T> T roundTrip(Object config, T target) {
        return this.loadText(target, this.dump(config));
    }
}
