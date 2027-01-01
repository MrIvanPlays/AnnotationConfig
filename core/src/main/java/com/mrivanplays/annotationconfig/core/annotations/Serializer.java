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

package com.mrivanplays.annotationconfig.core.annotations;

import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Writes and reads values with the given serializer, instead of the one registered for their type in the
/// [SerializerRegistry] or the default serializer. It can be put where a type is used, or on the declaration of a type:
///
/// ```java
/// @Serializer(TagSerializer.class) // every Tag
/// class Tag { ... }
///
/// class Subject {
///   @Serializer(UuidToStringSerializer.class)
///   UUID id = UUID.randomUUID();
///   List<@Serializer(UuidToStringSerializer.class) UUID> friends = List.of();
///   Tag tag = new Tag("java");
/// }
/// ```
///
/// Where it can be put:
///
/// - On a field: the field's value, for config fields, the fields of custom data types and record components. On a
///   `List`, `Set` or `Map` field the serializer gets the whole value. On an array field, Java puts
///   `@Serializer(...) Foo[]` on the element type, so there it applies to the elements; write `Foo @Serializer(...) []`
///   for the whole array.
/// - On an element type, at any depth: the elements of lists, sets and arrays
///   (`List<@Serializer(...) Foo>`, `List<List<@Serializer(...) Foo>>`, `List<? extends @Serializer(...) Foo>`) and
///   the values of maps (`Map<String, @Serializer(...) Foo>`). Also the keys of maps
///   (`Map<@Serializer(...) Foo, String>`), which the serializer must write as a single value; it reads a key from
///   its text.
/// - On the declaration of a type: every value of that type, in config fields, sections, the elements of lists, sets
///   and arrays, the values of maps, the fields of custom data types and record components.
///
/// Which serializer a value gets: the one named where its type is used, else the one named on its type's
/// declaration, else the one registered for its type, else the default serializer.
///
/// - The serializer is created with its empty constructor, which may be private, when it is first used.
///   A serializer whose constructors all take parameters still has to be registered in the `SerializerRegistry`.
/// - One instance serves every place that names the class, and every load and dump, also from several threads at once,
/// so it must be thread-safe; a
///   serializer without state is.
/// - On a [ConfigObject], or for a field of a type whose declaration has it, the serializer writes and reads the
///   whole section: what it writes is the section, and it gets the section as read, not field by field. The comments
///   of the field, or else of its type, are written above the section.
/// - With [Polymorphic] (on the field or element type, or on the declaration of the type), the discriminator still
///   names the implementation, and the serializer writes and reads the rest of the section: it gets the
///   implementation's class in its context, and must write a section without the discriminator's key. On the
///   declaration of an implementation, it writes and reads the section of that implementation only, as a serializer
///   registered for the implementation does.
/// - A value whose serializer can't be created fails when it is first loaded or dumped.
///
///
/// @author Ivan Pekov
/// @since 3.2.0
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.TYPE, ElementType.TYPE_USE})
public @interface Serializer {

    /// The class of the serializer, for example `UuidToStringSerializer.class`.
    Class<? extends FieldTypeSerializer<?>> value();
}
