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

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Creates the lists, sets and maps AnnotationConfig reads into fields, by the type a field is declared with. Useful
/// for a custom serializer that reads one for a field of any of these types.
///
/// @author Ivan Pekov
/// @since 3.2.1
@NullMarked
public final class Containers {

    private Containers() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Creates a list or set of the type `type` with `elements`:
    ///
    /// - An `ArrayList` for `List`, `Collection` and `ArrayList`.
    /// - A `LinkedList` for `LinkedList`, `Deque` and `Queue`.
    /// - A `LinkedHashSet`, which keeps the order of the elements, for `Set`, `HashSet` and `LinkedHashSet`.
    /// - A `TreeSet` for `SortedSet`, `NavigableSet` and `TreeSet`.
    /// - An `EnumSet` for `EnumSet`.
    ///
    /// An element that is repeated is in a set once.
    ///
    /// @param type the type of the list or set
    /// @param elementType the type of its elements, which an `EnumSet` needs; `Object` if it isn't known
    /// @param elements the elements, of the type `elementType`
    /// @return a new, mutable list or set
    /// @throws IllegalArgumentException if `type` is another type, or can't hold the elements: a `null` in a
    ///   `TreeSet` or `EnumSet`, or elements that are not comparable in a `TreeSet`
    public static Collection<@Nullable Object> newCollection(
            Class<?> type, Class<?> elementType, Collection<?> elements) {
        if (Set.class.isAssignableFrom(type)) {
            return newSet(type, elementType, elements);
        }
        if (type.isAssignableFrom(ArrayList.class)) {
            return new ArrayList<>(elements);
        }
        if (type.isAssignableFrom(LinkedList.class)) {
            return new LinkedList<>(elements);
        }
        throw new IllegalArgumentException(
                "Can't read a " + type.getName() + "; declare the field as a List, ArrayList or LinkedList");
    }

    private static Set<@Nullable Object> newSet(Class<?> type, Class<?> elementType, Collection<?> elements) {
        try {
            if (type.isAssignableFrom(LinkedHashSet.class)) {
                return new LinkedHashSet<>(elements);
            }
            if (EnumSet.class.isAssignableFrom(type)) {
                return newEnumSet(elementType, elements);
            }
            if (type.isAssignableFrom(TreeSet.class)) {
                return new TreeSet<>(elements);
            }
        } catch (NullPointerException | ClassCastException e) {
            // a null element, or elements that are not comparable
            throw new IllegalArgumentException(
                    "Can't read "
                            + elements
                            + " as a "
                            + type.getSimpleName()
                            + (e instanceof NullPointerException
                                    ? ": it can't hold null"
                                    : ": its elements are not comparable"),
                    e);
        }
        throw new IllegalArgumentException("Can't read a "
                + type.getName()
                + "; declare the field as a Set, HashSet, LinkedHashSet, SortedSet, NavigableSet,"
                + " TreeSet or EnumSet");
    }

    @SuppressWarnings({"unchecked", "rawtypes"}) // the type is checked to be an enum
    private static Set<@Nullable Object> newEnumSet(Class<?> elementType, Collection<?> elements) {
        if (!elementType.isEnum()) {
            throw new IllegalArgumentException("Can't read an EnumSet of " + elementType.getName());
        }
        EnumSet set = EnumSet.noneOf((Class<Enum>) elementType);
        set.addAll(elements);
        return set;
    }

    /// Creates an empty map of the type `type`:
    ///
    /// - A `LinkedHashMap`, which keeps the order of its entries, for `Map`, `HashMap` and `LinkedHashMap`.
    /// - A `TreeMap` for `SortedMap`, `NavigableMap` and `TreeMap`.
    /// - An `EnumMap` for `EnumMap`.
    /// - A `ConcurrentHashMap` for `ConcurrentMap` and `ConcurrentHashMap`.
    ///
    /// @param type the type of the map
    /// @param keyType the type of its keys, which an `EnumMap` needs; `Object` if it isn't known
    /// @return a new, mutable map
    /// @throws IllegalArgumentException if `type` is another type, or an `EnumMap` whose `keyType` is no enum
    @SuppressWarnings({"unchecked", "rawtypes"}) // the type is checked to be an enum
    public static Map<@Nullable Object, @Nullable Object> newMap(Class<?> type, Class<?> keyType) {
        if (type.isAssignableFrom(LinkedHashMap.class)) {
            return new LinkedHashMap<>();
        }
        if (type == EnumMap.class) {
            if (!keyType.isEnum()) {
                throw new IllegalArgumentException("Can't read an EnumMap of " + keyType.getName());
            }
            return new EnumMap(keyType);
        }
        if (type.isAssignableFrom(TreeMap.class)) {
            return new TreeMap<>();
        }
        if (type.isAssignableFrom(ConcurrentHashMap.class)) {
            return new ConcurrentHashMap<>();
        }
        throw new IllegalArgumentException("Can't read a "
                + type.getName()
                + "; declare the field as a Map, HashMap, LinkedHashMap, SortedMap, NavigableMap, TreeMap,"
                + " EnumMap, ConcurrentMap or ConcurrentHashMap");
    }
}
