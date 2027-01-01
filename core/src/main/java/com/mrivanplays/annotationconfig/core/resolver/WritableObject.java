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

import com.mrivanplays.annotationconfig.core.internal.ConfigStreams;
import com.mrivanplays.annotationconfig.core.internal.WritableFile;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.File;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.file.Path;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;

/// Represents a writable holder.
///
/// A writable subject can be a [File], [Path], [Writer] and [OutputStream]
///
/// @author Ivan Pekov
/// @since 3.0.0
@NullMarked
public interface WritableObject {

    /// Creates a new [WritableObject] from a [File].
    ///
    /// @param file writable object file
    /// @return new writable object
    static WritableObject createFromFile(File file) {
        Objects.requireNonNull(file, "file");
        return createFromPath(file.toPath());
    }

    /// Creates a new [WritableObject] from a [Path]. A dump to it writes the file as
    /// [ConfigResolver#dump(Object,Path)] does: one that fails leaves an existing file as it was.
    ///
    /// @param path writable object path
    /// @return new writable object
    static WritableObject createFromPath(Path path) {
        Objects.requireNonNull(path, "path");
        return new WritableFile(path);
    }

    /// Creates a new [WritableObject] from a [Writer].
    ///
    /// @param writer writable object writer
    /// @return new writable object
    static WritableObject createFromWriter(Writer writer) {
        Objects.requireNonNull(writer, "writer");
        return () -> writer;
    }

    /// Creates a new [WritableObject] from a [OutputStream].
    ///
    /// @param os writable object output stream
    /// @return new writable object
    static WritableObject createFromOutputStream(OutputStream os) {
        Objects.requireNonNull(os, "os");
        return new WritableObject() {
            @Override
            public Writer writer() {
                return this.writer(new Settings());
            }

            @Override
            public Writer writer(Settings settings) {
                Objects.requireNonNull(settings, "settings");
                return ConfigStreams.writer(os, settings);
            }
        };
    }

    /// Returns a [Writer] object, which suits AnnotationConfig's needs. One to a file or an
    /// output stream writes UTF-8.
    ///
    /// @return writer
    Writer writer();

    /// Returns a [Writer] object for a dump with `settings`; a [ConfigResolver] calls this one.
    /// One to a file or an output stream writes in the settings' [ACDefaultSettings#CONFIG_CHARSET],
    /// UTF-8 if they have none. By default, this is [#writer()].
    ///
    /// @param settings the settings of the dump
    /// @return writer
    /// @since 3.2.0
    default Writer writer(Settings settings) {
        return this.writer();
    }
}
