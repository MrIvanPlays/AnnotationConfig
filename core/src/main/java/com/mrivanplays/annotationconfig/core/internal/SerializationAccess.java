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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.lang.reflect.Field;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What this package may do with the `serialization` package that is not its API: package-private
/// methods of [DataObject] and the default serializer, which [DataObject] hands over in its static
/// initializer.
///
/// @hidden
@NullMarked
public final class SerializationAccess {

    /// What [Access#readScalar(Object,Class)] returns for a value it doesn't read.
    public static final Object NOT_SCALAR = new Object();

    private static final AtomicReference<@Nullable Access> ACCESS = new AtomicReference<>();

    private SerializationAccess() {}

    /// The package-private methods, implemented in the `serialization` package.
    public interface Access {

        /// See [SerializationAccess#writtenForm(DataObject)].
        @Nullable
        Object writtenForm(DataObject data);

        /// See [SerializationAccess#readScalar(Object,Class)].
        @Nullable
        Object readScalar(@Nullable Object raw, Class<?> type);

        /// See [SerializationAccess#withElements(AnnotationAccessor,SerializerNode)].
        AnnotationAccessor withElements(AnnotationAccessor annotations, SerializerNode elements);

        /// See [SerializationAccess#own(AnnotationAccessor)].
        AnnotationAccessor own(AnnotationAccessor annotations);

        /// See [SerializationAccess#contextForField(Field,Object,Object,Settings)].
        <T> SerializationContext<T> contextForField(
                Field field, @Nullable Object def, @Nullable Object annotatedConfig, @Nullable Settings settings);
    }

    /// Called once, by [DataObject] itself.
    ///
    /// @throws IllegalStateException if it was called before
    public static void init(Access access) {
        Objects.requireNonNull(access, "access");
        if (!ACCESS.compareAndSet(null, access)) {
            throw new IllegalStateException("Already initialized");
        }
    }

    private static Access access() {
        Access access = ACCESS.get();
        if (access != null) {
            return access;
        }
        // DataObject hands it over when it is initialized, which may not have happened yet. Done here
        // and not in a static initializer of this class: two threads initializing the two classes in
        // opposite orders would wait for each other forever
        try {
            Class.forName(DataObject.class.getName(), true, DataObject.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        return Objects.requireNonNull(ACCESS.get(), "DataObject did not initialize the access");
    }

    /// What a writer gets of `data`, which the default serializer returned: its value, or its map,
    /// without a copy where the default serializer made the map. `data` must not be used afterwards.
    public static @Nullable Object writtenForm(DataObject data) {
        return access().writtenForm(data);
    }

    /// What the default serializer reads from `raw` for a field of `type`, if it reads it as a
    /// scalar: `raw` is not a map, and `type` is a scalar type (other than an enum) or a supertype of
    /// one. [#NOT_SCALAR] otherwise, then the value is read through the default serializer's
    /// `deserialize`. Reading a scalar this way skips the data object and the context that
    /// `deserialize` takes, and gives the same value or failure.
    public static @Nullable Object readScalar(@Nullable Object raw, Class<?> type) {
        return access().readScalar(raw, type);
    }

    /// `annotations`, the annotations of a field, carrying `elements`, the `@Serializer`s on the
    /// element types of its type, to the default serializer, which reads and writes the elements.
    public static AnnotationAccessor withElements(AnnotationAccessor annotations, SerializerNode elements) {
        return access().withElements(annotations, elements);
    }

    /// `annotations`, for an array field only those of the array itself, without its elements', as its
    /// values are checked. Comment placeholders use these; serializers get all of them.
    public static AnnotationAccessor own(AnnotationAccessor annotations) {
        return access().own(annotations);
    }

    /// A context for `field` whose default value is `def`, as it is (not read from the field), and
    /// which [SerializationContext#originatesFromField()]: for a value of the field that has
    /// already been read.
    public static <T> SerializationContext<T> contextForField(
            Field field, @Nullable Object def, @Nullable Object annotatedConfig, @Nullable Settings settings) {
        return access().contextForField(field, def, annotatedConfig, settings);
    }
}
