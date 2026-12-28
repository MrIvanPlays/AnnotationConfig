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

package com.mrivanplays.annotationconfig.yaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/// [SectionObjectList]: dumping, loading and streaming it, lists of records, equality (the same
/// type and the same entries), its values and its thread safety.
class TestSectionObjectList {

    private static final List<Type> LIST_TYPES = List.of(
            new TypeToken<SectionObjectList<SerializedObject>>() {}.getType(),
            new TypeToken<SectionObjectList<KeyedRecord>>() {}.getType());

    private static final ConfigResolver resolver = YamlConfig.getConfigResolver();

    @BeforeAll
    static void registerSerializers() {
        for (Type type : LIST_TYPES) {
            SerializerRegistry.INSTANCE.registerSerializer(type, new SectionObjectListSerializer<>());
        }
    }

    @AfterAll
    static void unregisterSerializers() {
        for (Type type : LIST_TYPES) {
            SerializerRegistry.INSTANCE.unregisterSerializer(type);
        }
    }

    private static SectionObjectList<Kit> kits(String first, String second) {
        return SectionObjectList.newBuilderForType(Kit.class)
                .defaultValue(first, new Kit(first.length()))
                .defaultValue(second, new Kit(second.length()))
                .build();
    }

    private static final int THREADS = 4;

    private static SectionObjectList<String> listOf(String... keys) {
        SectionObjectList.SectionObjectListBuilder<String> builder = SectionObjectList.newBuilderForType(String.class);
        for (String key : keys) {
            builder.defaultValue(key, key);
        }
        return builder.build();
    }

    /// Runs `task` on [#THREADS] threads that start together, and rethrows the first failure.
    private static void runTogether(Task task) throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Void>> futures = new ArrayList<>();
            for (int thread = 0; thread < THREADS; thread++) {
                int index = thread;
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.run(index);
                }));
            }
            start.countDown();
            for (Future<Void> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        }
    }

    // <editor-fold desc="Dump, load and streams">

    @Test
    void testLoad() {
        Subject subject = new Subject();
        String input = """
            list:
              baz:
                foo: 3
                baz: "dolor"
              foo:
                foo: 69
                baz: "sit"
            """;
        resolver.loadFromString(subject, input);

        Map<String, SerializedObject> serialized = subject.list.getAsMap();
        Assertions.assertEquals(3, serialized.get("baz").getFoo());
        Assertions.assertEquals("dolor", serialized.get("baz").getBaz());
        Assertions.assertEquals(69, serialized.get("foo").getFoo());
        Assertions.assertEquals("sit", serialized.get("foo").getBaz());
    }

    @Test
    void aSingleValueIsRejected() {
        Subject subject = new Subject();
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> resolver.loadFromString(subject, "list: oops\n"));
        Assertions.assertTrue(e.getMessage().contains("'list': Can't read oops"), e.getMessage());

        // an empty text is no objects
        resolver.loadFromString(subject, "list: ''\n");
        Assertions.assertEquals(Map.of(), subject.list.getAsMap());
    }

    @Test
    void anEmptiedListIsWrittenAndStaysEmpty() {
        WithOtherOption config = new WithOtherOption();
        Assertions.assertEquals("""
            list:
              baz:
                foo: 3
                baz: "dolor"

            controlInteger: 1
            """, resolver.dumpToString(config));

        config.list.update("baz", null);
        String emptied = resolver.dumpToString(config);
        Assertions.assertEquals("list: {}\n\ncontrolInteger: 1\n", emptied);
        // not the defaults, as for a missing option
        WithOtherOption read = new WithOtherOption();
        resolver.loadFromString(read, emptied);
        Assertions.assertTrue(read.list.isEmpty());
    }

    @Test
    void theSerializerDescribesASectionOfSections() {
        Map<String, Object> schema = new HashMap<>();
        new SectionObjectListSerializer<>().populateSchema(schema);
        Assertions.assertEquals(Map.of("type", "object", "additionalProperties", Map.of("type", "object")), schema);
    }

    @Test
    void updatingWhileStreamingStreamsTheEntriesBeforeTheUpdate() {
        // threw a ConcurrentModificationException before 3.1.2
        SectionObjectList<SerializedObject> list = new Subject().list;
        List<String> streamed = list.stream()
                .peek(_ -> list.update("baz", new SerializedObject(3, "dolor")))
                .map(Map.Entry::getKey)
                .toList();
        Assertions.assertEquals(List.of("foo", "bar"), streamed);
        Assertions.assertTrue(list.contains("baz"));
    }

    // </editor-fold>

    // <editor-fold desc="Dump, load and streams: subjects">

    static class SerializedObject {

        private int foo;
        private String baz;

        public SerializedObject() {}

        public SerializedObject(int foo, String baz) {
            this.foo = foo;
            this.baz = baz;
        }

        public int getFoo() {
            return foo;
        }

        public String getBaz() {
            return baz;
        }
    }

    static class Subject {

        public SectionObjectList<SerializedObject> list = SectionObjectList.newBuilderForType(SerializedObject.class)
                .defaultValue("foo", new SerializedObject(1, "lorem"))
                .defaultValue("bar", new SerializedObject(2, "ipsum"))
                .build();
    }

    @SuppressWarnings({"unused", "FieldMayBeFinal"})
    static class WithOtherOption {

        public SectionObjectList<SerializedObject> list = SectionObjectList.newBuilderForType(SerializedObject.class)
                .defaultValue("baz", new SerializedObject(3, "dolor"))
                .build();

        private int controlInteger = 1;
    }

    // </editor-fold>

    // <editor-fold desc="Lists of records">

    @Test
    void recordsAreWritten() {
        Assertions.assertEquals("""
            list:
              pump:
                super-cool-key: "JAVA"
                num: 25
                persist: true
              llll:
                super-cool-key: "wh"
                num: 34
                persist: false
            """, resolver.dumpToString(new RecordSubject()));
    }

    @Test
    void recordsAreLoaded() {
        RecordSubject subject = new RecordSubject();
        resolver.loadFromString(subject, """
            list:
              foo:
                super-cool-key: "Lepa"
                num: -5
                persist: false
            """);

        Assertions.assertEquals(Map.of("foo", new KeyedRecord("Lepa", -5, false)), subject.list.getAsMap());
    }

    @Test
    void aMissingComponentOfANewEntryIsNull() {
        RecordSubject subject = new RecordSubject();
        resolver.loadFromString(subject, """
            list:
              foo:
                num: -5
                persist: false
            """);

        Assertions.assertEquals(Map.of("foo", new KeyedRecord(null, -5, false)), subject.list.getAsMap());
    }

    @Test
    void aMissingComponentOfADefaultEntryKeepsItsValue() {
        RecordSubject subject = new RecordSubject();
        resolver.loadFromString(
                subject,
                """
                list:
                  pump:
                    num: -5
                    persist: false
                """,
                new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.USE_DEFAULT_VALUE));

        Assertions.assertEquals(new KeyedRecord("JAVA", -5, false), subject.list.get("pump"));
    }

    // </editor-fold>

    // <editor-fold desc="Lists of records: subjects">

    /// Has another constructor than the canonical one, which must not be used.
    record KeyedRecord(@Key("super-cool-key") String key, int num, boolean persist) {

        @SuppressWarnings("unused")
        KeyedRecord(String key) {
            this(key, -1, false);
        }
    }

    static class RecordSubject {

        public SectionObjectList<KeyedRecord> list = SectionObjectList.newBuilderForType(KeyedRecord.class)
                .defaultValue("pump", new KeyedRecord("JAVA", 25, true))
                .defaultValue("llll", new KeyedRecord("wh", 34, false))
                .build();
    }

    // </editor-fold>

    // <editor-fold desc="Equality">

    @Test
    void listsWithTheSameEntriesAreEqual() {
        // identity only before
        Assertions.assertEquals(kits("starter", "vip"), kits("starter", "vip"));
        Assertions.assertEquals(
                kits("starter", "vip").hashCode(), kits("starter", "vip").hashCode());
        // the order of the entries is not compared, as with maps
        Assertions.assertEquals(kits("starter", "vip"), kits("vip", "starter"));
    }

    @Test
    void differentEntriesOrTypesAreNotEqual() {
        SectionObjectList<Kit> changed = kits("starter", "vip");
        changed.update("vip", new Kit(99));
        Assertions.assertNotEquals(kits("starter", "vip"), changed);
        Assertions.assertNotEquals(kits("starter", "vip"), kits("starter", "pro"));

        SectionObjectList<Object> objects = SectionObjectList.newBuilderForType(Object.class)
                .defaultValue("starter", new Kit(7))
                .defaultValue("vip", new Kit(3))
                .build();
        Assertions.assertNotEquals(kits("starter", "vip"), objects);
    }

    // </editor-fold>

    // <editor-fold desc="Equality: subjects">

    record Kit(int items) {}

    // </editor-fold>

    // <editor-fold desc="Thread safety">

    @Test
    void aReadStartedBeforeAnUpdateSeesTheEntriesBeforeIt() {
        SectionObjectList<String> list = listOf("a", "b");
        final Iterator<Map.Entry<String, String>> iterator = list.iterator();
        final Stream<Map.Entry<String, String>> stream = list.stream();
        final Map<String, String> map = list.getAsMap();

        list.update("c", "c");
        list.update("a", null);
        list.update("b", "changed");

        List<String> iterated = new ArrayList<>();
        iterator.forEachRemaining(entry -> iterated.add(entry.getKey() + "=" + entry.getValue()));
        assertEquals(List.of("a=a", "b=b"), iterated);
        assertEquals(List.of("a", "b"), stream.map(Map.Entry::getKey).toList());
        assertEquals(Map.of("a", "a", "b", "b"), map);
        assertEquals(List.of("b", "c"), List.copyOf(list.getAsMap().keySet()));
        assertEquals("changed", list.get("b"));
        assertNull(list.get("a"));
    }

    @Test
    void concurrentUpdatesAreAllKept() throws Exception {
        SectionObjectList<String> list = listOf("start");
        int perThread = 500;
        runTogether(thread -> {
            for (int i = 0; i < perThread; i++) {
                list.update(thread + "-" + i, "v");
            }
            return null;
        });

        assertEquals(1 + THREADS * perThread, list.getAsMap().size());
        for (int thread = 0; thread < THREADS; thread++) {
            for (int i = 0; i < perThread; i++) {
                assertEquals("v", list.get(thread + "-" + i));
            }
        }
    }

    @Test
    void readersSeeEveryUpdateWholeOrNotAtAll() throws Exception {
        // the writer adds 0, 1, 2, ... in order, so every state the list passes through holds the keys
        // 0 to n - 1 in that order
        SectionObjectList<String> list = listOf("0");
        AtomicBoolean done = new AtomicBoolean();
        Thread writer = new Thread(() -> {
            for (int i = 1; i < 2000; i++) {
                list.update(String.valueOf(i), "v");
            }
            done.set(true);
        });
        writer.start();
        try {
            runTogether(thread -> {
                while (!done.get()) {
                    List<String> keys = switch (thread % 3) {
                        case 0 -> {
                            List<String> iterated = new ArrayList<>();
                            list.forEach(entry -> iterated.add(entry.getKey()));
                            yield iterated;
                        }
                        case 1 -> list.stream().map(Map.Entry::getKey).toList();
                        default -> List.copyOf(list.getAsMap().keySet());
                    };
                    for (int i = 0; i < keys.size(); i++) {
                        assertEquals(String.valueOf(i), keys.get(i), () -> "keys: " + keys);
                    }
                }
                return null;
            });
        } finally {
            writer.join();
        }
        assertEquals(2000, list.getAsMap().size());
    }

    // </editor-fold>

    // <editor-fold desc="Thread safety: subjects">

    private interface Task {
        @SuppressWarnings("SameReturnValue")
        Void run(int thread) throws Exception;
    }

    // </editor-fold>

    // <editor-fold desc="Values">

    @Test
    void iteratorEntriesCantChangeTheList() {
        SectionObjectList<String> list = SectionObjectList.newBuilderForType(String.class)
                .defaultValue("a", "x")
                .build();
        Map.Entry<String, String> entry = list.iterator().next();

        assertThrows(UnsupportedOperationException.class, () -> entry.setValue("y"));
        assertEquals("x", list.get("a"));
    }

    @Test
    void listsOfOneBuilderDontShareValues() {
        SectionObjectList.SectionObjectListBuilder<String> builder =
                SectionObjectList.newBuilderForType(String.class).defaultValue("a", "x");
        SectionObjectList<String> first = builder.build();
        SectionObjectList<String> second = builder.build();
        first.update("a", null);

        assertFalse(first.contains("a"));
        assertEquals("x", second.get("a"));
    }

    // </editor-fold>
}
