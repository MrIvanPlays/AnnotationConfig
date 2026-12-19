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

import com.mrivanplays.annotationconfig.core.internal.ConfigStreams;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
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

    /// Creates a new [WritableObject] from a [Path].
    ///
    /// @param path writable object path
    /// @return new writable object
    static WritableObject createFromPath(Path path) {
        Objects.requireNonNull(path, "path");
        return new WritableObject() {
            @Override
            public PrintWriter writer() {
                return this.writer(new Settings());
            }

            @Override
            public PrintWriter writer(Settings settings) {
                Objects.requireNonNull(settings, "settings");
                try {
                    // creates the file, or replaces what it holds
                    return ConfigStreams.fileWriter(path, settings);
                } catch (IOException e) {
                    throw new UncheckedIOException("Could not open " + path + " for writing", e);
                }
            }
        };
    }

    /// Creates a new [WritableObject] from a [Writer].
    ///
    /// @param writer writable object writer
    /// @return new writable object
    static WritableObject createFromWriter(Writer writer) {
        Objects.requireNonNull(writer, "writer");
        return () -> writer instanceof PrintWriter printWriter ? printWriter : new PrintWriter(writer);
    }

    /// Creates a new [WritableObject] from a [OutputStream].
    ///
    /// @param os writable object output stream
    /// @return new writable object
    static WritableObject createFromOutputStream(OutputStream os) {
        Objects.requireNonNull(os, "os");
        return new WritableObject() {
            @Override
            public PrintWriter writer() {
                return this.writer(new Settings());
            }

            @Override
            public PrintWriter writer(Settings settings) {
                Objects.requireNonNull(settings, "settings");
                return ConfigStreams.writer(os, settings);
            }
        };
    }

    /// Returns a [PrintWriter] object, which suits AnnotationConfig's needs. One to a file or an
    /// output stream writes UTF-8.
    ///
    /// @return writer
    PrintWriter writer();

    /// Returns a [PrintWriter] object for a dump with `settings`; a [ConfigResolver] calls this one.
    /// One to a file or an output stream writes in the settings' [ACDefaultSettings#CONFIG_CHARSET],
    /// UTF-8 if they have none. By default, this is [#writer()].
    ///
    /// @param settings the settings of the dump
    /// @return writer
    /// @since 3.2.0
    default PrintWriter writer(Settings settings) {
        return this.writer();
    }
}
