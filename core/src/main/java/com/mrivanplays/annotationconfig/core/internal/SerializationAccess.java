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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What this package may do with the `serialization` package that is not its API: package-private
/// methods of [DataObject] and [SerializationContext], which [DataObject] hands over in its static
/// initialiser.
///
/// @hidden
@NullMarked
public final class SerializationAccess {

    private static final AtomicReference<@Nullable Access> ACCESS = new AtomicReference<>();

    private SerializationAccess() {}

    /// The package-private methods, implemented in the `serialization` package.
    public interface Access {

        /// What a writer gets of `data`, which the default serializer returned: its value, or its map,
        /// without a copy where the default serializer made the map. `data` must not be used afterwards.
        @Nullable
        Object writtenForm(DataObject data);

        /// The entries of `data` for reading only, without the copy of [DataObject#getAsMap()]: neither
        /// the map nor the maps in it may be changed. Empty for a single value.
        Map<String, @Nullable Object> mapView(DataObject data);

        /// A data object that holds `map` without copying it: `map`, and every map in it, must be held by
        /// nothing else.
        DataObject owning(Map<String, @Nullable Object> map);

        /// A context for `field` whose default value is `def`, as it is (not read from the field), and
        /// which [SerializationContext#originatesFromField()]: for a value of the field that has
        /// already been read.
        <T> SerializationContext<T> contextForField(
                Field field, @Nullable Object def, @Nullable Object annotatedConfig, @Nullable Settings settings);
    }

    /// Called once, by [DataObject] itself.
    ///
    /// @throws IllegalStateException if it was called before
    public static void init(Access access) {
        Objects.requireNonNull(access, "access");
        if (!ACCESS.compareAndSet(null, access)) {
            throw new IllegalStateException("Already initialized");
        }
    }

    public static Access get() {
        Access access = ACCESS.get();
        if (access != null) {
            return access;
        }
        // DataObject hands it over when it is initialised, which may not have happened yet. Done here
        // and not in a static initialiser of this class: two threads initialising the two classes in
        // opposite orders would wait for each other forever
        try {
            Class.forName(DataObject.class.getName(), true, DataObject.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        return Objects.requireNonNull(ACCESS.get(), "DataObject did not initialize the access");
    }
}
