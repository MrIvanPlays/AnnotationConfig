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
        if (data.isEmpty() || !data.isSingleValue()) {
            throw new IllegalArgumentException("Illegal path to deserialize " + data);
        }
        String text = data.getAsString().trim();
        if (text.isEmpty()) {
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
