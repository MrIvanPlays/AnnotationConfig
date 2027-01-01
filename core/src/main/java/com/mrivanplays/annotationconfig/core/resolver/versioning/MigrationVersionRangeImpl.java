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

/// The only [MigrationVersionRange], created by [MigrationVersionRange#of].
@NullMarked
record MigrationVersionRangeImpl(int from, int to) implements MigrationVersionRange {

    MigrationVersionRangeImpl {
        if (from < 1) {
            throw new IllegalArgumentException("Versions start at 1, got " + from);
        }
        if (to <= from) {
            throw new IllegalArgumentException("A migration goes to a newer version, got " + from + " -> " + to);
        }
    }

    @Override
    public String toString() {
        return this.from + " -> " + this.to;
    }
}
