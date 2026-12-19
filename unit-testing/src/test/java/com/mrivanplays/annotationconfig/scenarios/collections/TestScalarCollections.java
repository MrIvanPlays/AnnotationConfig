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

package com.mrivanplays.annotationconfig.scenarios.collections;

import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// Lists, sets and arrays of scalars and enums, in every format, also those without sections:
/// .properties writes them as a value with commas.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestScalarCollections extends Scenario {

    TestScalarCollections(Format format) {
        super(format, "collections");
    }

    @Test
    void scalarCollectionsAreWrittenAndReadBack() {
        final String written = assertDump("scalar-collections", new ScalarCollections());
        ScalarCollections read = new ScalarCollections();
        read.names = List.of("other");
        read.ports = Set.of();
        read.units = new TimeUnit[0];
        read.unitList = List.of();
        read.empty = List.of("not", "empty");
        read.emptyArray = new String[] {"not", "empty"};
        read.noNumbers = new int[] {1};
        loadText(read, written);
        Assertions.assertEquals(List.of("a", "b"), read.names);
        Assertions.assertEquals(LinkedHashSet.class, read.ports.getClass());
        Assertions.assertEquals(List.of(80, 443), List.copyOf(read.ports));
        Assertions.assertArrayEquals(new TimeUnit[] {TimeUnit.SECONDS, TimeUnit.MINUTES}, read.units);
        Assertions.assertEquals(List.of(TimeUnit.HOURS), read.unitList);
        Assertions.assertEquals(List.of(), read.empty);
        Assertions.assertArrayEquals(new String[0], read.emptyArray);
        Assertions.assertArrayEquals(new int[0], read.noNumbers);
    }

    @Test
    void anEmptyTextIsNoElements() {
        // in every format, as .properties writes an empty list, set or array; until 3.2.0 every other
        // format read it as one empty element
        ScalarCollections config = load(new ScalarCollections(), "empty-texts");
        Assertions.assertEquals(List.of(), config.names);
        Assertions.assertEquals(Set.of(), config.ports);
        Assertions.assertArrayEquals(new String[0], config.emptyArray);
    }

    @Test
    void aSingleEnumIsReadAsOneElement() {
        ScalarCollections config = load(new ScalarCollections(), "single-enums");
        Assertions.assertArrayEquals(new TimeUnit[] {TimeUnit.DAYS}, config.units);
        // a single value of a type that isn't scalar failed to load into a list
        Assertions.assertEquals(List.of(TimeUnit.DAYS), config.unitList);
    }

    @Test
    void arraysAreWrittenAndReadBack() {
        final String written = assertDump("arrays", new ArrayTypes());
        ArrayTypes read = new ArrayTypes();
        read.charArray = new char[0];
        read.boolArray = new boolean[0];
        read.intArray = new int[0];
        read.bigInteger = new BigInteger[0];
        read.bigDecimal = new BigDecimal[0];
        read.stringArray = new String[0];
        loadText(read, written);
        ArrayTypes expected = new ArrayTypes();
        Assertions.assertArrayEquals(expected.charArray, read.charArray);
        Assertions.assertArrayEquals(expected.boolArray, read.boolArray);
        Assertions.assertArrayEquals(expected.intArray, read.intArray);
        Assertions.assertArrayEquals(expected.bigInteger, read.bigInteger);
        Assertions.assertArrayEquals(expected.bigDecimal, read.bigDecimal);
        Assertions.assertArrayEquals(expected.stringArray, read.stringArray);
    }

    @Test
    void arraysLoad() {
        ArrayTypes config = load(new ArrayTypes(), "arrays-read");
        Assertions.assertArrayEquals(new int[] {1, 2, 3, 4, 5, 6}, config.intArray);
        Assertions.assertArrayEquals(new char[] {'d', 'e', 'f'}, config.charArray);
        Assertions.assertArrayEquals(new boolean[] {false, true, false}, config.boolArray);
        Assertions.assertArrayEquals(
                new BigInteger[] {BigInteger.valueOf(3), BigInteger.valueOf(4)}, config.bigInteger);
        Assertions.assertArrayEquals(
                new BigDecimal[] {new BigDecimal("5.6"), new BigDecimal("7.8")}, config.bigDecimal);
        Assertions.assertArrayEquals(new String[] {"europe", "is", "peaceful"}, config.stringArray);
    }

    // <editor-fold desc="subjects">

    static class ArrayTypes {

        char[] charArray = {'a', 'b', 'c'};
        boolean[] boolArray = {true, false, true};
        int[] intArray = {7, 8, 9, 10, 11, 12};
        BigInteger[] bigInteger = {BigInteger.valueOf(1), BigInteger.valueOf(2)};
        BigDecimal[] bigDecimal = {new BigDecimal("1.2"), new BigDecimal("3.4")};
        String[] stringArray = {"make", "america", "great", "again"};
    }

    static class ScalarCollections {

        public List<String> names = List.of("a", "b");
        public Set<Integer> ports = new LinkedHashSet<>(List.of(80, 443));
        public TimeUnit[] units = {TimeUnit.SECONDS, TimeUnit.MINUTES};
        public List<TimeUnit> unitList = List.of(TimeUnit.HOURS);
        public List<String> empty = List.of();
        public String[] emptyArray = {};
        public int[] noNumbers = {};
    }

    // </editor-fold>
}
