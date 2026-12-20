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

package com.mrivanplays.annotationconfig.core.utils;

import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A utility class for generic types (`List<String>`) and [annotated types][AnnotatedType]
/// (`List<@Min(minInt = 1) Integer>`): their classes, their element types and the annotations of a
/// field.
///
/// @author Ivan Pekov
/// @since 3.2.0
@NullMarked
public final class TypeUtils {

    private TypeUtils() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// The first upper bound of a wildcard or type variable, which says what can be read from it; `type`
    /// itself for any other type. For `? super T` it is Object. A bound can be a type variable itself.
    private static Type upperBound(Type type) {
        Objects.requireNonNull(type, "type");
        Type bound = type;
        while (true) {
            Type[] bounds;
            if (bound instanceof WildcardType wildcard) {
                bounds = wildcard.getUpperBounds();
            } else if (bound instanceof TypeVariable<?> variable) {
                bounds = variable.getBounds();
            } else {
                return bound;
            }
            bound = bounds.length == 0 ? Object.class : bounds[0];
        }
    }

    /// Returns the class of the specified `type`, which is not always a [Class]: `List` for
    /// `List<String>`, `List[]` for `List<String>[]`, and the first bound of a type variable or of
    /// `? extends T`.
    ///
    /// For `? super T` it is `Object`, as the value can be of any supertype of `T`, unlike [#bound], which
    /// gives `T`.
    ///
    /// @param type the type, e.g. [SerializationContext#getGenericType()]
    /// @return its class, `Object` if it has none
    public static Class<?> rawClass(Type type) {
        return switch (upperBound(type)) {
            case Class<?> clazz -> clazz;
            case ParameterizedType parameterized -> rawClass(parameterized.getRawType());
            case GenericArrayType array ->
                rawClass(array.getGenericComponentType()).arrayType();
            default -> Object.class;
        };
    }

    /// Returns the type argument at `index` of the specified `type`: `E` of a `List<E>` at 0, `V` of a
    /// `Map<K, V>` at 1. [AnnotationAccessor#element(int)] gives its annotations.
    ///
    /// If `type` is a wildcard or type variable, looks in its first upper bound. The argument itself is returned as
    /// declared.
    /// For `List<? extends List<String>>`, index 0 gives `? extends List<String>`. Calling this method
    /// on that wildcard at index 0 gives `String`.
    ///
    /// @param type the type, e.g. [SerializationContext#getGenericType()]
    /// @param index the index of the type argument
    /// @return the type argument; `null` if the type is raw or has no such argument
    public static @Nullable Type typeArgument(Type type, int index) {
        if (upperBound(type) instanceof ParameterizedType parameterized) {
            Type[] arguments = parameterized.getActualTypeArguments();
            return index >= 0 && index < arguments.length ? arguments[index] : null;
        }
        return null;
    }

    /// Returns the component type of an array, keeping its type arguments. For both `List<String>[]`
    /// and `? extends List<String>[]` the component type is `List<String>`. If `type` is a wildcard or
    /// type variable, looks in its first upper bound.
    ///
    /// @param type the type, e.g. [SerializationContext#getGenericType()]
    /// @return the component type, or `null` for a non-array type
    /// @since 3.2.0
    public static @Nullable Type componentType(Type type) {
        return switch (upperBound(type)) {
            case Class<?> clazz -> clazz.getComponentType();
            case GenericArrayType array -> array.getGenericComponentType();
            default -> null;
        };
    }

    /// Returns the element types of the specified `type`: the component type of an array, or the type
    /// arguments of a parameterized type (`List<E>`, `Map<K, V>`).
    ///
    /// @param type the type
    /// @return its element types, empty for any other type
    public static AnnotatedType[] elementTypes(AnnotatedType type) {
        Objects.requireNonNull(type, "type");
        return switch (type) {
            case AnnotatedArrayType array -> new AnnotatedType[] {array.getAnnotatedGenericComponentType()};
            case AnnotatedParameterizedType parameterized -> parameterized.getAnnotatedActualTypeArguments();
            default -> new AnnotatedType[0];
        };
    }

    /// Returns the bound of the specified `wildcard` that says what its values are: the lower bound of
    /// `? super T`, else the upper bound of `? extends T`, which is `Object` for `?`.
    ///
    /// @param wildcard the wildcard
    /// @return its bound
    public static AnnotatedType bound(AnnotatedWildcardType wildcard) {
        Objects.requireNonNull(wildcard, "wildcard");
        AnnotatedType[] lower = wildcard.getAnnotatedLowerBounds();
        return lower.length > 0 ? lower[0] : wildcard.getAnnotatedUpperBounds()[0];
    }

    /// Returns the element type of the innermost array of the specified `type`: `int` for `int[][]`.
    ///
    /// @param type the type
    /// @return the innermost element type; `type` itself if it is no array
    public static AnnotatedType innermostElement(AnnotatedType type) {
        Objects.requireNonNull(type, "type");
        AnnotatedType element = type;
        while (element instanceof AnnotatedArrayType array) {
            element = array.getAnnotatedGenericComponentType();
        }
        return element;
    }

    /// Returns the annotations on the specified [Field] itself: its own, and those Java puts on its type
    /// only. On an array field, one that is also on the innermost element type
    /// (`@Max(maxInt = 10) int[]`) is the elements', so it is left out.
    ///
    /// @param field the field
    /// @return its annotations
    public static List<Annotation> fieldAnnotations(Field field) {
        Objects.requireNonNull(field, "field");
        AnnotatedType type = field.getAnnotatedType();
        AnnotatedType innermost = innermostElement(type);
        List<Annotation> elements = innermost == type ? List.of() : Arrays.asList(innermost.getAnnotations());
        List<Annotation> annotations = new ArrayList<>();
        for (Annotation annotation : field.getDeclaredAnnotations()) {
            if (!elements.contains(annotation)) {
                annotations.add(annotation);
            }
        }
        for (Annotation annotation : type.getAnnotations()) {
            if (!annotations.contains(annotation)) {
                annotations.add(annotation);
            }
        }
        return annotations;
    }
}
