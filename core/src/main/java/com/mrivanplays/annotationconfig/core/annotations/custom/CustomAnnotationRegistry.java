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

import java.lang.annotation.Annotation;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NullMarked;

/// Represents a registry for custom annotations.
///
/// The registry is safe to use from several threads: every method is atomic.
///
/// @author Ivan Pekov
/// @since 2.0.0
@NullMarked
public enum CustomAnnotationRegistry {
    INSTANCE;

    private final Map<Class<? extends Annotation>, AnnotationValidator<? extends Annotation>> registry =
            new ConcurrentHashMap<>();

    /// Binds the specified [AnnotationValidator] `validator` to the specified `annotation`.
    ///
    /// @param annotation the annotation you want this validator to be bound to
    /// @param validator the bind validator
    /// @param <T> annotation type
    /// @throws IllegalArgumentException if the annotation already has a validator.
    public <T extends Annotation> void register(Class<T> annotation, AnnotationValidator<T> validator) {
        Objects.requireNonNull(annotation, "annotation");
        Objects.requireNonNull(validator, "validator");
        // putIfAbsent: checking and registering in one step, so two threads can't both register
        if (registry.putIfAbsent(annotation, validator) != null) {
            throw new IllegalArgumentException("Custom annotation " + annotation.getName() + " already registered.");
        }
    }

    /// Removes the bound to the specified `annotation` [AnnotationValidator] if there is any.
    ///
    /// @param annotation the annotation you want to remove the validator of
    /// @throws IllegalArgumentException if no validator was present for the specified annotation
    public void unregister(Class<? extends Annotation> annotation) {
        Objects.requireNonNull(annotation, "annotation");
        if (registry.remove(annotation) == null) {
            throw new IllegalArgumentException("Custom annotation " + annotation.getName() + " is not registered.");
        }
    }

    /// Returns whether the specified `annotation` has a validator.
    ///
    /// @param annotation the annotation you want to check for validator
    /// @return true if there is a validator, false otherwise
    public boolean hasValidator(Class<? extends Annotation> annotation) {
        Objects.requireNonNull(annotation, "annotation");
        return registry.containsKey(annotation);
    }

    /// Returns whether the registry contains any validators.
    ///
    /// @return true if empty, false otherwise.
    public boolean isEmpty() {
        return registry.isEmpty();
    }

    /// Returns the [AnnotationValidator] bound to the specified `annotationClass`.
    ///
    /// @param annotationClass the annotation of which you want the validator
    /// @return annotation validator optional, which can be empty
    public Optional<AnnotationValidator<? extends Annotation>> getValidator(
            Class<? extends Annotation> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass");
        return Optional.ofNullable(registry.get(annotationClass));
    }
}
