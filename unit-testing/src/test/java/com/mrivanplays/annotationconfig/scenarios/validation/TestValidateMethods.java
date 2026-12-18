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
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@Validate` methods, on configs, sections and custom data types.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.WITH_SECTIONS)
class TestValidateMethods extends Scenario {

    private static final Map<String, Object> REVERSED = Map.of("min", 9, "max", 5);

    TestValidateMethods(Format format) {
        super(format, "validation");
    }

    private IllegalArgumentException failure(Object config, Map<String, Object> values) {
        return Assertions.assertThrows(IllegalArgumentException.class, () -> this.resolver.load(config, values));
    }

    private List<ConfigLoadException.Problem> problems(Object config, Map<String, Object> values) {
        return Assertions.assertThrows(
                        ConfigLoadException.class,
                        () -> this.resolver.load(config, values, TestReportAllErrors.reportAll()))
                .problems();
    }

    // <editor-fold desc="Validate methods">

    @Test
    void aConfigIsCheckedOnceItIsRead() {
        Range config = new Range();
        // valid only together: each alone is not, with the default of the other
        this.resolver.load(config, Map.of("min", 20, "max", 30));
        Assertions.assertEquals(20, config.min);

        IllegalArgumentException failure = failure(new Range(), REVERSED);
        Assertions.assertEquals("min 9 is above max 5", failure.getMessage());
        Assertions.assertInstanceOf(IllegalStateException.class, failure.getCause());
        // the option missing from the file has its default
        Assertions.assertEquals(
                "min 11 is above max 10",
                failure(new Range(), Map.of("min", 11)).getMessage());
    }

    @Test
    void aSectionIsNamedByItsPath() {
        Assertions.assertEquals(
                "outer.range ; min 9 is above max 5",
                failure(new Holder(), Map.of("outer", Map.of("range", REVERSED)))
                        .getMessage());
        Assertions.assertEquals(
                "shape ; min 9 is above max 5",
                failure(new Holder(), Map.of("shape", Map.of("type", "ranged", "min", 9, "max", 5)))
                        .getMessage());
    }

    @Test
    void dataTypesAreChecked() {
        Assertions.assertEquals(
                "data ; min 9 is above max 5",
                failure(new Holder(), Map.of("data", REVERSED)).getMessage());
        Assertions.assertEquals(
                "Range ; min 9 is above max 5",
                failure(new Holder(), Map.of("list", List.of(Map.of("min", 1), REVERSED)))
                        .getMessage());
        Assertions.assertEquals(
                "even ; 3 is odd", failure(new Holder(), Map.of("even", 3)).getMessage());
    }

    @Test
    void recordsAreChecked() {
        RecordHolder config = new RecordHolder();
        Assertions.assertEquals(
                "data ; min 9 is above max 5",
                failure(config, Map.of("data", REVERSED)).getMessage());
        Assertions.assertEquals(
                "section ; min 9 is above max 5",
                failure(config, Map.of("section", REVERSED)).getMessage());
        Assertions.assertEquals(
                "Checked ; min 9 is above max 5",
                failure(config, Map.of("list", List.of(REVERSED))).getMessage());
        // a rejected record is not set
        Assertions.assertEquals(new Checked(1, 10), config.data);
        Assertions.assertEquals(new Checked(1, 10), config.section);

        this.resolver.load(config, Map.of("data", Map.of("min", 2)));
        Assertions.assertEquals(new Checked(2, 10), config.data);
    }

    @Test
    void aMapCannotKeepRawValuesWhenAnElementRejectsTheLoad() {
        Groups config = new Groups();
        Map<String, Object> input = Map.of("groups", Map.of("test", List.of(REVERSED)));
        Assertions.assertEquals(
                "Checked ; min 9 is above max 5", failure(config, input).getMessage());
        Assertions.assertEquals(Map.of(), config.groups);

        List<ConfigLoadException.Problem> reported = problems(config, input);
        Assertions.assertEquals(1, reported.size());
        Assertions.assertEquals("groups", reported.getFirst().key());
        Assertions.assertEquals(
                "Checked ; min 9 is above max 5", reported.getFirst().cause().getMessage());
        Assertions.assertEquals(Map.of(), config.groups);

        this.resolver.load(config, Map.of("groups", Map.of("test", List.of(Map.of("min", 2, "max", 3)))));
        Assertions.assertEquals(List.of(new Checked(2, 3)), config.groups.get("test"));
    }

    @Test
    void everyFailureOfANestedRecordIsReported() {
        Groups config = new Groups();
        List<ConfigLoadException.Problem> reported = problems(config, Map.of("pair", REVERSED));
        Assertions.assertEquals(
                List.of("pair", "pair"),
                reported.stream().map(ConfigLoadException.Problem::key).toList());
        Assertions.assertEquals(
                List.of("pair ; first", "pair ; second"),
                reported.stream()
                        .map(problem -> problem.cause().getMessage())
                        .sorted()
                        .toList());
        Assertions.assertEquals(new Pair(1, 2), config.pair);
    }

    @Test
    void theMessageOfARecordsConstructorIsReported() {
        Map<String, Object> values = Map.of("strict", REVERSED);
        String message = "ctor of '" + Strict.class.getName() + "' threw an exception: min is above max";
        Assertions.assertEquals(message, failure(new RecordHolder(), values).getMessage());
        Assertions.assertEquals(
                message, problems(new RecordHolder(), values).getFirst().cause().getMessage());
    }

    @Test
    void everyFailureIsReported() {

        List<ConfigLoadException.Problem> problems =
                problems(new Holder(), Map.of("outer", Map.of("range", REVERSED), "list", List.of(REVERSED)));
        Assertions.assertEquals(
                List.of("list", "outer.range"),
                problems.stream().map(ConfigLoadException.Problem::key).sorted().toList());

        // both methods of the config
        ConfigLoadException failure = Assertions.assertThrows(
                ConfigLoadException.class,
                () -> this.resolver.load(new Both(), Map.of("value", 1), TestReportAllErrors.reportAll()));
        Assertions.assertEquals(
                List.of("", ""),
                failure.problems().stream()
                        .map(ConfigLoadException.Problem::key)
                        .toList());
        Assertions.assertTrue(failure.getMessage().contains("\n- first"), failure.getMessage());
        Assertions.assertTrue(failure.getMessage().contains("\n- second"), failure.getMessage());
    }

    @Test
    void aConfigWithAnOptionThatCantBeReadIsNotChecked() {
        // max keeps its default, so the method would report an error the file doesn't have
        Assertions.assertEquals(
                List.of("max"),
                problems(new Range(), Map.of("min", 15, "max", 200)).stream()
                        .map(ConfigLoadException.Problem::key)
                        .toList());
    }

    @Test
    void aRejectedFileIsNotWritten(@TempDir Path dir) throws IOException {
        Range reversed = new Range();
        reversed.min = 9;
        reversed.max = 5;
        Path file = dir.resolve("config." + this.format.extension());
        // dumping doesn't check
        String before = dump(reversed);
        Files.writeString(file, before);

        // a load that isn't rejected writes the missing option
        Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> this.resolver.load(new WithNewOption(), file, generateNewOptions()));
        Assertions.assertEquals(before, Files.readString(file));
    }

    @Test
    void inheritedMethodsRunFirstAndOverriddenOnesOnce() {
        Child config = new Child();
        this.resolver.load(config, Map.of("value", 1));
        Assertions.assertEquals(List.of("parent", "overridden by child", "child"), config.sorted());
    }

    @Test
    void anInvalidMethodFails() {
        for (Object config : List.of(new StaticMethod(), new WithParameter(), new Returning())) {
            String message = failure(config, Map.of("value", Map.of("a", 1))).getMessage();
            Assertions.assertTrue(message.contains("@Validate method 'check' of "), message);
            Assertions.assertTrue(message.contains(" must be an instance method without parameters"), message);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Validate methods: subjects">

    static class Range {

        int min = 1;

        @Max(maxInt = 100)
        int max = 10;

        @Validate
        private void inOrder() {
            if (this.min > this.max) {
                throw new IllegalStateException("min " + this.min + " is above max " + this.max);
            }
        }
    }

    static class WithNewOption {

        int min = 1;
        int max = 10;
        int step = 1;

        @Validate
        void inOrder() {
            if (this.min > this.max) {
                throw new IllegalArgumentException("not in order");
            }
        }
    }

    @Polymorphic(@Polymorphic.Subtype(name = "ranged", type = Ranged.class))
    interface Shape {}

    static class Ranged implements Shape {

        int min = 1;
        int max = 10;

        @Validate
        void inOrder() {
            if (this.min > this.max) {
                throw new IllegalArgumentException("min " + this.min + " is above max " + this.max);
            }
        }
    }

    static class Even {

        int value = 2;

        @Validate
        void even() {
            if (this.value % 2 != 0) {
                throw new IllegalArgumentException(this.value + " is odd");
            }
        }
    }

    static class Outer {

        @ConfigObject
        Range range = new Range();
    }

    static class Holder {

        @ConfigObject
        Outer outer = new Outer();

        Shape shape = new Ranged();
        Range data = new Range();
        List<Range> list = List.of(new Range());
        Even even = new Even();
    }

    static class Both {

        int value = 0;

        @Validate
        void first() {
            throw new IllegalArgumentException("first");
        }

        @Validate
        void second() {
            throw new IllegalArgumentException("second");
        }
    }

    static class Parent {

        static final List<String> ORDER = List.of("parent", "overridden by child", "child");

        final transient List<String> ran = new ArrayList<>();

        @Validate
        private void parent() {
            this.ran.add("parent");
        }

        @Validate
        protected void overridden() {
            this.ran.add("overridden by parent");
        }

        /// The methods of one class run in no particular order.
        List<String> sorted() {
            Assertions.assertEquals("child", this.ran.getLast());
            return this.ran.stream()
                    .sorted((a, b) -> Integer.compare(ORDER.indexOf(a), ORDER.indexOf(b)))
                    .toList();
        }
    }

    static class Child extends Parent {

        int value = 0;

        @Validate
        private void child() {
            this.ran.add("child");
        }

        @Override
        @Validate
        protected void overridden() {
            this.ran.add("overridden by child");
        }
    }

    static class StaticMethod {

        @Validate
        static void check() {}
    }

    static class WithParameter {

        @Validate
        void check(int value) {}
    }

    static class Returning {

        @Validate
        boolean check() {
            return true;
        }
    }

    static class Groups {

        Map<String, List<Checked>> groups = Map.of();
        Pair pair = new Pair(1, 2);
    }

    record Pair(int min, int max) {

        @Validate
        void first() {
            throw new IllegalArgumentException("first");
        }

        @Validate
        void second() {
            throw new IllegalArgumentException("second");
        }
    }

    static class RecordHolder {

        @ConfigObject
        Checked section = new Checked(1, 10);

        Checked data = new Checked(1, 10);
        List<Checked> list = List.of(new Checked(1, 10));
        Strict strict = new Strict(1, 10);
    }

    record Checked(int min, int max) {

        @Validate
        private void inOrder() {
            if (this.min > this.max) {
                throw new IllegalArgumentException("min " + this.min + " is above max " + this.max);
            }
        }
    }

    record Strict(int min, int max) {

        Strict {
            if (min > max) {
                throw new IllegalArgumentException("min is above max");
            }
        }
    }

    // </editor-fold>
}
