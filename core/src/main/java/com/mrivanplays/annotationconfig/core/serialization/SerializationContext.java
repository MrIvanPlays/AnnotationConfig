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

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a serialization context: what is known about the value that's being (de)serialized.
/// AnnotationConfig can not always get the [Field] the value belongs to, so this context holds the
/// information instead.
///
/// @param <T> generic type of information that's being (de)serialized
/// @author Ivan Pekov
/// @since 3.0.0
@NullMarked
public final class SerializationContext<T> {

    // the value of def until ofField's field is read
    private static final Object NOT_READ = new Object();

    @Nullable
    private final String name;
    // the default value (a T), null for none, or NOT_READ
    @Nullable
    private Object def;

    private final Class<?> classType;
    private final Type genericType;

    @Nullable
    private final Object annotatedConfig;

    private final Settings settings;
    // the field the context was created for, null for none; no other fields, so that a context takes
    // as little memory as before ofField: loading creates one per value it reads
    @Nullable
    private final Field field;

    private SerializationContext(
            @Nullable String name,
            @Nullable Object def,
            Class<?> classType,
            Type genericType,
            @Nullable Object annotatedConfig,
            @Nullable Settings settings,
            @Nullable Field field) {
        this.name = name;
        this.def = def;
        this.classType = Objects.requireNonNull(classType, "classType");
        this.genericType = Objects.requireNonNull(genericType, "genericType");
        this.annotatedConfig = annotatedConfig;
        this.settings = Objects.requireNonNullElse(settings, ACDefaultSettings.getDefault());
        this.field = field;
    }

    private static <T> SerializationContext<T> forField(
            Field field, @Nullable Object def, @Nullable Object annotatedConfig, @Nullable Settings settings) {
        return new SerializationContext<>(
                field.getName(), def, field.getType(), field.getGenericType(), annotatedConfig, settings, field);
    }

    /// Creates a new [SerializationContext] from a [Field], reading the field's value in
    /// `annotatedConfig` right away: it is the context's default value. Prefer
    /// [#ofField(Field,Object)] for an accessible field: it reads the value only when
    /// [#getDefaultValue()] is called, so a (de)serializer that doesn't use it never reads the field.
    ///
    /// @param field field to create context from
    /// @param annotatedConfig the object whose field's value is read; `null` for none, then the
    ///   context has no default value
    /// @param <T> type
    /// @return new serialization context, which [#originatesFromField()]
    /// @throws IllegalAccessException if the field is not accessible, see [Field#get(Object)]
    public static <T> SerializationContext<T> fromField(Field field, @Nullable Object annotatedConfig)
            throws IllegalAccessException {
        return fromField(field, annotatedConfig, null);
    }

    /// Creates a new [SerializationContext] from a [Field], reading the field's value in
    /// `annotatedConfig` right away: it is the context's default value. Prefer
    /// [#ofField(Field,Object,Settings)] for an accessible field: it reads the value only when
    /// [#getDefaultValue()] is called, so a (de)serializer that doesn't use it never reads the field.
    ///
    /// @param field field to create context from
    /// @param annotatedConfig the object whose field's value is read; `null` for none, then the
    ///   context has no default value
    /// @param settings used settings
    /// @param <T> type
    /// @return new serialization context, which [#originatesFromField()]
    /// @since 3.1.0
    /// @throws IllegalAccessException if the field is not accessible, see [Field#get(Object)]
    public static <T> SerializationContext<T> fromField(
            Field field, @Nullable Object annotatedConfig, @Nullable Settings settings) throws IllegalAccessException {
        Objects.requireNonNull(field, "field");
        Object def = annotatedConfig != null ? field.get(annotatedConfig) : null;
        return forField(field, def, annotatedConfig, settings);
    }

    /// Creates a new [SerializationContext] from a [Field], whose default value is the field's value
    /// in `annotatedConfig`, read the first time [#getDefaultValue()] is called (and kept), not right
    /// away as [#fromField(Field,Object)] reads it. The field must be accessible (see
    /// [Field#setAccessible(boolean)]): if it isn't, [#getDefaultValue()] throws.
    ///
    /// @param field field to create context from
    /// @param annotatedConfig the object whose field's value is read; `null` for none, then the
    ///   context has no default value
    /// @param <T> type
    /// @return new serialization context, which [#originatesFromField()]
    /// @since 3.1.2
    public static <T> SerializationContext<T> ofField(Field field, @Nullable Object annotatedConfig) {
        return ofField(field, annotatedConfig, null);
    }

    /// Creates a new [SerializationContext] from a [Field], whose default value is the field's value
    /// in `annotatedConfig`, read the first time [#getDefaultValue()] is called (and kept), not right
    /// away as [#fromField(Field,Object,Settings)] reads it. The field must be accessible (see
    /// [Field#setAccessible(boolean)]): if it isn't, [#getDefaultValue()] throws.
    ///
    /// @param field field to create context from
    /// @param annotatedConfig the object whose field's value is read; `null` for none, then the
    ///   context has no default value
    /// @param settings used settings
    /// @param <T> type
    /// @return new serialization context, which [#originatesFromField()]
    /// @since 3.1.2
    public static <T> SerializationContext<T> ofField(
            Field field, @Nullable Object annotatedConfig, @Nullable Settings settings) {
        Objects.requireNonNull(field, "field");
        return forField(field, annotatedConfig != null ? NOT_READ : null, annotatedConfig, settings);
    }

    /// Creates a new [SerializationContext].
    ///
    /// @param classType class type
    /// @param genericType generic class type
    /// @param annotatedConfig the annotated config, if any
    /// @param <T> type
    /// @return new serialization context
    public static <T> SerializationContext<T> of(
            Class<?> classType, Type genericType, @Nullable Object annotatedConfig) {
        return of(null, classType, genericType, annotatedConfig);
    }

    /// Creates a new [SerializationContext].
    ///
    /// @param classType class type
    /// @param genericType generic class type
    /// @param annotatedConfig the annotated config, if any
    /// @param settings used settings
    /// @param <T> type
    /// @return new serialization context
    /// @since 3.1.0
    public static <T> SerializationContext<T> of(
            Class<?> classType, Type genericType, @Nullable Object annotatedConfig, @Nullable Settings settings) {
        return of(null, classType, genericType, annotatedConfig, settings);
    }

    /// Creates a new [SerializationContext].
    ///
    /// @param def default value. can be null
    /// @param classType class type
    /// @param genericType generic class type
    /// @param annotatedConfig the annotated config, if any
    /// @param <T> type
    /// @return new serialization context
    public static <T> SerializationContext<T> of(
            @Nullable T def, Class<?> classType, Type genericType, @Nullable Object annotatedConfig) {
        return of(null, def, classType, genericType, annotatedConfig);
    }

    /// Creates a new [SerializationContext].
    ///
    /// @param def default value. can be null
    /// @param classType class type
    /// @param genericType generic class type
    /// @param annotatedConfig the annotated config, if any
    /// @param settings used settings
    /// @param <T> type
    /// @return new serialization context
    /// @since 3.1.0
    public static <T> SerializationContext<T> of(
            @Nullable T def,
            Class<?> classType,
            Type genericType,
            @Nullable Object annotatedConfig,
            @Nullable Settings settings) {
        return of(null, def, classType, genericType, annotatedConfig, settings);
    }

    /// Creates a new [SerializationContext].
    ///
    /// @param name name of field. can be null
    /// @param def default value. can be null
    /// @param classType class type
    /// @param genericType generic class type
    /// @param annotatedConfig the annotated config, if any
    /// @param <T> type
    /// @return new serialization context
    public static <T> SerializationContext<T> of(
            @Nullable String name,
            @Nullable T def,
            Class<?> classType,
            Type genericType,
            @Nullable Object annotatedConfig) {
        return of(name, def, classType, genericType, annotatedConfig, null);
    }

    /// Creates a new [SerializationContext].
    ///
    /// @param name name of field. can be null
    /// @param def default value. can be null
    /// @param classType class type
    /// @param genericType generic class type
    /// @param annotatedConfig the annotated config, if any
    /// @param settings used settings
    /// @param <T> type
    /// @return new serialization context
    /// @since 3.1.0
    public static <T> SerializationContext<T> of(
            @Nullable String name,
            @Nullable T def,
            Class<?> classType,
            Type genericType,
            @Nullable Object annotatedConfig,
            @Nullable Settings settings) {
        return new SerializationContext<>(name, def, classType, genericType, annotatedConfig, settings, null);
    }

    /// Returns an [Optional] which may or may not be fulfilled with a name. In most of the cases,
    /// this is a field name.
    ///
    /// @return name or empty optional
    public Optional<String> getName() {
        return Optional.ofNullable(name);
    }

    /// Returns an [Optional] which may or may not be fulfilled with a default value, usually the
    /// current value of the field.
    ///
    /// @return default value or empty optional
    /// @throws IllegalStateException if the context was created by [#ofField(Field,Object,Settings)]
    ///   and its field is not accessible
    @SuppressWarnings("unchecked") // def is a T once it is read
    public Optional<T> getDefaultValue() {
        Object value = this.def;
        if (value == NOT_READ) {
            // NOT_READ only with a field and an annotated config, see ofField
            Field field = Objects.requireNonNull(this.field, "field");
            try {
                value = field.get(this.annotatedConfig);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(
                        "Field '"
                                + field.getName()
                                + "' of "
                                + field.getDeclaringClass().getName()
                                + " is not accessible",
                        e);
            }
            // two threads sharing the context may both read it; they read the same value
            this.def = value;
        }
        return Optional.ofNullable((T) value);
    }

    /// Returns the [Class] type of the (de)serialized object.
    ///
    /// @return class type
    public Class<?> getClassType() {
        return classType;
    }

    /// Returns the generic [Type] of the (de)serialized object.
    ///
    /// @return generic type
    public Type getGenericType() {
        return genericType;
    }

    /// Returns the annotated config this context originated from. Will always return `null` if this
    /// context originated from a record-type class.
    ///
    /// @return annotated config
    @Nullable
    public Object getAnnotatedConfig() {
        return annotatedConfig;
    }

    /// Returns the used [`settings`][Settings] for serializing/deserializing.
    ///
    /// @return used settings
    /// @since 3.1.0
    public Settings getSettings() {
        return this.settings;
    }

    /// Whether this context was created for a [Field], by [#fromField(Field,Object,Settings)] or
    /// [#ofField(Field,Object,Settings)]. Its default value is then the field's value: when
    /// [#getDefaultValue()] is empty, the field holds `null` (or there was no object to read it of).
    ///
    /// @return whether the context was created for a field
    /// @since 3.1.2
    public boolean originatesFromField() {
        return this.field != null;
    }
}
