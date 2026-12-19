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
import com.mrivanplays.annotationconfig.core.internal.ValidateMethods;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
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
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
final class DefaultSerializer implements FieldTypeSerializer<Object> {

    static final DefaultSerializer INSTANCE = new DefaultSerializer();

    private static final String INACCESSIBLE = "A field became inaccessible";

    private static final System.Logger LOGGER = System.getLogger("com.mrivanplays.annotationconfig.serialization");

    private static final Set<Class<?>> NAGGED_RECORDS = ConcurrentHashMap.newKeySet();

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

    private static boolean isListOrArray(Class<?> type) {
        return type.isArray() || List.class.isAssignableFrom(type) || isSet(type);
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
        if (isListOrArray(type)) {
            return null;
        }
        return annotations
                .getAnnotation(Polymorphic.class)
                .map(polymorphic -> PolymorphicInfo.of(polymorphic, type))
                .orElseGet(() -> PolymorphicInfo.ofType(type));
    }

    /// What the elements of a list or array read of the field's annotations: only its [Polymorphic],
    /// which applies to them. Writing passes the elements all of them.
    private static AnnotationAccessor elementAnnotations(AnnotationAccessor annotations) {
        return annotations
                .getAnnotation(Polymorphic.class)
                .<AnnotationAccessor>map(AnnotationAccessorImpl::only)
                .orElse(AnnotationAccessor.EMPTY);
    }

    /// The value's place in the config, for error messages.
    private static String describe(SerializationContext<?> context) {
        return context.getName()
                .map(name -> "the field '" + name + "'")
                .orElseGet(() -> "an element of type " + context.getClassType().getName());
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

    /// The serializer of the field, see [Serializers#of(FieldInfo,FieldTypeSerializer)]; this one if
    /// there is no other.
    private FieldTypeSerializer<Object> serializerFor(FieldInfo info) {
        return Serializers.of(info, this);
    }

    /// `value` written by `serializer`, as the writers take it (see [#written(DataObject,FieldTypeSerializer)]);
    /// [#NO_VALUE] if it writes nothing (an empty data object), which leaves the element, map entry or
    /// field out.
    ///
    /// @throws NullPointerException if the serializer returns `null`
    private static @Nullable Object write(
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

    /// The value of the field `info` of `instance`.
    private static @Nullable Object fieldValue(FieldInfo info, Object instance) {
        try {
            return info.ensureAccessible().get(instance);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
    }

    /// The context of a field of a custom data type or record, which holds `value`.
    private static SerializationContext<Object> fieldContext(
            FieldInfo info, Object value, SerializationContext<?> context) {
        return SerializationContext.forField(info.field(), value, context.getAnnotatedConfig(), context.getSettings());
    }

    /// The context of the elements or map values of the context's value, which are of `type`.
    private static SerializationContext<Object> elementContext(Type type, SerializationContext<?> context) {
        return SerializationContext.of(
                ClassInfo.rawClass(type), type, context.getAnnotatedConfig(), context.getSettings());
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
        return kind.scalar() && Scalars.isType(raw.getClass());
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
        return value instanceof Map || Scalars.isType(value.getClass());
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

    /// What the values of a map are read and written with of the map's annotations: the subtree of
    /// element serializers of its value type (`Map<K, @Serializer(...) V>`), nothing else.
    private static AnnotationAccessor mapValueAnnotations(AnnotationAccessor annotations) {
        return AnnotationAccessorImpl.withElements(
                AnnotationAccessor.EMPTY, AnnotationAccessorImpl.element(annotations, 1));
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

    /// `source`, an array, as an array of `arrayType`, whose components are scalars.
    private static Object castArray(Class<?> arrayType, Object source) {
        Class<?> component = arrayType.getComponentType();
        Kind kind = Scalars.kind(component);
        int length = Array.getLength(source);
        Object result = Array.newInstance(component, length);
        Object[] objects = source instanceof Object[] array ? array : null;
        if (component.isPrimitive()) {
            for (int i = 0; i < length; i++) {
                Object converted = readScalar(objects != null ? objects[i] : Array.get(source, i), kind);
                if (converted == null) {
                    throw new IllegalArgumentException(
                            "No value for element " + i + " of " + component.getName() + " array");
                }
                Array.set(result, i, converted);
            }
        } else {
            @Nullable Object[] out = (Object[]) result;
            for (int i = 0; i < length; i++) {
                out[i] = readScalar(objects != null ? objects[i] : Array.get(source, i), kind);
            }
        }
        return result;
    }

    /// Converts the values of `map`, read for a `Map<K, V>` field, to `V`: numbers and text to its
    /// type, lists and maps by their own type arguments. A value that can't be converted is kept as
    /// it was read, unless a `@Validate` method rejected it. A `V` with a serializer (see [#mapValueSerializer])
    /// is read by it, which doesn't keep a value it can't read.
    private void convertMapValues(
            Map<String, @Nullable Object> map, SerializationContext<?> context, AnnotationAccessor annotations) {
        Type valueType = typeArgument(context, 1);
        if (valueType == null) {
            return;
        }
        Class<?> valueClass = ClassInfo.rawClass(valueType);
        AnnotationAccessor valueAnnotations = mapValueAnnotations(annotations);
        FieldTypeSerializer<Object> serializer = this.mapValueSerializer(valueType, valueAnnotations);
        if (serializer != null) {
            // in a method of its own, so that this one stays small enough for the JIT to inline it
            this.readMapValues(map, valueType, serializer, valueAnnotations, context);
            return;
        }
        if (valueClass == Object.class) {
            return;
        }
        Kind kind = Scalars.kind(valueClass);
        boolean scalar = kind.scalar();
        boolean container =
                List.class.isAssignableFrom(valueClass) || isSet(valueClass) || Map.class.isAssignableFrom(valueClass);
        if (!scalar && !container) {
            // other objects are not supported as values of maps
            return;
        }
        SerializationContext<Object> valueContext = elementContext(valueType, context);
        for (Map.Entry<String, @Nullable Object> entry : map.entrySet()) {
            Object value = entry.getValue();
            try {
                if (value != null && readsAsScalar(value, kind)) {
                    entry.setValue(readScalar(value, kind));
                } else if (container && (value instanceof List || value instanceof Map)) {
                    entry.setValue(
                            this.deserialize(new DataObject(value, true), valueContext, AnnotationAccessor.EMPTY));
                }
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
        if (singleValue) {
            if (fieldType.isArray()) {
                return this.readArray(dataRaw, fieldType, context, annotations);
            }
            if (dataRaw instanceof List<?> list) {
                return this.readList(list, fieldType, context, annotations);
            }
            if (fieldType.isAssignableFrom(List.class) || isSet(fieldType)) {
                // an empty string is no elements, any other single value a list of that one element
                return this.readList(asList(dataRaw), fieldType, context, annotations);
            }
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
            this.convertMapValues(map, context, annotations);
            return map;
        }
        return this.readValue(data, fieldType, context, annotations);
    }

    /// The enum constant, object or record of the type `fieldType` read from `data`, or a list, set
    /// or array of the one section `data` holds. Not part of
    /// [#deserialize(DataObject,SerializationContext,AnnotationAccessor,boolean)], so that it stays
    /// small enough for the JIT to inline it into the loops that call it (325 bytes of bytecode):
    /// only then can it leave out the data object and context those create for every value read.
    private Object readValue(
            DataObject data, Class<?> fieldType, SerializationContext<Object> context, AnnotationAccessor annotations) {
        // read only: the maps in it are the read maps themselves, not copies
        Map<String, @Nullable Object> dataMap = data.mapView();
        // a section where a list is expected is one element, as any other single value is
        if (fieldType.isArray()) {
            return this.readArray(dataMap, fieldType, context, annotations);
        }
        if (fieldType.isAssignableFrom(List.class) || isSet(fieldType)) {
            return this.readList(List.of(dataMap), fieldType, context, annotations);
        }
        if (dataMap.isEmpty()) {
            if (isEmptyText(data.getAsObject()) && fieldType.isAssignableFrom(Map.class)) {
                // an empty string is no entries, as it is no elements in a list, set or array
                return new LinkedHashMap<String, @Nullable Object>();
            }
            return fieldType.isEnum()
                    ? deserializeEnum(fieldType, data.getAsString())
                    : this.readOneFieldType(data, context);
        }
        return fieldType.isRecord() ? this.readRecord(fieldType, dataMap, context) : this.readObject(dataMap, context);
    }

    /// The array read from `dataRaw` for a field of the array type `fieldType`.
    private Object readArray(
            Object dataRaw, Class<?> fieldType, SerializationContext<?> context, AnnotationAccessor annotations) {
        if (dataRaw.getClass().isArray()
                && isScalarArray(fieldType)
                && AnnotationAccessorImpl.element(annotations, 0) == null) {
            return castArray(fieldType, dataRaw);
        }
        Class<?> type = fieldType.getComponentType();
        // SnakeYAML (and others) return a list instead of an array for all types
        List<?> read = asList(dataRaw);
        Object arr = Array.newInstance(type, read.size());
        if (read.isEmpty()) {
            return arr;
        }
        ElementReader reader = this.elementReader(type, context, annotations);
        for (int i = 0; i < read.size(); i++) {
            Array.set(arr, i, reader.read(read.get(i)));
        }
        return arr;
    }

    /// The list, or set for a set field, read from `read` for a field of the type `fieldType`.
    private Object readList(
            List<?> read, Class<?> fieldType, SerializationContext<?> context, AnnotationAccessor annotations) {
        List<@Nullable Object> ret = new ArrayList<>(read.size());
        if (!read.isEmpty()) {
            ElementReader reader = this.elementReader(listElementGenericType(context), context, annotations);
            for (Object o : read) {
                ret.add(reader.read(o));
            }
        }
        return isSet(fieldType) ? toSet(fieldType, ret, context) : ret;
    }

    /// A value of the context's type, a type with exactly one field, whose field is read from the
    /// single value `data`.
    private Object readOneFieldType(DataObject data, SerializationContext<Object> context) {
        Object instance = instanceFor(context);
        FieldInfo info = onlyField(
                instance,
                ClassInfo.of(instance.getClass()).dataFields(findStaticFields(context)),
                "read " + data + " as");
        // its value is read as the value of a field of an object is: one read as no value keeps the
        // field's value with USE_DEFAULT_VALUE, as a primitive one always does
        setField(info, instance, this.readField(info, instance, data.getAsObject(), context, nullReadHandle(context)));
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// The one field of `fields`, the fields of `value`'s class, through which it is read from and
    /// written as a bare value.
    ///
    /// @param action what can't be done without it, for the error: "read 5 as", "write"
    /// @throws IllegalArgumentException if the class has no field, more than one, or its only one is
    ///   ignored
    private static FieldInfo onlyField(Object value, List<FieldInfo> fields, String action) {
        String problem = fields.isEmpty()
                ? "it has no fields"
                : fields.size() > 1
                        ? "it has more than one field, so it needs a section"
                        : fields.getFirst().ignored() ? "its only field is ignored" : null;
        if (problem != null) {
            throw new IllegalArgumentException(
                    "Can't " + action + " a " + value.getClass().getName() + ": " + problem);
        }
        return fields.getFirst();
    }

    /// The record of the type `type` read from the section `dataMap`.
    private Object readRecord(
            Class<?> type, Map<String, @Nullable Object> dataMap, SerializationContext<Object> context) {
        ClassInfo.RecordInfo record = ClassInfo.of(type).record();
        if (!record.accessible()) {
            throw new IllegalStateException("ctor of record is not accessible '" + type.getName() + "'");
        }
        NullReadHandleOption nullReadHandle = nullReadHandle(context);
        List<FieldInfo> components = record.components();
        @Nullable Object[] ctorValues = new @Nullable Object[components.size()];
        Object current = null;
        boolean currentRead = false;
        for (int i = 0; i < components.size(); i++) {
            FieldInfo component = components.get(i);
            if ((component.ignored() || component.rawConfig()) && NAGGED_RECORDS.add(type)) {
                LOGGER.log(
                        System.Logger.Level.WARNING,
                        "@Ignore and @RawConfig are not supported on record components and are"
                                + " ignored, which may become an error in a future release. Record: {0}, "
                                + "component: {1}",
                        type.getName(),
                        component.name());
            }
            Object raw = dataMap.get(component.key());
            // a missing component (or null, which counts as missing) is not read, as a missing option
            // of a config: it keeps its value with every null read handler, and isn't rejected
            Object read = raw != null ? this.readField(component, null, raw, context, nullReadHandle) : NO_VALUE;
            if (read == NO_VALUE) {
                // its value in the record the field holds, as a field of an object keeps its value
                if (!currentRead) {
                    current = currentValue(context);
                    currentRead = true;
                }
                read = current != null ? fieldValue(component, current) : null;
            }
            // a primitive component without a value is zero
            ctorValues[i] = read != null ? read : record.primitiveDefault(i);
        }
        Object instance;
        try {
            instance = record.constructor().newInstance(ctorValues);
        } catch (InvocationTargetException e) {
            throw new IllegalArgumentException(
                    "ctor of '" + type.getName() + "' threw an exception: " + ValidateMethods.message(e.getCause()), e);
        } catch (InstantiationException e) {
            throw new IllegalStateException("could not instantiate '" + type.getName() + "'", e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("ctor became inaccessible '" + type.getName() + "'", e);
        }
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// A value of the context's type, a custom data type, whose fields are read from the section
    /// `dataMap`.
    private Object readObject(Map<String, @Nullable Object> dataMap, SerializationContext<Object> context) {
        NullReadHandleOption nullReadHandle = nullReadHandle(context);
        Object instance = instanceFor(context);
        for (FieldInfo info : ClassInfo.of(instance.getClass()).dataFields(findStaticFields(context))) {
            Object raw = dataMap.get(info.key());
            // as for the options of a config: a field missing from the file keeps its value, and
            // so does one read as null; an empty value is no value, which SET_NULL sets
            if (!info.ignored() && raw != null) {
                setField(info, instance, this.readField(info, instance, raw, context, nullReadHandle));
            }
        }
        ValidateMethods.run(instance, context.getName().orElse(null), context.getSettings());
        return instance;
    }

    /// The value of the field `info` of `instance` (`null` for a record component) read from `raw`:
    /// by the scalar readers when the default serializer reads it, else by its serializer, then
    /// checked by its rules. [#NO_VALUE] when the field keeps its value: it is read as no value and
    /// `NULL_READ_HANDLER` is `USE_DEFAULT_VALUE` or it is primitive, or a rule keeps the default.
    ///
    /// @throws IllegalArgumentException if it is read as no value and has `@RejectNull`, or
    ///   `NULL_READ_HANDLER` is `FAIL`
    private @Nullable Object readField(
            FieldInfo info,
            @Nullable Object instance,
            @Nullable Object raw,
            SerializationContext<?> context,
            NullReadHandleOption nullReadHandle) {
        FieldTypeSerializer<Object> serializer = this.serializerFor(info);
        Object read = serializer == this ? readScalarField(raw, info.type()) : SerializationAccess.NOT_SCALAR;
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
        if (value == NO_VALUE) {
            return;
        }
        try {
            info.ensureAccessible().set(instance, value);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
    }

    private static NullReadHandleOption nullReadHandle(SerializationContext<?> context) {
        return context.getSettings().get(ACDefaultSettings.NULL_READ_HANDLER).orElseThrow();
    }

    /// The reader of the elements of a list or array whose elements are of `elementType`.
    private ElementReader elementReader(
            Type elementType, SerializationContext<?> context, AnnotationAccessor annotations) {
        AnnotationAccessor elementAnnotations = AnnotationAccessorImpl.withElements(
                elementAnnotations(annotations), AnnotationAccessorImpl.element(annotations, 0));
        return ElementReader.of(
                this.elementSerializer(elementType, elementAnnotations), elementType, context, elementAnnotations);
    }

    /// The serializer of the elements or map values of `type`, read and written with `annotations`:
    /// the one a `@Serializer` names (see [#ownSerializer]), else the one registered for `type`, else
    /// this one.
    private FieldTypeSerializer<Object> elementSerializer(Type type, AnnotationAccessor annotations) {
        FieldTypeSerializer<Object> own = this.ownSerializer(ClassInfo.rawClass(type), annotations);
        return own != null ? own : Serializers.registered(type, this);
    }

    /// The serializer of the elements (or map values) of `type` that a `@Serializer` names: on their
    /// type where it is used (the tree `annotations` carry, as in `List<@Serializer(...) Foo>`), else
    /// on the declaration of `type`; `null` if neither does. With a `@Polymorphic` of the elements
    /// (`annotations`, or the declaration of `type`), it writes and reads the sections of the
    /// implementations, see [PolymorphicSerializer].
    ///
    /// @throws IllegalArgumentException if the serializer can't be created
    private @Nullable FieldTypeSerializer<Object> ownSerializer(Class<?> type, AnnotationAccessor annotations) {
        SerializerNode node = AnnotationAccessorImpl.node(annotations);
        FieldTypeSerializer<Object> own = node == null ? null : node.serializer();
        if (own == null) {
            own = Serializers.declared(type);
        }
        return own == null ? null : Serializers.polymorphic(polymorphic(type, annotations), own);
    }

    /// The values of a `Map<K, V>` field, of `valueType`, read in place by `serializer` (see
    /// [#mapValueSerializer]).
    private void readMapValues(
            Map<String, @Nullable Object> map,
            Type valueType,
            FieldTypeSerializer<Object> serializer,
            AnnotationAccessor valueAnnotations,
            SerializationContext<?> context) {
        ElementReader reader = ElementReader.of(serializer, valueType, context, valueAnnotations);
        map.replaceAll((_, value) -> reader.read(value));
    }

    /// The serializer of the values of a map, of `valueType`, read and written with
    /// `valueAnnotations` (see [#elementSerializer]); `null` if that is this one and no `@Serializer`
    /// is deeper in their type (`Map<K, List<@Serializer(...) V>>`): the values are then read and
    /// written as they are.
    private @Nullable FieldTypeSerializer<Object> mapValueSerializer(
            Type valueType, AnnotationAccessor valueAnnotations) {
        FieldTypeSerializer<Object> serializer = this.elementSerializer(valueType, valueAnnotations);
        return serializer != this || AnnotationAccessorImpl.node(valueAnnotations) != null ? serializer : null;
    }

    /// Reads the elements of a list or array, or the values of a map, of a type of `kind`: a scalar
    /// by its reader, as a parser may read small numbers as `Integer` even for a `List<Long>`, and
    /// anything else by `serializer`. The kind is looked up once per list, not once per element.
    private record ElementReader(
            Kind kind,
            FieldTypeSerializer<Object> serializer,
            SerializationContext<Object> context,
            AnnotationAccessor annotations) {

        /// A reader of values of `type` by `serializer`, their serializer. Only the default serializer
        /// reads scalars by their readers: any other reads every value, also a scalar.
        static ElementReader of(
                FieldTypeSerializer<Object> serializer,
                Type type,
                SerializationContext<?> context,
                AnnotationAccessor annotations) {
            return new ElementReader(
                    serializer == INSTANCE ? Scalars.kind(ClassInfo.rawClass(type)) : Kind.NONE,
                    serializer,
                    elementContext(type, context),
                    annotations);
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
        if (data.isSingleValue()) {
            throw new IllegalArgumentException("Can't read "
                    + describe(context)
                    + " from "
                    + data
                    + ": it is @Polymorphic, so it needs a section with a '"
                    + polymorphic.discriminator()
                    + "' key naming its type");
        }
        Map<String, @Nullable Object> section = data.mapView();
        Object current = currentValue(context);
        Class<?> type = polymorphic.typeOf(section, current, () -> describe(context));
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
        SerializationContext<Object> typed = current != null && current.getClass() == type
                ? SerializationContext.of(
                        context.getName().orElse(null),
                        current,
                        type,
                        type,
                        context.getAnnotatedConfig(),
                        context.getSettings())
                : SerializationContext.of(type, type, context.getAnnotatedConfig(), context.getSettings());
        // the discriminator stays in the data: no field has its key, so it is not read
        return this.deserialize(data, typed, AnnotationAccessor.EMPTY, false);
    }

    @Override
    public DataObject serialize(Object value, SerializationContext<Object> context, AnnotationAccessor annotations) {
        if (value instanceof Map<?, ?> map) {
            // one copy, which the caller takes as it is; a data object made from the map copied it, and
            // the caller copied it again out of the data object
            return DataObject.owning(this.serializeMap(map, context, annotations));
        }
        if (Scalars.isType(value.getClass())) {
            return new DataObject(value);
        }
        if (value instanceof DataObject data) {
            return data;
        }
        Class<?> fieldType = context.getClassType();
        if (fieldType.isEnum()) {
            // name() rather than toString(): toString may be overridden, and constants with a body are
            // subclasses of the enum, which broke the old reflective lookup of name()
            return new DataObject(
                    value instanceof Enum<?> constant ? constant.name().toLowerCase(Locale.ROOT) : value.toString());
        }
        if (value instanceof List<?> || value instanceof Set<?>) {
            // a set is written as a list, in its iteration order
            Collection<?> values = (Collection<?>) value;
            if (values.isEmpty()) {
                return new DataObject(values instanceof List ? values : new ArrayList<>());
            }
            return this.serializeElements(values, listElementGenericType(context), context, annotations);
        }
        if (fieldType.isArray()) {
            if (isScalarArray(fieldType) && AnnotationAccessorImpl.element(annotations, 0) == null) {
                return new DataObject(value);
            }
            return this.serializeElements(
                    Arrays.asList((Object[]) value), fieldType.getComponentType(), context, annotations);
        }
        PolymorphicInfo polymorphic = polymorphic(fieldType, annotations);
        if (polymorphic != null) {
            return this.serializePolymorphic(polymorphic, value, context, annotations);
        }
        // static fields only with FIND_STATIC_FIELDS, and never synthetic ones: a class with one field
        // and a constant is written as that one field's value, as a class with only the field is
        List<FieldInfo> fields = ClassInfo.of(value.getClass()).dataFields(findStaticFields(context));
        if (fields.size() > 1) {
            return DataObject.owning(
                    this.serializeFields(value, fields, context, LinkedHashMap.newLinkedHashMap(fields.size())));
        }
        return this.serializeOneFieldType(value, fields, context);
    }

    private DataObject serializeOneFieldType(
            Object value, List<FieldInfo> fields, SerializationContext<Object> context) {
        FieldInfo info = onlyField(value, fields, "write");
        Object fieldValue = fieldValue(info, value);
        if (fieldValue == null) {
            throw new IllegalArgumentException(
                    "Can't write a " + value.getClass().getName() + ": its only field is null");
        }
        boolean validate = context.getSettings()
                .get(ACDefaultSettings.VALIDATE_BEFORE_DUMP)
                .orElse(false);
        if (validate) {
            FieldValidation.validateForDump(info, info.key(), fieldValue, context.getSettings());
        }
        DataObject result = this.serializerFor(info)
                .serialize(fieldValue, fieldContext(info, fieldValue, context), info.accessor());
        if (validate) {
            ValidateMethods.runForDump(value, context.getName().orElse(null));
        }
        return result;
    }

    /// `value`, of an implementation of a `@Polymorphic` type, as a section with the discriminator
    /// first, also for a class with one field or none. An implementation with a serializer (declared
    /// or registered) writes the rest of the section.
    private DataObject serializePolymorphic(
            PolymorphicInfo polymorphic,
            Object value,
            SerializationContext<Object> context,
            AnnotationAccessor annotations) {
        FieldTypeSerializer<Object> own = Serializers.implementation(value.getClass());
        if (own != null) {
            return PolymorphicSerializer.write(polymorphic, own, value, context, annotations);
        }
        boolean findStaticFields = findStaticFields(context);
        polymorphic.checkStaticFields(findStaticFields);
        List<FieldInfo> fields = ClassInfo.of(value.getClass()).dataFields(findStaticFields);
        Map<String, @Nullable Object> section = LinkedHashMap.newLinkedHashMap(fields.size() + 1);
        section.put(polymorphic.discriminator(), polymorphic.nameOf(value.getClass(), () -> describe(context)));
        return DataObject.owning(this.serializeFields(value, fields, context, section));
    }

    /// The elements of a list, set or array, whose elements are of `elementType`, as a list.
    private DataObject serializeElements(
            Collection<?> values, Type elementType, SerializationContext<?> context, AnnotationAccessor annotations) {
        AnnotationAccessor elementAnnotations =
                AnnotationAccessorImpl.withElements(annotations, AnnotationAccessorImpl.element(annotations, 0));
        FieldTypeSerializer<Object> serializer = this.elementSerializer(elementType, elementAnnotations);
        SerializationContext<Object> elementContext = elementContext(elementType, context);
        List<@Nullable Object> list = new ArrayList<>(values.size());
        for (Object element : values) {
            if (element == null || (serializer == this && writesAsIs(element))) {
                // null is kept; BigDecimal and BigInteger are kept as they are: every writer writes them
                // exactly. An element type with a serializer
                // of its own or a registered one is written by it, also a scalar
                list.add(element);
                continue;
            }
            Object written = write(serializer, element, elementContext, elementAnnotations);
            if (written != NO_VALUE) {
                list.add(written);
            }
        }
        return new DataObject(list);
    }

    /// The entries of `map`, the value of a `Map<K, V>` field, with each key turned into its text and
    /// each value written by the serializer of `V` (see [#mapValueSerializer]); as they are if `V`
    /// has none.
    private Map<String, @Nullable Object> serializeMap(
            Map<?, ?> map, SerializationContext<?> context, AnnotationAccessor annotations) {
        Type valueType = typeArgument(context, 1);
        AnnotationAccessor valueAnnotations = mapValueAnnotations(annotations);
        FieldTypeSerializer<Object> serializer =
                valueType == null ? null : this.mapValueSerializer(valueType, valueAnnotations);
        if (serializer == null) {
            return MapUtils.deepCopyWithStringKeys(map);
        }
        SerializationContext<Object> valueContext = elementContext(valueType, context);
        Map<String, @Nullable Object> written = LinkedHashMap.newLinkedHashMap(map.size());
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            Object value = entry.getValue();
            // as for the elements of a list: a serializer that writes nothing leaves the entry out
            Object writtenValue = value == null ? null : write(serializer, value, valueContext, valueAnnotations);
            if (writtenValue != NO_VALUE) {
                written.put(String.valueOf(entry.getKey()), writtenValue);
            }
        }
        return written;
    }

    /// Puts the written values of `value`'s `fields` into `section`, which it returns. Ignored fields
    /// and fields without a value are left out.
    private Map<String, @Nullable Object> serializeFields(
            Object value,
            List<FieldInfo> fields,
            SerializationContext<Object> context,
            Map<String, @Nullable Object> section) {
        boolean validate = context.getSettings()
                .get(ACDefaultSettings.VALIDATE_BEFORE_DUMP)
                .orElse(false);
        for (FieldInfo info : fields) {
            Object fieldValue = info.ignored() ? null : fieldValue(info, value);
            if (fieldValue == null) {
                continue;
            }
            if (validate) {
                FieldValidation.validateForDump(info, info.key(), fieldValue, context.getSettings());
            }
            Object written = write(
                    this.serializerFor(info), fieldValue, fieldContext(info, fieldValue, context), info.accessor());
            if (written != NO_VALUE) {
                section.put(info.key(), written);
            }
        }
        if (validate) {
            ValidateMethods.runForDump(value, context.getName().orElse(null));
        }
        return section;
    }

    /// The scalar types: text, booleans, characters and numbers. Their values are handed to the
    /// writers as they are, as every writer writes them itself (BigDecimal and BigInteger exactly),
    /// and a value read for one of them is converted by `readScalar`. Any other type, such as `UUID`
    /// or `Duration`, needs a serializer in [SerializerRegistry].
    ///
    /// A field of a supertype of a scalar type (`Object`, `Number`, `CharSequence`, `Comparable`,
    /// ...) counts as scalar too, see [#isType]: it is of [Kind#AS_READ], so it gets the value as
    /// read.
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
                if (type.isPrimitive()) {
                    return Kind.AS_READ;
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

        /// Whether `type` is a scalar type, primitive or boxed, or a supertype of one. Values of other
        /// types are written by their serializer, and a value read for a field of another type is
        /// converted by its serializer.
        static boolean isType(Class<?> type) {
            return KINDS.get(type).scalar();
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
