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

import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.util.List;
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
    void aDataTypeFieldReadAsNullOrMissingKeepsItsValue() {
        // as an option of a config does; a null was set with SET_NULL, the default
        for (String text : List.of("data: {number: ~, flag: ~, boxed: ~, decimal: 0.5}\n", "data: {decimal: 0.5}\n")) {
            Data data = load(new WithData(), text).data;
            Assertions.assertEquals(0.5, data.decimal);
            Assertions.assertEquals(1, data.number);
            Assertions.assertTrue(data.flag);
            Assertions.assertEquals(2, data.boxed);
        }
    }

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
