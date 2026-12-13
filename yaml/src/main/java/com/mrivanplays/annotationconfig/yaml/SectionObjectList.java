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

package com.mrivanplays.annotationconfig.yaml;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Spliterator;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a section list. A YAML example:
///
/// ```yaml
/// foo:
///   bar:
///     baz: aa
///     lorem: ipsum
///     dolor: sit
///     amet: lorem
///   ipsum:
///     baz: bb
///     lorem: dolor
///     dolor: lorem
///     amet: ipsum
/// ```
///
/// How to use: you have to register a [SectionObjectListSerializer] with the help of a
/// [com.mrivanplays.annotationconfig.core.utils.TypeToken] in order for this list to properly
/// (de)serialize.
///
/// A list is thread safe (since 3.1.2): it can be read and [`updated`][#update(String,Object)] by
/// several threads at once. Every read sees the list as it was after some update, never in between:
/// an update replaces the list's map with a changed copy, and the [`iterators`][#iterator()],
/// [`streams`][#stream()] and [`maps`][#getAsMap()] the list hands out keep showing the entries it
/// held when they were created. Updates copy every entry, which suits a config's lists, updated
/// rarely. The objects in it are not made thread safe.
///
/// @param <T> object type
/// @author Ivan Pekov
/// @since 2.1.1
@NullMarked
public final class SectionObjectList<T> implements Iterable<Entry<String, T>> {

    // An unmodifiable view of a LinkedHashMap nothing else holds, replaced as a whole by update
    // (copy on write): readers read it once and use that map, which never changes.
    private volatile Map<String, T> values;
    private final Class<? extends T> clazz;

    /// @param values a map in insertion order that only this list holds; it is not copied
    SectionObjectList(Class<? extends T> clazz, Map<String, T> values) {
        this.clazz = Objects.requireNonNull(clazz, "class");
        this.values = Collections.unmodifiableMap(values);
    }

    /// Creates a new [SectionObjectListBuilder] with pre-defined [Class] type.
    ///
    /// @param type type
    /// @param <T> object type
    /// @return new builder
    public static <T> SectionObjectListBuilder<T> newBuilderForType(Class<? extends T> type) {
        return new SectionObjectListBuilder<>(type);
    }

    /// Returns the [Class] type of the value objects held in this section object list.
    ///
    /// @return objects type
    public Class<? extends T> getObjectsType() {
        return clazz;
    }

    /// Returns an unmodifiable representation of this `SectionObjectList` as a [Map], in the order
    /// the keys were added. Since 3.1.2 it holds the entries the list held when it was returned: a
    /// later [`update`][#update(String,Object)] doesn't change it.
    ///
    /// @return as map
    public Map<String, T> getAsMap() {
        return this.values;
    }

    /// Returns an immutable [Iterator] representation of the keys and values held in this
    /// `SectionObjectList`: neither the iterator nor its entries can change the list. It goes over
    /// the entries the list held when it was created, also if the list is
    /// [`updated`][#update(String,Object)] meanwhile.
    ///
    /// @return iterator
    @Override
    public Iterator<Entry<String, T>> iterator() {
        // immutable since 3.1.0
        return this.values.entrySet().iterator();
    }

    /// Returns a [Spliterator] over the keys and values held in this `SectionObjectList`, in the
    /// order they were added. Like the [`iterator`][#iterator()], its entries can't change the list,
    /// and it goes over the entries the list held when it was created, also if the list is
    /// [`updated`][#update(String,Object)] meanwhile. It is [`ordered`][Spliterator#ORDERED] and
    /// knows its size.
    ///
    /// @return spliterator
    /// @since 3.1.1
    @Override
    public Spliterator<Entry<String, T>> spliterator() {
        return this.values.entrySet().spliterator();
    }

    /// Returns a sequential [Stream] of the keys and values held in this `SectionObjectList`, in the
    /// order they were added. Its entries can't change the list, and it goes over the entries the
    /// list held when it was created, also if the list is [`updated`][#update(String,Object)]
    /// meanwhile.
    ///
    /// @return stream
    /// @since 3.1.1
    public Stream<Entry<String, T>> stream() {
        return StreamSupport.stream(this.spliterator(), false);
    }

    /// Get the stored value specified by this key.
    ///
    /// @param key key to get value for
    /// @return value if present, null otherwise
    /// @since 3.1.0
    @Nullable
    public T get(String key) {
        return this.values.get(key);
    }

    /// Check whether this `SectionObjectList` contains a specific key.
    ///
    /// @param key key to check, cannot be null
    /// @return true if contains, false otherwise
    /// @since 3.1.0
    public boolean contains(String key) {
        Objects.requireNonNull(key, "key");
        return this.values.containsKey(key);
    }

    /// Update the specified `key` with a new value. Setting the value to `null` removes the key. A
    /// key that is already in the list keeps its place; a new one is added at the end.
    ///
    /// Updates of one list from several threads happen one after another, and each replaces the
    /// list's entries with a changed copy, so they take time in proportion to the list's size.
    ///
    /// @param key key to update, cannot be null
    /// @param newValue new value to update with
    /// @since 3.1.0
    public void update(String key, @Nullable T newValue) {
        Objects.requireNonNull(key, "key");
        synchronized (this) {
            Map<String, T> current = this.values;
            if (newValue == null && !current.containsKey(key)) {
                return;
            }
            Map<String, T> changed = new LinkedHashMap<>(current);
            if (newValue == null) {
                changed.remove(key);
            } else {
                changed.put(key, newValue);
            }
            this.values = Collections.unmodifiableMap(changed);
        }
    }

    /// Check whether this `SectionObjectList` is empty.
    ///
    /// @return empty or not
    /// @since 3.1.0
    public boolean isEmpty() {
        return this.values.isEmpty();
    }

    /// Whether `o` is a `SectionObjectList` of the same [`objects type`][#getObjectsType()] with the
    /// same entries. As with [Map#equals(Object)], the order of the entries is not compared.
    ///
    /// @param o the object to compare with
    /// @return whether they are equal
    /// @since 3.1.0
    @Override
    public boolean equals(@Nullable Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof SectionObjectList<?> other
                && this.clazz.equals(other.clazz)
                && this.values.equals(other.values);
    }

    /// A hash code consistent with [#equals(Object)]. As with a map, it changes when the list is
    /// [`updated`][#update(String,Object)].
    ///
    /// @return hash code
    /// @since 3.1.0
    @Override
    public int hashCode() {
        return 31 * this.clazz.hashCode() + this.values.hashCode();
    }

    /// The objects type and the entries, for messages and debugging.
    ///
    /// @return text form
    /// @since 3.1.0
    @Override
    public String toString() {
        return "SectionObjectList{type=" + this.clazz.getName() + ", values=" + this.values + "}";
    }

    /// Represents a builder of [SectionObjectList].
    ///
    /// @param <T> object type
    /// @author Ivan Pekov
    /// @since 2.1.1
    public static final class SectionObjectListBuilder<T> {

        private final Map<String, T> values = new LinkedHashMap<>();
        private final Class<? extends T> type;

        private SectionObjectListBuilder(Class<? extends T> type) {
            this.type = Objects.requireNonNull(type, "type");
            if (SectionObjectList.class.isAssignableFrom(type)) {
                throw new IllegalArgumentException("SectionObjectList<SectionObjectList>");
            }
            if (SectionObjectListBuilder.class.isAssignableFrom(type)) {
                throw new IllegalArgumentException("SectionObjectList<SectionObjectListBuilder>");
            }
        }

        /// Specify a default value held by the created [SectionObjectList].
        ///
        /// @param key default value key
        /// @param value default value
        /// @return this instance for chaining
        public SectionObjectListBuilder<T> defaultValue(String key, T value) {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(value, "value");
            this.values.put(key, value);
            return this;
        }

        /// Builds a new [SectionObjectList] from the given parameters.
        ///
        /// @return new section object list
        public SectionObjectList<T> build() {
            if (values.isEmpty()) {
                throw new IllegalStateException("No defaults for SectionObjectList<" + type.getSimpleName() + ">");
            }
            // a copy: lists built by one builder don't share their values
            return new SectionObjectList<>(type, new LinkedHashMap<>(values));
        }
    }
}
