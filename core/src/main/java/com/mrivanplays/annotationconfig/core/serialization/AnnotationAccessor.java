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

package com.mrivanplays.annotationconfig.core.serialization;

import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;

/// Represents an annotation accessor, a controlled manner of accessing (field) annotations.
///
/// @author Ivan Pekov
/// @since 3.0.0
@NullMarked
public sealed interface AnnotationAccessor permits AnnotationAccessorImpl {

    /// Returns an [AnnotationAccessor], which [#getAnnotation(Class)] method will always return
    /// [Optional#empty()].
    AnnotationAccessor EMPTY = AnnotationAccessorImpl.EMPTY;

    /// Creates a new [AnnotationAccessor] from the specified [Field] `field`.
    ///
    /// @param field field to create annotation accessor from
    /// @return annotation accessor
    static AnnotationAccessor createFromField(Field field) {
        return new AnnotationAccessorImpl(field);
    }

    /// Creates a new [AnnotationAccessor] from the specified [Class] `clazz`.
    ///
    /// @param clazz class to create annotation accessor from
    /// @return annotation accessor
    /// @since 3.1.0
    static AnnotationAccessor createFromClass(Class<?> clazz) {
        return new AnnotationAccessorImpl(clazz);
    }

    /// Returns the annotations of the value itself. They differ for the accessor of an
    /// [`element type`][#element(int)], which also holds those of the list, set, array or map, and for that
    /// of an array field, as Java keeps the annotations of an array in two places:
    ///
    /// - `@Max(maxInt = 10) int[] ports` is an annotation of the elements, but Java puts it on the field
    ///   too. This accessor holds it, and the returned one doesn't.
    /// - `int @Max(maxInt = 3) [] ports` is an annotation of the array, but Java keeps it only on the
    ///   field's type. The returned accessor holds it, and this one doesn't.
    ///
    /// An annotation that can't be put on a type, such as `@Comment`, is always the field's, so both
    /// hold it. For any other field, and for a class, this accessor is returned.
    ///
    /// @return the annotations of the value itself
    /// @since 3.2.0
    AnnotationAccessor own();

    /// Returns the annotations of an element type of the field's type, e.g. the `@Min` of
    /// `List<@Min(minInt = 1) Integer>`: what the serializer of the elements gets. Call it again on the
    /// result for the elements of the elements.
    ///
    /// - The index is `0` for the elements of a list, set or array, and `1` for the values of a map
    ///   (`0` for its keys): that of the type argument.
    /// - It also holds the annotations of this accessor that the element type doesn't have, except a
    ///   [Serializer], which names the serializer of the whole value. Its [#own()] holds only those of the
    ///   element type.
    /// - For a wildcard (`List<? extends @Min(minInt = 1) Integer>`), it holds the annotations of its
    ///   bound too.
    ///
    /// @param index the index of the element type
    /// @return the annotations of the element type; for an index without an element type, only those of
    ///   this accessor
    /// @since 3.2.0
    AnnotationAccessor element(int index);

    /// Returns whether this annotation accessor holds no annotations: for [#EMPTY], and for a field or
    /// class without annotations that are kept at runtime. [#getAnnotation(Class)] then always returns
    /// [Optional#empty()].
    ///
    /// Only the annotations of the field or class itself count, not those on the element types of a
    /// field's type (`List<@Min(minInt = 1) Integer>`), which [#element(int)] gives.
    ///
    /// @return true if it holds no annotations, false otherwise
    /// @since 3.2.0
    boolean isEmpty();

    /// Returns whether this annotation accessor holds the specified [Class] `annotationClass`.
    ///
    /// @param annotationClass annotation class, not null
    /// @return true if holds, false otherwise
    /// @since 3.1.0
    boolean hasAnnotation(Class<? extends Annotation> annotationClass);

    /// Returns whether this annotation accessor holds the specified [`annotation
    /// type`][AnnotationType].
    ///
    /// @param annotationType annotation type to check
    /// @return true if holds, false otherwise
    /// @since 3.1.0
    boolean hasAnnotation(AnnotationType annotationType);

    /// Returns an [Optional], which may be fulfilled with the needed [Annotation], nailed to the
    /// specified [Class] `annotationClass`.
    ///
    /// @param annotationClass annotation class
    /// @param <T> annotation type
    /// @return annotation or empty optional
    <T extends Annotation> Optional<T> getAnnotation(Class<T> annotationClass);
}
