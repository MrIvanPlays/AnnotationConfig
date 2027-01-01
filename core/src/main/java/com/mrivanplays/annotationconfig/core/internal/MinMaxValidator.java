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

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Collection;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Checks a deserialized value against `@Min` and `@Max`, for [BuiltInRule]. Numbers are checked
/// by value, strings by their length, collections, maps and arrays by their number of elements.
///
/// @hidden
@NullMarked
final class MinMaxValidator {

    private MinMaxValidator() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Checks one value, a number, a string, a collection, a map or an array, against the bound of a
    /// `@Min` (`min`) or `@Max`.
    ///
    /// @param check the annotation where it is, whose bound is computed only once the value has a type
    ///   it can bound
    /// @return why the value is invalid; `null` if it is valid
    /// @throws IllegalArgumentException if the annotation is invalid
    static @Nullable String check(Object value, boolean min, FieldValidation.Check check) {
        Number compared;
        String subject;
        if (value instanceof Number number) {
            compared = number;
            subject = "value";
        } else if (value instanceof String string) {
            // in characters, as JSON Schema's minLength and maxLength count them: a character outside
            // the Basic Multilingual Plane, such as an emoji, is one, not two
            compared = string.codePointCount(0, string.length());
            subject = "String's length";
        } else if (value instanceof Collection<?> col) {
            compared = col.size();
            subject = "Collection's size";
        } else if (value instanceof Map<?, ?> map) {
            compared = map.size();
            subject = "Map's size";
        } else if (value.getClass().isArray()) {
            compared = Array.getLength(value);
            subject = "Array's length";
        } else {
            return BuiltInRule.misplaced(min ? "Min" : "Max", "", value, "Integer");
        }
        if ((compared instanceof Double d && d.isNaN()) || (compared instanceof Float f && f.isNaN())) {
            // NaN is in no range; Double.compare puts it above every number, so it passed any @Min
            return "deserialized value is not a number (NaN)";
        }
        Number limit = (Number) check.prepared();
        int comparison = compare(compared, limit);
        if (min ? comparison >= 0 : comparison <= 0) {
            return null;
        }
        return "deserialized "
                + subject
                + (min ? " is under the minimum allowed (" : " is above the maximum allowed (")
                + limit
                + ") ; got: "
                + compared;
    }

    /// Compares two numbers by their exact value, whatever their types.
    private static int compare(Number a, Number b) {
        if (isNonFinite(a) || isNonFinite(b)) {
            // BigDecimal has no NaN or infinity; Double.compare orders them consistently
            return Double.compare(a.doubleValue(), b.doubleValue());
        }
        return toBigDecimal(a).compareTo(toBigDecimal(b));
    }

    private static boolean isNonFinite(Number number) {
        return (number instanceof Double d && !Double.isFinite(d)) || (number instanceof Float f && !Float.isFinite(f));
    }

    private static BigDecimal toBigDecimal(Number number) {
        if (number instanceof BigDecimal decimal) {
            return decimal;
        }
        if (number instanceof BigInteger integer) {
            return new BigDecimal(integer);
        }
        if (number instanceof Byte || number instanceof Short || number instanceof Integer || number instanceof Long) {
            return BigDecimal.valueOf(number.longValue());
        }
        if (number instanceof Float f) {
            // the float's shortest decimal form, so that @Min(minFloat = 0.1f) accepts 0.1 and not
            // only values from 0.100000001490116... on
            return new BigDecimal(Float.toString(f));
        }
        if (number instanceof Double d) {
            return BigDecimal.valueOf(d);
        }
        // other Number implementations, such as AtomicLong
        try {
            return new BigDecimal(number.toString());
        } catch (NumberFormatException e) {
            return BigDecimal.valueOf(number.doubleValue());
        }
    }
}
