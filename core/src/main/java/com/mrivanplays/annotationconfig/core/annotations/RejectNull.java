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

package com.mrivanplays.annotationconfig.core.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Makes loading fail when the option is read as no value, instead of handling it as the
/// [com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings#NULL_READ_HANDLER]
/// setting says. Loading fails with an [IllegalArgumentException] that names the option; with
/// `REPORT_ALL_ERRORS` it is collected like any other option that can't be read.
///
/// ```java
/// @RejectNull
/// private int port = 8080;
/// ```
///
/// A value is read as no value when it is an empty number (`port=` in `.properties`, `port: ''` in
/// YAML) or when the field's serializer returns `null`. An empty string read into a `String` field
/// is the value `""`, which is accepted.
///
/// An option missing from the file is not read, so it is not rejected: it keeps its value, and is
/// written to the file when new options are generated. An explicit `null` (YAML's `port: ~` or bare
/// `port:`, JSON's `"port": null`) is read as a missing option, so it is not rejected either.
///
/// It applies to the fields of a config, `@ConfigObject` sections, the fields of custom data types
/// and record components. A record component with it that is missing from the file keeps its value
/// from the record the field held, as with `USE_DEFAULT_VALUE`, instead of becoming `null` with
/// `SET_NULL`.
///
/// To reject every value read as no value, set `NULL_READ_HANDLER` to
/// [com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption#FAIL].
///
/// @author Ivan Pekov
/// @since 3.2.0
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface RejectNull {}
