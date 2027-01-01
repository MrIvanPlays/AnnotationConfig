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

package com.mrivanplays.annotationconfig.core.annotations.type;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.RejectNull;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.SkipSchemaDefault;
import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comments;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.Rule;
import java.lang.annotation.Annotation;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;

/// Represents an annotation type, holding utility methods for the held raw annotation type.
///
/// @author Ivan Pekov
/// @since 2.0.0
@NullMarked
public enum AnnotationType {
    COMMENT(Comment.class),
    COMMENTS(Comments.class),
    KEY(Key.class),
    CONFIG_OBJECT(ConfigObject.class),
    IGNORE(Ignore.class),
    MAX(Max.class),
    MIN(Min.class),
    RAW_CONFIG(RawConfig.class),
    MULTILINE(Multiline.class),
    POLYMORPHIC(Polymorphic.class),
    CONFIG_VERSION(ConfigVersion.class),
    ONE_OF(OneOf.class),
    MATCHES(Matches.class),
    /// [Key.ToDotted].
    ///
    /// @deprecated use [#NAMING]: [Key.ToDotted] is deprecated in favour of [Key.Naming]
    @Deprecated(since = "3.2.0")
    TO_DOTTED(Key.ToDotted.class),
    SERIALIZER(Serializer.class),
    REJECT_NULL(RejectNull.class),
    DEPRECATED_OPTION(DeprecatedOption.class),
    VALIDATE(Validate.class),
    NAMING(Key.Naming.class),
    SKIP_SCHEMA_DEFAULT(SkipSchemaDefault.class),
    RULE(Rule.class);

    private static final Map<Class<? extends Annotation>, AnnotationType> BY_ANNOTATION_CLASS = new HashMap<>();

    static {
        for (AnnotationType type : AnnotationType.values()) {
            BY_ANNOTATION_CLASS.put(type.getRawType(), type);
        }
    }

    private final Class<? extends Annotation> annotationType;

    AnnotationType(Class<? extends Annotation> annotationType) {
        this.annotationType = annotationType;
    }

    /// Returns an [Optional] value, which may contain the [AnnotationType] matched to the specified
    /// `annotationType`.
    ///
    /// @param annotationType the annotation type wanted
    /// @return annotation type or an empty optional
    public static Optional<AnnotationType> match(Class<? extends Annotation> annotationType) {
        return Optional.ofNullable(BY_ANNOTATION_CLASS.get(annotationType));
    }

    /// Returns the raw annotation type, held by this [AnnotationType].
    ///
    /// @return raw annotation class
    public Class<? extends Annotation> getRawType() {
        return annotationType;
    }

    /// Returns if the raw annotation type specified meets this [AnnotationType].
    ///
    /// @param anno the raw annotation type you want to check
    /// @return boolean value, representing the outcome of this check
    public boolean is(Class<? extends Annotation> anno) {
        Objects.requireNonNull(anno, "anno");
        // annotation types can't extend each other
        return anno == annotationType;
    }

    /// Returns if the specified annotation type is this one.
    ///
    /// @param type annotation type
    /// @return boolean value, representing the outcome of this check
    /// @see #is(Class)
    public boolean is(AnnotationType type) {
        Objects.requireNonNull(type, "type");
        return this == type;
    }

    /// Returns whether this annotation type checks values with a built-in [AnnotationRule]: `@Min`,
    /// `@Max`, `@OneOf` and `@Matches` do.
    ///
    /// @return whether this annotation type has a rule
    /// @since 3.2.0
    public boolean isOfRuleType() {
        return AnnotationRules.INSTANCE.hasRule(this.annotationType);
    }

    @Override
    public String toString() {
        return "AnnotationType{rawType=" + annotationType.getSimpleName() + '}';
    }
}
