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

import java.util.Collections;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// The only [MigrationResult], created by [MigrationResult#of].
@NullMarked
record MigrationResultImpl(
        Map<String, @Nullable Object> values,
        int fromVersion,
        int toVersion,
        boolean isConfigVersionMissing,
        Map<MigrationVersionRange, MigrationStrategy> steps)
        implements MigrationResult {

    MigrationResultImpl {
        // not the lists and maps in it: a load can set a field to one as it is
        values = Collections.unmodifiableMap(values);
        steps = Collections.unmodifiableMap(steps);
    }

    @Override
    public boolean hasMigrated() {
        return !this.steps.isEmpty();
    }
}
