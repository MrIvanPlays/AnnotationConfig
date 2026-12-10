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

import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What this package may do with a [DataObject] that is not its API: [DataObject] hands its
/// package-private methods over in its static initializer, which runs before any data object
/// exists.
///
/// @hidden
@NullMarked
public final class DataObjectAccess {

  private static final AtomicReference<@Nullable Function<DataObject, @Nullable Object>>
      WRITTEN_FORM = new AtomicReference<>();

  private DataObjectAccess() {}

  /// Called once, by [DataObject] itself.
  ///
  /// @throws IllegalStateException if it was called before
  public static void init(Function<DataObject, @Nullable Object> writtenForm) {
    Objects.requireNonNull(writtenForm, "writtenForm");
    if (!WRITTEN_FORM.compareAndSet(null, writtenForm)) {
      throw new IllegalStateException("Already initialized");
    }
  }

  /// What a writer gets of `data`, which the default serializer returned: its value, or its map,
  /// without a copy where the default serializer made the map. `data` must not be used afterwards.
  public static @Nullable Object writtenForm(DataObject data) {
    return Objects.requireNonNull(WRITTEN_FORM.get(), "DataObject is not initialized").apply(data);
  }
}
