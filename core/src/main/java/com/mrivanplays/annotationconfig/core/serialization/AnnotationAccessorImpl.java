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

import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.internal.SerializerNode;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
final class AnnotationAccessorImpl implements AnnotationAccessor {

    static final AnnotationAccessorImpl EMPTY = new AnnotationAccessorImpl(_ -> null, true, null);

    private final Function<Class<? extends Annotation>, @Nullable Annotation> getAnnotationFunc;

    private final boolean empty;

    @Nullable
    private final SerializerNode elements;

    private AnnotationAccessorImpl(
            Function<Class<? extends Annotation>, @Nullable Annotation> getAnnotationFunc,
            boolean empty,
            @Nullable SerializerNode elements) {
        this.getAnnotationFunc = getAnnotationFunc;
        this.empty = empty;
        this.elements = elements;
    }

    AnnotationAccessorImpl(Field field) {
        this(
                Objects.requireNonNull(field, "field")::getDeclaredAnnotation,
                field.getDeclaredAnnotations().length == 0,
                null);
    }

    AnnotationAccessorImpl(Class<?> clazz) {
        this(
                Objects.requireNonNull(clazz, "clazz")::getDeclaredAnnotation,
                clazz.getDeclaredAnnotations().length == 0,
                null);
    }

    /// An accessor that holds only `annotation`.
    static AnnotationAccessorImpl only(Annotation annotation) {
        Class<? extends Annotation> type = annotation.annotationType();
        return new AnnotationAccessorImpl(requested -> requested == type ? annotation : null, false, null);
    }

    /// These annotations, with `elements`, the tree of the Serializers on the element types of the
    /// value they are passed with; `null` for none.
    static AnnotationAccessor withElements(AnnotationAccessor annotations, @Nullable SerializerNode elements) {
        AnnotationAccessorImpl impl = (AnnotationAccessorImpl) annotations;
        return impl.elements == elements
                ? impl
                : new AnnotationAccessorImpl(impl.getAnnotationFunc, impl.empty, elements);
    }

    /// The tree of the Serializers on the type of the value `annotations` are passed with, `null` if
    /// it has none.
    static @Nullable SerializerNode node(AnnotationAccessor annotations) {
        return ((AnnotationAccessorImpl) annotations).elements;
    }

    /// The tree of the element type `index` of the value `annotations` are passed with: `0` for the
    /// elements of a list, set or array, `1` for the values of a map. `null` if it has no Serializer.
    static @Nullable SerializerNode element(AnnotationAccessor annotations, int index) {
        SerializerNode node = node(annotations);
        return node == null ? null : node.element(index);
    }

    @Override
    public boolean isEmpty() {
        return this.empty;
    }

    @Override
    public boolean hasAnnotation(Class<? extends Annotation> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return !this.empty && this.getAnnotationFunc.apply(annotationClass) != null;
    }

    @Override
    public boolean hasAnnotation(AnnotationType annotationType) {
        return this.hasAnnotation(annotationType.getRawType());
    }

    @Override
    public <T extends Annotation> Optional<T> getAnnotation(Class<T> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        if (this.empty) {
            return Optional.empty();
        }
        return Optional.ofNullable(this.getAnnotationFunc.apply(annotationClass))
                .map(annotationClass::cast);
    }
}
