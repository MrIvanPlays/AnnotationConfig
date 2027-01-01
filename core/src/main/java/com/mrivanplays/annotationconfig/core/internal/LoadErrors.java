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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.ValidateException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.NestedReadException;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// The options one load could not read, collected with `REPORT_ALL_ERRORS` instead of stopping at
/// the first.
///
/// @hidden
@NullMarked
final class LoadErrors {

    private final List<ConfigLoadException.Problem> problems = new ArrayList<>();

    private final boolean collect;

    private final String source;

    /// Collects if `settings` turn `REPORT_ALL_ERRORS` on, else the first error is thrown.
    ///
    /// @param source what is loaded, for the message
    LoadErrors(Settings settings, String source) {
        this.source = source;
        this.collect = settings.getOrThrow(ACDefaultSettings.REPORT_ALL_ERRORS);
    }

    /// Collects `error`, which reading the option at `key` failed with, or throws a
    /// [ConfigLoadException] with it.
    void report(String key, @Nullable Object value, RuntimeException error) {
        if (error instanceof NestedReadException nested) {
            this.report(key + nested.path(), nested.value(), nested.failure());
            return;
        }
        this.problems.add(new ConfigLoadException.Problem(key, value, error));
        if (!this.collect) {
            this.throwIfAny();
        }
        if (error instanceof ValidateException) {
            for (Throwable other : error.getSuppressed()) {
                if (other instanceof ValidateException failure) {
                    this.problems.add(new ConfigLoadException.Problem(key, value, failure));
                }
            }
        }
    }

    /// How many problems were collected so far.
    int count() {
        return this.problems.size();
    }

    /// Throws a [ConfigLoadException] listing the collected problems, if there are any.
    void throwIfAny() {
        if (!this.problems.isEmpty()) {
            throw new ConfigLoadException(this.source, this.problems);
        }
    }
}
