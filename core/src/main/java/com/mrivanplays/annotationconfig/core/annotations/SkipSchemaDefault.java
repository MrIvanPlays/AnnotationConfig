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

package com.mrivanplays.annotationconfig.core.annotations;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Leaves the default of the option out of the JSON Schema [ConfigResolver#schema(Object)] generates. Use it for a
/// value that shouldn't be in a shared schema, such as a password, or that differs each time, such as a random id.
///
/// ```java
/// @SkipSchemaDefault
/// private String token = generateToken();
/// ```
///
/// The rest of the option is still described, and the option is loaded and dumped as without the annotation.
///
/// It applies to the fields of a config, `@ConfigObject` sections, the fields of custom data types and record
/// components. On a section, a record or a custom data type, nothing in it gets a default. A list, set, array or map
/// whose elements have a field with this annotation gets no default either, as its default would hold that field's
/// value.
///
/// What a serializer's or an annotation rule's `populateSchema` adds is not changed.
///
/// @author Ivan Pekov
/// @since 3.2.0
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface SkipSchemaDefault {}
