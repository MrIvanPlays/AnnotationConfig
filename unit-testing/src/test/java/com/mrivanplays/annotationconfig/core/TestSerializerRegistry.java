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

import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.TypeToken;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

@SuppressWarnings("DataFlowIssue")
class TestSerializerRegistry {

    private static final SerializerRegistry REGISTRY = SerializerRegistry.INSTANCE;
    private static final FieldTypeSerializer<Point> SERIALIZER = FieldTypeSerializer.functional(
            (data, _, _) -> Point.parse(data.getAsString()), (value, _, _) -> new DataObject(value.x + ":" + value.y));

    private static String dump() {
        return PropertyConfig.getConfigResolver().dumpToString(new Subject());
    }

    private static Point load() {
        Subject subject = new Subject();
        PropertyConfig.getConfigResolver().loadFromString(subject, "point=5:6");
        return subject.point;
    }

    private static final Type BOX_OF_POINT = new TypeToken<Box<Point>>() {}.getType();
    private static final Type BOX_OF_STRING = new TypeToken<Box<String>>() {}.getType();
    private static final Type VARIABLE = Box.class.getTypeParameters()[0];
    private static final Type WILDCARD = TypeUtils.typeArgument(new TypeToken<List<? super Point>>() {}.getType(), 0);

    // the registry is global, so no test may leave a serializer for these types behind
    @AfterEach
    void unregister() {
        for (Type type :
                List.of(Point.class, Wrapped.class, Box.class, BOX_OF_POINT, BOX_OF_STRING, VARIABLE, WILDCARD)) {
            if (REGISTRY.hasSerializer(type)) {
                REGISTRY.unregisterSerializer(type);
            }
        }
    }

    @Test
    void classAndTypeOverloadsShareTheirEntries() {
        REGISTRY.registerSerializer(Point.class, SERIALIZER);

        Assertions.assertTrue(REGISTRY.hasSerializer((Type) Point.class));
        Assertions.assertSame(
                SERIALIZER, REGISTRY.getSerializer((Type) Point.class).orElseThrow());
        Assertions.assertSame(SERIALIZER, REGISTRY.getSerializer(Point.class).orElseThrow());

        REGISTRY.unregisterSerializer((Type) Point.class);
        Assertions.assertFalse(REGISTRY.hasSerializer(Point.class));
        Assertions.assertTrue(REGISTRY.getSerializer(Point.class).isEmpty());
    }

    @Test
    void registeringTwiceIsRejected() {
        REGISTRY.registerSerializer(Point.class, SERIALIZER);

        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> REGISTRY.registerSerializer((Type) Point.class, SERIALIZER));
        Assertions.assertTrue(e.getMessage().contains("already registered"), e.getMessage());
        Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> REGISTRY.registerSimpleSerializer(
                        Point.class, data -> Point.parse(data.getAsString()), _ -> new DataObject("")));
        // the first registration is kept
        Assertions.assertSame(SERIALIZER, REGISTRY.getSerializer(Point.class).orElseThrow());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"}) // any serializer will do: none is registered
    void aSerializerForATypeThatCanHoldAScalarIsRejected() {
        // only the default serializer reads and writes them: a registered one applied to fields and map
        // values but not to list elements, and one for a supertype hid the scalars from the default one
        FieldTypeSerializer any = SERIALIZER;
        for (Class<?> scalar : List.of(
                String.class,
                int.class,
                Integer.class,
                boolean.class,
                Boolean.class,
                char.class,
                Character.class,
                double.class,
                java.math.BigDecimal.class,
                java.math.BigInteger.class,
                Number.class,
                CharSequence.class,
                Comparable.class,
                java.io.Serializable.class,
                Object.class)) {
            IllegalArgumentException e = Assertions.assertThrows(
                    IllegalArgumentException.class, () -> REGISTRY.registerSerializer(scalar, any));
            Assertions.assertTrue(e.getMessage().contains("Can't register a serializer for"), e.getMessage());
            Assertions.assertThrows(
                    IllegalArgumentException.class, () -> REGISTRY.registerSerializer((Type) scalar, any));
            Assertions.assertThrows(
                    IllegalArgumentException.class,
                    () -> REGISTRY.registerSimpleSerializer((Class) scalar, _ -> null, _ -> new DataObject("")));
            Assertions.assertThrows(
                    IllegalArgumentException.class,
                    () -> REGISTRY.registerSimpleValueSerializer((Class) scalar, _ -> new DataObject("")));
            Assertions.assertThrows(
                    IllegalArgumentException.class, () -> REGISTRY.registerSimpleValueDeserializer(scalar, _ -> null));
            // rejected before anything is registered
            Assertions.assertFalse(REGISTRY.hasSerializer(scalar), scalar.getName());
        }
        Type comparableString = new TypeToken<Comparable<String>>() {}.getType();
        Assertions.assertThrows(
                IllegalArgumentException.class, () -> REGISTRY.registerSerializer(comparableString, any));
        Assertions.assertFalse(REGISTRY.hasSerializer(comparableString));
    }

    @Test
    void unregisteringWithoutSerializerIsRejected() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> REGISTRY.unregisterSerializer(Point.class));
    }

    // <editor-fold desc="Lookups by raw class">

    @Test
    void aTypeVariableUsesItsRegisteredSerializer() {
        REGISTRY.registerSerializer(VARIABLE, SERIALIZER);
        Box<Point> box = new Box<>();
        box.point = new Point(1, 2);
        Assertions.assertEquals(
                "point=1:2\n", PropertyConfig.getConfigResolver().dumpToString(box));
        PropertyConfig.getConfigResolver().loadFromString(box, "point=5:6");
        Assertions.assertEquals(5, box.point.x);
        Assertions.assertEquals(6, box.point.y);
    }

    @Test
    void aWildcardUsesItsRegisteredSerializer() {
        REGISTRY.registerSerializer(WILDCARD, SERIALIZER);
        Points config = new Points();
        Assertions.assertEquals(
                "points=[1:2]\n", PropertyConfig.getConfigResolver().dumpToString(config));
        PropertyConfig.getConfigResolver().loadFromString(config, "points=[5:6]");
        Point point = Assertions.assertInstanceOf(Point.class, config.points.getFirst());
        Assertions.assertEquals(5, point.x);
        Assertions.assertEquals(6, point.y);
    }

    @Test
    void aListInAWildcardBoundUsesItsRegisteredElementSerializer() {
        REGISTRY.registerSerializer(Point.class, SERIALIZER);
        Routes config = new Routes();
        YamlTesting.assertDump("routes:\n  home:\n    - \"1:2\"\n", config);
        YamlTesting.load(config, "routes: {home: ['5:6']}\n");
        Point point = config.routes.get("home").getFirst();
        Assertions.assertEquals(5, point.x);
        Assertions.assertEquals(6, point.y);
    }

    @Test
    void containersInTheBoundOfATypeVariableKeepTheirElementTypes() {
        REGISTRY.registerSerializer(Point.class, SERIALIZER);
        Variables<List<Point>, List<Long>> config = new Variables<>();
        config.points = List.of(new Point(1, 2));
        config.routes = Map.of("home", List.of(new Point(3, 4)));
        config.numbers = List.of(List.of(1L));
        YamlTesting.assertDump(
                "points:\n  - \"1:2\"\n\nroutes:\n  home:\n    - \"3:4\"\n\nnumbers:\n  -   - 1\n", config);
        YamlTesting.load(config, "points: ['5:6']\n\nroutes: {home: ['7:8']}\n\nnumbers: [[2]]\n");
        Assertions.assertEquals(5, config.points.getFirst().x);
        Assertions.assertEquals(7, config.routes.get("home").getFirst().x);
        Assertions.assertEquals(List.of(List.of(2L)), config.numbers);
    }

    @Test
    void aTypeVariableInItsOwnBoundIsRead() {
        Recursive<?> config = YamlTesting.load(new Recursive<>(), "lists: {a: [[], [[]]]}\n");
        Assertions.assertEquals(Map.of("a", List.of(List.of(), List.of(List.of()))), config.lists);
    }

    @Test
    void aRejectedElementInAWildcardBoundFailsTheLoad() {
        REGISTRY.registerSerializer(Point.class, SERIALIZER);
        YamlTesting.assertRejected(new Routes(), "routes: {home: [oops]}\n", "oops");
    }

    @Test
    void aSerializerForTheWildcardStillReadsAndWritesTheWholeList() throws NoSuchFieldException {
        Type wildcard =
                TypeUtils.typeArgument(Routes.class.getDeclaredField("routes").getGenericType(), 1);
        REGISTRY.registerSerializer(Point.class, SERIALIZER);
        REGISTRY.registerSerializer(
                wildcard,
                FieldTypeSerializer.<List<Point>>functional(
                        (data, _, _) -> List.of(new Point(data.getAsInt(), 0)),
                        (points, _, _) -> new DataObject(points.getFirst().x)));
        try {
            Routes config = new Routes();
            YamlTesting.assertDump("routes:\n  home: 1\n", config);
            YamlTesting.load(config, "routes: {home: 5}\n");
            Assertions.assertEquals(5, config.routes.get("home").getFirst().x);
        } finally {
            REGISTRY.unregisterSerializer(wildcard);
        }
    }

    @Test
    void elementsUseTheSerializerRegisteredForTheirClass() {
        REGISTRY.registerSerializer(Point.class, SERIALIZER);
        REGISTRY.registerSerializer(
                Box.class,
                FieldTypeSerializer.<Box<Object>>functional(
                        (data, _, _) -> {
                            Box<Object> box = new Box<>();
                            box.point = data.getAsString().substring(1);
                            return box;
                        },
                        (value, _, _) -> new DataObject("#" + value.point)));
        Elements config = new Elements();
        Assertions.assertEquals(
                "boxes=[#b]\n\npoints=[1:2]\n",
                PropertyConfig.getConfigResolver().dumpToString(config));
        PropertyConfig.getConfigResolver().loadFromString(config, "boxes=[#c]\npoints=[5:6]");
        Assertions.assertEquals("c", config.boxes.getFirst().point);
        Assertions.assertEquals(5, config.points.getFirst().x);
    }

    @Test
    void parametrisationsOfOneClassAreToldApart() {
        REGISTRY.registerSerializer(BOX_OF_POINT, SERIALIZER);

        // a lookup first checks the raw class Box, which has a serializer, then the whole type
        Assertions.assertSame(SERIALIZER, REGISTRY.getSerializer(BOX_OF_POINT).orElseThrow());
        Assertions.assertTrue(REGISTRY.getSerializer(BOX_OF_STRING).isEmpty());
        Assertions.assertTrue(REGISTRY.getSerializer(Box.class).isEmpty());
        Assertions.assertFalse(REGISTRY.hasSerializer(BOX_OF_STRING));

        REGISTRY.registerSerializer(BOX_OF_STRING, SERIALIZER);
        REGISTRY.unregisterSerializer(BOX_OF_POINT);
        // the other parametrisation of Box is still found
        Assertions.assertTrue(REGISTRY.hasSerializer(BOX_OF_STRING));
        Assertions.assertFalse(REGISTRY.hasSerializer(BOX_OF_POINT));
    }

    @Test
    void aRejectedRegistrationLeavesTheTypeRegisteredOnce() {
        REGISTRY.registerSerializer(Point.class, SERIALIZER);
        Assertions.assertThrows(
                IllegalArgumentException.class, () -> REGISTRY.registerSerializer(Point.class, SERIALIZER));

        // the rejected registration counted the type and uncounted it again, so one unregistration
        // leaves nothing to find
        REGISTRY.unregisterSerializer(Point.class);
        Assertions.assertFalse(REGISTRY.hasSerializer(Point.class));
        Assertions.assertTrue(REGISTRY.getSerializer(Point.class).isEmpty());
    }

    @Test
    void aSimpleValueSerializerIsFoundAndUnregistered() {
        REGISTRY.registerSimpleValueSerializer(Point.class, value -> new DataObject(value.x));
        // replacing it with its other half counts the type once
        REGISTRY.registerSimpleValueDeserializer(Point.class, data -> new Point(data.getAsInt(), 0));
        Assertions.assertTrue(REGISTRY.hasSerializer(Point.class));

        REGISTRY.unregisterSerializer(Point.class);
        Assertions.assertFalse(REGISTRY.hasSerializer(Point.class));
        Assertions.assertTrue(REGISTRY.getSerializer(Point.class).isEmpty());
    }

    // </editor-fold>

    @Test
    void simpleValueSerializerAndDeserializerAreCombined() {
        REGISTRY.registerSimpleValueSerializer(Point.class, value -> new DataObject(value.x + ":" + value.y));
        REGISTRY.registerSimpleValueDeserializer(Point.class, data -> Point.parse(data.getAsString()));

        Assertions.assertEquals("point=1:2\n", dump());
        Assertions.assertEquals(5, load().x);
    }

    @Test
    void simpleValueDeserializerAndSerializerAreCombinedInEitherOrder() {
        REGISTRY.registerSimpleValueDeserializer(Point.class, data -> Point.parse(data.getAsString()));
        REGISTRY.registerSimpleValueSerializer(Point.class, value -> new DataObject(value.x + ":" + value.y));

        Assertions.assertEquals("point=1:2\n", dump());
        Assertions.assertEquals(6, load().y);
    }

    @Test
    void aRecordComponentWithoutADeserializerIsReadByTheDefaultSerializer() {
        // a record component has no annotated config
        REGISTRY.registerSimpleValueSerializer(Wrapped.class, wrapped -> new DataObject(wrapped.text));
        WithHolder config = new WithHolder();
        PropertyConfig.getConfigResolver().load(config, Map.of("holder", Map.of("wrapped", "read")));
        Assertions.assertEquals("read", config.holder.wrapped().text);
    }

    @Test
    void aSimpleSerializerIsContextFree() {
        REGISTRY.registerSimpleSerializer(
                Point.class, data -> Point.parse(data.getAsString()), value -> new DataObject(value.x + ":" + value.y));
        Assertions.assertTrue(REGISTRY.getSerializer(Point.class).orElseThrow().isContextFree());
    }

    @Test
    void concurrentRegistrationsOfOneTypeLetExactlyOneWin() throws Exception {
        int threads = 16;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger rejected = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            try {
                for (int i = 0; i < threads; i++) {
                    futures.add(executor.submit(() -> {
                        start.await();
                        try {
                            REGISTRY.registerSerializer(Point.class, SERIALIZER);
                        } catch (IllegalArgumentException e) {
                            rejected.incrementAndGet();
                        }
                        return null;
                    }));
                }
            } finally {
                // lets the tasks run, so that closing the executor doesn't wait for them forever
                start.countDown();
            }
            for (Future<?> future : futures) {
                future.get();
            }
        }
        Assertions.assertEquals(threads - 1, rejected.get());
        Assertions.assertTrue(REGISTRY.hasSerializer(Point.class));
    }

    /// A type only this test registers serializers for.
    static final class Point {

        final int x;
        final int y;

        Point(int x, int y) {
            this.x = x;
            this.y = y;
        }

        static Point parse(String text) {
            String[] parts = text.split(":");
            return new Point(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        }
    }

    /// Read by the default serializer, so it needs an empty constructor.
    public static final class Wrapped {

        String text = "";

        @SuppressWarnings("unused")
        public Wrapped() {}

        Wrapped(String text) {
            this.text = text;
        }
    }

    record Holder(Wrapped wrapped) {}

    static class WithHolder {

        Holder holder = new Holder(new Wrapped("default"));
    }

    static class Subject {

        Point point = new Point(1, 2);
    }

    // <editor-fold desc="Lookups by raw class: subjects">

    /// A generic type only this test registers serializers for.
    static final class Box<T> {
        T point;
    }

    static class Elements {
        List<? extends Point> points = List.of(new Point(1, 2));
        List<Box<String>> boxes = new ArrayList<>();

        Elements() {
            Box<String> box = new Box<>();
            box.point = "b";
            this.boxes.add(box);
        }
    }

    static class Variables<P extends List<Point>, N extends List<Long>> {
        P points;
        Map<String, P> routes;
        List<N> numbers;
    }

    static class Recursive<T extends List<T>> {
        Map<String, T> lists = Map.of();
    }

    static class Routes {
        Map<String, ? extends List<Point>> routes = Map.of("home", List.of(new Point(1, 2)));
    }

    static class Points {
        List<? super Point> points = List.of(new Point(1, 2));
    }

    // </editor-fold>
}
