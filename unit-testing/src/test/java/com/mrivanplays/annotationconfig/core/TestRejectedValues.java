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
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.io.IOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// A custom data type that is rejected gets back the values it had, although a load fills the object
/// the field holds, also the ones inside it and those in a rejected section.
@SuppressWarnings("unused")
class TestRejectedValues extends YamlTesting {

    private static final String VALUES = "{x: 9, y: 9, inner: {z: 9}}";

    @BeforeAll
    static void registerRules() {
        AnnotationRules.INSTANCE.register(KeepDefault.class, context -> ValidationResult.useDefault());
        AnnotationRules.INSTANCE.register(Reject.class, context -> ValidationResult.invalid("rejected"));
    }

    @AfterAll
    static void unregisterRules() {
        AnnotationRules.INSTANCE.unregister(KeepDefault.class);
        AnnotationRules.INSTANCE.unregister(Reject.class);
    }

    private static void assertDefault(Point point) {
        Assertions.assertEquals("1,1,1", point.x + "," + point.y + "," + point.inner.z);
    }

    @Test
    void useDefaultKeepsTheValues() {
        assertDefault(load(new Kept(), "point: " + VALUES + "\n").point);
    }

    @Test
    void theRejectedValuesAreNotWrittenBack(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("config.yml"), "point: " + VALUES + "\n");
        // other is missing, so the file is written again
        RESOLVER.load(new Kept(), file, generateNewOptions());
        String written = Files.readString(file);
        Assertions.assertTrue(written.contains("other: 1"), written);
        Assertions.assertTrue(written.contains("x: 1"), written);
    }

    @Test
    void aRuleThatFailsTheLoadKeepsTheValues() {
        Rejected config = new Rejected();
        assertRejected(config, "point: " + VALUES + "\n", "'point'", "rejected");
        assertDefault(config.point);
    }

    @Test
    void aValueThatCantBeReadKeepsTheOthers() {
        Plain config = new Plain();
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class,
                () -> load(
                        config, "point: {x: 9, inner: {z: 9}, y: oops}\nother: 2\n", TestReportAllErrors.reportAll()));
        Assertions.assertEquals("point.y", e.problems().getFirst().key());
        assertDefault(config.point);
        Assertions.assertEquals(2, config.other);
    }

    @Test
    void aValidateMethodKeepsTheValues() {
        Checked config = new Checked();
        assertRejected(config, "range: {min: 9}\n", "min above max");
        Assertions.assertEquals(1, config.range.min);
    }

    @Test
    void aRejectedSectionResetsTheObjectsInIt() {
        WithSection config = load(new WithSection(), "section: {point: " + VALUES + ", other: 9}\n");
        assertDefault(config.section.point);
        Assertions.assertEquals(1, config.section.other);
    }

    @Test
    void aLoadInsideTheLoadDoesNotLoseTheValues() {
        WithInnerLoad config = load(new WithInnerLoad(), "section: {loading: a, point: " + VALUES + "}\n");
        assertDefault(config.section.point);
    }

    @Test
    void anAcceptedObjectIsStillFilledInPlace() {
        Plain config = new Plain();
        Point held = config.point;
        load(config, "point: {x: 9}\n");
        Assertions.assertSame(held, config.point);
        Assertions.assertEquals(9, held.x);
        Assertions.assertEquals(1, held.y);
    }

    // <editor-fold desc="Subjects">

    @Retention(RetentionPolicy.RUNTIME)
    @interface KeepDefault {}

    @Retention(RetentionPolicy.RUNTIME)
    @interface Reject {}

    static class Point {
        int x = 1;
        int y = 1;
        Inner inner = new Inner();
    }

    static class Inner {
        int z = 1;
        int unused = 1;
    }

    static class Plain {
        Point point = new Point();
        int other = 1;
    }

    static class Kept {
        @KeepDefault
        Point point = new Point();

        int other = 1;
    }

    static class Rejected {
        @Reject
        Point point = new Point();
    }

    static class Checked {
        Range range = new Range();
    }

    static class Range {
        int min = 1;
        int max = 5;

        @Validate
        void check() {
            if (this.min > this.max) {
                throw new IllegalStateException("min above max");
            }
        }
    }

    static class WithSection {
        @KeepDefault
        @ConfigObject
        Plain section = new Plain();
    }

    static class WithInnerLoad {
        @KeepDefault
        @ConfigObject
        Loading section = new Loading();
    }

    static class Loading {
        @Serializer(LoadingSerializer.class)
        String loading = "";

        Point point = new Point();
    }

    /// Loads another config while it reads a value.
    @NullMarked
    static class LoadingSerializer implements ContextFreeFieldTypeSerializer<String> {

        @Override
        public String deserializeSimple(DataObject data) {
            load(new Plain(), "other: 2\n");
            return data.getAsString();
        }

        @Override
        public DataObject serializeSimple(String value) {
            return new DataObject(value);
        }
    }

    // </editor-fold>
}
