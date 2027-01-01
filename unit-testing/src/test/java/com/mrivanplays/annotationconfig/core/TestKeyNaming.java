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

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/// How [Key.Naming] turns a field's name into its key.
@SuppressWarnings("unused")
class TestKeyNaming {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "fooBar, foo.bar",
        "serverMaxPlayers, server.max.players",
        "maxHTTPConnections, max.http.connections",
        "useHTTP, use.http",
        "URL, url",
        "MAX_SIZE, max_size",
        "server2Port, server2.port",
        "my_field, my_field",
        "a, a",
        "keyWins, custom",
    })
    void dottedSplitsTheFieldNameIntoWords(String field, String key) throws NoSuchFieldException {
        Assertions.assertEquals(key, AnnotationUtils.getKey(Dotted.class.getDeclaredField(field)));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"maxHTTPConnections, max-http-connections", "MAX_SIZE, max-size", "my_field, my-field"})
    void kebabCaseTurnsUnderscoresIntoHyphens(String field, String key) throws NoSuchFieldException {
        Assertions.assertEquals(key, AnnotationUtils.getKey(Kebab.class.getDeclaredField(field)));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"maxHTTPConnections, max_http_connections", "MAX_SIZE, max_size", "my_field, my_field"})
    void snakeCaseKeepsUnderscores(String field, String key) throws NoSuchFieldException {
        Assertions.assertEquals(key, AnnotationUtils.getKey(Snake.class.getDeclaredField(field)));
    }

    @Test
    void aSubclassDoesNotInheritTheStyle() throws NoSuchFieldException {
        Assertions.assertEquals("maxSize", AnnotationUtils.getKey(KebabChild.class.getDeclaredField("maxSize")));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"maxPlayers, max-players", "chatLimit, chat.limit", "useHTTP, useHTTP", "keyWins, custom"})
    void aFieldsOwnStyleWinsOverItsClasss(String field, String key) throws NoSuchFieldException {
        Assertions.assertEquals(key, AnnotationUtils.getKey(OwnStyles.class.getDeclaredField(field)));
    }

    @Test
    void aStyleOnAFieldNeedsNoneOnTheClass() throws NoSuchFieldException {
        Assertions.assertEquals("pos.x", AnnotationUtils.getKey(Position.class.getDeclaredField("posX")));
        Assertions.assertEquals("posZ", AnnotationUtils.getKey(Position.class.getDeclaredField("posZ")));
    }

    // <editor-fold desc="subjects">

    @Key.Naming(Key.Naming.Style.KEBAB_CASE)
    static class OwnStyles {

        int maxPlayers;

        @Key.Naming(Key.Naming.Style.DOTTED)
        int chatLimit;

        @Key.Naming(Key.Naming.Style.IDENTITY)
        int useHTTP;

        @Key("custom")
        @Key.Naming(Key.Naming.Style.DOTTED)
        int keyWins;
    }

    /// On a record component, the annotation goes to its field.
    record Position(@Key.Naming(Key.Naming.Style.DOTTED) int posX, int posZ) {}

    @Key.Naming(Key.Naming.Style.KEBAB_CASE)
    static class Kebab {

        int maxHTTPConnections;
        int MAX_SIZE;
        int my_field;
    }

    static class KebabChild extends Kebab {

        int maxSize;
    }

    @Key.Naming(Key.Naming.Style.SNAKE_CASE)
    static class Snake {

        int maxHTTPConnections;
        int MAX_SIZE;
        int my_field;
    }

    @Key.Naming(Key.Naming.Style.DOTTED)
    static class Dotted {

        int fooBar;

        int serverMaxPlayers;

        int maxHTTPConnections;

        int useHTTP;

        int URL;

        int MAX_SIZE;

        int server2Port;

        int my_field;

        int a;

        @Key("custom")
        int keyWins;
    }

    // </editor-fold>
}
