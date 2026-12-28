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

import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.Scalars;
import java.lang.reflect.Type;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Which serializer reads and writes a value: the one a [Serializer] where its type is used names
/// (a field, an element type), else the one a [Serializer] on the declaration of its type names, else
/// the one registered for its type, else the default serializer. Combined with `@Polymorphic`, a
/// [Serializer] writes and reads the section of the implementation, see [PolymorphicSerializer].
///
/// @hidden
@NullMarked
public final class Serializers {

    // the @Serializer on the declaration of a type, empty when there is none
    private static final ClassValue<Optional<Serializer>> DECLARED = new ClassValue<>() {
        @Override
        protected Optional<Serializer> computeValue(Class<?> type) {
            return Optional.ofNullable(type.getDeclaredAnnotation(Serializer.class));
        }
    };

    // the serializer the declaration of a type names, empty when it names none. Kept apart from INSTANCES,
    // as it is looked up for every value of a @Polymorphic type: reading the class from the annotation
    // each time, through its proxy, was measurably slower
    private static final ClassValue<Optional<FieldTypeSerializer<Object>>> DECLARED_SERIALIZERS = new ClassValue<>() {
        @Override
        protected Optional<FieldTypeSerializer<Object>> computeValue(Class<?> type) {
            Serializer annotation = declaration(type);
            return annotation == null
                    ? Optional.empty()
                    : Optional.of(named(annotation, () -> "Type " + type.getName()));
        }
    };

    // the instance of each class a @Serializer names; a class that can't be created fails every time
    private static final ClassValue<FieldTypeSerializer<Object>> INSTANCES = new ClassValue<>() {
        @Override
        @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
        protected FieldTypeSerializer<Object> computeValue(Class<?> type) {
            return (FieldTypeSerializer<Object>) ClassInfo.newInstance(type);
        }
    };

    private Serializers() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// The serializer of the field `info`: [FieldInfo#serializer()], else the one registered for its
    /// type, else the default serializer.
    ///
    /// @throws IllegalArgumentException if a [Serializer] that applies can't be created
    static FieldTypeSerializer<Object> of(FieldInfo info) {
        FieldTypeSerializer<Object> own = info.serializer();
        return own != null ? own : registered(info.genericType(), info.kind());
    }

    /// The serializer of the values of the type `type` in a list or other container: the one its declaration
    /// names, else the one registered for it, else the default serializer.
    ///
    /// @throws IllegalArgumentException if the declared serializer can't be created
    public static FieldTypeSerializer<Object> ofValues(Class<?> type) {
        FieldTypeSerializer<Object> declared = declared(type);
        return declared != null
                ? polymorphic(PolymorphicInfo.ofType(type), declared)
                : registered(type, Scalars.kind(type));
    }

    /// The serializer registered for `type`, else the default serializer. Skip the lookup for scalar
    /// classes. A type variable or wildcard can have its own entry even when its raw class is Object.
    ///
    /// @param kind the kind of the class of `type`
    static FieldTypeSerializer<Object> registered(Type type, Scalars.Kind kind) {
        return kind.scalar() && type instanceof Class<?> ? DefaultSerializer.INSTANCE : registered(type);
    }

    /// The serializer registered for `type`, else the default serializer.
    @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
    static FieldTypeSerializer<Object> registered(Type type) {
        return (FieldTypeSerializer<Object>)
                SerializerRegistry.INSTANCE.getSerializer(type).orElse(DefaultSerializer.INSTANCE);
    }

    /// The serializer registered for the elements of the type `type`, else the one registered for its class
    /// (`Foo` for `? extends Foo` and for `Foo<String>`), else the default serializer.
    ///
    /// @param raw the class of `type`
    /// @param kind the kind of `raw`
    static FieldTypeSerializer<Object> registeredForElement(Type type, Class<?> raw, Scalars.Kind kind) {
        FieldTypeSerializer<Object> serializer = registered(type, kind);
        return serializer == DefaultSerializer.INSTANCE && type != raw ? registered(raw, kind) : serializer;
    }

    /// The serializer of an implementation of a `@Polymorphic` type, which writes and reads its section
    /// below the discriminator: the one its declaration names, else the one registered for it, else
    /// `null`.
    ///
    /// @throws IllegalArgumentException if the declared serializer can't be created
    @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
    static @Nullable FieldTypeSerializer<Object> implementation(Class<?> type) {
        FieldTypeSerializer<Object> declared = declared(type);
        return declared != null
                ? declared
                : (FieldTypeSerializer<Object>)
                        SerializerRegistry.INSTANCE.getSerializer(type).orElse(null);
    }

    /// The [Serializer] on the declaration of `type`, `null` if it has none.
    static @Nullable Serializer declaration(Class<?> type) {
        return DECLARED.get(type).orElse(null);
    }

    /// The serializer the declaration of `type` names with [Serializer], `null` if it names none.
    ///
    /// @throws IllegalArgumentException if it can't be created
    static @Nullable FieldTypeSerializer<Object> declared(Class<?> type) {
        return DECLARED_SERIALIZERS.get(type).orElse(null);
    }

    /// The serializer of the elements of the type `type`, a [Serializer] names: the one where their type
    /// is used (in `annotations`, theirs), else the one on its declaration; `null` if neither is there.
    ///
    /// @throws IllegalArgumentException if it can't be created
    static @Nullable FieldTypeSerializer<Object> ofElement(Class<?> type, AnnotationAccessor annotations) {
        Serializer annotation = annotations.getAnnotation(Serializer.class).orElse(null);
        return annotation == null ? declared(type) : named(annotation, () -> "The element type " + type.getName());
    }

    /// `serializer`, writing and reading the sections of the implementations of `polymorphic`, if it is
    /// not `null`.
    static FieldTypeSerializer<Object> polymorphic(
            @Nullable PolymorphicInfo polymorphic, FieldTypeSerializer<Object> serializer) {
        return polymorphic == null ? serializer : new PolymorphicSerializer(polymorphic, serializer);
    }

    /// The serializer a [Serializer] names: one instance per serializer class, created with its empty
    /// constructor on first use.
    ///
    /// @param where says where the annotation is, for the error
    /// @throws IllegalArgumentException if the serializer can't be created
    static FieldTypeSerializer<Object> named(Serializer annotation, Supplier<String> where) {
        try {
            return INSTANCES.get(annotation.value());
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException(
                    where.get() + ": @Serializer(" + annotation.value().getName() + ".class): " + e.getMessage(), e);
        }
    }
}
