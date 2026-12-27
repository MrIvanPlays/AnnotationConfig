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

package com.mrivanplays.annotationconfig.yaml;

import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a section object list serializer.
///
/// @param <T> section object list object type
/// @author Ivan Pekov
/// @since 2.1.1
/// @see SectionObjectList
@NullMarked
public final class SectionObjectListSerializer<T> implements FieldTypeSerializer<SectionObjectList<T>> {

    /// {@inheritDoc}
    @Override
    public SectionObjectList<T> deserialize(
            DataObject data, SerializationContext<SectionObjectList<T>> context, AnnotationAccessor annotations) {
        SectionObjectList<T> def = context.getDefaultValue()
                .orElseThrow(() ->
                        new IllegalArgumentException("Illegal field to deserialize: null default SectionObjectList"));
        Object single = data.getAsObject();
        // an empty string is no objects, as for any map
        if (single != null && !single.equals("")) {
            throw new IllegalArgumentException("Can't read " + single + " as a SectionObjectList: it needs a section");
        }
        // a copy of the read maps, so they can be read without being copied again
        Map<String, @Nullable Object> map = data.getAsMap();
        Map<String, T> deserialized = new LinkedHashMap<>();
        FieldTypeSerializer<Object> serializer = serializerFor(def.getObjectsType());
        for (Map.Entry<String, @Nullable Object> entry : map.entrySet()) {
            if (!(entry.getValue() instanceof Map)) {
                throw new IllegalArgumentException("Invalid SectionObjectList: " + data);
            }
            Object obj = serializer.deserialize(
                    new DataObject(entry.getValue(), true),
                    SerializationContext.of(
                            null,
                            def.get(entry.getKey()),
                            def.getObjectsType(),
                            def.getObjectsType(),
                            def.getObjectsType().isRecord() ? null : context.getAnnotatedConfig(),
                            context.getSettings()),
                    AnnotationAccessor.EMPTY);
            if (obj != null) {
                deserialized.put(entry.getKey(), def.getObjectsType().cast(obj));
            }
        }
        return new SectionObjectList<>(def.getObjectsType(), deserialized);
    }

    /// {@inheritDoc}
    @Override
    public DataObject serialize(
            SectionObjectList<T> value,
            SerializationContext<SectionObjectList<T>> context,
            AnnotationAccessor annotations) {
        DataObject ret = new DataObject();
        if (value.isEmpty()) {
            return ret;
        }
        FieldTypeSerializer<Object> serializer = serializerFor(value.getObjectsType());
        for (Map.Entry<String, T> entry : value) {
            T object = value.getObjectsType().cast(entry.getValue());
            DataObject serialized = serializer.serialize(
                    object,
                    SerializationContext.of(
                            object,
                            value.getObjectsType(),
                            value.getObjectsType(),
                            context.getAnnotatedConfig(),
                            context.getSettings()),
                    AnnotationAccessor.EMPTY);
            Objects.requireNonNull(
                    serialized, "Expected DataObject, got null ; SectionObjectList key: " + entry.getKey());
            ret.putAll(entry.getKey(), serialized);
        }
        return ret;
    }

    /// Describes the list as a section that holds a section for each object. What the objects hold is
    /// not described, as their type is known only from the list.
    ///
    /// @since 3.2.0
    @Override
    public void populateSchema(Map<String, Object> schema) {
        schema.put("type", "object");
        schema.put("additionalProperties", Map.of("type", "object"));
    }

    /// The serializer registered for `type`, else the default serializer.
    @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
    private static FieldTypeSerializer<Object> serializerFor(Class<?> type) {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        return (FieldTypeSerializer<Object>) registry.getSerializer(type).orElse(registry.getDefaultSerializer());
    }
}
