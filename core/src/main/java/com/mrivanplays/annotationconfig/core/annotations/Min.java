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

/// Annotation, representing a minimal string length, a minimal number of elements of a collection,
/// map or array, or a minimal int/double/byte/float/short/long value.
///
/// Exactly one member has to be set. Each member defaults to the lowest value of its type (
/// `Integer.MIN_VALUE`, `Double.NEGATIVE_INFINITY`, ...), which means "not set"; any other value,
/// including `-1`, is a bound.
///
/// Since 3.1.0 it also bounds the elements of lists, maps and arrays when it is put on their
/// element type, at any depth:
///
/// ```java
/// private List<@Min(minInt = 1) Integer> ports = List.of(25565);
/// private Map<String, @Min(minInt = 3) String> names = Map.of("admin", "Ivan");
/// private @Min(minInt = 0) int[] weights = {1, 2}; // an array's annotation bounds its elements
/// ```
///
/// Since 3.2.0, on a list, set, map or array itself it bounds its number of elements or entries
/// (JSON Schema's `minItems` / `minProperties`). On an array that is written after the element
/// type, as Java puts an annotation before it on the elements:
///
/// ```java
/// @Min(minInt = 1)
/// private List<String> admins = List.of("Ivan"); // at least one admin
/// private int @Min(minInt = 2) [] slots = {1, 2}; // at least 2 slots
/// ```
///
/// @since 2.0.0
/// @author Ivan Pekov
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.TYPE_USE})
public @interface Min {

    /// The minimum `int` value, the minimum length of a string, or the minimum number of elements.
    ///
    /// @return the bound
    int minInt() default Integer.MIN_VALUE;

    /// The minimum `double` value.
    ///
    /// @return the bound
    double minDouble() default Double.NEGATIVE_INFINITY;

    /// The minimum `byte` value.
    ///
    /// @return the bound
    byte minByte() default Byte.MIN_VALUE;

    /// The minimum `float` value.
    ///
    /// @return the bound
    float minFloat() default Float.NEGATIVE_INFINITY;

    /// The minimum `short` value.
    ///
    /// @return the bound
    short minShort() default Short.MIN_VALUE;

    /// The minimum `long` value.
    ///
    /// @return the bound
    long minLong() default Long.MIN_VALUE;
}
