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

package com.mrivanplays.annotationconfig.core.resolver.versioning;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import java.nio.file.Path;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What loading a file would migrate, returned by the dry run [ConfigResolver#dryMigrate(Object,Path)].
///
/// @author Ivan Pekov
/// @since 3.2.1
@NullMarked
public sealed interface MigrationResult permits MigrationResultImpl {

    /// Creates a result.
    ///
    /// @param values the values after the migration
    /// @param fromVersion the version the file is of
    /// @param toVersion the version of the config class
    /// @param isConfigVersionMissing whether the file holds no version
    /// @param steps the strategies that were applied, in order; empty if nothing was migrated
    /// @return migration result
    static MigrationResult of(
            Map<String, @Nullable Object> values,
            int fromVersion,
            int toVersion,
            boolean isConfigVersionMissing,
            Map<MigrationVersionRange, MigrationStrategy> steps) {
        return new MigrationResultImpl(values, fromVersion, toVersion, isConfigVersionMissing, steps);
    }

    /// Returns the values a load would set the fields from, with the keys as the format reads them.
    /// Migrated values don't hold the version; values that were not migrated are as they were read.
    ///
    /// @return values, in a map that can't be modified; the lists and maps in it are not protected
    Map<String, @Nullable Object> values();

    /// Returns the version the file is of: the one it holds, or 1 if it has values but holds none
    /// ([#isConfigVersionMissing()]). An empty or missing file has nothing to migrate, so it counts as
    /// current.
    ///
    /// @return version of the file, at most [#toVersion()]
    int fromVersion();

    /// Returns the version of the config class, [ConfigVersion#value()].
    ///
    /// @return version of the class
    int toVersion();

    /// Returns whether the file holds no version, which is also so for an empty or missing file.
    ///
    /// @return true if there is no version, false otherwise
    boolean isConfigVersionMissing();

    /// Returns whether a load would migrate the file. It wouldn't if the file is current, or if it is
    /// older ([#fromVersion()] is below [#toVersion()]) but no strategy is registered for the class.
    ///
    /// @return true if the values were migrated, false otherwise
    boolean hasMigrated();

    /// Returns the strategies that were applied, in the order they were.
    ///
    /// @return strategies by the versions they migrate between, which can't be modified; empty if
    ///   nothing was migrated
    Map<MigrationVersionRange, MigrationStrategy> steps();
}
