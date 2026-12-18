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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategies;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategy;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationVersionRange;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Brings the values read for a `@ConfigVersion` class up to its version with the registered
/// [`migration strategies`][MigrationStrategy], and copies a migrated file before it is rewritten.
///
/// @hidden
@NullMarked
final class ConfigMigrator {

    private static final System.Logger LOGGER = System.getLogger("com.mrivanplays.annotationconfig.migration");

    private ConfigMigrator() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// The checked `@ConfigVersion` of `type`, `null` if it has none.
    ///
    /// @throws IllegalArgumentException if the version is below 1 or the key is empty or dotted
    static @Nullable ConfigVersion versionOf(Class<?> type) {
        ConfigVersion version = ClassInfo.of(type).version();
        if (version == null) {
            return null;
        }
        if (version.value() < 1) {
            throw new IllegalArgumentException(
                    "@ConfigVersion of " + type.getName() + " must be at least 1, got " + version.value());
        }
        String key = version.key();
        if (key.isEmpty() || key.indexOf('.') >= 0) {
            throw new IllegalArgumentException("The key of @ConfigVersion of "
                    + type.getName()
                    + " must be neither empty nor dotted, got '"
                    + key
                    + "'");
        }
        return version;
    }

    /// Checks that the registered strategies lead from version 1 to the version of `type`, if its
    /// `@ConfigVersion` requires that. Every load and dump does, as both can write a file in the current
    /// version, and a missing step would otherwise be noticed only when an older file is loaded.
    ///
    /// @throws IllegalStateException if a step is missing
    static void checkRequired(Class<?> type) {
        ConfigVersion version = versionOf(type);
        if (version != null && version.requireMigration()) {
            Class<?> versionClass = versionClass(type);
            steps(
                    versionClass,
                    MigrationStrategies.INSTANCE.getStrategiesFor(versionClass),
                    1,
                    version.value(),
                    "older files",
                    ", and its @ConfigVersion requires every migration");
        }
    }

    /// The class that declares the `@ConfigVersion` of `type`, which has one.
    private static Class<?> versionClass(Class<?> type) {
        return Objects.requireNonNull(ClassInfo.of(type).versionClass(), "version class");
    }

    /// The strategies that migrate from version `from` to `current`, in order.
    ///
    /// @param source what is migrated, for the error message
    /// @param reason the end of the error message of a missing step
    /// @throws IllegalStateException if a step is missing or goes beyond `current`
    private static List<Map.Entry<MigrationVersionRange, MigrationStrategy>> steps(
            Class<?> versionClass,
            Map<MigrationVersionRange, MigrationStrategy> registered,
            int from,
            int current,
            String source,
            String reason) {
        Map<Integer, Map.Entry<MigrationVersionRange, MigrationStrategy>> byFrom = new HashMap<>();
        for (Map.Entry<MigrationVersionRange, MigrationStrategy> entry : registered.entrySet()) {
            byFrom.put(entry.getKey().from(), entry);
        }
        List<Map.Entry<MigrationVersionRange, MigrationStrategy>> steps = new ArrayList<>();
        int at = from;
        while (at < current) {
            Map.Entry<MigrationVersionRange, MigrationStrategy> step = byFrom.get(at);
            if (step == null) {
                throw new IllegalStateException("Cannot migrate "
                        + source
                        + " from version "
                        + from
                        + " to version "
                        + current
                        + ": no migration of "
                        + versionClass.getName()
                        + " from version "
                        + at
                        + " is registered"
                        + reason);
            }
            if (step.getKey().to() > current) {
                throw new IllegalStateException("The migration "
                        + step.getKey()
                        + " of "
                        + versionClass.getName()
                        + " goes beyond its version "
                        + current);
            }
            steps.add(step);
            at = step.getKey().to();
        }
        return steps;
    }

    /// Migrates `values`, read for `config`, to the version of its class.
    ///
    /// @param settings the settings the values are read with; their key resolver is passed to the
    ///   strategies
    /// @param source what the values were read from, for error messages
    /// @return the values to set the fields from: `values` itself if nothing was migrated
    /// @throws IllegalArgumentException if the version in the values is invalid or newer than the
    ///   class's
    /// @throws IllegalStateException if a strategy is missing on the way or fails, or if
    ///   the version requires every migration and one is not registered
    static Result migrate(Object config, Map<String, @Nullable Object> values, Settings settings, String source) {
        Class<?> type = config.getClass();
        checkRequired(type);
        ConfigVersion version = versionOf(type);
        // an empty file has no options to migrate: it misses all of them, the version included
        if (version == null || values.isEmpty()) {
            return new Result(values, 0, false);
        }
        String key = version.key();
        int current = version.value();
        Object stored = values.get(key);
        // a file written before the class had a version is version 1
        int fileVersion = stored == null ? 1 : parseVersion(stored, key, source);
        if (fileVersion > current) {
            throw new IllegalArgumentException(source
                    + " is of version "
                    + fileVersion
                    + ", newer than version "
                    + current
                    + " of "
                    + type.getName());
        }
        if (fileVersion == current) {
            return new Result(values, 0, stored == null);
        }

        Class<?> versionClass = versionClass(type);
        Map<MigrationVersionRange, MigrationStrategy> registered =
                MigrationStrategies.INSTANCE.getStrategiesFor(versionClass);
        if (registered.isEmpty()) {
            // the class migrates nothing: the values are read as they are, and the file is neither
            // copied nor rewritten. A chain with a step missing still fails below.
            LOGGER.log(
                    System.Logger.Level.WARNING,
                    "{0} is of version {1}, older than version {2} of {3}, but no migration of {4} is"
                            + " registered: it is read without migrating it",
                    source,
                    fileVersion,
                    current,
                    type.getName(),
                    versionClass.getName());
            return new Result(values, 0, false);
        }
        // the whole chain is found first, so a missing step fails before any strategy runs
        List<Map.Entry<MigrationVersionRange, MigrationStrategy>> steps =
                steps(versionClass, registered, fileVersion, current, source, "");

        // a mutable copy: the strategies can't change the values that were read, which can be the map
        // passed to load, or YAML values an alias shares. DataObject copies only the maps, and hands
        // out lists and arrays as they are
        DataObject tree = new DataObject(MapUtils.copyWithStringKeys(values, ConfigMigrator::copy));
        tree.remove(key);
        KeyResolver keyResolver = settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow();
        for (Map.Entry<MigrationVersionRange, MigrationStrategy> step : steps) {
            MigrationVersionRange range = step.getKey();
            DataObject migrated;
            try {
                migrated = step.getValue().apply(tree, keyResolver);
            } catch (RuntimeException e) {
                throw new IllegalStateException(
                        "The migration " + range + " of " + source + " failed: " + e.getMessage(), e);
            }
            //noinspection ConstantValue: a strategy written in Java can still return null
            if (migrated == null || migrated.isSingleValue()) {
                throw new IllegalStateException("The migration " + range + " of " + source + " returned no values");
            }
            tree = migrated;
        }
        return new Result(tree.getAsMap(), fileVersion, false);
    }

    /// A copy of `value` and of every map, list and array in it, at any depth; other values, which
    /// the parsers read as immutable ones, as they are.
    private static @Nullable Object copy(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            return MapUtils.copyWithStringKeys(map, ConfigMigrator::copy);
        }
        if (value instanceof List<?> list) {
            List<@Nullable Object> copy = new ArrayList<>(list.size());
            for (Object element : list) {
                copy.add(copy(element));
            }
            return copy;
        }
        if (value != null && value.getClass().isArray()) {
            // also one of primitives, which is no Object[]
            int length = Array.getLength(value);
            Object copy = Array.newInstance(value.getClass().getComponentType(), length);
            for (int i = 0; i < length; i++) {
                Array.set(copy, i, copy(Array.get(value, i)));
            }
            return copy;
        }
        return value;
    }

    /// The version `stored` under `key`: a whole number, also as text.
    private static int parseVersion(Object stored, String key, String source) {
        // .properties reads every value as text, the other parsers as numbers of their own types
        String text = stored instanceof Number || stored instanceof String ? stored.toString() : null;
        if (text != null) {
            try {
                int version = new BigDecimal(text.trim()).intValueExact();
                if (version >= 1) {
                    return version;
                }
            } catch (NumberFormatException | ArithmeticException e) {
                // invalid, as below
            }
        }
        throw new IllegalArgumentException("Invalid version '" + stored + "' under the key '" + key + "' of " + source);
    }

    /// Copies `path` to `<name>.v<version>.bak` next to it, or to `<name>.v<version>.bak.<n>` if that
    /// exists, keeping its attributes. The name doesn't end with the config's extension, so
    /// `resolveMultiple` doesn't read the copy.
    static void backup(Path path, int version) {
        // a loaded file, so not a root, which has no name
        String name = Objects.requireNonNull(path.getFileName(), "file name") + ".v" + version + ".bak";
        try {
            for (int n = 1; ; n++) {
                Path backup = path.resolveSibling(n == 1 ? name : name + "." + n);
                try {
                    // follows a symbolic link: the copy holds the content of the file it points to
                    Files.copy(path, backup, StandardCopyOption.COPY_ATTRIBUTES);
                    return;
                } catch (FileAlreadyExistsException e) {
                    // an older copy is kept, the next name is tried
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not back up " + path + " before migrating it", e);
        }
    }

    /// The values to set the fields from.
    ///
    /// @param fromVersion the version the values were migrated from; 0 if they were not migrated
    /// @param versionMissing whether the values are current but lack the version, so it is a missing
    ///   option
    record Result(Map<String, @Nullable Object> values, int fromVersion, boolean versionMissing) {

        boolean migrated() {
            return this.fromVersion != 0;
        }
    }
}
