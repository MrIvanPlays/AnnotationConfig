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
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.SkipSchemaDefault;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.ConfigSchema;
import com.mrivanplays.annotationconfig.core.serialization.AdvancedEnumSerializer;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.helpers.DurationSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.LocaleToStringSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.PathToStringSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UriToStringSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// [ConfigSchema] writes JSON by hand, and serializers describe their values in it; what else a generated
/// schema holds is in `TestSchemaGenerator`.
class TestConfigSchema extends YamlTesting {

    private static final ConfigSchema SCHEMA = new ConfigSchema(Map.of("type", "object"));

    private static final ConfigSchema OTHER = new ConfigSchema(Map.of("type", "string"));

    private static Map<String, Object> map(Object... entries) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((String) entries[i], entries[i + 1]);
        }
        return map;
    }

    @Test
    void stringsAreEscaped() {
        ConfigSchema schema = new ConfigSchema(map("a\"b", "q\" b\\ n\n r\r t\t \u0001 é"));

        Assertions.assertEquals("{\n  \"a\\\"b\": \"q\\\" b\\\\ n\\n r\\r t\\t \\u0001 é\"\n}\n", schema.toJson());
    }

    @Test
    void numbersAreWrittenExactly() {
        ConfigSchema schema = new ConfigSchema(map(
                "int",
                1,
                "float",
                0.1f,
                "double",
                2.5,
                "decimal",
                new BigDecimal("0.10000000000000000001"),
                "big",
                new BigInteger("123456789012345678901234567890")));

        Assertions.assertEquals("""
            {
              "int": 1,
              "float": 0.1,
              "double": 2.5,
              "decimal": 0.10000000000000000001,
              "big": 123456789012345678901234567890
            }
            """, schema.toJson());
    }

    @Test
    void numbersJsonCantHoldAreNull() {
        ConfigSchema schema = new ConfigSchema(map("nan", Double.NaN, "inf", Float.POSITIVE_INFINITY));

        Assertions.assertEquals("{\n  \"nan\": null,\n  \"inf\": null\n}\n", schema.toJson());
    }

    @Test
    void emptyContainersStayOnOneLine() {
        ConfigSchema schema = new ConfigSchema(map("map", Map.of(), "list", List.of(), "nested", List.of(List.of())));

        Assertions.assertEquals("""
            {
              "map": {},
              "list": [],
              "nested": [
                []
              ]
            }
            """, schema.toJson());
        Assertions.assertEquals("{}\n", new ConfigSchema(Map.of()).toJson());
    }

    @Test
    void valuesJsonCantHoldAreRejected() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> new ConfigSchema(map("a", new Object())));
        Assertions.assertThrows(IllegalArgumentException.class, () -> new ConfigSchema(map("a", Map.of(1, "b"))));
    }

    @Test
    void theSchemaIsACopyThatCantBeModified() {
        List<Object> list = new ArrayList<>(List.of("a"));
        ConfigSchema schema = new ConfigSchema(map("list", list));
        list.add("b");

        Assertions.assertEquals(List.of("a"), schema.asMap().get("list"));
        //noinspection DataFlowIssue: done on purpose
        Assertions.assertThrows(
                UnsupportedOperationException.class, () -> schema.asMap().put("b", "c"));
        Assertions.assertEquals(new ConfigSchema(map("list", List.of("a"))), schema);
    }

    // <editor-fold desc="Files">

    @Test
    void writeCreatesTheDirectoriesAndReplacesAFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("a").resolve("b").resolve("config.schema.json");
        SCHEMA.write(file);

        Assertions.assertEquals(SCHEMA.toJson(), Files.readString(file));
        OTHER.write(file);
        Assertions.assertEquals(OTHER.toJson(), Files.readString(file));
    }

    @Test
    void writeToAFileWritesAsToItsPath(@TempDir Path dir) throws IOException {
        File file = dir.resolve("a").resolve("config.schema.json").toFile();
        SCHEMA.write(file);

        Assertions.assertEquals(SCHEMA.toJson(), Files.readString(file.toPath()));
        OTHER.write(file);
        Assertions.assertEquals(OTHER.toJson(), Files.readString(file.toPath()));
    }

    @Test
    void writeIfMissingWritesAMissingFile(@TempDir Path dir) throws IOException {
        Path path = dir.resolve("a").resolve("path.schema.json");
        File file = dir.resolve("b").resolve("file.schema.json").toFile();
        SCHEMA.writeIfMissing(path);
        SCHEMA.writeIfMissing(file);

        Assertions.assertEquals(SCHEMA.toJson(), Files.readString(path));
        Assertions.assertEquals(SCHEMA.toJson(), Files.readString(file.toPath()));
    }

    @Test
    void writeIfMissingKeepsAnExistingFile(@TempDir Path dir) throws IOException {
        Path path = dir.resolve("path.schema.json");
        File file = dir.resolve("file.schema.json").toFile();
        SCHEMA.write(path);
        SCHEMA.write(file);

        // also when it is outdated
        OTHER.writeIfMissing(path);
        OTHER.writeIfMissing(file);

        Assertions.assertEquals(SCHEMA.toJson(), Files.readString(path));
        Assertions.assertEquals(SCHEMA.toJson(), Files.readString(file.toPath()));
    }

    @Test
    void aDirectoryIsLeftByWriteIfMissingAndRejectedByWrite(@TempDir Path dir) throws IOException {
        Path directory = Files.createDirectory(dir.resolve("config.schema.json"));

        SCHEMA.writeIfMissing(directory);
        SCHEMA.writeIfMissing(directory.toFile());
        Assertions.assertTrue(Files.isDirectory(directory));
        Assertions.assertThrows(UncheckedIOException.class, () -> SCHEMA.write(directory));
        Assertions.assertThrows(UncheckedIOException.class, () -> SCHEMA.write(directory.toFile()));
    }

    // </editor-fold>

    @Test
    void writingToAWriterWritesTheJson() {
        ConfigSchema schema = new ConfigSchema(map("a", true));
        StringWriter writer = new StringWriter();
        schema.write(writer);

        Assertions.assertEquals("{\n  \"a\": true\n}\n", writer.toString());
        Assertions.assertEquals(schema.toJson(), schema.toString());
    }

    // <editor-fold desc="Serializers">

    private static Map<String, Object> described(ContextFreeFieldTypeSerializer<?> serializer) {
        Map<String, Object> schema = new LinkedHashMap<>();
        serializer.populateSchema(schema);
        return schema;
    }

    /// Asserts that the pattern of `serializer` accepts the texts of `valid` and none of `invalid`, as
    /// reading them does.
    private static void assertPattern(
            ContextFreeFieldTypeSerializer<?> serializer, List<String> valid, List<String> invalid) {
        Pattern pattern = Pattern.compile((String) described(serializer).get("pattern"));
        for (String text : valid) {
            Assertions.assertDoesNotThrow(() -> serializer.deserializeSimple(new DataObject(text)), text);
            Assertions.assertTrue(pattern.matcher(text).find(), text);
        }
        for (String text : invalid) {
            Assertions.assertThrows(
                    IllegalArgumentException.class, () -> serializer.deserializeSimple(new DataObject(text)), text);
            Assertions.assertFalse(pattern.matcher(text).find(), text);
        }
    }

    @Test
    void theLibrarysSerializersDescribeWhatTheyRead() {
        assertPattern(
                new UuidToStringSerializer(),
                List.of("", " 123E4567-e89b-12d3-a456-426614174000 "),
                List.of("1-2-3-4-5", "123e4567e89b12d3a456426614174000", "nothing"));
        assertPattern(
                new DurationSerializer(ChronoUnit.MINUTES),
                List.of("", "30s", "-5M", "+2h", " 1d ", "PT1H30M", "-pt1.5s"),
                List.of("30", "s", "5 m", "1.5h", "2w"));
        assertPattern(
                new UriToStringSerializer("https"::equals),
                List.of("", "https://example.com", " HTTPS://example.com/a?b=c "),
                List.of("example.com/path", "//example.com", "1https://example.com"));
        Assertions.assertEquals(Map.of("type", "string"), described(new UriToStringSerializer()));
        Assertions.assertEquals(Map.of("type", "string"), described(new LocaleToStringSerializer()));
        Assertions.assertEquals(Map.of("type", "string"), described(new PathToStringSerializer()));
        Assertions.assertEquals(
                Map.of("type", "string", "examples", List.of("very hard", "easy")),
                described(AdvancedEnumSerializer.forEnum(Level.class)));
    }

    private static final Map<String, Object> POINT = Map.of("type", "string", "description", "x and y");

    private static Map<String, Object> with() {
        Map<String, Object> added = new LinkedHashMap<>(TestConfigSchema.POINT);
        added.put("default", "1,2");
        return added;
    }

    @Test
    void aValueIsDescribedWhereverItsSerializerWritesIt() {
        Map<String, Object> properties = schemaOf(new Points());

        Assertions.assertEquals(with(), properties.get("plain"));
        // the comment replaces the description, and @Min adds nothing
        Assertions.assertEquals(
                Map.of("type", "string", "description", "the spawn", "default", "1,2"), properties.get("commented"));
        Assertions.assertEquals(POINT, ((Map<?, ?>) properties.get("list")).get("items"));
        Assertions.assertEquals(POINT, ((Map<?, ?>) properties.get("map")).get("additionalProperties"));
        // a section, which the serializer writes as a value
        Assertions.assertEquals(with(), properties.get("section"));
        // a serializer that describes nothing
        Assertions.assertEquals(Map.of("default", "1,2"), properties.get("undescribed"));
    }

    @Test
    void anImplementationIsDescribedBelowItsDiscriminator() {
        Map<String, Object> properties = schemaOf(new Shapes());

        for (String key : List.of("section", "data")) {
            Map<?, ?> schema = (Map<?, ?>) properties.get(key);
            if (key.equals("data")) {
                schema = (Map<?, ?>) schema.get("items");
            }
            Assertions.assertEquals(
                    List.of(Map.of(
                            "properties",
                            Map.of("type", Map.of("const", "circle"), "size", Map.of("type", "integer")),
                            "required",
                            List.of("size"))),
                    schema.get("anyOf"),
                    key);
        }
        // a serializer on the field, which writes the section of each implementation
        Map<?, ?> named = (Map<?, ?>) properties.get("named");
        Assertions.assertEquals(
                Map.of(
                        "type", Map.of("type", "string", "enum", List.of("circle")),
                        "size", Map.of("type", "integer")),
                named.get("properties"));
        Assertions.assertEquals(List.of("size"), named.get("required"));
    }

    @Test
    void elementSchemasReuseTheSerializerThatWroteTheDefault() {
        Points config = new Points();
        Map<String, Object> properties = schemaOf(config);
        Assertions.assertEquals(properties, schemaOf(config));
        Map<?, ?> list = (Map<?, ?>) properties.get("identified");
        Object written = ((List<?>) list.get("default")).getFirst();
        Assertions.assertEquals(Map.of("const", written), list.get("items"));
        Map<?, ?> map = (Map<?, ?>) properties.get("groups");
        Map<?, ?> group = (Map<?, ?>) map.get("additionalProperties");
        Object nested = ((List<?>) ((Map<?, ?>) map.get("default")).get("a")).getFirst();
        Assertions.assertEquals(Map.of("const", nested), group.get("items"));
    }

    @Test
    void aPolymorphicListUsesTheElementSerializerBelowTheDiscriminator() {
        Map<?, ?> list = (Map<?, ?>) schemaOf(new Shapes()).get("drawings");
        Assertions.assertEquals(List.of(Map.of("kind", "dot", "size", 7)), list.get("default"));
        Map<?, ?> items = (Map<?, ?>) list.get("items");
        Assertions.assertEquals(
                Map.of(
                        "kind", Map.of("type", "string", "enum", List.of("dot")),
                        "size", Map.of("type", "integer")),
                items.get("properties"));
        Assertions.assertEquals(List.of("size"), items.get("required"));
        Assertions.assertFalse(items.containsKey("anyOf"));
    }

    // </editor-fold>

    // <editor-fold desc="Serializers: subjects">

    enum Level {
        VERY_HARD,
        EASY
    }

    record Point(int x, int y) {}

    @NullMarked
    static class Undescribed implements ContextFreeFieldTypeSerializer<Point> {

        @Override
        public Point deserializeSimple(DataObject data) {
            String[] parts = data.getAsString().split(",");
            return new Point(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        }

        @Override
        public DataObject serializeSimple(Point value) {
            return new DataObject(value.x() + "," + value.y());
        }
    }

    @NullMarked
    static class PointSerializer extends Undescribed {

        @Override
        public void populateSchema(Map<String, Object> schema) {
            schema.putAll(POINT);
        }
    }

    @NullMarked
    static class Identifying extends Undescribed {

        private static final AtomicInteger IDS = new AtomicInteger();

        private final String id = IDS.incrementAndGet() + ",0";

        @Override
        public DataObject serializeSimple(Point value) {
            return new DataObject(this.id);
        }

        @Override
        public void populateSchema(Map<String, Object> schema) {
            schema.put("const", this.id);
        }
    }

    @SuppressWarnings("unused")
    static class Points {

        @Serializer(PointSerializer.class)
        Point plain = new Point(1, 2);

        @Comment("the spawn")
        @Min(minInt = 1)
        @Serializer(PointSerializer.class)
        Point commented = new Point(1, 2);

        List<@Serializer(PointSerializer.class) Point> list = List.of();
        Map<String, @Serializer(PointSerializer.class) Point> map = Map.of();

        @ConfigObject
        @Serializer(PointSerializer.class)
        Point section = new Point(1, 2);

        @Serializer(Undescribed.class)
        Point undescribed = new Point(1, 2);

        List<@Serializer(Identifying.class) Point> identified = List.of(new Point(1, 2));
        Map<String, List<@Serializer(Identifying.class) Point>> groups = Map.of("a", List.of(new Point(3, 4)));
    }

    @Polymorphic(@Polymorphic.Subtype(name = "circle", type = Disc.class))
    interface Shape {}

    @Serializer(DiscSerializer.class)
    record Disc(int radius) implements Shape {}

    @NullMarked
    static class DiscSerializer implements ContextFreeFieldTypeSerializer<Disc> {

        @Override
        public Disc deserializeSimple(DataObject data) {
            return new Disc(1);
        }

        @Override
        public DataObject serializeSimple(Disc value) {
            return new DataObject(Map.of("size", value.radius()));
        }

        @Override
        public void populateSchema(Map<String, Object> schema) {
            schema.put("properties", Map.of("size", Map.of("type", "integer")));
            schema.put("required", List.of("size"));
        }
    }

    @SuppressWarnings("unused")
    static class Shapes {

        Shape section = new Disc(1);

        List<Shape> data = List.of(new Disc(2));

        @Serializer(DiscSerializer.class)
        Shape named = new Disc(3);

        @Polymorphic(discriminator = "kind", value = @Polymorphic.Subtype(name = "dot", type = Disc.class))
        List<@Serializer(DiscSerializer.class) Shape> drawings = List.of(new Disc(7));
    }

    // </editor-fold>

    // <editor-fold desc="Nested types">

    @Test
    void aPolymorphicSectionCanHoldItsOwnType() {
        // it failed with a StackOverflowError
        Map<?, ?> node = (Map<?, ?>) schemaOf(new NestedNodes()).get("root");
        Map<?, ?> branch = (Map<?, ?>) ((List<?>) node.get("anyOf")).getFirst();
        Map<?, ?> child = (Map<?, ?>) ((Map<?, ?>) branch.get("properties")).get("child");
        // the implementation being described isn't described again inside itself
        Map<?, ?> inner = (Map<?, ?>) ((List<?>) child.get("anyOf")).getFirst();
        Assertions.assertEquals(Set.of("type"), ((Map<?, ?>) inner.get("properties")).keySet());
    }

    // </editor-fold>

    // <editor-fold desc="Nested types: subjects">

    @Polymorphic
    sealed interface TreeNode permits Branch, Leaf {}

    static final class Branch implements TreeNode {

        TreeNode child = new Leaf();
    }

    static final class Leaf implements TreeNode {

        int value = 1;
    }

    static class NestedNodes {

        TreeNode root = new Branch();
    }

    // </editor-fold>

    // <editor-fold desc="@SkipSchemaDefault">

    @Test
    void skippedDefaultsAreLeftOut() {
        Map<String, Object> properties = schemaOf(new Skipped());
        Assertions.assertEquals(Map.of("type", "string"), properties.get("text"));
        Assertions.assertEquals(Map.of("type", "array", "items", Map.of("type", "string")), properties.get("texts"));
        Assertions.assertEquals(POINT, properties.get("serialized"));
        Assertions.assertEquals(Map.of("type", "string"), properties.get("single"));
        for (String key : List.of("point", "section", "polymorphic", "polymorphicSection")) {
            assertNoDefault(properties.get(key));
        }
    }

    @Test
    void aSkippedDefaultInAValueLeavesTheOthers() {
        Map<?, ?> login = (Map<?, ?>) schemaOf(new HoldsSkipped()).get("login");
        Assertions.assertEquals(
                Map.of("name", Map.of("type", "string", "default", "admin"), "password", Map.of("type", "string")),
                login.get("properties"));
    }

    @Test
    void containersOfSkippedDefaultsHaveNone() {
        Map<String, Object> properties = schemaOf(new HoldsSkipped());
        for (String key : List.of("list", "array", "map", "nested", "wrapped", "polymorphic", "tree")) {
            assertNoDefault(properties.get(key));
        }
    }

    @Test
    void containersWithoutSkippedDefaultsKeepTheirs() {
        Map<?, ?> points = (Map<?, ?>) schemaOf(new HoldsSkipped()).get("points");
        Assertions.assertEquals(List.of(Map.of("x", 1, "y", 2)), points.get("default"));
    }

    private static void assertNoDefault(Object schema) {
        Assertions.assertNotNull(schema);
        Assertions.assertFalse(schema.toString().contains("default="), schema::toString);
    }

    // </editor-fold>

    // <editor-fold desc="@SkipSchemaDefault: subjects">

    record Single(String value) {}

    record Login(String name, @SkipSchemaDefault String password) {}

    record Logins(Map<String, Login> logins) {}

    // the skipped component is found also where the type holds itself
    record Tree(List<Tree> children, @SkipSchemaDefault String secret) {}

    @Polymorphic(@Polymorphic.Subtype(name = "key", type = KeyAccess.class))
    interface Access {}

    record KeyAccess(@SkipSchemaDefault String key, int uses) implements Access {}

    @SuppressWarnings("unused")
    static class Section {

        String value = "secret";
        Point point = new Point(1, 2);
    }

    @SuppressWarnings("unused")
    static class Skipped {

        @SkipSchemaDefault
        String text = "secret";

        @SkipSchemaDefault
        List<String> texts = List.of("secret");

        @SkipSchemaDefault
        @Serializer(PointSerializer.class)
        Point serialized = new Point(1, 2);

        @SkipSchemaDefault
        Single single = new Single("secret");

        @SkipSchemaDefault
        Point point = new Point(1, 2);

        @SkipSchemaDefault
        @ConfigObject
        Section section = new Section();

        @SkipSchemaDefault
        Access polymorphic = new KeyAccess("secret", 3);

        @SkipSchemaDefault
        @ConfigObject
        Access polymorphicSection = new KeyAccess("secret", 3);
    }

    @SuppressWarnings("unused")
    static class HoldsSkipped {

        Login login = new Login("admin", "secret");
        List<Login> list = List.of(new Login("admin", "secret"));
        Login[] array = {new Login("admin", "secret")};
        Map<String, Login> map = Map.of("a", new Login("admin", "secret"));
        Map<String, List<Login>> nested = Map.of("a", List.of(new Login("admin", "secret")));
        Logins wrapped = new Logins(Map.of("a", new Login("admin", "secret")));
        List<Access> polymorphic = List.of(new KeyAccess("secret", 3));
        Tree tree = new Tree(List.of(new Tree(List.of(), "secret")), "secret");
        List<Point> points = List.of(new Point(1, 2));
    }

    // </editor-fold>
}
