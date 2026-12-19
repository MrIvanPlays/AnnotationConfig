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
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// What the accessors of fields hold.
class TestAnnotationAccessor {

    @Test
    void aFieldWithoutAnnotationsIsEmpty() throws NoSuchFieldException {
        Assertions.assertTrue(AnnotationAccessor.createFromField(Subject.class.getDeclaredField("names"))
                .isEmpty());
    }

    @Test
    void elementSerializersAreNotAnnotationsOfTheField() {
        // the accessor carries them to the default serializer
        Assertions.assertEquals(
                "names=[true]\n", PropertyConfig.getConfigResolver().dumpToString(new Subject()));
    }

    @Test
    void annotationsOfArrayElementsAreFound() throws NoSuchFieldException {
        // Java puts them on the field too; serializers look them up there
        Assertions.assertTrue(AnnotationAccessor.createFromField(Subject.class.getDeclaredField("ignored"))
                .hasAnnotation(Max.class));
    }

    static class Subject {

        @Ignore
        @Max(maxInt = 5)
        int[] ignored = {1};

        List<@Serializer(WritesIsEmpty.class) String> names = List.of("a");
    }

    /// Writes whether the annotations it gets are empty.
    @NullMarked
    static class WritesIsEmpty implements FieldTypeSerializer<String> {

        @Override
        public String deserialize(
                DataObject data, SerializationContext<String> context, AnnotationAccessor annotations) {
            return data.getAsString();
        }

        @Override
        public DataObject serialize(
                String value, SerializationContext<String> context, AnnotationAccessor annotations) {
            return new DataObject(annotations.isEmpty());
        }
    }
}
