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
