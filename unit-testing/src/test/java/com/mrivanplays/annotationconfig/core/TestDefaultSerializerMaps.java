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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// The data objects the default serializer writes: it builds plain maps and hands them on without
/// copying them, but what it returns still behaves as a mutable data object made from the map, and
/// what a registered serializer returns is still copied.
class TestDefaultSerializerMaps {

    private static FieldTypeSerializer<Object> serializer() {
        return SerializerRegistry.INSTANCE.getDefaultSerializer();
    }

    private static DataObject serialize(Object value) {
        return serializer()
                .serialize(
                        value,
                        SerializationContext.of(value.getClass(), value.getClass(), null),
                        AnnotationAccessor.EMPTY);
    }

    @AfterEach
    void unregister() {
        if (SerializerRegistry.INSTANCE.hasSerializer(Tagged.class)) {
            SerializerRegistry.INSTANCE.unregisterSerializer(Tagged.class);
        }
    }

    @Test
    void aWrittenObjectCanBeReadAndChanged() {
        DataObject written = serialize(new Outer());
        Assertions.assertFalse(written.isImmutable());
        Assertions.assertEquals(new DataObject(Map.of("a", 1, "b", "two")), written.get("inner"));
        Assertions.assertEquals(3, written.get("count").getAsInt());

        written.put("extra", "added");
        written.get("inner").put("c", 4);
        Assertions.assertEquals(
                Map.of("inner", Map.of("a", 1, "b", "two", "c", 4), "count", 3, "extra", "added"), written.getAsMap());
    }

    @Test
    void aWrittenObjectEqualsOneMadeFromItsMap() {
        DataObject written = serialize(new Outer());
        DataObject made = new DataObject(Map.of("inner", Map.of("a", 1, "b", "two"), "count", 3));
        Assertions.assertEquals(made, written);
        Assertions.assertEquals(made.hashCode(), written.hashCode());
    }

    @Test
    void aWrittenMapIsACopy() {
        Map<Object, Object> inner = new LinkedHashMap<>(Map.of("x", 1));
        Map<Object, Object> map = new LinkedHashMap<>();
        map.put(5, inner);
        DataObject written = serialize(map);

        // keys are text, as a data object made from the map has them
        Assertions.assertEquals(Map.of("5", Map.of("x", 1)), written.getAsMap());
        // the map it was written from is not changed through the data object, nor the other way
        written.get("5").put("y", 2);
        inner.put("z", 3);
        Assertions.assertEquals(Map.of("x", 1, "z", 3), inner);
        Assertions.assertEquals(Map.of("5", Map.of("x", 1, "y", 2)), written.getAsMap());
    }

    @Test
    void getAsMapOfAWrittenObjectIsACopy() {
        DataObject written = serialize(new Outer());
        Map<String, @Nullable Object> map = written.getAsMap();
        map.put("count", 4);
        Assertions.assertEquals(3, written.get("count").getAsInt());
    }

    @Test
    void whatARegisteredSerializerChangesIsWritten() {
        // a serializer that delegates to the default one and changes what it returns
        SerializerRegistry.INSTANCE.registerSerializer(Tagged.class, new FieldTypeSerializer<Tagged>() {
            @Override
            public @Nullable Tagged deserialize(
                    DataObject data, SerializationContext<Tagged> context, AnnotationAccessor annotations) {
                throw new UnsupportedOperationException();
            }

            @Override
            public DataObject serialize(
                    Tagged value, SerializationContext<Tagged> context, AnnotationAccessor annotations) {
                DataObject written = serializer()
                        .serialize(value, SerializationContext.of(Tagged.class, Tagged.class, null), annotations);
                written.put("tag", "added");
                return written;
            }
        });

        DataObject written = serialize(new HoldsTagged());
        Map<String, Object> tagged = Map.of("name", "n", "size", 1, "tag", "added");
        Assertions.assertEquals(Map.of("one", tagged, "list", List.of(tagged, tagged)), written.getAsMap());
    }

    static class Outer {

        Inner inner = new Inner();
        int count = 3;
    }

    static class Inner {

        int a = 1;
        String b = "two";
    }

    static class Tagged {

        String name = "n";
        int size = 1;
    }

    static class HoldsTagged {

        Tagged one = new Tagged();
        List<Tagged> list = List.of(new Tagged(), new Tagged());
    }
}
