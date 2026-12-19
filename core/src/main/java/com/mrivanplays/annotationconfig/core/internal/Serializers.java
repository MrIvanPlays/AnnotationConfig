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
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.lang.reflect.Type;
import java.util.Optional;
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
    private static final ClassValue<Optional<Lazy>> DECLARED = new ClassValue<>() {
        @Override
        protected Optional<Lazy> computeValue(Class<?> type) {
            Serializer annotation = type.getDeclaredAnnotation(Serializer.class);
            return annotation == null
                    ? Optional.empty()
                    : Optional.of(new Lazy(annotation.value(), "Type " + type.getName()));
        }
    };

    private Serializers() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// The serializer of the field `info`: [FieldInfo#serializer()], else the one registered for its
    /// type, else the default serializer.
    ///
    /// @throws IllegalArgumentException if a [Serializer] that applies can't be created
    public static FieldTypeSerializer<Object> of(FieldInfo info) {
        FieldTypeSerializer<Object> own = info.serializer();
        return own != null ? own : registered(info.genericType());
    }

    /// The serializer registered for `type`, else the default serializer.
    @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
    public static FieldTypeSerializer<Object> registered(Type type) {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        return (FieldTypeSerializer<Object>) registry.getSerializer(type).orElse(registry.getDefaultSerializer());
    }

    /// The serializer of an implementation of a `@Polymorphic` type, which writes and reads its section
    /// below the discriminator: the one its declaration names, else the one registered for it, else
    /// `null`.
    ///
    /// @throws IllegalArgumentException if the declared serializer can't be created
    @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
    public static @Nullable FieldTypeSerializer<Object> implementation(Class<?> type) {
        FieldTypeSerializer<Object> declared = declared(type);
        return declared != null
                ? declared
                : (FieldTypeSerializer<Object>)
                        SerializerRegistry.INSTANCE.getSerializer(type).orElse(null);
    }

    /// The [Serializer] on the declaration of `type`, `null` if it has none.
    static @Nullable Lazy declaration(Class<?> type) {
        return DECLARED.get(type).orElse(null);
    }

    /// The serializer the declaration of `type` names with [Serializer], `null` if it names none.
    ///
    /// @throws IllegalArgumentException if it can't be created
    public static @Nullable FieldTypeSerializer<Object> declared(Class<?> type) {
        Lazy lazy = declaration(type);
        return lazy == null ? null : lazy.get();
    }

    /// `serializer`, writing and reading the sections of the implementations of `polymorphic`, if it is
    /// not `null`.
    public static FieldTypeSerializer<Object> polymorphic(
            @Nullable PolymorphicInfo polymorphic, FieldTypeSerializer<Object> serializer) {
        return polymorphic == null ? serializer : new PolymorphicSerializer(polymorphic, serializer);
    }

    /// The serializer a [Serializer] names, created with its empty constructor on first use, so that
    /// an invalid one fails only where it is used, not where the class that holds it is read.
    public static final class Lazy {

        private final Class<? extends FieldTypeSerializer<?>> type;
        private final String where;

        @Nullable
        private volatile FieldTypeSerializer<Object> serializer;

        Lazy(Class<? extends FieldTypeSerializer<?>> type, String where) {
            this.type = type;
            this.where = where;
        }

        /// The serializer, created on first use.
        ///
        /// @throws IllegalArgumentException if the serializer can't be created
        public FieldTypeSerializer<Object> get() {
            FieldTypeSerializer<Object> serializer = this.serializer;
            return serializer != null ? serializer : this.initialize();
        }

        // A first dump and schema generation can race. Both must see the same serializer.
        @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
        private synchronized FieldTypeSerializer<Object> initialize() {
            FieldTypeSerializer<Object> serializer = this.serializer;
            if (serializer == null) {
                Class<? extends FieldTypeSerializer<?>> type = this.type;
                try {
                    serializer = (FieldTypeSerializer<Object>) ClassInfo.newInstance(type);
                } catch (IllegalStateException e) {
                    throw new IllegalArgumentException(
                            this.where + ": @Serializer(" + type.getName() + ".class): " + e.getMessage(), e);
                }
                this.serializer = serializer;
            }
            return serializer;
        }
    }
}
