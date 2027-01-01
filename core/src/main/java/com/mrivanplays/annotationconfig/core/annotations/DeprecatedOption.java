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

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Marks an option that a better one replaced. It is still read and checked as before, so files
/// that have it keep working. Each load that finds it logs a warning with its path, [#since()] and
/// [#message()] (logger `com.mrivanplays.annotationconfig.deprecation`), or calls the handler set as
/// [ACDefaultSettings#DEPRECATION_HANDLER].
///
/// ```java
/// @DeprecatedOption(since = "2.4", message = "use 'limits.max-players'")
/// @Key("max-players")
/// private int maxPlayers = 20;
/// ```
///
/// A file without it doesn't miss it: it is not written back for it, and if it is a section, not
/// for the options of the section either. A dump leaves it out, but a file a load writes back keeps
/// it when it had it, with [#message()] as a comment below its own. A later dump of the config does
/// not know what the file had: copy the value into the option that replaces it when loading, so that
/// it is kept. The JSON Schema marks it `deprecated`, with the message as `deprecationMessage`.
/// Remove the option for good with a [ConfigVersion] migration.
///
/// Only the fields of a config and of `@ConfigObject` sections are options that can be deprecated:
/// on a field of a custom data type or a record component, it fails the first time the type is
/// read or written.
///
/// @author Ivan Pekov
/// @since 3.2.0
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface DeprecatedOption {

    /// The version of the application that deprecated the option, as free text, such as `"2.4"`.
    ///
    /// @return the version
    String since();

    /// What to use instead, in the language of the config's users, such as `"use 'max-players'"`.
    /// Empty for none.
    ///
    /// @return the message
    String message() default "";
}
