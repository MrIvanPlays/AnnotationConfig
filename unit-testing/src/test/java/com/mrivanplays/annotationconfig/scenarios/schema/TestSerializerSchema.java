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

package com.mrivanplays.annotationconfig.scenarios.schema;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.ConfigSchema;
import com.mrivanplays.annotationconfig.core.serialization.AdvancedEnumSerializer;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.helpers.DurationSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UriToStringSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import com.mrivanplays.annotationconfig.yaml.SectionObjectListSerializer;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// What serializers add to the schema of their values.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.WITH_SECTIONS)
class TestSerializerSchema extends Scenario {

    private static final Map<String, Object> POINT = Map.of("type", "string", "description", "x and y");

    TestSerializerSchema(Format format) {
        super(format, "schema");
    }

    private Map<String, Object> schemaOf(Object config) {
        ConfigSchema schema = this.resolver.schema(config);
        TestSchema.assertReadsBack(schema);
        return TestSchema.properties(schema.asMap());
    }

    private static Map<String, Object> with(Map<String, Object> schema, String key, Object value) {
        Map<String, Object> added = new LinkedHashMap<>(schema);
        added.put(key, value);
        return added;
    }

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

    // <editor-fold desc="Serializer schemas">

    @Test
    void aValueIsDescribedWhereverItsSerializerWritesIt() {
        Map<String, Object> properties = schemaOf(new Points());

        Assertions.assertEquals(with(POINT, "default", "1,2"), properties.get("plain"));
        // the comment replaces the description, and @Min adds nothing
        Assertions.assertEquals(
                Map.of("type", "string", "description", "the spawn", "default", "1,2"), properties.get("commented"));
        Assertions.assertEquals(POINT, ((Map<?, ?>) properties.get("list")).get("items"));
        Assertions.assertEquals(POINT, ((Map<?, ?>) properties.get("map")).get("additionalProperties"));
        // a section, which the serializer writes as a value
        Assertions.assertEquals(with(POINT, "default", "1,2"), properties.get("section"));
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
        Identified config = new Identified();
        Map<String, Object> properties = schemaOf(config);
        Assertions.assertEquals(properties, schemaOf(config));
        Map<?, ?> list = (Map<?, ?>) properties.get("points");
        Object written = ((List<?>) list.get("default")).getFirst();
        Assertions.assertEquals(Map.of("const", written), list.get("items"));
        Map<?, ?> map = (Map<?, ?>) properties.get("groups");
        Map<?, ?> group = (Map<?, ?>) map.get("additionalProperties");
        Object nested = ((List<?>) ((Map<?, ?>) map.get("default")).get("a")).getFirst();
        Assertions.assertEquals(Map.of("const", nested), group.get("items"));
    }

    @Test
    void aPolymorphicListUsesTheElementSerializerBelowTheDiscriminator() {
        Map<?, ?> list = (Map<?, ?>) schemaOf(new Drawings()).get("drawings");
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
        Assertions.assertEquals(
                Map.of("type", "string", "examples", List.of("very hard", "easy")),
                described(AdvancedEnumSerializer.forEnum(Level.class)));

        Map<String, Object> list = new LinkedHashMap<>();
        new SectionObjectListSerializer<>().populateSchema(list);
        Assertions.assertEquals(Map.of("type", "object", "additionalProperties", Map.of("type", "object")), list);
    }

    // </editor-fold>

    // <editor-fold desc="Serializer schemas: subjects">

    enum Level {
        VERY_HARD,
        EASY
    }

    record Point(int x, int y) {}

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

    static class PointSerializer extends Undescribed {

        @Override
        public void populateSchema(Map<String, Object> schema) {
            schema.putAll(POINT);
        }
    }

    static class Identified {

        List<@Serializer(Identifying.class) Point> points = List.of(new Point(1, 2));
        Map<String, List<@Serializer(Identifying.class) Point>> groups = Map.of("a", List.of(new Point(3, 4)));
    }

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
    }

    @Polymorphic(@Polymorphic.Subtype(name = "circle", type = Circle.class))
    interface Shape {}

    @Serializer(CircleSerializer.class)
    record Circle(int radius) implements Shape {}

    static class CircleSerializer implements ContextFreeFieldTypeSerializer<Circle> {

        @Override
        public Circle deserializeSimple(DataObject data) {
            return new Circle(1);
        }

        @Override
        public DataObject serializeSimple(Circle value) {
            return new DataObject(Map.of("size", value.radius()));
        }

        @Override
        public void populateSchema(Map<String, Object> schema) {
            schema.put("properties", Map.of("size", Map.of("type", "integer")));
            schema.put("required", List.of("size"));
        }
    }

    static class Drawings {

        @Polymorphic(discriminator = "kind", value = @Polymorphic.Subtype(name = "dot", type = Circle.class))
        List<@Serializer(CircleSerializer.class) Shape> drawings = List.of(new Circle(7));
    }

    static class Shapes {

        Shape section = new Circle(1);
        List<Shape> data = List.of(new Circle(2));

        @Serializer(CircleSerializer.class)
        Shape named = new Circle(3);
    }

    // </editor-fold>
}
