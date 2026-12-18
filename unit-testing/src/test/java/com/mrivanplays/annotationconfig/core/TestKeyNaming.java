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

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/// How [Key.Naming] turns a field's name into its key.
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

    @Test
    void aClassWithoutAStyleKeepsTheFieldName() throws NoSuchFieldException {
        Assertions.assertEquals("maxSize", AnnotationUtils.getKey(Plain.class.getDeclaredField("maxSize")));
    }

    @Test
    void identityKeepsTheFieldName() throws NoSuchFieldException {
        Assertions.assertEquals("useHTTP", AnnotationUtils.getKey(Identity.class.getDeclaredField("useHTTP")));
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

    @SuppressWarnings("unused")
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

    @SuppressWarnings("unused")
    @Key.Naming(Key.Naming.Style.KEBAB_CASE)
    static class Kebab {

        int maxHTTPConnections;
        int MAX_SIZE;
        int my_field;
    }

    @SuppressWarnings("unused")
    static class KebabChild extends Kebab {

        int maxSize;
    }

    @SuppressWarnings("unused")
    @Key.Naming(Key.Naming.Style.SNAKE_CASE)
    static class Snake {

        int maxHTTPConnections;
        int MAX_SIZE;
        int my_field;
    }

    record Plain(int maxSize) {}

    @Key.Naming(Key.Naming.Style.IDENTITY)
    record Identity(boolean useHTTP) {}

    @SuppressWarnings("unused")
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
