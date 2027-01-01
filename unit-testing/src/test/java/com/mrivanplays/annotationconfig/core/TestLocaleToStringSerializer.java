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

import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.helpers.LocaleToStringSerializer;
import java.util.List;
import java.util.Locale;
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
