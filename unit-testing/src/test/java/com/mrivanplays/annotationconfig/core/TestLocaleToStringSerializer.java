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
import com.mrivanplays.annotationconfig.core.serialization.helpers.LocaleToStringSerializer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// [LocaleToStringSerializer], named with [Serializer] and not registered: `TestMapFields` needs [Locale] to
/// have no serializer.
class TestLocaleToStringSerializer extends YamlTesting {

    private static @Nullable Locale read(Object value) {
        return new LocaleToStringSerializer().deserializeSimple(new DataObject(value));
    }

    // <editor-fold desc="Locales">

    @Test
    void localesAreWrittenAsLanguageTagsAndReadBack() {
        final String written = assertDump("""
            locale: "en-US"

            list:
              - "bg-BG"
              - "zh-Hant-TW"
              - "no"
              - "und"
            """, new Locales());
        Locales read = new Locales();
        read.locale = null;
        read.list = null;
        load(read, written);
        Assertions.assertEquals(Locale.US, read.locale);
        Assertions.assertEquals(new Locales().list, read.list);
    }

    @Test
    void readingIgnoresCaseAndSurroundingSpaces() {
        Assertions.assertEquals(Locale.US, read(" EN-us "));
    }

    @Test
    void anEmptyLocaleIsNoValue() {
        Assertions.assertNull(load(new Locales(), "locale: \"\"\n").locale);
        Assertions.assertNull(read("  "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_US", "en-US-!!", "english", "bulgarian", "english (US)"})
    void anInvalidLocaleIsRejected(String text) {
        Throwable error = Assertions.assertThrows(IllegalArgumentException.class, () -> read(text));
        Assertions.assertEquals(
                "Invalid locale '" + text + "': expected a language tag, such as en or en-US", error.getMessage());
    }

    @Test
    void anInvalidLocaleFailsTheLoad() {
        Assertions.assertThrows(RuntimeException.class, () -> load(new Locales(), "locale: en_US\n"));
        // a boolean in YAML
        Assertions.assertThrows(RuntimeException.class, () -> load(new Locales(), "locale: no\n"));
    }

    @Test
    void aSectionIsRejected() {
        Throwable error = Assertions.assertThrows(IllegalArgumentException.class, () -> read(Map.of("language", "en")));
        Assertions.assertTrue(error.getMessage().startsWith("Illegal locale to deserialize "), error.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Locales: subjects">

    static class Locales {

        @Serializer(LocaleToStringSerializer.class)
        public Locale locale = Locale.US;

        public List<@Serializer(LocaleToStringSerializer.class) Locale> list = List.of(
                Locale.forLanguageTag("bg-BG"),
                Locale.forLanguageTag("zh-Hant-TW"),
                Locale.forLanguageTag("no"),
                Locale.ROOT);
    }

    // </editor-fold>
}
