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

package com.mrivanplays.annotationconfig.core.resolver.settings;

import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a modifiable setting.
///
/// @param <T> value type held
/// @since 3.0.0
/// @author Ivan Pekov
@NullMarked
public interface Setting<T> {

    /// Create a new [Setting] instance.
    ///
    /// @param type class type representation of the setting
    /// @param <T> value type held
    /// @return new setting instance
    /// @since 3.1.0
    static <T> Setting<T> of(Class<T> type) {
        return of(null, type);
    }

    /// Create a new [Setting] instance.
    ///
    /// @param key key with which this setting is stored
    /// @param type class type representation of the setting
    /// @param <T> value type held
    /// @return new setting instance
    static <T> Setting<T> of(@Nullable String key, Class<T> type) {
        Objects.requireNonNull(type, "type");
        String settingKey = key == null ? type.getName() : key;
        return new Setting<>() {
            @Override
            public String key() {
                return settingKey;
            }

            @Override
            public Class<T> type() {
                return type;
            }

            // the same key and type: Settings stores values by the exact key
            @Override
            public boolean equals(@Nullable Object o) {
                if (this == o) {
                    return true;
                }
                return o instanceof Setting<?> setting
                        && settingKey.equals(setting.key())
                        && type.equals(setting.type());
            }

            @Override
            public int hashCode() {
                return 31 * settingKey.hashCode() + type.hashCode();
            }

            @Override
            public String toString() {
                return "Setting{key=" + settingKey + ", type=" + type.getName() + '}';
            }
        };
    }

    /// Returns the key with which this setting is associated.
    ///
    /// @return setting key
    String key();

    /// Returns the [Class] type this setting shall hold.
    ///
    /// @return value type this setting holds
    Class<T> type();

    /// Compares 2 `Setting` objects to check whether they are equal.
    ///
    /// @param o setting object
    /// @return whether equals
    @Override
    boolean equals(@Nullable Object o);

    /// Returns a hash code consistent with [#equals(Object)].
    ///
    /// @return hash code
    /// @since 3.1.0
    @Override
    int hashCode();
}
