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

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import org.jspecify.annotations.NullMarked;

/// A config with a version, written to `examples/versioned-config.yaml`. [ExampleMigrateConfig]
/// registers the migrations that bring files of older versions up to date.
///
/// Its options changed twice. Version 1 had them all at the top level, with the timeout in seconds:
///
/// ```yaml
/// host: "0.0.0.0"
/// port: 25565
/// timeout: 30
/// ```
///
/// Version 2 moved the host and the port into the section `network`, and version 3 made the timeout
/// a duration (`"30s"`).
@SuppressWarnings("unused")
@ConfigVersion(value = 3, comments = "The version of this file, used to update it. Don't change it.")
@NullMarked
public class ExampleVersionedConfig {

    @Comment("The address to bind to")
    @Key("network.host")
    private String host = "0.0.0.0";

    @Comment("The port to bind to")
    @Key("network.port")
    private int port = 25565;

    @Comment("How long to wait for a client, e.g. 30s or 2m")
    private String timeout = "30s";

    // getters would go here
}
