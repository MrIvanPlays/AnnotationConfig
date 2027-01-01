/*
 * Copyright (c) 2020-2027 Ivan Pekov and Contributors
 *
 * This file is part of AnnotationConfig.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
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
