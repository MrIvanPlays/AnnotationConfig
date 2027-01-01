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

import com.mrivanplays.annotationconfig.core.resolver.ConfigSchema;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.examples.ExampleConfig.SomethingToSerialize;
import com.mrivanplays.annotationconfig.json.JsonConfig;
import java.nio.file.Path;

/// Writes the JSON Schema of [ExampleConfig] to `examples/application-config.schema.json`. An
/// editor that knows it completes and checks the config while it is edited: in VS Code, a
/// `"$schema"` key in a JSON file, a `# yaml-language-server: $schema=...` comment in a YAML file
/// (with the YAML extension), or a `#:schema ...` comment in a TOML file (with Even Better TOML).
public class ExampleSchema {

    static void main() {
        // the same serializers and placeholders as when the config is written: a type with a
        // serializer of its own is described by its populateSchema, and the comments are the
        // descriptions
        SerializerRegistry.INSTANCE.registerSerializer(
                SomethingToSerialize.class, new ExampleConfig.SomethingToSerializeSerializer());
        ExampleLoadConfig.registerCommentPlaceholders();

        // the schema of the files this resolver writes; the config's values are the defaults
        ConfigSchema schema = JsonConfig.getConfigResolver().schema(new ExampleConfig());
        schema.write(Path.of("examples/application-config.schema.json"));

        // to have dumps reference it, so that an editor finds it without being configured, load or
        // dump with new Settings().put(ACDefaultSettings.SCHEMA_REFERENCE, "config.schema.json")
    }
}
