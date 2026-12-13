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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/// How [Key.ToDotted] turns a field's name into its key.
class TestKeyToDotted {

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
        "plain, plain",
        "plainName, plainName",
    })
    void theFieldNameIsTurnedIntoADottedKey(String field, String key) throws NoSuchFieldException {
        Assertions.assertEquals(key, AnnotationUtils.getKey(Names.class.getDeclaredField(field)));
    }

    // <editor-fold desc="subjects">

    @SuppressWarnings("unused")
    static class Names {

        @Key.ToDotted
        int fooBar;

        @Key.ToDotted
        int serverMaxPlayers;

        @Key.ToDotted
        int maxHTTPConnections;

        @Key.ToDotted
        int useHTTP;

        @Key.ToDotted
        int URL;

        @Key.ToDotted
        int MAX_SIZE;

        @Key.ToDotted
        int server2Port;

        @Key.ToDotted
        int my_field;

        @Key.ToDotted
        int a;

        @Key.ToDotted
        @Key("custom")
        int keyWins;

        // without the annotation the name is kept
        int plain;
        int plainName;
    }

    // </editor-fold>
}
