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
