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
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestProperties {

    private final ConfigResolver resolver = PropertyConfig.getConfigResolver();

    // <editor-fold desc="Lists">

    @Test
    void aValueWithACommaIsReadIntoAList() {
        // the array read from it used to become one element, "[Ljava.lang.Object;@..."
        WithList read = new WithList();
        resolver.loadFromString(read, "allowed-users=a, b\n");
        Assertions.assertEquals(List.of("a", "b"), read.users);
    }

    @Test
    void aCommaInAnElementSplitsIt() {
        // .properties has no quoting: an element with a comma is read as two
        String written = resolver.dumpToString(new WithList(List.of("a,b")));
        Assertions.assertEquals("allowed-users=a,b\n", written);
        WithList read = new WithList();
        resolver.loadFromString(read, written);
        Assertions.assertEquals(List.of("a", "b"), read.users);
    }

    @Test
    void anEmptyValueIsNoElements() {
        // as an empty list, set or array is written; every other format reads '' as one element
        EmptyValues read = new EmptyValues();
        resolver.loadFromString(read, "ports=\nunits=\nunitArray=\nnumbers=\n");
        Assertions.assertEquals(List.of(), read.ports);
        Assertions.assertEquals(Set.of(), read.units);
        Assertions.assertArrayEquals(new TimeUnit[0], read.unitArray);
        Assertions.assertArrayEquals(new int[0], read.numbers);
    }

    @Test
    void anEmptyValueIsStillAnEmptyString() {
        EmptyStrings read = new EmptyStrings();
        resolver.loadFromString(read, "text=\nany=\n");
        Assertions.assertEquals("", read.text);
        Assertions.assertEquals("", read.any);
    }

    @Test
    void aNestedListFailsToDump() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> resolver.dumpToString(new WithNestedList()));
        Assertions.assertEquals("'groups': .properties does not support nested arrays, maps or lists", e.getMessage());
    }

    @Test
    void aNullElementFailsToDump() {
        // it was written as the text "null", which read back as the string "null"
        Assertions.assertEquals(
                "'allowed-users': .properties does not support null elements",
                Assertions.assertThrows(
                                IllegalArgumentException.class,
                                () -> resolver.dumpToString(new WithList(Arrays.asList("a", null))))
                        .getMessage());
        Assertions.assertEquals(
                "'names': .properties does not support null elements",
                Assertions.assertThrows(
                                IllegalArgumentException.class, () -> resolver.dumpToString(new WithNullArrayElement()))
                        .getMessage());
    }

    @Test
    void anEmptyMapIsLeftOut() {
        // .properties has no maps: an empty one is left out as before, other formats write it
        Assertions.assertEquals("count=1\n", resolver.dumpToString(new WithEmptyMap()));
    }

    // </editor-fold>

    // <editor-fold desc="Lists: subjects">

    static class WithList {

        @Key("allowed-users")
        List<String> users;

        WithList() {
            this(List.of("x"));
        }

        WithList(List<String> users) {
            this.users = users;
        }
    }

    static class EmptyValues {

        List<Integer> ports = List.of(1);
        Set<TimeUnit> units = EnumSet.of(TimeUnit.SECONDS);
        TimeUnit[] unitArray = {TimeUnit.SECONDS};
        int[] numbers = {1};
    }

    static class EmptyStrings {

        String text = "x";
        Object any = "x";
    }

    static class WithNestedList {

        List<List<Integer>> groups = List.of(List.of(1, 2), List.of(3));
    }

    static class WithNullArrayElement {

        String[] names = {"a", null};
    }

    static class WithEmptyMap {

        Map<String, Integer> map = Map.of();
        int count = 1;
    }

    // </editor-fold>
}
