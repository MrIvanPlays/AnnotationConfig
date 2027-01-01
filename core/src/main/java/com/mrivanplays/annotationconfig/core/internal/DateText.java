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

import java.io.Serial;
import java.util.Date;
import org.jspecify.annotations.NullMarked;

/// An unquoted YAML date, whose text is the one in the file, for a `String` or a key of a map. That of a [Date] is
/// `Fri Jan 02 02:00:00 EET 2026`. The JSON and TOML writers write the text too:
/// Gson would write this class as an object, and TOML has no other way to write a [Date].
///
/// @hidden
@NullMarked
public final class DateText extends Date {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String text;

    public DateText(Date date, String text) {
        super(date.getTime());
        this.text = text;
    }

    @Override
    public String toString() {
        return this.text;
    }
}
