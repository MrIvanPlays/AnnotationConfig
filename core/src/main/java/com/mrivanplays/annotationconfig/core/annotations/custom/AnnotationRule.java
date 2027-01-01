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

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedType;
import java.util.Map;
import org.jspecify.annotations.NullMarked;

/// Checks the values read for an annotation, as the built-in `@Min`, `@Max`, `@OneOf` and
/// `@Matches` do. A rule is registered in [AnnotationRules] for its annotation:
///
/// ```java
/// @Retention(RetentionPolicy.RUNTIME)
/// @Target({ElementType.FIELD, ElementType.TYPE_USE})
/// @interface Port {}
///
/// class PortRule implements AnnotationRule<Port> {
///   @Override
///   public ValidationResult check(AnnotationRuleContext<Port> context) {
///     return context.value() instanceof Integer port && port >= 1 && port <= 65535
///         ? ValidationResult.valid()
///         : ValidationResult.invalid("not a port");
///   }
/// }
///
/// AnnotationRules.INSTANCE.register(Port.class, new PortRule());
/// ```
///
/// Instead of registering it, the annotation can name its rule: `@Rule(PortRule.class) @interface Port {}`, see
/// [Rule].
///
/// The rule checks the values of every field with the annotation: the fields of configs and their
/// sections, the fields of custom data types and the components of records. With `TYPE_USE` in its
/// `@Target`, the annotation can also be put on element types, at any depth, and the rule checks
/// each element: `List<@Port Integer>`, the keys and values of maps (`Map<String, @Port Integer>`),
/// the bounds of wildcards, the elements of arrays. On an array field, Java puts an annotation that
/// can be on a type on the element type (`@Port int[]` checks each `int`); one that can only be on
/// a field gets the whole array.
///
/// A value is checked after it was read and converted to the field's or element's type, and before
/// it is set. Null values, and null elements, are not checked. The rules of the built-in annotations
/// run first, then the others, in the order of their annotations.
///
/// With [ACDefaultSettings#VALIDATE_BEFORE_DUMP], the rule also checks the Java value before
/// writing. Both [ValidationResult#invalid(String)] and [ValidationResult#useDefault()] fail the dump.
///
/// One instance checks values from several threads at once, so it must be thread-safe.
///
/// @param <A> the annotation type
/// @since 3.2.0
@NullMarked
@FunctionalInterface
public interface AnnotationRule<A extends Annotation> {

    /// Checks a value of the annotated type.
    ///
    /// @param context the value, the annotation and where they are
    /// @return whether the value is valid: [ValidationResult#invalid(String)] fails the load with the
    ///   option's name and the message, and [ValidationResult#useDefault()] keeps the field's value
    ///   and logs a warning
    ValidationResult check(AnnotationRuleContext<A> context);

    /// Adds what the annotation allows to the JSON Schema of the value it is on, which [ConfigResolver#schema(Object)]
    /// generates; by default nothing. For example, a rule of a `@Port` annotation can add `schema.put("minimum", 1)`
    /// and `schema.put("maximum", 65535)`. It is not called for a value a serializer writes, which the
    /// serializer describes in [FieldTypeSerializer#populateSchema(Map)].
    ///
    /// @param annotation the annotation
    /// @param annotatedType the type the annotation is on: the field's type, or an element type
    /// @param schema the schema of the value, as JSON Schema's keywords and their values (maps,
    ///   lists, strings, numbers and booleans), which the rule may change
    default void populateSchema(A annotation, AnnotatedType annotatedType, Map<String, Object> schema) {}
}
