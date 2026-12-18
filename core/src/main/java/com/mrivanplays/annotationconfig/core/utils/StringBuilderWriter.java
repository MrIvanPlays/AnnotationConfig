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

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A [Writer] into a [StringBuilder], without the locking of a [StringWriter]. It is not thread
/// safe: use one instance per thread.
///
/// @since 3.1.2
/// @author Ivan Pekov
@NullMarked
public class StringBuilderWriter extends Writer {

    private final StringBuilder builder;

    /// Creates a writer whose builder holds 1024 characters before it grows.
    public StringBuilderWriter() {
        this.builder = new StringBuilder(1024);
    }

    /// Creates a writer whose builder holds `capacity` characters before it grows: the expected
    /// length of the text, if known, so that the builder isn't copied while growing.
    ///
    /// @param capacity the initial capacity
    /// @throws NegativeArraySizeException if `capacity` is negative
    public StringBuilderWriter(int capacity) {
        this.builder = new StringBuilder(capacity);
    }

    @Override
    public void write(int c) {
        builder.append((char) c);
    }

    @Override
    public void write(char[] buffer, int offset, int length) {
        builder.append(buffer, offset, length);
    }

    @Override
    public void write(String string) {
        builder.append(string);
    }

    @Override
    public void write(String string, int offset, int length) {
        builder.append(string, offset, offset + length);
    }

    @Override
    public StringBuilderWriter append(@Nullable CharSequence sequence) {
        builder.append(sequence);
        return this;
    }

    // Writer's would copy the range into a String first
    @Override
    public StringBuilderWriter append(@Nullable CharSequence sequence, int start, int end) {
        builder.append(sequence, start, end);
        return this;
    }

    @Override
    public StringBuilderWriter append(char c) {
        builder.append(c);
        return this;
    }

    @Override
    public void flush() {}

    @Override
    public void close() {}

    /// Returns the number of characters written so far.
    ///
    /// @return the length of the written text
    public int length() {
        return builder.length();
    }

    /// Writes the text written so far to `other`, in one call.
    ///
    /// @param other the writer to write to
    /// @throws IOException if `other` fails to write
    public void writeTo(Writer other) throws IOException {
        Objects.requireNonNull(other, "other");
        other.append(builder);
    }
}
