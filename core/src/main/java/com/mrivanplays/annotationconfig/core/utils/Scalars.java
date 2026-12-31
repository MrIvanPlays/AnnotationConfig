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

package com.mrivanplays.annotationconfig.core.utils;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Reads scalars: text, booleans, characters and numbers, as AnnotationConfig reads them into the
/// fields of a config. Useful for a custom serializer that reads a part of its value itself.
///
/// [#read(Object,Class)] converts a value to a type. To convert many values to one type, find its
/// [Kind] once with [#kind(Class)] and pass that to [#read(Object,Kind)]. For a type known in advance,
/// call its reader, such as [#readInt(Object)].
///
/// The scalar types are `String`, the primitive types and their boxed types, `BigDecimal` and
/// `BigInteger`. Every format writes their values itself. Any other type, such as `UUID` or
/// `Duration`, needs a serializer.
///
/// @author Ivan Pekov
/// @since 3.2.0
@NullMarked
public final class Scalars {

    private static final Map<Class<?>, Kind> KINDS_BY_CLASS = new HashMap<>();

    // the kind of every class, computed once per class
    private static final ClassValue<Kind> KINDS = new ClassValue<>() {
        @Override
        protected Kind computeValue(Class<?> type) {
            Kind kind = KINDS_BY_CLASS.get(type);
            if (kind != null) {
                return kind;
            }
            for (Class<?> valueClass : KINDS_BY_CLASS.keySet()) {
                if (type.isAssignableFrom(valueClass)) {
                    return Kind.AS_READ;
                }
            }
            return Kind.NONE;
        }
    };

    // what wholePart returns for a value it can't convert directly
    private static final long NOT_WHOLE = Long.MIN_VALUE;

    // of a whole number with an exponent, the limit Gson has too
    private static final int MAX_DIGITS = 10_000;

    static {
        register(String.class, null, Kind.STRING);
        register(Byte.class, byte.class, Kind.BYTE);
        register(Short.class, short.class, Kind.SHORT);
        register(Integer.class, int.class, Kind.INT);
        register(Long.class, long.class, Kind.LONG);
        register(Float.class, float.class, Kind.FLOAT);
        register(Double.class, double.class, Kind.DOUBLE);
        register(Character.class, char.class, Kind.CHAR);
        register(Boolean.class, boolean.class, Kind.BOOLEAN);
        register(BigDecimal.class, null, Kind.BIG_DECIMAL);
        register(BigInteger.class, null, Kind.BIG_INTEGER);
    }

    private Scalars() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// The kind of `type`: its reader if it is a scalar type, [Kind#AS_READ] for a supertype of one,
    /// [Kind#NONE] for any other type.
    ///
    /// @param type the type
    /// @return it's kind
    public static Kind kind(Class<?> type) {
        return KINDS.get(type);
    }

    /// Whether a value of `type` can be a scalar: `type` is a scalar type, or a supertype of one, such
    /// as `Number`, `CharSequence`, `Comparable` or `Object`.
    ///
    /// @param type the type
    /// @return whether its values can be scalars
    public static boolean holdsScalars(Class<?> type) {
        return kind(type).scalar();
    }

    /// Converts `value`, as a config reader read it, to `type`, as a field of that type reads it:
    ///
    /// - Text is the value's text; an empty text stays one.
    /// - For a number or boolean, an empty text is no value, so it is `null`.
    /// - `true`, `yes` and `on`, in any case, are `true`; anything else is `false`.
    /// - A decimal read as a whole number is cut at its decimal point: `8080.9` is `8080`.
    /// - A character is a text of one character.
    /// - For a type that isn't a scalar type, `value` is returned as it is.
    ///
    /// @param value the value; `null` gives `null`
    /// @param type the type to convert it to
    /// @return the converted value, boxed for a primitive type; `null` for no value
    /// @throws IllegalArgumentException if `value` can't be converted, e.g. a text that is no number,
    ///   or a number out of the type's range (a [NumberFormatException])
    public static @Nullable Object read(@Nullable Object value, Class<?> type) {
        return read(value, kind(type));
    }

    /// Converts `value` by the reader of `kind`, as [#read(Object,Class)] converts it to a type of that
    /// kind; for [Kind#AS_READ] and [Kind#NONE], it is returned as it is.
    ///
    /// @param value the value; `null` gives `null`
    /// @param kind the kind of the type to convert it to
    /// @return the converted value; `null` for no value
    /// @throws IllegalArgumentException if `value` can't be converted
    public static @Nullable Object read(@Nullable Object value, Kind kind) {
        try {
            return convert(value, kind);
        } catch (NumberFormatException e) {
            throw notRead(value, kind, e);
        }
    }

    /// The exception for a `value` that is no number of `kind`: that of Java says `For input string: "abc"`, or
    /// nothing at all.
    private static NumberFormatException notRead(@Nullable Object value, Kind kind, NumberFormatException cause) {
        String expected = switch (kind) {
            case BYTE -> wholeNumber(Byte.MIN_VALUE, Byte.MAX_VALUE);
            case SHORT -> wholeNumber(Short.MIN_VALUE, Short.MAX_VALUE);
            case INT -> wholeNumber(Integer.MIN_VALUE, Integer.MAX_VALUE);
            case LONG -> wholeNumber(Long.MIN_VALUE, Long.MAX_VALUE);
            case BIG_INTEGER -> "a whole number";
            default -> "a number";
        };
        NumberFormatException failure = new NumberFormatException("expected " + expected + ", got '" + value + "'");
        failure.initCause(cause);
        return failure;
    }

    private static String wholeNumber(long min, long max) {
        return "a whole number from " + min + " to " + max;
    }

    private static @Nullable Object convert(@Nullable Object value, Kind kind) {
        return switch (kind) {
            case NONE, AS_READ -> value;
            case STRING -> readString(value);
            case BOOLEAN -> readBoolean(value);
            case CHAR -> readChar(value);
            case BYTE -> readByte(value);
            case SHORT -> readShort(value);
            case INT -> readInt(value);
            case LONG -> readLong(value);
            case FLOAT -> readFloat(value);
            case DOUBLE -> readDouble(value);
            case BIG_DECIMAL -> readBigDecimal(value);
            case BIG_INTEGER -> readBigInteger(value);
        };
    }

    // The readers are static methods that read picks with a switch: they were lambdas called through
    // one Function#apply, which has too many implementations for the JIT to inline, so every value
    // read paid for a virtual call.

    /// Registers `kind` for `type` and for its primitive type, if it has one.
    private static void register(Class<?> type, @Nullable Class<?> primitive, Kind kind) {
        KINDS_BY_CLASS.put(type, kind);
        if (primitive != null) {
            KINDS_BY_CLASS.put(primitive, kind);
        }
    }

    /// The text of a value; `null` for `null` and an empty text, which are no value.
    private static @Nullable String nonEmptyText(@Nullable Object value) {
        if (value == null) {
            // String.valueOf(null) is "null", which would then be parsed
            return null;
        }
        // .properties keeps the spaces at the end of a line
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /// Reads `value` as text. An empty text stays one.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    public static @Nullable String readString(@Nullable Object value) {
        // not nonEmptyText: that reads "" as no value, which suits numbers but makes an empty string
        // impossible to configure
        return value == null ? null : String.valueOf(value);
    }

    /// Reads `value` as a `boolean`. `true`, `yes` and `on`, in any case, are `true`; other text is `false`.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    public static @Nullable Boolean readBoolean(@Nullable Object value) {
        // YAML already reads yes and on as booleans, as YAML 1.1 does; this lets the other formats read them too
        if (value instanceof Boolean bool) {
            return bool;
        }
        String text = nonEmptyText(value);
        if (text == null) {
            return null;
        }
        return text.equalsIgnoreCase("true") || text.equalsIgnoreCase("yes") || text.equalsIgnoreCase("on");
    }

    /// Reads `value` as a `char`.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws IllegalArgumentException if its text is not one character
    public static @Nullable Character readChar(@Nullable Object value) {
        // text formats store chars as one character strings
        if (value == null) {
            return null;
        }
        if (value instanceof Character c) {
            return c;
        }
        String text = String.valueOf(value);
        if (text.length() != 1) {
            throw new IllegalArgumentException("Invalid input: expected a character, got the string: " + text);
        }
        return text.charAt(0);
    }

    /// Reads `value` as a `double`.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is no number
    public static @Nullable Double readDouble(@Nullable Object value) {
        // Gson and Jackson's TOML parser read decimals as BigDecimal. Its doubleValue() and
        // floatValue() are correctly rounded (since Java 21), so they give what parsing its text
        // gives, without building the text. Other numbers, e.g. a Float, still go through their text,
        // so that 3.11f is read as 3.11 and not as 3.109999895095825.
        if (value instanceof Double d) {
            return d;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.doubleValue();
        }
        String text = nonEmptyText(value);
        return text == null ? null : Double.parseDouble(text);
    }

    /// Reads `value` as a `float`.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is no number
    public static @Nullable Float readFloat(@Nullable Object value) {
        if (value instanceof Float f) {
            return f;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.floatValue();
        }
        String text = nonEmptyText(value);
        return text == null ? null : Float.parseFloat(text);
    }

    /// Reads `value` as a [BigDecimal].
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is no number
    public static @Nullable BigDecimal readBigDecimal(@Nullable Object value) {
        // parsed directly, going through double / long-lost precision and overflowed past 2^63
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        String text = nonEmptyText(value);
        return text == null ? null : new BigDecimal(text);
    }

    // The whole-number types: a value of the type is kept, a whole number or a BigDecimal whose
    // whole part fits a long is converted directly when it is in the type's range, and anything
    // else is cut at its decimal point as text and parsed, so a value out of range fails.

    /// Reads `value` as a `byte`. A decimal is cut at its decimal point.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is not a number, or out of range
    public static @Nullable Byte readByte(@Nullable Object value) {
        if (value instanceof Byte b) {
            return b;
        }
        long whole = wholePart(value);
        if (whole != NOT_WHOLE && whole == (byte) whole) {
            return (byte) whole;
        }
        String digits = wholeDigits(value);
        return digits == null ? null : Byte.parseByte(digits);
    }

    /// Reads `value` as a `short`. A decimal is cut at its decimal point.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is not a number, or out of range
    public static @Nullable Short readShort(@Nullable Object value) {
        if (value instanceof Short s) {
            return s;
        }
        long whole = wholePart(value);
        if (whole != NOT_WHOLE && whole == (short) whole) {
            return (short) whole;
        }
        String digits = wholeDigits(value);
        return digits == null ? null : Short.parseShort(digits);
    }

    /// Reads `value` as an `int`. A decimal is cut at its decimal point.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is not a number, or out of range
    public static @Nullable Integer readInt(@Nullable Object value) {
        if (value instanceof Integer i) {
            return i;
        }
        long whole = wholePart(value);
        if (whole != NOT_WHOLE && whole == (int) whole) {
            return (int) whole;
        }
        String digits = wholeDigits(value);
        return digits == null ? null : Integer.parseInt(digits);
    }

    /// Reads `value` as a `long`. A decimal is cut at its decimal point.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is not a number, or out of range
    public static @Nullable Long readLong(@Nullable Object value) {
        if (value instanceof Long l) {
            return l;
        }
        long whole = wholePart(value);
        if (whole != NOT_WHOLE) {
            return whole;
        }
        String digits = wholeDigits(value);
        return digits == null ? null : Long.parseLong(digits);
    }

    /// Reads `value` as a [BigInteger]. A decimal is cut at its decimal point.
    ///
    /// @param value the value
    /// @return the value read; `null` for no value
    /// @throws NumberFormatException if it is no number
    public static @Nullable BigInteger readBigInteger(@Nullable Object value) {
        if (value instanceof BigInteger integer) {
            return integer;
        }
        long whole = wholePart(value);
        if (whole != NOT_WHOLE) {
            return BigInteger.valueOf(whole);
        }
        String digits = wholeDigits(value);
        return digits == null ? null : new BigInteger(digits);
    }

    /// How many digits `number` has before its decimal point; 0 or less for one between -1 and 1. A `long`, as
    /// the scale can be any `int`.
    private static long digitsBeforePoint(BigDecimal number) {
        return (long) number.precision() - number.scale();
    }

    /// The text of `value` cut at its decimal point, for a whole-number type to parse; `null` for
    /// no value.
    private static @Nullable String wholeDigits(@Nullable Object value) {
        String text = nonEmptyText(value);
        if (text == null) {
            return null;
        }
        // a whole number can arrive in decimal form, e.g. "5.0" from a double, or with an exponent
        // ("2.0E9"), which double uses from 10^7 on; cutting that at the '.' gave 2
        if (text.indexOf('e') != -1 || text.indexOf('E') != -1) {
            BigDecimal number = new BigDecimal(text);
            long digits = digitsBeforePoint(number);
            if (digits <= 0 || number.signum() == 0) {
                return "0";
            }
            // writing the digits of 1e1000000000 out would take all the memory
            if (digits > MAX_DIGITS) {
                throw new NumberFormatException("Too large");
            }
            return number.toBigInteger().toString();
        }
        int dot = text.indexOf('.');
        if (dot == -1) {
            return text;
        }
        for (int i = dot + 1; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
                // not a decimal, such as an IP address
                throw new NumberFormatException("Not a number");
            }
        }
        return text.substring(0, dot);
    }

    /// `value` cut at its decimal point, as its text is cut, if it is a whole number (`Integer`,
    /// `Long`, `Short`, `Byte`, `BigInteger`) or a `BigDecimal` whose whole part fits a `long`;
    /// [#NOT_WHOLE] otherwise, also for `null` and for `Long.MIN_VALUE` itself, which then goes
    /// through its text. Doubles and floats are left to their text: the shortest text of a large
    /// double is not its exact value (`1.2345678901234567E18` is read as `1234567890123456700`).
    private static long wholePart(@Nullable Object value) {
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return ((Number) value).longValue();
        }
        if (value instanceof BigInteger integer) {
            return integer.bitLength() < Long.SIZE ? integer.longValue() : NOT_WHOLE;
        }
        if (value instanceof BigDecimal decimal) {
            if (digitsBeforePoint(decimal) <= 0) {
                // setScale would write the zeros of 1e-1000000000 out
                return 0;
            }
            // towards zero, as cutting the text at the '.' does ("-8080.9" is -8080)
            BigDecimal whole = decimal.scale() > 0 ? decimal.setScale(0, RoundingMode.DOWN) : decimal;
            // at most 18 digits before the point always fit a long
            return digitsBeforePoint(whole) <= 18 ? whole.longValue() : NOT_WHOLE;
        }
        return NOT_WHOLE;
    }

    /// What a class is for reading scalars: a scalar type with its reader, a supertype of one
    /// ([#AS_READ]), which gets the value as read, or neither ([#NONE]). A primitive type and its boxed
    /// type are of the same kind.
    ///
    /// @since 3.2.0
    public enum Kind {
        /// No scalar type, nor a supertype of one.
        NONE,
        /// A supertype of a scalar type, such as `Number` or `Object`.
        AS_READ,
        /// `String`.
        STRING,
        /// `boolean`.
        BOOLEAN,
        /// `char`.
        CHAR,
        /// `byte`.
        BYTE,
        /// `short`.
        SHORT,
        /// `int`.
        INT,
        /// `long`.
        LONG,
        /// `float`.
        FLOAT,
        /// `double`.
        DOUBLE,
        /// `BigDecimal`.
        BIG_DECIMAL,
        /// `BigInteger`.
        BIG_INTEGER;

        /// Whether a class of this kind is a scalar type, or a supertype of one.
        ///
        /// @return whether its values can be scalars
        public boolean scalar() {
            return this != NONE;
        }

        /// Whether a value read for a class of this kind is converted, not kept as read: the class is a
        /// scalar type.
        ///
        /// @return whether its values are converted
        public boolean converts() {
            return this != NONE && this != AS_READ;
        }
    }
}
