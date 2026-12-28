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

    @Test
    void anEmptyUuidIsNoValue() {
        Assertions.assertNull(load(new Ids(), "id: \"\"\n").id);
    }

    @Test
    void anInvalidUuidIsRejected() {
        Throwable error = Assertions.assertThrows(RuntimeException.class, () -> load(new Ids(), "id: not-a-uuid\n"));
        while (error.getCause() != null && !(error instanceof IllegalArgumentException)) {
            error = error.getCause();
        }
        Assertions.assertTrue(error.getMessage().contains("'not-a-uuid'"), error.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="UUIDs: subjects">

    static class Ids {

        public UUID id = FIRST;
    }

    // </editor-fold>
}
