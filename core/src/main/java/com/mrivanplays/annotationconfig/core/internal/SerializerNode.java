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

import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// The [Serializer]s on the element types of a field's type, at any depth: the elements of lists,
/// sets and arrays (`List<@Serializer(...) Foo>`, `@Serializer(...) Foo[]`) and the values of maps.
/// [FieldInfo] builds the tree once per field, only for a field that has one; the field's
/// annotations carry it to the default serializer ([SerializationAccess#withElements]), which passes
/// each element type's tree on with the annotations of the elements.
///
/// @hidden
@NullMarked
public final class SerializerNode {

    private final Serializers.@Nullable Lazy serializer;
    // per element type: the component of an array, the type arguments of a parameterized type; null
    // where no Serializer is at or below it
    private final @Nullable SerializerNode[] elements;

    private SerializerNode(Serializers.@Nullable Lazy serializer, @Nullable SerializerNode[] elements) {
        this.serializer = serializer;
        this.elements = elements;
    }

    /// The tree of the element types of `type`, whose own `annotation` it holds, as the type of the
    /// field `where` names; `null` if none of them has a [Serializer]. Called for a field's type
    /// without an annotation: one on the field's type is the field's own, not part of the tree.
    static @Nullable SerializerNode of(@Nullable Serializer annotation, AnnotatedType type, String where) {
        AnnotatedType[] types = switch (type) {
            case AnnotatedArrayType array -> new AnnotatedType[] {array.getAnnotatedGenericComponentType()};
            case AnnotatedParameterizedType parameterized -> parameterized.getAnnotatedActualTypeArguments();
            default -> new AnnotatedType[0];
        };
        @Nullable SerializerNode[] elements = new SerializerNode[types.length];
        boolean any = false;
        for (int index = 0; index < types.length; index++) {
            AnnotatedType element = types[index];
            Serializer elementAnnotation = element.getAnnotation(Serializer.class);
            // List<? extends @Serializer(...) Foo>: the bound is the element type
            if (element instanceof AnnotatedWildcardType wildcard && wildcard.getAnnotatedUpperBounds().length > 0) {
                element = wildcard.getAnnotatedUpperBounds()[0];
                if (elementAnnotation == null) {
                    elementAnnotation = element.getAnnotation(Serializer.class);
                }
            }
            elements[index] = of(elementAnnotation, element, where);
            any |= elements[index] != null;
        }
        if (annotation == null && !any) {
            return null;
        }
        Serializers.Lazy serializer =
                annotation == null ? null : new Serializers.Lazy(annotation.value(), "An element type of " + where);
        return new SerializerNode(serializer, elements);
    }

    /// The serializer the [Serializer] on this element type names, `null` if it has none.
    ///
    /// @throws IllegalArgumentException if it can't be created
    public @Nullable FieldTypeSerializer<Object> serializer() {
        Serializers.Lazy serializer = this.serializer;
        return serializer == null ? null : serializer.get();
    }

    /// The tree of the element type `index`: `0` for the elements of a list, set or array, `1` for
    /// the values of a map. `null` if it has no [Serializer], at any depth.
    public @Nullable SerializerNode element(int index) {
        return index < this.elements.length ? this.elements[index] : null;
    }
}
