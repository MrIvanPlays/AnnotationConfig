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

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.io.Writer;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a value writer.
///
/// A value writer is a writer of values for a specified configuration type.
///
/// @since 2.0.0 but heavily modified in 2.1.0
/// @author Ivan Pekov
@FunctionalInterface
@NullMarked
public interface ValueWriter {

    /// AnnotationConfig calls this method in order to write the specified `values` with the specified
    /// `fieldComments` to the specified [Writer] `writer`. The written values or the method of
    /// writing could be altered via the provided [Settings] `settings`.
    ///
    /// AnnotationConfig flushes and closes `writer`. What it throws fails the dump, so don't catch it.
    ///
    /// @param values the values needed to be written
    /// @param fieldComments the comments of the options, under the dotted path of each option
    /// @param writer the writer to write
    /// @param settings settings
    /// @throws IOException if an I/O error occurs
    void write(
            Map<String, @Nullable Object> values,
            Map<String, List<String>> fieldComments,
            Writer writer,
            Settings settings)
            throws IOException;

    /// Returns whether this writer writes the comments of options. When it doesn't, AnnotationConfig
    /// doesn't collect them and [`write`][#write(Map,Map,Writer,Settings)] gets an empty
    /// `fieldComments` map. A format without comments, such as JSON, saves the work.
    ///
    /// @return whether `fieldComments` is used; `true` unless overridden
    /// @since 3.1.0
    default boolean writesComments() {
        return true;
    }

    /// The comment that references the JSON Schema `schema` in a file of this format, written as its first line when
    /// [ACDefaultSettings#SCHEMA_REFERENCE] is set: `# yaml-language-server: $schema=config.schema.json` in YAML, for
    /// example. AnnotationConfig ends the line.
    ///
    /// @param schema the value of [ACDefaultSettings#SCHEMA_REFERENCE]
    /// @return the comment, or `null` if the format references a schema in no comment; `null` unless
    ///   overridden
    /// @since 3.1.1
    default @Nullable String schemaComment(String schema) {
        return null;
    }

    /// Returns whether a file of this format references the JSON Schema with a `"$schema"` key, as JSON does. When
    /// [ACDefaultSettings#SCHEMA_REFERENCE] is set, the key is then the first of the values
    /// [`write`][#write(Map,Map,Writer,Settings)] gets.
    ///
    /// @return whether the reference is a `"$schema"` key; `false` unless overridden
    /// @since 3.1.1
    default boolean writesSchemaKey() {
        return false;
    }
}
