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

package com.mrivanplays.annotationconfig.core.utils;

import org.jspecify.annotations.NullUnmarked;

/// Represents a function, taking 3 inputs and returning a value.
///
/// @param <A> input a
/// @param <B> input b
/// @param <C> input c
/// @param <R> return value
/// @since 3.0.0
/// @author Ivan Pekov
@FunctionalInterface
@NullUnmarked
public interface TriFunction<A, B, C, R> {

    /// Applies this function to the given arguments.
    ///
    /// @param a function argument a
    /// @param b function argument b
    /// @param c function argument c
    /// @return function result
    R apply(A a, B b, C c);
}
