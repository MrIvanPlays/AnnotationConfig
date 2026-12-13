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

import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.io.PrintWriter;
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
    /// `fieldComments` to the specified [PrintWriter] `writer`. The written values or the method of
    /// writing could be altered via the provided [Settings] `settings`.
    ///
    /// @param values the values needed to be written
    /// @param fieldComments the comments of the options, under the dotted path of each option
    /// @param writer the writer to write
    /// @param settings settings
    /// @throws IOException if an I/O error occurs
    void write(
            Map<String, @Nullable Object> values,
            Map<String, List<String>> fieldComments,
            PrintWriter writer,
            Settings settings)
            throws IOException;

    /// Returns whether this writer writes the comments of options. When it doesn't, AnnotationConfig
    /// doesn't collect them and [`write`][#write(Map,Map,PrintWriter,Settings)] gets an empty
    /// `fieldComments` map. A format without comments, such as JSON, saves the work.
    ///
    /// @return whether `fieldComments` is used; `true` unless overridden
    /// @since 3.1.0
    default boolean writesComments() {
        return true;
    }

    /// The comment that references the JSON Schema `schema` in a file of this format, written as its first line
    /// when [com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings#SCHEMA_REFERENCE] is set:
    /// `# yaml-language-server: $schema=config.schema.json` in YAML, for example. AnnotationConfig ends the line.
    ///
    /// @param schema the value of
    ///   [com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings#SCHEMA_REFERENCE]
    /// @return the comment, or `null` if the format references a schema in no comment; `null` unless
    ///   overridden
    /// @since 3.1.1
    default @Nullable String schemaComment(String schema) {
        return null;
    }

    /// Returns whether a file of this format references the JSON Schema with a `"$schema"` key, as JSON does.
    /// When [com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings#SCHEMA_REFERENCE] is set,
    /// the key is then the first of the values [`write`][#write(Map,Map,PrintWriter,Settings)] gets.
    ///
    /// @return whether the reference is a `"$schema"` key; `false` unless overridden
    /// @since 3.1.1
    default boolean writesSchemaKey() {
        return false;
    }
}
