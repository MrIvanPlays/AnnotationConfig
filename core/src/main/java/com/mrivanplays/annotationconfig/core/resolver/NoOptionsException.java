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

import java.io.Serial;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;

/// Thrown by a [ValueReader] for text that is valid in its format but holds no options, such as a YAML or JSON
/// file that is a list. A load fails with an [IllegalArgumentException] that names the file and has this one as
/// its cause.
///
/// @since 3.2.1
@NullMarked
public final class NoOptionsException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    /// Creates a new exception.
    ///
    /// @param found what was read instead of options, for the message, such as `a list`
    public NoOptionsException(String found) {
        super("expected options (key: value), got " + Objects.requireNonNull(found, "found"));
    }
}
