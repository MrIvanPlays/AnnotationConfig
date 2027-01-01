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

import java.util.Objects;
import org.jspecify.annotations.NullMarked;

/// Represents a builder of [DataObject]. Shall be used for multi value DataObject e.g.
/// [DataObject#isSingleValue()] returning `false`
///
/// @since 2.1.0
/// @author Ivan Pekov
@NullMarked
public final class DataObjectBuilder {

    private final DataObject object;

    /// Creates a new [DataObjectBuilder].
    public DataObjectBuilder() {
        this.object = new DataObject();
    }

    /// Creates a copy of the specified [DataObjectBuilder] `other`. The copy holds its own
    /// [DataObject], and the maps in it are copied too, so adding to one builder doesn't change the
    /// other. Other values, such as lists, are shared.
    ///
    /// @param other builder to copy
    public DataObjectBuilder(DataObjectBuilder other) {
        DataObject source = Objects.requireNonNull(other, "other").object;
        this.object = source.isSingleValue()
                ? new DataObject(source.getAsObject(), source.isImmutable())
                : new DataObject(source.getAsMap(), source.isImmutable());
    }

    /// Creates a new [DataObjectBuilder] from the specified [DataObject] `from`.
    ///
    /// @param from the data object to build from
    public DataObjectBuilder(DataObject from) {
        this.object = Objects.requireNonNull(from, "from");
    }

    /// Creates a new copy of this [DataObjectBuilder].
    ///
    /// @return copy
    public DataObjectBuilder copy() {
        return new DataObjectBuilder(this);
    }

    /// Binds the specified `value` to the specified `key`.
    ///
    /// @param key key to bind to
    /// @param value value to bind
    /// @return this instance for chaining
    public DataObjectBuilder with(String key, String value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        object.put(key, value);
        return this;
    }

    /// Binds the specified `value` to the specified `key`.
    ///
    /// @param key key to bind to
    /// @param value value to bind
    /// @return this instance for chaining
    public DataObjectBuilder with(String key, boolean value) {
        Objects.requireNonNull(key, "key");
        object.put(key, value);
        return this;
    }

    /// Binds the specified `value` to the specified `key`.
    ///
    /// @param key key to bind to
    /// @param value value to bind
    /// @return this instance for chaining
    public DataObjectBuilder with(String key, Number value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        object.put(key, value);
        return this;
    }

    /// Binds the specified [DataObjectBuilder]'s [DataObject] to the specified `key`.
    ///
    /// @param key key to bind to
    /// @param other value to bind
    /// @return this instance for chaining
    public DataObjectBuilder with(String key, DataObjectBuilder other) {
        return with(key, other.build());
    }

    /// Binds the specified [DataObject] to the specified `key`.
    ///
    /// @param key key to bind to
    /// @param object value to bind
    /// @return this instance for chaining
    public DataObjectBuilder with(String key, DataObject object) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(object, "object");
        this.object.putAll(key, object);
        return this;
    }

    /// Builds this [DataObjectBuilder] into a [DataObject].
    ///
    /// @return built object
    public DataObject build() {
        return object;
    }
}
