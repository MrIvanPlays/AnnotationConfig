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

package com.mrivanplays.annotationconfig.core.utils;

import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import java.util.regex.Pattern;
import org.jspecify.annotations.NullMarked;

/// Splits text, such as a comment, into its lines. Useful for a [ValueWriter] that writes a comment
/// marker in front of every line of a comment, as the YAML, JSON5 and TOML writers do.
///
/// A line break is anything the regex `\R` matches: `\r\n`, `\n`, `\r`, vertical tab, form feed,
/// next line (`U+0085`) and the line and paragraph separators (`U+2028`, `U+2029`). A writer for a
/// format that knows fewer line breaks, such as `.properties`, which only knows `\r` and `\n`,
/// splits on its own.
///
/// @author Ivan Pekov
/// @since 3.1.0
@NullMarked
public final class LinesHelper {

    private static final Pattern LINE_BREAK = Pattern.compile("\\R");

    private LinesHelper() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Splits `text` into its lines, at every line break (see [LinesHelper]). The line breaks are not
    /// part of the lines, and `\r\n` is one line break.
    ///
    /// Empty lines are kept, also at the end: `"a\n\nb\n"` gives `["a", "", "b", ""]`. Text without a
    /// line break, as most comments are, gives a one element array of `text` itself, without running
    /// a regex. An empty `text` gives `[""]`.
    ///
    /// @param text the text to split
    /// @return the lines of `text`, in a new array that the caller may modify
    public static String[] split(String text) {
        return hasLineBreak(text) ? LINE_BREAK.split(text, -1) : new String[] {text};
    }

    /// Check whether `text` has a line break as `\R` finds one.
    ///
    /// @param text the text to check
    /// @return whether there is a line break
    /// @since 3.1.1 (made public)
    public static boolean hasLineBreak(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            // line feed, vertical tab, form feed, carriage return, next line (NEL) and the Unicode
            // line and paragraph separators
            if ((c >= '\n' && c <= '\r') || c == 0x85 || c == 0x2028 || c == 0x2029) {
                return true;
            }
        }
        return false;
    }

    /// Escapes the characters of a comment line that a file can't hold as they are: YAML and TOML reject
    /// control characters also in comments. Each is replaced with its Java escape, a backslash, `u` and four digits.
    /// Tabs are kept, and so
    /// is every line without such a character, which is returned itself.
    ///
    /// @param line a line of a comment, without line breaks
    /// @return the line without control characters and unpaired surrogates
    /// @since 3.2.1
    public static String escapeControls(String line) {
        StringBuilder escaped = null;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            // the most common characters first
            boolean allowed = c >= ' ' && c < 0x7f
                    || c == '\t'
                    || c > 0x9f && c < 0xfffe && !Character.isSurrogate(c)
                    || Character.isHighSurrogate(c)
                            && i + 1 < line.length()
                            && Character.isLowSurrogate(line.charAt(i + 1))
                    || Character.isLowSurrogate(c) && i > 0 && Character.isHighSurrogate(line.charAt(i - 1));
            if (!allowed && escaped == null) {
                escaped = new StringBuilder(line.length() + 5).append(line, 0, i);
            }
            if (escaped != null) {
                if (allowed) {
                    escaped.append(c);
                } else {
                    escaped.append(String.format("\\u%04X", (int) c));
                }
            }
        }
        return escaped == null ? line : escaped.toString();
    }
}
