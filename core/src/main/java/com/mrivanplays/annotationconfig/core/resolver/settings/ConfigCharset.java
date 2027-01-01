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

import java.nio.charset.Charset;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;

// as bad as records are in API I will let this pass

/// The [Charset] a config resolver reads and writes files and streams in, and whether it is strict.
///
/// If it isn't strict, bytes that aren't valid in the charset are read as the replacement character
/// (U+FFFD). When a load then writes the file back, for missing options or after a migration, the
/// original bytes are lost. A strict charset makes such a load fail instead, before any option is
/// set, and leaves the file as it is.
///
/// Dumping text the charset can't hold to a file always fails. Dumping it to an output stream fails
/// if the charset is strict, and writes a replacement (`?`) otherwise.
///
/// @param charset the charset to read and write in
/// @param strict whether to fail on malformed input instead of replacing it
/// @since 3.2.0
/// @author Ivan Pekov
@NullMarked
public record ConfigCharset(Charset charset, boolean strict) {

    public ConfigCharset {
        Objects.requireNonNull(charset, "charset");
    }
}
