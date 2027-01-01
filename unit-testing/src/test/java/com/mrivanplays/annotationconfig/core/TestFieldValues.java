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

import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// How values are read into fields: values read as no value, enums, and `@Multiline`.
class TestFieldValues extends YamlTesting {

    private static final String EMPTY_VALUES = """
        number: ""
        flag: ""
        boxed: ""
        text: ""
        """;

    // <editor-fold desc="Fields">

    @Test
    void anEmptyValueIsNoValueForOtherTypes() {
        EmptyValues config = load(new EmptyValues(), EMPTY_VALUES);
        // a primitive can't hold null, so it keeps its value; this threw an IllegalArgumentException
        Assertions.assertEquals(1, config.number);
        Assertions.assertTrue(config.flag);
        // SET_NULL, the default, sets the others to null
        Assertions.assertNull(config.boxed);
        // and text is a value of its own
        Assertions.assertEquals("", config.text);
        // USE_DEFAULT_VALUE keeps their value
        Settings useDefault =
                new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.USE_DEFAULT_VALUE);
        Assertions.assertEquals(2, load(new EmptyValues(), EMPTY_VALUES, useDefault).boxed);
    }

    @Test
    void multilineOnlyFitsStrings() {
        Assertions.assertThrowsExactly(IllegalArgumentException.class, () -> dump(new MultilineNumber()));
    }

    @Test
    void enumsAreReadCaseInsensitively() {
        Choices config = load(new Choices(), """
            enabled: false
            mode: SPECIAL
            special: FastMode
            """);
        Assertions.assertFalse(config.enabled);
        Assertions.assertEquals(Mode.SPECIAL, config.mode);
        Assertions.assertEquals(Mode.fastMode, config.special);
    }

    @Test
    void anUnknownEnumValueNamesTheEnumAndItsValues() {
        Throwable error = Assertions.assertThrows(RuntimeException.class, () -> load(new Choices(), "mode: nope\n"));
        while (error.getCause() != null && !(error instanceof IllegalArgumentException)) {
            error = error.getCause();
        }
        Assertions.assertTrue(error.getMessage().contains("Mode"), error.getMessage());
        // the constants are listed as they are written, not by toString(), which SPECIAL overrides
        Assertions.assertTrue(error.getMessage().contains("[fastmode, special]"), error.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Fields: subjects">

    enum Mode {
        fastMode,
        SPECIAL {
            @Override
            public String toString() {
                return "something else";
            }
        }
    }

    static class EmptyValues {

        public int number = 1;
        public boolean flag = true;
        public Integer boxed = 2;
        public String text = "aa";
    }

    static class MultilineNumber {

        @Multiline
        public int number = 1;
    }

    static class Choices {

        public boolean enabled = true;
        public Mode mode = Mode.fastMode;
        public Mode special = Mode.SPECIAL;
    }

    // </editor-fold>

    // <editor-fold desc="Custom data types">

    @Test
    void aDataTypeFieldReadAsAnEmptyValueIsSetToNull() {
        Data data = load(new WithData(), """
            data: {number: "", flag: "", boxed: "", decimal: "", boxedDouble: "", boxedFloat: ""}
            """).data;
        // an empty number is no value: a primitive keeps its value, SET_NULL sets the others to null
        Assertions.assertEquals(1, data.number);
        Assertions.assertTrue(data.flag);
        Assertions.assertEquals(1.5, data.decimal);
        Assertions.assertNull(data.boxed);
        Assertions.assertNull(data.boxedDouble);
        Assertions.assertNull(data.boxedFloat);
    }

    // </editor-fold>

    // <editor-fold desc="Custom data types: subjects">

    static class WithData {

        Data data = new Data();
    }

    static class Data {

        int number = 1;
        boolean flag = true;
        Integer boxed = 2;
        double decimal = 1.5;
        Double boxedDouble = 2.5;
        Float boxedFloat = 3.5f;

        public Data() {}
    }

    // </editor-fold>
}
