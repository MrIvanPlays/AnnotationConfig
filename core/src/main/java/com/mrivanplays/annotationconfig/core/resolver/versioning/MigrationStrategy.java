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

package com.mrivanplays.annotationconfig.core.resolver.versioning;

import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.util.function.BiFunction;
import org.jspecify.annotations.NullMarked;

/// One step of the migration of a config file to a newer version: it changes the values read from
/// the file before the fields of the config are set from them.
///
/// It gets every value of the file, without the version, as a mutable [DataObject], and the
/// [KeyResolver] the config is read with (its `KEY_RESOLVER` setting), and returns the values of
/// the newer version: the same data object changed, or a new one. Keys are the keys of the file as
/// the format read them: sections are nested data objects in YAML, JSON and TOML, while
/// `.properties` keeps dotted keys such as `server.port` flat. Pass the key resolver to
/// [DataObject#renameDottedKey(String,String,KeyResolver)] to move an option the same way in every
/// format:
///
/// ```
/// (values, keyResolver) -> {
///   values.renameDottedKey("server.port", "network.port", keyResolver);
///   values.transformDottedKey("network.timeout", keyResolver, old -> old.getAsLong() + "s");
///   values.removeDottedKey("chat.formatting", keyResolver);
///   return values;
/// }
/// ```
///
/// Values are of the types the format's parser reads, so use the getters of [DataObject]
/// ([DataObject#getAsInt()], ...) to read them.
///
/// Keys it doesn't move are kept, but only the keys of the config's fields are read, and the file
/// is rewritten from the fields: a strategy doesn't have to remove keys that are no longer used. The
/// exception is an old value where the new version has a section, such as `chat.formatting: true` when there
/// is a `chat.formatting.color` now, which fails the load: remove it with
/// [DataObject#removeDottedKey(String,KeyResolver)], or move it into the section with
/// [DataObject#renameDottedKey(String,String,KeyResolver)].
///
/// @author Ivan Pekov
/// @since 3.1.0
/// @see MigrationStrategies
@NullMarked
@FunctionalInterface
public interface MigrationStrategy extends BiFunction<DataObject, KeyResolver, DataObject> {}
