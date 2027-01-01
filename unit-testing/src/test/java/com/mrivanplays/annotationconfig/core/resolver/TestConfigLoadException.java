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

package com.mrivanplays.annotationconfig.core.resolver;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// [ConfigLoadException] outside of a load: loads that throw it are in `TestReportAllErrors`.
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
}
