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

package com.mrivanplays.annotationconfig.core.internal;

import java.io.Serial;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A value in the value of an option could not be read: an element of a list, a value of a map or a field of an
/// object. [LoadErrors] reports it under its own path, such as `servers[1].port`.
///
/// @hidden
@NullMarked
public final class NestedReadException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String path;
    private final transient @Nullable Object value;
    private final RuntimeException failure;

    private NestedReadException(String path, @Nullable Object value, RuntimeException failure) {
        super((path.startsWith(".") ? path.substring(1) : path) + ": " + failure.getMessage(), failure);
        this.path = path;
        this.value = value;
        this.failure = failure;
    }

    /// The exception for `value`, at `step` in the value that holds it, which could not be read because of
    /// `failure`.
    ///
    /// @param step `[1]` for an element, `.port` for a field or the value of a key
    public static NestedReadException at(String step, @Nullable Object value, RuntimeException failure) {
        return failure instanceof NestedReadException nested
                ? new NestedReadException(step + nested.path, nested.value, nested.failure)
                : new NestedReadException(step, value, failure);
    }

    /// Where the value is, to append to the path of the option.
    String path() {
        return this.path;
    }

    /// The value that could not be read.
    @Nullable
    Object value() {
        return this.value;
    }

    /// Why it could not be read.
    RuntimeException failure() {
        return this.failure;
    }
}
