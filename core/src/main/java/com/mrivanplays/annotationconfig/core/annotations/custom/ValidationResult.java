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

package com.mrivanplays.annotationconfig.core.annotations.custom;

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What an [AnnotationRule] found a value to be.
///
/// @since 3.2.0
@NullMarked
public sealed interface ValidationResult permits ValidationResultImpl {

    /// The value is valid, and is set.
    ///
    /// @return the result
    static ValidationResult valid() {
        return ValidationResultImpl.VALID;
    }

    /// The value is invalid: the load fails with an error that names the option and holds `message`, or, with
    /// [ACDefaultSettings#REPORT_ALL_ERRORS], reports it with the other options that can't be read.
    ///
    /// @param message why the value is invalid, such as `not a port`
    /// @return the result
    static ValidationResult invalid(String message) {
        Objects.requireNonNull(message, "message");
        return new ValidationResultImpl(Result.FAIL_WITH_MESSAGE, message);
    }

    /// The value is not set: the field keeps the value it had, its default, and a warning that
    /// names the option is logged.
    ///
    /// @return the result
    static ValidationResult useDefault() {
        return ValidationResultImpl.USE_DEFAULT;
    }

    /// Returns what the result is.
    ///
    /// @return the kind of result
    Result enumValue();

    /// Returns the message of an invalid value.
    ///
    /// @return the message given to [#invalid(String)]; `null` for the other results
    @Nullable
    String invalidMessage();

    /// The kinds of [ValidationResult].
    enum Result {
        /// See [ValidationResult#valid()].
        SUCCESS,
        /// See [ValidationResult#invalid(String)].
        FAIL_WITH_MESSAGE,
        /// See [ValidationResult#useDefault()].
        USE_DEFAULT
    }
}
