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

package com.mrivanplays.annotationconfig.core.serialization;

import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Calls AnnotationConfig's default serializer, for use inside a custom serializer for values that
/// need no custom serializer of their own.
///
/// @author Ivan Pekov
/// @since 3.0.0
@NullMarked
public final class SimpleValueSerializer {

    private SimpleValueSerializer() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Deserializes `value` with the default serializer.
    ///
    /// @param value the data to deserialize
    /// @param neededValueType the type to deserialize to
    /// @param annotatedConfig the annotated config the value belongs to, if any
    /// @param <T> the type to deserialize to
    /// @return the deserialized value, or `null`
    /// @see FieldTypeSerializer#deserialize(DataObject, SerializationContext, AnnotationAccessor)
    public static <T> @Nullable T deserialize(
            DataObject value, Class<? extends T> neededValueType, @Nullable Object annotatedConfig) {
        return deserialize(value, neededValueType, annotatedConfig, AnnotationAccessor.EMPTY);
    }

    /// Deserializes `value` with the default serializer.
    ///
    /// @param value the data to deserialize
    /// @param neededValueType the type to deserialize to
    /// @param annotatedConfig the annotated config the value belongs to, if any
    /// @param annotationAccessor the annotations of the value
    /// @param <T> the type to deserialize to
    /// @return the deserialized value, or `null`
    /// @see FieldTypeSerializer#deserialize(DataObject, SerializationContext, AnnotationAccessor)
    /// @since 3.1.0
    @SuppressWarnings("unchecked") // a primitive class can't cast its boxed value
    public static <T> @Nullable T deserialize(
            DataObject value,
            Class<? extends T> neededValueType,
            @Nullable Object annotatedConfig,
            AnnotationAccessor annotationAccessor) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(neededValueType, "neededValueType");
        Objects.requireNonNull(annotationAccessor, "annotationAccessor");
        return (T) SerializerRegistry.INSTANCE
                .getDefaultSerializer()
                .deserialize(
                        value,
                        SerializationContext.of(neededValueType, neededValueType, annotatedConfig),
                        annotationAccessor);
    }

    /// Serializes `value` with the default serializer.
    ///
    /// @param value the value to serialize
    /// @param valueType the type of the value
    /// @param annotatedConfig the annotated config the value belongs to, if any
    /// @param <T> the type of the value
    /// @return the serialized value
    /// @see FieldTypeSerializer#serialize(Object, SerializationContext, AnnotationAccessor)
    public static <T> DataObject serialize(T value, Class<? extends T> valueType, @Nullable Object annotatedConfig) {
        return serialize(value, valueType, annotatedConfig, AnnotationAccessor.EMPTY);
    }

    /// Serializes `value` with the default serializer.
    ///
    /// @param value the value to serialize
    /// @param valueType the type of the value
    /// @param annotatedConfig the annotated config the value belongs to, if any
    /// @param annotationAccessor the annotations of the value
    /// @param <T> the type of the value
    /// @return the serialized value
    /// @see FieldTypeSerializer#serialize(Object, SerializationContext, AnnotationAccessor)
    /// @since 3.1.0
    public static <T> DataObject serialize(
            T value,
            Class<? extends T> valueType,
            @Nullable Object annotatedConfig,
            AnnotationAccessor annotationAccessor) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(valueType, "valueType");
        Objects.requireNonNull(annotationAccessor, "annotationAccessor");
        return SerializerRegistry.INSTANCE
                .getDefaultSerializer()
                .serialize(value, SerializationContext.of(valueType, valueType, annotatedConfig), annotationAccessor);
    }
}
