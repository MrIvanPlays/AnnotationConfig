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
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationValidator;
import com.mrivanplays.annotationconfig.core.annotations.custom.CustomAnnotationRegistry;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResponse;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Checks a read value against the `@Min`, `@Max`, `@OneOf` and `@Matches` annotations and the
/// validators of the custom annotations of its field. Used for the fields of a config and its
/// config objects, the fields of custom data types and the components of records alike.
///
/// The built-in annotations can also be put on the element types of the field's type
/// (`List<@Max(...) Integer>`, `Map<@OneOf(...) String, Integer>`, nested types, wildcard bounds and
/// arrays). On an array field, `@Max(...) int[]` restricts the elements: Java puts such an
/// annotation on the field and on the element type `int`, not on the array type. An annotation is
/// checked when a value is validated, not when the field is read: an invalid one on a field that is
/// never loaded breaks nothing.
///
/// @hidden
@NullMarked
public final class FieldValidation {

    // compiled once per expression and flag: element type annotations are new instances on every
    // walk, so they can't be the key
    private static final Map<String, Pattern> PATTERNS = new ConcurrentHashMap<>();

    private FieldValidation() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Validates `value`, read for `field` from `key`.
    ///
    /// @return `false` if a custom validator failed silently: the value is not set, and the field
    ///   keeps its value
    /// @throws IllegalArgumentException if the value is out of the bounds of `@Min` or `Max`, or not
    ///   one of the values of `@OneOf`, or doesn't match `@Matches`
    /// @throws RuntimeException wrapping the error a custom validator reported
    public static boolean validate(FieldInfo field, String key, @Nullable Object value, Settings settings) {
        if (value != null && !field.rules().isEmpty()) {
            Object where = field.genericType().getTypeName() + " " + key;
            for (Rule rule : field.rules()) {
                rule.validate(field, where, value);
            }
        }
        CustomAnnotationRegistry registry = CustomAnnotationRegistry.INSTANCE;
        if (registry.isEmpty()) {
            return true;
        }
        for (Annotation annotation : field.annotations()) {
            Class<? extends Annotation> type = annotation.annotationType();
            if (AnnotationType.match(type).isPresent()) {
                // do not handle any validation of our own annotations even if someone registered a
                // validator for them.
                continue;
            }
            Optional<AnnotationValidator<? extends Annotation>> validator = registry.getValidator(type);
            if (validator.isEmpty()) {
                continue;
            }
            ValidationResponse response =
                    forAnnotation(validator.get()).validate(annotation, value, settings, field.field());
            if (response.throwError() != null) {
                throw new RuntimeException(response.throwError());
            }
            if (response.shouldFailSilently()) {
                return false;
            }
            Runnable onSuccess = response.onSuccess();
            if (onSuccess != null) {
                onSuccess.run();
            }
        }
        return true;
    }

    /// `validator`, which the registry holds under the type of the annotation it is called with.
    @SuppressWarnings("unchecked")
    private static AnnotationValidator<Annotation> forAnnotation(AnnotationValidator<? extends Annotation> validator) {
        return (AnnotationValidator<Annotation>) validator;
    }

    /// The compiled expression of `matches`.
    ///
    /// @throws PatternSyntaxException if the expression is invalid
    static Pattern pattern(Matches matches) {
        String regex = matches.value();
        boolean ignoreCase = matches.ignoreCase();
        return PATTERNS.computeIfAbsent(
                (ignoreCase ? "i:" : "c:") + regex,
                _ -> ignoreCase
                        ? Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                        : Pattern.compile(regex));
    }

    /// A built-in annotation, checked on the field and on the element types of its type.
    enum Rule {
        BOUNDS {
            @Override
            boolean on(Node node) {
                return node.min != null || node.max != null;
            }

            @Override
            void check(Node node, Object value, Object where) {
                MinMaxValidator.check(node, where, value);
            }
        },
        ONE_OF {
            @Override
            boolean on(Node node) {
                return node.oneOf != null;
            }

            @Override
            void check(Node node, Object value, Object where) {
                OneOf oneOf = Objects.requireNonNull(node.oneOf);
                requireString(node, "OneOf", where, value);
                String[] allowed = node.allowed;
                if (allowed == null) {
                    allowed = oneOf.value();
                    node.allowed = allowed;
                }
                if (allowed.length == 0) {
                    throw new IllegalArgumentException(
                            where + " ; invalid @OneOf specified - it should list at least one value");
                }
                if (!(value instanceof String string)) {
                    // only possible from a broken custom serializer; setting it on the String field fails
                    return;
                }
                for (String candidate : allowed) {
                    if (oneOf.ignoreCase() ? candidate.equalsIgnoreCase(string) : candidate.equals(string)) {
                        return;
                    }
                }
                throw new IllegalArgumentException(where
                        + " ; deserialized value is not one of the allowed values "
                        + Arrays.toString(allowed)
                        + (oneOf.ignoreCase() ? " (ignoring case)" : "")
                        + " ; got: '"
                        + string
                        + "'");
            }
        },
        MATCHES {
            @Override
            boolean on(Node node) {
                return node.matches != null;
            }

            @Override
            void check(Node node, Object value, Object where) {
                Matches matches = Objects.requireNonNull(node.matches);
                requireString(node, "Matches", where, value);
                Pattern pattern;
                try {
                    pattern = node.pattern;
                    if (pattern == null) {
                        pattern = pattern(matches);
                        node.pattern = pattern;
                    }
                } catch (PatternSyntaxException e) {
                    throw new IllegalArgumentException(
                            where + " ; invalid @Matches regular expression: " + e.getMessage(), e);
                }
                if (!(value instanceof String string)) {
                    // only possible from a broken custom serializer; setting it on the String field fails
                    return;
                }
                if (pattern.matcher(string).matches()) {
                    return;
                }
                String expected = matches.message().isEmpty()
                        ? "does not match the regular expression '"
                                + matches.value()
                                + "'"
                                + (matches.ignoreCase() ? " (ignoring case)" : "")
                        : "does not match, expected " + matches.message();
                throw new IllegalArgumentException(
                        where + " ; deserialized value " + expected + " ; got: '" + string + "'");
            }
        };

        /// Whether the annotation is on `node`'s type.
        abstract boolean on(Node node);

        /// Checks `value`, of `node`'s type, which [#on] the annotation is; `where` names it, as text
        /// when it is turned into a string.
        abstract void check(Node node, Object value, Object where);

        /// Checks `value`, the value of `field` that `where` names, and its elements. On an array field
        /// the field's annotation is the elements' too, and checked with them.
        ///
        /// @throws IllegalArgumentException if a value is not valid, or an annotation is invalid
        void validate(FieldInfo field, Object where, Object value) {
            Node root = field.validationType();
            if (this.on(root) && !field.type().isArray()) {
                this.check(root, value, where);
            }
            forEachAnnotated(root, value, where, this);
        }

        /// Whether the annotation is on an element type of `node`, at any depth.
        boolean onElements(Node node) {
            for (Node child : node.children) {
                if (this.on(child) || this.onElements(child)) {
                    return true;
                }
            }
            return false;
        }

        /// Throws if `node`, whose type carries `@<name>`, is not `String`; `value` is its value and
        /// `where` names it.
        private static void requireString(Node node, String name, Object where, Object value) {
            if (node.type.getType() == String.class) {
                return;
            }
            String hint = value instanceof Collection<?> || value instanceof Map<?, ?>
                    ? " ; to restrict the elements, put it on the element type, e.g. List<@" + name + "(...) String>"
                    : "";
            throw new IllegalArgumentException(
                    where + " ; @" + name + " annotation placed on invalid field type, it needs a String" + hint);
        }
    }

    /// A type and its element types, at any depth, with the annotations a [Rule] checks on them.
    /// [FieldInfo] builds the tree once per field, with the field's own annotations at its root; the
    /// rules cache what they compute from an annotation (bounds, allowed values, the compiled
    /// expression) in its node on first use, so an invalid annotation still fails only when a value
    /// is validated.
    static final class Node {
        final AnnotatedType type;

        /// The element types of an array, a parameterized type or a wildcard's bounds.
        final Node[] children;

        final @Nullable Min min;
        final @Nullable Max max;
        final @Nullable OneOf oneOf;
        final @Nullable Matches matches;
        volatile @Nullable Number minBound;
        volatile @Nullable Number maxBound;
        volatile String @Nullable [] allowed;
        volatile @Nullable Pattern pattern;

        /// @param annotations where the annotations are: the field for the root, else `type`
        Node(AnnotatedType type, AnnotatedElement annotations) {
            this.type = type;
            this.min = annotations.getAnnotation(Min.class);
            this.max = annotations.getAnnotation(Max.class);
            this.oneOf = annotations.getAnnotation(OneOf.class);
            this.matches = annotations.getAnnotation(Matches.class);
            AnnotatedType[] elements = switch (type) {
                case AnnotatedArrayType array -> new AnnotatedType[] {array.getAnnotatedGenericComponentType()};
                case AnnotatedParameterizedType parameterized -> parameterized.getAnnotatedActualTypeArguments();
                case AnnotatedWildcardType wildcard -> wildcard.getAnnotatedUpperBounds();
                default -> new AnnotatedType[0];
            };
            this.children = new Node[elements.length];
            for (int index = 0; index < elements.length; index++) {
                this.children[index] = new Node(elements[index], elements[index]);
            }
        }
    }

    /// The name of an element in an error message (`where[3]`, `where key 'a'`, `where.a`), turned
    /// into text only when a check fails. One per container being walked, changed for each of its
    /// elements, so a check must not keep it: it is only valid while the check runs.
    private static final class Path {
        private final Object parent;
        private int index;
        private @Nullable Object key;
        private int kind;

        Path(Object parent) {
            this.parent = parent;
        }

        @Override
        public String toString() {
            return switch (this.kind) {
                case 1 -> this.parent + " key '" + this.key + "'";
                case 2 -> this.parent + "." + this.key;
                default -> this.parent + "[" + this.index + "]";
            };
        }
    }

    /// Checks every element of `value`, whose type is `node`'s, at any depth, whose type `rule` is
    /// [Rule#on]. Null elements are skipped.
    private static void forEachAnnotated(Node node, Object value, Object where, Rule rule) {
        if (node.type instanceof AnnotatedArrayType && value.getClass().isArray()) {
            Path path = new Path(where);
            int length = Array.getLength(value);
            for (int index = 0; index < length; index++) {
                path.index = index;
                element(node.children[0], Array.get(value, index), path, rule);
            }
        } else if (node.type instanceof AnnotatedParameterizedType) {
            Node[] arguments = node.children;
            if (value instanceof Collection<?> collection && arguments.length == 1) {
                Path path = new Path(where);
                for (Object element : collection) {
                    element(arguments[0], element, path, rule);
                    path.index++;
                }
            } else if (value instanceof Map<?, ?> map && arguments.length == 2) {
                Path path = new Path(where);
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    path.key = entry.getKey();
                    path.kind = 1;
                    element(arguments[0], entry.getKey(), path, rule);
                    path.kind = 2;
                    element(arguments[1], entry.getValue(), path, rule);
                }
            }
        }
    }

    private static void element(Node node, @Nullable Object element, Object where, Rule rule) {
        if (element == null) {
            return;
        }
        // List<? extends @Max(...) Integer>: the annotation is on the wildcard's bound
        Node checked = node;
        if (!rule.on(node) && node.type instanceof AnnotatedWildcardType && node.children.length > 0) {
            checked = node.children[0];
        }
        if (rule.on(checked)) {
            rule.check(checked, element, where);
        }
        forEachAnnotated(checked, element, where, rule);
    }
}
