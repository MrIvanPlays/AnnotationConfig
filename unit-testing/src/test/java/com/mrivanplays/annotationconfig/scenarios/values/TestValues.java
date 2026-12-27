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

package com.mrivanplays.annotationconfig.scenarios.values;

import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// Values of every type a field can have, in every format: numbers, text, booleans, enums and dates.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestValues extends Scenario {

    private static final BigInteger HUGE = new BigInteger("123456789012345678901234567890");

    TestValues(Format format) {
        super(format, "values");
    }

    // <editor-fold desc="Numbers">

    @Test
    void numbersAreWrittenAndReadBack() {
        Numbers read = loadText(Numbers.zero(), assertDump("numbers", new Numbers()));
        Numbers expected = new Numbers();
        Assertions.assertEquals(expected.b, read.b);
        Assertions.assertEquals(expected.s, read.s);
        Assertions.assertEquals(expected.integer, read.integer);
        Assertions.assertEquals(expected.longValue, read.longValue);
        Assertions.assertEquals(expected.max, read.max);
        Assertions.assertEquals(expected.min, read.min);
        Assertions.assertEquals(expected.single, read.single);
        Assertions.assertEquals(expected.decimal, read.decimal);
        Assertions.assertEquals(expected.big, read.big);
        // YAML read it back as a double, 0.12345678901234568
        Assertions.assertEquals(expected.exact, read.exact);
        Assertions.assertEquals(expected.huge, read.huge);
    }

    @Test
    void numbersAreReadExactly() {
        // Gson reads every number as a double, whose text form uses an exponent from 10^7 on, and
        // Jackson's TOML parser before 2.23 dropped the first 9 digits of 19 digit integers
        Numbers config = load(Numbers.zero(), "exact-numbers");
        Assertions.assertEquals(2_000_000_000, config.integer);
        Assertions.assertEquals(9_007_199_254_740_993L, config.longValue);
        Assertions.assertEquals(Short.MIN_VALUE, config.s);
        Assertions.assertEquals(Long.MAX_VALUE, config.max);
        Assertions.assertEquals(-1_000_000_000_000_000_000L, config.min);
        Assertions.assertEquals(new BigDecimal("0.12345678901234567890"), config.exact);
        Assertions.assertEquals(new BigInteger("123456789012345678901234567890"), config.huge);
    }

    @Test
    void decimalsAreReadAsParsingTheirTextWould() {
        // parsers read decimals as BigDecimal or double, which is converted with doubleValue() /
        // floatValue() instead of through its text; both must give the same value, also when rounding
        String[] texts = {
            "0.1",
            "2.5",
            "0.12345678901234567890",
            "9007199254740993",
            "2.4703282292062328e-324",
            "1.7976931348623159e308",
            "3.4028236e38",
            "7.0064923216240862e-46",
            "-1e-400"
        };
        String template = text("decimal-template");
        for (String text : texts) {
            Floating config = loadText(new Floating(), template.replace("%s", text));
            Assertions.assertEquals(Double.parseDouble(text), config.decimal, text);
            Assertions.assertEquals(Float.parseFloat(text), config.single, text);
        }
    }

    @Test
    void aWholeNumberWithAnExponentIsReadAsItsValue() {
        // it is read as a double, whose text form is "2.0E9"; it used to be read as 2
        Assertions.assertEquals(2_000_000_000, load(new Floating(), "exponent").whole);
    }

    @Test
    void specialFloatsAreWrittenAndReadBack() {
        Assumptions.assumeTrue(this.format.has(Format.Feature.SPECIAL_FLOATS));
        final String written = assertDump("special-floats", new SpecialFloats());
        SpecialFloats read = new SpecialFloats();
        read.notANumber = 0;
        read.positiveInfinity = 0;
        read.negativeInfinity = 0;
        read.floatInfinity = 0;
        loadText(read, written);
        Assertions.assertTrue(Double.isNaN(read.notANumber));
        Assertions.assertEquals(Double.POSITIVE_INFINITY, read.positiveInfinity);
        Assertions.assertEquals(Double.NEGATIVE_INFINITY, read.negativeInfinity);
        Assertions.assertEquals(Float.POSITIVE_INFINITY, read.floatInfinity);
    }

    @Test
    void numbersInMapsAndListsAreWrittenAndReadBack() {
        // TOML writes integers beyond 64 bits as strings, .properties has no maps
        Assumptions.assumeTrue(this.format.has(Format.Feature.SECTIONS, Format.Feature.BIG_INTEGERS));
        // numbers in maps were read as doubles (1 came back as 1.0), and numbers in lists were written
        // as doubles, or as strings beyond the long range
        final String written = assertDump("untyped-numbers", new UntypedNumbers());
        UntypedNumbers read = new UntypedNumbers();
        read.map = Map.of();
        read.objects = List.of();
        read.integers = List.of();
        loadText(read, written);
        UntypedNumbers expected = new UntypedNumbers();
        Assertions.assertEquals(numbersAsDecimals(expected.map), numbersAsDecimals(read.map));
        Assertions.assertEquals(numbersAsDecimals(expected.objects), numbersAsDecimals(read.objects));
        Assertions.assertEquals(expected.integers, read.integers);
    }

    @Test
    void bigIntegersInMapsAreRead() {
        // TOML writes integers beyond 64 bits as strings, .properties has no maps
        Assumptions.assumeTrue(this.format.has(Format.Feature.SECTIONS, Format.Feature.BIG_INTEGERS));
        // values in maps were turned into ints, which threw beyond the int range
        UntypedNumbers config = load(new UntypedNumbers(), "untyped-numbers-read");
        Assertions.assertEquals(new BigDecimal(HUGE), numbersAsDecimals(config.map.get("big")));
        Assertions.assertEquals(BigDecimal.ONE, numbersAsDecimals(config.map.get("small")));
    }

    // </editor-fold>

    // <editor-fold desc="Text">

    @Test
    void textIsWrittenAndReadBack() {
        final String written = assertDump("text", new Text());
        Text read = new Text();
        read.plain = null;
        read.symbols = null;
        read.backslash = null;
        read.apostrophe = null;
        read.quotes = null;
        read.newline = null;
        read.tab = null;
        read.control = null;
        read.unicode = null;
        read.empty = null;
        read.character = ' ';
        read.nextLine = ' ';
        loadText(read, written);
        Text expected = new Text();
        Assertions.assertEquals(expected.plain, read.plain);
        Assertions.assertEquals(expected.symbols, read.symbols);
        Assertions.assertEquals(expected.backslash, read.backslash);
        Assertions.assertEquals(expected.apostrophe, read.apostrophe);
        Assertions.assertEquals(expected.quotes, read.quotes);
        Assertions.assertEquals(expected.newline, read.newline);
        Assertions.assertEquals(expected.tab, read.tab);
        Assertions.assertEquals(expected.control, read.control);
        Assertions.assertEquals(expected.unicode, read.unicode);
        // an empty string is a value, not a missing one
        Assertions.assertEquals("", read.empty);
        Assertions.assertEquals('x', read.character);
        Assertions.assertEquals('\u0085', read.nextLine);
    }

    @Test
    void numbersAndBooleansAreReadIntoTextFields() {
        // every format but .properties reads 2 as a number, and YAML reads "yes" as true
        Unquoted config = load(new Unquoted(), "unquoted-text");
        Assertions.assertEquals("2", config.version);
        Assertions.assertEquals("true", config.enabled);
    }

    @Test
    void multilineStringsAreWrittenAndReadBack() {
        final String written = assertDump("multiline", new MultilineText());
        MultilineText read = new MultilineText();
        read.text = null;
        read.tricky = null;
        loadText(read, written);
        Assertions.assertEquals(new MultilineText().text, read.text);
        Assertions.assertEquals(new MultilineText().tricky, read.tricky);
    }

    // </editor-fold>

    // <editor-fold desc="Booleans and enums">

    @Test
    void booleansAndEnumsAreWrittenAndReadBack() {
        // enums by name(), in lower case, not by the toString() that SPECIAL overrides
        final String written = assertDump("choices", new Choices());
        Choices read = new Choices();
        read.enabled = false;
        read.mode = null;
        read.special = null;
        loadText(read, written);
        Assertions.assertTrue(read.enabled);
        Assertions.assertEquals(Mode.fastMode, read.mode);
        Assertions.assertEquals(Mode.SPECIAL, read.special);
    }

    @Test
    void booleansReadYesAndNo() {
        Assertions.assertFalse(load(new Choices(), "enabled-no").enabled);
        Choices config = new Choices();
        config.enabled = false;
        // yes turned the option off before, in every format but YAML, which reads it as true itself
        Assertions.assertTrue(load(config, "enabled-yes").enabled);
    }

    // </editor-fold>

    // <editor-fold desc="Dates">

    @Test
    void datesAreWrittenAndReadBack() {
        Dates read = loadText(new Dates(), assertDump("dates", Dates.other()));
        Assertions.assertEquals(Dates.other().offsetDateTime, read.offsetDateTime);
        Assertions.assertEquals(Dates.other().localDateTime, read.localDateTime);
        Assertions.assertEquals(Dates.other().localTime, read.localTime);
        Assertions.assertEquals(Dates.other().days, read.days);
    }

    // </editor-fold>

    // <editor-fold desc="Numbers: subjects">

    enum Mode {
        fastMode,
        SPECIAL {
            @Override
            public String toString() {
                return "something else";
            }
        }
    }

    static class Numbers {

        public byte b = 1;
        public short s = 5;
        public int integer = -42;
        public long longValue = 1234567890123L;
        public long max = Long.MAX_VALUE;
        public long min = Long.MIN_VALUE;
        public float single = 3.11f;
        public double decimal = 2.5;
        public double big = 1e300;
        public BigDecimal exact = new BigDecimal("0.12345678901234567890");
        public BigInteger huge = new BigInteger("123456789012345678901234567890");

        static Numbers zero() {
            Numbers numbers = new Numbers();
            numbers.b = 0;
            numbers.s = 0;
            numbers.integer = 0;
            numbers.longValue = 0;
            numbers.max = 0;
            numbers.min = 0;
            numbers.single = 0;
            numbers.decimal = 0;
            numbers.big = 0;
            numbers.exact = BigDecimal.ZERO;
            numbers.huge = BigInteger.ZERO;
            return numbers;
        }
    }

    static class SpecialFloats {

        public double notANumber = Double.NaN;
        public double positiveInfinity = Double.POSITIVE_INFINITY;
        public double negativeInfinity = Double.NEGATIVE_INFINITY;
        public float floatInfinity = Float.POSITIVE_INFINITY;
    }

    static class UntypedNumbers {

        public Map<String, Object> map = map();
        public List<Object> objects = List.of(1, 2.5);
        public List<BigInteger> integers = List.of(HUGE);

        private static Map<String, Object> map() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("whole", 1);
            map.put("decimal", 2.5);
            // YAML read it back as the double 0.12345678901234568
            map.put("exact", new BigDecimal("0.12345678901234567890"));
            map.put("big", HUGE);
            return map;
        }
    }

    // </editor-fold>

    // <editor-fold desc="Dates: subjects">

    static class Dates {
        OffsetDateTime offsetDateTime = OffsetDateTime.MIN;
        LocalDateTime localDateTime = LocalDateTime.MIN;
        LocalTime localTime = LocalTime.MIN;
        List<LocalDate> days = List.of();

        static Dates other() {
            Dates dates = new Dates();
            dates.offsetDateTime = OffsetDateTime.parse("2026-01-02T03:04:05+02:00");
            dates.localDateTime = LocalDateTime.parse("2026-01-02T03:04:05.5");
            dates.localTime = LocalTime.parse("13:30:15");
            dates.days = List.of(LocalDate.parse("2026-01-02"), LocalDate.parse("2027-03-04"));
            return dates;
        }
    }

    // </editor-fold>

    // <editor-fold desc="Text: subjects">

    static class Floating {

        public double decimal = 0;
        public float single = 0;
        public int whole = 0;
    }

    static class Text {

        public String plain = "Hello world";
        public String symbols = "a=b & c<d> 'e' #f :g";
        public String backslash = "C:\\path\\to";
        public String apostrophe = "it's";
        public String quotes = "say \"hi\"";
        public String newline = "line1\nline2";
        public String tab = "a\tb";
        public String control = "bell\u0007";
        public String unicode = "café ☃";
        public String empty = "";
        public char character = 'x';
        // NEL, a YAML 1.1 line break: written as a plain YAML scalar, it was read back as a space
        public char nextLine = '\u0085';
    }

    static class Unquoted {

        String version = "1";
        String enabled = "auto";
    }

    static class MultilineText {

        @Multiline
        public String text = "first line\nsecond line\n";

        @Multiline
        public String tricky = "\"\"\" quotes \\ backslash\r\nend\"";
    }

    // </editor-fold>

    // <editor-fold desc="Booleans and enums: subjects">

    static class Choices {

        public boolean enabled = true;
        public Mode mode = Mode.fastMode;
        public Mode special = Mode.SPECIAL;
    }

    // </editor-fold>
}
