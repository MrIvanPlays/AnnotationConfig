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

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// Which fields of a custom data type the default serializer reads and writes: static fields only
/// with `FIND_STATIC_FIELDS`, as for the fields of a config, and fields that a config class
/// inherits are found when an instance to reuse is looked up.
///
/// The data objects the default serializer writes: it builds plain maps and hands them on without
/// copying them, but what it returns still behaves as a mutable data object made from the map, and
/// what a registered serializer returns is still copied.
@SuppressWarnings("unused")
class TestDefaultSerializer {

    private static FieldTypeSerializer<Object> serializer() {
        return SerializerRegistry.INSTANCE.getDefaultSerializer();
    }

    private static AnnotationAccessor noAnnotations() {
        return AnnotationAccessor.EMPTY;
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

    // <editor-fold desc="Data types">

    @Test
    void constantsOfADataTypeAreNotWritten() {
        DataObject serialized = serializer()
                .serialize(new Data(), SerializationContext.of(Data.class, Data.class, null), noAnnotations());
        // CONSTANT was written as well before
        Assertions.assertEquals(Map.of("name", "name", "amount", 3), serialized.getAsMap());
    }

    @Test
    void constantsOfADataTypeAreWrittenWithFindStaticFields() {
        Settings settings = new Settings().put(ACDefaultSettings.FIND_STATIC_FIELDS, true);
        DataObject serialized = serializer()
                .serialize(
                        new Data(),
                        SerializationContext.of(Data.class, Data.class, (Object) null, settings),
                        noAnnotations());
        Assertions.assertEquals(Map.of("CONSTANT", "constant", "name", "name", "amount", 3), serialized.getAsMap());
    }

    @Test
    void aDataTypeWithAPrivateEmptyConstructorIsCreated() {
        Object read = serializer()
                .deserialize(
                        new DataObject(Map.of("name", "read", "amount", 2), true),
                        SerializationContext.of(PrivateConstructor.class, PrivateConstructor.class, null),
                        noAnnotations());
        // failed with "does not have an empty constructor" before: only public ones were found
        PrivateConstructor value = Assertions.assertInstanceOf(PrivateConstructor.class, read);
        Assertions.assertEquals("read", value.name);
        Assertions.assertEquals(2, value.amount);
    }

    // </editor-fold>

    // <editor-fold desc="Data types: subjects">

    static class PrivateConstructor {

        String name = "name";
        int amount = 1;

        private PrivateConstructor() {}
    }

    static class Data {

        static final String CONSTANT = "constant";

        String name = "name";
        int amount = 3;
    }

    // </editor-fold>

    // <editor-fold desc="Fields of a parent class">

    @Test
    void anInstanceInAFieldOfTheParentClassIsReused() {
        Child config = new Child();
        Holder existing = config.holder;
        // no default value in the context, so the instance is looked up by the field's name
        Object read = serializer()
                .deserialize(
                        new DataObject(Map.of("name", "read"), true),
                        SerializationContext.of("holder", null, Holder.class, Holder.class, config),
                        noAnnotations());
        // a new Holder without the existing amount before
        Assertions.assertSame(existing, read);
        Assertions.assertEquals("read", existing.name);
        Assertions.assertEquals(7, existing.amount);
    }

    @Test
    void aMissingRecordComponentKeepsTheValueOfAFieldOfTheParentClass() {
        Settings settings =
                new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.USE_DEFAULT_VALUE);
        Object read = serializer()
                .deserialize(
                        new DataObject(Map.of("name", "read"), true),
                        SerializationContext.of("pair", null, Pair.class, Pair.class, new Child(), settings),
                        noAnnotations());
        // the amount had no value, which failed to create the record before
        Assertions.assertEquals(new Pair("read", 7), read);
    }

    // </editor-fold>

    // <editor-fold desc="Fields of a parent class: subjects">

    public static class Holder {

        public String name = "default";
        public int amount;

        public Holder() {}

        Holder(String name, int amount) {
            this.name = name;
            this.amount = amount;
        }
    }

    public record Pair(String name, int amount) {}

    static class Parent {

        Holder holder = new Holder("kept", 7);
        Pair pair = new Pair("kept", 7);
    }

    static class Child extends Parent {}

    // </editor-fold>

    // <editor-fold desc="Written objects">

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
        SerializerRegistry.INSTANCE.registerSerializer(Tagged.class, new FieldTypeSerializer<>() {
            @Override
            public @Nullable Tagged deserialize(
                    @NonNull DataObject data,
                    @NonNull SerializationContext<Tagged> context,
                    @NonNull AnnotationAccessor annotations) {
                throw new UnsupportedOperationException();
            }

            @Override
            @NonNull
            public DataObject serialize(
                    @NonNull Tagged value,
                    @NonNull SerializationContext<Tagged> context,
                    @NonNull AnnotationAccessor annotations) {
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

    // </editor-fold>

    // <editor-fold desc="Written objects: subjects">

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

    // </editor-fold>
}
