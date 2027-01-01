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

package com.mrivanplays.annotationconfig.core.serialization.helpers;

import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A [UUID] serializer that writes UUIDs as their text, such as
/// `123e4567-e89b-12d3-a456-426614174000`, and reads them from it.
///
/// It is not registered by default. Register it for the [UUID] fields of your configs before
/// loading or dumping them:
///
/// ```java
/// SerializerRegistry.INSTANCE.registerSerializer(UUID.class, new UuidToStringSerializer());
/// ```
///
/// Reading ignores case and surrounding spaces. An empty value is no value, and text that is not a
/// UUID fails loading.
///
/// @see SerializerRegistry#registerSerializer(Class, FieldTypeSerializer)
/// @author Ivan Pekov
/// @since 3.1.1
@NullMarked
public final class UuidToStringSerializer implements ContextFreeFieldTypeSerializer<UUID> {

    /// Creates a UUID serializer.
    public UuidToStringSerializer() {}

    private static IllegalArgumentException invalid(String text, @Nullable Throwable cause) {
        return new IllegalArgumentException(
                "Invalid UUID '"
                        + text
                        + "': expected 32 hexadecimal digits in groups of 8-4-4-4-12, such as"
                        + " 123e4567-e89b-12d3-a456-426614174000",
                cause);
    }

    @Override
    public @Nullable UUID deserializeSimple(DataObject data) {
        String text = data.getSingleText();
        if (text == null) {
            return null;
        }
        // UUID#fromString also takes shortened groups, such as 1-2-3-4-5
        if (text.length() != 36) {
            throw invalid(text, null);
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            throw invalid(text, e);
        }
    }

    @Override
    public DataObject serializeSimple(UUID value) {
        return new DataObject(value.toString());
    }

    /// {@inheritDoc}
    ///
    /// @since 3.2.0
    @Override
    public void populateSchema(Map<String, Object> schema) {
        schema.put("type", "string");
        // not the format "uuid": draft-07 doesn't have it, and an empty value is accepted
        schema.put("pattern", "^\\s*([0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})?\\s*$");
    }
}
