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

import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@Serializer` on the declaration of a type and on element types, in every format.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestSerializerOnTypes extends Scenario {

    // the formats run in parallel, and register the same serializer
    private static final String LABEL_SERIALIZER = "TestSerializerOnTypes.Label";

    TestSerializerOnTypes(Format format) {
        super(format, "serializer");
    }

    static List<String> names(List<Tag> tags) {
        return tags.stream().map(tag -> tag.name).toList();
    }

    // <editor-fold desc="Type declarations">

    @Test
    void aTypeDeclarationNamesTheSerializerOfItsValues() {
        String written = assertDump("declared", new Tagged());
        Tagged read = loadText(new Tagged(), written);
        Assertions.assertEquals("java", read.tag.name);
        Assertions.assertEquals(List.of("a", "b"), names(read.tags));
        Assertions.assertEquals("own", read.plain.name);
        Assertions.assertEquals("c", read.array[0].name);

        Tagged config = load(new Tagged(), "declared-read");
        Assertions.assertEquals("kotlin", config.tag.name);
        Assertions.assertEquals(List.of("x", "y"), names(config.tags));
        Assertions.assertEquals("mine", config.plain.name);
        Assertions.assertEquals("z", config.array[0].name);
    }

    @Test
    @ResourceLock(LABEL_SERIALIZER)
    void theDeclaredSerializerWinsOverTheRegisteredOne() {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        registry.registerSerializer(Label.class, new Label.Registered());
        try {
            String written = assertDump("declared-registered", new Labelled());
            Labelled read = new Labelled();
            read.label = new Label("");
            loadText(read, written);
            Assertions.assertEquals("x", read.label.text);
        } finally {
            registry.unregisterSerializer(Label.class);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Element types">

    @Test
    void elementTypesAreWrittenAndReadWithTheirSerializer() {
        String written = assertDump("elements", new Elements());
        Elements read = loadText(new Elements(), written);
        Assertions.assertEquals(List.of("a", "b"), read.list);
        Assertions.assertEquals(Set.of("c"), read.set);
        Assertions.assertEquals(List.of("d", "e"), Arrays.asList(read.array));
        Assertions.assertEquals(List.of("f", "g"), Arrays.asList(read.whole));
        Assertions.assertEquals(List.of("h"), read.wildcard);

        Elements config = load(new Elements(), "elements-read");
        Assertions.assertEquals(List.of("p", "q"), config.list);
        Assertions.assertEquals(Set.of("r"), config.set);
        Assertions.assertEquals(List.of("s", "t"), Arrays.asList(config.array));
        Assertions.assertEquals(List.of("u", "v"), Arrays.asList(config.whole));
        Assertions.assertEquals(List.of("w"), config.wildcard);
    }

    @Test
    void theSchemaHoldsOnlyTheDefaults() {
        Map<String, Object> properties = TestFieldSerializer.properties(
                this.resolver.schema(new Elements()).asMap());
        Assertions.assertEquals(
                Map.of("type", "array", "items", Map.of(), "default", List.of("A", "B")), properties.get("list"));
        Assertions.assertEquals(Map.of("default", "f+g"), properties.get("whole"));
        properties = TestFieldSerializer.properties(
                this.resolver.schema(new Tagged()).asMap());
        Assertions.assertEquals(Map.of("default", "#java"), properties.get("tag"));
    }

    // </editor-fold>

    // <editor-fold desc="Type declarations: subjects">

    static class Tagged {

        Tag tag = new Tag("java");

        List<Tag> tags = List.of(new Tag("a"), new Tag("b"));

        // the field's own serializer wins over the declared one
        @Serializer(Tag.Plain.class)
        Tag plain = new Tag("own");

        Tag[] array = {new Tag("c")};
    }

    /// Written with a `#` before its name, by the serializer its declaration names.
    @Serializer(Tag.Hashed.class)
    static final class Tag {

        final String name;

        Tag(String name) {
            this.name = name;
        }

        @NullMarked
        static final class Hashed implements ContextFreeFieldTypeSerializer<Tag> {

            @Override
            public Tag deserializeSimple(DataObject data) {
                return new Tag(data.getAsString().substring(1));
            }

            @Override
            public DataObject serializeSimple(Tag value) {
                return new DataObject("#" + value.name);
            }
        }

        @NullMarked
        static final class Plain implements ContextFreeFieldTypeSerializer<Tag> {

            @Override
            public Tag deserializeSimple(DataObject data) {
                return new Tag(data.getAsString());
            }

            @Override
            public DataObject serializeSimple(Tag value) {
                return new DataObject(value.name);
            }
        }
    }

    static class Labelled {

        Label label = new Label("x");
    }

    /// Declares a serializer, and the test registers another one.
    @Serializer(Label.Declared.class)
    static final class Label {

        String text;

        Label(String text) {
            this.text = text;
        }

        @NullMarked
        static final class Declared implements ContextFreeFieldTypeSerializer<Label> {

            @Override
            public Label deserializeSimple(DataObject data) {
                return new Label(data.getAsString().substring("declared:".length()));
            }

            @Override
            public DataObject serializeSimple(Label value) {
                return new DataObject("declared:" + value.text);
            }
        }

        @NullMarked
        static final class Registered implements ContextFreeFieldTypeSerializer<Label> {

            @Override
            public Label deserializeSimple(DataObject data) {
                return new Label(data.getAsString().substring("registered:".length()));
            }

            @Override
            public DataObject serializeSimple(Label value) {
                return new DataObject("registered:" + value.text);
            }
        }
    }

    // </editor-fold>

    // <editor-fold desc="Element types: subjects">

    static class Elements {

        List<@Serializer(TestFieldSerializer.Shouting.class) String> list = List.of("a", "b");

        Set<@Serializer(TestFieldSerializer.Shouting.class) String> set = Set.of("c");

        // Java puts the annotation on the element type: the elements'
        @Serializer(TestFieldSerializer.Shouting.class)
        String[] array = {"d", "e"};

        // on the array type: the whole array's
        String @Serializer(Joined.class) [] whole = {"f", "g"};

        List<? extends @Serializer(TestFieldSerializer.Shouting.class) String> wildcard = List.of("h");
    }

    /// Writes an array of text as one text, its elements joined with `+`.
    @NullMarked
    static final class Joined implements ContextFreeFieldTypeSerializer<String[]> {

        @Override
        public String[] deserializeSimple(DataObject data) {
            return data.getAsString().split("\\+");
        }

        @Override
        public DataObject serializeSimple(String[] value) {
            return new DataObject(String.join("+", value));
        }
    }

    // </editor-fold>
}
