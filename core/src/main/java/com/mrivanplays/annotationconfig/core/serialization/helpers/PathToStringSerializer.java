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
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A [Path] serializer that writes paths as their text, always with `/` between the names, such as
/// `data/logs`, and reads them from it. So a relative path written on Windows is the same path on other systems,
/// where `data\logs` is the name of one file.
///
/// It is not registered by default. Register it for the [Path] fields of your configs before loading or
/// dumping them:
///
/// ```java
/// SerializerRegistry.INSTANCE.registerSerializer(Path.class, new PathToStringSerializer());
/// ```
///
/// Reading ignores surrounding spaces. An empty value is no value, and text that is not a path on the system
/// it is read on, as [Path#of(String,String...)] reads it, fails loading. On Windows, `\` is read as a
/// separator too. Relative paths stay relative, and whether the file exists is not checked.
///
/// The empty path (`Path.of("")`), which is the current directory, is written as `.`, as an empty value is
/// no value.
///
/// @see SerializerRegistry#registerSerializer(Class, FieldTypeSerializer)
/// @author Ivan Pekov
/// @since 3.2.0
@NullMarked
public final class PathToStringSerializer implements ContextFreeFieldTypeSerializer<Path> {

    /// Creates a path serializer.
    public PathToStringSerializer() {}

    @Override
    public @Nullable Path deserializeSimple(DataObject data) {
        String text = data.getSingleText();
        if (text == null) {
            return null;
        }
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("Invalid path '" + text + "': " + e.getReason(), e);
        }
    }

    @Override
    public DataObject serializeSimple(Path value) {
        // only the separator: on other systems than Windows, a name can have a backslash
        String text = value.toString().replace(value.getFileSystem().getSeparator(), "/");
        return new DataObject(text.isEmpty() ? "." : text);
    }

    /// {@inheritDoc}
    @Override
    public void populateSchema(Map<String, Object> schema) {
        schema.put("type", "string");
    }
}
