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

    /// Returns whether `annotationClass` has a rule; the built-in annotations `@Min`, `@Max`,
    /// `@OneOf` and `@Matches` always have one.
    ///
    /// @param annotationClass the annotation
    /// @return whether it has a rule
    public boolean hasRule(Class<? extends Annotation> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return this.rules.containsKey(annotationClass);
    }

    /// Returns the rule of `annotationClass`.
    ///
    /// @param annotationClass the annotation
    /// @param <A> the annotation type
    /// @return its rule, empty if it has none
    @SuppressWarnings("unchecked")
    public <A extends Annotation> Optional<AnnotationRule<A>> ruleFor(Class<A> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return Optional.ofNullable((AnnotationRule<A>) this.rules.get(annotationClass));
    }
}
