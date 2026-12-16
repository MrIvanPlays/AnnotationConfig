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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.RejectNull;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@RejectNull` and `FAIL` on the fields of sections, custom data types and records.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.WITH_SECTIONS)
class TestRejectNullInObjects extends Scenario {

    TestRejectNullInObjects(Format format) {
        super(format, "validation");
    }

    private List<String> keys(String input) {
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class, () -> load(new Nested(), input, TestReportAllErrors.reportAll()));
        return TestReportAllErrors.keys(e);
    }

    // <editor-fold desc="Objects">

    @Test
    void aFieldOfASectionIsRejectedByItsPath() {
        Assertions.assertEquals(List.of("limits.players"), keys("reject-null-section"));
    }

    @Test
    void aFieldOfADataTypeIsRejected() {
        Nested config = new Nested();
        Assertions.assertTrue(
                rejected(config, "reject-null-data-type").contains("max ; read as no value, which @RejectNull"));
        Assertions.assertEquals(10, config.bounds.max);
        Assertions.assertEquals(List.of("bounds"), keys("reject-null-data-type"));
    }

    @Test
    void aRecordComponentIsRejected() {
        Nested config = new Nested();
        Assertions.assertTrue(
                rejected(config, "reject-null-record-empty").contains("max ; read as no value, which @RejectNull"));
        Assertions.assertEquals(new Range(5, 1, 1), config.range);
    }

    @Test
    void aMissingRecordComponentKeepsItsValue() {
        // with SET_NULL, the default, only the component without @RejectNull is null
        Assertions.assertEquals(new Range(5, 2, null), load(new Nested(), "reject-null-record-missing").range);
        // FAIL doesn't reject a missing component: it keeps its value, as with USE_DEFAULT_VALUE
        Assertions.assertEquals(
                new Range(5, 2, 1), load(new Nested(), "reject-null-record-missing", TestRejectNull.fail()).range);
    }

    // </editor-fold>

    // <editor-fold desc="Objects: subjects">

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
