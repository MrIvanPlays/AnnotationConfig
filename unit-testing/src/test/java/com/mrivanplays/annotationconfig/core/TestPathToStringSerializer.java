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

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.helpers.PathToStringSerializer;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestPathToStringSerializer extends YamlTesting {

    // <editor-fold desc="Paths">

    @Test
    void pathsAreWrittenWithSlashesAndReadBack() {
        // on Windows, Path#toString gives data\logs
        final String written = assertDump("""
            folder: "data/logs"

            files:
              - "../keys/server.jks"
              - "app.log"
            """, new Paths());
        Paths read = new Paths();
        read.folder = null;
        read.files = null;
        load(read, written);
        Assertions.assertEquals(new Paths().folder, read.folder);
        Assertions.assertEquals(new Paths().files, read.files);
    }

    @Test
    void anEmptyPathIsNoValue() {
        Assertions.assertNull(load(new Paths(), "folder: \"\"\n").folder);
        // so the current directory isn't written as one
        Assertions.assertEquals(
                ".", new PathToStringSerializer().serializeSimple(Path.of("")).getAsString());
    }

    @Test
    void anInvalidPathIsRejected() {
        // no system allows NUL in a path
        Throwable error = Assertions.assertThrowsExactly(
                IllegalArgumentException.class,
                () -> new PathToStringSerializer().deserializeSimple(new DataObject("a\u0000b")));
        Assertions.assertTrue(error.getMessage().startsWith("Invalid path 'a\u0000b': "), error.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Paths: subjects">

    static class Paths {

        @Serializer(PathToStringSerializer.class)
        public Path folder = Path.of("data", "logs");

        public List<@Serializer(PathToStringSerializer.class) Path> files =
                List.of(Path.of("..", "keys", "server.jks"), Path.of("app.log"));
    }

    // </editor-fold>
}
