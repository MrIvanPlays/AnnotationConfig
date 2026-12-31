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
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/// `@RawConfig` in records and custom data types, and that a class has only one. The raw config of a
/// config and of a section is also in [TestFields] and [TestValidateBeforeDump].
@SuppressWarnings("unused")
class TestRawConfig extends YamlTesting {

    private static int intOf(DataObject raw, String key) {
        return Objects.requireNonNull(raw.get(key)).getAsInt();
    }

    // <editor-fold desc="Records">

    @Test
    void aRecordSectionHoldsTheValuesReadAndDoesNotWriteThem() {
        WithRecordSection config = new WithRecordSection();
        // failed with "No default value for field 'raw'"
        Assertions.assertEquals("server:\n  port: 1\n", dump(config));
        load(config, "server:\n  port: 5\n  extra: 7\n");
        Assertions.assertEquals(5, config.server.port());
        Assertions.assertEquals(5, intOf(config.server.raw(), "port"));
        Assertions.assertEquals(7, intOf(config.server.raw(), "extra"));
        DataObject read = config.server.raw();
        Assertions.assertEquals("server:\n  port: 5\n", dump(config));
        Assertions.assertSame(read, config.server.raw());
    }

    @Test
    void recordsAsDataTypesHoldTheirOwnValues() {
        WithRecords config = load(new WithRecords(), """
            server:
              port: 5
              extra: 7
            servers:
              - port: 2
                extra: 3
            """);
        Assertions.assertEquals(7, intOf(config.server.raw(), "extra"));
        Assertions.assertEquals(3, intOf(config.servers.getFirst().raw(), "extra"));
        Assertions.assertEquals("""
            server:
              port: 5

            servers:
              - port: 2
            """, dump(config));
    }

    @Test
    void theKeyOfTheComponentIsNotAnOption() {
        WithRecordSection config = load(new WithRecordSection(), "server:\n  port: 5\n  raw: 7\n");
        Assertions.assertEquals(7, intOf(config.server.raw(), "raw"));
        Assertions.assertEquals("server:\n  port: 5\n", dump(config));
    }

    // </editor-fold>

    // <editor-fold desc="Records: subjects">

    record Server(int port, @RawConfig DataObject raw) {}

    static class WithRecordSection {
        @ConfigObject
        Server server = new Server(1, null);
    }

    static class WithRecords {
        Server server = new Server(1, null);
        List<Server> servers = List.of(new Server(2, null));
    }

    // </editor-fold>

    // <editor-fold desc="Data types">

    @Test
    void aDataTypeHoldsTheValuesRead() {
        WithData config = load(new WithData(), "data:\n  port: 5\n  extra: 7\n");
        Assertions.assertEquals(5, config.data.port);
        Assertions.assertEquals(7, intOf(config.data.raw, "extra"));
        Assertions.assertEquals("data:\n  port: 5\n", dump(config));
    }

    @Test
    void aDumpSetsTheRawConfigOfADataTypeBeforeItsMethodsRun() {
        WithData config = new WithData();
        config.data.port = 3;
        dump(config, new Settings().put(ACDefaultSettings.VALIDATE_BEFORE_DUMP, true));
        Assertions.assertEquals(3, config.data.seen);
        Assertions.assertFalse(config.data.raw.has("raw"));
        config.data.port = 4;
        dump(config);
        Assertions.assertEquals(4, intOf(config.data.raw, "port"));
    }

    @Test
    void generatingASchemaLeavesTheRawConfigUntouchedAndOut() {
        WithData config = new WithData();
        Map<?, ?> data = (Map<?, ?>) schemaOf(config).get("data");
        Assertions.assertEquals(Set.of("port"), ((Map<?, ?>) data.get("properties")).keySet());
        Assertions.assertNull(config.data.raw);
    }

    // </editor-fold>

    // <editor-fold desc="Data types: subjects">

    static class Data {
        int port = 1;

        @RawConfig
        DataObject raw;

        @Ignore
        int seen;

        @Validate
        void check() {
            this.seen = intOf(this.raw, "port");
        }
    }

    static class WithData {
        Data data = new Data();
    }

    // </editor-fold>

    // <editor-fold desc="Polymorphic values">

    @Test
    void theRawConfigOfAnImplementationHoldsTheDiscriminator() {
        WithShapes config = load(new WithShapes(), """
            circle:
              type: circle
              radius: 5
            square:
              type: square
              side: 6
            shapes:
              - type: circle
                radius: 7
            """);
        for (Shape shape : List.of(config.circle, config.square, config.shapes.getFirst())) {
            Assertions.assertTrue(shape.raw().has("type"));
        }
        Assertions.assertEquals("""
            circle:
              type: "circle"
              radius: 5

            square:
              type: "square"
              side: 6

            shapes:
              - type: "circle"
                radius: 7
            """, dump(config));
    }

    // </editor-fold>

    // <editor-fold desc="Polymorphic values: subjects">

    @Polymorphic({
        @Polymorphic.Subtype(name = "circle", type = Circle.class),
        @Polymorphic.Subtype(name = "square", type = Square.class)
    })
    interface Shape {
        DataObject raw();
    }

    record Circle(int radius, @RawConfig DataObject raw) implements Shape {}

    static class Square implements Shape {
        int side = 1;

        @RawConfig
        DataObject raw;

        @Override
        public DataObject raw() {
            return this.raw;
        }
    }

    static class WithShapes {
        Shape circle = new Circle(1, null);
        Shape square = new Square();
        List<Shape> shapes = List.of(new Circle(2, null));
    }

    // </editor-fold>

    // <editor-fold desc="Invalid classes">

    private static final String ONE = "only one @RawConfig field is supported";
    private static final String NOTHING = "Nothing to dump or load";

    private static Settings findParentFields() {
        return new Settings().put(ACDefaultSettings.FIND_PARENT_FIELDS, true);
    }

    /// Dumping `config` and loading it fail, with the key `value` in the file and without it.
    private static void assertInvalid(String problem, Object config, Settings settings) {
        for (Executable use : List.<Executable>of(
                () -> dump(config, settings),
                () -> load(config, "value:\n  port: 1\n", settings),
                () -> load(config, "other: 1\n", settings))) {
            String message =
                    Assertions.assertThrows(IllegalArgumentException.class, use).getMessage();
            Assertions.assertTrue(message.contains(problem), message);
        }
    }

    private static void assertInvalid(String problem, Object... configs) {
        for (Object config : configs) {
            assertInvalid(problem, config, new Settings());
        }
    }

    @Test
    void aClassHasOnlyOneRawConfig() {
        assertInvalid(ONE, new TwoRaw(), new TwoRawSection(), new TwoRawData(), new TwoRawRecords());
    }

    @Test
    void aMissingListChecksTheValuesOfEveryGroupInEitherOrder() {
        WithGroups config = new WithGroups();
        Group empty = new Group();
        Group invalid = new Group();
        invalid.entries = List.of(new TwoRaw());
        config.groups = List.of(empty, invalid);
        assertRejected(config, "other: 1\n", ONE);
        config.groups = List.of(invalid, empty);
        assertRejected(config, "other: 1\n", ONE);
    }

    @Test
    void checkingMissingValuesStopsAtACycle() {
        WithGroups config = new WithGroups();
        Group group = new Group();
        group.next = group;
        config.groups = List.of(group);
        load(config, "other: 1\n");
        Assertions.assertSame(group, config.groups.getFirst().next);
    }

    @Test
    void aClassNeedsAnOption() {
        assertInvalid(NOTHING, new OnlyRaw(), new OnlyIgnored(), new NoOptions());
        assertInvalid(
                NOTHING, new NoOptionsSection(), new NoOptionsData(), new NoOptionsRecords(), new NoOptionsDeeper());
        assertInvalid(NOTHING, new NoOptionsPolymorphic());
    }

    @Test
    void parentFieldsCountOnlyWithFindParentFields() {
        Assertions.assertEquals("port: 1\n", dump(new Child()));
        assertInvalid(ONE, new Child(), findParentFields());
        assertInvalid(NOTHING, new RawChild());
        Assertions.assertEquals("port: 1\n", dump(new RawChild(), findParentFields()));
    }

    @Test
    void anIgnoredRawConfigDoesNotCount() {
        Assertions.assertEquals("port: 1\n", dump(new OneIgnored()));
    }

    @Test
    void theFieldMustHoldADataObject() {
        assertInvalid("@RawConfig on a field which is not DataObject", new WithTextRaw());
    }

    @Test
    void whatASerializerWritesIsNotChecked() {
        Assertions.assertEquals(2, load(new WithSerializer(), "port: 2\n").port);
    }

    @Test
    void eachClassHasItsOwnRawConfig() {
        Nested config = load(new Nested(), "data:\n  port: 2\nserver:\n  port: 3\n");
        Assertions.assertTrue(config.raw.has("data"));
        Assertions.assertEquals(2, intOf(config.data.raw, "port"));
        Assertions.assertEquals(3, intOf(config.server.raw(), "port"));
    }

    // </editor-fold>

    // <editor-fold desc="Invalid classes: subjects">

    static class TwoRaw {
        int port = 1;

        @RawConfig
        DataObject first;

        @RawConfig
        DataObject second;
    }

    static class TwoRawSection {
        @ConfigObject
        TwoRaw value = new TwoRaw();
    }

    static class TwoRawData {
        TwoRaw value = new TwoRaw();
    }

    record TwoRawRecord(
            int port,
            @RawConfig DataObject first,
            @RawConfig DataObject second) {}

    static class TwoRawRecords {
        List<TwoRawRecord> value = List.of(new TwoRawRecord(1, null, null));
    }

    static class Group {
        Group next;
        List<TwoRaw> entries = List.of();
    }

    static class WithGroups {
        List<Group> groups = List.of();
    }

    static class OnlyRaw {
        @RawConfig
        DataObject raw;
    }

    static class OnlyIgnored {
        @Ignore
        int ignored;
    }

    static class NoOptions {
        @Ignore
        int first;

        @Ignore
        int second;

        @RawConfig
        DataObject raw;
    }

    static class NoOptionsSection {
        @ConfigObject
        NoOptions value = new NoOptions();
    }

    static class NoOptionsData {
        NoOptions value = new NoOptions();
    }

    record NoOptionsRecord(@Ignore int ignored) {}

    static class NoOptionsRecords {
        List<? extends NoOptionsRecord> value = List.of(new NoOptionsRecord(1));
    }

    static class Holder {
        int port = 1;
        NoOptions inner = new NoOptions();
    }

    static class NoOptionsDeeper {
        Holder value = new Holder();
    }

    @Polymorphic(@Polymorphic.Subtype(name = "none", type = NoOptionsImplementation.class))
    interface Base {}

    static class NoOptionsImplementation implements Base {
        @Ignore
        int ignored;
    }

    static class NoOptionsPolymorphic {
        Base value = new NoOptionsImplementation();
    }

    static class PortParent {
        int port = 1;
    }

    static class RawChild extends PortParent {
        @RawConfig
        DataObject raw;
    }

    static class WithSerializer {
        int port = 1;

        @Serializer(NoOptionsSerializer.class)
        NoOptions field = new NoOptions();

        List<@Serializer(NoOptionsSerializer.class) NoOptions> elements = List.of(new NoOptions());
    }

    @NullMarked
    static class NoOptionsSerializer implements FieldTypeSerializer<NoOptions> {

        @Override
        public NoOptions deserialize(
                DataObject data, SerializationContext<NoOptions> context, AnnotationAccessor annotations) {
            return new NoOptions();
        }

        @Override
        public DataObject serialize(
                NoOptions value, SerializationContext<NoOptions> context, AnnotationAccessor annotations) {
            return new DataObject("none");
        }
    }

    static class Parent {
        @RawConfig
        DataObject parentRaw;
    }

    static class Child extends Parent {
        int port = 1;

        @RawConfig
        DataObject raw;
    }

    static class Nested {
        Data data = new Data();

        @ConfigObject
        Server server = new Server(1, null);

        @RawConfig
        DataObject raw;
    }

    static class OneIgnored {
        int port = 1;

        @RawConfig
        DataObject raw;

        @Ignore
        @RawConfig
        DataObject ignored;
    }

    record TextRaw(int port, @RawConfig String raw) {}

    static class WithTextRaw {
        TextRaw value = new TextRaw(1, "a");
    }

    // </editor-fold>
}
