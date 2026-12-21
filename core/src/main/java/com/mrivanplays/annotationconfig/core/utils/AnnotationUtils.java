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

package com.mrivanplays.annotationconfig.core.utils;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.RejectNull;
import com.mrivanplays.annotationconfig.core.annotations.SkipSchemaDefault;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comments;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A utility class with utilities about AnnotationConfig's default annotations.
///
/// @author Ivan Pekov
/// @since 2.1.0
@NullMarked
public final class AnnotationUtils {

    private AnnotationUtils() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Returns the field's [Key] if present, otherwise its name formatted by its [Key.Naming], its
    /// [Key.ToDotted] or the declaring class's [Key.Naming], in that order. Without any, returns its
    /// name.
    ///
    /// @param field the field you want the key of
    /// @return the key, always a non-null value
    @SuppressWarnings("deprecation") // Key.ToDotted still works
    public static String getKey(Field field) {
        Objects.requireNonNull(field, "field");
        Key anno = field.getDeclaredAnnotation(Key.class);
        if (anno != null) {
            return anno.value();
        }
        String fieldName = field.getName();
        Key.Naming naming = field.getDeclaredAnnotation(Key.Naming.class);
        if (naming == null) {
            if (field.isAnnotationPresent(Key.ToDotted.class)) {
                return separateWords(fieldName, '.');
            }
            naming = field.getDeclaringClass().getDeclaredAnnotation(Key.Naming.class);
            if (naming == null) {
                return fieldName;
            }
        }
        return switch (naming.value()) {
            case IDENTITY -> fieldName;
            case KEBAB_CASE -> separateWords(fieldName, '-').replace('_', '-');
            case SNAKE_CASE -> separateWords(fieldName, '_');
            case DOTTED -> separateWords(fieldName, '.');
        };
    }

    private static String separateWords(String fieldName, char separator) {
        StringBuilder key = new StringBuilder(fieldName.length() + 4);
        for (int i = 0; i < fieldName.length(); i++) {
            char c = fieldName.charAt(i);
            if (i > 0 && Character.isUpperCase(c)) {
                char prev = fieldName.charAt(i - 1);
                boolean nextLower = i + 1 < fieldName.length() && Character.isLowerCase(fieldName.charAt(i + 1));
                if (Character.isLowerCase(prev)
                        || Character.isDigit(prev)
                        || (Character.isUpperCase(prev) && nextLower)) {
                    key.append(separator);
                }
            }
            key.append(Character.toLowerCase(c));
        }
        return key.toString();
    }

    /// Returns whether the specified [Field] is ignored upon generation.
    ///
    /// @param field the field you want to check if ignored
    /// @return true or false
    public static boolean isIgnored(Field field) {
        Objects.requireNonNull(field, "field");
        return field.isAnnotationPresent(Ignore.class);
    }

    /// Returns whether the specified [Field] is a config object.
    ///
    /// @param field the field you want to check if config object
    /// @return true or false
    public static boolean isConfigObject(Field field) {
        Objects.requireNonNull(field, "field");
        return field.isAnnotationPresent(ConfigObject.class);
    }

    /// Returns whether the specified [Field] is an accessor of the raw config.
    ///
    /// The raw config in the terminology of AnnotationConfig is the raw values, read from the config.
    ///
    /// @param field the field you want to check if raw config
    /// @return true or false
    public static boolean isRawConfigAccess(Field field) {
        Objects.requireNonNull(field, "field");
        return field.isAnnotationPresent(RawConfig.class);
    }

    /// Returns whether the specified [Field] has [RejectNull]: loading fails when it is read as no
    /// value.
    ///
    /// @param field the field to check
    /// @return whether the field rejects a value read as no value
    /// @since 3.2.0
    public static boolean rejectsNull(Field field) {
        Objects.requireNonNull(field, "field");
        return field.isAnnotationPresent(RejectNull.class);
    }

    /// Returns whether the specified [Field] has [SkipSchemaDefault].
    ///
    /// @param field the field to check
    /// @return whether the schema generator skips writing default for this field
    /// @since 3.2.0
    public static boolean skipsSchemaDefault(Field field) {
        Objects.requireNonNull(field, "field");
        return field.isAnnotationPresent(SkipSchemaDefault.class);
    }

    /// Returns the comments of the specified [Field], and does not apply placeholders.
    ///
    /// @param field the field you want to get the comments of
    /// @return comments, either an empty list or a list with comments
    /// @deprecated use [#getComments(AnnotationAccessor)]
    @Deprecated(since = "3.1.0")
    public static List<String> getComments(Field field) {
        Objects.requireNonNull(field, "field");
        return getComments(AnnotationAccessor.createFromField(field), false);
    }

    /// Returns the comments of the specified [`annotation accessor`][AnnotationAccessor], and does
    /// not apply placeholders.
    ///
    /// @param annotationAccessor the annotation accessor for which the comments to get
    /// @return comments, either an empty list or a list with comments
    /// @since 3.1.0
    public static List<String> getComments(AnnotationAccessor annotationAccessor) {
        return getComments(annotationAccessor, false);
    }

    /// Returns the comments of the specified [`annotation accessor`][AnnotationAccessor].
    ///
    /// @param annotationAccessor the annotation accessor for which the comments to get
    /// @param applyPlaceholders whether to apply placeholders
    /// @return comments, either an empty list or a list with comments
    /// @since 3.1.0
    public static List<String> getComments(AnnotationAccessor annotationAccessor, boolean applyPlaceholders) {
        Objects.requireNonNull(annotationAccessor, "annotationAccessor");
        if (annotationAccessor.isEmpty()) {
            // fast return when there's nothing to look up
            return Collections.emptyList();
        }
        // one @Comment is held as itself, several as their @Comments container
        Comment comment = annotationAccessor.getAnnotation(Comment.class).orElse(null);
        if (comment != null) {
            return List.of(
                    applyPlaceholders
                            ? CommentPlaceholderRegistry.INSTANCE.applyPlaceholders(comment, annotationAccessor)
                            : comment.value());
        }
        Comments comments = annotationAccessor.getAnnotation(Comments.class).orElse(null);
        if (comments != null) {
            if (applyPlaceholders) {
                return CommentPlaceholderRegistry.INSTANCE.applyPlaceholders(comments, annotationAccessor);
            }
            Comment[] values = comments.value();
            String[] lines = new String[values.length];
            for (int i = 0; i < values.length; i++) {
                lines[i] = values[i].value();
            }
            return List.of(lines);
        }
        return Collections.emptyList();
    }

    // a member left at its default (the type's lowest value for @Min, highest for @Max) is not set

    /// Returns the bound the specified [Min] sets: the value of the one member that is set, in that
    /// member's type, e.g. an `Integer` for `minInt`.
    ///
    /// @param min the annotation
    /// @return the bound
    /// @throws IllegalArgumentException if the annotation sets no member, or more than one
    /// @since 3.2.0
    public static Number getBound(Min min) {
        Objects.requireNonNull(min, "min");
        return singleBound(
                "@Min",
                "@Min(minInt = 1)",
                min.minByte() != Byte.MIN_VALUE ? min.minByte() : null,
                min.minShort() != Short.MIN_VALUE ? min.minShort() : null,
                min.minInt() != Integer.MIN_VALUE ? min.minInt() : null,
                min.minLong() != Long.MIN_VALUE ? min.minLong() : null,
                min.minFloat() != Float.NEGATIVE_INFINITY ? min.minFloat() : null,
                min.minDouble() != Double.NEGATIVE_INFINITY ? min.minDouble() : null);
    }

    /// Returns the bound the specified [Max] sets: the value of the one member that is set, in that
    /// member's type, e.g. an `Integer` for `maxInt`.
    ///
    /// @param max the annotation
    /// @return the bound
    /// @throws IllegalArgumentException if the annotation sets no member, or more than one
    /// @since 3.2.0
    public static Number getBound(Max max) {
        Objects.requireNonNull(max, "max");
        return singleBound(
                "@Max",
                "@Max(maxInt = 3)",
                max.maxByte() != Byte.MAX_VALUE ? max.maxByte() : null,
                max.maxShort() != Short.MAX_VALUE ? max.maxShort() : null,
                max.maxInt() != Integer.MAX_VALUE ? max.maxInt() : null,
                max.maxLong() != Long.MAX_VALUE ? max.maxLong() : null,
                max.maxFloat() != Float.POSITIVE_INFINITY ? max.maxFloat() : null,
                max.maxDouble() != Double.POSITIVE_INFINITY ? max.maxDouble() : null);
    }

    private static Number singleBound(String annotation, String example, @Nullable Number... members) {
        Number bound = null;
        for (Number member : members) {
            if (member == null) {
                continue;
            }
            if (bound != null) {
                throw new IllegalArgumentException(
                        "invalid " + annotation + " specified - it should set only one annotation member");
            }
            bound = member;
        }
        if (bound == null) {
            throw new IllegalArgumentException(
                    "invalid " + annotation + " specified - it should set an annotation member (e.g. " + example + ")");
        }
        return bound;
    }
}
