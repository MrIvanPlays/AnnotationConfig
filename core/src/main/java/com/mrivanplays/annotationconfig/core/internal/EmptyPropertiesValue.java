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

package com.mrivanplays.annotationconfig.core.internal;

import org.jspecify.annotations.NullMarked;

/// The empty value of a `.properties` file, as `PropertyConfig` reads it.
///
/// `.properties` writes an empty list, set or array as an empty value, so the default serializer
/// reads [#VALUE] into such a field as no elements. Into any other field, a map or a migration it
/// is a normal empty string. Every other `""`, such as `''` in YAML, is read into a list as one
/// element, as in 3.1.0, so the check is by identity: `==`, never `equals`.
///
/// @hidden
@NullMarked
public final class EmptyPropertiesValue {

    /// Its own object: a `""` literal is the interned string that any parser may return.
    @SuppressWarnings("StringOperationCanBeSimplified")
    public static final String VALUE = new String("");

    private EmptyPropertiesValue() {}

    /// Whether `value` is [#VALUE] itself, not just an empty string.
    public static boolean is(Object value) {
        // compared by identity on purpose, see the class documentation
        return value == VALUE;
    }
}
