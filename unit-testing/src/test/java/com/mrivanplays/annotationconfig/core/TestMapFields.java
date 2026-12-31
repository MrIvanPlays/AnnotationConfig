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
import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Properties;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// The keys of maps, which are read as their type, and the types of map fields.
@SuppressWarnings("unused")
class TestMapFields extends YamlTesting {

    // <editor-fold desc="Keys">

    @Test
    void enumKeysAreWrittenWithTheirNameAndReadIgnoringCase() {
        Ranks config = new Ranks();
        // not its toString(), which can't be read back
        assertDump("limits:\n  VIP: 10\n", config);
        Assertions.assertEquals(
                Map.of(Rank.VIP, 1, Rank.Admin, 2), load(config, "limits: {vip: 1, ADMIN: 2}\n").limits);
    }

    @Test
    void keysAreReadInNestedMapsAndBounds() {
        Nested<Map<Rank, Long>> config = load(new Nested<>(), """
            inMap: {a: {vip: 1}}
            inList: [{vip: 1}, {}]
            inArray: [{vip: 1}]
            wildcard: [{vip: {1: [2]}}]
            variable: {vip: 1}
            sorted: {a: {2: b, 1: a}}
            """);
        Map<Rank, Long> vip = Map.of(Rank.VIP, 1L);
        Assertions.assertEquals(Map.of("a", vip), config.inMap);
        Assertions.assertEquals(List.of(vip, Map.of()), config.inList);
        Assertions.assertArrayEquals(new Map<?, ?>[] {vip}, config.inArray);
        Assertions.assertEquals(List.of(Map.of(Rank.VIP, Map.of(1, List.of(2L)))), config.wildcard);
        Assertions.assertEquals(vip, config.variable);
        Assertions.assertEquals(TreeMap.class, ((Object) config.sorted.get("a")).getClass());
        Assertions.assertEquals(
                List.of(1, 2), List.copyOf(config.sorted.get("a").keySet()));
        Nested<Map<Rank, Long>> empty = new Nested<>();
        roundTrip(config, empty);
        Assertions.assertEquals(config.inMap, empty.inMap);
        Assertions.assertEquals(config.wildcard, empty.wildcard);
    }

    @Test
    void aTypeVariableInItsOwnBoundIsReadAtEveryDepth() {
        Recursive<?> config = load(new Recursive<>(), "tree: {vip: {admin: {}}}\n");
        Assertions.assertEquals(Map.of(Rank.VIP, Map.of(Rank.Admin, Map.of())), config.tree);
        assertDump("tree:\n  VIP:\n    Admin: {}\n", config);
    }

    @Test
    void keysInSectionsDataTypesAndRecords() {
        Holders config = load(new Holders(), """
            section: {limits: {vip: 1}}
            record: {limits: {2: a}, other: 3}
            records: [{limits: {4: b}, other: 5}]
            """);
        Assertions.assertEquals(Map.of(Rank.VIP, 1), config.section.limits);
        Assertions.assertEquals(new Levels(Map.of(2L, "a"), 3), config.record);
        Assertions.assertEquals(List.of(new Levels(Map.of(4L, "b"), 5)), config.records);
    }

    @Test
    void keysOfStringAndItsSupertypesStayText() {
        TextKeys config = load(new TextKeys(), """
            objects: {1: a}
            wildcard: {1: a}
            lower: {1: a}
            raw: {1: a}
            """);
        for (Map<?, ?> map : List.of(config.objects, config.wildcard, config.lower, config.raw)) {
            Assertions.assertEquals(Map.of("1", "a"), map);
        }
    }

    @Test
    void keysUseTheirSerializer() {
        SerializerRegistry.INSTANCE.registerSerializer(Tag.class, new Tag.Serializer());
        try {
            SerializedKeys config = new SerializedKeys();
            final String written = assertDump("""
                ids:
                  00000000-0000-0001-0000-000000000002: 1

                tags:
                  '#a': 2

                names:
                  b: 3

                levels:
                  '4': 5
                """, config);
            SerializedKeys read = new SerializedKeys();
            read.ids = Map.of();
            read.tags = Map.of();
            read.names = Map.of();
            read.levels = Map.of();
            load(read, written);
            Assertions.assertEquals(config.ids, read.ids);
            Assertions.assertEquals(config.tags, read.tags);
            Assertions.assertEquals(config.levels, read.levels);
            Assertions.assertEquals("b", read.names.keySet().iterator().next().name);
        } finally {
            SerializerRegistry.INSTANCE.unregisterSerializer(Tag.class);
        }
    }

    @Test
    void aKeyThatCantBeReadFailsTheLoad() {
        assertRejected(
                new Numbers(), "levels: {oops: a}\n", "'levels': Can't read the key 'oops' as a java.lang.Integer");
        assertRejected(new Numbers(), "levels: {'': a}\n", "Can't read the key ''", "it is no value");
        assertRejected(new Ranks(), "limits: {owner: 1}\n", "Can't read the key 'owner'", "[vip, admin]");
        // also in a map whose values are otherwise kept as they are read when they can't be converted
        assertRejected(new Nested<>(), "inMap: {a: {owner: 1}}\n", "Can't read the key 'owner'");
        assertRejected(new Unsupported(), "numbers: {1: a}\n", "Can't read the key '1' as a java.lang.Number");
        assertRejected(new Unsupported(), "lists: {a: 1}\n", "Can't read the key 'a'", "a key is a single value");
    }

    @Test
    void anExactEnumKeyTakesPrecedenceOverAnEarlierCaseInsensitiveMatch() {
        CaseKeys config = new CaseKeys();
        String written = assertDump("keys:\n  VIP: 1\n  vip: 2\n", config);
        CaseKeys read = new CaseKeys();
        read.keys.clear();
        Assertions.assertEquals(config.keys, load(read, written).keys);
        Assertions.assertEquals(Map.of(Code.VIP, 3), load(read, "keys: {Vip: 3}\n").keys);
    }

    @Test
    void enumValuesThatDifferOnlyByCaseKeepTheirs() {
        CaseValues config = new CaseValues();
        final String written = assertDump("values:\n  - \"VIP\"\n  - \"vip\"\n  - \"other\"\n", config);
        CaseValues read = new CaseValues();
        read.values = List.of();
        Assertions.assertEquals(config.values, load(read, written).values);
        Assertions.assertEquals(
                Map.of("type", "string", "enum", List.of("VIP", "vip", "other")),
                ((Map<?, ?>) schemaOf(config).get("values")).get("items"));
    }

    @Test
    void aKeyWithOneFieldMustStillBeASingleValue() {
        assertRejected(new WrappedKeys(), "lists: {a: 1}\n", "Can't read the key 'a'", "a key is a single value");
        assertRejected(new WrappedKeys(), "nested: {a: 1}\n", "Can't read the key 'a'", "a key is a single value");
        assertRejected(new WrappedKeys(), "arrays: {a: 1}\n", "Can't read the key 'a'", "a key is a single value");
        assertRejected(new WrappedKeys(), "maps: {'': 1}\n", "Can't read the key ''", "a key is a single value");
    }

    @Test
    void aSerializerCanReadAndWriteTheCollectionInAKey() {
        WrappedKeys config = new WrappedKeys();
        config.custom = Map.of(new CustomKey(List.of("a")), 1);
        WrappedKeys read = roundTrip(config, new WrappedKeys());
        Assertions.assertEquals(config.custom, read.custom);
    }

    @Test
    void aRepeatedKeyFailsTheLoad() {
        assertRejected(new Ranks(), "limits: {vip: 1, VIP: 2}\n", "'limits': The key 'VIP' is repeated");
        assertRejected(new Numbers(), "levels: {'1': a, '01': b}\n", "The key '01' is repeated");
    }

    @Test
    void aKeyThatIsNoSingleValueFailsTheDump() {
        Unsupported config = new Unsupported();
        config.lists = Map.of(List.of("a"), 1);
        assertNotWritten(config, "'lists': Can't write the key '[a]'", "a key is a single value");
        config = new Unsupported();
        config.points = Map.of(new Point(), 1);
        assertNotWritten(config, "'points': Can't write the key", "a key is a single value");
        config = new Unsupported();
        config.locales.put(null, 1);
        assertNotWritten(config, "'locales': Can't write the key 'null'");
        config = new Unsupported();
        config.locales.put(Locale.ENGLISH, 1);
        assertNotWritten(config, "'locales': Can't write the key 'en'", "java.util.Locale without a serializer");
    }

    @Test
    void everyKeyThatCantBeReadIsReported() {
        Settings settings = new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true);
        ConfigLoadException failure = Assertions.assertThrows(
                ConfigLoadException.class,
                () -> load(new Numbers(), "levels: {oops: a}\npositive: {0: a}\n", settings));
        Assertions.assertEquals(
                List.of("levels", "positive"),
                failure.problems().stream()
                        .map(ConfigLoadException.Problem::key)
                        .toList());
    }

    @Test
    void rulesCheckTheKeyRead() {
        Assertions.assertEquals(Map.of(5, "a"), load(new Numbers(), "positive: {5: a}\n").positive);
        // as text, its length was checked
        assertRejected(new Numbers(), "positive: {0: a}\n", "positive key '0'");
    }

    @Test
    void theSchemaListsTheConstantsOfAnEnumKey() {
        Assertions.assertEquals(
                Map.of("type", "string", "enum", List.of("VIP", "Admin")),
                ((Map<?, ?>) schemaOf(new Ranks()).get("limits")).get("propertyNames"));
        // a key is a text, so the type integer would reject every key
        Assertions.assertFalse(((Map<?, ?>) schemaOf(new Numbers()).get("positive")).containsKey("propertyNames"));
    }

    private static void assertNotWritten(Object config, String... parts) {
        String message = Assertions.assertThrows(IllegalArgumentException.class, () -> dump(config))
                .getMessage();
        for (String part : parts) {
            Assertions.assertTrue(message.contains(part), message);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Keys: subjects">

    enum Rank {
        VIP {
            @Override
            public String toString() {
                return "Very important";
            }
        },
        Admin
    }

    static class Ranks {
        Map<Rank, Integer> limits = Map.of(Rank.VIP, 10);
    }

    static class Nested<T extends Map<Rank, Long>> {
        Map<String, Map<Rank, Long>> inMap = Map.of();
        List<Map<Rank, Long>> inList = List.of();

        @SuppressWarnings("unchecked")
        Map<Rank, Long>[] inArray = new Map[0];

        List<? extends Map<? extends Rank, ? extends Map<Integer, List<Long>>>> wildcard = List.of();

        @SuppressWarnings("unchecked")
        T variable = (T) Map.<Rank, Long>of();

        Map<String, SortedMap<Integer, String>> sorted = Map.of();
    }

    static class Recursive<T extends Map<Rank, T>> {
        Map<Rank, T> tree = Map.of();
    }

    record Levels(Map<Long, String> limits, int other) {}

    static class Holders {
        @ConfigObject
        Ranks section = new Ranks();

        Levels record = new Levels(Map.of(), 0);
        List<Levels> records = List.of();
    }

    @SuppressWarnings("rawtypes")
    static class TextKeys {
        Map<Object, String> objects = Map.of();
        Map<?, String> wildcard = Map.of();
        Map<? super Integer, String> lower = Map.of();
        Map raw = Map.of();
    }

    record Tag(String name) {

        @NullMarked
        static class Serializer implements ContextFreeFieldTypeSerializer<Tag> {

            @Override
            public Tag deserializeSimple(DataObject data) {
                return new Tag(data.getAsString().substring(1));
            }

            @Override
            public DataObject serializeSimple(Tag value) {
                return new DataObject("#" + value.name);
            }
        }
    }

    enum Code {
        VIP,
        vip,
        OTHER
    }

    static class CaseValues {
        List<Code> values = List.of(Code.VIP, Code.vip, Code.OTHER);
    }

    static class CaseKeys {
        EnumMap<Code, Integer> keys = new EnumMap<>(Map.of(Code.VIP, 1, Code.vip, 2));
    }

    record ListKey(List<String> value) {}

    record NestedKey(ListKey value) {}

    static class ArrayKey {
        String[] value = {};
    }

    record MapKey(Map<String, Integer> value) {}

    record CustomKey(@Serializer(Words.class) List<String> value) {}

    @NullMarked
    static class Words implements ContextFreeFieldTypeSerializer<List<String>> {
        @Override
        public List<String> deserializeSimple(DataObject data) {
            return List.of(data.getAsString());
        }

        @Override
        public DataObject serializeSimple(List<String> value) {
            return new DataObject(value.getFirst());
        }
    }

    static class WrappedKeys {
        Map<ListKey, Integer> lists = Map.of();
        Map<NestedKey, Integer> nested = Map.of();
        Map<ArrayKey, Integer> arrays = Map.of();
        Map<MapKey, Integer> maps = Map.of();
        Map<CustomKey, Integer> custom = Map.of();
    }

    record Level(int value) {}

    /// A data type with one field, which is written as its value.
    static class Name {
        String name = "b";
    }

    static class SerializedKeys {
        Map<@Serializer(UuidToStringSerializer.class) UUID, Integer> ids = Map.of(new UUID(1, 2), 1);
        Map<Tag, Integer> tags = Map.of(new Tag("a"), 2);
        Map<Name, Integer> names = Map.of(new Name(), 3);
        Map<Level, Integer> levels = Map.of(new Level(4), 5);
    }

    static class Numbers {
        Map<Integer, String> levels = Map.of();
        Map<@Min(minInt = 1) Integer, String> positive = Map.of();
    }

    static class Point {
        int x = 1;
        int y = 2;
    }

    static class Unsupported {
        Map<Number, String> numbers = Map.of();
        Map<List<String>, Integer> lists = Map.of();
        Map<Point, Integer> points = Map.of();
        Map<Locale, Integer> locales = new HashMap<>();
    }

    // </editor-fold>

    // <editor-fold desc="Enum values">

    @Test
    void enumValuesAreWrittenAsEverywhereElseAndReadAsTheirType() {
        EnumValues config = new EnumValues();
        final String written = assertDump("""
            ranks:
              a: "vip"

            lists:
              a:
                - "admin"

            arrays:
              a:
                - "vip"

            nested:
              - VIP: "admin"
            """, config);
        EnumValues read = load(new EnumValues(), written);
        Assertions.assertEquals(config.ranks, read.ranks);
        Assertions.assertEquals(config.lists, read.lists);
        Assertions.assertArrayEquals(config.arrays.get("a"), read.arrays.get("a"));
        Assertions.assertEquals(config.nested, read.nested);
        // as 3.1.2 wrote it
        Assertions.assertEquals(Map.of("a", Rank.VIP), load(new EnumValues(), "ranks: {a: VIP}\n").ranks);
    }

    @Test
    void anUnknownEnumValueFailsTheLoad() {
        assertRejected(new EnumValues(), "ranks: {a: owner}\n", "Unknown value 'owner'", "[vip, admin]");
        assertRejected(new EnumValues(), "lists: {a: [vip, owner]}\n", "Unknown value 'owner'");
    }

    // </editor-fold>

    // <editor-fold desc="Containers as values">

    @Test
    void aValueThatCantBeReadAsItsTypeFailsTheLoad() {
        // were kept as text, so using one failed with a ClassCastException
        assertRejected(new NumberValues(), "numbers: {a: 1, b: oops}\n", "'numbers.b'", "got 'oops'");
        assertRejected(new NumberValues(), "lists: {a: [1, oops]}\n", "'lists.a[1]'", "got 'oops'");
        assertRejected(new Containers(), "maps: {a: oops}\n", "'maps.a'", "Can't read oops as a java.util.Map");
    }

    @Test
    void emptyTextInAMapMeansNoElementsOrEntries() {
        Containers read = load(new Containers(), """
            arrays: {a: ''}
            lists: {a: ''}
            sets: {a: ''}
            maps: {a: ''}
            nested: {a: {b: ''}}
            """);
        Assertions.assertArrayEquals(new int[0], read.arrays.get("a"));
        Assertions.assertEquals(Map.of("a", List.of()), read.lists);
        Assertions.assertEquals(Map.of("a", Set.of()), read.sets);
        Assertions.assertEquals(Map.of("a", Map.of()), read.maps);
        Assertions.assertEquals(Map.of("a", Map.of("b", List.of())), read.nested);
    }

    @Test
    void aSingleValueInAMapIsOneElement() {
        Containers read = load(new Containers(), """
            arrays: {a: 7}
            lists: {blank: ' ', explicit: ['']}
            sets: {a: 2}
            """);
        Assertions.assertArrayEquals(new int[] {7}, read.arrays.get("a"));
        Assertions.assertEquals(Map.of("blank", List.of(" "), "explicit", List.of("")), read.lists);
        Assertions.assertEquals(Map.of("a", Set.of(2L)), read.sets);
    }

    @Test
    void anEmptyTextInAMapIsKept() {
        Assertions.assertEquals(Map.of("a", ""), load(new Containers(), "text: {a: ''}\n").text);
    }

    // </editor-fold>

    // <editor-fold desc="Containers as values: subjects">

    @SuppressWarnings("unused")
    static class NumberValues {

        Map<String, Integer> numbers = Map.of();

        Map<String, List<Integer>> lists = Map.of();
    }

    static class Containers {
        Map<String, int[]> arrays = Map.of();
        Map<String, List<String>> lists = Map.of();
        Map<String, Set<Long>> sets = Map.of();
        Map<String, Map<String, String>> maps = Map.of();
        Map<String, Map<String, List<Long>>> nested = Map.of();
        Map<String, String> text = Map.of();
    }

    // </editor-fold>

    // <editor-fold desc="Data types as values">

    @Test
    void dataTypesAreReadAsTheirTypeInMaps() {
        DataValues config = new DataValues();
        final String written = assertDump("""
            levels:
              a:
                limits:
                  '1': "b"
                other: 2

            bare:
              a: 3

            lists:
              a:
                - 4

            shapes:
              a:
                type: "Circle"
                radius: 5

            arrays:
              a: [6, 7]
            """, config);
        DataValues read = load(new DataValues(Map.of()), written);
        Assertions.assertEquals(config.levels, read.levels);
        Assertions.assertEquals(config.bare, read.bare);
        Assertions.assertEquals(config.lists, read.lists);
        Assertions.assertEquals(config.shapes, read.shapes);
        Assertions.assertArrayEquals(config.arrays.get("a"), read.arrays.get("a"));
    }

    @Test
    void aDataTypeThatCantBeReadInAMapFailsTheLoad() {
        assertRejected(new DataValues(), "levels: {a: 1}\n", "it needs a section");
        assertRejected(new DataValues(), "bare: {a: b}\n", "b");
        assertRejected(new DataValues(), "lists: {a: [b]}\n", "b");
        assertRejected(new DataValues(), "shapes: {a: {type: Square}}\n", "Square");
    }

    @Test
    void aJdkTypeInAMapNeedsASerializer() {
        String expected = "java.util.Locale without a serializer";
        assertNotWritten(new JdkValues(), "Can't write a " + expected);
        assertRejected(new JdkValues(), "locales: {a: en}\n", "Can't read a " + expected);
    }

    @Test
    void theClassesOfMissingMapValuesAreChecked() {
        Settings settings = new Settings();
        String message = Assertions.assertThrows(
                        IllegalArgumentException.class, () -> load(new InvalidValues(), "other: 1\n", settings))
                .getMessage();
        Assertions.assertTrue(message.contains("AllIgnored"), message);
    }

    // </editor-fold>

    // <editor-fold desc="Data types as values: subjects">

    @Polymorphic
    sealed interface Shape permits Circle {}

    record Circle(int radius) implements Shape {}

    static class DataValues {
        Map<String, Levels> levels = Map.of("a", new Levels(Map.of(1L, "b"), 2));
        Map<String, Level> bare = Map.of("a", new Level(3));
        Map<String, List<Level>> lists = Map.of("a", List.of(new Level(4)));
        Map<String, Shape> shapes = Map.of("a", new Circle(5));
        Map<String, int[]> arrays = Map.of("a", new int[] {6, 7});

        DataValues() {}

        DataValues(Map<String, Level> none) {
            this.levels = Map.of();
            this.bare = none;
            this.lists = Map.of();
            this.shapes = Map.of();
            this.arrays = Map.of();
        }
    }

    static class JdkValues {
        Map<String, Locale> locales = Map.of("a", Locale.ENGLISH);
    }

    static class AllIgnored {
        @Ignore
        int ignored = 1;
    }

    static class InvalidValues {
        int other = 1;
        Map<String, AllIgnored> values = Map.of("a", new AllIgnored());
    }

    // </editor-fold>

    // <editor-fold desc="Enum values: subjects">

    static class EnumValues {
        Map<String, ? extends Rank> ranks = Map.of("a", Rank.VIP);
        Map<String, List<Rank>> lists = Map.of("a", List.of(Rank.Admin));
        Map<String, Rank[]> arrays = Map.of("a", new Rank[] {Rank.VIP});
        List<Map<Rank, Rank>> nested = List.of(Map.of(Rank.VIP, Rank.Admin));
    }

    // </editor-fold>

    // <editor-fold desc="Map types">

    @Test
    void eachMapTypeIsRead() {
        MapTypes config = load(new MapTypes(), """
            hash: {b: 2, a: 1}
            linked: {b: 2, a: 1}
            sorted: {b: 2, a: 1}
            navigable: {b: 2, a: 1}
            tree: {b: 2, a: 1}
            concurrent: {b: 2, a: 1}
            ranks: {admin: 2, vip: 1}
            """);
        Assertions.assertEquals(List.of("b", "a"), List.copyOf(config.hash.keySet()));
        Assertions.assertEquals(List.of("b", "a"), List.copyOf(config.linked.keySet()));
        for (Map<String, Long> map : List.of(config.sorted, config.navigable, config.tree)) {
            Assertions.assertEquals(List.of("a", "b"), List.copyOf(map.keySet()));
        }
        Assertions.assertEquals(Map.of("a", 1L, "b", 2L), config.concurrent);
        Assertions.assertEquals(List.of(Rank.VIP, Rank.Admin), List.copyOf(config.ranks.keySet()));
    }

    @Test
    void anEmptyMapOrTextIsAnEmptyMapOfTheType() {
        for (String empty : List.of("{}", "''")) {
            MapTypes config = load(new MapTypes(), "tree: " + empty + "\nranks: " + empty + "\n");
            Assertions.assertEquals(new TreeMap<>(), config.tree);
            Assertions.assertEquals(new EnumMap<>(Rank.class), config.ranks);
        }
    }

    @Test
    void whatATypeCantHoldFailsTheLoad() {
        assertRejected(new MapTypes(), "concurrent: {a: ~}\n", "'concurrent': Can't read", "it can't hold null");
        assertRejected(new OtherTypes(), "points: {a: 1}\n", "'points': Can't read", "not comparable");
        assertRejected(new OtherTypes(), "ranks: {a: 1}\n", "Can't read an EnumMap of java.lang.Object");
        assertRejected(new OtherTypes(), "properties: {a: 1}\n", "Can't read a java.util.Properties", "ConcurrentMap");
        // also in a map whose values are otherwise kept as they are read
        assertRejected(new OtherTypes(), "nested: {a: {b: 1}}\n", "Can't read a java.util.Properties");
    }

    @Test
    void aValueThatIsNoSectionFailsTheLoad() {
        assertRejected(new Ranks(), "limits: 5\n", "'limits': Can't read 5 as a java.util.Map: it needs a section");
        assertRejected(new Ranks(), "limits: [a]\n", "Can't read [a] as a java.util.Map: it needs a section");
    }

    // </editor-fold>

    // <editor-fold desc="Map types: subjects">

    static class MapTypes {
        HashMap<String, Long> hash = new HashMap<>();
        LinkedHashMap<String, Long> linked = new LinkedHashMap<>();
        SortedMap<String, Long> sorted = Collections.emptySortedMap();
        NavigableMap<String, Long> navigable = Collections.emptyNavigableMap();
        TreeMap<String, Long> tree = new TreeMap<>();
        ConcurrentMap<String, Long> concurrent = new ConcurrentHashMap<>();
        EnumMap<Rank, Long> ranks = new EnumMap<>(Rank.class);
    }

    @SuppressWarnings("rawtypes")
    static class OtherTypes {
        SortedMap<Name, Integer> points = new TreeMap<>(Comparator.comparing(name -> name.name));
        EnumMap ranks = new EnumMap<>(Rank.class);
        Properties properties = new Properties();
        Map<String, Properties> nested = Map.of();
    }

    // </editor-fold>

    // <editor-fold desc="Types of the JDK">

    @Test
    void aTypeOfTheJdkNeedsASerializer() {
        String expected = " without a serializer: register one for it in the SerializerRegistry";
        assertNotWritten(new JdkTypes(), "'locale': Can't write a java.util.Locale" + expected);
        assertRejected(new JdkTypes(), "locale: 'en'\n", "'locale': Can't read a java.util.Locale" + expected);
        // the type it is declared with, which a serializer is registered for
        assertRejected(new JdkTypes(), "path: a\n", "'path': Can't read a java.nio.file.Path" + expected);
        assertRejected(new JdkTypes(), "missing: a\n", "'missing': Can't read a java.nio.file.Path" + expected);
        assertRejected(new JdkTypes(), "locales: ['en']\n", "Can't read a java.util.Locale" + expected);
    }

    @Test
    void aJdkValueOfAnObjectFieldNeedsAnAnnotation() {
        Objects objects = new Objects();
        // the registry takes no serializer for Object
        assertNotWritten(objects, "Can't write a java.util.Locale without a serializer: name one with @Serializer");
    }

    @Test
    void aMissingOptionOfAJdkTypeKeepsItsValue() {
        JdkTypes config = new JdkTypes();
        Path path = config.path;
        Assertions.assertSame(path, load(config, "locales: []\n").path);
    }

    // </editor-fold>

    // <editor-fold desc="Types of the JDK: subjects">

    static class JdkTypes {
        Locale locale = Locale.ENGLISH;
        Path path = Path.of("a");
        Path missing;
        Collection<Locale> locales = List.of();
    }

    static class Objects {
        Object value = Locale.ENGLISH;
    }

    // </editor-fold>
}
