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

import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import java.io.Serial;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;

/// A [Validate] method rejected a config, a section or a value. Its cause is what the method threw.
///
/// A load fails with a [ConfigLoadException], whose problems have this one as their cause. A dump with
/// [ACDefaultSettings#VALIDATE_BEFORE_DUMP] throws it as it is.
///
/// @author Ivan Pekov
/// @since 3.2.1
@NullMarked
public final class ValidateException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    /// Creates a new exception.
    ///
    /// @param message what was rejected and why
    /// @param cause what the method threw
    public ValidateException(String message, Throwable cause) {
        super(Objects.requireNonNull(message, "message"), Objects.requireNonNull(cause, "cause"));
    }
}
