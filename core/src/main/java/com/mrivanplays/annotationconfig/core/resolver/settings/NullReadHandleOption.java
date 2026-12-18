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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.RejectNull;
import org.jspecify.annotations.NullMarked;

/// How the resolver handles an option that is read as no value (`null`): an empty number, or a
/// serializer returning `null`. The value of [ACDefaultSettings#NULL_READ_HANDLER].
///
/// An option missing from the file is not read, so none of them applies to it: it keeps its value.
/// An explicit `null` (YAML's `port: ~` or bare `port:`, JSON's `"port": null`) counts as a missing
/// option, so it keeps its value too, also with [#SET_NULL]. A field with [RejectNull] fails to
/// load whichever is set.
///
/// More constants may be added in later versions, as [#FAIL] was in 3.2.0: a `switch` over this
/// enum should have a `default` branch.
///
/// @since 2.0.0
/// @author Ivan Pekov
@NullMarked
public enum NullReadHandleOption {
    /// The field is not set, so it keeps its value: its default value.
    USE_DEFAULT_VALUE,

    /// The field is set to `null`. A primitive field, which can't be `null`, keeps its value, and so
    /// does a section of a config (a [ConfigObject] or [Polymorphic] field), which a dump needs.
    SET_NULL,

    /// Loading fails with an [IllegalArgumentException] that names the option; with
    /// [ACDefaultSettings#REPORT_ALL_ERRORS] it is collected like any other option that can't be
    /// read.
    ///
    /// @since 3.2.0
    FAIL
}
