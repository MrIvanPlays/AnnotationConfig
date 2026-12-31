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

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Annotation, representing that the annotated field should be treated as a config object/section.
///
/// The annotated field has to be initialised with the section object.
///
/// **Not supported in `.properties`**, which has no sections: a dump of a config with one fails. Use dotted keys
/// (`@Key("server.port")`) there.
///
/// ## Section or plain object
///
/// A field of a custom data type without this annotation is written and read too, as one value, by the
/// default serializer. For a simple class the file can look the same, but only the fields of a section are
/// options like those of the config itself:
///
/// | | `@ConfigObject` | plain object |
/// |---|---|---|
/// | comments in and on its class | written | not written |
/// | [Multiline] on its fields | applies | no effect |
/// | [DeprecatedOption] on its fields | applies | fails |
/// | a dotted [Key], except in `.properties` | nested: `a.b` is `b` in the section `a` | one key that holds a dot |
/// | a class with one field | a section with the field's key | the bare value of the field |
/// | `FIND_PARENT_FIELDS` | applies | ignored |
/// | an option missing from its section | added to the file with `GENERATE_NEW_OPTIONS` | not added |
/// | a `null` field when dumping | fails | left out |
/// | a single value instead of the section | fails | read as its one field, or fails |
/// | errors | name the option: `server.port` | name the object: `server` |
///
/// Use a section for a part of the config with options of its own, and a plain object for a value, such as
/// a location. The elements of lists, sets, arrays and maps are always plain objects.
///
/// A record can be a section too, but it is read whole, as a plain object is: options missing from it are
/// not added to the file, and errors name the section.
///
/// @author Ivan Pekov
/// @since 1.0.0
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ConfigObject {}
