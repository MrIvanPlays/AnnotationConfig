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
