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

import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a resolver of dotted keys.
///
/// A dotted key is a key which is of type "a.b.c". This key resolver boxes it in a [Map] as such:
///
/// ```java
/// Map<String, Object> values = // ...
/// String key = "foo.bar.baz"; // say this is your key
/// Object val = // ...
/// Map<String, Object> bazMap = new LinkedHashMap<>();
/// bazMap.put("baz", val);
/// Map<String, Object> barMap = new LinkedHashMap<>();
/// barMap.put("bar", bazMap);
/// values.put("foo", barMap);
/// ```
///
/// Maps that already exist for the first parts of a key are reused, so keys that share their first
/// parts end up in one map.
///
/// This key resolver also handles non-dotted keys (i.e. keys with no ".") the same way
/// [KeyResolver#DEFAULT] does.
///
/// This is a singleton class; obtain the instance using [#getInstance()].
///
/// @author Ivan Pekov
/// @since 2.0.1
@NullMarked
public final class DottedResolver implements KeyResolver {

    private DottedResolver() {}

    /// Returns the instance of the [DottedResolver].
    ///
    /// @return instance
    public static DottedResolver getInstance() {
        return Holder.INSTANCE;
    }

    /// {@inheritDoc}
    @Override
    @SuppressWarnings("unchecked")
    @Nullable
    public Object unbox(String key, Map<String, @Nullable Object> values) {
        int end = key.indexOf('.');

        if (end == -1) {
            return values.get(key);
        }

        Map<String, @Nullable Object> currentMap = values;
        int start = 0;

        do {
            String part = key.substring(start, end);
            Object next = currentMap.get(part);

            // missing, or an explicit null, which counts as missing
            if (next == null) {
                return null;
            }

            if (!(next instanceof Map)) {
                // without the values, which can hold secrets
                throw new IllegalArgumentException(
                        "Can't read the key '" + key + "': '" + part + "' is a value, not a section");
            }

            currentMap = (Map<String, @Nullable Object>) next;
            start = end + 1;
            end = key.indexOf('.', start);
        } while (end != -1);

        return currentMap.get(key.substring(start));
    }

    /// {@inheritDoc}
    @Override
    @SuppressWarnings("unchecked")
    public void boxTo(String key, @Nullable Object value, Map<String, @Nullable Object> values) {
        int end = key.indexOf('.');

        if (end == -1) {
            values.put(key, value);
            return;
        }

        Map<String, @Nullable Object> currentMap = values;
        int start = 0;

        do {
            String part = key.substring(start, end);
            Object next = currentMap.get(part);

            if (next == null) {
                Map<String, @Nullable Object> newMap = new LinkedHashMap<>();
                currentMap.put(part, newMap);
                currentMap = newMap;
            } else if (next instanceof Map) {
                currentMap = (Map<String, @Nullable Object>) next;
            } else {
                throw new IllegalArgumentException(
                        "Can't write the key '" + key + "': '" + part + "' is a value, not a section");
            }

            start = end + 1;
            end = key.indexOf('.', start);
        } while (end != -1);

        String lastPart = key.substring(start);

        if (currentMap.containsKey(lastPart)) {
            throw new IllegalArgumentException("Duplicate key '" + key + "'");
        }

        currentMap.put(lastPart, value);
    }

    // <editor-fold desc="Holder">
    private static final class Holder {
        static final DottedResolver INSTANCE = new DottedResolver();
    }

    // </editor-fold>
}
