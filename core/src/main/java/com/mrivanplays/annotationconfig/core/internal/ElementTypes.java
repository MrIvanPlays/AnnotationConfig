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
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Array;
import java.util.Collection;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Walks the element types of a field's type next to its value, for annotations put on element
/// types (`List<@Max(...) Integer>`, `Map<@OneOf(...) String, Integer>`, nested types, wildcard
/// bounds and arrays).
///
/// @hidden
@NullMarked
final class ElementTypes {

    private ElementTypes() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// A type and its element types, at any depth, with the annotations a validator checks on them.
    /// [FieldInfo] builds the tree once per field; the validators cache what they compute from an
    /// annotation (bounds, allowed values, the compiled expression) in its node on first use, so an
    /// invalid annotation still fails only when a value is validated.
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

        Node(AnnotatedType type) {
            this.type = type;
            this.min = type.getAnnotation(Min.class);
            this.max = type.getAnnotation(Max.class);
            this.oneOf = type.getAnnotation(OneOf.class);
            this.matches = type.getAnnotation(Matches.class);
            AnnotatedType[] elements = switch (type) {
                case AnnotatedArrayType array -> new AnnotatedType[] {array.getAnnotatedGenericComponentType()};
                case AnnotatedParameterizedType parameterized -> parameterized.getAnnotatedActualTypeArguments();
                case AnnotatedWildcardType wildcard -> wildcard.getAnnotatedUpperBounds();
                default -> new AnnotatedType[0];
            };
            this.children = new Node[elements.length];
            for (int index = 0; index < elements.length; index++) {
                this.children[index] = new Node(elements[index]);
            }
        }
    }

    /// Whether an element type of `node`, at any depth, is `annotated`.
    static boolean hasAnnotatedElement(Node node, Predicate<Node> annotated) {
        for (Node child : node.children) {
            if (annotated.test(child) || hasAnnotatedElement(child, annotated)) {
                return true;
            }
        }
        return false;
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

    /// Passes every element of `value`, whose type is `node`'s, at any depth, whose type is
    /// `annotated` to `check`. Null elements are skipped.
    static void forEachAnnotated(Node node, Object value, Object where, Predicate<Node> annotated, ElementCheck check) {
        if (node.type instanceof AnnotatedArrayType && value.getClass().isArray()) {
            Path path = new Path(where);
            int length = Array.getLength(value);
            for (int index = 0; index < length; index++) {
                path.index = index;
                element(node.children[0], Array.get(value, index), path, annotated, check);
            }
        } else if (node.type instanceof AnnotatedParameterizedType) {
            Node[] arguments = node.children;
            if (value instanceof Collection<?> collection && arguments.length == 1) {
                Path path = new Path(where);
                for (Object element : collection) {
                    element(arguments[0], element, path, annotated, check);
                    path.index++;
                }
            } else if (value instanceof Map<?, ?> map && arguments.length == 2) {
                Path path = new Path(where);
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    path.key = entry.getKey();
                    path.kind = 1;
                    element(arguments[0], entry.getKey(), path, annotated, check);
                    path.kind = 2;
                    element(arguments[1], entry.getValue(), path, annotated, check);
                }
            }
        }
    }

    private static void element(
            Node node, @Nullable Object element, Object where, Predicate<Node> annotated, ElementCheck check) {
        if (element == null) {
            return;
        }
        // List<? extends @Max(...) Integer>: the annotation is on the wildcard's bound
        Node checked = node;
        if (!annotated.test(node) && node.type instanceof AnnotatedWildcardType && node.children.length > 0) {
            checked = node.children[0];
        }
        if (annotated.test(checked)) {
            check.check(checked, element, where);
        }
        forEachAnnotated(checked, element, where, annotated, check);
    }

    /// Checks one element whose type carries an annotation; `where` names it, as text when it is
    /// turned into a string.
    @FunctionalInterface
    interface ElementCheck {

        void check(Node node, Object element, Object where);
    }
}
