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
