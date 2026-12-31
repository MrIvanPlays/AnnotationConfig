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

import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.Vector;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// Sets, single values and empty texts read into collections, and lists of data types with one field.
@SuppressWarnings("unused")
class TestCollectionFields extends YamlTesting {

    /// Runs `test`, with the serializer of [SingleField] registered if requested.
    private static void withSerializer(boolean register, Runnable test) {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        if (register) {
            registry.registerSerializer(SingleField.class, new SingleField.Serializer());
        }
        try {
            test.run();
        } finally {
            if (register) {
                registry.unregisterSerializer(SingleField.class);
            }
        }
    }

    // <editor-fold desc="List types">

    @Test
    void aListIsReadAsTheTypeOfItsField() {
        ListTypes config = load(new ListTypes(), """
                linked: [a, b]
                array: [c]
                deque: [d]
                collection: [e]
                """);
        Assertions.assertEquals(List.of("a", "b"), config.linked);
        Assertions.assertEquals(List.of("c"), config.array);
        Assertions.assertEquals("d", config.deque.peek());
        Assertions.assertEquals(List.of("e"), List.copyOf(config.collection));
        Assertions.assertEquals(config.linked, roundTrip(config, new ListTypes()).linked);
    }

    @Test
    void aListTypeThatIsNotCreatedIsRejected() {
        assertRejected(
                new OtherList(),
                "list: [a]\n",
                "'list'",
                "Can't read a java.util.Vector",
                "declare the field as a List, ArrayList or LinkedList");
    }

    @Test
    void aCollectionClassWithFieldsIsWrittenAsItsFields() {
        assertDump("""
            bag:
              label: "tools"
              size: 2
            """, new Bags());
    }

    @Test
    void anIterableObjectWithoutValuesIsLeftOut() {
        assertDump("port: 1\n", new Regions());
    }

    // </editor-fold>

    // <editor-fold desc="List types: subjects">

    static class Bags {

        Bag bag = new Bag();
    }

    static class Bag extends AbstractCollection<String> {

        String label = "tools";
        int size = 2;

        @Override
        @NullMarked
        public Iterator<String> iterator() {
            return List.of("hammer").iterator();
        }

        @Override
        public int size() {
            return 1;
        }
    }

    static class Regions {

        int port = 1;
        Region region = new Region();
    }

    static class Region implements Iterable<String> {

        String name;
        String owner;

        @Override
        @NullMarked
        public Iterator<String> iterator() {
            return Collections.emptyIterator();
        }
    }

    static class ListTypes {
        LinkedList<String> linked = new LinkedList<>(List.of("x"));
        ArrayList<String> array = new ArrayList<>(List.of("x"));
        Deque<String> deque = new LinkedList<>(List.of("x"));
        Collection<String> collection = List.of("x");
    }

    static class OtherList {
        Vector<String> list = new Vector<>(List.of("x"));
    }

    // </editor-fold>

    // <editor-fold desc="Arrays">

    @Test
    void anEmptyElementOfAPrimitiveArrayIsNamed() {
        assertRejected(new Numbers(), "numbers: [1, '']\n", "'numbers': No value for element 1 of int array");
    }

    // </editor-fold>

    // <editor-fold desc="Arrays: subjects">

    static class Numbers {

        int[] numbers = {1};
    }

    // </editor-fold>

    // <editor-fold desc="Sets">

    @Test
    void setsAreWrittenAsListsAndReadBack() {
        final String written = assertDump("""
            names:
              - "b"
              - "a"

            sorted:
              - 1
              - 2
              - 3

            units:
              - "seconds"
              - "minutes"

            items:
              - name: "a"
                amount: 1

            groups:
              odd:
                - 1
                - 3

            empty: []
            """, new Sets());
        Sets read = new Sets();
        read.names = Set.of("other");
        read.sorted = new TreeSet<>();
        read.units = EnumSet.noneOf(TimeUnit.class);
        read.items = Set.of();
        read.groups = Map.of();
        read.empty = Set.of("not", "empty");
        load(read, written);
        // in the order of the file
        Assertions.assertEquals(LinkedHashSet.class, read.names.getClass());
        Assertions.assertEquals(List.of("b", "a"), List.copyOf(read.names));
        Assertions.assertEquals(TreeSet.class, read.sorted.getClass());
        Assertions.assertEquals(List.of(1, 2, 3), List.copyOf(read.sorted));
        Assertions.assertEquals(EnumSet.of(TimeUnit.SECONDS, TimeUnit.MINUTES), read.units);
        Assertions.assertEquals(Set.of(new Item("a", 1)), read.items);
        Assertions.assertEquals(Map.of("odd", Set.of(1L, 3L)), read.groups);
        Assertions.assertEquals(
                Long.class, read.groups.get("odd").iterator().next().getClass());
        Assertions.assertEquals(Set.of(), read.empty);
    }

    @Test
    void setsLoadAndReadARepeatedElementOnce() {
        Sets config = load(new Sets(), """
            names: [y, x, y]
            sorted: [5, 4, 5]
            units: [hours, Minutes]
            items:
              - {name: x, amount: 7}
              - {name: x, amount: 7}
            groups: {even: [2, 2]}
            empty: [now]
            """);
        Assertions.assertEquals(List.of("y", "x"), List.copyOf(config.names));
        Assertions.assertEquals(List.of(4, 5), List.copyOf(config.sorted));
        // enum elements, read case-insensitively
        Assertions.assertEquals(EnumSet.of(TimeUnit.MINUTES, TimeUnit.HOURS), config.units);
        Assertions.assertEquals(Set.of(new Item("x", 7)), config.items);
        Assertions.assertEquals(Map.of("even", Set.of(2L)), config.groups);
        Assertions.assertEquals(Set.of("now"), config.empty);
    }

    @Test
    void aSetTypeThatIsNotCreatedIsRejected() {
        String message = rejected(new UnsupportedSet(), "foo: \"aabb\"\n");
        Assertions.assertTrue(message.contains("'foo': Can't read a " + CopyOnWriteArraySet.class.getName()), message);
        Assertions.assertTrue(message.contains("declare the field as a Set"), message);
    }

    // </editor-fold>

    // <editor-fold desc="Sets: subjects">

    public static class Item {

        public String name;
        public int amount;

        public Item() {}

        Item(String name, int amount) {
            this.name = name;
            this.amount = amount;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Item other && other.name.equals(name) && other.amount == amount;
        }

        @Override
        public int hashCode() {
            return name.hashCode() * 31 + amount;
        }

        @Override
        public String toString() {
            return "Item[" + name + ", " + amount + "]";
        }
    }

    static class Sets {

        public Set<String> names = new LinkedHashSet<>(List.of("b", "a"));
        public SortedSet<Integer> sorted = new TreeSet<>(List.of(3, 1, 2));
        public EnumSet<TimeUnit> units = EnumSet.of(TimeUnit.SECONDS, TimeUnit.MINUTES);
        public Set<Item> items = Set.of(new Item("a", 1));
        public Map<String, Set<Long>> groups = Map.of("odd", new LinkedHashSet<>(List.of(1L, 3L)));
        public Set<String> empty = Set.of();
    }

    static class UnsupportedSet {

        public CopyOnWriteArraySet<String> foo;
    }

    // </editor-fold>

    // <editor-fold desc="Single values">

    @Test
    void aSingleValueIsReadAsASetOfIt() {
        SingleValueSet config = load(new SingleValueSet(), "foo: \"aabb\"\n");
        Assertions.assertEquals(LinkedHashSet.class, config.foo.getClass());
        Assertions.assertEquals(Set.of("aabb"), config.foo);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "text",
                "number",
                "bool",
                "unit",
                "anyNumber",
                "texts",
                "textArray",
                "numbers",
                "numberArray",
                "units",
                "nested"
            })
    void aSectionIsNotReadAsAScalar(String option) {
        assertRejected(new Scalars(), option + ": {a: 1}\n", "Can't read the section {a=1} as a ", "single value");
        assertRejected(new Scalars(), option + ": {}\n", "Can't read the section {} as a ", "single value");
    }

    @Test
    void aSectionIsReadIntoTheObjectOfAScalarsSupertype() {
        Assertions.assertEquals(2, ((Level) load(new Ordered(), "level: {number: 2}\n").level).number);
    }

    // a list of single field objects is a list of plain values, with a serializer and without
    @ParameterizedTest(name = "with serializer: {0}")
    @ValueSource(booleans = {true, false})
    void listsOfSingleFieldObjects(boolean registerSerializer) {
        withSerializer(registerSerializer, () -> {
            assertDump("""
                objects:
                  - "foo"
                  - "bar"
                """, new SingleFieldList());
            SingleFieldList config = load(new SingleFieldList(), """
                objects:
                  - "baz"
                  - "aabb"
                """);
            Assertions.assertEquals(2, config.objects.size());
            Assertions.assertEquals("baz", config.objects.get(0).foo);
            Assertions.assertEquals("aabb", config.objects.get(1).foo);
        });
    }

    // </editor-fold>

    // <editor-fold desc="Single values: subjects">

    static class Scalars {

        String text = "a";
        int number = 1;
        Boolean bool = true;
        TimeUnit unit = TimeUnit.DAYS;
        Number anyNumber = 1;
        List<String> texts = List.of("a");
        String[] textArray = {"a"};
        List<Integer> numbers = List.of(1);
        int[] numberArray = {1};
        Set<TimeUnit> units = EnumSet.of(TimeUnit.DAYS);
        List<List<String>> nested = List.of(List.of("a"));
    }

    static class Ordered {

        Comparable<?> level = new Level();
    }

    static class Level implements Comparable<Level> {

        int number = 1;

        @Override
        public int compareTo(Level other) {
            return Integer.compare(this.number, other.number);
        }
    }

    static class SingleValueSet {

        public Set<String> foo;
    }

    static class SingleFieldList {

        List<SingleField> objects = List.of(new SingleField("foo"), new SingleField("bar"));
    }

    static class SingleField {

        String foo;

        public SingleField() {}

        SingleField(String foo) {
            this.foo = foo;
        }

        @NullMarked
        static class Serializer implements FieldTypeSerializer<SingleField> {

            @Override
            public SingleField deserialize(
                    DataObject data, SerializationContext<SingleField> context, AnnotationAccessor annotations) {
                return new SingleField(data.getAsString());
            }

            @Override
            public DataObject serialize(
                    SingleField value, SerializationContext<SingleField> context, AnnotationAccessor annotations) {
                return new DataObject(value.foo);
            }
        }
    }

    // </editor-fold>

    // <editor-fold desc="Empty texts">

    @Test
    void anEmptyTextIsNoEntries() {
        // as it is no elements in a list, set or array; it failed to load
        EmptyTexts config = load(new EmptyTexts(), "limits: ''\n");
        Assertions.assertEquals(Map.of(), config.limits);
        config.limits.put("added", 1);
    }

    @Test
    void anEmptyElementIsStillAnEmptyString() {
        EmptyTexts config = load(new EmptyTexts(), """
            names: ['']
            array: ['']
            texts:
              a: ''
            """);
        Assertions.assertEquals(List.of(""), config.names);
        Assertions.assertArrayEquals(new String[] {""}, config.array);
        Assertions.assertEquals(Map.of("a", ""), config.texts);
    }

    // </editor-fold>

    // <editor-fold desc="Empty texts: subjects">

    static class EmptyTexts {

        public Map<String, Integer> limits = new LinkedHashMap<>(Map.of("max", 1));
        public List<String> names = List.of("a");
        public String[] array = {"a"};
        public Map<String, String> texts = Map.of("a", "b");
    }

    // </editor-fold>
}
