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

import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.List;
import org.jspecify.annotations.NullMarked;

/// Represents a helper of capturing types of [`Lists`][List] or other generics for ease of
/// registration in [SerializerRegistry].
///
/// ```java
/// Type type = new TypeToken<List<String>>() {}.getType();
/// ```
///
/// @param <T> type to capture
/// @author Ivan Pekov
/// @since 2.1.1
@NullMarked
@SuppressWarnings("unused") // T is read from the class that extends it
public abstract class TypeToken<T> {

    private final Type type;

    /// Captures the type argument of the subclass.
    ///
    /// @throws IllegalStateException if the subclass doesn't give a type argument
    public TypeToken() {
        if (!(getClass().getGenericSuperclass() instanceof ParameterizedType superclass)) {
            throw new IllegalStateException("TypeToken must be created with a type argument: new TypeToken<Foo>() {}");
        }
        this.type = superclass.getActualTypeArguments()[0];
    }

    /// Returns the captured generic type.
    ///
    /// @return generic type
    public Type getType() {
        return type;
    }
}
