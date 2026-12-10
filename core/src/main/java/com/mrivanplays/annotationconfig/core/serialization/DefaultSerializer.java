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
import com.mrivanplays.annotationconfig.core.internal.EmptyPropertiesValue;
import com.mrivanplays.annotationconfig.core.internal.FieldInfo;
import com.mrivanplays.annotationconfig.core.internal.FieldValidation;
import com.mrivanplays.annotationconfig.core.internal.PolymorphicInfo;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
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
import java.util.function.Function;
import java.util.function.LongFunction;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
final class DefaultSerializer implements FieldTypeSerializer<Object> {

  static final DefaultSerializer INSTANCE = new DefaultSerializer();

  private static final String INACCESSIBLE = "A field became inaccessible";

  private static final System.Logger LOGGER =
      System.getLogger("com.mrivanplays.annotationconfig.serialization");

  // records whose unsupported annotations have been reported, so it happens once per record
  private static final Set<Class<?>> NAGGED_RECORDS = ConcurrentHashMap.newKeySet();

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
    throw new IllegalArgumentException(
        keyPrefix(context)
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
  private static @Nullable PolymorphicInfo polymorphic(
      Class<?> type, AnnotationAccessor annotations) {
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
    Optional<Polymorphic> polymorphic = annotations.getAnnotation(Polymorphic.class);
    return polymorphic.isPresent()
        ? AnnotationAccessorImpl.only(polymorphic.get())
        : AnnotationAccessor.EMPTY;
  }

  /// The value's place in the config, for error messages.
  private static String describe(SerializationContext<?> context) {
    return context
        .getName()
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

  /// The serializer registered for `type`, else this one.
  @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
  private FieldTypeSerializer<Object> serializerFor(Type type) {
    return (FieldTypeSerializer<Object>)
        SerializerRegistry.INSTANCE.getSerializer(type).orElse(this);
  }

  private static void callParentSerializer(
      List<@Nullable Object> toSerialize,
      Class<?> neededType,
      FieldTypeSerializer<Object> serializer,
      SerializationContext<Object> serializationContext,
      Object val,
      AnnotationAccessor annotations) {
    DataObject serialized = serializer.serialize(val, serializationContext, annotations);
    //noinspection ConstantValue: a serializer written in Java can still return null
    if (serialized == null) {
      // the message is built only here: this runs for every element written
      throw new NullPointerException(
          "Expected DataObject, but got null ; Serialized type: " + neededType.getName());
    }
    if (serialized.isEmpty()) {
      return;
    }
    toSerialize.add(written(serialized, serializer));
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

  /// `value`, read for a field of `type`, converted to `type` by its [`scalar`][Scalars] reader;
  /// kept as it is for a type without one (`Object`, `Number`, ...).
  static @Nullable Object readScalar(Object value, Class<?> type) {
    return readScalar(value, Scalars.kind(type));
  }

  /// `value` converted by the reader of `kind`, the kind of the type it is read for.
  private static @Nullable Object readScalar(Object value, Kind kind) {
    Function<@Nullable Object, ?> reader = kind.reader();
    return reader != null ? reader.apply(value) : value;
  }

  /// Whether `raw`, read for an element or value of a type of `kind`, is a scalar to convert.
  private static boolean readsAsScalar(Object raw, Kind kind) {
    return kind.scalar() && Scalars.isType(raw.getClass());
  }

  /// Whether `value` is handed to the writers as it is: a scalar, or a map.
  private static boolean writesAsIs(Object value) {
    return value instanceof Map || Scalars.isType(value.getClass());
  }

  private static Object deserializeEnum(Class<?> enumType, String value) {
    Object[] constants = enumType.getEnumConstants();
    for (Object constant : constants) {
      // serialized lower case; case-insensitive so that non upper-case constants work as well
      if (((Enum<?>) constant).name().equalsIgnoreCase(value)) {
        return constant;
      }
    }
    throw new IllegalArgumentException(
        "Unknown value '"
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

  /// Element class of a `List<X>` field; `Object` when the list is raw.
  private static Class<?> listElementType(SerializationContext<?> context) {
    return rawClass(listElementGenericType(context));
  }

  /// Element type of `List<X>` field with its own type arguments, so that the elements of a
  /// `List<List<Integer>>` are read as lists of integers; `Object` when the list is raw.
  private static Type listElementGenericType(SerializationContext<?> context) {
    if (context.getGenericType() instanceof ParameterizedType parameterized) {
      return parameterized.getActualTypeArguments()[0];
    }
    return Object.class;
  }

  // getActualTypeArguments() is not always a Class: List<List<String>>, List<? extends Foo>, ...
  private static Class<?> rawClass(Type type) {
    return switch (type) {
      case Class<?> clazz -> clazz;
      case ParameterizedType parameterized -> rawClass(parameterized.getRawType());
      case WildcardType wildcard -> rawClass(wildcard.getUpperBounds()[0]);
      case TypeVariable<?> variable -> rawClass(variable.getBounds()[0]);
      case GenericArrayType array -> rawClass(array.getGenericComponentType()).arrayType();
      default -> Object.class;
    };
  }

  /// A list or array read from a config as a list; any other single value as a 1 element list.
  private static List<?> asList(Object source) {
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

  /// Whether `type` is an array of a scalar type, which is read and written as a whole.
  private static boolean isScalarArray(Class<?> type) {
    return type.isArray() && Scalars.reader(type.getComponentType()) != null;
  }

  /// `source`, an array, as an array of `arrayType`, whose components are scalars.
  private static Object castArray(Class<?> arrayType, Object source) {
    Class<?> component = arrayType.getComponentType();
    // looked up once per array
    Function<@Nullable Object, ?> mapper = Scalars.reader(component);
    if (mapper == null) {
      mapper = Function.identity();
    }
    int length = Array.getLength(source);
    Object result = Array.newInstance(component, length);
    // an Object[] is read without reflection
    Object[] objects = source instanceof Object[] array ? array : null;
    if (component.isPrimitive()) {
      for (int i = 0; i < length; i++) {
        Object converted = mapper.apply(objects != null ? objects[i] : Array.get(source, i));
        if (converted == null) {
          throw new IllegalArgumentException(
              "No value for element " + i + " of " + component.getName() + " array");
        }
        Array.set(result, i, converted);
      }
    } else {
      Object[] out = (Object[]) result;
      for (int i = 0; i < length; i++) {
        out[i] = mapper.apply(objects != null ? objects[i] : Array.get(source, i));
      }
    }
    return result;
  }

  /// The value component `f` keeps when it has no value of its own: its value in `record`, the
  /// record the field held ([#currentValue]); `null` without one.
  private static @Nullable Object componentDefault(Field f, @Nullable Object record) {
    if (record == null) {
      return null;
    }
    try {
      return f.get(record);
    } catch (IllegalAccessException e) {
      throw new IllegalArgumentException(INACCESSIBLE, e);
    }
  }

  /// Converts the values of `map`, read for a `Map<K, V>` field, to `V`: numbers and text to its
  /// type, lists and maps by their own type arguments. A value that can't be converted is kept as
  /// it was read, as all values were before 3.1.0.
  private void convertMapValues(
      Map<String, @Nullable Object> map, SerializationContext<?> context) {
    if (!(context.getGenericType() instanceof ParameterizedType parameterized)) {
      return;
    }
    // a copy on every call
    Type[] typeArguments = parameterized.getActualTypeArguments();
    if (typeArguments.length != 2) {
      return;
    }
    Type valueType = typeArguments[1];
    Class<?> valueClass = rawClass(valueType);
    if (valueClass == Object.class) {
      return;
    }
    Kind kind = Scalars.kind(valueClass);
    boolean scalar = kind.scalar();
    boolean container =
        List.class.isAssignableFrom(valueClass)
            || isSet(valueClass)
            || Map.class.isAssignableFrom(valueClass);
    if (!scalar && !container) {
      // other objects are not supported as values of maps
      return;
    }
    SerializationContext<Object> valueContext =
        SerializationContext.of(
            valueClass, valueType, context.getAnnotatedConfig(), context.getSettings());
    for (Map.Entry<String, @Nullable Object> entry : map.entrySet()) {
      Object value = entry.getValue();
      try {
        if (value != null && readsAsScalar(value, kind)) {
          entry.setValue(readScalar(value, kind));
        } else if (container && (value instanceof List || value instanceof Map)) {
          entry.setValue(
              this.deserialize(
                  new DataObject(value, true), valueContext, AnnotationAccessor.EMPTY));
        }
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
        // .properties reads a value with a comma as an array; any other single value is read as
        // a list of that one element, and .properties' empty value as an empty list
        List<?> read = EmptyPropertiesValue.is(dataRaw) ? List.of() : asList(dataRaw);
        return this.readList(read, fieldType, context, annotations);
      }
    }
    if (checkPolymorphic) {
      PolymorphicInfo polymorphic = polymorphic(fieldType, annotations);
      if (polymorphic != null) {
        return this.deserializePolymorphic(polymorphic, data, context);
      }
    }
    if (!singleValue && fieldType.isAssignableFrom(Map.class)) {
      // also an empty map, which used to be read as the bare value of a type with one field and
      // failed; the field gets its own copy
      Map<String, @Nullable Object> map = data.getAsMap();
      this.convertMapValues(map, context);
      return map;
    }
    return this.readValue(data, fieldType, context);
  }

  /// The enum constant, object or record of the type `fieldType` read from `data`. Not part of
  /// [#deserialize(DataObject,SerializationContext,AnnotationAccessor,boolean)], so that it stays
  /// small enough for the JIT to inline it into the loops that call it (325 bytes of bytecode):
  /// only then can it leave out the data object and context those create for every value read.
  private Object readValue(
      DataObject data, Class<?> fieldType, SerializationContext<Object> context) {
    // read only: the maps in it are the read maps themselves, not copies
    Map<String, @Nullable Object> dataMap = data.mapView();
    if (dataMap.isEmpty()) {
      return fieldType.isEnum()
          ? deserializeEnum(fieldType, data.getAsString())
          : this.readOneFieldType(data, context);
    }
    Class<?> neededInstanceAllocation =
        fieldType.isAssignableFrom(List.class) ? listElementType(context) : fieldType;
    return neededInstanceAllocation.isRecord()
        ? this.readRecord(neededInstanceAllocation, dataMap, context)
        : this.readObject(dataMap, context);
  }

  /// The array read from `dataRaw` for a field of the array type `fieldType`.
  private Object readArray(
      Object dataRaw,
      Class<?> fieldType,
      SerializationContext<?> context,
      AnnotationAccessor annotations) {
    if (dataRaw.getClass().isArray() && isScalarArray(fieldType)) {
      return castArray(fieldType, dataRaw);
    }
    Class<?> type = fieldType.getComponentType();
    // SnakeYAML (and others) return a list instead of an array for all types; .properties' empty
    // value is an empty array, as it writes one
    List<?> read = EmptyPropertiesValue.is(dataRaw) ? List.of() : asList(dataRaw);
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
      List<?> read,
      Class<?> fieldType,
      SerializationContext<?> context,
      AnnotationAccessor annotations) {
    List<@Nullable Object> ret = new ArrayList<>(read.size());
    if (!read.isEmpty()) {
      ElementReader reader =
          this.elementReader(listElementGenericType(context), context, annotations);
      for (Object o : read) {
        ret.add(reader.read(o));
      }
    }
    return isSet(fieldType) ? toSet(fieldType, ret, context) : ret;
  }

  /// A value of the context's type, a type with exactly one field, whose field is read from the
  /// single value `data`.
  private Object readOneFieldType(DataObject data, SerializationContext<Object> context) {
    Class<?> fieldType = context.getClassType();
    Object fieldTypeInstance = this.tryGetFieldTypeInstance(fieldType, context);
    List<FieldInfo> fields =
        ClassInfo.of(fieldTypeInstance.getClass()).dataFields(findStaticFields(context));
    if (fields.size() != 1) {
      throw new IllegalArgumentException(
          "Can't deserialize a "
              + data
              + " to a "
              + fieldType.getName()
              + " because "
              + fieldType.getName()
              + " does not have exactly 1 field");
    }
    FieldInfo info = fields.getFirst();
    if (info.ignored()) {
      throw new IllegalArgumentException("Can't deserialize a " + data + " to empty class!");
    }
    Field desField = info.ensureAccessible();
    FieldTypeSerializer<Object> serializer = this.serializerFor(info.genericType());
    try {
      Object read =
          serializer.deserialize(
              data,
              SerializationContext.ofField(desField, fieldTypeInstance, context.getSettings()),
              info.accessor());
      // a validator that fails silently keeps the field's value
      if (FieldValidation.validate(info, info.key(), read, context.getSettings())) {
        desField.set(fieldTypeInstance, read);
      }
    } catch (IllegalAccessException e) {
      throw new IllegalArgumentException(INACCESSIBLE, e);
    }
    return fieldTypeInstance;
  }

  /// The record of the type `neededInstanceAllocation` read from the section `dataMap`.
  private Object readRecord(
      Class<?> neededInstanceAllocation,
      Map<String, @Nullable Object> dataMap,
      SerializationContext<Object> context) {
    // the constructor, the order of its parameters and the components are looked up once per
    // record class; the components are the record's fields that are neither static nor
    // synthetic
    ClassInfo.RecordInfo record = ClassInfo.of(neededInstanceAllocation).record();
    if (!record.accessible()) {
      throw new IllegalStateException(
          "ctor of record is not accessible '" + neededInstanceAllocation.getName() + "'");
    }
    NullReadHandleOption nullReadHandle =
        context.getSettings().get(ACDefaultSettings.NULL_READ_HANDLER).orElseThrow();
    Map<String, @Nullable Object> deserialized = new HashMap<>();
    // the components that keep their value in the record the field held; holds no array until
    // one is added
    List<Field> keepValue = new ArrayList<>(0);
    for (FieldInfo component : record.components()) {
      Field f = component.ensureAccessible();
      Object val = dataMap.get(component.key());
      if ((component.ignored() || component.rawConfig())
          && NAGGED_RECORDS.add(neededInstanceAllocation)) {
        LOGGER.log(
            System.Logger.Level.WARNING,
            "@Ignore and @RawConfig are not supported on record components and are"
                + " ignored, which may become an error in a future release. Record: {0}, "
                + "component: {1}",
            neededInstanceAllocation.getName(),
            f.getName());
      }
      if (val == null) {
        // a primitive component can't be null: it takes its value from the default record,
        // like with USE_DEFAULT_VALUE, and is zero when there is none
        if (nullReadHandle == NullReadHandleOption.SET_NULL && !f.getType().isPrimitive()) {
          // actually put a null value otherwise the record won't be constructed properly
          deserialized.put(f.getName(), null);
        } else {
          keepValue.add(f);
        }
        continue;
      }
      FieldTypeSerializer<Object> serializer = this.serializerFor(component.genericType());
      Object read =
          serializer.deserialize(
              new DataObject(val, true),
              SerializationContext.ofField(f, null, context.getSettings()),
              component.accessor());
      // @Min, @Max and custom annotations, as for the fields of a config; a validator that
      // fails silently keeps the component's value, as a missing component does
      if (FieldValidation.validate(component, component.key(), read, context.getSettings())) {
        deserialized.put(f.getName(), read);
      } else {
        keepValue.add(f);
      }
    }
    if (!keepValue.isEmpty()) {
      // looked up once per record
      Object current = currentValue(context);
      for (Field f : keepValue) {
        deserialized.put(f.getName(), componentDefault(f, current));
      }
    }
    try {
      // try to not set with fields and directly use a ctor
      Constructor<?> ctor = record.constructor();
      // sort values by the order they occur
      List<String> parameterNames = record.parameterNames();
      @Nullable Object[] ctorValues = new @Nullable Object[parameterNames.size()];
      Class<?>[] parameterTypes = ctor.getParameterTypes();
      for (int i = 0; i < ctorValues.length; i++) {
        Object value = deserialized.get(parameterNames.get(i));
        if (value == null && parameterTypes[i].isPrimitive()) {
          // the zero value of the primitive type (0, false, '\0')
          value = Array.get(Array.newInstance(parameterTypes[i], 1), 0);
        }
        ctorValues[i] = value;
      }

      return ctor.newInstance(ctorValues);
    } catch (InvocationTargetException e) {
      throw new IllegalArgumentException(
          "ctor of '" + neededInstanceAllocation.getName() + "' threw an exception", e);
    } catch (InstantiationException e) {
      throw new IllegalStateException(
          "could not instantiate '" + neededInstanceAllocation.getName() + "'", e);
    } catch (IllegalAccessException e) {
      throw new IllegalStateException(
          "ctor became inaccessible '" + neededInstanceAllocation.getName() + "'", e);
    }
  }

  /// A value of the context's type, a custom data type, whose fields are read from the section
  /// `dataMap`.
  private Object readObject(
      Map<String, @Nullable Object> dataMap, SerializationContext<Object> context) {
    NullReadHandleOption nullReadHandle =
        context.getSettings().get(ACDefaultSettings.NULL_READ_HANDLER).orElseThrow();
    Object fieldTypeInstance = this.tryGetFieldTypeInstance(context.getClassType(), context);
    for (FieldInfo info :
        ClassInfo.of(fieldTypeInstance.getClass()).dataFields(findStaticFields(context))) {
      if (info.ignored()) {
        continue;
      }
      Object val = dataMap.get(info.key());
      // as for the options of a config: a field missing from the file keeps its value, and
      // so does one read as null; an empty value is no value, which SET_NULL sets below
      if (val == null) {
        continue;
      }
      Field desField = info.ensureAccessible();
      FieldTypeSerializer<Object> serializer = this.serializerFor(info.genericType());
      try {
        Object deserialized =
            serializer.deserialize(
                new DataObject(val, true),
                SerializationContext.ofField(desField, fieldTypeInstance, context.getSettings()),
                info.accessor());
        if (deserialized == null
            && (nullReadHandle == NullReadHandleOption.USE_DEFAULT_VALUE
                || desField.getType().isPrimitive())) {
          continue;
        }
        // @Min, @Max and custom annotations, as for the fields of a config; a validator that
        // fails silently keeps the field's value
        if (!FieldValidation.validate(info, info.key(), deserialized, context.getSettings())) {
          continue;
        }
        desField.set(fieldTypeInstance, deserialized);
      } catch (IllegalAccessException e) {
        throw new IllegalArgumentException(INACCESSIBLE, e);
      }
    }
    return fieldTypeInstance;
  }

  /// The reader of the elements of a list or array whose elements are of `elementType`.
  private ElementReader elementReader(
      Type elementType, SerializationContext<?> context, AnnotationAccessor annotations) {
    Class<?> type = rawClass(elementType);
    return new ElementReader(
        Scalars.kind(type),
        this.serializerFor(type),
        SerializationContext.of(
            type, elementType, context.getAnnotatedConfig(), context.getSettings()),
        elementAnnotations(annotations));
  }

  /// Reads the elements of a list or array of a type of `kind`: a scalar by its reader, as a parser
  /// may read small numbers as `Integer` even for a `List<Long>`, and anything else by
  /// `serializer`. The kind is looked up once per list, not once per element.
  private record ElementReader(
      Kind kind,
      FieldTypeSerializer<Object> serializer,
      SerializationContext<Object> context,
      AnnotationAccessor annotations) {

    @Nullable Object read(@Nullable Object raw) {
      if (raw == null) {
        return null;
      }
      if (readsAsScalar(raw, this.kind)) {
        return readScalar(raw, this.kind);
      }
      return this.serializer.deserialize(new DataObject(raw, true), this.context, this.annotations);
    }
  }

  private Object tryGetFieldTypeInstance(Class<?> fieldType, SerializationContext<Object> context) {
    Object current = currentValue(context);
    return current != null ? current : ClassInfo.newInstance(fieldType);
  }

  /// Reads the section `data` as the implementation its discriminator names. The value the field
  /// holds is filled when it is of that implementation; otherwise a new one is created.
  private @Nullable Object deserializePolymorphic(
      PolymorphicInfo polymorphic, DataObject data, SerializationContext<Object> context) {
    polymorphic.checkStaticFields(findStaticFields(context));
    if (data.isSingleValue()) {
      throw new IllegalArgumentException(
          "Can't read "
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
    // only a value of the same type is filled; the context of a new one has no name, so nothing
    // reads the field's value of the other type
    SerializationContext<Object> typed =
        current != null && current.getClass() == type
            ? SerializationContext.of(
                context.getName().orElse(null),
                current,
                type,
                type,
                context.getAnnotatedConfig(),
                context.getSettings())
            : SerializationContext.of(
                type, type, context.getAnnotatedConfig(), context.getSettings());
    // the discriminator stays in the data: no field has its key, so it is not read
    return this.deserialize(data, typed, AnnotationAccessor.EMPTY, false);
  }

  @Override
  public DataObject serialize(
      Object value, SerializationContext<Object> context, AnnotationAccessor annotations) {
    if (value instanceof Map<?, ?> map) {
      // one copy, which the caller takes as it is; a data object made from the map copied it, and
      // the caller copied it again out of the data object
      return DataObject.owning(MapUtils.deepCopyWithStringKeys(map));
    }
    if (writesAsIs(value)) {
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
          value instanceof Enum<?> constant
              ? constant.name().toLowerCase(Locale.ROOT)
              : value.toString());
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
      if (isScalarArray(fieldType)) {
        return new DataObject(value);
      }
      return this.serializeElements(
          Arrays.asList((Object[]) value), fieldType.getComponentType(), context, annotations);
    }
    // static fields only with FIND_STATIC_FIELDS, and never synthetic ones: a class with one field
    // and a constant is written as that one field's value, as a class with only the field is
    boolean findStaticFields = findStaticFields(context);
    List<FieldInfo> fields = ClassInfo.of(value.getClass()).dataFields(findStaticFields);
    PolymorphicInfo polymorphic = polymorphic(fieldType, annotations);
    if (polymorphic != null) {
      polymorphic.checkStaticFields(findStaticFields);
      // always a section, also for a class with one field or none: the discriminator, first, and
      // the fields
      Map<String, @Nullable Object> section = new LinkedHashMap<>();
      section.put(
          polymorphic.discriminator(),
          polymorphic.nameOf(value.getClass(), () -> describe(context)));
      this.serializeFields(value, fields, context, section);
      return DataObject.owning(section);
    }
    if (fields.isEmpty()) {
      throw new IllegalArgumentException(
          "Can't serialize a " + value.getClass().getName() + ": it has no fields");
    }
    if (fields.size() == 1) {
      FieldInfo info = fields.getFirst();
      Field desField = info.ensureAccessible();
      if (info.ignored()) {
        throw new IllegalArgumentException(
            "Can't serialize a " + value.getClass().getName() + ": its only field is ignored");
      }
      try {
        Object def = desField.get(value);
        if (def == null) {
          throw new IllegalArgumentException(
              "Can't serialize a " + value.getClass().getName() + ": its only field is null");
        }
        return serializeField(this.serializerFor(info.genericType()), info, desField, def, context);
      } catch (IllegalAccessException e) {
        throw new IllegalArgumentException(INACCESSIBLE, e);
      }
    }
    Map<String, @Nullable Object> section = new LinkedHashMap<>();
    this.serializeFields(value, fields, context, section);
    return DataObject.owning(section);
  }

  /// The elements of a list, set or array, whose elements are of `elementType`, as a list.
  private DataObject serializeElements(
      Collection<?> values,
      Type elementType,
      SerializationContext<?> context,
      AnnotationAccessor annotations) {
    Class<?> type = rawClass(elementType);
    FieldTypeSerializer<Object> serializer = this.serializerFor(type);
    SerializationContext<Object> elementContext =
        SerializationContext.of(
            type, elementType, context.getAnnotatedConfig(), context.getSettings());
    List<@Nullable Object> list = new ArrayList<>(values.size());
    for (Object element : values) {
      if (element == null || writesAsIs(element)) {
        // null is kept, it threw (lists) or was left out (arrays); BigDecimal and BigInteger are
        // kept as they are: every writer writes them exactly
        list.add(element);
      } else {
        callParentSerializer(list, type, serializer, elementContext, element, annotations);
      }
    }
    return new DataObject(list);
  }

  /// `fieldValue`, the value of the field `info` (`field`) of a custom data type, serialized by
  /// `serializer`, the serializer of the field's type.
  private static DataObject serializeField(
      FieldTypeSerializer<Object> serializer,
      FieldInfo info,
      Field field,
      Object fieldValue,
      SerializationContext<?> context) {
    return serializer.serialize(
        fieldValue,
        SerializationContext.of(
            field.getName(),
            fieldValue,
            field.getType(),
            info.genericType(),
            context.getAnnotatedConfig(),
            context.getSettings()),
        info.accessor());
  }

  /// Puts the written forms of the serialized values of `value`'s `fields` into `section`.
  private void serializeFields(
      Object value,
      List<FieldInfo> fields,
      SerializationContext<Object> context,
      Map<String, @Nullable Object> section) {
    for (FieldInfo info : fields) {
      if (info.ignored()) {
        continue;
      }
      Field desField = info.ensureAccessible();
      String key = info.key();
      try {
        Object def = desField.get(value);
        if (def == null) {
          continue;
        }
        FieldTypeSerializer<Object> serializer = this.serializerFor(info.genericType());
        DataObject serialized = serializeField(serializer, info, desField, def, context);
        //noinspection ConstantValue: a serializer written in Java can still return null
        if (serialized == null) {
          // the message is built only here: this runs for every field written
          throw new NullPointerException(
              "Expected DataObject, but got null ; Field: "
                  + desField.getName()
                  + " ; Field type: "
                  + desField.getType().getName());
        }
        if (serialized.isEmpty()) {
          continue;
        }
        section.put(key, written(serialized, serializer));
      } catch (IllegalAccessException e) {
        throw new IllegalArgumentException(INACCESSIBLE, e);
      }
    }
  }

  /// The scalar types: text, booleans, characters and numbers. Their values are handed to the
  /// writers as they are, as every writer writes them itself (BigDecimal and BigInteger exactly),
  /// and a value read for one of them is converted by its reader. Any other type, such as `UUID` or
  /// `Duration`, needs a serializer in [SerializerRegistry].
  ///
  /// A field of a supertype of a scalar type (`Object`, `Number`, `CharSequence`, `Comparable`,
  /// ...) counts as scalar too, see [#isType]: it has no reader, so it gets the value as read.
  private static final class Scalars {

    // only written during class initialisation, which the JVM makes thread safe
    private static final Map<Class<?>, Function<@Nullable Object, ?>> READERS = new HashMap<>();

    // the boxed classes, which are the classes of the values
    private static final Set<Class<?>> VALUE_CLASSES = new HashSet<>();

    // whether a class is a scalar type and its reader, computed once per class: one lookup gives
    // both, where a value read for a field took a ClassValue lookup and a HashMap lookup
    private static final ClassValue<Kind> KINDS =
        new ClassValue<>() {
          @Override
          protected Kind computeValue(Class<?> type) {
            Function<@Nullable Object, ?> reader = READERS.get(type);
            if (reader != null || type.isPrimitive()) {
              return new Kind(true, reader);
            }
            for (Class<?> valueClass : VALUE_CLASSES) {
              if (type.isAssignableFrom(valueClass)) {
                return new Kind(true, null);
              }
            }
            return Kind.NONE;
          }
        };

    // what stripDot's wholePart returns for a value it can't convert directly
    private static final long NOT_WHOLE = Long.MIN_VALUE;

    static {
      // not parseNonEmpty: that reads "" as no value, which suits numbers but makes an empty
      // string impossible to configure
      register(String.class, null, o -> o == null ? null : String.valueOf(o));

      register(
          Byte.class,
          byte.class,
          stripDot(
              Byte.class, Byte::parseByte, v -> v == (byte) v ? Byte.valueOf((byte) v) : null));

      // Gson and Jackson's TOML parser read decimals as BigDecimal. Its doubleValue() and
      // floatValue() are correctly rounded (since Java 21), so they give what parsing its text
      // gives, without building the text. Other numbers, e.g. a Float, still go through their
      // text, so that 3.11f is read as 3.11 and not as 3.109999895095825.
      Function<@Nullable Object, @Nullable Double> parseDouble =
          parseNonEmpty(Double.class, Double::parseDouble);
      register(
          Double.class,
          double.class,
          // boxed, so that the ternary can never unbox the null an empty value is read as
          o ->
              o instanceof BigDecimal decimal
                  ? Double.valueOf(decimal.doubleValue())
                  : parseDouble.apply(o));

      Function<@Nullable Object, @Nullable Float> parseFloat =
          parseNonEmpty(Float.class, Float::parseFloat);
      register(
          Float.class,
          float.class,
          o ->
              o instanceof BigDecimal decimal
                  ? Float.valueOf(decimal.floatValue())
                  : parseFloat.apply(o));

      register(
          Integer.class,
          int.class,
          stripDot(
              Integer.class,
              Integer::parseInt,
              v -> v == (int) v ? Integer.valueOf((int) v) : null));
      register(
          Short.class,
          short.class,
          stripDot(
              Short.class,
              Short::parseShort,
              v -> v == (short) v ? Short.valueOf((short) v) : null));
      register(Long.class, long.class, stripDot(Long.class, Long::parseLong, Long::valueOf));

      // text formats store chars as one character strings
      register(
          Character.class,
          char.class,
          o -> {
            if (o == null) {
              return null;
            }
            if (o instanceof Character c) {
              return c;
            }
            String text = String.valueOf(o);
            if (text.length() != 1) {
              throw new IllegalArgumentException(
                  "Invalid input: expected a character, got the string: " + text);
            }
            return text.charAt(0);
          });

      // true, yes and on are true, as YAML 1.1 reads them; anything else is false
      register(
          Boolean.class, boolean.class, parseNonEmpty(Boolean.class, DataObject::parseBoolean));

      // parsed directly, going through double / long lost precision and overflowed past 2^63
      register(BigDecimal.class, null, parseNonEmpty(BigDecimal.class, BigDecimal::new));
      register(
          BigInteger.class, null, stripDot(BigInteger.class, BigInteger::new, BigInteger::valueOf));
    }

    /// Whether `type` is a scalar type and its reader; [Kind#NONE] if it is neither.
    static Kind kind(Class<?> type) {
      return KINDS.get(type);
    }

    /// The reader of the scalar type `type`; `null` if it is none.
    static @Nullable Function<@Nullable Object, ?> reader(Class<?> type) {
      return KINDS.get(type).reader();
    }

    /// Whether `type` is a scalar type, primitive or boxed, or a supertype of one. Values of other
    /// types are written by their serializer, and a value read for a field of another type is
    /// converted by its serializer.
    static boolean isType(Class<?> type) {
      return KINDS.get(type).scalar();
    }

    /// Registers `reader` for `type` and for its primitive type, if it has one.
    private static <T> void register(
        Class<T> type,
        @Nullable Class<?> primitive,
        Function<@Nullable Object, @Nullable T> reader) {
      VALUE_CLASSES.add(type);
      READERS.put(type, reader);
      if (primitive != null) {
        READERS.put(primitive, reader);
      }
    }

    /// Parses the text of a value; `null` and an empty text are no value.
    private static <T> Function<@Nullable Object, @Nullable T> parseNonEmpty(
        Function<String, T> parse) {
      return o -> {
        if (o == null) {
          // String.valueOf(null) is "null", which would then be parsed
          return null;
        }
        String text = String.valueOf(o);
        return text.isEmpty() ? null : parse.apply(text);
      };
    }

    /// As [#parseNonEmpty(Function)], but a value of `type` is kept as it is.
    private static <T> Function<@Nullable Object, @Nullable T> parseNonEmpty(
        Class<T> type, Function<String, T> parse) {
      Function<@Nullable Object, @Nullable T> parseText = parseNonEmpty(parse);
      return o -> type.isInstance(o) ? type.cast(o) : parseText.apply(o);
    }

    /// The reader of a whole-number type: a value of `type` is kept, a whole number or a
    /// `BigDecimal` whose whole part fits a `long` is converted by `fromWhole` (`null` when it is
    /// out of `type`'s range), and anything else is cut at its decimal point as text and parsed by
    /// `finish`. Gson and Jackson's TOML parser read every number as a `BigDecimal`, which went
    /// through its text before; a value out of range still does, so it fails as it did.
    private static <T> Function<@Nullable Object, @Nullable T> stripDot(
        Class<T> type, Function<String, T> finish, LongFunction<@Nullable T> fromWhole) {
      Function<@Nullable Object, @Nullable T> parse =
          parseNonEmpty(
              type,
              s -> {
                // a whole number can arrive in decimal form, e.g. "5.0" from a double, or with an
                // exponent ("2.0E9"), which double uses from 10^7 on; cutting that at the '.' gave
                // 2
                if (s.indexOf('e') != -1 || s.indexOf('E') != -1) {
                  return finish.apply(new BigDecimal(s).toBigInteger().toString());
                }
                int dot = s.indexOf('.');
                return finish.apply(dot == -1 ? s : s.substring(0, dot));
              });
      return o -> {
        if (o != null && !type.isInstance(o)) {
          long whole = wholePart(o);
          if (whole != NOT_WHOLE) {
            T converted = fromWhole.apply(whole);
            if (converted != null) {
              return converted;
            }
          }
        }
        return parse.apply(o);
      };
    }

    /// `value` cut at its decimal point, as its text is cut, if it is a whole number (`Integer`,
    /// `Long`, `Short`, `Byte`, `BigInteger`) or a `BigDecimal` whose whole part fits a `long`;
    /// [#NOT_WHOLE] otherwise, also for `Long.MIN_VALUE` itself, which then goes through its text.
    /// Doubles and floats are left to their text: the shortest text of a large double is not its
    /// exact value (`1.2345678901234567E18` is read as `1234567890123456700`).
    private static long wholePart(Object value) {
      if (value instanceof Integer
          || value instanceof Long
          || value instanceof Short
          || value instanceof Byte) {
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

  /// Whether a class is a [`scalar`][Scalars] type, and the reader of its values, `null` for a
  /// supertype of a scalar type (`Object`, `Number`, ...), which gets the value as read.
  private record Kind(boolean scalar, @Nullable Function<@Nullable Object, ?> reader) {

    static final Kind NONE = new Kind(false, null);
  }
}
