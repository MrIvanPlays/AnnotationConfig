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
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRuleContext;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.Rule;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Checks a value against the [AnnotationRule]s that [AnnotationRules] holds, or a [Rule] names, for the
/// annotations of its field and of the element types of its type (`List<@Max(...) Integer>`, map keys and
/// values, nested types, wildcard bounds, arrays). Used for the fields of a config and its config
/// objects, the fields of custom data types and the components of records alike.
///
/// On an array field, `@Max(...) int[]` restricts the elements: Java puts such an annotation on the
/// field and on the element type `int`; an annotation Java puts on the field only is the array's. An
/// annotation is checked when a value is validated, not when the field is read: an invalid one on a
/// field that is never loaded does not break anything.
///
/// @hidden
@NullMarked
public final class FieldValidation {

    private static final System.Logger LOGGER = System.getLogger(FieldValidation.class.getName());

    // compiled once per expression and flag: element type annotations are new instances on every
    // walk, so they can't be the key
    private static final Map<String, Pattern> PATTERNS = new ConcurrentHashMap<>();

    /// What the messages of the built-in rules for a read value start with.
    private static final String READ_PREFIX = "deserialized ";

    private static final AtomicInteger RULES_VERSION = new AtomicInteger();

    // the instance of each class a @Rule names; a class that can't be created fails every time
    private static final ClassValue<AnnotationRule<?>> NAMED_RULES = new ClassValue<>() {
        @Override
        protected AnnotationRule<?> computeValue(Class<?> type) {
            return (AnnotationRule<?>) ClassInfo.newInstance(type);
        }
    };

    private FieldValidation() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Checks a value of the field `info` that is read as no value (`null`: an empty number, a
    /// serializer returning `null`), which `@RejectNull` and the `FAIL` null read handler reject. An
    /// option missing from the file is not read, so it is never checked here.
    ///
    /// @return whether the field is set to `null`: with `SET_NULL`; else it keeps its value
    /// @throws IllegalArgumentException if the field has `@RejectNull` or `option` is `FAIL`
    static boolean checkNullRead(FieldInfo info, NullReadHandleOption option) {
        if (info.rejectsNull()) {
            throw new IllegalArgumentException(info.genericType().getTypeName() + " " + info.key()
                    + " ; read as no value, which @RejectNull rejects");
        }
        if (option == NullReadHandleOption.FAIL) {
            throw new IllegalArgumentException(info.genericType().getTypeName() + " " + info.key()
                    + " ; read as no value, which the FAIL null read handler rejects");
        }
        return option == NullReadHandleOption.SET_NULL;
    }

    /// The rules of the built-in validation annotations, for [AnnotationRules] to hold from the start.
    public static Map<Class<? extends Annotation>, AnnotationRule<? extends Annotation>> builtInRules() {
        Map<Class<? extends Annotation>, AnnotationRule<? extends Annotation>> rules = new LinkedHashMap<>();
        for (BuiltInRule rule : BuiltInRule.values()) {
            rules.put(rule.annotationType, rule);
        }
        return rules;
    }

    /// The rule of `annotation`: the one registered in [AnnotationRules], else the one the [Rule] on its
    /// declaration names, else `null`.
    ///
    /// @throws IllegalArgumentException if the rule its [Rule] names can't be created
    @SuppressWarnings("unchecked") // a rule takes the annotation it is registered for or named on
    static @Nullable AnnotationRule<Annotation> ruleOf(Annotation annotation) {
        Class<Annotation> type = (Class<Annotation>) annotation.annotationType();
        AnnotationRule<Annotation> registered =
                AnnotationRules.INSTANCE.ruleFor(type).orElse(null);
        if (registered != null) {
            return registered;
        }
        Rule named = type.getDeclaredAnnotation(Rule.class);
        if (named == null) {
            return null;
        }
        try {
            return (AnnotationRule<Annotation>) NAMED_RULES.get(named.value());
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException(
                    "Annotation " + type.getName() + ": @Rule(" + named.value().getName() + ".class): "
                            + e.getMessage(),
                    e);
        }
    }

    /// Called by [AnnotationRules] after a rule was registered or unregistered.
    public static void rulesChanged() {
        RULES_VERSION.incrementAndGet();
    }

    /// The version of the registered rules, which [#rulesChanged()] changes.
    static int rulesVersion() {
        return RULES_VERSION.get();
    }

    /// Validates `value`, read for `field` from `key`.
    ///
    /// @return `false` if a rule asked to keep the default: the value is not set, and the field keeps
    ///   its value
    /// @throws IllegalArgumentException if the value breaks a rule, or an annotation is invalid
    static boolean validate(FieldInfo field, String key, @Nullable Object value, Settings settings) {
        Node root = field.checks();
        return !root.any || value(root, value, new Where(field, key, false), settings);
    }

    /// Checks the Java value before it is written. A dump has no other value to fall back to.
    static void validateForDump(FieldInfo field, String key, Object value, Settings settings) {
        Node root = field.checks();
        if (root.any) {
            value(root, value, new Where(field, key, true), settings);
        }
    }

    /// Whether `field` or one of its element types has a rule.
    ///
    /// @throws IllegalArgumentException if a rule a [Rule] names can't be created
    static boolean hasRules(FieldInfo field) {
        return field.checks().any;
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

    /// A type and its element types, at any depth, with the rules of the annotations on them, as
    /// [AnnotationRules] held them at [#version]. [FieldInfo] builds the tree of its field again when
    /// the version changed.
    static final class Node {
        final int version;
        private final AnnotatedType type;

        /// The built-in rules first, in their order, then the others in the order of their annotations.
        private final Check[] checks;

        /// The element types of an array, a parameterised type or a wildcard's bounds.
        private final Node[] children;

        /// Whether an element type has a rule, at any depth.
        private final boolean below;

        /// Whether the type or an element type has a rule, at any depth.
        private final boolean any;

        private Node(int version, AnnotatedType type, List<Annotation> annotations) {
            this.version = version;
            this.type = type;
            List<Check> checks = new ArrayList<>();
            for (Annotation annotation : annotations) {
                AnnotationRule<Annotation> rule = ruleOf(annotation);
                if (rule != null) {
                    checks.add(new Check(rule, annotation, type));
                }
            }
            checks.sort(Comparator.comparingInt(check -> BuiltInRule.order(check.rule)));
            this.checks = checks.toArray(new Check[0]);
            AnnotatedType[] elements = type instanceof AnnotatedWildcardType wildcard
                    ? new AnnotatedType[] {TypeUtils.bound(wildcard)}
                    : TypeUtils.elementTypes(type);
            this.children = new Node[elements.length];
            boolean below = false;
            for (int index = 0; index < elements.length; index++) {
                this.children[index] =
                        new Node(version, elements[index], Arrays.asList(elements[index].getAnnotations()));
                below |= this.children[index].any;
            }
            this.below = below;
            this.any = below || this.checks.length > 0;
        }

        /// The tree of `field`'s type, with the rules registered at `version`, [#rulesVersion()] read
        /// before.
        static Node of(Field field, int version) {
            return new Node(version, field.getAnnotatedType(), TypeUtils.fieldAnnotations(field));
        }
    }

    /// An annotation where it is, with its rule. A built-in rule caches what it computes from the
    /// annotation here, on first use.
    static final class Check {
        private final AnnotationRule<?> rule;
        private final Annotation annotation;
        private final AnnotatedType type;
        private volatile @Nullable Object prepared;

        Check(AnnotationRule<?> rule, Annotation annotation, AnnotatedType type) {
            this.rule = rule;
            this.annotation = annotation;
            this.type = type;
        }

        Annotation annotation() {
            return this.annotation;
        }

        /// The type the annotation is on.
        AnnotatedType type() {
            return this.type;
        }

        /// What the built-in rule computes from the annotation, computed on first use.
        ///
        /// @throws IllegalArgumentException if the annotation is invalid
        Object prepared() {
            Object prepared = this.prepared;
            if (prepared == null) {
                prepared = ((BuiltInRule) this.rule).prepare(this.annotation);
                // two threads may both compute it; the results are equal
                this.prepared = prepared;
            }
            return prepared;
        }

        /// Checks `value`, which `where` names.
        ///
        /// @return `false` if the rule asked to keep the default
        /// @throws IllegalArgumentException if the value is invalid, or the annotation is
        @SuppressWarnings("unchecked")
        private boolean run(Object value, Where where, Settings settings) {
            if (this.rule instanceof BuiltInRule builtIn) {
                String failure;
                try {
                    failure = builtIn.test(this, value);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(where + " ; " + e.getMessage(), e.getCause());
                }
                if (failure != null) {
                    throw new IllegalArgumentException(where + " ; " + (where.writing ? forDump(failure) : failure));
                }
                return true;
            }
            FieldInfo field = where.field;
            ValidationResult result = ((AnnotationRule<Annotation>) this.rule)
                    .check(AnnotationRuleContext.of(
                            field.name(), where.path(), this.annotation, this.type, settings, value, field.accessor()));
            return switch (result.enumValue()) {
                case SUCCESS -> true;
                case FAIL_WITH_MESSAGE -> throw new IllegalArgumentException(where + " ; " + result.invalidMessage());
                case USE_DEFAULT -> {
                    if (where.writing) {
                        throw new IllegalArgumentException(where + " ; @"
                                + this.annotation.annotationType().getSimpleName()
                                + " rejected the value to write");
                    }
                    LOGGER.log(
                            System.Logger.Level.WARNING,
                            "{0} ; @{1} rejected the value read, the option keeps its default value",
                            where,
                            this.annotation.annotationType().getSimpleName());
                    yield false;
                }
            };
        }
    }

    /// The message of a built-in rule for a value that is written: it was not deserialized.
    private static String forDump(String failure) {
        return failure.startsWith(READ_PREFIX) ? failure.substring(READ_PREFIX.length()) : failure;
    }

    /// Where a value is, turned into text only when a check needs it: the field's value
    /// (`java.lang.Integer port`) or an element of the value of `parent` (`[3]`, ` key 'a'`, `.a`).
    /// One per container being walked, changed for each of its elements, so a check must not keep it.
    private static final class Where {
        private final @Nullable Where parent;
        private final FieldInfo field;
        private final String key;
        private final boolean writing;
        private int index;
        private @Nullable Object entryKey;
        private int kind;

        Where(FieldInfo field, String key, boolean writing) {
            this.writing = writing;
            this.parent = null;
            this.field = field;
            this.key = key;
        }

        Where(Where parent) {
            this.parent = parent;
            this.field = parent.field;
            this.key = parent.key;
            this.writing = parent.writing;
        }

        private String suffix() {
            return switch (this.kind) {
                case 1 -> " key '" + this.entryKey + "'";
                case 2 -> "." + this.entryKey;
                default -> "[" + this.index + "]";
            };
        }

        /// The path from the option's key: `ports[3]`, `limits key 'a'`, `limits.a`.
        String path() {
            return this.parent == null ? this.key : this.parent.path() + this.suffix();
        }

        @Override
        public String toString() {
            return this.parent == null
                    ? this.field.genericType().getTypeName() + " " + this.key
                    : this.parent + this.suffix();
        }
    }

    /// Checks `value`, of `node`'s type, and its elements, at any depth. `null` is skipped.
    ///
    /// @return `false` if a rule asked to keep the default
    private static boolean value(Node node, @Nullable Object value, Where where, Settings settings) {
        if (value == null) {
            return true;
        }
        for (Check check : node.checks) {
            if (!check.run(value, where, settings)) {
                return false;
            }
        }
        if (!node.below) {
            return true;
        }
        Node[] children = node.children;
        if (node.type instanceof AnnotatedWildcardType) {
            // List<? extends @Max(...) Integer>, List<? super @Max(...) Integer>: the annotation is on
            // the wildcard's bound
            return value(children[0], value, where, settings);
        }
        Where element = new Where(where);
        if (node.type instanceof AnnotatedArrayType && value.getClass().isArray()) {
            return array(children[0], value, element, settings);
        }
        if (value instanceof Collection<?> collection && children.length == 1) {
            return collection(children[0], collection, element, settings);
        }
        return !(value instanceof Map<?, ?> map)
                || children.length != 2
                || map(children[0], children[1], map, element, settings);
    }

    private static boolean array(Node node, Object array, Where element, Settings settings) {
        for (int length = Array.getLength(array); element.index < length; element.index++) {
            if (!value(node, Array.get(array, element.index), element, settings)) {
                return false;
            }
        }
        return true;
    }

    private static boolean collection(Node node, Collection<?> collection, Where element, Settings settings) {
        for (Object item : collection) {
            if (!value(node, item, element, settings)) {
                return false;
            }
            element.index++;
        }
        return true;
    }

    private static boolean map(Node keys, Node values, Map<?, ?> map, Where element, Settings settings) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            element.entryKey = entry.getKey();
            element.kind = 1;
            if (keys.any && !value(keys, entry.getKey(), element, settings)) {
                return false;
            }
            element.kind = 2;
            if (values.any && !value(values, entry.getValue(), element, settings)) {
                return false;
            }
        }
        return true;
    }
}
