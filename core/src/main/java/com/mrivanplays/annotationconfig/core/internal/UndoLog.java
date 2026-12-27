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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// The fields one load has set, to set them back when the option they belong to is rejected.
///
/// It is bound to the thread while a config is loaded, as the default serializer fills the objects the fields hold and
/// doesn't know the loader.
///
/// @hidden
@NullMarked
final class UndoLog {

    // not a ScopedValue: binding one made loads of small JSON5 configs a tenth slower
    private static final ThreadLocal<@Nullable UndoLog> CURRENT = new ThreadLocal<>();

    // how to set back each field or object, in the order they were set
    private final List<Runnable> changes = new ArrayList<>();

    /// Runs `load` with this log as the one [#rememberAll] adds to.
    <T> T during(Supplier<T> load) {
        // the log of the load that this one runs in, as a serializer or a rule can load another config
        UndoLog outer = CURRENT.get();
        CURRENT.set(this);
        try {
            return load.get();
        } finally {
            if (outer == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(outer);
            }
        }
    }

    /// Remembers the values of `fields` of `target`, which is about to be filled; does nothing outside of a
    /// load.
    static void rememberAll(List<FieldInfo> fields, Object target) {
        UndoLog current = CURRENT.get();
        if (current == null) {
            return;
        }
        // one change for the object, as this runs for every one a load fills
        @Nullable Object[] previous = new @Nullable Object[fields.size()];
        for (int i = 0; i < previous.length; i++) {
            FieldInfo info = fields.get(i);
            previous[i] = info.ignored() ? null : info.get(target);
        }
        current.changes.add(() -> {
            for (int i = 0; i < previous.length; i++) {
                FieldInfo info = fields.get(i);
                if (!info.ignored()) {
                    info.set(target, previous[i]);
                }
            }
        });
    }

    /// Remembers the value of the field `info` of `target`, which is about to be set.
    void remember(FieldInfo info, Object target) {
        @Nullable Object previous = info.get(target);
        this.changes.add(() -> info.set(target, previous));
    }

    /// How many changes are remembered, to go back to with [#undoTo(int)].
    int size() {
        return this.changes.size();
    }

    /// Sets back every field remembered since there were `size` changes, the last one first.
    void undoTo(int size) {
        while (this.changes.size() > size) {
            this.changes.removeLast().run();
        }
    }
}
