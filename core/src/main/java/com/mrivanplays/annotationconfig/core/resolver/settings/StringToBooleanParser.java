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

package com.mrivanplays.annotationconfig.core.resolver.settings;

import org.jspecify.annotations.NullMarked;

/// Reads text as a boolean for [ACDefaultSettings#STRING_TO_BOOLEAN_PARSER]. A boolean the format
/// already read, such as an unquoted `yes` in YAML, is used as it is. Other values are passed as
/// trimmed text. Empty text counts as no value and never reaches the parser.
///
/// A parser shared by concurrent loads must be thread-safe.
///
/// @since 3.2.2
@NullMarked
@FunctionalInterface
public interface StringToBooleanParser {

    /// Reads `true`, `yes` and `on` in any case as `true`, and everything else as `false`.
    StringToBooleanParser DEFAULT =
            value -> value.equalsIgnoreCase("true") || value.equalsIgnoreCase("yes") || value.equalsIgnoreCase("on");

    /// Like [#DEFAULT], but accepts only `false`, `no` and `off` in any case for `false`.
    StringToBooleanParser STRICT = value -> {
        if (DEFAULT.parse(value)) {
            return true;
        }
        if (value.equalsIgnoreCase("false") || value.equalsIgnoreCase("no") || value.equalsIgnoreCase("off")) {
            return false;
        }
        throw new IllegalArgumentException("expected true, false, yes, no, on or off, got '" + value + "'");
    };

    /// Reads `text` as a boolean.
    ///
    /// @param text the trimmed text, never empty
    /// @return the boolean read
    /// @throws IllegalArgumentException if `text` is no boolean, which fails the load
    boolean parse(String text);
}
