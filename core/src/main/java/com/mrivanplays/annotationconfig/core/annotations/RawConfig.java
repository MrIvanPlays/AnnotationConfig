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

import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;

/// Annotation which marks a [`field`][Field] a raw config: a field of type [DataObject], which holds the
/// values its config was read from, also those no field reads. In a section, record or custom data type,
/// they are the values of its own section of the file.
///
/// The field is no option: it is never written. A dump sets it to the values it writes, except in a
/// record, whose components can't be set: there it keeps the values the record was created with.
///
/// A config, section, record or custom data type can have one such field. With `FIND_PARENT_FIELDS`,
/// the fields of parent classes count too. More than one, one of another type, or a class whose other fields
/// all have [Ignore] fails when the class is loaded or dumped.
///
/// @since 2.1.0
/// @author Ivan Pekov
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface RawConfig {}
