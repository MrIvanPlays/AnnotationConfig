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

import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.internal.ClassInfo;
import com.mrivanplays.annotationconfig.core.internal.FieldInfo;
import com.mrivanplays.annotationconfig.core.internal.FieldValidation;
import com.mrivanplays.annotationconfig.core.internal.PolymorphicInfo;
import com.mrivanplays.annotationconfig.core.internal.PolymorphicSerializer;
import com.mrivanplays.annotationconfig.core.internal.SerializationAccess;
import com.mrivanplays.annotationconfig.core.internal.SerializerNode;
import com.mrivanplays.annotationconfig.core.internal.Serializers;
import com.mrivanplays.annotationconfig.core.internal.UnreadValues;
import com.mrivanplays.annotationconfig.core.internal.ValidateMethods;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import java.lang.reflect.Array;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
final class DefaultSerializer implements FieldTypeSerializer<Object> {

    static final DefaultSerializer INSTANCE = new DefaultSerializer();

    private static final System.Logger LOGGER = System.getLogger("com.mrivanplays.annotationconfig.serialization");

    // no value: what readField returns for a field that keeps its value, and write for a value
    // written as nothing
    private static final Object NO_VALUE = new Object();

    private DefaultSerializer() {}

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
    /// applies to the elements, see [#elementAnnotations].
    private static @Nullable PolymorphicInfo polymorphic(Class<?> type, AnnotationAccessor annotations) {
        if (FieldInfo.holdsElements(type)) {
            return null;
        }
        return annotations
                .getAnnotation(Polymorphic.class)
                .map(polymorphic -> PolymorphicInfo.of(polymorphic, type))
                .orElseGet(() -> PolymorphicInfo.ofType(type));
    }

    /// What the elements of a list or array are read with of its annotations: its [Polymorphic], which
    /// applies to them, and the subtree of element serializers of their type. Writing passes the
    /// elements all of them.
    private static AnnotationAccessor elementAnnotations(AnnotationAccessor annotations) {
        return AnnotationAccessorImpl.withElements(
                annotations
                        .getAnnotation(Polymorphic.class)
                        .<AnnotationAccessor>map(AnnotationAccessorImpl::only)
                        .orElse(AnnotationAccessor.EMPTY),
                AnnotationAccessorImpl.element(annotations, 0));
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
        return serialized.isEmpty() ? NO_VALUE : written(serialized, serializer);
    }

    /// The context of a field of a custom data type or record, which holds `value`.
    private static SerializationContext<Object> fieldContext(
            FieldInfo info, Object value, SerializationContext<?> context) {
        return SerializationContext.forField(info.field(), value, context.getAnnotatedConfig(), context.getSettings());
    }

    /// The written form of `serialized`, which `by` returned: its value, or its map. The map of a
    /// data object this serializer made is handed on as it is, as nothing else holds it; a map from
    /// another serializer is copied, as that serializer may keep its data object.
    private static @Nullable Object written(DataObject serialized, FieldTypeSerializer<?> by) {
        if (serialized.isSingleValue()) {
            return serialized.getAsObject();
        }
        return by == INSTANCE ? serialized.writtenForm() : serialized.getAsMap();
    }

    /// What [#deserialize(DataObject,SerializationContext,AnnotationAccessor)] reads from `raw` for a
    /// field of `type`, if it reads it as a scalar: `raw` is `null` or not a map, and `type` is a
    /// scalar type or a supertype of one. [SerializationAccess#NOT_SCALAR] otherwise. Fields are read
    /// this way first, which skips the data object and the context that `deserialize` takes; it must
    /// stay in step with the start of `deserialize`.
    static @Nullable Object readScalarField(@Nullable Object raw, Class<?> type) {
        if (raw == null) {
            return null;
        }
        // an enum's kind is NONE: it is no supertype of a scalar type
        Kind kind = Scalars.kind(type);
        return kind.scalar() && !(raw instanceof Map) ? readScalar(raw, kind) : SerializationAccess.NOT_SCALAR;
    }

    /// `value`, read for a field of `type`, converted to `type` by its [`scalar`][Scalars] reader;
    /// kept as it is for a type without one (`Object`, `Number`, ...).
    static @Nullable Object readScalar(Object value, Class<?> type) {
        return readScalar(value, Scalars.kind(type));
    }

    /// `value` converted by the reader of `kind`, the kind of the type it is read for; kept as it is
    /// for [Kind#AS_READ] (and [Kind#NONE]). `null` is no value.
    private static @Nullable Object readScalar(@Nullable Object value, Kind kind) {
        return switch (kind) {
            case NONE, AS_READ -> value;
            case STRING -> Scalars.readString(value);
            case BOOLEAN -> Scalars.readBoolean(value);
            case CHAR -> Scalars.readChar(value);
            case BYTE -> Scalars.readByte(value);
            case SHORT -> Scalars.readShort(value);
            case INT -> Scalars.readInt(value);
            case LONG -> Scalars.readLong(value);
            case FLOAT -> Scalars.readFloat(value);
            case DOUBLE -> Scalars.readDouble(value);
            case BIG_DECIMAL -> Scalars.readBigDecimal(value);
            case BIG_INTEGER -> Scalars.readBigInteger(value);
        };
    }

    /// Whether `raw`, read for an element or value of a type of `kind`, is a scalar to convert.
    private static boolean readsAsScalar(Object raw, Kind kind) {
        return kind.scalar() && holdsScalars(raw.getClass());
    }

    /// Whether a value of `type` can be a scalar: `type` is a scalar type (text, a character, a boolean
    /// or a number, primitive or boxed), whose values every format reads and writes itself, or a
    /// supertype of one (`Number`, `CharSequence`, `Comparable`, `Object`, ...), which gets a scalar
    /// as read.
    static boolean holdsScalars(Class<?> type) {
        return Scalars.kind(type).scalar();
    }

    /// Whether `value` is handed to the writers as it is: a scalar, or a map.
    private static boolean writesAsIs(Object value) {
        return value instanceof Map || holdsScalars(value.getClass());
    }

    private static final ClassValue<Object[]> ENUM_CONSTANTS = new ClassValue<>() {
        @Override
        protected Object[] computeValue(Class<?> type) {
            return type.getEnumConstants();
        }
    };

    private static Object deserializeEnum(Class<?> enumType, String value) {
        Object[] constants = ENUM_CONSTANTS.get(enumType);
        for (Object constant : constants) {
            // serialized lower case; case-insensitive so that non upper-case constants work as well
            if (((Enum<?>) constant).name().equalsIgnoreCase(value)) {
                return constant;
            }
        }
        throw new IllegalArgumentException("Unknown value '"
                + value
                + "' for enum "
                + enumType.getName()
                + "; expected one of "
                + writtenNames(constants));
    }

    /// The names of the constants as they are written (lower case), which is what a config can hold:
    /// toString(), which listed them before, may be overridden to return anything.
    private static String writtenNames(Object[] constants) {
        StringJoiner names = new StringJoiner(", ", "[", "]");
        for (Object constant : constants) {
            names.add(((Enum<?>) constant).name().toLowerCase(Locale.ROOT));
        }
        return names.toString();
    }

    /// The element class of the context's `List<X>` or `Set<X>`; `Object` when it is raw.
    private static Class<?> listElementType(SerializationContext<?> context) {
        return ClassInfo.rawClass(listElementGenericType(context));
    }

    /// The element type of the context's `List<X>` or `Set<X>`, with its own type arguments, so that
    /// the elements of a `List<List<Integer>>` are read as lists of integers; `Object` when it is raw.
    private static Type listElementGenericType(SerializationContext<?> context) {
        Type element = typeArgument(context, 0);
        return element != null ? element : Object.class;
    }

    /// The type argument at `index` of the context's generic type: `X` of a `List<X>` at 0, `V` of a
    /// `Map<K, V>` at 1; `null` if the type is raw or has no such argument.
    private static @Nullable Type typeArgument(SerializationContext<?> context, int index) {
        if (context.getGenericType() instanceof ParameterizedType parameterized) {
            Type[] arguments = parameterized.getActualTypeArguments();
            return index < arguments.length ? arguments[index] : null;
        }
        return null;
    }

    /// A list or array read from a config as a list, an empty string as an empty list (so that
    /// `names: ''` is no elements, and `.properties` reads back the empty list it writes as `names=`),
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

    /// Whether `type` is an array of a scalar type, which is read and written as a whole.
    private static boolean isScalarArray(Class<?> type) {
        return type.isArray() && Scalars.kind(type.getComponentType()).converts();
    }

    /// Converts the values of `map`, read for a `Map<K, V>` field, to `V`: numbers and text to its
    /// type, lists and maps by their own type arguments. A value that can't be converted is kept as
    /// it was read, unless a `@Validate` method rejected it. A `V` with a serializer is read by it, which
    /// doesn't keep a value it can't read.
    private static void readMapValues(
            Map<String, @Nullable Object> map, SerializationContext<?> context, AnnotationAccessor annotations) {
        Elements values = Elements.ofMap(context, annotations);
        if (values == null) {
            return;
        }
        if (values.serialized()) {
            map.replaceAll((_, value) -> values.read(value));
            return;
        }
        Class<?> type = values.context.getClassType();
        boolean container = List.class.isAssignableFrom(type) || isSet(type) || Map.class.isAssignableFrom(type);
        if (type == Object.class || (!values.kind.scalar() && !container)) {
            // other objects are not supported as values of maps
            return;
        }
        for (Map.Entry<String, @Nullable Object> entry : map.entrySet()) {
            Object value = entry.getValue();
            if (value == null
                    || !(readsAsScalar(value, values.kind)
                            || (container && (value instanceof List || value instanceof Map)))) {
                continue;
            }
            try {
                entry.setValue(values.read(value));
            } catch (ValidateMethods.Failure e) {
                throw e;
            } catch (RuntimeException e) {
                // kept as read
            }
        }
    }

    @Override
    public @Nullable Object deserialize(
            DataObject data, SerializationContext<Object> context, AnnotationAccessor annotations) {
        return this.deserialize(data, context, annotations, true);
    }

    /// @param checkPolymorphic false once `@Polymorphic` chose the context's type, so that an
    ///   implementation that is a `@Polymorphic` base type itself is not chosen again
    private @Nullable Object deserialize(
            DataObject data,
            SerializationContext<Object> context,
            AnnotationAccessor annotations,
            boolean checkPolymorphic) {
        Class<?> fieldType = context.getClassType();
        boolean singleValue = data.isSingleValue();
        Object dataRaw = data.getAsObject();
        if (singleValue && dataRaw == null) {
            return null;
        }
        // also Object, Number, ...: they have no reader, so they get the value as read
        if (singleValue && !fieldType.isEnum()) {
            Kind kind = Scalars.kind(fieldType);
            if (kind.scalar()) {
                return readScalar(dataRaw, kind);
            }
        }
        if (fieldType.isAssignableFrom(DataObject.class)) {
            return data;
        }
        if (fieldType.isArray()
                || dataRaw instanceof List
                || fieldType.isAssignableFrom(List.class)
                || isSet(fieldType)) {
            // an empty string is no elements, any other single value or a section is one element
            List<?> read = asList(singleValue ? dataRaw : data.mapView());
            return fieldType.isArray()
                    ? readArray(read, fieldType, context, annotations)
                    : readList(read, fieldType, context, annotations);
        }
        if (checkPolymorphic) {
            PolymorphicInfo polymorphic = polymorphic(fieldType, annotations);
            if (polymorphic != null) {
                return this.deserializePolymorphic(polymorphic, data, context);
            }
        }
        if (!singleValue && fieldType.isAssignableFrom(Map.class)) {
            // also an empty map; the field gets its own copy
            Map<String, @Nullable Object> map = data.getAsMap();
            readMapValues(map, context, annotations);
            return map;
        }
        return readValue(data, fieldType, context);
    }

    /// The enum constant, object or record of the type `fieldType` read from `data`. Not part of
    /// [#deserialize(DataObject,SerializationContext,AnnotationAccessor,boolean)], so that it stays
    /// small enough for the JIT to inline it into the loops that call it (325 bytes of bytecode):
    /// only then can it leave out the data object and context those create for every value read.
    private static Object readValue(DataObject data, Class<?> fieldType, SerializationContext<Object> context) {
        // read only: the maps in it are the read maps themselves, not copies
        Map<String, @Nullable Object> dataMap = data.mapView();
        if (dataMap.isEmpty()) {
            if (isEmptyText(data.getAsObject()) && fieldType.isAssignableFrom(Map.class)) {
                // an empty string is no entries, as it is no elements in a list, set or array
                return new LinkedHashMap<String, @Nullable Object>();
            }
            return fieldType.isEnum()
                    ? deserializeEnum(fieldType, data.getAsString())
                    : readOneFieldType(data, context);
        }
        return fieldType.isRecord() ? readRecord(fieldType, dataMap, context) : readObject(dataMap, context);
    }

    /// The array of the type `fieldType` with the elements `read`.
    private static Object readArray(
            List<?> read, Class<?> fieldType, SerializationContext<?> context, AnnotationAccessor annotations) {
        Class<?> type = fieldType.getComponentType();
        Object array = Array.newInstance(type, read.size());
        if (read.isEmpty()) {
            return array;
        }
        Elements elements = Elements.of(type, context, elementAnnotations(annotations));
        for (int i = 0; i < read.size(); i++) {
            Object element = elements.read(read.get(i));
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
            Elements elements = Elements.of(listElementGenericType(context), context, elementAnnotations(annotations));
            for (Object o : read) {
                ret.add(elements.read(o));
            }
        }
        return isSet(fieldType) ? toSet(fieldType, ret, context) : ret;
    }

    /// A value of the context's type, a type with exactly one field, whose field is read from the
    /// single value `data`.
    private static Object readOneFieldType(DataObject data, SerializationContext<Object> context) {
        Object instance = instanceFor(context);
        FieldInfo info = onlyField(
                instance,
                ClassInfo.of(instance.getClass()).dataFields(findStaticFields(context)),
                "read " + data + " as");
        // its value is read as the value of a field of an object is: one read as no value keeps the
        // field's value with USE_DEFAULT_VALUE, as a primitive one always does
        setField(info, instance, readField(info, instance, data.getAsObject(), context, nullReadHandle(context)));
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// The one field of `fields`, the fields of `value`'s class, through which it is read from and
    /// written as a bare value.
    ///
    /// @param action what can't be done without it, for the error: "read 5 as", "write"
    /// @throws IllegalArgumentException if the class has no field, or more than one
    private static FieldInfo onlyField(Object value, List<FieldInfo> fields, String action) {
        String problem = fields.isEmpty()
                ? "it has no fields"
                : fields.size() > 1 ? "it has more than one field, so it needs a section" : null;
        if (problem != null) {
            throw new IllegalArgumentException(
                    "Can't " + action + " a " + value.getClass().getName() + ": " + problem);
        }
        return fields.getFirst();
    }

    /// The record of the type `type` read from the section `dataMap`.
    private static Object readRecord(
            Class<?> type, Map<String, @Nullable Object> dataMap, SerializationContext<Object> context) {
        ClassInfo.RecordInfo record = ClassInfo.of(type).record();
        NullReadHandleOption nullReadHandle = nullReadHandle(context);
        List<FieldInfo> components = record.components();
        @Nullable Object[] ctorValues = new @Nullable Object[components.size()];
        Object current = currentValue(context);
        for (int i = 0; i < components.size(); i++) {
            FieldInfo component = components.get(i);
            Object read = readOption(component, null, current, dataMap, context, nullReadHandle);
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
    /// `dataMap`.
    private static Object readObject(Map<String, @Nullable Object> dataMap, SerializationContext<Object> context) {
        NullReadHandleOption nullReadHandle = nullReadHandle(context);
        Object instance = instanceFor(context);
        for (FieldInfo info : ClassInfo.of(instance.getClass()).dataFields(findStaticFields(context))) {
            if (!info.ignored()) {
                setField(info, instance, readOption(info, instance, instance, dataMap, context, nullReadHandle));
            }
        }
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// The value of the field `info` of an object or record read from its section `dataMap`: all of it
    /// for the `@RawConfig` field. [#NO_VALUE] when the field keeps its value. As for the options of a
    /// config, one missing from the file does, with every null read handler, and so does one read as
    /// null; an empty value is no value, which `SET_NULL` sets.
    ///
    /// @param instance the object, `null` for a record
    /// @param current the object, or the record the field held, if any
    private static @Nullable Object readOption(
            FieldInfo info,
            @Nullable Object instance,
            @Nullable Object current,
            Map<String, @Nullable Object> dataMap,
            SerializationContext<?> context,
            NullReadHandleOption nullReadHandle) {
        if (info.rawConfig()) {
            return new DataObject(dataMap, true);
        }
        Object raw = dataMap.get(info.key());
        if (raw == null) {
            UnreadValues.check(info, current, context.getSettings());
            return NO_VALUE;
        }
        return readField(info, instance, raw, context, nullReadHandle);
    }

    /// The value of the field `info` of `instance` (`null` for a record component) read from `raw`:
    /// by the scalar readers when the default serializer reads it, else by its serializer, then
    /// checked by its rules. [#NO_VALUE] when the field keeps its value: it is read as no value and
    /// `NULL_READ_HANDLER` is `USE_DEFAULT_VALUE` or it is primitive, or a rule keeps the default.
    ///
    /// @throws IllegalArgumentException if it is read as no value and has `@RejectNull`, or
    ///   `NULL_READ_HANDLER` is `FAIL`
    private static @Nullable Object readField(
            FieldInfo info,
            @Nullable Object instance,
            @Nullable Object raw,
            SerializationContext<?> context,
            NullReadHandleOption nullReadHandle) {
        FieldTypeSerializer<Object> serializer = Serializers.of(info);
        Object read = serializer == INSTANCE ? readScalarField(raw, info.type()) : SerializationAccess.NOT_SCALAR;
        if (read == SerializationAccess.NOT_SCALAR) {
            read = serializer.deserialize(
                    new DataObject(raw, true),
                    SerializationContext.ofField(info.ensureAccessible(), instance, context.getSettings()),
                    info.accessor());
        }
        if (read == null
                && (!FieldValidation.checkNullRead(info, nullReadHandle)
                        || info.type().isPrimitive())) {
            return NO_VALUE;
        }
        // @Min, @Max and custom annotations, as for the fields of a config
        return FieldValidation.validate(info, info.key(), read, context.getSettings()) ? read : NO_VALUE;
    }

    /// Sets the field `info` of `instance` to `value`, unless it is [#NO_VALUE].
    private static void setField(FieldInfo info, Object instance, @Nullable Object value) {
        if (value != NO_VALUE) {
            info.set(instance, value);
        }
    }

    private static NullReadHandleOption nullReadHandle(SerializationContext<?> context) {
        return context.getSettings().get(ACDefaultSettings.NULL_READ_HANDLER).orElseThrow();
    }

    /// How the elements of a list, set or array, or the values of a map, are read and written: found
    /// once for all of them.
    ///
    /// @param kind the kind of their type if the default serializer reads them, which reads a scalar by
    ///   its reader, as a parser may read small numbers as `Integer` even for a `List<Long>`; else
    ///   [Kind#NONE], as any other serializer reads every value, also a scalar
    private record Elements(
            Kind kind,
            FieldTypeSerializer<Object> serializer,
            SerializationContext<Object> context,
            AnnotationAccessor annotations) {

        /// The elements, of `type`, of the value of `context`. Their serializer is the one a
        /// `@Serializer` names where their type is used (in the tree `annotations` carry, as in
        /// `List<@Serializer(...) Foo>`), else on its declaration, which with a `@Polymorphic` writes and
        /// reads the sections of the implementations, see [PolymorphicSerializer]; else the one
        /// registered for `type`, else the default serializer.
        ///
        /// @throws IllegalArgumentException if a `@Serializer` can't be created
        static Elements of(Type type, SerializationContext<?> context, AnnotationAccessor annotations) {
            Class<?> raw = ClassInfo.rawClass(type);
            SerializerNode node = AnnotationAccessorImpl.node(annotations);
            FieldTypeSerializer<Object> own = node == null ? null : node.serializer();
            if (own == null) {
                own = Serializers.declared(raw);
            }
            FieldTypeSerializer<Object> serializer = own != null
                    ? Serializers.polymorphic(polymorphic(raw, annotations), own)
                    : Serializers.registered(type);
            return new Elements(
                    serializer == INSTANCE ? Scalars.kind(raw) : Kind.NONE,
                    serializer,
                    SerializationContext.of(raw, type, context.getAnnotatedConfig(), context.getSettings()),
                    annotations);
        }

        /// The values of the map of `context`, with the serializers on their type (`Map<K,
        /// @Serializer(...) V>`) and none of its other annotations; `null` if the map is raw.
        static @Nullable Elements ofMap(SerializationContext<?> context, AnnotationAccessor annotations) {
            Type type = typeArgument(context, 1);
            return type == null
                    ? null
                    : of(
                            type,
                            context,
                            AnnotationAccessorImpl.withElements(
                                    AnnotationAccessor.EMPTY, AnnotationAccessorImpl.element(annotations, 1)));
        }

        /// Whether another serializer than the default one reads and writes them, or the elements in
        /// them, at any depth (`Map<K, List<@Serializer(...) V>>`).
        boolean serialized() {
            return this.serializer != INSTANCE || AnnotationAccessorImpl.node(this.annotations) != null;
        }

        @Nullable
        Object read(@Nullable Object raw) {
            if (raw == null) {
                return null;
            }
            if (readsAsScalar(raw, this.kind)) {
                return readScalar(raw, this.kind);
            }
            return this.serializer.deserialize(new DataObject(raw, true), this.context, this.annotations);
        }

        /// `value` written, or [#NO_VALUE], see [#writtenBy].
        @Nullable
        Object write(Object value) {
            return writtenBy(this.serializer, value, this.context, this.annotations);
        }
    }

    /// The value the context's field holds, to fill; a new one of its type if it holds none.
    private static Object instanceFor(SerializationContext<Object> context) {
        Object current = currentValue(context);
        return current != null ? current : ClassInfo.newInstance(context.getClassType());
    }

    /// Reads the section `data` as the implementation its discriminator names. The value the field
    /// holds is filled when it is of that implementation; otherwise a new one is created.
    private @Nullable Object deserializePolymorphic(
            PolymorphicInfo polymorphic, DataObject data, SerializationContext<Object> context) {
        polymorphic.checkStaticFields(findStaticFields(context));
        PolymorphicSerializer.requireSection(polymorphic, data, context);
        Map<String, @Nullable Object> section = data.mapView();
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
        return this.deserialize(data, typed, AnnotationAccessor.EMPTY, false);
    }

    @Override
    public DataObject serialize(Object value, SerializationContext<Object> context, AnnotationAccessor annotations) {
        if (value instanceof Map<?, ?> map) {
            // one copy, which the caller takes as it is; a data object made from the map copied it, and
            // the caller copied it again out of the data object
            return DataObject.owning(serializeMap(map, context, annotations));
        }
        if (holdsScalars(value.getClass())) {
            return new DataObject(value);
        }
        if (value instanceof DataObject data) {
            return data;
        }
        Class<?> fieldType = context.getClassType();
        if (fieldType.isEnum()) {
            // name() rather than toString(): toString may be overridden, and constants with a body are
            // subclasses of the enum, which broke the old reflective lookup of name()
            return new DataObject(((Enum<?>) value).name().toLowerCase(Locale.ROOT));
        }
        if (value instanceof List<?> || value instanceof Set<?>) {
            // a set is written as a list, in its iteration order
            Collection<?> values = (Collection<?>) value;
            if (values.isEmpty()) {
                return new DataObject(values instanceof List ? values : new ArrayList<>());
            }
            return serializeElements(values, listElementGenericType(context), context, annotations);
        }
        if (fieldType.isArray()) {
            if (isScalarArray(fieldType) && AnnotationAccessorImpl.element(annotations, 0) == null) {
                return new DataObject(value);
            }
            return serializeElements(
                    Arrays.asList((Object[]) value), fieldType.getComponentType(), context, annotations);
        }
        PolymorphicInfo polymorphic = polymorphic(fieldType, annotations);
        if (polymorphic != null) {
            return serializePolymorphic(polymorphic, value, context, annotations);
        }
        // static fields only with FIND_STATIC_FIELDS, and never synthetic ones: a class with one field
        // and a constant is written as that one field's value, as a class with only the field is
        List<FieldInfo> fields = ClassInfo.of(value.getClass()).dataFields(findStaticFields(context));
        if (fields.size() > 1) {
            return DataObject.owning(
                    serializeFields(value, fields, context, LinkedHashMap.newLinkedHashMap(fields.size())));
        }
        return serializeOneFieldType(value, fields, context);
    }

    private static boolean validates(SerializationContext<?> context) {
        return context.getSettings().get(ACDefaultSettings.VALIDATE_BEFORE_DUMP).orElse(false);
    }

    private static DataObject serializeOneFieldType(
            Object value, List<FieldInfo> fields, SerializationContext<Object> context) {
        FieldInfo info = onlyField(value, fields, "write");
        Object fieldValue = info.get(value);
        if (fieldValue == null) {
            throw new IllegalArgumentException(
                    "Can't write a " + value.getClass().getName() + ": its only field is null");
        }
        boolean validate = validates(context);
        if (validate) {
            FieldValidation.validateForDump(info, info.key(), fieldValue, context.getSettings());
        }
        DataObject result =
                Serializers.of(info).serialize(fieldValue, fieldContext(info, fieldValue, context), info.accessor());
        if (validate) {
            ValidateMethods.run(value, context.getName().orElse(null), null);
        }
        return result;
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
        return DataObject.owning(serializeFields(value, fields, context, section));
    }

    /// The elements of a list, set or array, whose elements are of `elementType`, as a list.
    private static DataObject serializeElements(
            Collection<?> values, Type elementType, SerializationContext<?> context, AnnotationAccessor annotations) {
        Elements elements = Elements.of(
                elementType,
                context,
                AnnotationAccessorImpl.withElements(annotations, AnnotationAccessorImpl.element(annotations, 0)));
        List<@Nullable Object> list = new ArrayList<>(values.size());
        for (Object element : values) {
            // null is kept; BigDecimal and BigInteger are kept as they are: every writer writes them
            // exactly. An element type with a serializer of its own or a registered one is written by
            // it, also a scalar
            Object written = element == null || (elements.serializer == INSTANCE && writesAsIs(element))
                    ? element
                    : elements.write(element);
            if (written != NO_VALUE) {
                list.add(written);
            }
        }
        return new DataObject(list);
    }

    /// The entries of `map`, the value of a `Map<K, V>` field, with each key turned into its text and
    /// each value written by the serializer of `V`; as they are if `V` has none.
    private static Map<String, @Nullable Object> serializeMap(
            Map<?, ?> map, SerializationContext<?> context, AnnotationAccessor annotations) {
        Elements values = Elements.ofMap(context, annotations);
        if (values == null || !values.serialized()) {
            return MapUtils.deepCopyWithStringKeys(map);
        }
        Map<String, @Nullable Object> written = LinkedHashMap.newLinkedHashMap(map.size());
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            Object value = entry.getValue();
            // as for the elements of a list: a serializer that writes nothing leaves the entry out
            Object writtenValue = value == null ? null : values.write(value);
            if (writtenValue != NO_VALUE) {
                written.put(String.valueOf(entry.getKey()), writtenValue);
            }
        }
        return written;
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
            Object written = writtenBy(
                    Serializers.of(info), fieldValue, fieldContext(info, fieldValue, context), info.accessor());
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

    /// The scalar types: text, booleans, characters and numbers. Their values are handed to the
    /// writers as they are, as every writer writes them itself (BigDecimal and BigInteger exactly),
    /// and a value read for one of them is converted by `readScalar`. Any other type, such as `UUID`
    /// or `Duration`, needs a serializer in [SerializerRegistry].
    ///
    /// A field of a supertype of a scalar type (`Object`, `Number`, `CharSequence`, `Comparable`,
    /// ...) counts as scalar too, see [DefaultSerializer#holdsScalars(Class)]: it is of [Kind#AS_READ],
    /// so it gets the value as read.
    ///
    /// The readers are static methods that `readScalar` picks with a `switch`: they were lambdas
    /// called through one `Function#apply`, which has too many implementations for the JIT to inline,
    /// so every value read paid for a virtual call.
    private static final class Scalars {

        private static final Map<Class<?>, Kind> KINDS_BY_CLASS = new HashMap<>();

        // the kind of every class, computed once per class
        private static final ClassValue<Kind> KINDS = new ClassValue<>() {
            @Override
            protected Kind computeValue(Class<?> type) {
                Kind kind = KINDS_BY_CLASS.get(type);
                if (kind != null) {
                    return kind;
                }
                for (Class<?> valueClass : KINDS_BY_CLASS.keySet()) {
                    if (type.isAssignableFrom(valueClass)) {
                        return Kind.AS_READ;
                    }
                }
                return Kind.NONE;
            }
        };

        // what wholePart returns for a value it can't convert directly
        private static final long NOT_WHOLE = Long.MIN_VALUE;

        static {
            register(String.class, null, Kind.STRING);
            register(Byte.class, byte.class, Kind.BYTE);
            register(Short.class, short.class, Kind.SHORT);
            register(Integer.class, int.class, Kind.INT);
            register(Long.class, long.class, Kind.LONG);
            register(Float.class, float.class, Kind.FLOAT);
            register(Double.class, double.class, Kind.DOUBLE);
            register(Character.class, char.class, Kind.CHAR);
            register(Boolean.class, boolean.class, Kind.BOOLEAN);
            register(BigDecimal.class, null, Kind.BIG_DECIMAL);
            register(BigInteger.class, null, Kind.BIG_INTEGER);
        }

        /// The kind of `type`: its reader if it is a scalar type, [Kind#AS_READ] for a supertype of
        /// one, [Kind#NONE] for any other type.
        static Kind kind(Class<?> type) {
            return KINDS.get(type);
        }

        /// Registers `kind` for `type` and for its primitive type, if it has one.
        private static void register(Class<?> type, @Nullable Class<?> primitive, Kind kind) {
            KINDS_BY_CLASS.put(type, kind);
            if (primitive != null) {
                KINDS_BY_CLASS.put(primitive, kind);
            }
        }

        /// The text of a value; `null` for `null` and an empty text, which are no value.
        private static @Nullable String nonEmptyText(@Nullable Object value) {
            if (value == null) {
                // String.valueOf(null) is "null", which would then be parsed
                return null;
            }
            String text = String.valueOf(value);
            return text.isEmpty() ? null : text;
        }

        // not nonEmptyText: that reads "" as no value, which suits numbers but makes an empty string
        // impossible to configure
        static @Nullable String readString(@Nullable Object value) {
            return value == null ? null : String.valueOf(value);
        }

        // true, yes and on are true, as YAML 1.1 reads them; anything else is false
        static @Nullable Boolean readBoolean(@Nullable Object value) {
            if (value instanceof Boolean bool) {
                return bool;
            }
            String text = nonEmptyText(value);
            return text == null ? null : DataObject.parseBoolean(text);
        }

        // text formats store chars as one character strings
        static @Nullable Character readChar(@Nullable Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof Character c) {
                return c;
            }
            String text = String.valueOf(value);
            if (text.length() != 1) {
                throw new IllegalArgumentException("Invalid input: expected a character, got the string: " + text);
            }
            return text.charAt(0);
        }

        // Gson and Jackson's TOML parser read decimals as BigDecimal. Its doubleValue() and
        // floatValue() are correctly rounded (since Java 21), so they give what parsing its text
        // gives, without building the text. Other numbers, e.g. a Float, still go through their text,
        // so that 3.11f is read as 3.11 and not as 3.109999895095825.
        static @Nullable Double readDouble(@Nullable Object value) {
            if (value instanceof Double d) {
                return d;
            }
            if (value instanceof BigDecimal decimal) {
                return decimal.doubleValue();
            }
            String text = nonEmptyText(value);
            return text == null ? null : Double.parseDouble(text);
        }

        static @Nullable Float readFloat(@Nullable Object value) {
            if (value instanceof Float f) {
                return f;
            }
            if (value instanceof BigDecimal decimal) {
                return decimal.floatValue();
            }
            String text = nonEmptyText(value);
            return text == null ? null : Float.parseFloat(text);
        }

        // parsed directly, going through double / long lost precision and overflowed past 2^63
        static @Nullable BigDecimal readBigDecimal(@Nullable Object value) {
            if (value instanceof BigDecimal decimal) {
                return decimal;
            }
            String text = nonEmptyText(value);
            return text == null ? null : new BigDecimal(text);
        }

        // The whole-number types: a value of the type is kept, a whole number or a BigDecimal whose
        // whole part fits a long is converted directly when it is in the type's range, and anything
        // else is cut at its decimal point as text and parsed, so a value out of range fails.

        static @Nullable Byte readByte(@Nullable Object value) {
            if (value instanceof Byte b) {
                return b;
            }
            long whole = wholePart(value);
            if (whole != NOT_WHOLE && whole == (byte) whole) {
                return (byte) whole;
            }
            String digits = wholeDigits(value);
            return digits == null ? null : Byte.parseByte(digits);
        }

        static @Nullable Short readShort(@Nullable Object value) {
            if (value instanceof Short s) {
                return s;
            }
            long whole = wholePart(value);
            if (whole != NOT_WHOLE && whole == (short) whole) {
                return (short) whole;
            }
            String digits = wholeDigits(value);
            return digits == null ? null : Short.parseShort(digits);
        }

        static @Nullable Integer readInt(@Nullable Object value) {
            if (value instanceof Integer i) {
                return i;
            }
            long whole = wholePart(value);
            if (whole != NOT_WHOLE && whole == (int) whole) {
                return (int) whole;
            }
            String digits = wholeDigits(value);
            return digits == null ? null : Integer.parseInt(digits);
        }

        static @Nullable Long readLong(@Nullable Object value) {
            if (value instanceof Long l) {
                return l;
            }
            long whole = wholePart(value);
            if (whole != NOT_WHOLE) {
                return whole;
            }
            String digits = wholeDigits(value);
            return digits == null ? null : Long.parseLong(digits);
        }

        static @Nullable BigInteger readBigInteger(@Nullable Object value) {
            if (value instanceof BigInteger integer) {
                return integer;
            }
            long whole = wholePart(value);
            if (whole != NOT_WHOLE) {
                return BigInteger.valueOf(whole);
            }
            String digits = wholeDigits(value);
            return digits == null ? null : new BigInteger(digits);
        }

        /// The text of `value` cut at its decimal point, for a whole-number type to parse; `null` for
        /// no value.
        private static @Nullable String wholeDigits(@Nullable Object value) {
            String text = nonEmptyText(value);
            if (text == null) {
                return null;
            }
            // a whole number can arrive in decimal form, e.g. "5.0" from a double, or with an exponent
            // ("2.0E9"), which double uses from 10^7 on; cutting that at the '.' gave 2
            if (text.indexOf('e') != -1 || text.indexOf('E') != -1) {
                return new BigDecimal(text).toBigInteger().toString();
            }
            int dot = text.indexOf('.');
            return dot == -1 ? text : text.substring(0, dot);
        }

        /// `value` cut at its decimal point, as its text is cut, if it is a whole number (`Integer`,
        /// `Long`, `Short`, `Byte`, `BigInteger`) or a `BigDecimal` whose whole part fits a `long`;
        /// [#NOT_WHOLE] otherwise, also for `null` and for `Long.MIN_VALUE` itself, which then goes
        /// through its text. Doubles and floats are left to their text: the shortest text of a large
        /// double is not its exact value (`1.2345678901234567E18` is read as `1234567890123456700`).
        private static long wholePart(@Nullable Object value) {
            if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
                return ((Number) value).longValue();
            }
            if (value instanceof BigInteger integer) {
                return integer.bitLength() < Long.SIZE ? integer.longValue() : NOT_WHOLE;
            }
            if (value instanceof BigDecimal decimal) {
                // towards zero, as cutting the text at the '.' does ("-8080.9" is -8080)
                BigDecimal whole = decimal.scale() > 0 ? decimal.setScale(0, RoundingMode.DOWN) : decimal;
                // at most 18 digits before the point always fit a long
                return whole.precision() - whole.scale() <= 18 ? whole.longValue() : NOT_WHOLE;
            }
            return NOT_WHOLE;
        }
    }

    /// What a class is for reading scalars: a [`scalar`][Scalars] type with its reader, a supertype
    /// of one ([#AS_READ]), which gets the value as read, or neither ([#NONE]).
    private enum Kind {
        NONE,
        AS_READ,
        STRING,
        BOOLEAN,
        CHAR,
        BYTE,
        SHORT,
        INT,
        LONG,
        FLOAT,
        DOUBLE,
        BIG_DECIMAL,
        BIG_INTEGER;

        /// Whether a class of this kind is a scalar type, or a supertype of one.
        boolean scalar() {
            return this != NONE;
        }

        /// Whether a value read for a class of this kind is converted, not kept as read.
        boolean converts() {
            return this != NONE && this != AS_READ;
        }
    }
}
