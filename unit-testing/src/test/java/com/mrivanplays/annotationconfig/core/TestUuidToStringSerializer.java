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

import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/// [UuidToStringSerializer], registered by this class for [UUID], which no other test class uses.
class TestUuidToStringSerializer extends YamlTesting {

    private static final UUID FIRST = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    @BeforeAll
    static void registerSerializer() {
        SerializerRegistry.INSTANCE.registerSerializer(UUID.class, new UuidToStringSerializer());
    }

    @AfterAll
    static void unregisterSerializer() {
        SerializerRegistry.INSTANCE.unregisterSerializer(UUID.class);
    }

    // <editor-fold desc="UUIDs">

    @Test
    void uuidsAreWrittenAsTextAndReadBack() {
        final String written = assertDump("id: \"123e4567-e89b-12d3-a456-426614174000\"\n", new Ids());
        Ids read = new Ids();
        read.id = null;
        load(read, written);
        Assertions.assertEquals(FIRST, read.id);
    }

    // </editor-fold>

    // <editor-fold desc="UUIDs: subjects">

    static class Ids {

        public UUID id = FIRST;
    }

    // </editor-fold>
}
