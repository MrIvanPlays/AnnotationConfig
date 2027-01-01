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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.file.Path;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;

/// The [WritableObject] of a file. A dump writes it as any file, by its path, so that one that fails leaves the
/// file as it was: opening the writer empties it.
///
/// @param path the file
/// @hidden
@NullMarked
public record WritableFile(Path path) implements WritableObject {

    @Override
    public Writer writer() {
        return this.writer(new Settings());
    }

    @Override
    public Writer writer(Settings settings) {
        Objects.requireNonNull(settings, "settings");
        try {
            // creates the file, or replaces what it holds
            return ConfigStreams.fileWriter(this.path, settings);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not open " + this.path + " for writing", e);
        }
    }
}
