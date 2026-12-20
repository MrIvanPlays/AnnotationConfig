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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import java.io.PrintWriter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// Where comments are read from, the annotations of a field and the classes of a config's hierarchy,
/// and which value writers get them: one that doesn't write comments gets none, every other one all.
/// The written comments are checked by the `comments` and `fields` scenarios.
@SuppressWarnings("unused")
class TestCommentLookup {

    // <editor-fold desc="Fields">

    private static List<String> commentsOf(String fieldName) throws NoSuchFieldException {
        return AnnotationUtils.getComments(
                AnnotationAccessor.createFromField(Commented.class.getDeclaredField(fieldName)));
    }

    @Test
    void theCommentsOfAFieldAreReadInOrder() throws NoSuchFieldException {
        Assertions.assertEquals(List.of("This is a single comment"), commentsOf("single"));
        Assertions.assertEquals(List.of("And these are", "Multiple comments"), commentsOf("multiple"));
    }

    // </editor-fold>

    // <editor-fold desc="Fields: subjects">

    static class Commented {

        @Comment("This is a single comment")
        private String single = "a";

        @Comment("And these are")
        @Comment("Multiple comments")
        private String multiple = "b";
    }

    // </editor-fold>

    // <editor-fold desc="Class hierarchy">

    /// With `FIND_PARENT_FIELDS`, the layout lists the commented classes of the hierarchy, the class
    /// a config extends before the config's class, and the fields of all of them.
    private static ConfigLayout layout(boolean reverseFields) {
        Settings settings = ACDefaultSettings.getDefault()
                .copyWithOverrides(new Settings()
                        .put(ACDefaultSettings.FIND_PARENT_FIELDS, true)
                        .put(ACDefaultSettings.SHOULD_REVERSE_FIELDS, reverseFields));
        return ClassInfo.of(Child.class).layout(settings);
    }

    private static List<String> names(ConfigLayout layout) {
        return layout.fields().stream().map(FieldInfo::name).toList();
    }

    @Test
    void theClassesFurtherUpComeFirst() {
        Assertions.assertEquals(
                List.of(Grandparent.class, Parent.class, Child.class),
                layout(false).commentedClasses());
    }

    @Test
    void reversingTheFieldsGivesDeclarationOrderFromTheConfigsClassUp() {
        // SHOULD_REVERSE_FIELDS means declaration order; its name is kept
        Assertions.assertEquals(List.of("c1", "c2", "p1", "p2", "g1", "g2"), names(layout(true)));
        Assertions.assertEquals(List.of("g2", "g1", "p2", "p1", "c2", "c1"), names(layout(false)));
    }

    // </editor-fold>

    // <editor-fold desc="Class hierarchy: subjects">

    @Comment("grandparent comment")
    static class Grandparent {

        int g1 = 1;
        int g2 = 2;
    }

    @Comment("parent comment")
    static class Parent extends Grandparent {

        int p1 = 3;
        int p2 = 4;
    }

    @Comment("child comment")
    static class Child extends Parent {

        int c1 = 5;
        int c2 = 6;
    }

    // </editor-fold>

    // <editor-fold desc="Value writers">

    /// The comments `writer` gets for a dump.
    private static Map<String, List<String>> dump(Recording writer) {
        ConfigResolver resolver = ConfigResolver.newBuilder()
                .withValueWriter(writer)
                .withValueReader((_, _) -> Collections.emptyMap())
                .withFileExtension(".test")
                .build();
        resolver.dumpToString(new Config());
        return writer.comments;
    }

    @Test
    void aWriterWithCommentsGetsThem() {
        Assertions.assertEquals(
                Map.of(
                        "name", List.of("the name"),
                        "section", List.of("the section"),
                        "section.port", List.of("the port")),
                dump(new Recording(true)));
    }

    @Test
    void aWriterWithoutCommentsGetsNone() {
        Assertions.assertEquals(Map.of(), dump(new Recording(false)));
    }

    // </editor-fold>

    // <editor-fold desc="Value writers: subjects">

    static class Config {

        @Comment("the name")
        String name = "x";

        @Comment("the section")
        @ConfigObject
        Section section = new Section();

        static class Section {

            @Comment("the port")
            int port = 1;
        }
    }

    /// Records the comments it gets.
    @NullMarked
    static final class Recording implements ValueWriter {

        private final boolean writesComments;

        @Nullable
        Map<String, List<String>> comments;

        Recording(boolean writesComments) {
            this.writesComments = writesComments;
        }

        @Override
        public void write(
                Map<String, @Nullable Object> values,
                Map<String, List<String>> fieldComments,
                PrintWriter writer,
                Settings settings) {
            this.comments = fieldComments;
        }

        @Override
        public boolean writesComments() {
            return this.writesComments;
        }
    }

    // </editor-fold>
}
