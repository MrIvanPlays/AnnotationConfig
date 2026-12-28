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
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// `@Serializer`: on fields, type declarations, element types and the values of maps, together with
/// `@Polymorphic` and with registered serializers. The serializer is chosen before any format sees
/// its value, so one format is enough: YAML, which has sections and comments.
@SuppressWarnings("unused")
class TestSerializerAnnotation extends YamlTesting {

    private static final SerializerRegistry REGISTRY = SerializerRegistry.INSTANCE;

    private static final UUID ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    private static final UUID OTHER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static List<String> names(List<Tag> tags) {
        return tags.stream().map(tag -> tag.name).toList();
    }

    // <editor-fold desc="Fields">

    @Test
    void aFieldIsWrittenAndReadWithItsSerializer() {
        Assertions.assertEquals("""
            greeting: "HELLO"

            plain: "hello"

            id: "123e4567-e89b-12d3-a456-426614174000"

            name: "IVAN"
            """, RESOLVER.dumpToString(new Greetings()));

        Greetings config = load(new Greetings(), """
            greeting: "HI THERE"
            plain: "Hi There"
            id: "00000000-0000-0000-0000-000000000001"
            name: "BOB"
            """);
        Assertions.assertEquals("hi there", config.greeting);
        Assertions.assertEquals("Hi There", config.plain);
        Assertions.assertEquals(OTHER_ID, config.id);
        Assertions.assertEquals("bob", config.name.value);
    }

    @Test
    void aMissingOptionIsNotReadByItsSerializer() {
        // the serializers got the text "null", which this one read and the UUID's failed on
        Greetings config = load(new Greetings(), "plain: hi\ngreeting:\n");
        Assertions.assertEquals("hello", config.greeting);
        Assertions.assertEquals(ID, config.id);
    }

    @Test
    void theFieldsOfDataTypesAndRecordComponentsUseTheirSerializer() {
        Assertions.assertEquals("""
            profile:
              nick: "IVAN"
              level: 3

            account:
              owner: "IVAN"
              id: "123e4567-e89b-12d3-a456-426614174000"
            """, RESOLVER.dumpToString(new Holder()));

        Holder config = load(new Holder(), """
            profile:
              nick: "BOB"
              level: 5
            account:
              owner: "ALICE"
              id: "00000000-0000-0000-0000-000000000001"
            """);
        Assertions.assertEquals("bob", config.profile.nick);
        Assertions.assertEquals(5, config.profile.level);
        Assertions.assertEquals(new Account("alice", OTHER_ID), config.account);
    }

    @Test
    void aConfigObjectIsWrittenAndReadWholeByItsSerializer() {
        // the section takes the class comments when the field has none, as any section does
        Assertions.assertEquals("""
            # Written by FooSerializer
            foo:
              both: "x|y"

            # The field's own comment
            commented:
              both: "p|q"
            """, RESOLVER.dumpToString(new Sections()));

        Sections config = load(new Sections(), """
            foo:
              both: "1|2"
            commented:
              both: "3|4"
            """);
        Assertions.assertEquals(
                List.of("1", "2", "3", "4"),
                List.of(config.foo.a, config.foo.b, config.commented.a, config.commented.b));
    }

    @Test
    void theSchemaIsWhatTheSerializerAdds() {
        Map<String, Object> properties = schemaOf(new Greetings());
        Map<?, ?> id = (Map<?, ?>) properties.get("id");
        Assertions.assertEquals("string", id.get("type"));
        Assertions.assertEquals(ID.toString(), id.get("default"));
        // a serializer that adds nothing
        Assertions.assertEquals(Map.of("default", "HELLO"), properties.get("greeting"));
        Assertions.assertEquals(Map.of("type", "string", "default", "hello"), properties.get("plain"));
        Assertions.assertEquals(
                Map.of("default", "#java"), schemaOf(new Tagged()).get("tag"));
        Assertions.assertEquals(
                Map.of("description", "Written by FooSerializer", "default", Map.of("both", "x|y")),
                schemaOf(new Sections()).get("foo"));
    }

    @Test
    void aSerializerThatCantBeCreatedFailsWhenTheFieldIsUsed() {
        IllegalArgumentException dumping =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.dumpToString(new Uncreatable()));
        Assertions.assertTrue(
                dumping.getMessage().contains("does not have an empty constructor"), dumping.getMessage());
        Assertions.assertThrows(
                IllegalArgumentException.class, () -> load(new Uncreatable(), "greeting: \"HI THERE\"\n"));
        // an ignored field is never checked; failed while the class was read before
        Assertions.assertDoesNotThrow(() -> RESOLVER.dumpToString(new IgnoredUncreatable()));
    }

    // </editor-fold>

    // <editor-fold desc="Fields: subjects">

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

    static class Holder {

        Profile profile = new Profile();

        Account account = new Account("ivan", ID);
    }

    static class Profile {

        @Serializer(Shouting.class)
        String nick = "ivan";

        int level = 3;
    }

    record Account(
            @Serializer(Shouting.class) String owner,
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

    // <editor-fold desc="Types and elements">

    @Test
    void aSerializerOnAPrimitiveArrayAppliesToEachElement() {
        Numbers config = new Numbers();
        String written = assertDump("ids:\n  - 11\n  - 12\n", config);
        config.ids = new int[0];
        Assertions.assertArrayEquals(new int[] {1, 2}, load(config, written).ids);
    }

    @Test
    void theValuesOfMapsInAListUseTheirSerializerInBothDirections() {
        Groups config = new Groups();
        String written = assertDump("groups:\n  - a: 11\n  - {}\n", config);
        config.groups = List.of();
        Assertions.assertEquals(List.of(Map.of("a", 1), Map.of()), load(config, written).groups);
    }

    @Test
    void aMapInAWildcardBoundKeepsItsValueSerializer() {
        BoundedGroups config = new BoundedGroups();
        String written = assertDump("groups:\n  - a: 11\n  - {}\n", config);
        config.groups = List.of();
        Assertions.assertEquals(List.of(Map.of("a", 1), Map.of()), load(config, written).groups);
    }

    @Test
    void anArrayInAWildcardBoundKeepsItsGenericComponentType() {
        BoundedArrays config = load(new BoundedArrays(), "groups: [[{a: 11}]]\n");
        Map<String, Integer>[] maps = config.groups.getFirst();
        Assertions.assertEquals(Map.of("a", 1), maps[0]);
        Assertions.assertEquals("groups:\n  -   - a: 11\n", dump(config));
    }

    @Test
    void anEmptyMapInAMapIsKept() {
        GroupMaps config = new GroupMaps();
        String written = assertDump("groups:\n  x:\n    a: 11\n  y: {}\n", config);
        config.groups = Map.of();
        Assertions.assertEquals(Map.of("x", Map.of("a", 1), "y", Map.of()), load(config, written).groups);
    }

    @Test
    void theValuesOfMapsInAnArrayUseTheirSerializerInBothDirections() {
        GroupArray config = new GroupArray();
        String written = assertDump("groups:\n  - a: 11\n  - {}\n", config);
        config.groups = null;
        Assertions.assertArrayEquals(new Map<?, ?>[] {Map.of("a", 1), Map.of()}, load(config, written).groups);
    }

    @Test
    void aTypeDeclarationNamesTheSerializerOfItsValues() {
        Assertions.assertEquals(TAGGED, RESOLVER.dumpToString(new Tagged()));

        Tagged config = load(new Tagged(), """
            tag: "#kotlin"
            tags: ["#x", "#y"]
            plain: "mine"
            array: ["#z"]
            """);
        Assertions.assertEquals("kotlin", config.tag.name);
        Assertions.assertEquals(List.of("x", "y"), names(config.tags));
        Assertions.assertEquals("mine", config.plain.name);
        Assertions.assertEquals("z", config.array[0].name);
    }

    @Test
    void elementTypesAreWrittenAndReadWithTheirSerializer() {
        Assertions.assertEquals("""
            list:
              - "A"
              - "B"

            set:
              - "C"

            array:
              - "D"
              - "E"

            whole: "f+g"

            wildcard:
              - "H"
            """, RESOLVER.dumpToString(new Elements()));

        Elements config = load(new Elements(), """
            list: ["P", "Q"]
            set: ["R"]
            array: ["S", "T"]
            whole: "u+v"
            wildcard: ["W"]
            """);
        Assertions.assertEquals(List.of("p", "q"), config.list);
        Assertions.assertEquals(Set.of("r"), config.set);
        Assertions.assertEquals(List.of("s", "t"), Arrays.asList(config.array));
        Assertions.assertEquals(List.of("u", "v"), Arrays.asList(config.whole));
        Assertions.assertEquals(List.of("w"), config.wildcard);

        Map<String, Object> properties = schemaOf(new Elements());
        Assertions.assertEquals(
                Map.of("type", "array", "items", Map.of(), "default", List.of("A", "B")), properties.get("list"));
        Assertions.assertEquals(Map.of("default", "f+g"), properties.get("whole"));
    }

    @Test
    void nestedElementTypesAndMapValuesUseTheirSerializer() {
        Assertions.assertEquals("""
            lists:
              -   - "A"
                  - "B"

            values:
              c: "D"

            listValues:
              e:
                - "F"

            declaredValues:
              g: "#h"
            """, RESOLVER.dumpToString(new Nested()));

        Nested config = load(new Nested(), """
            lists: [["I"], ["J"]]
            values:
              k: "L"
            listValues:
              m: ["N", "O"]
            declaredValues:
              p: "#q"
            """);
        Assertions.assertEquals(List.of(List.of("i"), List.of("j")), config.lists);
        Assertions.assertEquals(Map.of("k", "l"), config.values);
        Assertions.assertEquals(Map.of("m", List.of("n", "o")), config.listValues);
        Assertions.assertEquals("q", config.declaredValues.get("p").name);
    }

    // </editor-fold>

    // <editor-fold desc="Types and elements: subjects">

    static class Numbers {
        @Serializer(Offset.class)
        int[] ids = {1, 2};
    }

    static class Groups {
        List<Map<String, @Serializer(Offset.class) Integer>> groups = List.of(Map.of("a", 1), Map.of());
    }

    static class BoundedGroups {
        List<? extends Map<String, @Serializer(Offset.class) Integer>> groups = List.of(Map.of("a", 1), Map.of());
    }

    static class BoundedArrays {
        List<? extends Map<String, @Serializer(Offset.class) Integer>[]> groups = List.of();
    }

    static class GroupMaps {
        Map<String, Map<String, @Serializer(Offset.class) Integer>> groups = new LinkedHashMap<>();

        GroupMaps() {
            this.groups.put("x", Map.of("a", 1));
            this.groups.put("y", Map.of());
        }
    }

    static class GroupArray {
        @SuppressWarnings("unchecked") // Java has no arrays of generic types
        Map<String, @Serializer(Offset.class) Integer>[] groups = new Map[] {Map.of("a", 1), Map.of()};
    }

    @NullMarked
    static final class Offset implements ContextFreeFieldTypeSerializer<Integer> {

        @Override
        public Integer deserializeSimple(DataObject data) {
            return data.getAsInt() - 10;
        }

        @Override
        public DataObject serializeSimple(Integer value) {
            return new DataObject(value + 10);
        }
    }

    private static final String TAGGED = """
        tag: "#java"

        tags:
          - "#a"
          - "#b"

        plain: "own"

        array:
          - "#c"
        """;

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

    static class Elements {

        List<@Serializer(Shouting.class) String> list = List.of("a", "b");

        Set<@Serializer(Shouting.class) String> set = Set.of("c");

        // Java puts the annotation on the element type: the elements'
        @Serializer(Shouting.class)
        String[] array = {"d", "e"};

        // on the array type: the whole array's
        String @Serializer(Joined.class) [] whole = {"f", "g"};

        List<? extends @Serializer(Shouting.class) String> wildcard = List.of("h");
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

    static class Nested {

        List<List<@Serializer(Shouting.class) String>> lists = List.of(List.of("a", "b"));

        Map<String, @Serializer(Shouting.class) String> values = Map.of("c", "d");

        Map<String, List<@Serializer(Shouting.class) String>> listValues = Map.of("e", List.of("f"));

        // by the serializer the declaration of Tag names
        Map<String, Tag> declaredValues = Map.of("g", new Tag("h"));
    }

    // </editor-fold>

    // <editor-fold desc="Registered serializers">

    @Test
    void aFieldsSerializerWinsOverTheRegisteredOne() {
        REGISTRY.registerSerializer(Word.class, new Word.Registered());
        try {
            // until 3.2.0 the value of a map was handed to the writer as it was
            Assertions.assertEquals("""
                shouted: "HI"

                plain: "registered:hi"

                values:
                  a: "registered:b"

                groups:
                  - c: "registered:d"
                """, RESOLVER.dumpToString(new Words()));

            Words config = load(new Words(), """
                shouted: "BYE"
                plain: "registered:bye"
                values:
                  c: "registered:d"
                groups:
                  - e: "registered:f"
                """);
            Assertions.assertEquals("bye", config.shouted.text);
            Assertions.assertEquals("bye", config.plain.text);
            Assertions.assertEquals("d", config.values.get("c").text);
            Assertions.assertEquals("f", config.groups.getFirst().get("e").text);
        } finally {
            REGISTRY.unregisterSerializer(Word.class);
        }
    }

    @Test
    void aRegisteredSerializerAppliesInContainersAtAnyDepth() {
        REGISTRY.registerSerializer(Word.class, new Word.Registered());
        try {
            String written = assertDump("""
                listValues:
                  a:
                    - "registered:b"

                mapValues:
                  c:
                    d: "registered:e"

                arrayValues:
                  f:
                    - "registered:g"

                listOfMaps:
                  - h:
                      - "registered:i"

                arrayOfLists:
                  -   - "registered:j"
                """, new DeepWords());
            DeepWords config = load(new DeepWords(), written.replace("registered:", "registered:new-"));
            Assertions.assertEquals("new-b", config.listValues.get("a").getFirst().text);
            Assertions.assertEquals("new-e", config.mapValues.get("c").get("d").text);
            Assertions.assertEquals("new-g", config.arrayValues.get("f")[0].text);
            Assertions.assertEquals(
                    "new-i", config.listOfMaps.getFirst().get("h").getFirst().text);
            Assertions.assertEquals("new-j", config.arrayOfLists[0].getFirst().text);
        } finally {
            REGISTRY.unregisterSerializer(Word.class);
        }
    }

    @Test
    void theDeclaredSerializerWinsOverTheRegisteredOne() {
        REGISTRY.registerSerializer(Tag.class, new Tag.Plain());
        try {
            Assertions.assertEquals(TAGGED, RESOLVER.dumpToString(new Tagged()));
            Assertions.assertEquals("kotlin", load(new Tagged(), "tag: \"#kotlin\"\n").tag.name);
        } finally {
            REGISTRY.unregisterSerializer(Tag.class);
        }
    }

    @Test
    void aRecordConfigObjectIsWrittenAndReadByItsRegisteredSerializer() {
        REGISTRY.registerSerializer(Pair.class, new Pair.Joined());
        try {
            // it was written field by field, but read by the serializer, which failed on the section
            Assertions.assertEquals("pair: \"a|b\"\n", RESOLVER.dumpToString(new Pairs()));
            Assertions.assertEquals(new Pair("c", "d"), load(new Pairs(), "pair: \"c|d\"\n").pair);
        } finally {
            REGISTRY.unregisterSerializer(Pair.class);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Registered serializers: subjects">

    static class Words {

        @Serializer(Word.Shouting.class)
        Word shouted = new Word("hi");

        Word plain = new Word("hi");

        Map<String, Word> values = Map.of("a", new Word("b"));

        List<Map<String, Word>> groups = List.of(Map.of("c", new Word("d")));
    }

    static class DeepWords {

        Map<String, List<Word>> listValues = Map.of("a", List.of(new Word("b")));

        Map<String, Map<String, Word>> mapValues = Map.of("c", Map.of("d", new Word("e")));

        Map<String, Word[]> arrayValues = Map.of("f", new Word[] {new Word("g")});

        List<Map<String, List<Word>>> listOfMaps = List.of(Map.of("h", List.of(new Word("i"))));

        @SuppressWarnings("unchecked") // Java has no arrays of generic types
        List<Word>[] arrayOfLists = new List[] {List.of(new Word("j"))};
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

    // </editor-fold>

    // <editor-fold desc="Polymorphic values">

    @Test
    void theSerializerWritesTheSectionBelowTheDiscriminator() {
        Assertions.assertEquals("""
            sized:
              type: "Circle"
              size: 2

            declared:
              type: "Square"
              side: "3cm"

            plain:
              type: "Circle"
              radius: 1

            list:
              - type: "Circle"
                radius: 4
              - type: "Square"
                side: "5cm"

            sizedList:
              - type: "Circle"
                size: 6
              - type: "Square"
                size: 7

            pet:
              type: "Dog"
              called: "rex"
            """, RESOLVER.dumpToString(new Shapes()));

        Shapes config = load(new Shapes(), """
            sized: {type: "Square", size: 12}
            declared: {type: "Square", side: "13cm"}
            plain: {type: "Square", side: "11cm"}
            list: [{type: "Square", side: "14cm"}, {type: "Circle", radius: 15}]
            sizedList: [{type: "Square", size: 16}]
            pet: {type: "Cat", called: "tom"}
            """);
        Assertions.assertEquals(new Square(12), config.sized);
        Assertions.assertEquals(new Square(13), config.declared);
        Assertions.assertEquals(new Square(11), config.plain);
        Assertions.assertEquals(List.of(new Square(14), new Circle(15)), config.list);
        Assertions.assertEquals(List.of(new Square(16)), config.sizedList);
        Assertions.assertEquals(new Cat("tom"), config.pet);
    }

    @Test
    void aRegisteredSerializerWritesTheSectionOfItsImplementation() {
        REGISTRY.registerSerializer(Car.class, new Car.Seats());
        // the serializer Square's declaration names wins over a registered one
        REGISTRY.registerSerializer(Square.class, new Car.Seats());
        try {
            String written = RESOLVER.dumpToString(new Vehicles());
            Assertions.assertEquals("""
                vehicle:
                  type: "Car"
                  seats: "2 seats"

                vehicles:
                  - type: "Car"
                    seats: "5 seats"
                  - type: "Bike"
                    gears: 21

                square:
                  type: "Square"
                  side: "3cm"
                """, written);

            Vehicles read = load(new Vehicles(), written);
            Assertions.assertEquals(new Car(2), read.vehicle);
            Assertions.assertEquals(List.of(new Car(5), new Bike(21)), read.vehicles);
            Assertions.assertEquals(new Square(3), read.square);
        } finally {
            REGISTRY.unregisterSerializer(Car.class);
            REGISTRY.unregisterSerializer(Square.class);
        }
    }

    @Test
    void aSerializerThatWritesNoSectionFails() {
        IllegalArgumentException error =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.dumpToString(new Bare()));
        Assertions.assertTrue(error.getMessage().contains("must write a section"), error.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Polymorphic values: subjects">

    static class Shapes {

        // the field's own serializer, for every implementation
        @Serializer(Sized.class)
        Shape sized = new Circle(2);

        // the serializer the declaration of Square names
        Shape declared = new Square(3);

        // Circle declares none: written field by field
        Shape plain = new Circle(1);

        List<Shape> list = List.of(new Circle(4), new Square(5));

        List<@Serializer(Sized.class) Shape> sizedList = List.of(new Circle(6), new Square(7));

        // the serializer the declaration of the polymorphic type names
        Pet pet = new Dog("rex");
    }

    @Polymorphic
    sealed interface Shape permits Circle, Square {}

    record Circle(int radius) implements Shape {}

    @Serializer(Square.Centimetres.class)
    record Square(int side) implements Shape {

        /// Writes the side with its unit.
        @NullMarked
        static final class Centimetres implements ContextFreeFieldTypeSerializer<Square> {

            @Override
            public Square deserializeSimple(DataObject data) {
                String side = Objects.requireNonNull(data.get("side")).getAsString();
                return new Square(Integer.parseInt(side.substring(0, side.length() - 2)));
            }

            @Override
            public DataObject serializeSimple(Square value) {
                DataObject data = new DataObject();
                data.put("side", value.side() + "cm");
                return data;
            }
        }
    }

    /// Writes any shape as its size; reads the implementation its context names.
    @NullMarked
    static final class Sized implements FieldTypeSerializer<Shape> {

        @Override
        public Shape deserialize(DataObject data, SerializationContext<Shape> context, AnnotationAccessor annotations) {
            int size = Objects.requireNonNull(data.get("size")).getAsInt();
            return context.getClassType() == Square.class ? new Square(size) : new Circle(size);
        }

        @Override
        public DataObject serialize(Shape value, SerializationContext<Shape> context, AnnotationAccessor annotations) {
            DataObject data = new DataObject();
            data.put("size", value instanceof Square square ? square.side() : ((Circle) value).radius());
            return data;
        }
    }

    @Polymorphic
    @Serializer(Pet.Called.class)
    public sealed interface Pet permits Cat, Dog {

        String name();

        /// Writes any pet as what it is called; reads the implementation its context names.
        @NullMarked
        final class Called implements FieldTypeSerializer<Pet> {

            @Override
            public Pet deserialize(DataObject data, SerializationContext<Pet> context, AnnotationAccessor annotations) {
                String name = Objects.requireNonNull(data.get("called")).getAsString();
                return context.getClassType() == Cat.class ? new Cat(name) : new Dog(name);
            }

            @Override
            public DataObject serialize(Pet value, SerializationContext<Pet> context, AnnotationAccessor annotations) {
                DataObject data = new DataObject();
                data.put("called", value.name());
                return data;
            }
        }
    }

    record Cat(String name) implements Pet {}

    record Dog(String name) implements Pet {}

    static class Vehicles {

        Vehicle vehicle = new Car(2);

        List<Vehicle> vehicles = List.of(new Car(5), new Bike(21));

        Shape square = new Square(3);
    }

    @Polymorphic
    sealed interface Vehicle permits Car, Bike {}

    /// Written by the serializer the test registers for it.
    record Car(int seats) implements Vehicle {

        /// Writes the seats with their unit; registered for `Car` and, to check that it is not used,
        /// for `Square`.
        @NullMarked
        static final class Seats implements ContextFreeFieldTypeSerializer<Object> {

            @Override
            public Object deserializeSimple(DataObject data) {
                String seats = Objects.requireNonNull(data.get("seats")).getAsString();
                return new Car(Integer.parseInt(seats.substring(0, seats.indexOf(' '))));
            }

            @Override
            public DataObject serializeSimple(Object value) {
                DataObject data = new DataObject();
                data.put("seats", ((Car) value).seats() + " seats");
                return data;
            }
        }
    }

    /// Written field by field.
    record Bike(int gears) implements Vehicle {}

    static class Bare {

        @Serializer(Bare.Text.class)
        Shape shape = new Circle(1);

        /// Writes a shape as text, which has no room for the discriminator.
        @NullMarked
        static final class Text implements ContextFreeFieldTypeSerializer<Shape> {

            @Override
            public Shape deserializeSimple(DataObject data) {
                return new Circle(1);
            }

            @Override
            public DataObject serializeSimple(Shape value) {
                return new DataObject("a shape");
            }
        }
    }

    // </editor-fold>
}
