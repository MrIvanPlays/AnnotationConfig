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
