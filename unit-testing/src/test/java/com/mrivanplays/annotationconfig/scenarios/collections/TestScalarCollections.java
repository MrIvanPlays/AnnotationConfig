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
