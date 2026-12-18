/// Migrating the files of a config with a [ConfigVersion]. A [MigrationStrategy] turns the values
/// of one version into those of a later one ([MigrationVersionRange]), and the strategies of a
/// config class are registered in [MigrationStrategies]. A loaded file of an older version goes
/// through them and is rewritten.
package com.mrivanplays.annotationconfig.core.resolver.versioning;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
