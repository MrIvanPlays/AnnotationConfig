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

package com.mrivanplays.annotationconfig.core.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;

/// Annotation which tells AnnotationConfig that the field it is annotated on should be written as a
/// multiline [String]. This annotation can only be applied on [`Fields`][Field] with type [String].
///
/// (YAML related): Since 3.1.0 the YAML module writes values through SnakeYAML instead of its own
/// writer, i.e. AnnotationConfig does a bit of preprocessing before calling SnakeYAML's dumper.
/// This means that, if double quotes are used to dump multiline strings, SnakeYAML writes them as
/// `"foo \n bar \n baz"`. The string still reads back with its line breaks, but it isn't pretty in
/// the file. For a block, change the marker char to either '|' or '>'. The default is kept for
/// compatibility.
///
/// @since 2.1.0
/// @author Ivan Pekov
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Multiline {

    /// The character to dump which indicates a multiline `String`. AnnotationConfig supports double
    /// quotes, '>' and '|', but if a custom configuration type is used, it may support other
    /// characters.
    ///
    /// @return character indicating multiline string
    char value() default '"';
}
