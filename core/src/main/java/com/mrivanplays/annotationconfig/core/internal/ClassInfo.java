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
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.utils.AnnotationUtils;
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

    private static final ClassValue<ClassInfo> CACHE = new ClassValue<>() {
        @Override
        protected ClassInfo computeValue(Class<?> type) {
            return new ClassInfo(type);
        }
    };
    private final Class<?> type;
    private final List<FieldInfo> fields;
    private final List<String> comments;
    private final boolean hasDeclaredAnnotations;
    private final boolean hasAnnotations;
    // the fields without the static ones
    private final List<FieldInfo> instanceFields;
    // one list per combination of the three settings resolveAnnotationHolders depends on
    private final AtomicReferenceArray<@Nullable List<AnnotationHolder>> holders = new AtomicReferenceArray<>(8);
    // the @ConfigVersion of the class, also one it inherits, and the class that declares it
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
            }
        }
        this.fields = List.copyOf(fields);
        this.instanceFields = List.copyOf(instanceFields);
        this.comments = List.copyOf(AnnotationUtils.getComments(AnnotationAccessor.createFromClass(type), false));
        this.hasDeclaredAnnotations = type.getDeclaredAnnotations().length > 0;
        this.hasAnnotations = type.getAnnotations().length > 0;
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

    /// Every declared field that isn't synthetic, in declaration order.
    public List<FieldInfo> fields() {
        return this.fields;
    }

    /// The fields the default serializer reads and writes: static fields only with
    /// `FIND_STATIC_FIELDS`, and never synthetic ones. Fields with `@Ignore` are included.
    public List<FieldInfo> dataFields(boolean findStaticFields) {
        return findStaticFields ? this.fields : this.instanceFields;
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
        return FieldInfo.applyPlaceholders(this.comments);
    }

    /// The annotation holders `AnnotatedConfigResolver` iterates over: the commented classes, then
    /// the fields. Computed once per combination of settings; the returned list can't be modified.
    List<AnnotationHolder> holders(boolean findParentFields, boolean reverseFields, boolean findStaticFields) {
        int index = (findParentFields ? 1 : 0) | (reverseFields ? 2 : 0) | (findStaticFields ? 4 : 0);
        List<AnnotationHolder> cached = this.holders.get(index);
        if (cached != null) {
            return cached;
        }
        // computed twice at worst, by threads that get here at the same time; both are equal
        List<AnnotationHolder> computed = computeHolders(findParentFields, reverseFields, findStaticFields);
        List<AnnotationHolder> stored = this.holders.compareAndExchange(index, null, computed);
        // the list another thread stored first, so that every caller gets the same one
        return stored != null ? stored : computed;
    }

    private List<AnnotationHolder> computeHolders(
            boolean findParentFields, boolean reverseFields, boolean findStaticFields) {
        List<AnnotationHolder> ret = new ArrayList<>();
        if (this.hasDeclaredAnnotations) {
            ret.add(new AnnotationHolder(this.type, 0));
        }
        List<FieldInfo> fields = new ArrayList<>(this.fields);
        if (findParentFields) {
            // a field of a class further up that a field of the same name hides is not an option of its
            // own: both were added, and the dump failed with a duplicate key
            Set<String> names = new HashSet<>();
            for (FieldInfo field : this.fields) {
                names.add(field.name());
            }
            int classOrder = 0;
            for (Class<?> parent = this.type.getSuperclass();
                    parent != null && parent != Object.class;
                    parent = parent.getSuperclass()) {
                // one lower per class up, so the classes further up are written first
                classOrder--;
                ClassInfo parentInfo = of(parent);
                if (parentInfo.hasAnnotations) {
                    ret.add(new AnnotationHolder(parent, classOrder));
                }
                for (FieldInfo field : parentInfo.fields) {
                    if (names.add(field.name())) {
                        fields.add(field);
                    }
                }
            }
        }

        if (reverseFields) {
            Collections.reverse(fields);
        }

        boolean record = this.type.isRecord();
        int order = 1;
        for (FieldInfo field : fields) {
            if (field.ignored() && !record) {
                continue;
            }
            if (!findStaticFields && field.isStatic()) {
                continue;
            }
            ret.add(new AnnotationHolder(field, order));
            order++;
        }
        // sorted as a list: a sorted set would keep one of two holders that compare as equal
        ret.sort(AnnotationHolder.ORDER);
        return Collections.unmodifiableList(ret);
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

    /// The constructor of a record and the order of its parameters.
    ///
    /// @hidden
    public static final class RecordInfo {

        private final List<FieldInfo> components;
        private final Constructor<?> constructor;
        private final boolean accessible;
        private final List<String> parameterNames;
        private final int[] parameterIndices;
        private final @Nullable Object[] primitiveDefaults;

        private RecordInfo(ClassInfo info) {
            Class<?> type = info.type;
            this.components = info.dataFields(false);
            // The canonical constructor takes the components in their declared order. Its parameter
            // names are not used: they are only kept when compiled with -parameters, and are arg0,
            // arg1, ... otherwise.
            RecordComponent[] recordComponents = type.getRecordComponents();
            Class<?>[] types = new Class<?>[recordComponents.length];
            String[] parameterNames = new String[recordComponents.length];
            for (int i = 0; i < recordComponents.length; i++) {
                types[i] = recordComponents[i].getType();
                // the name of the component, which is the name of its field
                parameterNames[i] = recordComponents[i].getName();
            }
            this.parameterNames = List.of(parameterNames);
            this.parameterIndices = new int[this.components.size()];
            for (int i = 0; i < this.components.size(); i++) {
                this.parameterIndices[i] =
                        this.parameterNames.indexOf(this.components.get(i).name());
            }
            this.primitiveDefaults = new @Nullable Object[types.length];
            for (int i = 0; i < types.length; i++) {
                if (types[i].isPrimitive()) {
                    this.primitiveDefaults[i] = Array.get(Array.newInstance(types[i], 1), 0);
                }
            }
            Constructor<?> constructor;
            try {
                constructor = type.getDeclaredConstructor(types);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("could not find record ctor of '" + type.getName() + "'", e);
            }
            this.constructor = constructor;
            this.accessible = constructor.trySetAccessible();
        }

        /// The record's components: its fields that are neither static nor synthetic.
        public List<FieldInfo> components() {
            return this.components;
        }

        /// The constructor parameter index of the field at `componentIndex` in [#components()].
        public int parameterIndex(int componentIndex) {
            return this.parameterIndices[componentIndex];
        }

        /// The boxed zero value of a primitive parameter, or `null` for a reference parameter.
        public @Nullable Object primitiveDefault(int parameterIndex) {
            return this.primitiveDefaults[parameterIndex];
        }

        public Constructor<?> constructor() {
            return this.constructor;
        }

        /// Whether [#constructor()] could be made accessible.
        public boolean accessible() {
            return this.accessible;
        }

        /// The names of the record's components, in the order the constructor takes them; unmodifiable.
        public List<String> parameterNames() {
            return this.parameterNames;
        }
    }
}
