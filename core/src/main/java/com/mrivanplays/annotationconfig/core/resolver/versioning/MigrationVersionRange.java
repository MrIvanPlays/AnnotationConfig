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

package com.mrivanplays.annotationconfig.core.resolver.versioning;

import org.jspecify.annotations.NullMarked;

/// The versions a [MigrationStrategy] migrates between: it reads values of version [#from()] and
/// returns values of version [#to()]. A step may skip versions (`1 -> 3`).
///
/// @author Ivan Pekov
/// @since 3.1.0
@NullMarked
public sealed interface MigrationVersionRange permits MigrationVersionRangeImpl {

    /// Creates a range from version `from` to version `to`.
    ///
    /// @param from the version the migrated values are of, at least 1
    /// @param to the version the values are migrated to, greater than `from`
    /// @return version range
    /// @throws IllegalArgumentException if `from` is below 1 or `to` is not greater
    static MigrationVersionRange of(int from, int to) {
        return new MigrationVersionRangeImpl(from, to);
    }

    /// Returns the version the migrated values are of.
    ///
    /// @return version
    int from();

    /// Returns the version the values are migrated to.
    ///
    /// @return version
    int to();
}
