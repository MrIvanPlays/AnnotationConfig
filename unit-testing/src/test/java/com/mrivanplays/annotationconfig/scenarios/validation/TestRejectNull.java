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

package com.mrivanplays.annotationconfig.scenarios.validation;

import com.mrivanplays.annotationconfig.core.annotations.RejectNull;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@RejectNull` and the `FAIL` null read handler make an option read as no value fail to load. The
/// fields of sections, data types and records are in [TestRejectNullInObjects].
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestRejectNull extends Scenario {

    TestRejectNull(Format format) {
        super(format, "validation");
    }

    static Settings fail() {
        return new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.FAIL);
    }

    // <editor-fold desc="@RejectNull">

    @Test
    void anEmptyNumberFailsToLoad() {
        Guarded config = new Guarded();
        Assertions.assertEquals(
                "int port ; read as no value, which @RejectNull rejects", rejected(config, "reject-null-empty-port"));
        Assertions.assertEquals(8080, config.port);
    }

    @Test
    void aSerializerReturningNullIsRejected() {
        Assertions.assertTrue(
                rejected(new Guarded(), "reject-null-serializer").contains("nickname ; read as no value"));
    }

    @Test
    void theErrorIsCollectedWithReportAllErrors() {
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class,
                () -> load(new Guarded(), "reject-null-empty-port", TestReportAllErrors.reportAll()));
        Assertions.assertEquals(List.of("port"), TestReportAllErrors.keys(e));
    }

    @Test
    void aMissingOptionIsNotRejected() {
        Guarded config = load(new Guarded(), "reject-null-missing");
        Assertions.assertEquals(8080, config.port);
        Assertions.assertEquals("hi", config.motd);
    }

    @Test
    void anEmptyStringIsAValue() {
        Assertions.assertEquals("", load(new Guarded(), "reject-null-empty-motd").motd);
    }

    @Test
    void aFieldWithoutItIsReadAsTheNullReadHandlerSays() {
        // SET_NULL, the default
        Assertions.assertNull(load(new Guarded(), "reject-null-empty-players").players);
    }

    // </editor-fold>

    // <editor-fold desc="FAIL">

    @Test
    void failRejectsEveryOptionReadAsNoValue() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> load(new Guarded(), "reject-null-empty-players", fail()));
        Assertions.assertEquals(
                "java.lang.Integer players ; read as no value, which the FAIL null read handler rejects",
                e.getMessage());
    }

    @Test
    void failDoesNotRejectAMissingOption() {
        Guarded config = load(new Guarded(), "reject-null-missing", fail());
        Assertions.assertEquals(20, config.players);
        Assertions.assertEquals(8080, config.port);
    }

    @Test
    void failAcceptsAnEmptyString() {
        Assertions.assertEquals("", load(new Guarded(), "reject-null-empty-motd", fail()).motd);
    }

    // </editor-fold>

    // <editor-fold desc="@RejectNull: subjects">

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
}
