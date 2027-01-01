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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.Scalars;
import com.mrivanplays.annotationconfig.core.utils.TypeToken;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// Config fields and the fields of data types read a scalar without the default serializer's
/// `deserialize` (`DefaultSerializer#readScalar`). It must give what `deserialize` gives.
class TestScalarFields {

    private static final List<Class<?>> TYPES = List.of(
            String.class,
            boolean.class,
            Boolean.class,
            char.class,
            Character.class,
            byte.class,
            Byte.class,
            short.class,
            Short.class,
            int.class,
            Integer.class,
            long.class,
            Long.class,
            float.class,
            Float.class,
            double.class,
            Double.class,
            BigDecimal.class,
            BigInteger.class,
            Object.class,
            Number.class,
            CharSequence.class,
            Comparable.class,
            Color.class,
            List.class,
            Map.class,
            DataObject.class);

    private static final List<@Nullable Object> VALUES = Arrays.asList(
            null,
            "",
            "5",
            "-8080.9",
            "2.0E9",
            "yes",
            "x",
            "RED",
            "99999999999999999999",
            5,
            -5L,
            (short) 3,
            (byte) 1,
            3.11f,
            1.5d,
            new BigDecimal("7.9"),
            new BigDecimal("1e30"),
            new BigInteger("123456789012345678901234"),
            BigInteger.TEN,
            'c',
            true,
            List.of(1, 2),
            Map.of("a", 1));

    @Test
    void scalarsReadAsDeserializeReadsThem() {
        Settings settings = ACDefaultSettings.getDefault();
        List<String> mismatches = new ArrayList<>();
        for (Class<?> type : TYPES) {
            for (Object value : VALUES) {
                Outcome shortcut = outcome(() -> DefaultSerializer.readScalar(value, Scalars.kind(type), settings));
                if (shortcut.value() == DefaultSerializer.NOT_SCALAR) {
                    continue;
                }
                Outcome expected = outcome(() -> deserialize(value, type));
                if (!shortcut.equals(expected)) {
                    mismatches.add(type.getSimpleName() + " <- " + value + ": " + shortcut + " / " + expected);
                }
            }
        }
        Assertions.assertEquals(List.of(), mismatches);
    }

    @Test
    void theDefaultSerializerUsesTheParserOfItsContext() {
        Settings settings = new Settings().put(ACDefaultSettings.STRING_TO_BOOLEAN_PARSER, "enabled"::equals);
        Assertions.assertEquals(
                Boolean.TRUE,
                DefaultSerializer.INSTANCE.deserialize(
                        new DataObject("enabled", true),
                        SerializationContext.of(Boolean.class, Boolean.class, this, settings),
                        AnnotationAccessor.EMPTY));
    }

    @Test
    void elementsAreReadAsDeserializeReadsThem() {
        Assertions.assertEquals(
                List.of("[a, b]", "1", "true", "c"),
                elements(new TypeToken<List<String>>() {}, List.of("a", "b"), 1, true, 'c'));
        Assertions.assertEquals(
                List.of(1L, 2L, 3L), elements(new TypeToken<List<Long>>() {}, 1, "2", new BigDecimal("3.9")));
        Assertions.assertEquals(List.of(List.of(1), "a"), elements(new TypeToken<List<Object>>() {}, List.of(1), "a"));
    }

    @Test
    void mapValuesAreReadAsElementsAre() {
        Map<String, Object> raw = Map.of("list", List.of(1, 2), "number", 3);
        Assertions.assertEquals(
                Map.of("list", "[1, 2]", "number", "3"),
                DefaultSerializer.INSTANCE.deserialize(
                        new DataObject(raw, true),
                        SerializationContext.of(Map.class, new TypeToken<Map<String, String>>() {}.getType(), null),
                        AnnotationAccessor.EMPTY));
    }

    /// The elements read from `raw` for a list of `type`.
    private static @Nullable Object elements(TypeToken<?> type, Object... raw) {
        return DefaultSerializer.INSTANCE.deserialize(
                new DataObject(List.of(raw), true),
                SerializationContext.of(List.class, type.getType(), null),
                AnnotationAccessor.EMPTY);
    }

    @Test
    void otherValuesAreLeftToDeserialize() {
        Settings settings = ACDefaultSettings.getDefault();
        for (Class<?> type : List.of(Color.class, List.class, Map.class, DataObject.class)) {
            Assertions.assertSame(
                    DefaultSerializer.NOT_SCALAR, DefaultSerializer.readScalar("RED", Scalars.kind(type), settings));
        }
        for (Class<?> type : List.of(Object.class, String.class, int.class)) {
            Assertions.assertSame(
                    DefaultSerializer.NOT_SCALAR,
                    DefaultSerializer.readScalar(Map.of("a", 1), Scalars.kind(type), settings));
        }
    }

    private static @Nullable Object deserialize(@Nullable Object value, Class<?> type) {
        return SerializerRegistry.INSTANCE
                .getDefaultSerializer()
                .deserialize(
                        new DataObject(value, true),
                        SerializationContext.of(type, type, null),
                        AnnotationAccessor.EMPTY);
    }

    private static Outcome outcome(Read read) {
        try {
            return new Outcome(read.get(), null);
        } catch (RuntimeException e) {
            return new Outcome(null, e.getClass().getName() + ": " + e.getMessage());
        }
    }

    // <editor-fold desc="Scalars: subjects">
    private enum Color {
        RED
    }

    private interface Read {
        @Nullable
        Object get();
    }

    /// A value or a failure; values are compared by their class too (an `Integer` is no `Long`).
    private record Outcome(@Nullable Object value, @Nullable String failure) {

        @Override
        public boolean equals(Object other) {
            return other instanceof Outcome(Object otherValue, String otherFailure)
                    && Objects.equals(value, otherValue)
                    && (value == null || value.getClass() == otherValue.getClass())
                    && Objects.equals(failure, otherFailure);
        }

        @Override
        public int hashCode() {
            return Objects.hash(value, failure);
        }
    }
    // </editor-fold>
}
