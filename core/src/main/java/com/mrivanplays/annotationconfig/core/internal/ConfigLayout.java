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

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What is written for a config or section class, in order: the classes whose comments head it,
/// the class a config extends before the config's class (see `FIND_PARENT_FIELDS`), and the fields
/// that are options. [ClassInfo] computes it once per combination of settings.
///
/// @param commentedClasses the classes with comments; unmodifiable
/// @param fields the fields to write and read, without `rawConfig`; unmodifiable
/// @param rawConfig the `@RawConfig` field, if there is one: it is no option
///
/// @hidden
@NullMarked
record ConfigLayout(
        List<Class<?>> commentedClasses,
        List<FieldInfo> fields,
        @Nullable FieldInfo rawConfig) {

    /// The comments of [#commentedClasses()], with the registered placeholders applied.
    List<String> classComments() {
        if (this.commentedClasses.size() == 1) {
            return ClassInfo.of(this.commentedClasses.getFirst()).comments();
        }
        List<String> comments = new ArrayList<>();
        for (Class<?> type : this.commentedClasses) {
            comments.addAll(ClassInfo.of(type).comments());
        }
        return comments;
    }
}
