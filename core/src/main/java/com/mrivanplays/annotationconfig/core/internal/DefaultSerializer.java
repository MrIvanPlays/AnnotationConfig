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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import com.mrivanplays.annotationconfig.core.utils.Scalars;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.reflect.Array;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalQuery;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Writes and reads the values that have no serializer: scalars, enums, dates and times, lists, sets, arrays, maps,
/// records, custom data types and `@Polymorphic` values.
///
/// @hidden
@NullMarked
public final class DefaultSerializer implements FieldTypeSerializer<Object> {

    static final DefaultSerializer INSTANCE = new DefaultSerializer();

    public static FieldTypeSerializer<Object> get() {
        return INSTANCE;
    }

    /// What [#readScalar(Object,Scalars.Kind)] returns for a value it doesn't read.
    static final Object NOT_SCALAR = new Object();

    private static final SerializationAccess.Access ACCESS = SerializationAccess.get();

    private static final System.Logger LOGGER = System.getLogger("com.mrivanplays.annotationconfig.serialization");

    // no value: what readField returns for a field that keeps its value, and write for a value
    // written as nothing
    private static final Object NO_VALUE = new Object();

    /// The date and time types it writes and reads, as ISO text or as the native ones of a format.
    private static final Map<Class<?>, DateFormat> DATES = Map.of(
            OffsetDateTime.class,
                    new DateFormat(
                            DateTimeFormatter.ISO_OFFSET_DATE_TIME,
                            OffsetDateTime::from,
                            "a date and time with an offset, such as 2026-01-02T15:30:00+02:00"),
            LocalDateTime.class,
                    new DateFormat(
                            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
                            LocalDateTime::from,
                            "a date and time, such as 2026-01-02T15:30:00"),
            LocalDate.class,
                    new DateFormat(DateTimeFormatter.ISO_LOCAL_DATE, LocalDate::from, "a date, such as 2026-01-02"),
            LocalTime.class,
                    new DateFormat(DateTimeFormatter.ISO_LOCAL_TIME, LocalTime::from, "a time, such as 15:30:00"));

    /// @param example what is expected, for the error of text that can't be read
    private record DateFormat(DateTimeFormatter text, TemporalQuery<?> type, String example) {}

    private DefaultSerializer() {}

    /// Whether `type` is one of the date and time types, which are single values.
    static boolean isDate(Class<?> type) {
        return DATES.containsKey(type);
    }

    private static Object readDate(Class<?> type, Object raw) {
        if (type.isInstance(raw)) {
            return raw;
        }
        DateFormat format = DATES.get(type);
        if (raw instanceof Date date) {
            // what SnakeYAML reads an unquoted date as; one without an offset is in UTC
            return format.type().queryFrom(date.toInstant().atOffset(ZoneOffset.UTC));
        }
        try {
            return format.text().parse(raw.toString().trim(), format.type());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("expected " + format.example() + ", got '" + raw + "'", e);
        }
    }

    /// The field `fieldName` of `annotatedConfig`'s class or of a class it extends, as
    /// `FIND_PARENT_FIELDS` finds fields; `null` if there is none.
    private static @Nullable FieldInfo tryFindField(Object annotatedConfig, String fieldName) {
        for (Class<?> type = annotatedConfig.getClass();
                type != null && type != Object.class;
                type = type.getSuperclass()) {
            for (FieldInfo info : ClassInfo.of(type).fields()) {
                if (info.name().equals(fieldName)) {
                    return info;
                }
            }
        }
        return null;
    }

    /// `"'key': "` for the field the context is for, as errors of the writers name it.
    private static String keyPrefix(SerializationContext<?> context) {
        Optional<String> name = context.getName();
        if (name.isEmpty()) {
            return "";
        }
        Object annotatedConfig = context.getAnnotatedConfig();
        FieldInfo info = annotatedConfig != null ? tryFindField(annotatedConfig, name.get()) : null;
        return "'" + (info != null ? info.key() : name.get()) + "': ";
    }

    private static boolean findStaticFields(SerializationContext<?> context) {
        return context.getSettings().get(ACDefaultSettings.FIND_STATIC_FIELDS).orElse(false);
    }

    /// Whether `type` is a `Set`, which is read from a list and written as one.
    private static boolean isSet(Class<?> type) {
        return Set.class.isAssignableFrom(type);
    }

    /// The elements read for a field of the set type `setType`, in a set of that type: a
    /// `LinkedHashSet`, which keeps the order of the file, for `Set`, `HashSet` and `LinkedHashSet`,
    /// an `EnumSet` for an `EnumSet`, and a `TreeSet` for a `SortedSet`, `NavigableSet` or `TreeSet`.
    /// A repeated element is read once.
    private static Set<@Nullable Object> toSet(
            Class<?> setType, List<@Nullable Object> elements, SerializationContext<?> context) {
        try {
            if (setType.isAssignableFrom(LinkedHashSet.class)) {
                return new LinkedHashSet<>(elements);
            }
            if (EnumSet.class.isAssignableFrom(setType)) {
                Class<?> elementType = listElementType(context);
                if (!elementType.isEnum()) {
                    throw new IllegalArgumentException(
                            keyPrefix(context) + "Can't read an EnumSet of " + elementType.getName());
                }
                return enumSet(elementType, elements);
            }
            if (setType.isAssignableFrom(TreeSet.class)) {
                return new TreeSet<>(elements);
            }
        } catch (NullPointerException | ClassCastException e) {
            // a null element, or elements that are not comparable
            throw new IllegalArgumentException(
                    keyPrefix(context)
                            + "Can't read "
                            + elements
                            + " as a "
                            + setType.getSimpleName()
                            + (e instanceof NullPointerException
                                    ? ": it can't hold null"
                                    : ": its elements are not comparable"),
                    e);
        }
        throw new IllegalArgumentException(keyPrefix(context)
                + "Can't read a "
                + setType.getName()
                + "; declare the field as a Set, HashSet, LinkedHashSet, SortedSet, NavigableSet,"
                + " TreeSet or EnumSet");
    }

    /// The elements, of the enum type `enumType`, in an `EnumSet`.
    @SuppressWarnings({"unchecked", "rawtypes"}) // the type was checked to be an enum
    private static Set<@Nullable Object> enumSet(Class<?> enumType, List<@Nullable Object> elements) {
        EnumSet set = EnumSet.noneOf((Class<Enum>) enumType);
        set.addAll(elements);
        return set;
    }

    /// The `@Polymorphic` that applies to a value of `type`: the one on the field (`annotations`),
    /// else the one on the declaration of `type`. On a list or array field, the field's annotation
    /// applies to the elements, see [AnnotationAccessor#element(int)].
    static @Nullable PolymorphicInfo polymorphic(Class<?> type, AnnotationAccessor annotations) {
        if (FieldInfo.holdsElements(type)) {
            return null;
        }
        return annotations
                .getAnnotation(Polymorphic.class)
                .map(polymorphic -> PolymorphicInfo.of(polymorphic, type))
                .orElseGet(() -> PolymorphicInfo.ofType(type));
    }

    /// The value the context's field holds: its default value, or the field of the annotated config
    /// the context names; `null` if there is none.
    private static @Nullable Object currentValue(SerializationContext<Object> context) {
        Optional<Object> defaultValue;
        try {
            defaultValue = context.getDefaultValue();
        } catch (IllegalStateException e) {
            LOGGER.log(System.Logger.Level.ERROR, "Field became inaccessible, will be set to null", e);
            return null;
        }
        if (defaultValue.isPresent()) {
            return defaultValue.get();
        }
        if (context.originatesFromField()) {
            return null;
        }
        Object annotatedConfig = context.getAnnotatedConfig();
        Optional<String> name = context.getName();
        if (annotatedConfig == null || name.isEmpty()) {
            return null;
        }
        FieldInfo orig = tryFindField(annotatedConfig, name.get());
        if (orig == null) {
            return null;
        }
        try {
            return orig.ensureAccessible().get(annotatedConfig);
        } catch (IllegalAccessException e) {
            LOGGER.log(System.Logger.Level.ERROR, "Field became inaccessible, will be set to null", e);
            return null;
        }
    }

    /// `value` written by `serializer`, as the writers take it (see [#written(DataObject,FieldTypeSerializer)]);
    /// [#NO_VALUE] if it writes nothing (an empty data object), which leaves the element, map entry or
    /// field out.
    ///
    /// @throws NullPointerException if the serializer returns `null`
    private static @Nullable Object writtenBy(
            FieldTypeSerializer<Object> serializer,
            Object value,
            SerializationContext<Object> context,
            AnnotationAccessor annotations) {
        DataObject serialized = serializer.serialize(value, context, annotations);
        //noinspection ConstantValue: a serializer written in Java can still return null
        if (serialized == null) {
            // the message is built only here: this runs for every value written
            throw new NullPointerException("Expected DataObject, but got null ; "
                    + context.getName()
                            .map(name -> "Field: " + name + " ; Field type: ")
                            .orElse("Serialized type: ")
                    + context.getClassType().getName());
        }
        // Keep an empty map or list in a record or data type, just as in a config.
        return serialized.isEmpty() && !(serializer == INSTANCE && value instanceof Map) && !isEmptyIterable(value)
                ? NO_VALUE
                : written(serialized, serializer);
    }

    /// Whether `value` is a list, or anything else that is iterated, without elements. Its serializer can write
    /// it as an empty section, as that of a `SectionObjectList` does, which is a value and not left out.
    static boolean isEmptyIterable(Object value) {
        return value instanceof Iterable<?> elements && !elements.iterator().hasNext();
    }

    /// The context of a field of a custom data type or record, which holds `value`.
    private static SerializationContext<Object> fieldContext(
            FieldInfo info, Object value, SerializationContext<?> context) {
        return ACCESS.contextForField(info.field(), value, context.getAnnotatedConfig(), context.getSettings());
    }

    /// The written form of `serialized`, which `by` returned: its value, or its map. The map of a
    /// data object this serializer made is handed on as it is, as nothing else holds it; a map from
    /// another serializer is copied, as that serializer may keep its data object.
    static @Nullable Object written(DataObject serialized, FieldTypeSerializer<?> by) {
        if (serialized.isSingleValue()) {
            return serialized.getAsObject();
        }
        return by == INSTANCE ? ACCESS.writtenForm(serialized) : serialized.getAsMap();
    }

    /// What [#deserialize(DataObject,SerializationContext,AnnotationAccessor)] reads from `raw` for a
    /// type of `kind`, if it reads it as a scalar: `raw` is `null` or not a map, and the type is a
    /// scalar type or a supertype of one. [#NOT_SCALAR] otherwise. Fields and elements are read this
    /// way first, which skips the data object and the context that `deserialize` takes; it must stay
    /// in step with the start of `deserialize`.
    static @Nullable Object readScalar(@Nullable Object raw, Scalars.Kind kind) {
        if (raw == null) {
            return null;
        }
        // an enum's kind is NONE: it is no supertype of a scalar type
        return kind.scalar() && !(raw instanceof Map) ? Scalars.read(raw, kind) : NOT_SCALAR;
    }

    /// Whether every value of the field `info` is handed to the writers as it is, as
    /// [#serialize(Object,SerializationContext,AnnotationAccessor)] gives it: the field is declared as a
    /// scalar type, and `serializer`, which writes it, is the default one. Skips the data object and the
    /// context that `serialize` takes.
    static boolean writesAsIs(FieldInfo info, FieldTypeSerializer<?> serializer) {
        return serializer == INSTANCE && info.kind().converts();
    }

    private static final ClassValue<Object[]> ENUM_CONSTANTS = new ClassValue<>() {
        @Override
        protected Object[] computeValue(Class<?> type) {
            return type.getEnumConstants();
        }
    };

    /// The enum constant or date read from `raw`, a single value; `null` for an empty one, which is no value as
    /// an empty number is.
    private static @Nullable Object readEnumOrDate(Class<?> type, @Nullable Object raw) {
        if (raw == null || (raw instanceof String text && text.isBlank())) {
            return null;
        }
        return type.isEnum() ? deserializeEnum(type, raw.toString().trim()) : readDate(type, raw);
    }

    private static Object deserializeEnum(Class<?> enumType, String value) {
        Object match = null;
        for (Object constant : ENUM_CONSTANTS.get(enumType)) {
            String name = ((Enum<?>) constant).name();
            if (name.equals(value)) {
                return constant;
            }
            // values are written in lower case, so the first match ignoring case is taken if none is exact
            if (match == null && name.equalsIgnoreCase(value)) {
                match = constant;
            }
        }
        if (match == null) {
            throw new IllegalArgumentException("Unknown value '" + value + "' for enum " + enumType.getName()
                    + "; expected one of " + writtenNames(enumType));
        }
        return match;
    }

    private static final ClassValue<List<String>> ENUM_NAMES = new ClassValue<>() {
        @Override
        protected List<String> computeValue(Class<?> type) {
            // name() rather than toString(), which may be overridden to return anything
            List<String> names = Arrays.stream(type.getEnumConstants())
                    .map(constant -> ((Enum<?>) constant).name())
                    .toList();
            return names.stream()
                    .map(name -> names.stream().filter(name::equalsIgnoreCase).count() > 1
                            ? name
                            : name.toLowerCase(Locale.ROOT))
                    .toList();
        }
    };

    /// The constants of the enum `type` as they are written as values, by their ordinal: in lower case,
    /// except those whose names differ only by case, such as `VIP` and `vip`, which keep theirs.
    static List<String> writtenNames(Class<?> type) {
        return ENUM_NAMES.get(type);
    }

    /// The element class of the context's `List<X>` or `Set<X>`; `Object` when it is raw.
    private static Class<?> listElementType(SerializationContext<?> context) {
        return TypeUtils.rawClass(listElementGenericType(context));
    }

    /// The element type of the context's `List<X>` or `Set<X>`, with its own type arguments, so that
    /// the elements of a `List<List<Integer>>` are read as lists of integers; `Object` when it is raw.
    private static Type listElementGenericType(SerializationContext<?> context) {
        Type element = TypeUtils.typeArgument(context.getGenericType(), 0);
        return element != null ? element : Object.class;
    }

    /// A list or array read from a config as a list, an empty string as an empty list (so that
    /// `names: ''` is no elements. `.properties` reads back the empty list it writes as `names=`),
    /// and any other single value as a 1 element list.
    private static List<?> asList(Object source) {
        if (isEmptyText(source)) {
            return List.of();
        }
        if (source instanceof List<?> list) {
            return list;
        }
        if (source instanceof Object[] array) {
            return Arrays.asList(array);
        }
        if (source.getClass().isArray()) {
            int length = Array.getLength(source);
            List<@Nullable Object> list = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                list.add(Array.get(source, i));
            }
            return list;
        }
        return Collections.singletonList(source);
    }

    /// Whether `value`, read for a list, set, array or map field, is an empty string, which is no
    /// elements or entries in every format. Not blank text: `' '` is one element.
    private static boolean isEmptyText(@Nullable Object value) {
        return value instanceof String text && text.isEmpty();
    }

    /// The component type of the context's array type, with its own type arguments: `List<String>` for
    /// `List<String>[]`.
    private static Type componentType(SerializationContext<?> context) {
        Type component = TypeUtils.componentType(context.getGenericType());
        return component != null ? component : context.getClassType().getComponentType();
    }

    /// Whether `type` is an array of a scalar type, which is read and written as a whole.
    private static boolean isScalarArray(Class<?> type) {
        return type.isArray() && Scalars.kind(type.getComponentType()).converts();
    }

    /// The map read from the section `data` for a field of the map type `mapType`, or an empty one from an
    /// empty string, as that is no elements in a list, set or array.
    private static Map<?, ?> readMap(
            DataObject data, Class<?> mapType, SerializationContext<?> context, AnnotationAccessor annotations) {
        if (data.isSingleValue() && !isEmptyText(data.getAsObject())) {
            throw new IllegalArgumentException(keyPrefix(context) + "Can't read " + data.getAsObject() + " as a "
                    + mapType.getName() + ": it needs a section");
        }
        // also an empty map; the field gets its own copy
        Map<String, @Nullable Object> values = data.isSingleValue() ? new LinkedHashMap<>() : data.getAsMap();
        readMapValues(values, context, annotations);
        Elements keys = Elements.ofKeys(context, annotations);
        if (keys == null && mapType.isAssignableFrom(LinkedHashMap.class)) {
            return values;
        }
        return putAll(values, keys, newMap(mapType, context), mapType, context);
    }

    /// Puts `values` into `map`, a new map for a field of the map type `mapType`, under the keys that
    /// `keys` reads, or the same ones if it is `null`.
    private static Map<?, ?> putAll(
            Map<String, @Nullable Object> values,
            @Nullable Elements keys,
            Map<@Nullable Object, @Nullable Object> map,
            Class<?> mapType,
            SerializationContext<?> context) {
        for (Map.Entry<String, @Nullable Object> entry : values.entrySet()) {
            Object key = keys == null ? entry.getKey() : keys.readKey(entry.getKey(), context, map.isEmpty());
            Object value = entry.getValue();
            if (value == null && map instanceof ConcurrentHashMap) {
                throw new IllegalArgumentException(keyPrefix(context) + "Can't read " + values + " as a "
                        + mapType.getSimpleName() + ": it can't hold null");
            }
            boolean repeated;
            try {
                repeated = map.containsKey(key);
                map.put(key, value);
            } catch (ClassCastException e) {
                throw new IllegalArgumentException(
                        keyPrefix(context) + "Can't read " + values + " as a " + mapType.getSimpleName()
                                + ": its keys are not comparable",
                        e);
            }
            if (repeated) {
                throw new IllegalArgumentException(keyPrefix(context) + "The key '" + entry.getKey()
                        + "' is repeated: another key is read as " + key + " too");
            }
        }
        return map;
    }

    /// An empty map for a field of the map type `mapType`: a `LinkedHashMap`, which keeps the order of the
    /// file, for `Map`, `HashMap` and `LinkedHashMap`, an `EnumMap` for an `EnumMap`, a `TreeMap` for a
    /// `SortedMap`, `NavigableMap` or `TreeMap`, and a `ConcurrentHashMap` for a `ConcurrentMap` or
    /// `ConcurrentHashMap`.
    @SuppressWarnings({"unchecked", "rawtypes"}) // the type was checked to be an enum
    private static Map<@Nullable Object, @Nullable Object> newMap(Class<?> mapType, SerializationContext<?> context) {
        if (mapType.isAssignableFrom(LinkedHashMap.class)) {
            return new LinkedHashMap<>();
        }
        if (mapType == EnumMap.class) {
            Type type = TypeUtils.typeArgument(context.getGenericType(), 0);
            Class<?> keyType = type == null ? Object.class : TypeUtils.rawClass(type);
            if (!keyType.isEnum()) {
                throw new IllegalArgumentException(
                        keyPrefix(context) + "Can't read an EnumMap of " + keyType.getName());
            }
            return new EnumMap(keyType);
        }
        if (mapType.isAssignableFrom(TreeMap.class)) {
            return new TreeMap<>();
        }
        if (mapType.isAssignableFrom(ConcurrentHashMap.class)) {
            return new ConcurrentHashMap<>();
        }
        throw new IllegalArgumentException(keyPrefix(context)
                + "Can't read a "
                + mapType.getName()
                + "; declare the field as a Map, HashMap, LinkedHashMap, SortedMap, NavigableMap, TreeMap,"
                + " EnumMap, ConcurrentMap or ConcurrentHashMap");
    }

    /// Reads the values of `map`, read for a `Map<K, V>` field, as `V`, as the elements of a list are read. Those
    /// of a raw map or a `Map<K, Object>` are kept as they were read.
    ///
    /// @throws IllegalArgumentException if one can't be read
    private static void readMapValues(
            Map<String, @Nullable Object> map, SerializationContext<?> context, AnnotationAccessor annotations) {
        Elements values = Elements.ofMap(context, annotations);
        if (values != null && (values.context.getClassType() != Object.class || values.serialized())) {
            map.replaceAll(values::readValueOf);
        }
    }

    @Override
    public @Nullable Object deserialize(
            DataObject data, SerializationContext<Object> context, AnnotationAccessor annotations) {
        Class<?> fieldType = context.getClassType();
        boolean singleValue = data.isSingleValue();
        Object dataRaw = data.getAsObject();
        if (singleValue && dataRaw == null) {
            return null;
        }
        // also Object, Number, ...: they have no reader, so they get the value as read
        if (singleValue && !fieldType.isEnum()) {
            Scalars.Kind kind = Scalars.kind(fieldType);
            if (kind.scalar()) {
                return Scalars.read(dataRaw, kind);
            }
        }
        if (fieldType.isAssignableFrom(DataObject.class)) {
            return data;
        }
        boolean map = Map.class.isAssignableFrom(fieldType);
        if (!map
                && (fieldType.isArray()
                        || Collection.class.isAssignableFrom(fieldType)
                        || fieldType.isAssignableFrom(List.class))) {
            // an empty string is no elements, any other single value or a section is one element
            List<?> read = asList(singleValue ? dataRaw : ACCESS.mapView(data));
            return fieldType.isArray()
                    ? readArray(read, fieldType, context, annotations)
                    : readList(read, fieldType, context, annotations);
        }
        PolymorphicInfo polymorphic = polymorphic(fieldType, annotations);
        if (polymorphic != null) {
            return readPolymorphic(polymorphic, data, context, null);
        }
        if (map) {
            return readMap(data, fieldType, context, annotations);
        }
        // a section has the keys of its fields, also with one field
        return readValue(
                data,
                fieldType,
                context,
                annotations.hasAnnotation(ConfigObject.class) && !isBareSection(data, context),
                null);
    }

    /// Whether `data`, read for a `@ConfigObject` field of a data type, is the section of the only field of its
    /// type, without that field's key: 3.2.0 wrote it so. Only the value of a map or an object is a section.
    private static boolean isBareSection(DataObject data, SerializationContext<Object> context) {
        Map<String, @Nullable Object> section = ACCESS.mapView(data);
        if (section.isEmpty()) {
            return false;
        }
        Object current = currentValue(context);
        Class<?> type = current != null ? current.getClass() : context.getClassType();
        List<FieldInfo> fields = type.isRecord()
                ? ClassInfo.of(type).record().components()
                : ClassInfo.of(type).dataFields(findStaticFields(context));
        if (fields.size() != 1) {
            return false;
        }
        FieldInfo field = fields.getFirst();
        return !field.kind().scalar() && !FieldInfo.holdsElements(field.type()) && !section.containsKey(field.key());
    }

    /// The record of the type of `context` read from `values`, a section of a config. Its options have the keys
    /// a dump writes them with, by the key resolver, as those of any section.
    static @Nullable Object readSection(Map<String, @Nullable Object> values, SerializationContext<Object> context) {
        KeyResolver keys = context.getSettings().getOrThrow(ACDefaultSettings.KEY_RESOLVER);
        return readValue(new DataObject(values, true), context.getClassType(), context, true, keys);
    }

    /// The enum constant, object or record of the type `fieldType` read from `data`. Not part of
    /// [#deserialize(DataObject,SerializationContext,AnnotationAccessor)], so that it stays
    /// small enough for the JIT to inline it into the loops that call it (325 bytes of bytecode):
    /// only then can it leave out the data object and context those create for every value read.
    ///
    /// @param section whether a type with one field is read from a section with the field's key, and not
    ///   also from the bare value of its field
    /// @param keys finds the options of a section of a config; `null` for any other value, whose keys are
    ///   taken as they are, also dotted ones
    private static @Nullable Object readValue(
            DataObject data,
            Class<?> fieldType,
            SerializationContext<Object> context,
            boolean section,
            @Nullable KeyResolver keys) {
        // read only: the maps in it are the read maps themselves, not copies
        Map<String, @Nullable Object> dataMap = ACCESS.mapView(data);
        if (!data.isSingleValue()) {
            rejectSectionForScalar(dataMap, fieldType, context);
        }
        // every field is missing from an empty section, so it is read as any other section
        if (dataMap.isEmpty() && (data.isSingleValue() || !section)) {
            return fieldType.isEnum() || isDate(fieldType)
                    ? readEnumOrDate(fieldType, data.getAsObject())
                    : readOneFieldType(data, context);
        }
        return fieldType.isRecord()
                ? readRecord(fieldType, dataMap, context, section, keys)
                : readObject(dataMap, context, section, keys);
    }

    /// The section to read a type with `fields` from. A type with one field is written as the bare value
    /// of that field, which is a section itself for a map or data type: `dataMap` is then the field's,
    /// unless it has the field's key. A map can have that key itself. Only a section with just that
    /// key and a value a map can be read from is taken as the explicit form.
    private static Map<String, @Nullable Object> withFieldKey(
            List<FieldInfo> fields, Map<String, @Nullable Object> dataMap) {
        if (fields.size() != 1) {
            return dataMap;
        }
        FieldInfo info = fields.getFirst();
        if (!writtenAsSection(info.type())) {
            return dataMap;
        }
        if (dataMap.containsKey(info.key())) {
            if (!Map.class.isAssignableFrom(info.type()) || Serializers.of(info) != INSTANCE) {
                return dataMap;
            }
            Object value = dataMap.get(info.key());
            if (dataMap.size() == 1 && (value == null || value instanceof Map || isEmptyText(value))) {
                return dataMap;
            }
        }
        return Collections.singletonMap(info.key(), dataMap);
    }

    /// Whether a value of `type` can be written as a section.
    static boolean writtenAsSection(Class<?> type) {
        return type == Object.class
                || !(Scalars.holdsScalars(type)
                        || type.isEnum()
                        || isDate(type)
                        || type.isArray()
                        || Collection.class.isAssignableFrom(type));
    }

    /// Fails for a section read as a scalar or enum. A supertype of a scalar type, such as `Comparable`, is
    /// only one if the field doesn't hold an object, which the section is read into.
    ///
    /// @throws IllegalArgumentException if `section` can't be read as a `type`
    private static void rejectSectionForScalar(
            Map<String, @Nullable Object> section, Class<?> type, SerializationContext<Object> context) {
        boolean scalar = Scalars.kind(type).scalar();
        if (scalar) {
            Object current = currentValue(context);
            scalar = current == null || Scalars.kind(current.getClass()).scalar();
        }
        if (scalar || type.isEnum() || isDate(type)) {
            throw new IllegalArgumentException(
                    "Can't read the section " + section + " as a " + type.getName() + ": it needs a single value");
        }
    }

    /// The array of the type `fieldType` with the elements `read`.
    private static Object readArray(
            List<?> read, Class<?> fieldType, SerializationContext<?> context, AnnotationAccessor annotations) {
        Class<?> type = fieldType.getComponentType();
        Object array = Array.newInstance(type, read.size());
        if (read.isEmpty()) {
            return array;
        }
        Elements elements = Elements.of(componentType(context), context, annotations.element(0));
        for (int i = 0; i < read.size(); i++) {
            Object element = elements.readElement(read.get(i), i);
            if (element == null && type.isPrimitive()) {
                throw new IllegalArgumentException("No value for element " + i + " of " + type.getName() + " array");
            }
            Array.set(array, i, element);
        }
        return array;
    }

    /// The list, or set for a set field, read from `read` for a field of the type `fieldType`.
    private static Object readList(
            List<?> read, Class<?> fieldType, SerializationContext<?> context, AnnotationAccessor annotations) {
        List<@Nullable Object> ret = new ArrayList<>(read.size());
        if (!read.isEmpty()) {
            Elements elements = Elements.of(listElementGenericType(context), context, annotations.element(0));
            for (Object o : read) {
                ret.add(elements.readElement(o, ret.size()));
            }
        }
        return isSet(fieldType) ? toSet(fieldType, ret, context) : toList(fieldType, ret, context);
    }

    /// The elements read for a field of the type `listType` in a list of that type: `elements` itself, an
    /// `ArrayList`, or a `LinkedList` for a `LinkedList`, `Deque` or `Queue`.
    private static Collection<@Nullable Object> toList(
            Class<?> listType, List<@Nullable Object> elements, SerializationContext<?> context) {
        if (listType.isInstance(elements)) {
            return elements;
        }
        if (listType.isAssignableFrom(LinkedList.class)) {
            return new LinkedList<>(elements);
        }
        throw new IllegalArgumentException(keyPrefix(context)
                + "Can't read a "
                + listType.getName()
                + "; declare the field as a List, ArrayList or LinkedList");
    }

    /// A value of the context's type, a type with exactly one field, whose field is read from `data`: a
    /// single value or an empty section.
    private static Object readOneFieldType(DataObject data, SerializationContext<Object> context) {
        Class<?> type = context.getClassType();
        String action = "read " + data + " as";
        if (type.isRecord()) {
            FieldInfo component = onlyField(type, ClassInfo.of(type).record().components(), action);
            return readRecord(
                    type, Collections.singletonMap(component.key(), bareValue(data, component)), context, true, null);
        }
        Object instance = instanceFor(context);
        FieldInfo info = onlyField(
                instance.getClass(), ClassInfo.of(instance.getClass()).dataFields(findStaticFields(context)), action);
        // its value is read as the value of a field of an object is: one read as no value keeps the
        // field's value with USE_DEFAULT_VALUE, as a primitive one always does
        setField(
                info,
                instance,
                readField(info, instance, bareValue(data, info), context, nullReadHandle(context), null));
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// The value of the one field `info` in `data`, see [#readOneFieldType]: an empty section is an empty
    /// one of the field, if it can be a section, and else no value.
    private static @Nullable Object bareValue(DataObject data, FieldInfo info) {
        return data.isSingleValue() || !writtenAsSection(info.type()) ? data.getAsObject() : ACCESS.mapView(data);
    }

    /// The one field of `fields`, the fields of the class `type`, through which it is read from and
    /// written as a bare value.
    ///
    /// @param action what can't be done without it, for the error: "read 5 as", "write"
    /// @throws IllegalArgumentException if the class has no field, or more than one
    private static FieldInfo onlyField(Class<?> type, List<FieldInfo> fields, String action) {
        String problem = fields.isEmpty()
                ? "it has no fields"
                : fields.size() > 1 ? "it has more than one field, so it needs a section" : null;
        if (problem != null) {
            throw new IllegalArgumentException("Can't " + action + " a " + type.getName() + ": " + problem);
        }
        return fields.getFirst();
    }

    /// The record of the type `type` read from the section `data`.
    ///
    /// @param section see [#readValue]
    /// @param keys see [#readValue]
    private static Object readRecord(
            Class<?> type,
            Map<String, @Nullable Object> data,
            SerializationContext<Object> context,
            boolean section,
            @Nullable KeyResolver keys) {
        ClassInfo.RecordInfo record = ClassInfo.of(type).record();
        NullReadHandleOption nullReadHandle = nullReadHandle(context);
        List<FieldInfo> components = record.components();
        Map<String, @Nullable Object> dataMap = section ? data : withFieldKey(components, data);
        @Nullable Object[] ctorValues = new @Nullable Object[components.size()];
        Object current = currentValue(context);
        for (int i = 0; i < components.size(); i++) {
            FieldInfo component = components.get(i);
            Object read;
            try {
                read = readOption(component, null, current, dataMap, context, nullReadHandle, keys);
            } catch (RuntimeException e) {
                throw inField(component, data, dataMap, keys, e);
            }
            if (read == NO_VALUE) {
                // its value in the record the field holds, as a field of an object keeps its value
                read = current != null ? component.get(current) : null;
            }
            ctorValues[i] = read;
        }
        Object instance = record.newInstance(ctorValues);
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// A value of the context's type, a custom data type, whose fields are read from the section
    /// `data`.
    ///
    /// @param section see [#readValue]
    /// @param keys see [#readValue]
    private static Object readObject(
            Map<String, @Nullable Object> data,
            SerializationContext<Object> context,
            boolean section,
            @Nullable KeyResolver keys) {
        NullReadHandleOption nullReadHandle = nullReadHandle(context);
        Object instance = instanceFor(context);
        List<FieldInfo> fields = ClassInfo.of(instance.getClass()).dataFields(findStaticFields(context));
        Map<String, @Nullable Object> dataMap = section ? data : withFieldKey(fields, data);
        for (FieldInfo info : fields) {
            if (!info.ignored()) {
                Object read;
                try {
                    read = readOption(info, instance, instance, dataMap, context, nullReadHandle, keys);
                } catch (RuntimeException e) {
                    throw inField(info, data, dataMap, keys, e);
                }
                setField(info, instance, read);
            }
        }
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// `failure`, which reading the field `info` failed with, with the field's key; as it is if the file doesn't
    /// have that key, as `data` is the bare value of the field (see [#withFieldKey]).
    private static RuntimeException inField(
            FieldInfo info,
            Map<String, @Nullable Object> data,
            Map<String, @Nullable Object> dataMap,
            @Nullable KeyResolver keys,
            RuntimeException failure) {
        if (data != dataMap) {
            return failure;
        }
        Object raw = null;
        try {
            raw = keys == null ? data.get(info.key()) : keys.unbox(info.key(), data);
        } catch (RuntimeException e) {
            // is the failure itself: a dotted key below a value that is no section
        }
        return NestedReadException.at("." + info.key(), raw, failure);
    }

    /// The value of the field `info` of an object or record read from its section `dataMap`: all of it
    /// for the `@RawConfig` field. [#NO_VALUE] when the field keeps its value. As for the options of a
    /// config, one missing from the file does, with every null read handler, and so does one read as
    /// null; an empty value is no value, which `SET_NULL` sets.
    ///
    /// @param instance the object, `null` for a record
    /// @param current the object, or the record the field held, if any
    /// @param keys see [#readValue]
    private static @Nullable Object readOption(
            FieldInfo info,
            @Nullable Object instance,
            @Nullable Object current,
            Map<String, @Nullable Object> dataMap,
            SerializationContext<?> context,
            NullReadHandleOption nullReadHandle,
            @Nullable KeyResolver keys) {
        if (info.rawConfig()) {
            return new DataObject(dataMap, true);
        }
        Object raw = keys == null ? dataMap.get(info.key()) : keys.unbox(info.key(), dataMap);
        if (raw == null) {
            UnreadValues.check(info, current, context.getSettings());
            return NO_VALUE;
        }
        return readField(info, instance, raw, context, nullReadHandle, keys);
    }

    /// The value of the field `info` of `instance` (`null` for a record component) read from `raw`:
    /// by the scalar readers when the default serializer reads it, else by its serializer, then
    /// checked by its rules. [#NO_VALUE] when the field keeps its value: it is read as no value and
    /// `NULL_READ_HANDLER` is `USE_DEFAULT_VALUE` or it is primitive, or a rule keeps the default.
    ///
    /// @param keys see [#readValue]
    /// @throws IllegalArgumentException if it is read as no value and has `@RejectNull`, or
    ///   `NULL_READ_HANDLER` is `FAIL`
    private static @Nullable Object readField(
            FieldInfo info,
            @Nullable Object instance,
            @Nullable Object raw,
            SerializationContext<?> context,
            NullReadHandleOption nullReadHandle,
            @Nullable KeyResolver keys) {
        FieldTypeSerializer<Object> serializer = Serializers.of(info);
        Object read = serializer == INSTANCE ? readScalar(raw, info.kind()) : NOT_SCALAR;
        if (read == NOT_SCALAR) {
            DataObject data = new DataObject(raw, true);
            SerializationContext<Object> fieldContext =
                    SerializationContext.ofField(info.ensureAccessible(), instance, context.getSettings());
            read = keys != null && info.configObject()
                    ? readInnerSection(info, data, fieldContext, keys)
                    : serializer.deserialize(data, fieldContext, info.accessor());
        }
        if (read == null
                && (!FieldValidation.checkNullRead(info, nullReadHandle)
                        || info.type().isPrimitive())) {
            return NO_VALUE;
        }
        // @Min, @Max and custom annotations, as for the fields of a config
        return FieldValidation.validate(info, info.key(), read, context.getSettings()) ? read : NO_VALUE;
    }

    /// The value of the `@ConfigObject` or `@Polymorphic` field `info` of a section, read from `data`: a dump
    /// writes it as a section of the config too.
    private static @Nullable Object readInnerSection(
            FieldInfo info, DataObject data, SerializationContext<Object> context, KeyResolver keys) {
        PolymorphicInfo polymorphic = info.polymorphic();
        if (polymorphic != null) {
            return readPolymorphic(polymorphic, data, context, keys);
        }
        if (data.isSingleValue()) {
            throw info.needsSection(info.key(), data.getAsObject());
        }
        return readValue(data, info.type(), context, true, keys);
    }

    /// Sets the field `info` of `instance` to `value`, unless it is [#NO_VALUE].
    private static void setField(FieldInfo info, Object instance, @Nullable Object value) {
        if (value != NO_VALUE) {
            info.set(instance, value);
        }
    }

    private static NullReadHandleOption nullReadHandle(SerializationContext<?> context) {
        return context.getSettings().getOrThrow(ACDefaultSettings.NULL_READ_HANDLER);
    }

    /// How the elements of a list, set or array, or the values of a map, are read and written: found
    /// once for all of them.
    ///
    /// @param kind the kind of their type if the default serializer reads them, which reads a scalar by
    ///   its reader, as a parser may read small numbers as `Integer` even for a `List<Long>`; else
    ///   [Scalars.Kind#NONE], as any other serializer reads every value, also a scalar
    private record Elements(
            Scalars.Kind kind,
            FieldTypeSerializer<Object> serializer,
            SerializationContext<Object> context,
            AnnotationAccessor annotations) {

        /// The elements, of `type` and with `annotations`, of the value of `context`. Their serializer is
        /// the one a `@Serializer` names where their type is used (`List<@Serializer(...) Foo>`), else on
        /// its declaration, which with a `@Polymorphic` writes and reads the sections of the
        /// implementations, see [PolymorphicSerializer]; else the one registered for `type` or its
        /// class, else the default serializer.
        ///
        /// @throws IllegalArgumentException if a `@Serializer` can't be created
        static Elements of(Type type, SerializationContext<?> context, AnnotationAccessor annotations) {
            Class<?> raw = TypeUtils.rawClass(type);
            Scalars.Kind kind = Scalars.kind(raw);
            FieldTypeSerializer<Object> named = Serializers.ofElement(raw, annotations);
            FieldTypeSerializer<Object> serializer = named != null
                    ? Serializers.polymorphic(polymorphic(raw, annotations), named)
                    : Serializers.registeredForElement(type, raw, kind);
            return new Elements(
                    serializer == INSTANCE ? kind : Scalars.Kind.NONE,
                    serializer,
                    SerializationContext.of(raw, type, context.getAnnotatedConfig(), context.getSettings()),
                    annotations);
        }

        /// The values of the map of `context`, which has `annotations`; `null` if the map is raw.
        static @Nullable Elements ofMap(SerializationContext<?> context, AnnotationAccessor annotations) {
            Type type = TypeUtils.typeArgument(context.getGenericType(), 1);
            return type == null ? null : of(type, context, annotations.element(1));
        }

        /// The keys of the map of `context`, which has `annotations`; `null` if they stay text: the map is
        /// raw, or its keys are of the type `String` or a supertype of it, such as `Object`.
        static @Nullable Elements ofKeys(SerializationContext<?> context, AnnotationAccessor annotations) {
            Type type = TypeUtils.typeArgument(context.getGenericType(), 0);
            if (type == null) {
                return null;
            }
            Elements keys = of(type, context, annotations.element(0));
            return keys.serializer == INSTANCE && keys.context.getClassType().isAssignableFrom(String.class)
                    ? null
                    : keys;
        }

        /// Whether the writers can't take them as they are, or the elements in them, at any depth
        /// (`Map<K, List<@Serializer(...) V>>`): another serializer than the default one reads and writes
        /// them, or they are enums, records or custom data types, or maps whose keys aren't text or that
        /// aren't read as a `LinkedHashMap`.
        boolean serialized() {
            // a type variable can be in its own bound (`T extends List<T>`), so a type can come again
            Set<Type> seen = new HashSet<>();
            Elements elements = this;
            while (elements != null && seen.add(elements.context.getGenericType())) {
                Class<?> type = elements.context.getClassType();
                boolean map = Map.class.isAssignableFrom(type);
                if (elements.serializer != INSTANCE
                        || (map
                                ? !type.isAssignableFrom(LinkedHashMap.class)
                                        || ofKeys(elements.context, elements.annotations) != null
                                : !elements.kind.scalar() && !FieldInfo.holdsElements(type))) {
                    return true;
                }
                elements = elements.nested();
            }
            return false;
        }

        /// The elements of each of these, if they are lists, sets, arrays or maps; `null` for anything
        /// else, and for raw maps.
        private @Nullable Elements nested() {
            Class<?> type = this.context.getClassType();
            if (Map.class.isAssignableFrom(type)) {
                return ofMap(this.context, this.annotations);
            }
            if (!FieldInfo.holdsElements(type)) {
                return null;
            }
            Type element = type.isArray() ? componentType(this.context) : listElementGenericType(this.context);
            return of(element, this.context, this.annotations.element(0));
        }

        @Nullable
        Object read(@Nullable Object raw) {
            Object read = readScalar(raw, this.kind);
            return read != NOT_SCALAR
                    ? read
                    : this.serializer.deserialize(new DataObject(raw, true), this.context, this.annotations);
        }

        /// [#read] for the element at `index`, which a failure names.
        @Nullable
        Object readElement(@Nullable Object raw, int index) {
            try {
                return this.read(raw);
            } catch (RuntimeException e) {
                throw NestedReadException.at("[" + index + "]", raw, e);
            }
        }

        /// [#read] for the value of `key` in a map, which a failure names.
        @Nullable
        Object readValueOf(String key, @Nullable Object raw) {
            try {
                return this.read(raw);
            } catch (RuntimeException e) {
                throw NestedReadException.at("." + key, raw, e);
            }
        }

        /// The key read from its text in the map of `map`.
        ///
        /// @param first whether it is the first key of the map, for which their type is checked
        /// @throws IllegalArgumentException if it can't be read, or is read as no value
        Object readKey(String text, SerializationContext<?> map, boolean first) {
            Class<?> type = this.context.getClassType();
            Object key;
            try {
                if (first && this.serializer == INSTANCE && !this.kind.scalar() && !type.isEnum()) {
                    checkKeyType(type, map);
                }
                key = this.read(text);
                if (!type.isInstance(key)) {
                    throw new IllegalArgumentException(
                            key == null
                                    ? "it is no value"
                                    : "it is read as a " + key.getClass().getName());
                }
            } catch (ValidateMethods.Failure e) {
                throw e;
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(
                        keyPrefix(map) + "Can't read the key '" + text + "' as a " + type.getName() + ": "
                                + e.getMessage(),
                        e);
            }
            return key;
        }

        /// A list can be read from a single value but can't be written as one. Check the fields of
        /// a key once per map, stopping at a serializer that decides how to write its field.
        private static void checkKeyType(Class<?> type, SerializationContext<?> map) {
            Set<Class<?>> seen = null;
            while (true) {
                if (type.isArray() || Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)) {
                    throw new IllegalArgumentException("a key is a single value");
                }
                if (ClassInfo.isJdkType(type)) {
                    return;
                }
                ClassInfo info = ClassInfo.of(type);
                List<FieldInfo> fields =
                        type.isRecord() ? info.record().components() : info.dataFields(findStaticFields(map));
                if (fields.size() != 1 || Serializers.of(fields.getFirst()) != INSTANCE) {
                    return;
                }
                // Only nested wrappers need a cycle check. Most keys have a single scalar field.
                type = fields.getFirst().type();
                if (type.isEnum() || Scalars.holdsScalars(type)) {
                    return;
                }
                if (seen == null) {
                    seen = new HashSet<>();
                }
                if (!seen.add(type)) {
                    throw new IllegalArgumentException("a key is a single value");
                }
            }
        }

        /// The text of `key`, a key of the map of `map`: the name of an enum constant, else what its
        /// serializer writes.
        ///
        /// @throws IllegalArgumentException if it can't be written, or not as a single value
        String writeKey(@Nullable Object key, SerializationContext<?> map) {
            if (this.serializer == INSTANCE && key instanceof Enum<?> constant) {
                // not in lower case, as an enum value is: 3.1.2 wrote its keys like this
                return constant.name();
            }
            try {
                Object written = key == null ? null : this.write(key);
                // NO_VALUE is no scalar either
                if (written == null || !(Scalars.kind(written.getClass()).converts() || isDate(written.getClass()))) {
                    throw new IllegalArgumentException("a key is a single value");
                }
                return String.valueOf(written);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(
                        keyPrefix(map) + "Can't write the key '" + key + "' as a "
                                + this.context.getClassType().getName() + ": " + e.getMessage(),
                        e);
            }
        }

        /// `value` written, or [#NO_VALUE], see [#writtenBy].
        @Nullable
        Object write(Object value) {
            if (this.serializer == INSTANCE && value instanceof Map<?, ?> map) {
                // also an empty one, which as a data object would be no value
                return Entries.of(this.context, this.annotations).write(map);
            }
            return writtenBy(this.serializer, value, this.context, this.annotations);
        }
    }

    /// How the entries of a map are written.
    ///
    /// @param map the context of the map
    /// @param keys its keys, `null` if they are written as their text
    /// @param values its values, `null` if they are written as they are
    private record Entries(
            SerializationContext<?> map,
            @Nullable Elements keys,
            @Nullable Elements values) {

        /// The entries of the map of `context`, which has `annotations`.
        static Entries of(SerializationContext<?> context, AnnotationAccessor annotations) {
            Elements values = Elements.ofMap(context, annotations);
            return new Entries(
                    context,
                    Elements.ofKeys(context, annotations),
                    values != null && values.serialized() ? values : null);
        }

        /// Whether a map is written as it is, with the text of its keys.
        boolean asTheyAre() {
            return this.keys == null && this.values == null;
        }

        /// The entries of `entries`, with each key turned into its text.
        Map<String, @Nullable Object> write(Map<?, ?> entries) {
            if (this.asTheyAre()) {
                return MapUtils.deepCopyWithStringKeys(entries);
            }
            Map<String, @Nullable Object> written = LinkedHashMap.newLinkedHashMap(entries.size());
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                Object value = this.writeValue(entry.getValue());
                // as for the elements of a list: a serializer that writes nothing leaves the entry out
                if (value == NO_VALUE) {
                    continue;
                }
                String key = this.keys == null
                        ? String.valueOf(entry.getKey())
                        : this.keys.writeKey(entry.getKey(), this.map);
                if (this.keys != null && written.containsKey(key)) {
                    throw new IllegalArgumentException(
                            keyPrefix(this.map) + "Two keys of the map are written as '" + key + "'");
                }
                written.put(key, value);
            }
            return written;
        }

        private @Nullable Object writeValue(@Nullable Object value) {
            if (value != null && this.values != null) {
                return this.values.write(value);
            }
            return value instanceof Map<?, ?> inner ? MapUtils.deepCopyWithStringKeys(inner) : value;
        }
    }

    /// The value the context's field holds, to fill; a new one of its type if it holds none. The values of
    /// the one the field holds are remembered, as the load may reject what is read into it.
    private static Object instanceFor(SerializationContext<Object> context) {
        Object current = currentValue(context);
        if (current != null) {
            requireAccessible(current.getClass(), "read", context);
            UndoLog.rememberAll(ClassInfo.of(current.getClass()).dataFields(findStaticFields(context)), current);
            return current;
        }
        Class<?> type = context.getClassType();
        requireAccessible(type, "read", context);
        try {
            return ClassInfo.newInstance(type);
        } catch (IllegalStateException e) {
            throw ClassInfo.isJdkType(type) ? noSerializer(type, "read", context, e) : e;
        }
    }

    /// Fails for a type of the JDK whose fields can't be accessed, such as `Locale`, before it fails
    /// with an error about one of them.
    ///
    /// @param type the class of the value
    /// @param action what is done with it, for the error: "read" or "write"
    private static void requireAccessible(Class<?> type, String action, SerializationContext<?> context) {
        if (ClassInfo.isJdkType(type) && ClassInfo.of(type).hasInaccessibleField()) {
            throw noSerializer(type, action, context, null);
        }
    }

    private static IllegalArgumentException noSerializer(
            Class<?> type, String action, SerializationContext<?> context, @Nullable Throwable cause) {
        // the registry finds a serializer by the type the value is declared with (`Path`, not the class
        // that implements it), and takes none for a type that can hold a scalar, such as `Object`
        Class<?> declared = context.getClassType();
        boolean registrable = !Scalars.holdsScalars(declared);
        return new IllegalArgumentException(
                keyPrefix(context) + "Can't " + action + " a " + (registrable ? declared : type).getName()
                        + " without a serializer: "
                        + (registrable ? "register one for it in the SerializerRegistry, or " : "")
                        + "name one with @Serializer",
                cause);
    }

    /// Reads the section `data` as the implementation its discriminator names. The value the field
    /// holds is filled when it is of that implementation; otherwise a new one is created.
    ///
    /// @param keys see [#readValue]
    private static @Nullable Object readPolymorphic(
            PolymorphicInfo polymorphic,
            DataObject data,
            SerializationContext<Object> context,
            @Nullable KeyResolver keys) {
        polymorphic.checkStaticFields(findStaticFields(context));
        PolymorphicSerializer.requireSection(polymorphic, data, context);
        Map<String, @Nullable Object> section = ACCESS.mapView(data);
        Object current = currentValue(context);
        Class<?> type = polymorphic.typeOf(section, current, () -> PolymorphicSerializer.describe(context));
        if (section.isEmpty()) {
            // an empty section, so typeOf took the type of the value the field holds: it keeps it
            return current;
        }
        // an implementation with a serializer (declared or registered) is read by it, from the section
        // without the discriminator
        FieldTypeSerializer<Object> own = Serializers.implementation(type);
        if (own != null) {
            return PolymorphicSerializer.read(
                    polymorphic, own, section, type, current, context.getAnnotatedConfig(), context.getSettings());
        }
        // only a value of the same type is filled; the context of a new one has no name, so nothing
        // reads the field's value of the other type
        boolean sameType = current != null && current.getClass() == type;
        SerializationContext<Object> typed = SerializationContext.of(
                sameType ? context.getName().orElse(null) : null,
                sameType ? current : null,
                type,
                type,
                context.getAnnotatedConfig(),
                context.getSettings());
        // the discriminator stays in the data: no field has its key, so it is not read
        return readValue(data, type, typed, true, keys);
    }

    @Override
    public DataObject serialize(Object value, SerializationContext<Object> context, AnnotationAccessor annotations) {
        if (value instanceof Map<?, ?> map) {
            // one copy, which the caller takes as it is; a data object made from the map copied it, and
            // the caller copied it again out of the data object
            return ACCESS.owning(Entries.of(context, annotations).write(map));
        }
        if (Scalars.holdsScalars(value.getClass())) {
            return new DataObject(value);
        }
        if (value instanceof DataObject data) {
            return data;
        }
        Class<?> fieldType = context.getClassType();
        if (fieldType.isEnum()) {
            return new DataObject(writtenNames(fieldType).get(((Enum<?>) value).ordinal()));
        }
        if (value instanceof Collection<?> values) {
            // a set, deque or other collection is written as a list, in its iteration order
            if (values.isEmpty()) {
                return new DataObject(values instanceof List ? values : new ArrayList<>());
            }
            return serializeElements(values, listElementGenericType(context), context, annotations);
        }
        if (fieldType.isArray()) {
            if (isScalarArray(fieldType) && !annotations.element(0).hasAnnotation(Serializer.class)) {
                return new DataObject(value);
            }
            return serializeElements(asList(value), componentType(context), context, annotations);
        }
        PolymorphicInfo polymorphic = polymorphic(fieldType, annotations);
        if (polymorphic != null) {
            return serializePolymorphic(polymorphic, value, context, annotations);
        }
        return serializeObject(value, context, annotations.hasAnnotation(ConfigObject.class));
    }

    /// `value`, a record or a custom data type, as the section of its fields, or as the value of its only
    /// one; a date or time as a single value.
    ///
    /// @param section whether its only field is written below its key too, as for a `@ConfigObject`
    private static DataObject serializeObject(Object value, SerializationContext<Object> context, boolean section) {
        if (isDate(value.getClass())) {
            boolean asIs =
                    context.getSettings().get(ACDefaultSettings.NATIVE_DATES).orElse(false);
            return new DataObject(asIs ? value : value.toString());
        }
        // static fields only with FIND_STATIC_FIELDS, and never synthetic ones: a class with one field
        // and a constant is written as that one field's value, as a class with only the field is
        requireAccessible(value.getClass(), "write", context);
        List<FieldInfo> fields = ClassInfo.of(value.getClass()).dataFields(findStaticFields(context));
        if (fields.size() > 1) {
            return ACCESS.owning(
                    serializeFields(value, fields, context, LinkedHashMap.newLinkedHashMap(fields.size())));
        }
        return serializeOneFieldType(value, fields, context, section);
    }

    private static boolean validates(SerializationContext<?> context) {
        return context.getSettings().get(ACDefaultSettings.VALIDATE_BEFORE_DUMP).orElse(false);
    }

    private static DataObject serializeOneFieldType(
            Object value, List<FieldInfo> fields, SerializationContext<Object> context, boolean section) {
        FieldInfo info = onlyField(value.getClass(), fields, "write");
        Object fieldValue = info.get(value);
        if (fieldValue == null) {
            throw new IllegalArgumentException(
                    "Can't write a " + value.getClass().getName() + ": its only field is null");
        }
        boolean validate = validates(context);
        if (validate) {
            FieldValidation.validateForDump(info, info.key(), fieldValue, context.getSettings());
        }
        FieldTypeSerializer<Object> serializer = Serializers.of(info);
        DataObject result = writesAsIs(info, serializer)
                ? new DataObject(fieldValue)
                : serializer.serialize(fieldValue, fieldContext(info, fieldValue, context), info.accessor());
        if (validate) {
            ValidateMethods.run(value, context.getName().orElse(null), null);
        }
        return needsFieldKey(result, info, serializer, fieldValue, section)
                ? ACCESS.owning(Collections.singletonMap(info.key(), written(result, serializer)))
                : result;
    }

    /// Whether `result`, the value of the only field `info` of a type, is written below the field's key and
    /// not as it is: its type is written as a `section`, or it is a section that has that key itself, so it
    /// would be read as the section of the type (see [#withFieldKey]), or an empty map or list, which would be
    /// left out.
    private static boolean needsFieldKey(
            @Nullable DataObject result,
            FieldInfo info,
            FieldTypeSerializer<?> serializer,
            Object fieldValue,
            boolean section) {
        if (result == null || result.isSingleValue()) {
            return result != null && section;
        }
        return result.isEmpty()
                ? (serializer == INSTANCE && fieldValue instanceof Map) || isEmptyIterable(fieldValue)
                : section || ACCESS.mapView(result).containsKey(info.key());
    }

    /// `value`, of an implementation of a `@Polymorphic` type, as a section with the discriminator
    /// first, also for a class with one field or none. An implementation with a serializer (declared
    /// or registered) writes the rest of the section.
    private static DataObject serializePolymorphic(
            PolymorphicInfo polymorphic,
            Object value,
            SerializationContext<Object> context,
            AnnotationAccessor annotations) {
        FieldTypeSerializer<Object> own = Serializers.implementation(value.getClass());
        if (own != null) {
            return Serializers.polymorphic(polymorphic, own).serialize(value, context, annotations);
        }
        boolean findStaticFields = findStaticFields(context);
        polymorphic.checkStaticFields(findStaticFields);
        List<FieldInfo> fields = ClassInfo.of(value.getClass()).dataFields(findStaticFields);
        Map<String, @Nullable Object> section = LinkedHashMap.newLinkedHashMap(fields.size() + 1);
        section.put(
                polymorphic.discriminator(),
                polymorphic.nameOf(value.getClass(), () -> PolymorphicSerializer.describe(context)));
        return ACCESS.owning(serializeFields(value, fields, context, section));
    }

    /// The elements of a list, set or array, whose elements are of `elementType`, as a list.
    private static DataObject serializeElements(
            Collection<?> values, Type elementType, SerializationContext<?> context, AnnotationAccessor annotations) {
        Elements elements = Elements.of(elementType, context, annotations.element(0));
        boolean useDefault = elements.serializer == INSTANCE;
        // For a list of maps, find how their entries are written once for the whole list.
        Entries entries = useDefault && Map.class.isAssignableFrom(elements.context.getClassType())
                ? Entries.of(elements.context, elements.annotations)
                : null;
        List<@Nullable Object> list = new ArrayList<>(values.size());
        for (Object element : values) {
            if (useDefault && element instanceof Map<?, ?> map) {
                // An empty map is still an element.
                list.add(entries == null || entries.asTheyAre() ? map : entries.write(map));
                continue;
            }
            // null is kept; BigDecimal and BigInteger are kept as they are: every writer writes them
            // exactly. An element type with a serializer of its own or a registered one is written by
            // it, also a scalar
            Object written = element == null || (useDefault && Scalars.holdsScalars(element.getClass()))
                    ? element
                    : elements.write(element);
            if (written != NO_VALUE) {
                list.add(written);
            }
        }
        return new DataObject(list);
    }

    /// Puts the written values of `value`'s `fields` into `section`, which it returns. Ignored fields
    /// and fields without a value are left out, and so is the `@RawConfig` field: it is set to `section`.
    private static Map<String, @Nullable Object> serializeFields(
            Object value,
            List<FieldInfo> fields,
            SerializationContext<Object> context,
            Map<String, @Nullable Object> section) {
        boolean validate = validates(context);
        FieldInfo rawConfig = null;
        for (FieldInfo info : fields) {
            if (info.rawConfig() && !info.ignored()) {
                rawConfig = info;
                continue;
            }
            Object fieldValue = info.ignored() ? null : info.get(value);
            if (fieldValue == null) {
                continue;
            }
            if (validate) {
                FieldValidation.validateForDump(info, info.key(), fieldValue, context.getSettings());
            }
            FieldTypeSerializer<Object> serializer = Serializers.of(info);
            Object written = writesAsIs(info, serializer)
                    ? fieldValue
                    : writtenBy(serializer, fieldValue, fieldContext(info, fieldValue, context), info.accessor());
            if (written != NO_VALUE) {
                section.put(info.key(), written);
            }
        }
        if (rawConfig != null) {
            rawConfig.setWrittenRawConfig(value, section);
        }
        if (validate) {
            ValidateMethods.run(value, context.getName().orElse(null), null);
        }
        return section;
    }
}
