/*
 * Copyright (c) 2020-2027 Ivan Pekov and Contributors
 *
 * This file is part of AnnotationConfig.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
 */

package com.mrivanplays.annotationconfig.scenarios.files;

import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// Config files in every format: missing options are added, an empty file gets the defaults,
/// and `resolveMultiple` reads the files with the format's extension.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
@SuppressWarnings("unused")
class TestFiles extends Scenario {

    TestFiles(Format format) {
        super(format, "files");
    }

    /// A file name with the format's extension.
    private String file(String name) {
        return name + "." + this.format.extension();
    }

    /// The text of a config whose option foo is `value`.
    private String foo(int value) {
        return text("foo-template").replace("%s", Integer.toString(value));
    }

    private Map<String, Subject> resolve(Path dir, Path defaultFile) {
        return this.resolver.resolveMultiple(dir, Subject::new, WritableObject.createFromPath(defaultFile));
    }

    // <editor-fold desc="Files">

    @Test
    void missingOptionsAreAddedToTheFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(file("missing-options"));
        this.resolver.dump(new OlderSubject(), file);

        NewerSubject config = new NewerSubject();
        this.resolver.load(config, file, generateNewOptions());

        // the value in the file wins over the changed default, the missing option gets its default
        Assertions.assertEquals("foo", config.foo);
        Assertions.assertEquals("bar", config.bar);
        // the comments are kept
        assertOutput("missing-options-added", Files.readString(file));
    }

    @Test
    void onlyTomlLeavesMissingOptionsOutByDefault(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(file("defaults-of-the-format"));
        this.resolver.dump(new OlderSubject(), file);
        final String written = Files.readString(file);

        NewerSubject config = new NewerSubject();
        this.resolver.load(config, file);
        Assertions.assertEquals("bar", config.bar);
        if (this.format.has(Format.Feature.GENERATES_NEW_OPTIONS)) {
            assertOutput("missing-options-added", Files.readString(file));
        } else {
            Assertions.assertEquals(written, Files.readString(file));
        }
    }

    @Test
    void anEmptyFileGetsTheDefaults(@TempDir Path dir) throws IOException {
        Path file = Files.createFile(dir.resolve(file("empty")));
        this.resolver.loadOrDump(new Subject(), file, generateNewOptions());
        // left empty before: nothing was read, so nothing counted as missing
        assertOutput("defaults", Files.readString(file));
    }

    // </editor-fold>

    // <editor-fold desc="resolveMultiple">

    @Test
    void resolveMultipleLoadsEveryConfigSortedByFileName(@TempDir Path dir) throws IOException {
        for (int i = 2; i >= 0; i--) {
            Files.writeString(dir.resolve(file("test" + i)), foo(1000 + i));
        }

        Map<String, Subject> loaded = resolve(dir, dir.resolve(file("default")));

        Assertions.assertEquals(List.of(file("test0"), file("test1"), file("test2")), List.copyOf(loaded.keySet()));
        Assertions.assertEquals(1000, loaded.get(file("test0")).foo);
        Assertions.assertEquals(1001, loaded.get(file("test1")).foo);
        Assertions.assertEquals(1002, loaded.get(file("test2")).foo);
        Assertions.assertTrue(Files.notExists(dir.resolve(file("default"))));
    }

    // </editor-fold>

    // <editor-fold desc="subjects">

    static class Subject {

        int foo = 2000;
    }

    @Comment("Comments should be kept even after regeneration!")
    static class OlderSubject {

        @Comment("Foo comment kept")
        String foo = "foo";
    }

    // a newer version of OlderSubject: the default of foo changed and the option bar was added
    @Comment("Comments should be kept even after regeneration!")
    static class NewerSubject {

        @Comment("Foo comment kept")
        String foo = "baz";

        @Comment("Bar comment kept")
        String bar = "bar";
    }

    // </editor-fold>
}
