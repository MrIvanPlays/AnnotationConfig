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

/// Annotation, representing the maximal string length, the maximal number of elements of a
/// collection, map or array, or the maximal int/double/byte/float/short/long value.
///
/// Exactly one member has to be set. Each member defaults to the highest value of its type
/// (`Integer.MAX_VALUE`, `Double.POSITIVE_INFINITY`, ...), which means "not set"; any other value,
/// including `-1`, is a bound.
///
/// Since 3.1.0 it also bounds the elements of lists, maps and arrays when it is put on their
/// element type, at any depth:
///
/// ```java
/// private List<@Max(maxInt = 65535) Integer> ports = List.of(25565);
/// private Map<String, @Max(maxInt = 16) String> names = Map.of("admin", "Ivan");
/// private @Max(maxInt = 10) int[] weights = {1, 2}; // an array's annotation bounds its elements
/// ```
///
/// Since 3.2.0, on a list, set, map or array itself it bounds its number of elements or entries
/// (JSON Schema's `maxItems` / `maxProperties`). On an array that is written after the element
/// type, as Java puts an annotation before it on the elements:
///
/// ```java
/// @Max(maxInt = 5)
/// private List<String> admins = List.of("Ivan"); // at most 5 admins
/// private int @Max(maxInt = 3) [] slots = {1, 2}; // at most 3 slots
/// ```
///
/// @since 2.0.0
/// @author Ivan Pekov
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.TYPE_USE})
public @interface Max {

    /// The maximum `int` value, the maximum length of a string, or the maximum number of elements.
    ///
    /// @return the bound
    int maxInt() default Integer.MAX_VALUE;

    /// The maximum `double` value.
    ///
    /// @return the bound
    double maxDouble() default Double.POSITIVE_INFINITY;

    /// The maximum `byte` value.
    ///
    /// @return the bound
    byte maxByte() default Byte.MAX_VALUE;

    /// The maximum `float` value.
    ///
    /// @return the bound
    float maxFloat() default Float.POSITIVE_INFINITY;

    /// The maximum `short` value.
    ///
    /// @return the bound
    short maxShort() default Short.MAX_VALUE;

    /// The maximum `long` value.
    ///
    /// @return the bound
    long maxLong() default Long.MAX_VALUE;
}
