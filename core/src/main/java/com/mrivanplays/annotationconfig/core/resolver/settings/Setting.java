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
