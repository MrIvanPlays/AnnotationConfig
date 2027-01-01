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

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NullMarked;

/// The registry of the [`migration strategies`][MigrationStrategy] of config classes that have a
/// [ConfigVersion].
///
/// Strategies are registered for the class that carries the annotation, one per version they
/// migrate from. Loading a file of version 1 into a class of version 3 uses the strategy from
/// version 1, then the one from the version that strategy migrates to, until version 3 is reached.
///
/// Register the strategies of a class before the first config of it is loaded. A class without any
/// strategy reads an older file without migrating it, and the file can then be replaced without the
/// migration: a dump, or a load with `GENERATE_NEW_OPTIONS` that adds a missing option, writes the
/// current version with only the values that were read, and makes no backup. Later loads count the
/// file as current, so the strategies are never applied to it. With
/// [ConfigVersion#requireMigration()] every load and dump fails instead while a strategy is missing.
///
/// The registry is safe to use from several threads: every method is atomic, and a load uses the
/// strategies that were registered when it started.
///
/// @author Ivan Pekov
/// @since 3.1.0
@NullMarked
@SuppressWarnings("unused") // for users of the library
public enum MigrationStrategies {
    INSTANCE;

    // per class, the strategies by the version they migrate from. The inner maps are never modified,
    // but replaced, so a load reads one consistent chain.
    private final Map<Class<?>, NavigableMap<Integer, Registered>> strategies = new ConcurrentHashMap<>();

    /// Registers `strategy` to migrate the files of `configClass` over `range`.
    ///
    /// Call it before a config of `configClass` is loaded: a file loaded before is read without
    /// migrating it, and may then be replaced in the current version (see [MigrationStrategies]).
    ///
    /// @param configClass the class that carries `@ConfigVersion`
    /// @param range the versions the strategy migrates between
    /// @param strategy the strategy
    /// @throws IllegalArgumentException if a strategy from `range.from()` is registered already
    public void registerStrategyFor(Class<?> configClass, MigrationVersionRange range, MigrationStrategy strategy) {
        Objects.requireNonNull(configClass, "configClass");
        Objects.requireNonNull(range, "range");
        Objects.requireNonNull(strategy, "strategy");
        this.strategies.compute(configClass, (type, registered) -> {
            if (registered != null && registered.containsKey(range.from())) {
                throw new IllegalArgumentException("A migration of "
                        + type.getName()
                        + " from version "
                        + range.from()
                        + " is already registered: "
                        + registered.get(range.from()).range());
            }
            NavigableMap<Integer, Registered> copy = registered == null ? new TreeMap<>() : new TreeMap<>(registered);
            copy.put(range.from(), new Registered(range, strategy));
            return Collections.unmodifiableNavigableMap(copy);
        });
    }

    /// Removes the strategy of `configClass` registered for `range`.
    ///
    /// @param configClass the class the strategy is registered for
    /// @param range the range it is registered for
    /// @throws IllegalArgumentException if no strategy is registered for that range
    public void unregisterStrategyFor(Class<?> configClass, MigrationVersionRange range) {
        Objects.requireNonNull(configClass, "configClass");
        Objects.requireNonNull(range, "range");
        this.strategies.compute(configClass, (type, registered) -> {
            Registered found = registered == null ? null : registered.get(range.from());
            if (found == null || !found.range().equals(range)) {
                throw new IllegalArgumentException("No migration of " + type.getName() + " is registered for " + range);
            }
            if (registered.size() == 1) {
                return null;
            }
            NavigableMap<Integer, Registered> copy = new TreeMap<>(registered);
            copy.remove(range.from());
            return Collections.unmodifiableNavigableMap(copy);
        });
    }

    /// Removes every strategy registered for `configClass`, if there are any.
    ///
    /// @param configClass the class the strategies are registered for
    public void unregisterStrategiesFor(Class<?> configClass) {
        Objects.requireNonNull(configClass, "configClass");
        this.strategies.remove(configClass);
    }

    /// Returns the strategies registered for `configClass`, by the version they migrate from.
    ///
    /// @param configClass the class the strategies are registered for
    /// @return the strategies, ordered by the version they migrate from; one snapshot of the
    ///   registry, which can't be modified
    public Map<MigrationVersionRange, MigrationStrategy> getStrategiesFor(Class<?> configClass) {
        Objects.requireNonNull(configClass, "configClass");
        NavigableMap<Integer, Registered> registered = this.strategies.get(configClass);
        if (registered == null) {
            return Collections.emptyMap();
        }
        Map<MigrationVersionRange, MigrationStrategy> ret = new LinkedHashMap<>();
        for (Registered entry : registered.values()) {
            ret.put(entry.range(), entry.strategy());
        }
        return Collections.unmodifiableMap(ret);
    }

    /// A registered strategy and its range.
    private record Registered(MigrationVersionRange range, MigrationStrategy strategy) {}
}
