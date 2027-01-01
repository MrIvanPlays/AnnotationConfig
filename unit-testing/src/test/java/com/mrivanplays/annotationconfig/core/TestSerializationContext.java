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

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestSerializationContext {

    @Test
    void ofFieldReadsTheValueWhenItIsAskedFor() throws NoSuchFieldException {
        Subject subject = new Subject();
        SerializationContext<String> context = SerializationContext.ofField(valueField(), subject);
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
    void ofFieldOfAnInaccessibleFieldFailsWhenTheValueIsRead() throws NoSuchFieldException {
        Field field = Subject.class.getDeclaredField("value");
        SerializationContext<String> context = SerializationContext.ofField(field, new Subject());
        IllegalStateException e = Assertions.assertThrowsExactly(IllegalStateException.class, context::getDefaultValue);
        Assertions.assertEquals("Field 'value' of " + Subject.class.getName() + " is not accessible", e.getMessage());
    }

    @Test
    void fromFieldReadsTheValueRightAway() throws ReflectiveOperationException {
        Subject subject = new Subject();
        SerializationContext<String> context = SerializationContext.fromField(valueField(), subject);
        subject.value = "changed";
        Assertions.assertEquals(Optional.of("default"), context.getDefaultValue());
        Assertions.assertTrue(context.originatesFromField());
    }

    private static Field valueField() throws NoSuchFieldException {
        Field field = Subject.class.getDeclaredField("value");
        field.setAccessible(true);
        return field;
    }

    // a private field, so it is inaccessible to the library until setAccessible
    private static final class Subject {

        private String value = "default";
    }
}
