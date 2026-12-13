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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TestDataObjectGetters {

    @Test
    void getListKeepsSubclassesOfTheTypeAndSkipsNulls() {
        DataObject data = new DataObject(Arrays.asList(1, 2L, "text", null, 3.5));
        assertEquals(List.of(1, 2L, 3.5), data.getList(Number.class));
        assertEquals(List.of("text"), data.getList(String.class));
    }

    @Test
    void getAsCharReadsOneCharacterStrings() {
        assertEquals('a', new DataObject("a").getAsChar());
        assertEquals('b', new DataObject('b').getAsChar());
        assertThrows(IllegalArgumentException.class, () -> new DataObject("ab").getAsChar());
    }

    @Test
    void bigNumbersAreReadExactly() {
        String decimal = "0.1000000000000000055511151231257827";
        assertEquals(new BigDecimal(decimal), new DataObject(decimal).getAsBigDecimal());
        String integer = "123456789012345678901234567890";
        assertEquals(new BigInteger(integer), new DataObject(integer).getAsBigInteger());
    }

    @Test
    void numberGettersReadNumbersAsFieldsDo() {
        // a whole number that a format read as a decimal; the getters failed to parse "1.0" before
        assertEquals(1, new DataObject(1.0).getAsInt());
        assertEquals(2L, new DataObject(new BigDecimal("2.0")).getAsLong());
        assertEquals((short) 3, new DataObject("3.9").getAsShort());
        assertEquals((byte) 4, new DataObject(4.0f).getAsByte());
        assertEquals(BigInteger.valueOf(5), new DataObject(5.5).getAsBigInteger());
        assertEquals(2_000_000_000, new DataObject(2.0E9).getAsInt());
        assertEquals(0.1, new DataObject(new BigDecimal("0.1")).getAsDouble());
        assertEquals(3.11f, new DataObject(3.11f).getAsFloat());
        // no number is still an error
        assertThrows(NumberFormatException.class, () -> new DataObject("abc").getAsInt());
        assertThrows(NumberFormatException.class, () -> new DataObject("").getAsLong());
        assertThrows(NumberFormatException.class, () -> new DataObject((Object) null).getAsDouble());
    }

    @Test
    void wholeNumbersAreConvertedAsTheirTextIs() {
        // Gson and Jackson's TOML parser read numbers as BigDecimal, which is converted without its
        // text: cut at the decimal point, towards zero, as the text is
        assertEquals(8080, new DataObject(new BigDecimal("8080")).getAsInt());
        assertEquals(8080, new DataObject(new BigDecimal("8080.9")).getAsInt());
        assertEquals(-8080, new DataObject(new BigDecimal("-8080.9")).getAsInt());
        assertEquals(0, new DataObject(new BigDecimal("-0.5")).getAsInt());
        assertEquals(1000, new DataObject(new BigDecimal("1E+3")).getAsInt());
        assertEquals(0L, new DataObject(new BigDecimal("0E-10")).getAsLong());
        // other whole numbers too: YAML reads small integers as Integer, also for a long
        assertEquals(7L, new DataObject(7).getAsLong());
        assertEquals((byte) -128, new DataObject(-128).getAsByte());
        assertEquals((short) 32767, new DataObject(32767L).getAsShort());
        assertEquals(BigInteger.valueOf(12), new DataObject(new BigDecimal("12.7")).getAsBigInteger());
        // the ends of long's range, which go through the text
        assertEquals(Long.MIN_VALUE, new DataObject(Long.MIN_VALUE).getAsLong());
        assertEquals(Long.MAX_VALUE, new DataObject(new BigDecimal("9223372036854775807")).getAsLong());
        assertEquals(
                new BigInteger("123456789012345678901234567890"),
                new DataObject(new BigDecimal("123456789012345678901234567890.5")).getAsBigInteger());
    }

    @Test
    void wholeNumbersOutOfRangeFailAsTheirTextDoes() {
        assertSameFailure(
                () -> Integer.parseInt("2147483648"), () -> new DataObject(new BigDecimal("2147483648")).getAsInt());
        assertSameFailure(() -> Integer.parseInt("5000000000"), () -> new DataObject(5_000_000_000L).getAsInt());
        assertSameFailure(() -> Byte.parseByte("300"), () -> new DataObject(300).getAsByte());
        assertSameFailure(() -> Short.parseShort("-40000"), () -> new DataObject(-40000).getAsShort());
        assertSameFailure(
                () -> Long.parseLong("9223372036854775808"),
                () -> new DataObject(BigInteger.ONE.shiftLeft(63)).getAsLong());
    }

    /// `actual` fails as `expected` does, with the same message.
    private static void assertSameFailure(Runnable expected, Runnable actual) {
        NumberFormatException expectedFailure = assertThrows(NumberFormatException.class, expected::run);
        NumberFormatException actualFailure = assertThrows(NumberFormatException.class, actual::run);
        assertEquals(expectedFailure.getMessage(), actualFailure.getMessage());
    }

    @Test
    void getAsBooleanReadsYesAndOn() {
        assertTrue(new DataObject(true).getAsBoolean());
        assertTrue(new DataObject("TRUE").getAsBoolean());
        // yes and on were read as false before
        assertTrue(new DataObject("yes").getAsBoolean());
        assertTrue(new DataObject("On").getAsBoolean());
        assertFalse(new DataObject("no").getAsBoolean());
        assertFalse(new DataObject("off").getAsBoolean());
        // anything else is false, as it was
        assertFalse(new DataObject("ture").getAsBoolean());
    }

    @Test
    void anEmptyDataObjectIsAnEmptyMap() {
        DataObject empty = new DataObject();
        // it was a single value, null, and not empty before
        assertFalse(empty.isSingleValue());
        assertTrue(empty.isEmpty());
        assertEquals(Map.of(), empty.getAsMap());
        assertEquals(new DataObject(Map.of()), empty);
    }

    @Test
    void getAsMapOfASingleValueIsMutable() {
        Map<String, Object> map = new DataObject("value").getAsMap();
        map.put("key", 1);
        assertEquals(Map.of("key", 1), map);
    }
}
