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

import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.io.Reader;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a reader of values from a [Reader] to a [Map] of primitive options (using [String] as
/// a key).
///
/// @author Ivan Pekov
/// @since 2.0.0
@FunctionalInterface
@NullMarked
public interface ValueReader {

    /// Should read the specified reader to a Map. Can use the specified [Settings] to manipulate the
    /// output of this method, or the ways the reader is parsed to the needed output.
    ///
    /// @param reader the reader to read
    /// @param settings the settings
    /// @return the values read, represented as a map, or empty map if no values have been read
    /// @throws IOException if an I/O error occurs
    Map<String, @Nullable Object> read(Reader reader, Settings settings) throws IOException;
}
