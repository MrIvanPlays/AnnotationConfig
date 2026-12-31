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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.Setting;
import java.io.Serial;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents configuration, utilising the .properties configuration type.
///
/// `.properties` has no sections, so [ConfigObject] **is not supported**, and neither are maps and objects with
/// more than one field: a dump of a config with one fails. Use another format for such a config, or dotted keys
/// (`@Key("server.port")`), which are written as they are.
///
/// @since 1.0.0
/// @author Ivan Pekov
@NullMarked
public final class PropertyConfig {

    /// Whether to reject a repeated key before loading any options: the load fails with an
    /// [IllegalArgumentException] that names the key. Defaults to `false`: the last value wins.
    ///
    /// @since 3.2.1
    public static final Setting<Boolean> REJECT_DUPLICATE_KEYS = Setting.of("reject_duplicate_keys", Boolean.class);

    private PropertyConfig() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Returns the [ConfigResolver] instance of PropertyConfig.
    ///
    /// @return config resolver
    public static ConfigResolver getConfigResolver() {
        return ResolverHolder.RESOLVER;
    }

    // <editor-fold desc="Internal implementation" defaultstate="collapsed">

    private static ConfigResolver createConfigResolver() {
        return ConfigResolver.newBuilder()
                .withCommentPrefix("# ")
                .withFileExtension(".properties")
                .withSetting(REJECT_DUPLICATE_KEYS, false)
                .withValueReader((reader, settings) -> {
                    ReadProperties properties = new ReadProperties();
                    try {
                        properties.load(reader);
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException(
                                e.getMessage()
                                        + " A backslash is an escape: write \\\\ for a backslash, as in C:\\\\users",
                                e);
                    }
                    if (properties.repeated != null
                            && settings.get(REJECT_DUPLICATE_KEYS).orElse(false)) {
                        throw new IllegalArgumentException("Duplicate key '" + properties.repeated + "'");
                    }
                    Map<String, @Nullable Object> ret = new HashMap<>();
                    for (String key : properties.stringPropertyNames()) {
                        ret.put(key, parseValue(properties.getProperty(key)));
                    }
                    return ret;
                })
                .withValueWriter(
                        (values, fieldComments, writer, _) -> PropertiesDumper.dump(writer, values, fieldComments))
                .build();
    }

    /// A value in brackets (`[a, b]`) is a list; any other value is text, also one with a comma, and
    /// an empty value, which is no elements in a list, set or array field, as in every format. A
    /// backslash before a leading `[` keeps text from being read as a list: `\[a]` is the text `[a]`
    /// (`\\[a]` in the file, as `.properties` itself reads a backslash as an escape).
    private static Object parseValue(String s) {
        if (s.isEmpty()) {
            return s;
        }
        char first = s.charAt(0);
        if (first == '[') {
            // java.util.Properties drops leading whitespace, but keeps trailing whitespace
            int end = s.length() - 1;
            while (end > 0 && s.charAt(end) <= ' ') {
                end--;
            }
            return end > 0 && s.charAt(end) == ']' ? parseList(s, end) : s;
        }
        // backslashes before a leading '[': the writer added one
        return first == '\\' && PropertiesDumper.startsWithBracket(s) ? s.substring(1) : s;
    }

    /// The elements of the list `s` holds between `1` and `to`, separated by commas. Whitespace
    /// around an element is dropped, and a backslash escapes the next character (`\,`, `\]`, `\\`,
    /// whitespace at either end of an element). Nothing but whitespace is no elements.
    private static List<String> parseList(String s, int to) {
        List<String> elements = new ArrayList<>();
        StringBuilder element = new StringBuilder();
        // the length of the element without its trailing whitespace that was not escaped
        int kept = 0;
        for (int i = 1; i < to; i++) {
            char c = s.charAt(i);
            if (c == ',') {
                elements.add(element.substring(0, kept));
                element.setLength(0);
                kept = 0;
            } else if (c == '\\' && i + 1 < to) {
                element.append(s.charAt(++i));
                kept = element.length();
            } else if (c > ' ') {
                element.append(c);
                kept = element.length();
            } else if (!element.isEmpty()) {
                // whitespace inside an element, kept if more of it follows
                element.append(c);
            }
        }
        if (elements.isEmpty() && element.isEmpty()) {
            return elements;
        }
        elements.add(element.substring(0, kept));
        return elements;
    }

    /// Remembers the first key that is repeated: [Properties] keeps only its last value.
    private static final class ReadProperties extends Properties {

        @Serial
        private static final long serialVersionUID = 1L;

        private @Nullable Object repeated;

        @Override
        public synchronized @Nullable Object put(Object key, Object value) {
            Object previous = super.put(key, value);
            if (previous != null && this.repeated == null) {
                this.repeated = key;
            }
            return previous;
        }
    }

    /// Builds the resolver on first use; class initialisation makes that happen exactly once.
    private static final class ResolverHolder {

        static final ConfigResolver RESOLVER = createConfigResolver();
    }
    // </editor-fold>
}
