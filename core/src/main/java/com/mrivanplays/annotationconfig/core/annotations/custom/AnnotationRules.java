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

package com.mrivanplays.annotationconfig.core.annotations.custom;

import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.internal.FieldValidation;
import java.lang.annotation.Annotation;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NullMarked;

/// The registry of the [AnnotationRule]s that check the values read for annotated fields.
///
/// It holds the rules of the built-in `@Min`, `@Max`, `@OneOf` and `@Matches` from the start; they
/// can't be replaced or unregistered. A rule can be registered for any other annotation with runtime
/// retention:
///
/// ```java
/// AnnotationRules.INSTANCE.register(Port.class, new PortRule());
/// ```
///
/// A rule an annotation names with [Rule] needs no registration, and the registry doesn't hold it. One
/// registered for the same annotation is used instead of it.
///
/// Registering or unregistering a rule applies to the values read from then on, also for the fields
/// of classes that were loaded before.
///
/// The registry is safe to use from several threads: every method is atomic.
///
/// @since 3.2.0
@NullMarked
public enum AnnotationRules {
    INSTANCE;

    private final Map<Class<? extends Annotation>, AnnotationRule<? extends Annotation>> rules =
            new ConcurrentHashMap<>(FieldValidation.builtInRules());

    /// Registers `rule` as the rule of `annotationClass`.
    ///
    /// @param annotationClass the annotation the rule checks values against
    /// @param rule the rule
    /// @param <A> the annotation type
    /// @throws IllegalArgumentException if the annotation already has a rule, or is one of
    ///   AnnotationConfig's own
    public <A extends Annotation> void register(Class<A> annotationClass, AnnotationRule<A> rule) {
        Objects.requireNonNull(rule, "rule");
        requireForeign(annotationClass);
        // putIfAbsent: checking and registering in one step, so two threads can't both register
        if (this.rules.putIfAbsent(annotationClass, rule) != null) {
            throw new IllegalArgumentException(
                    "Annotation rule for '" + annotationClass.getName() + "' already registered");
        }
        FieldValidation.rulesChanged();
    }

    /// Unregisters the rule of `annotationClass`.
    ///
    /// @param annotationClass the annotation whose rule is removed
    /// @param <A> the annotation type
    /// @throws IllegalArgumentException if the annotation has no rule, or is one of
    ///   AnnotationConfig's own
    public <A extends Annotation> void unregister(Class<A> annotationClass) {
        requireForeign(annotationClass);
        if (this.rules.remove(annotationClass) == null) {
            throw new IllegalArgumentException(
                    "Annotation rule for '" + annotationClass.getName() + "' was never registered");
        }
        FieldValidation.rulesChanged();
    }

    /// Throws if `annotationClass` is one of AnnotationConfig's own annotations, whose rules (those of
    /// `@Min`, `@Max`, `@OneOf` and `@Matches`) are fixed.
    private static void requireForeign(Class<? extends Annotation> annotationClass) {
        if (AnnotationType.match(Objects.requireNonNull(annotationClass, "annotationClass"))
                .isPresent()) {
            throw new IllegalArgumentException(
                    "'" + annotationClass.getName() + "' is one of AnnotationConfig's own annotations");
        }
    }

    /// Returns whether a rule is registered for `annotationClass`; one always is for the built-in
    /// annotations `@Min`, `@Max`, `@OneOf` and `@Matches`. A rule named with [Rule] doesn't count.
    ///
    /// @param annotationClass the annotation
    /// @return whether a rule is registered for it
    public boolean hasRule(Class<? extends Annotation> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return this.rules.containsKey(annotationClass);
    }

    /// Returns the rule registered for `annotationClass`, not one named with [Rule].
    ///
    /// @param annotationClass the annotation
    /// @param <A> the annotation type
    /// @return its registered rule, empty if there is none
    @SuppressWarnings("unchecked")
    public <A extends Annotation> Optional<AnnotationRule<A>> ruleFor(Class<A> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return Optional.ofNullable((AnnotationRule<A>) this.rules.get(annotationClass));
    }
}
