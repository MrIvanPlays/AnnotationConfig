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

package com.mrivanplays.annotationconfig.examples;

import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategies;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationVersionRange;
import com.mrivanplays.annotationconfig.yaml.YamlConfig;
import java.io.File;

/// Registers the migrations of [ExampleVersionedConfig], then loads it, or writes the defaults if
/// there is no file yet.
///
/// A file of an older version is migrated when it is loaded: it is copied to
/// `versioned-config.yaml.v<version>.bak` next to it, then rewritten in the current version.
public class ExampleMigrateConfig {

    static void main() {
        // register the migrations before the first load: a file loaded without them is read as it
        // is, and a later dump would replace it in the current version without migrating it
        registerMigrations();

        ExampleVersionedConfig config = new ExampleVersionedConfig();
        YamlConfig.getConfigResolver().loadOrDump(config, new File("examples/versioned-config.yaml"));

        // do stuff with config ...
    }

    private static void registerMigrations() {
        MigrationStrategies migrations = MigrationStrategies.INSTANCE;

        // version 2 moved host and port into the section "network". The key resolver is the one of
        // the format the file is read in, so these lines work for YAML, JSON, TOML and .properties
        migrations.registerStrategyFor(
                ExampleVersionedConfig.class, MigrationVersionRange.of(1, 2), (values, keyResolver) -> {
                    values.renameDottedKey("host", "network.host", keyResolver);
                    values.renameDottedKey("port", "network.port", keyResolver);
                    return values;
                });

        // version 3 made the timeout a duration; it was a number of seconds
        migrations.registerStrategyFor(
                ExampleVersionedConfig.class, MigrationVersionRange.of(2, 3), (values, keyResolver) -> {
                    values.transformDottedKey("timeout", keyResolver, old -> old.getAsLong() + "s");
                    return values;
                });
    }
}
