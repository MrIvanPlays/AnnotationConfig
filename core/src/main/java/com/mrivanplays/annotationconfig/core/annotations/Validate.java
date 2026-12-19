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

import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Marks a method that checks the options of its class together, once a load has read them. It
/// rejects them by throwing an exception, whose message tells the config's users what is wrong.
///
/// ```java
/// private int minPlayers = 1;
/// private int maxPlayers = 10;
///
/// @Validate
/// private void playersInOrder() {
///   if (minPlayers > maxPlayers) {
///     throw new IllegalArgumentException("minPlayers is above maxPlayers");
///   }
/// }
/// ```
///
/// The method is an instance method without parameters that returns nothing, and can be private. Any
/// other fails the load, naming it. A class can have several, which run in no particular order, those
/// of its superclasses first. An overridden one runs once.
///
/// It can be in the class of a config, of a section, of a custom data type or of a record, also one
/// that is the element of a list, set or array. The sections and values an object holds are checked
/// before the object. It doesn't run for a value read by a serializer of its own, which creates the
/// value itself. In a record it checks only what a load reads, where the compact constructor checks
/// every instance.
///
/// The load fails with an [IllegalArgumentException] that holds the message, after the path of a
/// section or the name of the field, and has what the method threw as its cause. As for an option
/// that can't be read, the fields keep the values read and the file is not written, nor is a migrated
/// one; a rejected record is not set. With [ACDefaultSettings#REPORT_ALL_ERRORS] each method that
/// fails is a problem of the [ConfigLoadException], and the methods of a config or section don't run
/// when one of its options, or of the sections in it, failed.
///
/// In a map of lists (`Map<String, List<Foo>>`) a method that rejects an element fails the load too.
/// A record's constructor that rejects one doesn't: the map then keeps that value as it was read, as
/// any value of a map that can't be converted.
///
/// An option missing from the file has the value its field holds. A section or value missing from it
/// is not read, so it is not checked. A dump checks the values being written only with
/// [ACDefaultSettings#VALIDATE_BEFORE_DUMP].
///
/// The method should only check: whether a value it sets reaches the file depends on whether the
/// load writes the file back. To check one value, use [Min], [Max], [OneOf], [Matches] or an
/// [AnnotationRule]. An obfuscator or shrinker must keep the method, as nothing calls it by name.
///
/// @author Ivan Pekov
/// @since 3.2.0
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Validate {}
