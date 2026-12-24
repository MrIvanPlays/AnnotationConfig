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

import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import com.mrivanplays.annotationconfig.core.utils.Scalars;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What AnnotationConfig needs to know about a field, read once per field by [ClassInfo] instead of
/// on every dump and load: its key, annotations, types and comments.
///
/// @hidden
@NullMarked
final class FieldInfo {

    private static final String INACCESSIBLE = "A field became inaccessible";

    private final Field field;
    private final String key;
    private final Type genericType;
    private final Scalars.Kind kind;
    private final boolean ignored;
    private final boolean section;
    private final boolean configObject;

    @Nullable
    private final Polymorphic polymorphic;

    private final boolean rawConfig;
    private final boolean isStatic;

    @Nullable
    private final Multiline multiline;

    private final AnnotationAccessor accessor;
    private final boolean elementSerializers;
    // without placeholders: the placeholders that are registered can change between dumps
    private final List<String> comments;
    private final @Nullable Serializer serializer;
    // whether serializer is on the field, not on the declaration of its type
    private final boolean ownAnnotation;
    private final boolean serializedSection;
    private final boolean recordSection;
    private final boolean rejectNull;
    private final @Nullable DeprecatedOption deprecation;
    private final boolean skipSchemaDefault;

    @Nullable
    private volatile PolymorphicInfo polymorphicInfo;

    @Nullable
    private volatile FieldTypeSerializer<Object> ownSerializer;

    private volatile FieldValidation.@Nullable Node checks;
    private final boolean accessible;

    FieldInfo(Field field) {
        this.field = field;
        this.key = AnnotationUtils.getKey(field);
        this.genericType = field.getGenericType();
        this.ignored = AnnotationUtils.isIgnored(field);
        Class<?> type = field.getType();
        this.kind = Scalars.kind(type);
        AnnotatedType annotatedType = field.getAnnotatedType();
        Polymorphic fieldPolymorphic = field.getDeclaredAnnotation(Polymorphic.class);
        Polymorphic polymorphic = holdsElements(type)
                ? null
                : fieldPolymorphic != null ? fieldPolymorphic : type.getDeclaredAnnotation(Polymorphic.class);
        Serializer serializer = ownSerializer(field, annotatedType);
        this.ownAnnotation = serializer != null;
        this.serializer = serializer != null ? serializer : Serializers.declaration(type);
        // with @Polymorphic, a serializer writes the section of the implementation, see
        // PolymorphicSerializer
        this.polymorphic = polymorphic;
        // a field with a serializer is one value, written by it, also a @ConfigObject's section
        this.section = AnnotationUtils.isConfigObject(field) || polymorphic != null;
        this.serializedSection = this.serializer != null && AnnotationUtils.isConfigObject(field);
        this.configObject = this.serializer == null && this.section;
        this.recordSection = this.configObject && type.isRecord();
        this.rawConfig = AnnotationUtils.isRawConfigAccess(field);
        this.isStatic = Modifier.isStatic(field.getModifiers());
        this.multiline = field.getDeclaredAnnotation(Multiline.class);
        this.accessor = AnnotationAccessor.createFromField(field);
        this.elementSerializers = hasElementSerializer(annotatedType);
        this.comments = List.copyOf(AnnotationUtils.getComments(this.accessor, false));
        // an inaccessible field fails with the reason in ensureAccessible(), when it is used
        this.accessible = field.trySetAccessible();
        this.rejectNull = AnnotationUtils.rejectsNull(field);
        this.deprecation = field.getDeclaredAnnotation(DeprecatedOption.class);
        this.skipSchemaDefault = AnnotationUtils.skipsSchemaDefault(field);
    }

    /// The field's own [Serializer]: on its type (`@Serializer(...) Foo foo`, where Java puts it on
    /// both the field and its type), else on the field alone, where Java can't put it on the type
    /// (`@Serializer(...) Map.Entry<...> entry`). On an array field, Java puts `@Serializer(...)
    /// Foo[]` on the element type, so there it is the elements', not the field's.
    private static @Nullable Serializer ownSerializer(Field field, AnnotatedType type) {
        Serializer serializer = type.getAnnotation(Serializer.class);
        if (serializer != null) {
            return serializer;
        }
        serializer = field.getDeclaredAnnotation(Serializer.class);
        if (serializer == null) {
            return null;
        }
        AnnotatedType element = TypeUtils.innermostElement(type);
        return element != type && serializer.equals(element.getAnnotation(Serializer.class)) ? null : serializer;
    }

    /// Whether a field of `type` holds elements that its `@Polymorphic` applies to: a list, set or
    /// array.
    static boolean holdsElements(Class<?> type) {
        return type.isArray() || List.class.isAssignableFrom(type) || Set.class.isAssignableFrom(type);
    }

    /// Whether an element type of `type` has a [Serializer], at any depth.
    private static boolean hasElementSerializer(AnnotatedType type) {
        for (AnnotatedType element : TypeUtils.elementTypes(type)) {
            AnnotatedType bound =
                    element instanceof AnnotatedWildcardType wildcard ? TypeUtils.bound(wildcard) : element;
            if (element.isAnnotationPresent(Serializer.class)
                    || bound.isAnnotationPresent(Serializer.class)
                    || hasElementSerializer(bound)) {
                return true;
            }
        }
        return false;
    }

    /// Whether an element type of the field's type has a [Serializer], at any depth.
    boolean elementSerializers() {
        return this.elementSerializers;
    }

    private String describe() {
        return "Field '" + this.field.getName() + "' of "
                + this.field.getDeclaringClass().getName();
    }

    /// An error naming this field, for `reason`.
    IllegalArgumentException invalid(String reason, @Nullable Throwable cause) {
        return new IllegalArgumentException(this.describe() + ": " + reason, cause);
    }

    /// `comments` with the registered placeholders applied, for a field or class with the annotations of
    /// `accessor`.
    static List<String> applyPlaceholders(List<String> comments, AnnotationAccessor accessor) {
        return comments.isEmpty() || !CommentPlaceholderRegistry.INSTANCE.hasPlaceholders()
                ? comments
                : CommentPlaceholderRegistry.INSTANCE.applyPlaceholders(comments, accessor);
    }

    /// The rules the field's values are checked against, on the field and its element types, as
    /// [AnnotationRules] holds them now: found again only after a rule was registered or
    /// unregistered.
    FieldValidation.Node checks() {
        int version = FieldValidation.rulesVersion();
        FieldValidation.Node checks = this.checks;
        if (checks == null || checks.version != version) {
            checks = FieldValidation.Node.of(this.field, version);
            // two threads may both find them; the results are equal
            this.checks = checks;
        }
        return checks;
    }

    Field field() {
        return this.field;
    }

    String name() {
        return this.field.getName();
    }

    String key() {
        return this.key;
    }

    Class<?> type() {
        return this.field.getType();
    }

    Type genericType() {
        return this.genericType;
    }

    /// The kind of the field's type, for reading and writing a scalar without looking it up.
    Scalars.Kind kind() {
        return this.kind;
    }

    boolean ignored() {
        return this.ignored;
    }

    /// The field's `@DeprecatedOption`; `null` if it isn't deprecated.
    @Nullable
    DeprecatedOption deprecation() {
        return this.deprecation;
    }

    /// Whether the field of a config is a section: a `@ConfigObject` or a `@Polymorphic` value, also
    /// one that a serializer reads and writes as one value.
    boolean section() {
        return this.section;
    }

    /// Whether the field is a section, read and written field by field: a `@ConfigObject` or a
    /// `@Polymorphic` value without a serializer. A record's registered serializer is looked up on
    /// every call, as the registry can change at runtime; with one, the record is one value.
    boolean configObject() {
        return this.configObject
                && !(this.recordSection
                        && SerializerRegistry.INSTANCE
                                .getSerializer(this.genericType)
                                .isPresent());
    }

    /// The implementations the field's value can have, if it is a `@Polymorphic` section: the
    /// annotation is on the field, or on the declaration of its type.
    ///
    /// @throws IllegalArgumentException if the annotation is invalid
    @Nullable
    PolymorphicInfo polymorphic() {
        Polymorphic annotation = this.polymorphic;
        if (annotation == null) {
            return null;
        }
        PolymorphicInfo info = this.polymorphicInfo;
        if (info == null) {
            try {
                info = PolymorphicInfo.of(annotation, this.field.getType());
            } catch (IllegalArgumentException e) {
                throw this.invalid(e.getMessage(), e);
            }
            // two threads may both compute it; the results are equal
            this.polymorphicInfo = info;
        }
        return info;
    }

    boolean rawConfig() {
        return this.rawConfig;
    }

    boolean isStatic() {
        return this.isStatic;
    }

    @Nullable
    Multiline multiline() {
        return this.multiline;
    }

    AnnotationAccessor accessor() {
        return this.accessor;
    }

    /// Whether the field has `@RejectNull`.
    boolean rejectsNull() {
        return this.rejectNull;
    }

    /// Whether the field has `@SkipSchemaDefault`
    boolean skipSchemaDefault() {
        return this.skipSchemaDefault;
    }

    /// The comments with the registered placeholders applied; for a `@ConfigObject` written by its
    /// `@Serializer` without comments of its own, the comments of its type, as a section takes them.
    List<String> comments() {
        return this.serializedSection && this.comments.isEmpty()
                ? ClassInfo.of(this.field.getType()).comments()
                : applyPlaceholders(this.comments, this.accessor);
    }

    /// Whether the field can be read and set.
    boolean accessible() {
        return this.accessible;
    }

    /// Makes the field accessible, throwing the reason if it can't be.
    Field ensureAccessible() {
        if (!this.accessible) {
            this.field.setAccessible(true);
        }
        return this.field;
    }

    /// The value of the field in `target`.
    @Nullable
    Object get(Object target) {
        try {
            return this.ensureAccessible().get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
    }

    void set(Object target, @Nullable Object value) {
        try {
            this.ensureAccessible().set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
    }

    /// The value of this `@ConfigObject` or `@Polymorphic` field in `config`, which must be initialised.
    Object sectionOf(Object config) {
        Object section = this.get(config);
        if (section == null) {
            throw new IllegalArgumentException("Non initialized config object '"
                    + this.name()
                    + "' found in annotated config '"
                    + config.getClass().getSimpleName()
                    + "'");
        }
        return section;
    }

    /// The error for `value`, read for this `@ConfigObject` or `@Polymorphic` field at `path`, which is no section.
    IllegalArgumentException needsSection(String path, @Nullable Object value) {
        return new IllegalArgumentException(
                "'" + path + "': Can't read " + value + " as a " + this.type().getName() + ": it needs a section");
    }

    /// The section of this field in `config`, for error messages.
    String describeSection(Object config) {
        return "the section '" + this.key + "' (field " + this.name() + " of "
                + config.getClass().getName() + ")";
    }

    /// Sets this `@RawConfig` field of `target` to `written`, the values a dump writes for it. Not for a
    /// schema, which must not change the config, nor in a record, whose fields can't be set.
    void setWrittenRawConfig(Object target, Map<String, @Nullable Object> written) {
        if (!target.getClass().isRecord() && !ConfigDumper.forSchema()) {
            this.set(target, new DataObject(written, true));
        }
    }

    /// The serializer of the field's own `@Serializer`, else of the one on the declaration of its type;
    /// `null` if neither applies. With `@Polymorphic` on the field or its type, it writes and reads the
    /// section of the implementation, see [PolymorphicSerializer]. It is created on first use, so that
    /// an invalid annotation doesn't break a field that is ignored or skipped.
    ///
    /// @throws IllegalArgumentException if the serializer can't be created, or the `@Polymorphic` is
    ///   invalid
    @Nullable
    FieldTypeSerializer<Object> serializer() {
        Serializer annotation = this.serializer;
        if (annotation == null) {
            return null;
        }
        FieldTypeSerializer<Object> serializer = this.ownSerializer;
        if (serializer == null) {
            serializer = Serializers.polymorphic(
                    this.polymorphic(),
                    Serializers.named(
                            annotation,
                            this.ownAnnotation
                                    ? this::describe
                                    : () -> "Type " + this.type().getName()));
            // two threads may both create one; they write and read alike, so either will do
            this.ownSerializer = serializer;
        }
        return serializer;
    }
}
