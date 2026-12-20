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

import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.io.StringReader;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// What the accessors of fields hold.
class TestAnnotationAccessor {

    @Test
    void aFieldWithoutAnnotationsIsEmpty() throws NoSuchFieldException {
        Assertions.assertTrue(AnnotationAccessor.createFromField(Elements.class.getDeclaredField("nested"))
                .isEmpty());
    }

    @Test
    void elementsHoldTheAnnotationsOfTheirType() throws NoSuchFieldException {
        AnnotationAccessor nested = AnnotationAccessor.createFromField(Elements.class.getDeclaredField("nested"));
        Assertions.assertTrue(nested.element(0).isEmpty());
        Assertions.assertFalse(nested.element(1).hasAnnotation(Max.class));
        Assertions.assertEquals(5, maxOf(nested.element(1).element(0)));

        AnnotationAccessor array = AnnotationAccessor.createFromField(Elements.class.getDeclaredField("array"));
        Assertions.assertEquals(4, maxOf(array.own().element(0)));
    }

    @Test
    void elementsInheritAllButTheSerializer() throws NoSuchFieldException {
        AnnotationAccessor sizes = AnnotationAccessor.createFromField(Elements.class.getDeclaredField("sizes"));
        AnnotationAccessor element = sizes.element(0);
        Assertions.assertTrue(element.hasAnnotation(Comment.class));
        Assertions.assertFalse(element.hasAnnotation(Serializer.class));
        // the element type's own wins over the list's
        Assertions.assertEquals(9, maxOf(element));
        Assertions.assertEquals(9, maxOf(element.own()));
        Assertions.assertFalse(element.own().hasAnnotation(Comment.class));
    }

    private static int maxOf(AnnotationAccessor accessor) {
        return accessor.getAnnotation(Max.class).orElseThrow().maxInt();
    }

    @Test
    void elementSerializersGetEveryAnnotation() {
        Subject subject = new Subject();
        String dumped = PropertyConfig.getConfigResolver().dumpToString(subject);
        Assertions.assertEquals("names=[a 30 listed]\n", dumped);
        PropertyConfig.getConfigResolver().load(subject, new StringReader("names=[b]\n"));
        Assertions.assertEquals(List.of("b 30 listed"), subject.names);
    }

    @Test
    void aListSerializerCanLeaveItsElementsToTheDefaultSerializer() {
        Delegating subject = new Delegating();
        Assertions.assertEquals(
                "names=[a 30]\n", PropertyConfig.getConfigResolver().dumpToString(subject));
    }

    @Test
    void annotationsOfArrayElementsAreFound() throws NoSuchFieldException {
        // Java puts them on the field too; serializers look them up there
        Assertions.assertTrue(AnnotationAccessor.createFromField(Subject.class.getDeclaredField("ignored"))
                .hasAnnotation(Max.class));
    }

    @Test
    void ownOfAnArrayFieldLeavesOutItsElements() throws NoSuchFieldException {
        AnnotationAccessor elements = AnnotationAccessor.createFromField(Arrays.class.getDeclaredField("elements"));
        Assertions.assertTrue(elements.hasAnnotation(Max.class));
        Assertions.assertFalse(elements.own().hasAnnotation(Max.class));
        Assertions.assertTrue(elements.hasAnnotation(Comment.class));
        Assertions.assertTrue(elements.own().hasAnnotation(Comment.class));

        AnnotationAccessor array = AnnotationAccessor.createFromField(Arrays.class.getDeclaredField("array"));
        Assertions.assertFalse(array.hasAnnotation(Max.class));
        Assertions.assertEquals(
                3, array.own().getAnnotation(Max.class).orElseThrow().maxInt());
        Assertions.assertSame(array.own(), array.own().own());
    }

    static class Arrays {

        @Comment("ports")
        @Max(maxInt = 10)
        int[] elements = {1};

        int @Max(maxInt = 3) [] array = {1};
    }

    static class Subject {

        @Ignore
        @Max(maxInt = 5)
        int[] ignored = {1};

        @Listed
        List<@Serializer(AddsMax.class) @Max(maxInt = 30) String> names = List.of("a");
    }

    static class Delegating {

        @Serializer(DelegatesWithItsOwnAccessor.class)
        List<@Serializer(AddsMax.class) @Max(maxInt = 30) String> names = List.of("a");
    }

    static class Elements {

        Map<String, List<? extends @Max(maxInt = 5) Integer>> nested = Map.of();

        @Max(maxInt = 4)
        int[] array = {1};

        @Comment("sizes")
        @Max(maxInt = 2)
        @Serializer(DelegatesWithItsOwnAccessor.class)
        List<@Max(maxInt = 9) Integer> sizes = List.of();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @interface Listed {}

    /// Creates an accessor itself, which has the annotations of the elements too.
    @NullMarked
    static class DelegatesWithItsOwnAccessor implements FieldTypeSerializer<Object> {

        @Override
        public @Nullable Object deserialize(
                DataObject data, SerializationContext<Object> context, AnnotationAccessor annotations) {
            return data.getAsList();
        }

        @Override
        public DataObject serialize(
                Object value, SerializationContext<Object> context, AnnotationAccessor annotations) {
            try {
                return SerializerRegistry.INSTANCE
                        .getDefaultSerializer()
                        .serialize(
                                value,
                                context,
                                AnnotationAccessor.createFromField(Delegating.class.getDeclaredField("names")));
            } catch (NoSuchFieldException e) {
                throw new AssertionError(e);
            }
        }
    }

    /// Adds the maximum on the type of the element, and whether the list's annotation is there.
    @NullMarked
    static class AddsMax implements FieldTypeSerializer<String> {

        private static String describe(String value, AnnotationAccessor annotations) {
            return value + " " + maxOf(annotations) + (annotations.hasAnnotation(Listed.class) ? " listed" : "");
        }

        @Override
        public String deserialize(
                DataObject data, SerializationContext<String> context, AnnotationAccessor annotations) {
            return describe(data.getAsString(), annotations);
        }

        @Override
        public DataObject serialize(
                String value, SerializationContext<String> context, AnnotationAccessor annotations) {
            return new DataObject(describe(value, annotations));
        }
    }
}
