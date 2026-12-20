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
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
final class AnnotationAccessorImpl implements AnnotationAccessor {

    static final AnnotationAccessorImpl EMPTY = new AnnotationAccessorImpl(Map.of(), null, null);

    private final Map<Class<? extends Annotation>, Annotation> annotations;

    // whose element types element(int) gives; null for none
    @Nullable
    private final AnnotatedType type;

    // what own() returns; null if it is this one
    @Nullable
    private final AnnotationAccessorImpl own;

    // one per element type, then the one for any other index. Found on first use: most accessors are
    // never asked for them
    @Nullable
    private volatile List<AnnotationAccessor> elements;

    private AnnotationAccessorImpl(
            Map<Class<? extends Annotation>, Annotation> annotations,
            @Nullable AnnotatedType type,
            @Nullable AnnotationAccessorImpl own) {
        this.annotations = annotations;
        this.type = type;
        this.own = own;
    }

    AnnotationAccessorImpl(Field field) {
        this(
                byType(Arrays.asList(Objects.requireNonNull(field, "field").getDeclaredAnnotations())),
                field.getAnnotatedType(),
                field.getType().isArray()
                        ? new AnnotationAccessorImpl(
                                byType(TypeUtils.fieldAnnotations(field)), field.getAnnotatedType(), null)
                        : null);
    }

    AnnotationAccessorImpl(Class<?> clazz) {
        this(byType(Arrays.asList(Objects.requireNonNull(clazz, "clazz").getDeclaredAnnotations())), null, null);
    }

    private static Map<Class<? extends Annotation>, Annotation> byType(List<Annotation> annotations) {
        Map<Class<? extends Annotation>, Annotation> byType = HashMap.newHashMap(annotations.size());
        for (Annotation annotation : annotations) {
            byType.put(annotation.annotationType(), annotation);
        }
        return byType;
    }

    /// The accessor of the elements of the type `element`.
    ///
    /// @param inherited the annotations of the value that holds them
    private static AnnotationAccessor ofElement(
            AnnotatedType element, Map<Class<? extends Annotation>, Annotation> inherited) {
        AnnotatedType type = element instanceof AnnotatedWildcardType wildcard ? TypeUtils.bound(wildcard) : element;
        Map<Class<? extends Annotation>, Annotation> own = byType(Arrays.asList(type.getAnnotations()));
        own.putAll(byType(Arrays.asList(element.getAnnotations())));
        if (inherited.isEmpty()) {
            return new AnnotationAccessorImpl(own, type, null);
        }
        Map<Class<? extends Annotation>, Annotation> annotations = new HashMap<>(inherited);
        annotations.putAll(own);
        return new AnnotationAccessorImpl(annotations, type, new AnnotationAccessorImpl(own, type, null));
    }

    private List<AnnotationAccessor> elements() {
        List<AnnotationAccessor> elements = this.elements;
        if (elements == null) {
            elements = this.findElements();
            // two threads may both find them; they are alike, so either will do
            this.elements = elements;
        }
        return elements;
    }

    private List<AnnotationAccessor> findElements() {
        AnnotatedType[] types = this.type == null ? new AnnotatedType[0] : TypeUtils.elementTypes(this.type);
        Map<Class<? extends Annotation>, Annotation> inherited = new HashMap<>(this.annotations);
        // it names the serializer of the whole value
        boolean serializer = inherited.remove(Serializer.class) != null;
        List<AnnotationAccessor> elements = new ArrayList<>(types.length + 1);
        for (AnnotatedType type : types) {
            elements.add(ofElement(type, inherited));
        }
        elements.add(types.length == 0 && !serializer ? this : new AnnotationAccessorImpl(inherited, null, null));
        return List.copyOf(elements);
    }

    @Override
    public AnnotationAccessor element(int index) {
        List<AnnotationAccessor> elements = this.elements();
        return index >= 0 && index < elements.size() ? elements.get(index) : elements.getLast();
    }

    @Override
    public AnnotationAccessor own() {
        return this.own == null ? this : this.own;
    }

    @Override
    public boolean isEmpty() {
        return this.annotations.isEmpty();
    }

    @Override
    public boolean hasAnnotation(Class<? extends Annotation> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return this.annotations.containsKey(annotationClass);
    }

    @Override
    public boolean hasAnnotation(AnnotationType annotationType) {
        return this.hasAnnotation(annotationType.getRawType());
    }

    @Override
    public <T extends Annotation> Optional<T> getAnnotation(Class<T> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return Optional.ofNullable(this.annotations.get(annotationClass)).map(annotationClass::cast);
    }
}
