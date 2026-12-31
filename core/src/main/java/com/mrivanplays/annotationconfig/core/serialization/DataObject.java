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

package com.mrivanplays.annotationconfig.core.serialization;

import com.mrivanplays.annotationconfig.core.internal.SerializationAccess;
import com.mrivanplays.annotationconfig.core.resolver.key.DottedResolver;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategy;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import com.mrivanplays.annotationconfig.core.utils.Scalars;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A class, which stores read from config values or serialized values in a developer friendly way.
///
/// @since 2.0.0
/// @author Ivan Pekov
@NullMarked
public final class DataObject {

    static {
        // before any data object exists, so before a ConfigDumper or ConfigLoader can have one
        SerializationAccess.init(new SerializationAccess.Access() {
            @Override
            public @Nullable Object writtenForm(DataObject data) {
                return data.writtenForm();
            }

            @Override
            public Map<String, @Nullable Object> mapView(DataObject data) {
                return data.mapView();
            }

            @Override
            public DataObject owning(Map<String, @Nullable Object> map) {
                return DataObject.owning(map);
            }

            @Override
            public <T> SerializationContext<T> contextForField(
                    Field field, @Nullable Object def, @Nullable Object annotatedConfig, @Nullable Settings settings) {
                return SerializationContext.forField(field, def, annotatedConfig, settings);
            }
        });
    }

    private final @Nullable Map<?, ?> source;
    private final @Nullable Object data;
    private final boolean immutable;
    private volatile @Nullable Map<String, DataObject> serialize;

    /// Constructs an empty data object: a map without entries, to [`put`][#put(String,String)] values
    /// into. It is [`empty`][#isEmpty()] and not a [`single value`][#isSingleValue()].
    public DataObject() {
        this.serialize = new LinkedHashMap<>();
        this.source = null;
        this.data = null;
        this.immutable = false;
    }

    /// Constructs a data object, which holds the specified data. If the data is of map type, it gets
    /// converted, so its values are accessible.
    ///
    /// @param data the data which is stored
    public DataObject(@Nullable Object data) {
        this(data, false);
    }

    /// Constructs a data object, which holds the specified data. If the data is of map type, it gets
    /// converted, so its values are accessible.
    ///
    /// If `immutable` is `true`, the created data object and the data objects it holds can't be
    /// modified. An immutable data object reads a map it holds when it is first accessed, without
    /// copying it first, so the map should not be changed afterwards. The lists and arrays it holds,
    /// and the values in them, are not copied either: [#getAsList()] and [#getAsObject()] return them
    /// as they are, and they must not be changed.
    ///
    /// @param data the data which is stored
    /// @param immutable whether immutable
    public DataObject(@Nullable Object data, boolean immutable) {
        this.immutable = immutable;
        if (data == null) {
            this.data = null;
            this.serialize = null;
            this.source = null;
            return;
        }
        if (data instanceof Map<?, ?> map) {
            this.data = null;
            if (immutable) {
                this.serialize = null;
                this.source = map;
            } else {
                this.serialize = wrap(map, false);
                this.source = null;
            }
            return;
        }
        this.data = data;
        this.serialize = null;
        this.source = null;
    }

    /// Constructs a data object, which holds the specified map data.
    ///
    /// @param data the data which is stored
    public DataObject(@Nullable Map<String, ? extends @Nullable Object> data) {
        this(data, false);
    }

    /// Constructs a data object, which holds the specified map data.
    ///
    /// If `immutable` is `true`, the created data object and the data objects it holds can't be
    /// modified. An immutable data object reads the map when it is first accessed, without copying it
    /// first, so the map should not be changed afterwards. The lists and arrays in it, and the values
    /// in them, are not copied either: [#getAsList()] and [#getAsObject()] return them as they are,
    /// and they must not be changed.
    ///
    /// @param data the data which is stored
    /// @param immutable whether immutable
    public DataObject(@Nullable Map<String, ? extends @Nullable Object> data, boolean immutable) {
        this.data = null;
        this.immutable = immutable;
        if (data != null && immutable) {
            this.serialize = null;
            this.source = data;
        } else {
            // a mutable data object (or no map): an immutable one keeps the map, above
            this.serialize = data == null ? new LinkedHashMap<>() : wrap(data, false);
            this.source = null;
        }
    }

    // not overloading the public constructors, so that a call of one never picks this
    private DataObject(
            @Nullable Object data,
            @Nullable Map<?, ?> source,
            @Nullable Map<String, DataObject> serialize,
            boolean immutable) {
        this.data = data;
        this.source = source;
        this.serialize = serialize;
        this.immutable = immutable;
    }

    /// A mutable data object that holds `map` without copying it: `map`, and every map in it, must be
    /// held by nothing else, and have keys that are strings. It is read as it is, and wrapped only
    /// when it is changed or its entries are read ([#entries()]); until then [#writtenForm()] hands
    /// it on without a copy.
    static DataObject owning(Map<String, @Nullable Object> map) {
        return new DataObject(null, map, null, false);
    }

    /// Creates a new [DataObjectBuilder].
    ///
    /// @return new builder
    public static DataObjectBuilder builder() {
        return new DataObjectBuilder();
    }

    /// Wraps every value of `map`; keys that are not strings are turned into their text.
    private static Map<String, DataObject> wrap(Map<?, ?> map, boolean immutable) {
        return MapUtils.copyWithStringKeys(map, value -> new DataObject(value, immutable));
    }

    private static @Nullable Object readDottedKey(
            String key, Map<String, @Nullable Object> values, KeyResolver keyResolver) {
        try {
            return keyResolver.unbox(key, values);
        } catch (IllegalArgumentException e) {
            // DottedResolver fails when a part of the key is a value instead of a section.
            return null;
        }
    }

    /// Replaces the entry the resolver read, or removes it and any sections left empty if
    /// `replacement` is null. A literal dotted key and a path through sections can both exist.
    @SuppressWarnings("unchecked")
    private static void editRead(
            String key,
            Object value,
            Map<String, @Nullable Object> values,
            KeyResolver keyResolver,
            @Nullable DataObject replacement) {
        if (values.get(key) == value && readsWholeKey(key, keyResolver)) {
            if (replacement == null) {
                values.remove(key);
            } else {
                values.put(key, replacement.writtenForm());
            }
            return;
        }
        // the maps from the top down to the one that holds the last part, and the parts of the key
        List<Map<String, @Nullable Object>> maps = new ArrayList<>();
        List<String> parts = new ArrayList<>();
        Map<String, @Nullable Object> current = values;
        int start = 0;
        int end = key.indexOf('.');
        while (end != -1) {
            String part = key.substring(start, end);
            if (!(current.get(part) instanceof Map<?, ?> next)) {
                throw cannotEdit(key);
            }
            maps.add(current);
            parts.add(part);
            current = (Map<String, @Nullable Object>) next;
            start = end + 1;
            end = key.indexOf('.', start);
        }
        String last = key.substring(start);
        if (current.get(last) != value) {
            throw cannotEdit(key);
        }
        if (replacement != null) {
            current.put(last, replacement.writtenForm());
            return;
        }
        current.remove(last);
        // the sections on the way held the key, so the ones that are empty now were emptied by it
        for (int i = maps.size() - 1; i >= 0 && current.isEmpty(); i--) {
            current = maps.get(i);
            current.remove(parts.get(i));
        }
    }

    /// Whether `keyResolver` reads `key` as one key of the top level.
    private static boolean readsWholeKey(String key, KeyResolver keyResolver) {
        if (key.indexOf('.') == -1) {
            return true;
        }
        Object probe = new Object();
        Map<String, @Nullable Object> probed = new HashMap<>();
        probed.put(key, probe);
        try {
            return keyResolver.unbox(key, probed) == probe;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void checkNotEmpty(String key, String name, String action) {
        if (key.isEmpty()) {
            throw new IllegalArgumentException("The key '" + name + "' of " + action + " is empty");
        }
    }

    /// Replaces `entries`, those of a mutable data object, with `values`, an edited copy of them.
    private static void replaceEntries(Map<String, DataObject> entries, Map<String, @Nullable Object> values) {
        // wrapped first, so that a failure leaves the entries as they were
        Map<String, DataObject> updated = wrap(values, false);
        entries.clear();
        entries.putAll(updated);
    }

    private static IllegalArgumentException cannotEdit(String key) {
        return new IllegalArgumentException("The key resolver read '"
                + key
                + "' from neither the key itself nor the sections its parts name, so it can't be"
                + " edited");
    }

    /// The entries of the map this data object holds, or `null` for a single value. An immutable data
    /// object wraps its map here, on first use: the values are wrapped lazily too, so this costs one
    /// map of this level, not a copy of everything below it.
    ///
    /// A mutable data object that [owns][#owning(Map)] its map wraps it the same way, into mutable
    /// data objects that own the maps in it: from then on, its entries are what it holds, and the map
    /// is no longer used.
    @SuppressWarnings("unchecked") // an owned map, and the maps in it, have keys that are strings
    private @Nullable Map<String, DataObject> entries() {
        Map<String, DataObject> entries = this.serialize;
        Map<?, ?> source = this.source;
        if (entries == null && source != null) {
            // two threads may both wrap the map of an immutable data object; the results are equal, and
            // either is kept. A mutable one is not used by two threads at once
            entries = this.immutable
                    ? wrap(source, true)
                    : MapUtils.copyWithStringKeys(
                            source,
                            value -> value instanceof Map<?, ?> map
                                    ? owning((Map<String, @Nullable Object>) map)
                                    : new DataObject(value, false));
            this.serialize = entries;
        }
        return entries;
    }

    /// Returns whether this data object is empty.
    ///
    /// @return boolean value
    public boolean isEmpty() {
        if (isSingleValue()) {
            return false;
        }
        Map<String, DataObject> entries = this.serialize;
        if (entries != null) {
            return entries.isEmpty();
        }
        Map<?, ?> source = this.source;
        return source == null || source.isEmpty();
    }

    /// Returns whether this data object holds a single value and not a map.
    ///
    /// @return boolean value
    public boolean isSingleValue() {
        return this.serialize == null && this.source == null;
    }

    /// Returns whether this data object is immutable/unmodifiable.
    ///
    /// @return boolean value
    public boolean isImmutable() {
        return immutable;
    }

    /// Returns whether the specified key has a value in this data object.
    ///
    /// @param key the key you want to check for a value
    /// @return boolean value
    public boolean has(String key) {
        Objects.requireNonNull(key, "key");
        Map<String, DataObject> entries = entries();
        if (entries == null) {
            return false;
        }
        return entries.containsKey(key);
    }

    /// Returns the [DataObject] value held by the specified key. If there isn't a value, `null` is
    /// returned.
    ///
    /// @param key the key for which you want the data
    /// @return data object or null
    public @Nullable DataObject get(String key) {
        Objects.requireNonNull(key, "key");
        Map<String, DataObject> entries = entries();
        if (entries == null) {
            return null;
        }
        return entries.get(key);
    }

    /// Binds the specified value to the specified key.
    ///
    /// @param key the key you want the value to be bound to
    /// @param value the value you want bound
    public void put(String key, String value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        mutableEntries("put").put(key, new DataObject(value));
    }

    /// Binds the specified value to the specified key.
    ///
    /// @param key the key you want the value to be bound to
    /// @param value the value you want bound
    public void put(String key, boolean value) {
        Objects.requireNonNull(key, "key");
        mutableEntries("put").put(key, new DataObject(value));
    }

    /// Binds the specified value to the specified key.
    ///
    /// @param key the key you want the value to be bound to
    /// @param value the value you want bound
    public void put(String key, Number value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        mutableEntries("put").put(key, new DataObject(value));
    }

    /// Removes the value of the specified key.
    ///
    /// @param key the key you want the value of removed
    /// @return the value removed or null if no value was present
    public @Nullable DataObject remove(String key) {
        Objects.requireNonNull(key, "key");
        return mutableEntries("remove").remove(key);
    }

    /// Removes an option in a migration, using the same key resolver as
    /// [#renameDottedKey(String,String,KeyResolver)]. For example, before replacing a value with a section:
    ///
    /// ```
    /// values.removeDottedKey("chat.formatting", keyResolver);
    /// ```
    ///
    /// To keep the old value as an option of the new section, move it there with
    /// [#renameDottedKey(String,String,KeyResolver)] instead (`chat.formatting` to `chat.formatting.enabled`).
    ///
    /// Removes any sections left empty by the removal. A key that holds `null` or whose section is a
    /// single value counts as missing. After a successful removal the remaining values are wrapped
    /// again, so data objects obtained from this one before the removal are no longer part of it.
    ///
    /// @param key the key of the option to remove, not empty
    /// @param keyResolver the key resolver the migration gets
    /// @return the removed value, or `null` if the key was missing
    /// @throws UnsupportedOperationException if this data object is immutable
    /// @throws IllegalArgumentException if the key is empty, this data object holds a single value, or
    ///   the resolver read the value from neither a literal key nor the corresponding sections
    /// @since 3.2.1
    public @Nullable DataObject removeDottedKey(String key, KeyResolver keyResolver) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(keyResolver, "keyResolver");
        checkNotEmpty(key, "key", "removeDottedKey");
        final Map<String, DataObject> entries = mutableEntries("removeDottedKey");
        Map<String, @Nullable Object> values = getAsMap();
        Object value = readDottedKey(key, values, keyResolver);
        if (value == null) {
            return null;
        }
        editRead(key, value, values, keyResolver, null);
        replaceEntries(entries, values);
        return new DataObject(value);
    }

    /// Binds the specified [DataObject] to the specified key.
    ///
    /// @param key the key you want the value to be bound to
    /// @param object the value you want bound
    public void putAll(String key, DataObject object) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(object, "object");
        mutableEntries("putAll").put(key, object);
    }

    /// Moves the value of the key `from` to the key `to`, as a migration of a config renames an
    /// option. If `to` has a value already, it is kept and the value of `from` is dropped. The moved
    /// value comes after the other keys.
    ///
    /// Like [#get(String)], this works on the keys of this data object only: a dotted key such as
    /// `server.port` is one key in `.properties`, but a key `port` in the data object of the key
    /// `server` in YAML, JSON and TOML.
    ///
    /// @param from the key whose value to move, not empty
    /// @param to the key to move the value to, not empty
    /// @return whether `from` had a value
    /// @throws UnsupportedOperationException if this data object is immutable
    /// @throws IllegalArgumentException if `from` or `to` is empty, checked first, or if this data
    ///   object holds a single value
    /// @since 3.1.0
    public boolean renameKey(String from, String to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        checkNotEmpty(from, "from", "renameKey");
        checkNotEmpty(to, "to", "renameKey");
        Map<String, DataObject> entries = mutableEntries("renameKey");
        if (from.equals(to)) {
            return entries.containsKey(from);
        }
        // never null for a key that is present: a null value is held by a data object too
        DataObject value = entries.remove(from);
        if (value == null) {
            return false;
        }
        entries.putIfAbsent(to, value);
        return true;
    }

    /// Moves the value of the key `from` to the key `to`, both read and written the way `keyResolver`
    /// reads and writes the keys of options, so that a migration of a config can move an option
    /// between sections in any format. Pass the key resolver the values were read with: in a
    /// [MigrationStrategy], the one it gets. It is [KeyResolver#DEFAULT] for `.properties`, which keeps
    /// `server.port` as one key, and [DottedResolver] for YAML and JSON, which read it as the key `port`
    /// of the section `server`.
    ///
    /// As with [#renameKey(String,String)], if `to` has a value already, it is kept and the value of
    /// `from` is dropped. A section that the move leaves empty is removed. A key that holds `null`
    /// counts as missing, as key resolvers read it the same way, and so does a key whose section is a
    /// value (`server: 5` for `server.port`).
    ///
    /// The values are copied, moved and wrapped again: data objects got from this one before are no
    /// longer part of it once a value was moved.
    ///
    /// @param from the key whose value to move, not empty
    /// @param to the key to move the value to, not empty
    /// @param keyResolver the key resolver that reads and writes the keys
    /// @return whether `from` had a value
    /// @throws UnsupportedOperationException if this data object is immutable
    /// @throws IllegalArgumentException if `from` or `to` is empty, checked first, if this data
    ///   object holds a single value, or if `keyResolver` can't write `to`, e.g. as a part of it is a
    ///   value and not a section; nothing is changed then
    /// @since 3.1.0
    public boolean renameDottedKey(String from, String to, KeyResolver keyResolver) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(keyResolver, "keyResolver");
        checkNotEmpty(from, "from", "renameDottedKey");
        checkNotEmpty(to, "to", "renameDottedKey");
        // first, so that an immutable data object fails before anything is read
        final Map<String, DataObject> entries = mutableEntries("renameDottedKey");
        // a copy: if writing the new key fails, this data object is left as it was
        Map<String, @Nullable Object> values = getAsMap();
        Object value = readDottedKey(from, values, keyResolver);
        if (value == null) {
            return false;
        }
        if (from.equals(to)) {
            return true;
        }
        editRead(from, value, values, keyResolver, null);
        // a value under the new key is kept, as by renameKey
        if (keyResolver.unbox(to, values) == null) {
            keyResolver.boxTo(to, value, values);
        }
        replaceEntries(entries, values);
        return true;
    }

    /// Replaces the value of `key` with what `transformation` returns for it, as a migration of a config
    /// changes the value of an option. The key keeps its place among the other keys.
    ///
    /// Like [#renameKey(String,String)], this works on the keys of this data object only. For an option
    /// in a section, in any format, use [#transformDottedKey(String,KeyResolver,Function)].
    ///
    /// A missing or null value skips the transformation. The transformation returns the new value itself
    /// or a [DataObject] that holds it: to change a section, it can change the data object it gets, which
    /// is a copy, and return that. If it throws, this data object keeps its values, but a list that was
    /// changed in place stays changed.
    ///
    /// @param key the key of the value, not empty
    /// @param transformation gets the value and returns its replacement, not null
    /// @return whether the key had a value
    /// @throws UnsupportedOperationException if this data object is immutable
    /// @throws IllegalArgumentException if the key is empty, this data object holds a single value, or the
    ///   transformation fails; it then names the key and has what the transformation threw as its cause
    /// @throws NullPointerException if the transformation returns null
    /// @since 3.2.0
    public boolean transformKey(String key, Function<DataObject, Object> transformation) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(transformation, "transformation");
        checkNotEmpty(key, "key", "transformKey");
        Map<String, DataObject> entries = mutableEntries("transformKey");
        DataObject current = entries.get(key);
        if (current == null) {
            return false;
        }
        // a copy of a section, as the transformation can change it and then fail
        Object value = current.isSingleValue() ? current.getAsObject() : current.getAsMap();
        if (value == null) {
            return false;
        }
        entries.put(key, new DataObject(transformed(key, value, transformation)));
        return true;
    }

    /// What `transformation` returns for `value`, the value of `key`, as a data object holds it.
    private static @Nullable Object transformed(String key, Object value, Function<DataObject, Object> transformation) {
        Object result;
        try {
            result = transformation.apply(new DataObject(value));
        } catch (RuntimeException e) {
            String message = e.getMessage() != null ? e.getMessage() : e.toString();
            throw new IllegalArgumentException("Can't transform '" + key + "': " + message, e);
        }
        Objects.requireNonNull(result, () -> "The transformation of '" + key + "' returned null");
        return result instanceof DataObject object ? object.writtenForm() : result;
    }

    /// Transforms an existing option in a migration, using the same key resolver as
    /// [#renameDottedKey(String,String,KeyResolver)]. For example, to turn seconds into a duration:
    ///
    /// ```
    /// values.transformDottedKey("network.timeout", keyResolver, old -> old.getAsLong() + "s");
    /// ```
    ///
    /// A missing or null value, or a scalar in the way, skips the transformation. The transformation
    /// returns the new value itself or a [DataObject] that holds it: to change a section, it can change
    /// the data object it gets and return that. If it throws, this data object keeps its values, but a
    /// list that was changed in place stays changed.
    ///
    /// The values are copied and wrapped again, as by [#renameDottedKey(String,String,KeyResolver)]:
    /// data objects got from this one before are no longer part of it once a value was transformed.
    ///
    /// @param key the key of the option, not empty
    /// @param keyResolver the key resolver of the format
    /// @param transformation gets the value and returns its replacement, not null
    /// @return whether the key had a value
    /// @throws UnsupportedOperationException if this data object is immutable
    /// @throws IllegalArgumentException if the key is empty, this data object holds a single value, the
    ///   resolver read the value from neither a literal key nor the corresponding sections, or the
    ///   transformation fails; it then names the key and has what the transformation threw as its cause
    /// @throws NullPointerException if the transformation returns null
    /// @since 3.2.0
    public boolean transformDottedKey(
            String key, KeyResolver keyResolver, Function<DataObject, Object> transformation) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(keyResolver, "keyResolver");
        Objects.requireNonNull(transformation, "transformation");
        checkNotEmpty(key, "key", "transformDottedKey");
        // first, so that an immutable data object fails before anything is read
        final Map<String, DataObject> entries = mutableEntries("transformDottedKey");
        Map<String, @Nullable Object> values = getAsMap();
        Object value = readDottedKey(key, values, keyResolver);
        if (value == null) {
            return false;
        }
        Object result = transformed(key, value, transformation);
        editRead(key, value, values, keyResolver, new DataObject(result));
        replaceEntries(entries, values);
        return true;
    }

    /// Returns this data object as a [Map] with key type of [String] and a value type of [Object].
    /// Modifying the returned map won't have any impact on this data object.
    ///
    /// Values are returned as they are held, like [#getAsObject()] returns them: a [BigDecimal] or
    /// [BigInteger] is not turned into a `double` or `int`.
    ///
    /// @return data as base serialization map
    public Map<String, @Nullable Object> getAsMap() {
        Map<String, DataObject> entries = this.serialize;
        if (entries == null) {
            Map<?, ?> source = this.source;
            if (source == null) {
                return new LinkedHashMap<>();
            }
            // copied straight from the source, without wrapping it first
            return MapUtils.deepCopyWithStringKeys(source);
        }
        Map<String, @Nullable Object> ret = LinkedHashMap.newLinkedHashMap(entries.size());
        for (Map.Entry<String, DataObject> entry : entries.entrySet()) {
            String key = entry.getKey();
            DataObject value = entry.getValue();
            if (value.isSingleValue()) {
                ret.put(key, value.getAsObject());
            } else {
                ret.put(key, value.getAsMap());
            }
        }
        return ret;
    }

    /// The entries of this data object for reading only, without the deep copy of [#getAsMap()]: the
    /// values that are maps are the maps themselves, not copies. An empty map for a single value.
    /// Callers must not modify the returned map or the maps in it.
    Map<String, @Nullable Object> mapView() {
        Map<?, ?> source = this.source;
        if (this.serialize == null && source != null) {
            // a key that isn't a string (e.g. a YAML key read as a number) is looked up by its text, as
            // getAsMap() does
            return MapUtils.withStringKeys(source);
        }
        return getAsMap();
    }

    /// What a writer gets of this data object: its value, or its map. The map of a data object that
    /// [owns][#owning(Map)] it and was not changed is handed on as it is, without the copy of
    /// [#getAsMap()]; the caller takes it over, so the data object must not be used afterwards.
    @Nullable
    Object writtenForm() {
        if (isSingleValue()) {
            return this.data;
        }
        Map<?, ?> source = this.source;
        if (!this.immutable && this.serialize == null && source != null) {
            return source;
        }
        return getAsMap();
    }

    /// Returns the held value by this data object. If it holds a map, the returned value is null.
    ///
    /// @return held object
    public @Nullable Object getAsObject() {
        return data;
    }

    /// Returns the held value by this data object. If it holds a map, the returned value is null.
    ///
    /// @param serializeBigIntegerAndBigDecimal whether to serialize the value to a primitive if it is
    ///   a [BigInteger] or [BigDecimal]
    /// @return held object
    /// @deprecated this method of "serializing" BigInteger and BigDecimal has caused problems in the past, and tends to
    /// lose precision. Natively most (and all of AnnotationConfig's config resolver modules) support writing/reading
    /// it, and AnnotationConfig passes them directly as they are (since 3.1.0). Use [#getAsObject()] which returns
    /// BigInteger and BigDecimal as they are.
    @Deprecated(since = "3.2.1")
    public @Nullable Object getAsObject(boolean serializeBigIntegerAndBigDecimal) {
        if (serializeBigIntegerAndBigDecimal) {
            if (data instanceof BigInteger integer) {
                return integer.intValueExact();
            }
            if (data instanceof BigDecimal decimal) {
                return decimal.doubleValue();
            }
        }
        return data;
    }

    /// Returns the held value by this data object as the specified `type`, if the held data is of
    /// that type. If it holds a map, the returned value is null.
    ///
    /// @param type the type to transform to
    /// @param <T> generic
    /// @return transformed type or null if data is null
    /// @throws IllegalArgumentException if the held data's type is not the specified type
    public <T> @Nullable T getAs(Class<T> type) {
        Object data = this.data;
        if (data == null) {
            return null;
        }
        if (!type.isInstance(data)) {
            throw new IllegalArgumentException(
                    "Cannot assign " + data.getClass().getName() + " data type to " + type.getName());
        }
        return type.cast(data);
    }

    /// Returns the held value by this data object as a [String].
    ///
    /// @return held string
    /// @see #getAsObject()
    public String getAsString() {
        return String.valueOf(data);
    }

    /// Returns the text of the single value held, without surrounding spaces, for the serializer of a type that is
    /// written as text. Unlike [#getAsString()], it returns `null` for no value, which an empty text is too, and
    /// rejects a section or a list.
    ///
    /// ```java
    /// String text = data.getSingleText();
    /// return text == null ? null : ZoneId.of(text);
    /// ```
    ///
    /// @return the text, `null` for no value
    /// @throws IllegalArgumentException if this data object holds a section or a list
    /// @since 3.2.1
    public @Nullable String getSingleText() {
        if (!isSingleValue()) {
            throw new IllegalArgumentException("expected a single value, got the section " + getAsMap());
        }
        if (data instanceof List<?>) {
            throw new IllegalArgumentException("expected a single value, got the list " + data);
        }
        String text = data == null ? "" : getAsString().trim();
        return text.isEmpty() ? null : text;
    }

    /// Returns the held value by this data object as an `int`, read as an `int` field reads it: a
    /// decimal, such as a `1.0` read by YAML, is cut at its decimal point.
    ///
    /// @return held int
    /// @throws NumberFormatException if the held value is no number
    /// @see #getAsObject()
    public int getAsInt() {
        return (Integer) number(int.class);
    }

    /// The held value as a field of `type` reads it, so the getters convert a value as fields do.
    private Object number(Class<?> type) {
        Object number = Scalars.read(this.data, type);
        if (number == null) {
            throw new NumberFormatException("Expected a number, got: " + data);
        }
        return number;
    }

    /// Returns the held value by this data object as a [Boolean]. `true`, `yes` and `on` are `true`,
    /// in any case, as YAML 1.1 reads them; anything else is `false`.
    ///
    /// @return held boolean
    /// @see #getAsObject()
    public boolean getAsBoolean() {
        // null for no value
        return Boolean.TRUE.equals(Scalars.readBoolean(this.data));
    }

    /// Returns the held value by this data object as a [Byte], read as a `byte` field reads it: a
    /// decimal is cut at its decimal point.
    ///
    /// @return held byte
    /// @throws NumberFormatException if the held value is no number or out of range
    /// @see #getAsObject()
    public byte getAsByte() {
        return (Byte) number(byte.class);
    }

    /// Returns the held value by this data object as a `char`: a [Character] as it is, and a one
    /// character string, which is how text formats store characters, as its character.
    ///
    /// @return held char
    /// @throws IllegalArgumentException if the held value is neither
    /// @see #getAsObject()
    public char getAsChar() {
        if (data instanceof Character character) {
            return character;
        }
        String text = getAsString();
        if (text.length() != 1) {
            throw new IllegalArgumentException("Expected a single character, got: " + text);
        }
        return text.charAt(0);
    }

    /// Returns the held value by this data object as a [Double], read as a `double` field reads it.
    ///
    /// @return held double
    /// @throws NumberFormatException if the held value is no number
    /// @see #getAsObject()
    public double getAsDouble() {
        return (Double) number(double.class);
    }

    /// Returns the held value by this data object as a [Float], read as a `float` field reads it.
    ///
    /// @return held float
    /// @throws NumberFormatException if the held value is no number
    /// @see #getAsObject()
    public float getAsFloat() {
        return (Float) number(float.class);
    }

    /// Returns the held value by this data object as a [Long], read as a `long` field reads it: a
    /// decimal is cut at its decimal point.
    ///
    /// @return held long
    /// @throws NumberFormatException if the held value is no number or out of range
    /// @see #getAsObject()
    public long getAsLong() {
        return (Long) number(long.class);
    }

    /// Returns the held value by this data object as a [Short], read as a `short` field reads it: a
    /// decimal is cut at its decimal point.
    ///
    /// @return held short
    /// @throws NumberFormatException if the held value is no number or out of range
    /// @see #getAsObject()
    public short getAsShort() {
        return (Short) number(short.class);
    }

    /// Returns the held value by this data object as a [BigDecimal].
    ///
    /// @return held big decimal
    /// @see #getAsObject()
    public BigDecimal getAsBigDecimal() {
        return (BigDecimal) number(BigDecimal.class);
    }

    /// Returns the held value by this data object as a [BigInteger], read as a `BigInteger` field
    /// reads it: a decimal is cut at its decimal point.
    ///
    /// @return held big integer
    /// @throws NumberFormatException if the held value is no number
    /// @see #getAsObject()
    public BigInteger getAsBigInteger() {
        return (BigInteger) number(BigInteger.class);
    }

    /// Returns the held value by this data object as a [List] of [Object]. If the held value isn't a
    /// list, this method will return null.
    ///
    /// The list is the one this data object holds, not a copy. In an immutable data object, such as
    /// the ones a [FieldTypeSerializer] reads from and a `@RawConfig` field gets, it is the list as
    /// it was read: the one in a map passed to `load`, or one that a YAML alias shares with another
    /// key. It must not be changed there; copy it first, or use [#getList(Class)], which returns a
    /// copy.
    ///
    /// @return list or null
    @SuppressWarnings("unchecked")
    public @Nullable List<@Nullable Object> getAsList() {
        return data instanceof List<?> list ? (List<@Nullable Object>) list : null;
    }

    /// Returns the held value by this data object as a [List] of the specified class type. If the
    /// held value isn't a list, this method will return null. Any values which aren't instances of
    /// the specified value class, `null` included, are skipped.
    ///
    /// @param valueClass the value class you want the list entries to be cast to
    /// @param <T> type needed
    /// @return list or null
    public <T> @Nullable List<T> getList(Class<T> valueClass) {
        List<@Nullable Object> base = getAsList();
        if (base == null) {
            return null;
        }
        List<T> ret = new ArrayList<>(base.size());
        for (Object val : base) {
            if (valueClass.isInstance(val)) {
                ret.add(valueClass.cast(val));
            }
        }
        return ret;
    }

    @Override
    public String toString() {
        if (isSingleValue()) {
            return "DataObject{value=" + data + ", immutable=" + immutable + "}";
        } else {
            return "DataObject{value=" + entries() + ", immutable=" + immutable + "}";
        }
    }

    @Override
    public boolean equals(@Nullable Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DataObject other) || other.isSingleValue() != this.isSingleValue()) {
            return false;
        }
        if (this.isSingleValue()) {
            return Objects.equals(other.data, this.data);
        }
        return Objects.equals(other.entries(), this.entries());
    }

    @Override
    public int hashCode() {
        Map<String, DataObject> entries = entries();
        int result = entries != null ? entries.hashCode() : 0;
        result = 31 * result + (data != null ? data.hashCode() : 0);
        return result;
    }

    /// The entries to change, created for an empty data object.
    ///
    /// @throws UnsupportedOperationException if this data object is immutable
    /// @throws IllegalArgumentException if it holds a single value
    private Map<String, DataObject> mutableEntries(String action) {
        if (immutable) {
            throw new UnsupportedOperationException("Cannot " + action + " in an immutable DataObject");
        }
        if (this.data != null) {
            throw new IllegalArgumentException("Cannot " + action + " in a DataObject which is single value");
        }
        // an owned map is wrapped first, as a change is made to the entries
        Map<String, DataObject> entries = entries();
        if (entries == null) {
            entries = new LinkedHashMap<>();
            this.serialize = entries;
        }
        return entries;
    }
}
