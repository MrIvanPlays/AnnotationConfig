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

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Names the [AnnotationRule] that checks the values of an annotation of your own, on the declaration of that
/// annotation, so that the rule needs no registration in [AnnotationRules]:
///
/// ```java
/// @Retention(RetentionPolicy.RUNTIME)
/// @Target({ElementType.FIELD, ElementType.TYPE_USE})
/// @Rule(PortRule.class)
/// @interface Port {}
/// ```
///
/// - A rule registered in [AnnotationRules] for the annotation is used instead of the one named here, for as
///   long as it is registered.
/// - The rule is created with its empty constructor, which may be private, when it is first used. A rule whose
///   constructors all take parameters has to be registered. A load fails if it can't create the rule of an
///   option it reads.
/// - One instance serves every annotation that names the class, and every load and dump, also from several
///   threads at once, so it must be thread-safe.
///
/// @since 3.2.1
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
public @interface Rule {

    /// The class of the rule, for example `PortRule.class`: a rule of the annotation this is put on.
    Class<? extends AnnotationRule<?>> value();
}
