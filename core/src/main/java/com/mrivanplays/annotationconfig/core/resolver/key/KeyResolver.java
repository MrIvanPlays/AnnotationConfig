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

package com.mrivanplays.annotationconfig.core.resolver.key;

import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a resolver of config keys, which boxes and unboxes them.
///
/// @author Ivan Pekov
/// @since 2.0.1
@NullMarked
public interface KeyResolver {

    /// The default key resolver used by AnnotationConfig: every key is a key of the root map.
    KeyResolver DEFAULT = new KeyResolver() {
        @Override
        public @Nullable Object unbox(String key, Map<String, @Nullable Object> values) {
            return values.get(key);
        }

        @Override
        public void boxTo(String key, @Nullable Object value, Map<String, @Nullable Object> values) {
            values.put(key, value);
        }
    };

    /// AnnotationConfig calls this method whenever it needs the value of the specified `key`.
    ///
    /// Don't modify the [Map] `values`: it holds the values that are being loaded.
    ///
    /// @param key the key of the value
    /// @param values the values to unbox it from
    /// @return value or null
    @Nullable
    Object unbox(String key, Map<String, @Nullable Object> values);

    /// AnnotationConfig calls this method whenever it needs to populate the specified [Map] `values`
    /// with the specified `value` and specified `key`.
    ///
    /// @param key the key of the value
    /// @param value the value to box
    /// @param values the place where the value shall be put
    void boxTo(String key, @Nullable Object value, Map<String, @Nullable Object> values);
}
