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

import java.util.Comparator;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A commented class or a field of a config, in the order they are written: the classes first, the
/// class a config extends before the config's class (see `FIND_PARENT_FIELDS`), then the fields by
/// descending field order ([#ORDER]).
///
/// @hidden
@NullMarked
final class AnnotationHolder {

    /// The order holders are written in. Only for sorting: holders that compare as equal are still
    /// different holders, so they must not go into a sorted set, which would keep one of them.
    static final Comparator<AnnotationHolder> ORDER = AnnotationHolder::compare;

    private final @Nullable FieldInfo info;
    private final @Nullable Class<?> clazz;
    // the field order of a field holder, the class order of a class holder
    private final int order;

    /// @param classOrder how many classes up from the config's class `clazz` is, negated: 0 for the
    ///   config's class, -1 for the class it extends, and so on, so a class sorts before the classes
    ///   that extend it. The class holders of one list have different orders.
    public AnnotationHolder(Class<?> clazz, int classOrder) {
        this.info = null;
        this.clazz = clazz;
        this.order = classOrder;
    }

    public AnnotationHolder(FieldInfo info, int fieldOrder) {
        this.info = info;
        this.clazz = null;
        this.order = fieldOrder;
    }

    public boolean isClass() {
        return this.clazz != null;
    }

    /// The field of a field holder.
    public FieldInfo getInfo() {
        return Objects.requireNonNull(this.info, "Not a field holder");
    }

    /// The class of a class holder.
    public Class<?> getClazz() {
        return Objects.requireNonNull(this.clazz, "Not a class holder");
    }

    @Override
    public String toString() {
        return this.clazz != null
                ? "AnnotationHolder{class=" + this.clazz.getName() + ", classOrder=" + this.order + '}'
                : "AnnotationHolder{field=" + this.getInfo().field() + ", fieldOrder=" + this.order + '}';
    }

    private static int compare(AnnotationHolder a, AnnotationHolder b) {
        if (a.isClass() != b.isClass()) {
            return a.isClass() ? -1 : 1;
        }
        // classes: the class a config extends before the config's class. Fields: descending, so with
        // SHOULD_REVERSE_FIELDS this gives declaration order, without it the reverse
        return a.isClass() ? Integer.compare(a.order, b.order) : Integer.compare(b.order, a.order);
    }
}
