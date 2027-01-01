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

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Leaves the default of the option out of the JSON Schema [ConfigResolver#schema(Object)] generates. Use it for a
/// value that shouldn't be in a shared schema, such as a password, or that differs each time, such as a random id.
///
/// ```java
/// @SkipSchemaDefault
/// private String token = generateToken();
/// ```
///
/// The rest of the option is still described, and the option is loaded and dumped as without the annotation.
///
/// It applies to the fields of a config, `@ConfigObject` sections, the fields of custom data types and record
/// components. On a section, a record or a custom data type, nothing in it gets a default. A list, set, array or map
/// whose elements have a field with this annotation gets no default either, as its default would hold that field's
/// value.
///
/// What a serializer's or an annotation rule's `populateSchema` adds is not changed.
///
/// @author Ivan Pekov
/// @since 3.2.0
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface SkipSchemaDefault {}
