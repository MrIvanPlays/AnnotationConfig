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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mrivanplays.annotationconfig.core.serialization.AdvancedEnumSerializer;
import org.junit.jupiter.api.Test;

class TestAdvancedEnumSerializer {

    private static final AdvancedEnumSerializer<Values> serializer = AdvancedEnumSerializer.forEnum(Values.class);

    private static Values deserialize(String input) {
        return serializer.deserializeSimple(input);
    }

    private static String serialize(Values input) {
        return serializer.serializeSimple(input).getAsString();
    }

    @Test
    void testSerialization() {
        assertEquals("accept all true", serialize(Values.ACCEPT_ALL_TRUE));
        assertEquals("true", serialize(Values.TRUE));
        assertEquals("tha cool", serialize(Values.THA_COOL));
    }

    @Test
    void testDeserializingNormal() {
        assertEquals(Values.ACCEPT_ALL_TRUE, deserialize("accept all true"));
        assertEquals(Values.ACCEPT_ALL_TRUE, deserialize("accept_all_true"));
        assertEquals(Values.ACCEPT_ALL_TRUE, deserialize("ACCEPT_ALL_TRUE"));
    }

    @Test
    void testDeserializingShuffled() {
        assertEquals(Values.DENY_ALL_TRUE, deserialize("all deny true"));
        assertEquals(Values.DENY_ALL_TRUE, deserialize("all true deny"));
        assertEquals(Values.DENY_ALL_TRUE, deserialize("true deny all"));
        assertEquals(Values.FALSE, deserialize("false"));
        assertEquals(Values.DENY_ALL_TRUE, deserialize("true all deny"));
        assertEquals(Values.DENY_ALL_TRUE, deserialize("deny true all"));
        assertEquals(Values.DENY_ALL_BOTH, deserialize("deny all both"));
        assertEquals(Values.ACCEPT_ALL_FALSE, deserialize("accept_all false"));
        assertEquals(Values.ACCEPT_ALL_FALSE, deserialize("all_accept false"));
        assertEquals(Values.ACCEPT_ALL_FALSE, deserialize("accept_false all"));
        assertEquals(Values.ACCEPT_ALL_BOTH, deserialize("all accept_both"));
        assertEquals(Values.DENY_ALL_FALSE, deserialize("deny_false all"));
    }

    @Test
    void eachWordOfAConstantIsMatchedOnce() {
        // "deny" matched DENY twice, so three words matched the three of DENY_ALL_TRUE
        assertNull(deserialize("deny deny true"));
    }

    @Test
    void repeatedSeparatorsAreIgnored() {
        assertEquals(Values.ACCEPT_ALL_TRUE, deserialize("accept  all  true"));
        assertEquals(Values.DENY_ALL_TRUE, deserialize("true__deny all"));
    }

    @Test
    void testDeserializingError() {
        assertNull(deserialize(null));
        assertNull(deserialize("something"));
        assertNull(deserialize("deny aa bb cc"));
    }

    @Test
    void theWordsInOrderComeBeforeAnyOtherOrder() {
        AdvancedEnumSerializer<Mixed> mixed = AdvancedEnumSerializer.forEnum(Mixed.class);
        // was read as Red_Blue
        assertEquals(Mixed.Blue_Red, mixed.deserializeSimple(mixed.serializeSimple(Mixed.Blue_Red)));
    }

    @Test
    void constantsThatReadAlikeAreWrittenWithTheirNames() {
        AdvancedEnumSerializer<Alike> alike = AdvancedEnumSerializer.forEnum(Alike.class);
        for (Alike constant : Alike.values()) {
            assertEquals(constant, alike.deserializeSimple(alike.serializeSimple(constant)));
        }
        assertEquals(Alike.VIP, alike.deserializeSimple("vip"));
    }

    enum Alike {
        Vip,
        VIP,
        A__B,
        A_B,
        C__D
    }

    enum Mixed {
        Red_Blue,
        Blue_Red
    }

    enum Values {
        ACCEPT_ALL_TRUE,
        ACCEPT_ALL_FALSE,
        ACCEPT_ALL_BOTH,
        DENY_ALL_FALSE,
        DENY_ALL_TRUE,
        DENY_ALL_BOTH,
        TRUE,
        FALSE,
        THA_COOL
    }
}
