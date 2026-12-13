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

import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What AnnotationConfig needs to know about a field, read once per field by [ClassInfo] instead of
/// on every dump and load: its key, annotations, types and comments.
///
/// @hidden
@NullMarked
public final class FieldInfo {

    private final Field field;
    private final ElementTypes.Node validationType;
    private final String key;
    private final Type genericType;
    private final boolean ignored;
    private final boolean configObject;
    // @Polymorphic on the field, else on the declaration of its type; null on a List or array field,
    // whose elements DefaultSerializer reads. Checked on first use, see polymorphic()
    @Nullable
    private final Polymorphic polymorphic;

    private final boolean rawConfig;
    private final boolean isStatic;

    @Nullable
    private final Min min;

    @Nullable
    private final Max max;
    // @Min or @Max on an element type: List<@Max(...) Integer>, or @Max(...) int[]
    private final boolean elementBounds;

    @Nullable
    private final Multiline multiline;

    @Nullable
    private final OneOf oneOf;
    // @OneOf on an element type: List<@OneOf(...) String>, or @OneOf(...) String[]
    private final boolean elementOneOf;

    @Nullable
    private final Matches matches;
    // @Matches on an element type: List<@Matches(...) String>, or @Matches(...) String[]
    private final boolean elementMatches;
    private final List<Annotation> annotations;
    private final AnnotationAccessor accessor;
    // without placeholders: the placeholders that are registered can change between dumps
    private final List<String> comments;
    // the field's own @Serializer, else the one on the declaration of its type; see serializer()
    private final Serializers.@Nullable Lazy serializer;
    // a @ConfigObject with @Serializer: a section its serializer writes and reads whole
    private final boolean serializedSection;
    // a record @ConfigObject, which a registered serializer writes and reads as one value, see configObject()
    private final boolean recordSection;

    @Nullable
    private volatile PolymorphicInfo polymorphicInfo;
    // set once the field is accessible; written by any thread, as setAccessible may be repeated
    private volatile boolean accessible;

    FieldInfo(Field field) {
        this.field = field;
        this.key = AnnotationUtils.getKey(field);
        this.genericType = field.getGenericType();
        this.ignored = AnnotationUtils.isIgnored(field);
        Class<?> type = field.getType();
        AnnotatedType annotatedType = field.getAnnotatedType();
        Polymorphic fieldPolymorphic = field.getDeclaredAnnotation(Polymorphic.class);
        Polymorphic polymorphic;
        if (type.isArray() || List.class.isAssignableFrom(type) || Set.class.isAssignableFrom(type)) {
            polymorphic = null;
        } else {
            polymorphic = fieldPolymorphic != null ? fieldPolymorphic : type.getDeclaredAnnotation(Polymorphic.class);
        }
        Serializer serializer = ownSerializer(field, annotatedType);
        this.serializer = serializer != null
                ? new Serializers.Lazy(serializer.value(), this.describe())
                : Serializers.declaration(type);
        // with @Polymorphic, a serializer writes the section of the implementation, see
        // PolymorphicSerializer
        this.polymorphic = polymorphic;
        // a field with a serializer is one value, written by it, also a @ConfigObject's section
        this.serializedSection = this.serializer != null && AnnotationUtils.isConfigObject(field);
        this.configObject = this.serializer == null && (AnnotationUtils.isConfigObject(field) || polymorphic != null);
        this.recordSection = this.configObject && type.isRecord();
        this.rawConfig = AnnotationUtils.isRawConfigAccess(field);
        this.isStatic = Modifier.isStatic(field.getModifiers());
        this.validationType = new ElementTypes.Node(annotatedType);
        this.min = field.getDeclaredAnnotation(Min.class);
        this.max = field.getDeclaredAnnotation(Max.class);
        this.elementBounds = MinMaxValidator.hasElementBounds(this.validationType);
        // checked by OneOfValidator when a value is validated, so an invalid one breaks nothing else
        this.oneOf = field.getDeclaredAnnotation(OneOf.class);
        this.elementOneOf = OneOfValidator.hasElementOneOf(this.validationType);
        // checked by MatchesValidator when a value is validated, as @OneOf is
        this.matches = field.getDeclaredAnnotation(Matches.class);
        this.elementMatches = MatchesValidator.hasElementMatches(this.validationType);
        this.multiline = field.getDeclaredAnnotation(Multiline.class);
        this.annotations = List.of(field.getDeclaredAnnotations());
        AnnotationAccessor accessor = AnnotationAccessor.createFromField(field);
        SerializerNode elements = SerializerNode.of(null, annotatedType, this.describe());
        // the annotations carry the Serializers of the element types to the default serializer
        this.accessor = elements == null ? accessor : SerializationAccess.withElements(accessor, elements);
        this.comments = List.copyOf(AnnotationUtils.getComments(this.accessor, false));
        // an inaccessible field fails with the reason in ensureAccessible(), when it is used
        this.accessible = field.trySetAccessible();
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
        AnnotatedType element = type;
        while (element instanceof AnnotatedArrayType array) {
            element = array.getAnnotatedGenericComponentType();
        }
        return element != type && serializer.equals(element.getAnnotation(Serializer.class)) ? null : serializer;
    }

    private String describe() {
        return "Field '" + this.field.getName() + "' of "
                + this.field.getDeclaringClass().getName();
    }

    private IllegalArgumentException invalid(String reason, @Nullable Throwable cause) {
        return new IllegalArgumentException(this.describe() + ": " + reason, cause);
    }

    static List<String> applyPlaceholders(List<String> comments) {
        return comments.isEmpty() || !CommentPlaceholderRegistry.INSTANCE.hasPlaceholders()
                ? comments
                : CommentPlaceholderRegistry.INSTANCE.applyPlaceholders(comments);
    }

    ElementTypes.Node validationType() {
        return this.validationType;
    }

    public Field field() {
        return this.field;
    }

    public String name() {
        return this.field.getName();
    }

    public String key() {
        return this.key;
    }

    public Class<?> type() {
        return this.field.getType();
    }

    public Type genericType() {
        return this.genericType;
    }

    public boolean ignored() {
        return this.ignored;
    }

    /// Whether the field is a section, read and written field by field: a `@ConfigObject` or a
    /// `@Polymorphic` value without a serializer. A record's registered serializer is looked up on
    /// every call, as the registry can change at runtime; with one, the record is one value.
    public boolean configObject() {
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
    public @Nullable PolymorphicInfo polymorphic() {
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

    public boolean rawConfig() {
        return this.rawConfig;
    }

    public boolean isStatic() {
        return this.isStatic;
    }

    /// Whether the field has `@Min` or `@Max`, on itself or on an element type, so its value has to
    /// be validated.
    public boolean minOrMax() {
        return this.min != null || this.max != null || this.elementBounds;
    }

    /// Whether `@Min` or `@Max` is on an element type of the field's type.
    public boolean elementBounds() {
        return this.elementBounds;
    }

    public @Nullable Min min() {
        return this.min;
    }

    public @Nullable Max max() {
        return this.max;
    }

    public @Nullable Multiline multiline() {
        return this.multiline;
    }

    /// The field's annotations, unmodifiable.
    public List<Annotation> annotations() {
        return this.annotations;
    }

    public AnnotationAccessor accessor() {
        return this.accessor;
    }

    /// The comments with the registered placeholders applied; for a `@ConfigObject` written by its
    /// `@Serializer` without comments of its own, the comments of its type, as a section takes them.
    public List<String> comments() {
        return this.serializedSection && this.comments.isEmpty()
                ? ClassInfo.of(this.field.getType()).comments()
                : applyPlaceholders(this.comments);
    }

    /// Makes the field accessible, throwing the reason if it can't be.
    public Field ensureAccessible() {
        if (!this.accessible) {
            this.field.setAccessible(true);
            this.accessible = true;
        }
        return this.field;
    }

    /// Whether the field has `@OneOf`, on itself or on an element type.
    public boolean hasOneOf() {
        return this.oneOf != null || this.elementOneOf;
    }

    /// Whether `@OneOf` is on an element type of the field's type.
    public boolean elementOneOf() {
        return this.elementOneOf;
    }

    public @Nullable OneOf oneOf() {
        return this.oneOf;
    }

    /// Whether the field has `@Matches`, on itself or on an element type.
    public boolean hasMatches() {
        return this.matches != null || this.elementMatches;
    }

    /// Whether `@Matches` is on an element type of the field's type.
    public boolean elementMatches() {
        return this.elementMatches;
    }

    public @Nullable Matches matches() {
        return this.matches;
    }

    /// The serializer of the field's own `@Serializer`, else of the one on the declaration of its type;
    /// `null` if neither applies. With `@Polymorphic` on the field or its type, it writes and reads the
    /// section of the implementation, see [PolymorphicSerializer]. It is created on first use, so that
    /// an invalid annotation doesn't break a field that is ignored or skipped.
    ///
    /// @throws IllegalArgumentException if the serializer can't be created, or the `@Polymorphic` is
    ///   invalid
    public @Nullable FieldTypeSerializer<Object> serializer() {
        Serializers.Lazy serializer = this.serializer;
        return serializer == null ? null : Serializers.polymorphic(this.polymorphic(), serializer.get());
    }
}
