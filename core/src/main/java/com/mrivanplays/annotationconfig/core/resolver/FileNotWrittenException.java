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

import java.io.IOException;
import java.io.Serial;
import java.io.UncheckedIOException;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;

/// Thrown by a dump to a file that could not be written, such as a read-only one or one on a full disk. A file
/// that existed before is left as it was.
///
/// A load that writes its file back logs a warning instead, as the config is loaded all the same. Text that the
/// charset can't hold, and what a serializer throws, are errors of the config and not of the file, so they are not
/// thrown as this one.
///
/// @author Ivan Pekov
/// @since 3.2.1
@NullMarked
public final class FileNotWrittenException extends UncheckedIOException {

    @Serial
    private static final long serialVersionUID = 1L;

    /// Creates a new exception.
    ///
    /// @param message what could not be written
    /// @param cause why
    public FileNotWrittenException(String message, IOException cause) {
        super(Objects.requireNonNull(message, "message"), Objects.requireNonNull(cause, "cause"));
    }
}
