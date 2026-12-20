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
import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategies;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationVersionRange;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.io.IOException;
import java.io.StringWriter;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// `VALIDATE_BEFORE_DUMP` applies the rules and `@Validate` methods to what is dumped.
@SuppressWarnings("unused")
class TestValidateBeforeDump extends YamlTesting {

    private static Settings checked() {
        return new Settings().put(ACDefaultSettings.VALIDATE_BEFORE_DUMP, true);
    }

    private void rejects(Object config, String message) {
        StringWriter writer = new StringWriter();
        IllegalArgumentException failure =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.dump(config, writer, checked()));
        Assertions.assertTrue(failure.getMessage().contains(message), failure.getMessage());
        Assertions.assertEquals("", writer.toString());
    }

    @Test
    void onlyCheckedDumpsRejectAnInvalidDefault(@TempDir Path dir) throws IOException {
        Path path = dir.resolve("config");
        Workers config = new Workers();
        Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.loadOrDump(config, path, checked()));
        Assertions.assertFalse(Files.exists(path));
        RESOLVER.loadOrDump(config, path);
        Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.load(new Workers(), path));

        config.workers = 4;
        String valid = RESOLVER.dumpToString(config);
        RESOLVER.dump(config, path, checked());
        Assertions.assertEquals(valid, Files.readString(path));
        config.workers = 0;
        Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.dump(config, path, checked()));
        Assertions.assertEquals(valid, Files.readString(path));
    }

    @Test
    void checksMissingOptionsOnAutomaticRewrite(@TempDir Path dir) throws IOException {
        Path path = Files.createFile(dir.resolve("config"));
        Settings settings = checked().put(ACDefaultSettings.GENERATE_NEW_OPTIONS, true);
        Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.load(new Workers(), path, settings));
        Assertions.assertEquals("", Files.readString(path));
    }

    @Test
    void aRejectedMigrationMakesNoBackup(@TempDir Path dir) throws IOException {
        Path path = dir.resolve("config");
        // a file without a version is of version 1; an empty one is not migrated
        RESOLVER.dump(new Unversioned(), path);
        String old = Files.readString(path);
        MigrationStrategies.INSTANCE.registerStrategyFor(
                Versioned.class, MigrationVersionRange.of(1, 2), (values, _) -> values);
        try {
            Assertions.assertThrows(
                    IllegalArgumentException.class, () -> RESOLVER.load(new Versioned(), path, checked()));
            try (Stream<Path> files = Files.list(dir)) {
                Assertions.assertEquals(List.of(path), files.toList());
            }
            Assertions.assertEquals(old, Files.readString(path));
            // the same load writes and backs up without the check
            RESOLVER.load(new Versioned(), path);
            Assertions.assertTrue(Files.exists(dir.resolve("config.v1.bak")));
        } finally {
            MigrationStrategies.INSTANCE.unregisterStrategiesFor(Versioned.class);
        }
    }

    static class Unversioned {
        int kept = 3;
    }

    @ConfigVersion(2)
    static class Versioned {
        int kept = 1;

        @Min(minInt = 1)
        int added;
    }

    @Test
    void methodsSeeTheRawConfigBeingWritten() {
        WithRaw config = new WithRaw();
        RESOLVER.dump(config, new StringWriter(), checked());
        config.value = 2;
        RESOLVER.dump(config, new StringWriter(), checked());
        Assertions.assertEquals(2, config.seen);
    }

    @Test
    void nestedRawConfigIsSetBeforeValidationAndNeverWrittenAsAnOption() {
        WithRawSection config = new WithRawSection();
        String written = dump(config, checked());
        Assertions.assertEquals(1, config.server.seen);
        load(config, written);
        config.server.value = 2;
        String updated = dump(config, checked());
        Assertions.assertEquals(2, config.server.seen);
        Assertions.assertEquals("server:\n  value: 2\n", updated);
        Assertions.assertEquals(updated, dump(load(config, updated)));
    }

    @Test
    void generatingASchemaLeavesNestedRawConfigUntouched() {
        WithRawSection config = new WithRawSection();
        RESOLVER.schema(config, checked());
        Assertions.assertNull(config.server.raw);
    }

    static class WithRawSection {
        @ConfigObject
        WithRaw server = new WithRaw();
    }

    static class WithRaw {
        int value = 1;

        @RawConfig
        DataObject raw;

        @Ignore
        int seen;

        @Validate
        void check() {
            seen = raw.get("value").getAsInt();
        }
    }

    @Test
    void theMessageDoesNotSayTheValueWasRead() {
        rejects(new Workers(), "int workers ; value is under the minimum allowed (1) ; got: 0");
    }

    static class Workers {
        @Min(minInt = 1)
        int workers;

        @Ignore
        @Min(minInt = 1)
        int ignored;
    }

    @Test
    void checksRulesOnSectionsElementsAndDataTypes() {
        rejects(new Section(), "server.workers");
        rejects(new Elements(), "ports[1]");
        rejects(new Wrapped(), "count");
        rejects(new Records(), "count");
        Assertions.assertEquals(RESOLVER.schema(new Records()), RESOLVER.schema(new Records(), checked()));
    }

    static class Section {
        @ConfigObject
        Workers server = new Workers();
    }

    static class Elements {
        List<@Min(minInt = 1) Integer> ports = List.of(80, 0);
    }

    static class Wrapped {
        Count size = new Count(0);
    }

    record Count(@Min(minInt = 1) int count) {}

    static class Records {
        List<Item> items = List.of(new Item("apple", 0));
    }

    record Item(String name, @Min(minInt = 1) int count) {}

    @Test
    void checksMethodsOnTheRootAndNestedValues() {
        rejects(new Range(), "invalid range");
        rejects(new Ranges(), "invalid range");
        rejects(new RangeSection(), "limits ; invalid range");
    }

    static class RangeSection {
        @ConfigObject
        Range limits = new Range();
    }

    static class Ranges {
        List<Range> ranges = List.of(new Range());
    }

    static class Range {
        int min = 5;
        int max = 2;

        @Validate
        void check() {
            if (min > max) {
                throw new IllegalArgumentException("invalid range");
            }
        }
    }

    @Test
    void cannotFallBackToTheRejectedValue() {
        AnnotationRules.INSTANCE.register(Rejected.class, _ -> ValidationResult.useDefault());
        try {
            rejects(new Custom(), "Rejected");
        } finally {
            AnnotationRules.INSTANCE.unregister(Rejected.class);
        }
    }

    @Retention(RetentionPolicy.RUNTIME)
    @interface Rejected {}

    static class Custom {
        @Rejected
        int value = 2;
    }
}
