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

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Setting;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedType;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What an [AnnotationRule] gets to check a value: the value, the annotation and where they are.
///
/// @param <A> the annotation type
/// @since 3.2.0
@NullMarked
public final class AnnotationRuleContext<A extends Annotation> {

    private final String fieldName;
    private final String errorPath;
    private final A annotation;
    private final AnnotatedType annotatedType;
    private final Settings settings;
    private final Object value;
    private final AnnotationAccessor annotationAccessor;

    private AnnotationRuleContext(
            String fieldName,
            String errorPath,
            A annotation,
            AnnotatedType annotatedType,
            Settings settings,
            Object value,
            AnnotationAccessor annotationAccessor) {
        this.fieldName = Objects.requireNonNull(fieldName, "fieldName");
        this.errorPath = Objects.requireNonNull(errorPath, "errorPath");
        this.annotation = Objects.requireNonNull(annotation, "annotation");
        this.annotatedType = Objects.requireNonNull(annotatedType, "annotatedType");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.value = Objects.requireNonNull(value, "value");
        this.annotationAccessor = Objects.requireNonNull(annotationAccessor, "annotationAccessor");
    }

    /// Creates a context, for example to test a rule.
    ///
    /// @param fieldName the name of the field the value is read for
    /// @param errorPath the path of the value, see [#errorPath()]
    /// @param annotation the annotation the value is checked against
    /// @param annotatedType the type the annotation is on
    /// @param settings the settings of the load; `null` for the defaults
    /// @param value the value
    /// @param annotationAccessor the annotations of the field
    /// @param <A> the annotation type
    /// @return the context
    public static <A extends Annotation> AnnotationRuleContext<A> of(
            String fieldName,
            String errorPath,
            A annotation,
            AnnotatedType annotatedType,
            @Nullable Settings settings,
            Object value,
            AnnotationAccessor annotationAccessor) {
        if (settings == null) {
            settings = ACDefaultSettings.getDefault();
        }
        return new AnnotationRuleContext<>(
                fieldName, errorPath, annotation, annotatedType, settings, value, annotationAccessor);
    }

    /// Returns the annotation the value is checked against.
    ///
    /// @return the annotation
    public A annotation() {
        return this.annotation;
    }

    /// Returns the name of the field the value is read for, also when it is an element of the
    /// field's value.
    ///
    /// @return the field's name
    public String fieldName() {
        return fieldName;
    }

    /// Returns where the value is in the option, for messages: the option's key (`port`), followed
    /// for an element by its index (`ports[3]`), or for a map by the key (`limits key 'a'` for the key
    /// itself, `limits.a` for its value). An invalid value's error already names it.
    ///
    /// @return the path
    public String errorPath() {
        return errorPath;
    }

    /// Returns the type the annotation is on: the field's type, or the element type it is on, such as
    /// `@Port Integer` in `List<@Port Integer>`.
    ///
    /// @return the annotated type
    public AnnotatedType annotatedType() {
        return annotatedType;
    }

    /// Returns the value read, converted to the type the annotation is on; never `null`.
    ///
    /// @return the value
    public Object value() {
        return value;
    }

    /// Returns the annotations of the field the value is read for, for marker annotations that
    /// change what the rule accepts.
    ///
    /// @return the field's annotations
    public AnnotationAccessor annotationAccessor() {
        return annotationAccessor;
    }

    /// Returns the value of `setting` in the settings of the load.
    ///
    /// @param setting the setting
    /// @param <T> the setting's type
    /// @return its value, empty if it is not set
    public <T> Optional<T> setting(Setting<T> setting) {
        Objects.requireNonNull(setting, "setting");
        return this.settings.get(setting);
    }
}
