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

package com.mrivanplays.annotationconfig.core.resolver;

import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import java.lang.reflect.Field;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a [String] value, which is annotated with [Multiline], marking that it should be
/// dumped as a multiline string, if the configuration type used supports them, otherwise should be
/// dumped as a regular `String`.
///
/// If a [Field] is annotated with `Multiline`, then this object will be put into the map which a
/// [ValueWriter] would receive. Example of handling this:
///
/// ```java
/// Object value = // ...
/// if (value instanceof MultilineString multiline) {
///   String toWrite = multiline.getString();
///   char c = multiline.getMarkerChar();
///   // do writer logic
/// }
/// ```
///
/// @since 2.1.0
/// @author Ivan Pekov
/// @see Multiline
@NullMarked
public final class MultilineString {

    private final String value;
    private final char markerChar;

    /// Creates a new multiline string.
    ///
    /// @param value the string
    /// @param markerChar the marker character, see [#getMarkerChar()]
    public MultilineString(String value, char markerChar) {
        this.value = Objects.requireNonNull(value, "value");
        this.markerChar = markerChar;
    }

    /// Get the `String` to write.
    ///
    /// @return to write
    public String getString() {
        return value;
    }

    /// Returns the marker character.
    ///
    /// A marker character could be the "pipe" or '|', could be the double quote or whatever `char`
    /// the configuration type this is going to be dumped to supports.
    ///
    /// In YAML's scenario, the '|' or the '>' characters are used before the multiline string is
    /// specified, which makes them "marker" characters e.g.
    ///
    /// ```yaml
    /// foo: |
    ///   Lorem ipsum
    ///   dolor sit amet
    /// ```
    ///
    /// Or
    ///
    /// ```yaml
    /// foo: >
    ///   Lorem ipsum
    ///   dolor sit amet
    /// ```
    ///
    /// As shown by the examples above, this character in YAML's scenario could return '|' or '>' or
    /// the double quotes.
    ///
    /// @return marker character
    public char getMarkerChar() {
        return markerChar;
    }

    @Override
    public boolean equals(@Nullable Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        MultilineString that = (MultilineString) o;
        return markerChar == that.markerChar && value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return 31 * value.hashCode() + markerChar;
    }

    @Override
    public String toString() {
        return "MultilineString{string='" + value + '\'' + ", markerChar=" + markerChar + '}';
    }
}
