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

import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@Serializer` on config fields and on the field of a type with one field, in every format.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestFieldSerializer extends Scenario {

    // the formats run in parallel, and register the same serializer
    private static final String WORD_SERIALIZER = "TestFieldSerializer.Word";

    static final UUID ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    TestFieldSerializer(Format format) {
        super(format, "serializer");
    }

    // <editor-fold desc="Serializers">

    @Test
    void aFieldIsWrittenAndReadWithItsSerializer() {
        String written = assertDump("greetings", new Greetings());
        Greetings read = loadText(new Greetings(), written);
        Assertions.assertEquals("hello", read.greeting);
        Assertions.assertEquals(ID, read.id);
        Assertions.assertEquals("ivan", read.name.value);

        Greetings config = load(new Greetings(), "greetings-read");
        Assertions.assertEquals("hi there", config.greeting);
        Assertions.assertEquals("Hi There", config.plain);
        Assertions.assertEquals(UUID.fromString("00000000-0000-0000-0000-000000000001"), config.id);
        Assertions.assertEquals("bob", config.name.value);
    }

    @Test
    @ResourceLock(WORD_SERIALIZER)
    void itWinsOverTheRegisteredSerializer() {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        registry.registerSerializer(Word.class, new Word.Registered());
        try {
            String written = assertDump("registered", new Words());
            Words read = new Words();
            read.shouted = new Word("");
            read.plain = new Word("");
            loadText(read, written);
            Assertions.assertEquals("hi", read.shouted.text);
            Assertions.assertEquals("hi", read.plain.text);
        } finally {
            registry.unregisterSerializer(Word.class);
        }
    }

    @Test
    void theSchemaHoldsOnlyTheDefault() {
        Map<String, Object> properties =
                properties(this.resolver.schema(new Greetings()).asMap());
        // only the serializer knows what it writes; UUID was described as an object of its fields
        Assertions.assertEquals(Map.of("default", ID.toString()), properties.get("id"));
        Assertions.assertEquals(Map.of("default", "HELLO"), properties.get("greeting"));
        Assertions.assertEquals(Map.of("type", "string", "default", "hello"), properties.get("plain"));
    }

    // </editor-fold>

    // <editor-fold desc="Invalid annotations">

    @Test
    void aSerializerThatCantBeCreatedFailsWhenTheFieldIsUsed() {
        IllegalArgumentException dumping =
                Assertions.assertThrows(IllegalArgumentException.class, () -> dump(new Uncreatable()));
        Assertions.assertTrue(
                dumping.getMessage().contains("does not have an empty constructor"), dumping.getMessage());
        Assertions.assertThrows(IllegalArgumentException.class, () -> load(new Uncreatable(), "greetings-read"));
        // an ignored field is never checked; failed while the class was read before
        Assertions.assertDoesNotThrow(() -> dump(new IgnoredUncreatable()));
    }

    // </editor-fold>

    @SuppressWarnings("unchecked")
    static Map<String, Object> properties(Map<String, Object> schema) {
        return (Map<String, Object>) schema.get("properties");
    }

    // <editor-fold desc="Serializers: subjects">

    static class Greetings {

        @Serializer(Shouting.class)
        String greeting = "hello";

        String plain = "hello";

        @Serializer(UuidToStringSerializer.class)
        UUID id = ID;

        // a type with one field is written as that field's value
        Name name = new Name("ivan");
    }

    /// Writes text in upper case and reads it in lower case, so that a test sees which serializer ran.
    /// Its constructor is private: `@Serializer` creates it anyway.
    @NullMarked
    static final class Shouting implements ContextFreeFieldTypeSerializer<String> {

        private Shouting() {}

        @Override
        public String deserializeSimple(DataObject data) {
            return data.getAsString().toLowerCase(Locale.ROOT);
        }

        @Override
        public DataObject serializeSimple(String value) {
            return new DataObject(value.toUpperCase(Locale.ROOT));
        }
    }

    static class Name {

        @Serializer(Shouting.class)
        String value;

        Name() {}

        Name(String value) {
            this.value = value;
        }
    }

    static class Words {

        @Serializer(Word.Shouting.class)
        Word shouted = new Word("hi");

        Word plain = new Word("hi");
    }

    static final class Word {

        String text;

        Word(String text) {
            this.text = text;
        }

        /// Registered for every `Word`: writes it with a prefix.
        @NullMarked
        static final class Registered implements ContextFreeFieldTypeSerializer<Word> {

            @Override
            public Word deserializeSimple(DataObject data) {
                return new Word(data.getAsString().substring("registered:".length()));
            }

            @Override
            public DataObject serializeSimple(Word value) {
                return new DataObject("registered:" + value.text);
            }
        }

        /// Writes a `Word` in upper case and reads it in lower case.
        @NullMarked
        static final class Shouting implements ContextFreeFieldTypeSerializer<Word> {

            @Override
            public Word deserializeSimple(DataObject data) {
                return new Word(data.getAsString().toLowerCase(Locale.ROOT));
            }

            @Override
            public DataObject serializeSimple(Word value) {
                return new DataObject(value.text.toUpperCase(Locale.ROOT));
            }
        }
    }

    // </editor-fold>

    // <editor-fold desc="Invalid annotations: subjects">

    static class Uncreatable {

        @Serializer(NoEmptyConstructor.class)
        String greeting = "hello";
    }

    static class IgnoredUncreatable {

        @Ignore
        @Serializer(NoEmptyConstructor.class)
        String ignored = "hello";

        String plain = "hello";
    }

    @NullMarked
    static final class NoEmptyConstructor implements ContextFreeFieldTypeSerializer<String> {

        NoEmptyConstructor(String ignored) {}

        @Override
        public String deserializeSimple(DataObject data) {
            return data.getAsString();
        }

        @Override
        public DataObject serializeSimple(String value) {
            return new DataObject(value);
        }
    }

    // </editor-fold>
}
