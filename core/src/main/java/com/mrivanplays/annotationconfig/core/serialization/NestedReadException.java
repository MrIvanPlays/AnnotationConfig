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

package com.mrivanplays.annotationconfig.core.serialization;

import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import java.io.Serial;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A value in the value of an option could not be read: an element of a list, a value of a map or a field of an
/// object. A load reports it as a [problem][ConfigLoadException.Problem] with its own path, such as
/// `servers[1].port`, its own value, and [#failure()] as the cause.
///
/// The library throws it for the values it reads. Throw it from the [FieldTypeSerializer] of a container of your
/// own for the values in it:
///
/// ```java
/// try {
///   value = serializer.deserialize(new DataObject(raw), context, annotations);
/// } catch (RuntimeException e) {
///   throw NestedReadException.at("." + key, raw, e);
/// }
/// ```
///
/// @author Ivan Pekov
/// @since 3.2.1
@NullMarked
public final class NestedReadException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String path;
    // not serialized: it can be of any type. Null once deserialized
    private final transient @Nullable Object value;
    private final RuntimeException failure;

    private NestedReadException(String path, @Nullable Object value, RuntimeException failure) {
        super((path.startsWith(".") ? path.substring(1) : path) + ": " + failure.getMessage(), failure);
        this.path = path;
        this.value = value;
        this.failure = failure;
    }

    /// The exception for `value`, which could not be read because of `failure`. If `failure` is one of these
    /// itself, for a value in `value`, the returned one is for that value, with `step` before its path.
    ///
    /// @param step where `value` is in the value that holds it: `[1]` for an element, `.port` for a field or the
    ///   value of a key
    /// @param value the value read from the file, as it is. Can be null
    /// @param failure why it could not be read
    /// @return the exception to throw
    public static NestedReadException at(String step, @Nullable Object value, RuntimeException failure) {
        Objects.requireNonNull(step, "step");
        Objects.requireNonNull(failure, "failure");
        return failure instanceof NestedReadException nested
                ? new NestedReadException(step + nested.path, nested.value, nested.failure)
                : new NestedReadException(step, value, failure);
    }

    /// Where the value is in the value of the option: `[1].port`.
    ///
    /// @return the path, to append to the key of the option
    public String path() {
        return this.path;
    }

    /// The value that could not be read, as it is in the file.
    ///
    /// @return the value; `null` too once this exception was deserialized
    public @Nullable Object value() {
        return this.value;
    }

    /// Why the value could not be read; never a [NestedReadException].
    ///
    /// @return the failure
    public RuntimeException failure() {
        return this.failure;
    }
}
