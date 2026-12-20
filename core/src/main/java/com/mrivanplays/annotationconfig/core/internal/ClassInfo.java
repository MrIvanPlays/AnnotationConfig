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

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReferenceArray;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What AnnotationConfig needs to know about a class, read once per class instead of on every dump
/// and load. Classes don't change at runtime, so nothing here is ever invalidated; the serializers
/// that are registered can change, so they are looked up on every use and not cached here.
///
/// @hidden
@NullMarked
public final class ClassInfo {

    private static final System.Logger LOGGER = System.getLogger("com.mrivanplays.annotationconfig.serialization");

    private static final ClassValue<ClassInfo> CACHE = new ClassValue<>() {
        @Override
        protected ClassInfo computeValue(Class<?> type) {
            return new ClassInfo(type);
        }
    };
    private final Class<?> type;
    private final List<FieldInfo> fields;
    private final AnnotationAccessor accessor;
    private final List<String> comments;
    private final List<FieldInfo> instanceFields;
    // an instance field that isn't ignored and is a @DeprecatedOption, which dataFields(boolean) rejects
    private final @Nullable FieldInfo deprecatedField;
    // whether any field is a @RawConfig, so that dataFields(boolean) checks only classes with one
    private final boolean hasRawConfig;
    // one per combination of the three settings layout(Settings) depends on
    private final AtomicReferenceArray<@Nullable ConfigLayout> layouts = new AtomicReferenceArray<>(8);

    @Nullable
    private final ConfigVersion version;

    @Nullable
    private final Class<?> versionClass;

    @Nullable
    private volatile RecordInfo record;

    private ClassInfo(Class<?> type) {
        this.type = type;
        Field[] declared = type.getDeclaredFields();
        List<FieldInfo> fields = new ArrayList<>(declared.length);
        List<FieldInfo> instanceFields = new ArrayList<>(declared.length);
        FieldInfo deprecatedField = null;
        for (Field field : declared) {
            // synthetic fields, such as the outer instance of an inner class ("this$0") or the flag of
            // assert statements ("$assertionsDisabled"), are added by the compiler and no config data
            if (field.isSynthetic()) {
                continue;
            }
            FieldInfo info = new FieldInfo(field);
            fields.add(info);
            if (!info.isStatic()) {
                instanceFields.add(info);
                if (info.deprecation() != null && !info.ignored()) {
                    deprecatedField = info;
                }
            }
        }
        this.fields = List.copyOf(fields);
        this.instanceFields = List.copyOf(instanceFields);
        this.deprecatedField = deprecatedField;
        this.hasRawConfig = fields.stream().anyMatch(FieldInfo::rawConfig);
        this.accessor = AnnotationAccessor.createFromClass(type);
        this.comments = List.copyOf(AnnotationUtils.getComments(this.accessor, false));
        this.version = type.getAnnotation(ConfigVersion.class);
        Class<?> versionClass = null;
        if (this.version != null) {
            versionClass = type;
            while (versionClass.getDeclaredAnnotation(ConfigVersion.class) == null) {
                versionClass = versionClass.getSuperclass();
            }
        }
        this.versionClass = versionClass;
    }

    /// The info of `type`, created on first use.
    public static ClassInfo of(Class<?> type) {
        return CACHE.get(type);
    }

    /// Creates an instance of `type` with its declared empty constructor, which may be private.
    ///
    /// @throws RuntimeException if there is none, or it fails
    public static Object newInstance(Class<?> type) {
        try {
            Constructor<?> constructor = type.getDeclaredConstructor();
            if (!constructor.trySetAccessible()) {
                throw new IllegalStateException("Could not set constructor accessible: " + type.getName());
            }
            return constructor.newInstance();
        } catch (InstantiationException e) {
            throw new IllegalStateException("Cannot instantiate " + type.getName(), e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Cannot invoke constructor of " + type.getName(), e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Constructor of " + type.getName() + " became inaccessible", e);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Type " + type.getName() + " does not have an empty constructor", e);
        }
    }

    /// The class of `type`, which is not always a `Class` (`List<String>`, `? extends Foo`, `T`,
    /// `T[]`): a type variable or wildcard is its first bound; `Object` for anything else.
    public static Class<?> rawClass(Type type) {
        return switch (type) {
            case Class<?> clazz -> clazz;
            case ParameterizedType parameterized -> rawClass(parameterized.getRawType());
            case GenericArrayType array ->
                rawClass(array.getGenericComponentType()).arrayType();
            case WildcardType wildcard ->
                wildcard.getUpperBounds().length == 0 ? Object.class : rawClass(wildcard.getUpperBounds()[0]);
            case TypeVariable<?> variable ->
                variable.getBounds().length == 0 ? Object.class : rawClass(variable.getBounds()[0]);
            default -> Object.class;
        };
    }

    /// The element types of `type`: the component type of an array, the type arguments of a
    /// parameterized type (`List<E>`, `Map<K, V>`); none for other types.
    static AnnotatedType[] elementTypes(AnnotatedType type) {
        return switch (type) {
            case AnnotatedArrayType array -> new AnnotatedType[] {array.getAnnotatedGenericComponentType()};
            case AnnotatedParameterizedType parameterized -> parameterized.getAnnotatedActualTypeArguments();
            default -> new AnnotatedType[0];
        };
    }

    /// The bound of `wildcard` that says what its values are: the lower bound of `? super T`, else
    /// the upper bound of `? extends T`, which is `Object` for `?`.
    static AnnotatedType bound(AnnotatedWildcardType wildcard) {
        AnnotatedType[] lower = wildcard.getAnnotatedLowerBounds();
        return lower.length > 0 ? lower[0] : wildcard.getAnnotatedUpperBounds()[0];
    }

    /// The element type of the innermost array of `type` (`int` of `int[][]`); `type` itself if it is
    /// no array.
    static AnnotatedType innermostElement(AnnotatedType type) {
        AnnotatedType element = type;
        while (element instanceof AnnotatedArrayType array) {
            element = array.getAnnotatedGenericComponentType();
        }
        return element;
    }

    /// Every declared field that isn't synthetic, in declaration order.
    public List<FieldInfo> fields() {
        return this.fields;
    }

    /// The fields the default serializer reads and writes: static fields only with
    /// `FIND_STATIC_FIELDS`, and never synthetic ones. Fields with `@Ignore` and the `@RawConfig`
    /// field are included.
    ///
    /// @throws IllegalArgumentException if an instance field, not ignored, is a `@DeprecatedOption`,
    ///   which only options of configs and sections can be, the `@RawConfig` fields are invalid, or
    ///   every field is `@Ignore` or `@RawConfig`
    public List<FieldInfo> dataFields(boolean findStaticFields) {
        this.checkNoDeprecatedFields();
        List<FieldInfo> fields = findStaticFields ? this.fields : this.instanceFields;
        this.checkHasOption(fields);
        if (this.hasRawConfig) {
            this.rawConfigOf(fields);
        }
        return fields;
    }

    /// Fails if this class has `fields`, but none is an option. A class without fields is valid: an
    /// implementation of a `@Polymorphic` type may need none.
    private void checkHasOption(List<FieldInfo> fields) {
        for (FieldInfo field : fields) {
            if (!field.ignored() && !field.rawConfig()) {
                return;
            }
        }
        if (!fields.isEmpty()) {
            throw new IllegalArgumentException(
                    "Nothing to dump or load: every field of " + this.type.getName() + " has @Ignore or @RawConfig");
        }
    }

    /// The `@RawConfig` field of `fields`, fields of this class; `null` if there is none.
    ///
    /// @throws IllegalArgumentException if there is more than one, or it can't hold a [DataObject]
    private @Nullable FieldInfo rawConfigOf(List<FieldInfo> fields) {
        FieldInfo rawConfig = null;
        for (FieldInfo field : fields) {
            // @Ignore is not supported on record components
            if (!field.rawConfig() || (field.ignored() && !this.type.isRecord())) {
                continue;
            }
            if (rawConfig != null) {
                throw field.invalid(
                        "only one @RawConfig field is supported, but " + this.type.getName() + " also has '"
                                + rawConfig.name() + "'",
                        null);
            }
            if (!field.type().isAssignableFrom(DataObject.class)) {
                throw field.invalid("@RawConfig on a field which is not DataObject", null);
            }
            rawConfig = field;
        }
        return rawConfig;
    }

    /// Fails if this class, the class of a section, is a record with a deprecated component: a record is
    /// written field by field, but read whole, as a data type is.
    void checkSection() {
        if (this.type.isRecord()) {
            this.checkNoDeprecatedFields();
        }
    }

    private void checkNoDeprecatedFields() {
        if (this.deprecatedField != null) {
            throw this.deprecatedField.invalid(
                    "@DeprecatedOption is only for the options of a config or a section, not for the fields of a"
                            + " data type or a record",
                    null);
        }
    }

    /// The `@ConfigVersion` of the class, also an inherited one; `null` if none.
    public @Nullable ConfigVersion version() {
        return this.version;
    }

    /// The class that declares [#version()], which its migration strategies are registered for;
    /// `null` if the class has no version.
    public @Nullable Class<?> versionClass() {
        return this.versionClass;
    }

    /// The class comments with the registered placeholders applied.
    public List<String> comments() {
        return FieldInfo.applyPlaceholders(this.comments, this.accessor);
    }

    /// The comments of `version`, the [#version()] of this class, with the registered placeholders
    /// applied.
    List<String> commentsOf(ConfigVersion version) {
        ClassInfo owner = of(Objects.requireNonNull(this.versionClass));
        return FieldInfo.applyPlaceholders(List.of(version.comments()), owner.accessor);
    }

    /// The options of this class when it is a config or a section, for the settings that shape them:
    /// `FIND_PARENT_FIELDS`, `SHOULD_REVERSE_FIELDS` and `FIND_STATIC_FIELDS`.
    /// Computed once per combination of them.
    ///
    /// @throws IllegalArgumentException if the `@RawConfig` fields are invalid, or every field is
    ///   `@Ignore` or `@RawConfig`
    ConfigLayout layout(Settings settings) {
        boolean findParentFields =
                settings.get(ACDefaultSettings.FIND_PARENT_FIELDS).orElseThrow();
        boolean reverseFields =
                settings.get(ACDefaultSettings.SHOULD_REVERSE_FIELDS).orElseThrow();
        boolean findStaticFields =
                settings.get(ACDefaultSettings.FIND_STATIC_FIELDS).orElseThrow();
        int index = (findParentFields ? 1 : 0) | (reverseFields ? 2 : 0) | (findStaticFields ? 4 : 0);
        ConfigLayout cached = this.layouts.get(index);
        if (cached != null) {
            return cached;
        }
        // computed twice at worst, by threads that get here at the same time; both are equal
        ConfigLayout computed = this.computeLayout(findParentFields, reverseFields, findStaticFields);
        this.layouts.set(index, computed);
        return computed;
    }

    private ConfigLayout computeLayout(boolean findParentFields, boolean reverseFields, boolean findStaticFields) {
        List<Class<?>> classes = new ArrayList<>();
        List<FieldInfo> fields = new ArrayList<>(this.fields);
        if (findParentFields) {
            // a field of a class further up that a field of the same name hides is not an option of its
            // own
            Set<String> names = new HashSet<>();
            for (FieldInfo field : this.fields) {
                names.add(field.name());
            }
            for (Class<?> parent = this.type.getSuperclass();
                    parent != null && parent != Object.class;
                    parent = parent.getSuperclass()) {
                ClassInfo parentInfo = of(parent);
                if (!parentInfo.comments.isEmpty()) {
                    classes.add(parent);
                }
                for (FieldInfo field : parentInfo.fields) {
                    if (names.add(field.name())) {
                        fields.add(field);
                    }
                }
            }
            // the classes further up first, so their comments come before the comments of the classes
            // that extend them
            Collections.reverse(classes);
        }
        if (!this.comments.isEmpty()) {
            classes.add(this.type);
        }
        // SHOULD_REVERSE_FIELDS gives declaration order, without it the reverse
        if (!reverseFields) {
            Collections.reverse(fields);
        }
        fields.removeIf(field -> !findStaticFields && field.isStatic());
        this.checkHasOption(fields);
        // @Ignore is not supported on record components
        if (!this.type.isRecord()) {
            fields.removeIf(FieldInfo::ignored);
        }
        FieldInfo rawConfig = this.rawConfigOf(fields);
        fields.remove(rawConfig);
        return new ConfigLayout(List.copyOf(classes), List.copyOf(fields), rawConfig);
    }

    /// How to create an instance of this record class. Only for records.
    public RecordInfo record() {
        RecordInfo record = this.record;
        if (record == null) {
            // created twice at worst, by threads that get here at the same time; both are equal
            record = new RecordInfo(this);
            this.record = record;
        }
        return record;
    }

    /// The constructor of a record and its components, in the order it takes them.
    ///
    /// @hidden
    public static final class RecordInfo {

        private final List<FieldInfo> components;
        private final Constructor<?> constructor;
        private final boolean accessible;
        private final @Nullable Object[] primitiveDefaults;

        private RecordInfo(ClassInfo info) {
            Class<?> type = info.type;
            // The canonical constructor takes the components in the order of getRecordComponents(),
            // which is not specified to be the order of the fields. Its parameter names are not used:
            // they are only kept when compiled with -parameters, and are arg0, arg1, ... otherwise.
            RecordComponent[] recordComponents = type.getRecordComponents();
            Class<?>[] types = new Class<?>[recordComponents.length];
            FieldInfo[] components = new FieldInfo[recordComponents.length];
            this.primitiveDefaults = new @Nullable Object[recordComponents.length];
            for (int i = 0; i < recordComponents.length; i++) {
                types[i] = recordComponents[i].getType();
                String name = recordComponents[i].getName();
                for (FieldInfo field : info.dataFields(false)) {
                    if (field.name().equals(name)) {
                        components[i] = field;
                    }
                }
                if (components[i].ignored()) {
                    LOGGER.log(
                            System.Logger.Level.WARNING,
                            "@Ignore is not supported on record components and is ignored, which may become"
                                    + " an error in a future release. Record: {0}, component: {1}",
                            type.getName(),
                            name);
                }
                if (types[i].isPrimitive()) {
                    this.primitiveDefaults[i] = Array.get(Array.newInstance(types[i], 1), 0);
                }
            }
            this.components = List.of(components);
            Constructor<?> constructor;
            try {
                constructor = type.getDeclaredConstructor(types);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("could not find record ctor of '" + type.getName() + "'", e);
            }
            this.constructor = constructor;
            this.accessible = constructor.trySetAccessible();
        }

        /// The record's components, in the order the constructor takes them.
        public List<FieldInfo> components() {
            return this.components;
        }

        /// Creates a record of `values`, one per component; `null` for a primitive one is zero.
        public Object newInstance(@Nullable Object[] values) {
            String name = this.constructor.getDeclaringClass().getName();
            if (!this.accessible) {
                throw new IllegalStateException("ctor of record is not accessible '" + name + "'");
            }
            for (int i = 0; i < values.length; i++) {
                if (values[i] == null) {
                    values[i] = this.primitiveDefaults[i];
                }
            }
            try {
                return this.constructor.newInstance(values);
            } catch (InvocationTargetException e) {
                throw new IllegalArgumentException(
                        "ctor of '" + name + "' threw an exception: " + ValidateMethods.message(e.getCause()), e);
            } catch (InstantiationException e) {
                throw new IllegalStateException("could not instantiate '" + name + "'", e);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("ctor became inaccessible '" + name + "'", e);
            }
        }
    }
}
