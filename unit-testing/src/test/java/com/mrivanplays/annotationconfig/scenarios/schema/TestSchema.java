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

package com.mrivanplays.annotationconfig.scenarios.schema;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// The schema of a config in every format: the order and the nesting of its options follow the format's
/// settings. The rest of it is the same in every format: `core.TestSchemaGenerator` and
/// `core.TestConfigSchema` check it.
///
/// `SCHEMA_REFERENCE` makes a dump reference a schema the way each format's editors read.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
@SuppressWarnings("unused")
class TestSchema extends Scenario {

    private static Settings reference(String schema) {
        return new Settings().put(ACDefaultSettings.SCHEMA_REFERENCE, schema);
    }

    TestSchema(Format format) {
        super(format, "schema");
    }

    // <editor-fold desc="Options">

    @Test
    void theOrderAndTheNestingFollowTheFormat() {
        Map<?, ?> properties = (Map<?, ?>) Objects.requireNonNull(
                this.resolver.schema(new Options()).asMap().get("properties"));
        // .properties writes the fields in reverse and keeps a dotted key whole
        List<String> expected =
                this.format == Format.PROPERTIES ? List.of("server.name", "port") : List.of("port", "server");
        Assertions.assertEquals(expected, List.copyOf(properties.keySet()));
    }

    // </editor-fold>

    // <editor-fold desc="Options: subjects">

    static class Options {

        int port = 80;

        @Key("server.name")
        String name = "lobby";
    }

    // </editor-fold>

    // <editor-fold desc="Reference">

    @Test
    void theReferenceComesFirst() {
        // before the class comments and the version
        assertOutput("reference", dump(new Referenced(), reference("config.schema.json")));
    }

    @Test
    void loadingIgnoresTheReference() {
        Referenced written = new Referenced();
        written.port = 8080;
        Referenced read = loadText(new Referenced(), dump(written, reference("config.schema.json")));

        Assertions.assertEquals(8080, read.port);
    }

    @Test
    void aFileWrittenAgainKeepsTheReference(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config." + this.format.extension());
        Files.writeString(file, dump(new Limits(), reference("config.schema.json")));

        // the file has none of the options, so it is written again with them
        Settings settings = reference("config.schema.json").put(ACDefaultSettings.GENERATE_NEW_OPTIONS, true);
        this.resolver.load(new Referenced(), file, settings);

        Assertions.assertEquals(dump(new Referenced(), settings), Files.readString(file));
    }

    @Test
    void anOptionCantTakeTheKeyOfTheReference() {
        if (this.format != Format.JSON && this.format != Format.JSON5) {
            // the other formats reference the schema in a comment, which takes no key
            Assertions.assertDoesNotThrow(() -> dump(new SchemaKey(), reference("a.json")));
            return;
        }
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> dump(new SchemaKey(), reference("a.json")));

        Assertions.assertTrue(e.getMessage().contains("Duplicate key '$schema'"), e.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Reference: subjects">

    static class Limits {

        int rate = 5;
    }

    @Comment("The server's settings")
    @ConfigVersion(1)
    static class Referenced {

        int port = 25565;

        String motd = "hi";
    }

    static class SchemaKey {

        @Key("$schema")
        String schema = "mine";
    }

    // </editor-fold>
}
