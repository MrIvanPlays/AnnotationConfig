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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// Records and other objects as the default serializer reads and writes them.
class TestObjectFields extends YamlTesting {

    // <editor-fold desc="Records">

    @Test
    void aMissingComponentKeepsItsValue() {
        // world-name is missing: it keeps its value in the record the field held, with every null read
        // handler, as a missing option does; until 3.1.2 it was null with SET_NULL, the default
        for (NullReadHandleOption option : NullReadHandleOption.values()) {
            Settings settings = new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, option);
            Records config = load(new Records(), "spawn: {x: 1, y: 2, z: 3.5, safe: false}\n", settings);
            Assertions.assertEquals(new Location("world", 1, 2, 3.5, false), config.spawn, option.name());
        }
    }

    @Test
    void anEmptyPrimitiveComponentKeepsItsValue() {
        // an empty number is no value, which keeps a primitive field's value; a component was 0
        Records config = load(new Records(), """
            spawn: {world-name: end, x: '', y: 2, z: 3.5, safe: false}
            home: {world-name: end, x: '', y: 2, z: 3.5, safe: false}
            """);
        Assertions.assertEquals(new Location("end", 20, 2, 3.5, false), config.spawn);
        Assertions.assertEquals(new Location("end", -1, 2, 3.5, false), config.home);
    }

    @Test
    void aComponentReadAsNullKeepsItsValue() {
        // a primitive one made the record's constructor fail with an IllegalArgumentException before;
        // until 3.1.2 the boxed one was null with SET_NULL
        Components config = load(new Components(), "held: {a: ~, b: ~, c: ~}\n");
        Assertions.assertEquals(new Component(3, true, 4), config.held);
    }

    @Test
    void aPrimitiveComponentWithoutAHeldRecordIsZero() {
        // an element of a list has no record whose values it could keep
        Components config = load(new Components(), "list: [{a: ~, b: ~, c: ~}]\n");
        Assertions.assertEquals(List.of(new Component(0, false, null)), config.list);
    }

    // </editor-fold>

    // <editor-fold desc="Records: subjects">

    record Component(int a, boolean b, @Nullable Integer c) {}

    static class Components {

        Component held = new Component(3, true, 4);
        List<Component> list = List.of();
    }

    record Location(@Key("world-name") String world, int x, int y, double z, boolean safe) {

        // records with more than one constructor are supported
        Location(String world) {
            this(world, 0, 0, 0, false);
        }
    }

    static class Records {

        @ConfigObject
        public Location spawn = new Location("world", 20, 2, 1.5, true);

        public Location home = new Location("nether", -1, 64, 3.0, false);
    }

    // </editor-fold>

    // <editor-fold desc="Types with one field">

    @Test
    void anEmptyConfigObjectInADataTypeKeepsItsValues() {
        // its fields are missing, which no null read handler applies to: the map was null with SET_NULL
        for (NullReadHandleOption option : NullReadHandleOption.values()) {
            Settings settings = new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, option);
            Nested config = load(new Nested(), "holder: {section: {}, several: {}}\n", settings);
            Assertions.assertEquals(Map.of("a", 1), config.holder.section.limits, option.name());
            Assertions.assertEquals(2, config.holder.several.b, option.name());
        }
    }

    @Test
    void aConfigObjectInADataTypeHasTheKeyOfItsOnlyField() {
        Nested config = new Nested();
        String written = assertDump("""
            holder:
              x: 1
              section:
                limits:
                  a: 1
              several:
                a: 1
                b: 2
            """, config);
        // the section was written without the key and read with it, so what it held was ignored
        Assertions.assertEquals(
                Map.of("a", 50),
                load(config, written.replace("limits:\n      a: 1", "limits:\n      a: 50")).holder.section.limits);
        // as 3.2.0 wrote it
        Assertions.assertEquals(
                Map.of("b", 2), load(config, "holder: {x: 1, section: {b: 2}}\n").holder.section.limits);
        Map<?, ?> holder = (Map<?, ?>) schemaOf(config).get("holder");
        Map<?, ?> section = (Map<?, ?>) ((Map<?, ?>) holder.get("properties")).get("section");
        Assertions.assertEquals(Set.of("limits"), ((Map<?, ?>) section.get("properties")).keySet());
    }

    @Test
    void aTypeWithOneFieldIsReadFromTheValueItIsWrittenAs() {
        OneField config = new OneField();
        final String written = assertDump("""
            id: 3

            ids:
              - 1
              - 2

            lists:
              -   - 1
                  - 2

            maps:
              - a: 1

            wrappers:
              - first: 1
                second: 2

            holders:
              - a: 1
            """, config);
        OneField read = new OneField();
        read.id = new Id(0);
        read.ids = new Id[0];
        read.lists = List.of();
        read.maps = List.of();
        read.wrappers = List.of();
        read.holders = List.of();
        load(read, written);
        Assertions.assertEquals(config.id, read.id);
        Assertions.assertArrayEquals(config.ids, read.ids);
        Assertions.assertEquals(config.lists, read.lists);
        Assertions.assertEquals(config.maps, read.maps);
        Assertions.assertEquals(config.wrappers, read.wrappers);
        Assertions.assertEquals(Map.of("a", 1), read.holders.getFirst().map);
    }

    @Test
    void aTypeWithOneFieldIsReadFromItsSection() {
        OneField config = load(new OneField(), """
            id: {value: 8}
            maps: [{values: {b: 2}}]
            wrappers: [{pair: {first: 3, second: 4}}]
            holders: [{map: {b: 2}}]
            """);
        Assertions.assertEquals(new Id(8), config.id);
        Assertions.assertEquals(List.of(new Numbers(Map.of("b", 2))), config.maps);
        Assertions.assertEquals(List.of(new Wrapper(new Pair(3, 4))), config.wrappers);
        Assertions.assertEquals(Map.of("b", 2), config.holders.getFirst().map);
    }

    @Test
    void emptyMapsKeepTheirPlaceInRecordsAndLists() {
        EmptyMaps config = new EmptyMaps();
        final String written = assertDump("""
            single:
              values: {}

            list:
              - a: 1
              - values: {}
              - b: 2

            pair:
              name: "test"
              counts: {}
            """, config);
        EmptyMaps read = new EmptyMaps();
        read.single = new Numbers(Map.of("old", 1));
        read.list = List.of();
        read.pair = new NamedCounts("old", Map.of(1, 2));
        load(read, written);
        Assertions.assertEquals(config.single, read.single);
        Assertions.assertEquals(config.list, read.list);
        Assertions.assertEquals(config.pair, read.pair);
    }

    @Test
    void aMapEntryWithTheFieldsKeyIsNotMistakenForTheField() {
        Matrices config = new Matrices();
        final String written = assertDump("""
            matrix:
              items:
                items:
                  a: 1
            """, config);
        Matrices read = new Matrices();
        read.matrix = new Matrix(Map.of());
        Assertions.assertEquals(config.matrix, load(read, written).matrix);
        config.matrix = new Matrix(Map.of("items", Map.of("a", 1), "other", Map.of("b", 2)));
        Assertions.assertEquals(config.matrix, roundTrip(config, read).matrix);
    }

    @Test
    void aSectionWithTheFieldsKeyIsNotMistakenForTheField() {
        SameKeys config = new SameKeys();
        final String written = assertDump("""
            pair:
              first:
                first: 1
                second: 2

            matrix:
              items:
                items:
                  items:
                    a: 1
            """, config);
        SameKeys read = new SameKeys();
        read.pair = new First(new Pair(0, 0));
        read.matrix = new Items2(new Matrix(Map.of()));
        load(read, written);
        Assertions.assertEquals(config.pair, read.pair);
        Assertions.assertEquals(config.matrix, read.matrix);
        // the schema has both forms only where a section can have the key
        Assertions.assertTrue(((Map<?, ?>) schemaOf(config).get("pair")).containsKey("anyOf"));
        Assertions.assertFalse(
                ((Map<?, ?>) ((Map<?, ?>) schemaOf(new OneField()).get("wrappers")).get("items")).containsKey("anyOf"));
    }

    @Test
    void aBareMapCanContainTheFieldsKey() {
        Matrices read = load(new Matrices(), "matrix: {items: {a: 1}, other: {b: 2}}\n");
        Assertions.assertEquals(Map.of("items", Map.of("a", 1), "other", Map.of("b", 2)), read.matrix.items);
        OneField config = load(new OneField(), "maps: [{values: 3}]\nholders: [{map: 4}]\n");
        Assertions.assertEquals(List.of(new Numbers(Map.of("values", 3))), config.maps);
        Assertions.assertEquals(Map.of("map", 4), config.holders.getFirst().map);
    }

    @Test
    void theSchemaAllowsBareAndWrappedMaps() {
        Map<?, ?> matrix = (Map<?, ?>) schemaOf(new Matrices()).get("matrix");
        List<?> choices = (List<?>) matrix.get("anyOf");
        Map<?, ?> section = (Map<?, ?>) choices.get(1);
        Assertions.assertEquals(Map.of("items", choices.getFirst()), section.get("properties"));
        Assertions.assertEquals(List.of("items"), section.get("required"));
        Assertions.assertEquals(Map.of("items", Map.of("items", Map.of("a", 1))), matrix.get("default"));
    }

    @Test
    void aRecordWithOneComponentReadAsNoValueKeepsIt() {
        for (String none : List.of("''", "{}")) {
            Assertions.assertEquals(new Id(3), load(new OneField(), "id: " + none + "\n").id);
        }
        assertRejected(new OneField(), "id: {value: [1]}\n", "[1]");
    }

    @Test
    void aSectionOfARecordWithOneComponentHasItsKey() {
        // a section doesn't hold the bare value of the component, so what it has is an unknown key
        Sections config =
                load(new Sections(), "record: {a: 5}\nshape: {type: Tagged, a: 5}\nshapes: [{type: Tagged}]\n");
        Assertions.assertEquals(new Numbers(Map.of("x", 1)), config.record);
        Assertions.assertEquals(new Tagged(Map.of("x", 1)), config.shape);
        Assertions.assertEquals(1, config.shapes.size());
        Assertions.assertNull(((Tagged) config.shapes.getFirst()).tags);
        Sections read = roundTrip(new Sections(), new Sections());
        Assertions.assertEquals(new Sections().shapes, read.shapes);
    }

    // </editor-fold>

    // <editor-fold desc="Types with one field: subjects">

    static class Nested {

        NestedHolder holder = new NestedHolder();
    }

    @SuppressWarnings("unused")
    static class NestedHolder {

        int x = 1;

        @ConfigObject
        OnlyLimits section = new OnlyLimits();

        @ConfigObject
        Several several = new Several();
    }

    @SuppressWarnings("unused")
    static class Several {

        int a = 1;

        int b = 2;
    }

    static class OnlyLimits {

        Map<String, Integer> limits = Map.of("a", 1);
    }

    record Id(int value) {}

    record Numbers(Map<String, Integer> values) {}

    record NamedCounts(String name, Map<Integer, Integer> counts) {}

    static class EmptyMaps {
        Numbers single = new Numbers(Map.of());
        List<Numbers> list = List.of(new Numbers(Map.of("a", 1)), single, new Numbers(Map.of("b", 2)));
        NamedCounts pair = new NamedCounts("test", Map.of());
    }

    record Matrix(Map<String, Map<String, Integer>> items) {}

    record First(Pair first) {}

    record Items2(Matrix items) {}

    static class SameKeys {
        First pair = new First(new Pair(1, 2));
        Items2 matrix = new Items2(new Matrix(Map.of("items", Map.of("a", 1))));
    }

    static class Matrices {
        Matrix matrix = new Matrix(Map.of("items", Map.of("a", 1)));
    }

    record Items(List<Integer> items) {}

    record Pair(int first, int second) {}

    record Wrapper(Pair pair) {}

    static class MapHolder {
        Map<String, Integer> map = Map.of("a", 1);
    }

    static class OneField {
        Id id = new Id(3);
        Id[] ids = {new Id(1), new Id(2)};
        List<Items> lists = List.of(new Items(List.of(1, 2)));
        List<Numbers> maps = List.of(new Numbers(Map.of("a", 1)));
        List<Wrapper> wrappers = List.of(new Wrapper(new Pair(1, 2)));
        List<MapHolder> holders = List.of(new MapHolder());
    }

    @Polymorphic
    sealed interface Shape permits Tagged {}

    record Tagged(Map<String, Integer> tags) implements Shape {}

    static class Sections {
        @ConfigObject
        Numbers record = new Numbers(Map.of("x", 1));

        Shape shape = new Tagged(Map.of("x", 1));
        List<Shape> shapes = List.of(new Tagged(Map.of("y", 2)));
    }

    // </editor-fold>

    // <editor-fold desc="Other objects">

    @Test
    void objectsAreWrittenAndReadBackByTheDefaultSerializer() {
        final String written = assertDump("""
            plain:
              foo: "foo string"
              bar: 1
              baz: 0.555

            without-empty-constructor:
              world: "world"
              x: 20
            """, new Objects());
        Objects read = new Objects();
        read.plain.foo = null;
        read.plain.bar = 0;
        read.plain.baz = 0;
        read.withoutEmptyConstructor = new WithoutEmptyConstructor("x", 0);
        load(read, written);
        Assertions.assertEquals("foo string", read.plain.foo);
        Assertions.assertEquals(1, read.plain.bar);
        Assertions.assertEquals(0.555, read.plain.baz);
        // a type without an empty constructor is filled in the instance the field holds
        Assertions.assertEquals("world", read.withoutEmptyConstructor.world);
        Assertions.assertEquals(20, read.withoutEmptyConstructor.x);
    }

    @Test
    void aSectionWhereAListIsExpectedIsOneElement() {
        // as any other single value is; it was read as the element type (a record) or as the list
        // type itself (an object), which failed
        ListsOfObjects config = load(new ListsOfObjects(), """
            locations: {world-name: end, x: 1, y: 2, z: 3.5, safe: false}
            plains: {foo: a, bar: 2, baz: 0.5}
            """);
        Assertions.assertEquals(List.of(new Location("end", 1, 2, 3.5, false)), config.locations);
        Assertions.assertEquals(1, config.plains.length);
        Assertions.assertEquals("a", config.plains[0].foo);
        Assertions.assertEquals(2, config.plains[0].bar);
    }

    // </editor-fold>

    // <editor-fold desc="Other objects: subjects">

    static class Objects {

        public Plain plain = new Plain("foo string", 1, 0.555);

        @Key("without-empty-constructor")
        public WithoutEmptyConstructor withoutEmptyConstructor = new WithoutEmptyConstructor("world", 20);
    }

    static class ListsOfObjects {

        List<Location> locations = List.of();

        Plain[] plains = {};
    }

    public static class Plain {

        private String foo;
        private int bar;
        private double baz;

        @SuppressWarnings("unused")
        public Plain() {}

        Plain(String foo, int bar, double baz) {
            this.foo = foo;
            this.bar = bar;
            this.baz = baz;
        }
    }

    @SuppressWarnings("FieldMayBeFinal")
    public static class WithoutEmptyConstructor {

        private String world;
        private int x;

        WithoutEmptyConstructor(String world, int x) {
            this.world = world;
            this.x = x;
        }
    }

    // </editor-fold>
}
