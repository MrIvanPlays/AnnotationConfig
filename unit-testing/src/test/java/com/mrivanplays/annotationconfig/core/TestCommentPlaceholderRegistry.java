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

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholder;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class TestCommentPlaceholderRegistry {

    private static final CommentPlaceholder PLACEHOLDER = CommentPlaceholder.simple("%foo%", "bar");
    private static final CommentPlaceholderRegistry REGISTRY = CommentPlaceholderRegistry.INSTANCE;

    private static String dump() {
        return PropertyConfig.getConfigResolver().dumpToString(new Subject());
    }

    // the registry is global, so no test may leave a placeholder registered; other classes run in
    // parallel, so these are texts that no other class uses ({max} is in TestConfigComments)
    @AfterEach
    void unregister() {
        for (String token : List.of("%foo%", "%a%", "%b%", "%range%", "%version%", "%max%")) {
            REGISTRY.unregisterPlaceholder(CommentPlaceholder.simple(token, ""));
        }
    }

    @Test
    void testPlaceholder() {
        REGISTRY.registerPlaceholder(PLACEHOLDER);
        Assertions.assertEquals("# I get that bar\nfoo=bar\n", dump());
    }

    @Test
    void testUnregisterPlaceholder() {
        REGISTRY.registerPlaceholder(PLACEHOLDER);
        // an equal placeholder, not the registered instance, has to unregister it
        REGISTRY.unregisterPlaceholder(CommentPlaceholder.simple("%foo%", "bar"));
        Assertions.assertFalse(REGISTRY.hasPlaceholder(PLACEHOLDER));
        Assertions.assertEquals("# I get that %foo%\nfoo=bar\n", dump());
    }

    @Test
    void registeringTheSameTextAgainReplacesThePlaceholder() {
        REGISTRY.registerPlaceholder(PLACEHOLDER);
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%foo%", "baz"));

        // both used to be kept, and which one won depended on hash order
        Assertions.assertEquals("I get that baz", REGISTRY.applyPlaceholders("I get that %foo%"));
        Assertions.assertTrue(REGISTRY.hasPlaceholder(CommentPlaceholder.simple("%foo%", "x")));

        // one unregister removes it, as there is only one
        REGISTRY.unregisterPlaceholder(PLACEHOLDER);
        Assertions.assertEquals("I get that %foo%", REGISTRY.applyPlaceholders("I get that %foo%"));
    }

    @Test
    void placeholdersAreAppliedInRegistrationOrder() {
        // %a% produces %b%, so the result depends on the order the two are applied in
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%a%", "%b%"));
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%b%", "B"));
        Assertions.assertEquals("B", REGISTRY.applyPlaceholders("%a%"));

        unregister();
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%b%", "B"));
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%a%", "%b%"));
        Assertions.assertEquals("%b%", REGISTRY.applyPlaceholders("%a%"));
    }

    @Test
    void replacedPlaceholderKeepsItsPosition() {
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%a%", "%b%"));
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%b%", "B"));
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%a%", "%b%!"));
        // %a% is still applied before %b%; appended at the end it would give "%b%!"
        Assertions.assertEquals("B!", REGISTRY.applyPlaceholders("%a%"));
    }

    @Test
    void applyingToAListAlwaysReturnsAMutableCopy() {
        List<String> comments = List.of("no placeholders here");

        List<String> applied = REGISTRY.applyPlaceholders(comments);

        Assertions.assertNotSame(comments, applied);
        Assertions.assertEquals(comments, applied);
        applied.add("mutable");
        Assertions.assertEquals(List.of("no placeholders here"), comments);
    }

    @Test
    void annotationPlaceholdersAreAppliedWithTheOthers() throws NoSuchFieldException {
        REGISTRY.registerPlaceholder(
                CommentPlaceholder.forAnnotation("%range%", Range.class, range -> range.from() + "%a%" + range.to()));
        REGISTRY.registerPlaceholder(CommentPlaceholder.simple("%a%", "-"));
        AnnotationAccessor accessor = AnnotationAccessor.createFromField(Ranged.class.getDeclaredField("port"));

        // each placeholder gets what the one before it returned
        Assertions.assertEquals("port 1-9, - ", REGISTRY.applyPlaceholders("port %range%, %a% ", accessor));
        Assertions.assertEquals(List.of("in 1-9"), AnnotationUtils.getComments(accessor, true));
        Assertions.assertEquals(
                List.of("first 1-9", "second -"),
                AnnotationUtils.getComments(
                        AnnotationAccessor.createFromField(Ranged.class.getDeclaredField("several")), true));
    }

    @Test
    void arrayPlaceholdersUseTheArrayBound() throws NoSuchFieldException {
        REGISTRY.registerPlaceholder(
                CommentPlaceholder.forAnnotation("%max%", Max.class, max -> Integer.toString(max.maxInt())));
        Assertions.assertEquals(List.of("limit 3"), commentsOf("slots"));
        Assertions.assertEquals(List.of("limit 2"), commentsOf("weights"));
        Assertions.assertEquals(List.of("limit %max%"), commentsOf("elements"));
    }

    private static List<String> commentsOf(String name) throws NoSuchFieldException {
        AnnotationAccessor accessor = AnnotationAccessor.createFromField(ArrayBounds.class.getDeclaredField(name));
        return AnnotationUtils.getComments(accessor, true);
    }

    @Test
    void inheritedVersionCommentsUseTheDeclaringClass() {
        REGISTRY.registerPlaceholder(CommentPlaceholder.forAnnotation(
                "%version%", ConfigVersion.class, version -> Integer.toString(version.value())));
        String written = PropertyConfig.getConfigResolver().dumpToString(new Child());
        Assertions.assertTrue(written.contains("# version 2\n"), written);
        String schema = PropertyConfig.getConfigResolver().schema(new Child()).toJson();
        Assertions.assertTrue(schema.contains("version 2"), schema);
    }

    @Test
    void anAnnotationPlaceholderStaysWhereTheAnnotationIsMissing() {
        REGISTRY.registerPlaceholder(CommentPlaceholder.forAnnotation("%range%", Range.class, _ -> "replaced"));

        Assertions.assertEquals("%range%", REGISTRY.applyPlaceholders("%range%"));
        Assertions.assertEquals("%range%", REGISTRY.applyPlaceholders("%range%", AnnotationAccessor.EMPTY));
        // the comments of other configs are still written
        Assertions.assertEquals("# I get that %foo%\nfoo=bar\n", dump());
    }

    @ParameterizedTest
    @EnumSource(
            value = AnnotationType.class,
            names = {"MIN", "MAX", "ONE_OF", "MATCHES"},
            mode = EnumSource.Mode.EXCLUDE)
    void otherTypesHaveNoPlaceholder(AnnotationType type) {
        IllegalArgumentException e =
                Assertions.assertThrows(IllegalArgumentException.class, () -> CommentPlaceholder.forAnnotation(type));
        Assertions.assertTrue(e.getMessage().contains("for " + type.name() + ":"), e.getMessage());
    }

    @Retention(RetentionPolicy.RUNTIME)
    @interface Range {

        int from();

        int to();
    }

    static class Ranged {

        @Comment("in %range%")
        @Range(from = 1, to = 9)
        private int port = 5;

        @Comment("first %range%")
        @Comment("second %a%")
        @Range(from = 1, to = 9)
        private int several = 5;
    }

    @SuppressWarnings("unused")
    static class ArrayBounds {

        @Comment("limit %max%")
        int @Max(maxInt = 3) [] slots;

        @Comment("limit %max%")
        @Max(maxInt = 10)
        int @Max(maxInt = 2) [] weights;

        @Comment("limit %max%")
        @Max(maxInt = 10)
        int[] elements;
    }

    @ConfigVersion(value = 2, comments = "version %version%")
    static class Parent {}

    @SuppressWarnings("unused")
    static class Child extends Parent {

        int count = 1;
    }

    @SuppressWarnings("unused")
    static class Subject {

        @Comment("I get that %foo%")
        private String foo = "bar";
    }
}
