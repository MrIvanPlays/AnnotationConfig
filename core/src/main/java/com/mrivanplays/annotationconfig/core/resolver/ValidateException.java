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

import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import java.io.Serial;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;

/// A [Validate] method rejected a config, a section or a value. Its cause is what the method threw.
///
/// A load fails with a [ConfigLoadException], whose problems have this one as their cause. A dump with
/// [ACDefaultSettings#VALIDATE_BEFORE_DUMP] throws it as it is.
///
/// @author Ivan Pekov
/// @since 3.2.1
@NullMarked
public final class ValidateException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    /// Creates a new exception.
    ///
    /// @param message what was rejected and why
    /// @param cause what the method threw
    public ValidateException(String message, Throwable cause) {
        super(Objects.requireNonNull(message, "message"), Objects.requireNonNull(cause, "cause"));
    }
}
