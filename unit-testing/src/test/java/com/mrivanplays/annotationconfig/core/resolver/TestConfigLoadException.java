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

package com.mrivanplays.annotationconfig.core.resolver;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// [ConfigLoadException] outside of a load: loads that throw it are in the `validation` scenarios.
class TestConfigLoadException {

    private static ConfigLoadException exception() {
        // a value that can't be serialized, as a custom serializer's or a parser's may be
        Object value = new Object();
        return new ConfigLoadException(
                "the configuration",
                List.of(
                        new ConfigLoadException.Problem("port", value, new IllegalArgumentException("port")),
                        new ConfigLoadException.Problem("mode", "x", new IllegalArgumentException("mode"))));
    }

    @Test
    void theProblemsAreKeptInOrder() {
        ConfigLoadException e = exception();

        Assertions.assertEquals(
                List.of("port", "mode"),
                e.problems().stream().map(ConfigLoadException.Problem::key).toList());
        Assertions.assertEquals("x", e.problems().get(1).value());
        Assertions.assertEquals(2, e.getSuppressed().length);
    }

    @Test
    void itIsSerializedWithoutItsProblems() throws IOException, ClassNotFoundException {
        ConfigLoadException e = exception();

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(e);
        }
        ConfigLoadException read;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            read = (ConfigLoadException) in.readObject();
        }

        Assertions.assertEquals(e.getMessage(), read.getMessage());
        Assertions.assertEquals(List.of(), read.problems());
        // the causes of the problems are still there
        Assertions.assertEquals(2, read.getSuppressed().length);
    }

    @Test
    void itNeedsAProblem() {
        Assertions.assertThrows(
                IllegalArgumentException.class, () -> new ConfigLoadException("the configuration", List.of()));
    }
}
