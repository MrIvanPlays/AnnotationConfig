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
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A `@Polymorphic` value written by the serializer a `@Serializer` names: the discriminator names
/// its implementation, as for any `@Polymorphic` value, and the serializer writes and reads the rest
/// of the section, for the implementation it gets in its context.
///
/// @hidden
@NullMarked
public final class PolymorphicSerializer implements FieldTypeSerializer<Object> {

    private final PolymorphicInfo polymorphic;
    private final FieldTypeSerializer<Object> serializer;

    PolymorphicSerializer(PolymorphicInfo polymorphic, FieldTypeSerializer<Object> serializer) {
        this.polymorphic = polymorphic;
        this.serializer = serializer;
    }

    /// The value's place in the config, for error messages.
    public static String describe(SerializationContext<?> context) {
        return context.getName()
                .map(name -> "the field '" + name + "'")
                .orElseGet(() -> "a value of type " + context.getClassType().getName());
    }

    /// Fails if `data`, read for a value of `polymorphic`, is no section.
    public static void requireSection(PolymorphicInfo polymorphic, DataObject data, SerializationContext<?> context) {
        if (data.isSingleValue()) {
            throw new IllegalArgumentException("Can't read " + describe(context) + " from " + data
                    + ": it is @Polymorphic, so it needs a section with a '" + polymorphic.discriminator()
                    + "' key naming its type");
        }
    }

    /// The implementation `section` holds, of `type`, which the discriminator named: read by
    /// `serializer` from the section without the discriminator. The default serializer gets it too: no
    /// field has its key, and a `@RawConfig` field holds the whole section. `current` is the default only
    /// if it is of `type`.
    public static @Nullable Object read(
            PolymorphicInfo polymorphic,
            FieldTypeSerializer<Object> serializer,
            Map<String, @Nullable Object> section,
            Class<?> type,
            @Nullable Object current,
            @Nullable Object annotatedConfig,
            Settings settings) {
        Map<String, @Nullable Object> body = section;
        if (serializer != SerializerRegistry.INSTANCE.getDefaultSerializer()) {
            body = new LinkedHashMap<>(section);
            body.remove(polymorphic.discriminator());
        }
        return serializer.deserialize(
                new DataObject(body, true),
                SerializationContext.of(
                        current != null && current.getClass() == type ? current : null,
                        type,
                        type,
                        annotatedConfig,
                        settings),
                AnnotationAccessor.EMPTY);
    }

    /// What the serializer adds, with the discriminator as the first of its properties; nothing if it
    /// adds nothing.
    @Override
    public void populateSchema(Map<String, Object> schema) {
        this.serializer.populateSchema(schema);
        if (schema.isEmpty()) {
            return;
        }
        Map<String, Object> names = new LinkedHashMap<>();
        names.put("type", "string");
        names.put("enum", List.copyOf(this.polymorphic.types().keySet()));
        Map<Object, Object> properties = new LinkedHashMap<>();
        properties.put(this.polymorphic.discriminator(), names);
        if (schema.get("properties") instanceof Map<?, ?> described) {
            described.forEach(properties::putIfAbsent);
        }
        schema.put("properties", properties);
    }

    /// The section of `value`, an implementation of the `@Polymorphic` type: the discriminator first, then what
    /// `serializer` writes for it, which must be a section without the discriminator's key.
    ///
    /// @throws IllegalArgumentException if the serializer doesn't write such a section
    @Override
    public DataObject serialize(Object value, SerializationContext<Object> context, AnnotationAccessor annotations) {
        Class<?> type = value.getClass();
        // first, so that a type that is not listed fails before the serializer runs
        final String name = this.polymorphic.nameOf(type, () -> describe(context));
        DataObject written = this.serializer.serialize(
                value,
                SerializationContext.of(
                        context.getName().orElse(null),
                        value,
                        type,
                        type,
                        context.getAnnotatedConfig(),
                        context.getSettings()),
                annotations);
        if (written.isEmpty()) {
            // writes nothing, as the serializer does
            return written;
        }
        String discriminator = this.polymorphic.discriminator();
        if (written.isSingleValue() || written.getAsMap().containsKey(discriminator)) {
            throw new IllegalArgumentException("Can't write " + describe(context) + ": it is @Polymorphic, so "
                    + this.serializer.getClass().getName() + " must write a section without the key '" + discriminator
                    + "', which names its type, but wrote " + written.getAsObject());
        }
        Map<String, @Nullable Object> section = new LinkedHashMap<>();
        section.put(discriminator, name);
        section.putAll(written.getAsMap());
        return new DataObject(section);
    }

    @Override
    public @Nullable Object deserialize(
            DataObject data, SerializationContext<Object> context, AnnotationAccessor annotations) {
        Object current = context.getDefaultValue().orElse(null);
        requireSection(this.polymorphic, data, context);
        Map<String, @Nullable Object> section = data.getAsMap();
        Class<?> type = this.polymorphic.typeOf(section, current, () -> describe(context));
        // as for any @Polymorphic value: an empty section keeps the value the field holds
        return section.isEmpty()
                ? current
                : read(
                        this.polymorphic,
                        this.serializer,
                        section,
                        type,
                        current,
                        context.getAnnotatedConfig(),
                        context.getSettings());
    }
}
