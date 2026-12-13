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

import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestSerializationContext {

    @Test
    void aContextWithADefaultValueAndNoConfigKeepsIt() {
        SerializationContext<String> context = SerializationContext.of("x", String.class, String.class, null);
        Assertions.assertEquals(Optional.of("x"), context.getDefaultValue());
        Assertions.assertFalse(context.originatesFromField());
    }

    @Test
    void ofFieldReadsTheValueWhenItIsAskedFor() throws NoSuchFieldException {
        Subject subject = new Subject();
        SerializationContext<String> context = SerializationContext.ofField(field("value"), subject);
        subject.value = "changed";
        Assertions.assertEquals(Optional.of("changed"), context.getDefaultValue());
        // read once, then kept
        subject.value = "again";
        Assertions.assertEquals(Optional.of("changed"), context.getDefaultValue());
        Assertions.assertTrue(context.originatesFromField());
        Assertions.assertEquals(Optional.of("value"), context.getName());
        Assertions.assertEquals(String.class, context.getClassType());
    }

    @Test
    void ofFieldOfANullFieldHasNoDefaultValue() throws NoSuchFieldException {
        Subject subject = new Subject();
        subject.value = null;
        SerializationContext<String> context = SerializationContext.ofField(field("value"), subject);
        Assertions.assertEquals(Optional.empty(), context.getDefaultValue());
        Assertions.assertTrue(context.originatesFromField());
    }

    @Test
    void ofFieldWithoutAConfigHasNoDefaultValue() throws NoSuchFieldException {
        SerializationContext<String> context = SerializationContext.ofField(field("value"), null);
        Assertions.assertEquals(Optional.empty(), context.getDefaultValue());
        Assertions.assertTrue(context.originatesFromField());
    }

    @Test
    void ofFieldOfAnInaccessibleFieldFailsWhenTheValueIsRead() throws NoSuchFieldException {
        Field field = Subject.class.getDeclaredField("value");
        SerializationContext<String> context = SerializationContext.ofField(field, new Subject());
        IllegalStateException e = Assertions.assertThrowsExactly(IllegalStateException.class, context::getDefaultValue);
        Assertions.assertEquals("Field 'value' of " + Subject.class.getName() + " is not accessible", e.getMessage());
    }

    @Test
    void fromFieldReadsTheValueRightAway() throws ReflectiveOperationException {
        Subject subject = new Subject();
        SerializationContext<String> context = SerializationContext.fromField(field("value"), subject);
        subject.value = "changed";
        Assertions.assertEquals(Optional.of("default"), context.getDefaultValue());
        Assertions.assertTrue(context.originatesFromField());
    }

    @Test
    void fromFieldOfAnInaccessibleFieldThrows() throws NoSuchFieldException {
        Field field = Subject.class.getDeclaredField("value");
        Assertions.assertThrowsExactly(
                IllegalAccessException.class, () -> SerializationContext.fromField(field, new Subject()));
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field field = Subject.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    // a private field, so it is inaccessible to the library until setAccessible
    private static final class Subject {

        private String value = "default";
    }
}
