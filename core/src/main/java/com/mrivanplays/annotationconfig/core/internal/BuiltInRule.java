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

import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRuleContext;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// The rules of the built-in validation annotations, in the order they are checked on one type.
///
/// Unlike other rules, they compute what they need from their annotation (a bound, the allowed
/// values, the compiled expression) once per place the annotation is, in its
/// [FieldValidation.Check], and return a message without the location, which [FieldValidation]
/// adds.
///
/// @hidden
@NullMarked
enum BuiltInRule implements AnnotationRule<Annotation> {
    MIN(Min.class) {
        @Override
        public void populateSchema(Annotation annotation, AnnotatedType type, Map<String, Object> schema) {
            bound(schema, type, true, annotation);
        }

        @Override
        Object prepare(Annotation annotation) {
            return AnnotationUtils.getBound((Min) annotation);
        }

        @Override
        @Nullable
        String test(FieldValidation.Check check, Object value) {
            return MinMaxValidator.check(value, true, check);
        }
    },
    MAX(Max.class) {
        @Override
        public void populateSchema(Annotation annotation, AnnotatedType type, Map<String, Object> schema) {
            bound(schema, type, false, annotation);
        }

        @Override
        Object prepare(Annotation annotation) {
            return AnnotationUtils.getBound((Max) annotation);
        }

        @Override
        @Nullable
        String test(FieldValidation.Check check, Object value) {
            return MinMaxValidator.check(value, false, check);
        }
    },
    ONE_OF(OneOf.class) {
        /// The allowed values, which only suggest when case is ignored. Without values loading fails,
        /// whatever the schema says.
        @Override
        public void populateSchema(Annotation annotation, AnnotatedType type, Map<String, Object> schema) {
            OneOf oneOf = (OneOf) annotation;
            if (type.getType() == String.class && oneOf.value().length > 0) {
                schema.put(oneOf.ignoreCase() ? "examples" : "enum", new ArrayList<Object>(List.of(oneOf.value())));
            }
        }

        @Override
        Object prepare(Annotation annotation) {
            String[] allowed = ((OneOf) annotation).value();
            if (allowed.length == 0) {
                throw new IllegalArgumentException("invalid @OneOf specified - it should list at least one value");
            }
            return allowed;
        }

        @Override
        @Nullable
        String test(FieldValidation.Check check, Object value) {
            String misplaced = requireString(check, "OneOf", value);
            if (misplaced != null || !(value instanceof String string)) {
                // a value that isn't a String is only possible from a broken custom serializer;
                // setting it on the String field fails
                return misplaced;
            }
            OneOf oneOf = (OneOf) check.annotation();
            String[] allowed = (String[]) check.prepared();
            for (String candidate : allowed) {
                if (oneOf.ignoreCase() ? candidate.equalsIgnoreCase(string) : candidate.equals(string)) {
                    return null;
                }
            }
            return "deserialized value is not one of the allowed values "
                    + Arrays.toString(allowed)
                    + (oneOf.ignoreCase() ? " (ignoring case)" : "")
                    + " ; got: '"
                    + string
                    + "'";
        }
    },
    MATCHES(Matches.class) {
        /// The expression, anchored, as JSON Schema's `pattern` matches anywhere in the value. Left out
        /// with `ignoreCase`, which JavaScript's expressions can't say inside them, and for an invalid
        /// expression, which fails loading whatever the schema says.
        @Override
        public void populateSchema(Annotation annotation, AnnotatedType type, Map<String, Object> schema) {
            Matches matches = (Matches) annotation;
            if (type.getType() != String.class || matches.ignoreCase()) {
                return;
            }
            try {
                FieldValidation.pattern(matches);
            } catch (PatternSyntaxException e) {
                return;
            }
            schema.put("pattern", "^(?:" + matches.value() + ")$");
        }

        @Override
        Object prepare(Annotation annotation) {
            try {
                return FieldValidation.pattern((Matches) annotation);
            } catch (PatternSyntaxException e) {
                throw new IllegalArgumentException("invalid @Matches regular expression: " + e.getMessage(), e);
            }
        }

        @Override
        @Nullable
        String test(FieldValidation.Check check, Object value) {
            String misplaced = requireString(check, "Matches", value);
            if (misplaced != null || !(value instanceof String string)) {
                return misplaced;
            }
            Matches matches = (Matches) check.annotation();
            if (((Pattern) check.prepared()).matcher(string).matches()) {
                return null;
            }
            String expected = matches.message().isEmpty()
                    ? "does not match the regular expression '"
                            + matches.value()
                            + "'"
                            + (matches.ignoreCase() ? " (ignoring case)" : "")
                    : "does not match, expected " + matches.message();
            return "deserialized value " + expected + " ; got: '" + string + "'";
        }
    };

    final Class<? extends Annotation> annotationType;

    BuiltInRule(Class<? extends Annotation> annotationType) {
        this.annotationType = annotationType;
    }

    /// Where `rule` is checked on one type: the built-in rules first, in their order, then the others.
    static int order(AnnotationRule<?> rule) {
        return rule instanceof BuiltInRule builtIn ? builtIn.ordinal() : Integer.MAX_VALUE;
    }

    /// What the rule computes once from `annotation`, cached in the [FieldValidation.Check].
    ///
    /// @throws IllegalArgumentException if the annotation is invalid, with a message that doesn't say
    ///   where it is
    abstract Object prepare(Annotation annotation);

    /// Checks `value`, of the type `check` is on.
    ///
    /// @return why the value is invalid, without where it is; `null` if it is valid
    /// @throws IllegalArgumentException if the annotation is invalid, see [#prepare]
    abstract @Nullable String test(FieldValidation.Check check, Object value);

    @Override
    public ValidationResult check(AnnotationRuleContext<Annotation> context) {
        String failure = this.test(
                new FieldValidation.Check(this, context.annotation(), context.annotatedType()), context.value());
        return failure == null ? ValidationResult.valid() : ValidationResult.invalid(failure);
    }

    /// Puts the bound of a `@Min` (`min`) or `@Max` into `schema`: of the number, of the length of a
    /// String, of the number of elements of a collection or array, or of the entries of a map.
    ///
    /// @throws IllegalArgumentException if the annotation is invalid
    private static void bound(Map<String, Object> schema, AnnotatedType type, boolean min, Annotation annotation) {
        Class<?> raw = TypeUtils.rawClass(type.getType());
        String counted;
        if (raw == String.class) {
            counted = "Length";
        } else if (Collection.class.isAssignableFrom(raw) || raw.isArray()) {
            counted = "Items";
        } else if (Map.class.isAssignableFrom(raw)) {
            counted = "Properties";
        } else if (SchemaGenerator.isNumber(raw)) {
            counted = null;
        } else {
            return;
        }
        Number bound = min ? AnnotationUtils.getBound((Min) annotation) : AnnotationUtils.getBound((Max) annotation);
        if (counted == null) {
            schema.put(min ? "minimum" : "maximum", bound);
        } else if (min) {
            long least = (long) Math.ceil(bound.doubleValue());
            if (least > 0) {
                schema.put("min" + counted, least);
            }
        } else {
            // a negative maximum accepts no value; JSON Schema doesn't allow one
            schema.put("max" + counted, Math.max(0, (long) Math.floor(bound.doubleValue())));
        }
    }

    /// Why `@<name>` on the type of `check` can't check `value`, if that type is not `String`.
    private static @Nullable String requireString(FieldValidation.Check check, String name, Object value) {
        return check.type().getType() == String.class ? null : misplaced(name, ", it needs a String", value, "String");
    }

    /// Why `@<name>` can't check `value`, which is not of a type it checks. A value with elements
    /// gets a hint to put the annotation on its element type, `elementType` in the example.
    ///
    /// @param requirement what the annotation needs, after the reason
    static String misplaced(String name, String requirement, Object value, String elementType) {
        String hint = value instanceof Collection<?>
                        || value instanceof Map<?, ?>
                        || value.getClass().isArray()
                ? " ; to check the elements, put it on the element type, e.g. List<@" + name + "(...) " + elementType
                        + ">"
                : "";
        return "@" + name + " annotation placed on invalid field type" + requirement + hint;
    }
}
