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

import com.mrivanplays.annotationconfig.core.resolver.MultilineString;
import java.io.IOException;
import java.io.Writer;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Writes an ordered map as a .properties file. Per-key comments are kept, and keys and values are
/// escaped so that [Properties#load] reads back exactly what was written.
///
/// @hidden
@NullMarked
final class PropertiesDumper {

    // the same on every OS, as the other formats and the class comment are written
    private static final String EOL = "\n";
    private static final Pattern LINE_BREAK = Pattern.compile("\r\n|\r|\n");
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private PropertiesDumper() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// @param values entries are written in iteration order, so pass a LinkedHashMap to keep order
    /// @param fieldComments comment lines per key. Comments that contain line breaks are split so
    ///   that every line gets its own "#" prefix
    static void dump(
            Writer writer, Map<String, ? extends @Nullable Object> values, Map<String, List<String>> fieldComments)
            throws IOException {
        // built first, so that an unsupported value fails before anything is written
        StringBuilder out = new StringBuilder(64 * values.size() + 16);
        boolean first = true;
        for (Map.Entry<String, ? extends @Nullable Object> entry : values.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> map && holdsNothing(map)) {
                // .properties has no maps; an empty one is left out instead of failing as other maps do
                continue;
            }
            if (!first) {
                out.append(EOL);
            }
            first = false;

            String key = entry.getKey();
            List<String> comments = fieldComments.get(key);
            if (comments != null) {
                for (String comment : comments) {
                    appendComment(out, comment);
                }
            }
            appendEscaped(out, key, true, false);
            out.append('=');
            appendValue(out, key, entry.getValue());
            out.append(EOL);
        }
        writer.append(out);
    }

    /// Whether `map` is empty, or holds only such maps: a type whose only field is an empty map is written
    /// as `{field: {}}`.
    private static boolean holdsNothing(Map<?, ?> map) {
        for (Object value : map.values()) {
            if (!(value instanceof Map<?, ?> inner && holdsNothing(inner))) {
                return false;
            }
        }
        return true;
    }

    private static void appendComment(StringBuilder out, String comment) {
        // nearly every comment is one line, which needs no regex and no array
        if (comment.indexOf('\n') < 0 && comment.indexOf('\r') < 0) {
            appendCommentLine(out, comment);
            return;
        }
        for (String line : LINE_BREAK.split(comment, -1)) {
            appendCommentLine(out, line);
        }
    }

    private static void appendCommentLine(StringBuilder out, String line) {
        out.append(line.isEmpty() ? "#" : "# ").append(line).append(EOL);
    }

    private static void appendValue(StringBuilder out, String key, @Nullable Object value) {
        switch (value) {
            case null -> {
                // .properties has no null; an empty value is the closest thing
            }
            case Map<?, ?> _ ->
                throw new IllegalArgumentException(
                        "'" + key + "': .properties does not support sections: no @ConfigObject,"
                                + " no maps and no objects with more than one field. Use another format, such as YAML");
            // a list, set or array of a type that isn't scalar, written as an array is
            case List<?> list -> appendEscaped(out, listToString(key, list), false, false);
            case MultilineString multilineString ->
                appendEscaped(out, escapeText(multilineString.getString()), false, true);
            default -> {
                String text = value.getClass().isArray()
                        ? listToString(key, elements(value))
                        : escapeText(String.valueOf(value));
                appendEscaped(out, text, false, false);
            }
        }
    }

    /// Text that isn't a list, with a backslash before the backslashes and `[` it starts with, so that
    /// it isn't read as a list: `PropertyConfig` drops that backslash again.
    private static String escapeText(String text) {
        return startsWithBracket(text) ? '\\' + text : text;
    }

    /// Whether `text` starts with `[`, or with backslashes and then `[`.
    static boolean startsWithBracket(String text) {
        int i = 0;
        while (i < text.length() && text.charAt(i) == '\\') {
            i++;
        }
        return i < text.length() && text.charAt(i) == '[';
    }

    /// The elements of an array of objects or primitives.
    private static List<@Nullable Object> elements(Object array) {
        int length = Array.getLength(array);
        List<@Nullable Object> elements = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            elements.add(Array.get(array, i));
        }
        return elements;
    }

    /// `[a, b]`, each element escaped as `PropertyConfig` reads it.
    private static String listToString(String key, List<?> list) {
        StringBuilder joined = new StringBuilder(list.size() * 8 + 2).append('[');
        boolean first = true;
        for (Object element : list) {
            appendElement(joined, key, element, first);
            first = false;
        }
        return joined.append(']').toString();
    }

    private static void appendElement(StringBuilder joined, String key, @Nullable Object element, boolean first) {
        if (element == null) {
            throw new IllegalArgumentException("'" + key + "': .properties does not support null elements");
        }
        if (element.getClass().isArray() || element instanceof Map<?, ?> || element instanceof Collection<?>) {
            throw new IllegalArgumentException(
                    "'" + key + "': .properties does not support nested arrays, maps or lists");
        }
        if (!first) {
            joined.append(", ");
        }
        // a backslash before the characters that would end the element or the list, and before
        // whitespace at either end of the element, which reading drops otherwise
        String text = element.toString();
        int last = text.length() - 1;
        for (int i = 0; i <= last; i++) {
            char c = text.charAt(i);
            if (c == '\\' || c == ',' || c == ']' || (c <= ' ' && (i == 0 || i == last))) {
                joined.append('\\');
            }
            joined.append(c);
        }
    }

    /// Appends text escaped for the key or value side of a .properties line.
    ///
    /// @param isKey keys also escape spaces and the separator/comment characters '=', ':', '#', '!'
    /// @param multiline write line breaks as "\n" plus a continuation line instead of one long line
    private static void appendEscaped(StringBuilder out, String s, boolean isKey, boolean multiline) {
        // most keys and values need no escaping: append them as they are
        if (!needsEscaping(s, isKey)) {
            out.append(s);
            return;
        }
        // True while the next output char is the first one on a (continuation) line. Whitespace there
        // would be stripped on load, so it has to be escaped.
        boolean atLineStart = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            // leading spaces keep atLineStart true so all of them get escaped
            boolean lineStartAfter = false;
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '\n' -> {
                    if (multiline) {
                        out.append("\\n\\").append(EOL);
                        lineStartAfter = true;
                    } else {
                        out.append("\\n");
                    }
                }
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\f' -> out.append("\\f");
                case ' ' -> {
                    if (isKey || atLineStart) {
                        out.append("\\ ");
                        lineStartAfter = atLineStart;
                    } else {
                        out.append(' ');
                    }
                }
                case '=', ':', '#', '!' -> {
                    if (isKey) {
                        out.append('\\');
                    }
                    out.append(c);
                }
                default -> {
                    if (c < 0x20 || c > 0x7e) {
                        out.append("\\u")
                                .append(HEX[(c >> 12) & 0xF])
                                .append(HEX[(c >> 8) & 0xF])
                                .append(HEX[(c >> 4) & 0xF])
                                .append(HEX[c & 0xF]);
                    } else {
                        out.append(c);
                    }
                }
            }
            atLineStart = lineStartAfter;
        }
    }

    /// Whether [#appendEscaped] would change `s`: when this is false, every character is written as
    /// it is.
    private static boolean needsEscaping(String s, boolean isKey) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c < 0x20 || c > 0x7e) {
                return true;
            }
            if (isKey) {
                if (c == ' ' || c == '=' || c == ':' || c == '#' || c == '!') {
                    return true;
                }
            } else if (i == 0 && c == ' ') {
                // a value can only start a line at its first character: line breaks are escaped above
                return true;
            }
        }
        return false;
    }
}
