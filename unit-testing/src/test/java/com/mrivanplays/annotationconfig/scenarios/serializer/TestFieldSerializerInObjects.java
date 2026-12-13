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

package com.mrivanplays.annotationconfig.scenarios.serializer;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@Serializer` on the fields of custom data types and on record components, which are written as
/// maps: in every format with sections.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.WITH_SECTIONS)
class TestFieldSerializerInObjects extends Scenario {

    // the formats run in parallel, and register the same serializers
    private static final String REGISTERED = "TestFieldSerializerInObjects.registered";

    TestFieldSerializerInObjects(Format format) {
        super(format, "serializer");
    }

    @Test
    void theFieldsOfDataTypesAndRecordComponentsUseTheirSerializer() {
        String written = assertDump("objects", new Holder());
        Holder read = loadText(new Holder(), written);
        Assertions.assertEquals("ivan", read.profile.nick);
        Assertions.assertEquals(3, read.profile.level);
        Assertions.assertEquals(new Account("ivan", TestFieldSerializer.ID), read.account);

        Holder config = load(new Holder(), "objects-read");
        Assertions.assertEquals("bob", config.profile.nick);
        Assertions.assertEquals(5, config.profile.level);
        Assertions.assertEquals(
                new Account("alice", UUID.fromString("00000000-0000-0000-0000-000000000001")), config.account);
    }

    @Test
    void aConfigObjectIsWrittenAndReadWholeByItsSerializer() {
        // the section takes the class comments when the field has none, as any section does
        String written = assertDump("config-object", new Sections());
        Sections read = loadText(new Sections(), written);
        Assertions.assertEquals(
                List.of("x", "y", "p", "q"), List.of(read.foo.a, read.foo.b, read.commented.a, read.commented.b));

        Sections config = load(new Sections(), "config-object-read");
        Assertions.assertEquals(
                List.of("1", "2", "3", "4"),
                List.of(config.foo.a, config.foo.b, config.commented.a, config.commented.b));

        Map<String, Object> properties = TestFieldSerializer.properties(
                this.resolver.schema(new Sections()).asMap());
        Assertions.assertEquals(
                Map.of("description", "Written by FooSerializer", "default", Map.of("both", "x|y")),
                properties.get("foo"));
    }

    @Test
    void nestedElementTypesAndMapValuesUseTheirSerializer() {
        String written = assertDump("nested", new Nested());
        Nested read = loadText(new Nested(), written);
        Assertions.assertEquals(List.of(List.of("a", "b")), read.lists);
        Assertions.assertEquals(Map.of("c", "d"), read.values);
        Assertions.assertEquals(Map.of("e", List.of("f")), read.listValues);
        Assertions.assertEquals("h", read.declaredValues.get("g").name);

        Nested config = load(new Nested(), "nested-read");
        Assertions.assertEquals(List.of(List.of("i"), List.of("j")), config.lists);
        Assertions.assertEquals(Map.of("k", "l"), config.values);
        Assertions.assertEquals(Map.of("m", List.of("n", "o")), config.listValues);
        Assertions.assertEquals("q", config.declaredValues.get("p").name);
    }

    @Test
    @ResourceLock(REGISTERED)
    void aRecordConfigObjectIsWrittenAndReadByItsRegisteredSerializer() {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        registry.registerSerializer(Pair.class, new Pair.Joined());
        try {
            // it was written field by field, but read by the serializer, which failed on the section
            String written = assertDump("registered-record", new Pairs());
            Pairs read = new Pairs();
            read.pair = new Pair("", "");
            loadText(read, written);
            Assertions.assertEquals(new Pair("a", "b"), read.pair);
        } finally {
            registry.unregisterSerializer(Pair.class);
        }
    }

    @Test
    @ResourceLock(REGISTERED)
    void registeredSerializersWriteTheValuesOfMaps() {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        registry.registerSerializer(Coin.class, new Coin.Registered());
        try {
            // until 3.2.0 the coin was handed to the writer as it was
            String written = assertDump("registered-map-values", new Purse());
            Purse read = new Purse();
            read.coins = Map.of();
            loadText(read, written);
            Assertions.assertEquals(5, read.coins.get("gold").value);
        } finally {
            registry.unregisterSerializer(Coin.class);
        }
    }
    // <editor-fold desc="Subjects">

    static class Holder {

        Profile profile = new Profile();

        Account account = new Account("ivan", TestFieldSerializer.ID);
    }

    static class Profile {

        @Serializer(TestFieldSerializer.Shouting.class)
        String nick = "ivan";

        int level = 3;
    }

    record Account(
            @Serializer(TestFieldSerializer.Shouting.class) String owner,
            @Serializer(UuidToStringSerializer.class) UUID id) {}

    static class Sections {

        @ConfigObject
        @Serializer(FooSerializer.class)
        Foo foo = new Foo("x", "y");

        @Comment("The field's own comment")
        @ConfigObject
        @Serializer(FooSerializer.class)
        Foo commented = new Foo("p", "q");
    }

    @Comment("Written by FooSerializer")
    static class Foo {

        String a;
        String b;

        Foo(String a, String b) {
            this.a = a;
            this.b = b;
        }
    }

    /// Writes a [Foo] as one key that holds both of its values, so that a test sees that the
    /// serializer wrote the section and not its fields.
    @NullMarked
    static final class FooSerializer implements ContextFreeFieldTypeSerializer<Foo> {

        @Override
        public Foo deserializeSimple(DataObject data) {
            String both = Objects.requireNonNull(data.get("both")).getAsString();
            int separator = both.indexOf('|');
            return new Foo(both.substring(0, separator), both.substring(separator + 1));
        }

        @Override
        public DataObject serializeSimple(Foo value) {
            DataObject data = new DataObject();
            data.put("both", value.a + "|" + value.b);
            return data;
        }
    }

    static class Nested {

        List<List<@Serializer(TestFieldSerializer.Shouting.class) String>> lists = List.of(List.of("a", "b"));

        Map<String, @Serializer(TestFieldSerializer.Shouting.class) String> values = Map.of("c", "d");

        Map<String, List<@Serializer(TestFieldSerializer.Shouting.class) String>> listValues =
                Map.of("e", List.of("f"));

        // by the serializer the declaration of Tag names
        Map<String, TestSerializerOnTypes.Tag> declaredValues = Map.of("g", new TestSerializerOnTypes.Tag("h"));
    }

    static class Pairs {

        @ConfigObject
        Pair pair = new Pair("a", "b");
    }

    record Pair(String left, String right) {

        /// Writes both as one text, `left|right`.
        @NullMarked
        static final class Joined implements ContextFreeFieldTypeSerializer<Pair> {

            @Override
            public Pair deserializeSimple(DataObject data) {
                String text = data.getAsString();
                int bar = text.indexOf('|');
                return new Pair(text.substring(0, bar), text.substring(bar + 1));
            }

            @Override
            public DataObject serializeSimple(Pair value) {
                return new DataObject(value.left() + "|" + value.right());
            }
        }
    }

    static class Purse {

        Map<String, Coin> coins = Map.of("gold", new Coin(5));
    }

    static final class Coin {

        final int value;

        Coin(int value) {
            this.value = value;
        }

        @NullMarked
        static final class Registered implements ContextFreeFieldTypeSerializer<Coin> {

            @Override
            public Coin deserializeSimple(DataObject data) {
                return new Coin(Integer.parseInt(data.getAsString().substring("coin:".length())));
            }

            @Override
            public DataObject serializeSimple(Coin value) {
                return new DataObject("coin:" + value.value);
            }
        }
    }
    // </editor-fold>
}
