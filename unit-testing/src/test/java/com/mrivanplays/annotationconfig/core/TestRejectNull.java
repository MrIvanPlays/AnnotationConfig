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
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.RejectNull;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// `@RejectNull` and the `FAIL` null read handler make an option read as no value fail to load, also
/// on the fields of sections, custom data types and records.
class TestRejectNull extends YamlTesting {

    static Settings fail() {
        return new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.FAIL);
    }

    // <editor-fold desc="@RejectNull">

    @Test
    void anEmptyNumberFailsToLoad() {
        Guarded config = new Guarded();
        assertRejected(config, "port: \"\"\n", "'port': int port ; read as no value, which @RejectNull rejects");
        Assertions.assertEquals(8080, config.port);
    }

    @Test
    void aSerializerReturningNullIsRejected() {
        Assertions.assertTrue(rejected(new Guarded(), "nickname: none\n").contains("nickname ; read as no value"));
    }

    @Test
    void theErrorIsCollectedWithReportAllErrors() {
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class, () -> load(new Guarded(), "port: \"\"\n", TestReportAllErrors.reportAll()));
        Assertions.assertEquals(List.of("port"), TestReportAllErrors.keys(e));
    }

    @Test
    void aMissingOptionIsNotRejected() {
        Guarded config = load(new Guarded(), "motd: hi\n");
        Assertions.assertEquals(8080, config.port);
        Assertions.assertEquals("hi", config.motd);
    }

    @Test
    void anEmptyStringIsAValue() {
        Assertions.assertEquals("", load(new Guarded(), "motd: \"\"\n").motd);
    }

    // </editor-fold>

    // <editor-fold desc="FAIL">

    @Test
    void failRejectsEveryOptionReadAsNoValue() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> load(new Guarded(), "players: \"\"\n", fail()));
        Assertions.assertTrue(
                e.getMessage()
                        .contains("java.lang.Integer players ; read as no value, which the FAIL null read handler"
                                + " rejects"),
                e.getMessage());
    }

    @Test
    void failDoesNotRejectAMissingOption() {
        Guarded config = load(new Guarded(), "motd: hi\n", fail());
        Assertions.assertEquals(20, config.players);
        Assertions.assertEquals(8080, config.port);
    }

    @Test
    void failAcceptsAnEmptyString() {
        Assertions.assertEquals("", load(new Guarded(), "motd: \"\"\n", fail()).motd);
    }

    // </editor-fold>

    // <editor-fold desc="@RejectNull: subjects">

    @SuppressWarnings("unused")
    static class Guarded {

        @RejectNull
        public int port = 8080;

        @RejectNull
        public String motd = "welcome";

        @RejectNull
        @Serializer(NoValue.class)
        public String nickname = "steve";

        public Integer players = 20;
    }

    /// Reads every value as no value.
    @NullMarked
    static class NoValue implements FieldTypeSerializer<String> {

        @Override
        public @Nullable String deserialize(
                DataObject data, SerializationContext<String> context, AnnotationAccessor annotations) {
            return null;
        }

        @Override
        public DataObject serialize(
                String value, SerializationContext<String> context, AnnotationAccessor annotations) {
            return new DataObject(value);
        }
    }

    // </editor-fold>

    private List<String> keys(String input) {
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class, () -> load(new Nested(), input, TestReportAllErrors.reportAll()));
        return TestReportAllErrors.keys(e);
    }

    // <editor-fold desc="Objects">

    @Test
    void aFieldOfASectionIsRejectedByItsPath() {
        Assertions.assertEquals(List.of("limits.players"), keys("""
            limits:
              players: ""
            """));
    }

    @Test
    void aFieldOfADataTypeIsRejected() {
        Nested config = new Nested();
        Assertions.assertTrue(rejected(config, """
            bounds:
              max: ""
            """).contains("max ; read as no value, which @RejectNull"));
        Assertions.assertEquals(10, config.bounds.max);
        Assertions.assertEquals(List.of("bounds.max"), keys("""
            bounds:
              max: ""
            """));
    }

    @Test
    void aRecordComponentIsRejected() {
        Nested config = new Nested();
        Assertions.assertTrue(rejected(config, """
            range:
              max: ""
              min: 2
              step: 3
            """).contains("max ; read as no value, which @RejectNull"));
        Assertions.assertEquals(new Range(5, 1, 1), config.range);
    }

    @Test
    void aMissingRecordComponentKeepsItsValue() {
        // neither @RejectNull nor FAIL rejects a missing component: it keeps its value
        Assertions.assertEquals(new Range(5, 2, 1), load(new Nested(), """
            range:
              min: 2
            """).range);
        Assertions.assertEquals(new Range(5, 2, 1), load(new Nested(), """
            range:
              min: 2
            """, TestRejectNull.fail()).range);
    }

    @Test
    void aNullFromAnImplementationSerializerIsRejected() {
        var config = new Sections();
        var section = Map.of("type", "Empty", "value", 1);
        var rejected = Assertions.assertThrows(
                IllegalArgumentException.class, () -> RESOLVER.load(config, Map.of("guarded", section)));
        Assertions.assertTrue(rejected.getMessage().contains("@RejectNull"));
        var failed = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> RESOLVER.load(config, Map.of("plain", section), TestRejectNull.fail()));
        Assertions.assertTrue(failed.getMessage().contains("FAIL"));
    }

    @Test
    void aSectionReadAsNullKeepsItsValue() {
        // SET_NULL is the default: a section can't be null, however it is read
        var config = new Sections();
        Section plain = config.plain;
        Empty serialized = config.serialized;
        RESOLVER.load(config, Map.of("plain", Map.of("type", "Empty", "value", 1), "serialized", Map.of("value", 1)));
        Assertions.assertSame(plain, config.plain);
        Assertions.assertSame(serialized, config.serialized);

        var failed = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> RESOLVER.load(config, Map.of("serialized", Map.of("value", 1)), TestRejectNull.fail()));
        Assertions.assertTrue(failed.getMessage().contains("FAIL"));
    }

    @Test
    void anEmptySectionKeepsItsValue() {

        var config = new Sections();
        Section held = config.guarded;
        RESOLVER.load(config, Map.of("guarded", Map.of()), TestRejectNull.fail());
        Assertions.assertSame(held, config.guarded);
    }

    // </editor-fold>

    // <editor-fold desc="Objects: subjects">

    static class Sections {

        @RejectNull
        public Section guarded = new Empty();

        public Section plain = new Empty();

        @ConfigObject
        public Empty serialized = new Empty();
    }

    @Polymorphic
    sealed interface Section permits Empty {}

    @Serializer(ReadNull.class)
    record Empty() implements Section {}

    @NullMarked
    static class ReadNull implements ContextFreeFieldTypeSerializer<Empty> {

        @Override
        public @Nullable Empty deserializeSimple(DataObject data) {
            return null;
        }

        @Override
        public DataObject serializeSimple(Empty value) {
            return new DataObject(Map.of("value", 1));
        }
    }

    record Range(
            @RejectNull Integer max, Integer min, @Nullable Integer step) {}

    static class Nested {

        @ConfigObject
        public Limits limits = new Limits();

        public Bounds bounds = new Bounds();
        public Range range = new Range(5, 1, 1);
    }

    static class Limits {

        @RejectNull
        public Integer players = 20;
    }

    static class Bounds {

        @RejectNull
        public Integer max = 10;
    }

    // </editor-fold>
}
